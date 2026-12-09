#include <jni.h>
#include <whisper.h>
#include <vector>
#include <string>
#include <memory>
#include <cmath>
#include <cstdint>
struct Cancel {
    JavaVM * vm;
    jobject callback;
    jmethodID method;
};
static bool abort_run(void * raw) {
    auto *c=static_cast<Cancel*>(raw);
    JNIEnv *env=nullptr;
    auto state=c->vm->GetEnv(reinterpret_cast<void**>(&env),JNI_VERSION_1_6);
    bool attached=false;
    if(state==JNI_EDETACHED){if(c->vm->AttachCurrentThread(&env,nullptr)!=JNI_OK)return true;attached=true;}
    else if(state!=JNI_OK)return true;
    bool stop=env->CallBooleanMethod(c->callback,c->method)==JNI_TRUE;
    if(env->ExceptionCheck()){env->ExceptionClear();stop=true;}
    if(attached)c->vm->DetachCurrentThread();
    return stop;
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_fr_studioniko_automation_voice_WhisperNative_transcribe(
    JNIEnv* env,jclass,jbyteArray path,jfloatArray samples,jint threads,jboolean translate,jobject callback) {
    if(!path||!samples||!callback||threads<1||threads>3)return nullptr;
    auto pn=env->GetArrayLength(path),n=env->GetArrayLength(samples);
    if(pn<1||pn>4096||n<1600||n>960000)return nullptr;
    try {
        std::string model(pn,'\0');env->GetByteArrayRegion(path,0,pn,reinterpret_cast<jbyte*>(&model[0]));
        if(model.find('\0')!=std::string::npos)return nullptr;
        std::vector<float> pcm(n);env->GetFloatArrayRegion(samples,0,n,pcm.data());
        if(env->ExceptionCheck())return nullptr;
        for(float x:pcm)if(!std::isfinite(x)||x<-1||x>1)return nullptr;
        JavaVM* vm=nullptr;if(env->GetJavaVM(&vm)!=JNI_OK)return nullptr;
        jclass cls=env->GetObjectClass(callback);if(!cls)return nullptr;
        jmethodID mid=env->GetMethodID(cls,"getAsBoolean","()Z");env->DeleteLocalRef(cls);if(!mid)return nullptr;
        jobject global=env->NewGlobalRef(callback);if(!global)return nullptr;
        struct Ref {JNIEnv* env;jobject obj;~Ref(){env->DeleteGlobalRef(obj);}} ref{env,global};
        Cancel cancel{vm,global,mid};
        if(abort_run(&cancel))return nullptr;
        auto cp=whisper_context_default_params();cp.use_gpu=false;
        std::unique_ptr<whisper_context,decltype(&whisper_free)> ctx(whisper_init_from_file_with_params(model.c_str(),cp),whisper_free);
        if(!ctx||abort_run(&cancel))return nullptr;
        auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        p.n_threads=threads;p.language="fr";p.translate=translate==JNI_TRUE;
        p.print_progress=false;p.print_realtime=false;p.print_timestamps=false;p.print_special=false;
        p.abort_callback=abort_run;p.abort_callback_user_data=&cancel;
        if(whisper_full(ctx.get(),p,pcm.data(),n)!=0||abort_run(&cancel))return nullptr;
        const int count=whisper_full_n_segments(ctx.get());
        if(count<0||count>200)return nullptr;
        std::string out="NVT1";
        auto put32=[&out](uint32_t x){for(int shift=24;shift>=0;shift-=8)out.push_back(static_cast<char>((x>>shift)&255));};
        put32(static_cast<uint32_t>(count));
        for(int i=0;i<count;++i){
            const int64_t t0=whisper_full_get_segment_t0(ctx.get(),i),t1=whisper_full_get_segment_t1(ctx.get(),i);
            const char* text=whisper_full_get_segment_text(ctx.get(),i);
            if(!text)return nullptr;
            const std::string value(text);
            if(value.size()>65536||out.size()+12+value.size()>70000)return nullptr;
            put32(t0>=0&&t0<=6000?static_cast<uint32_t>(t0):0xffffffffu);
            put32(t1>=0&&t1<=6000?static_cast<uint32_t>(t1):0xffffffffu);
            put32(static_cast<uint32_t>(value.size()));out+=value;
        }
        if(abort_run(&cancel))return nullptr;
        auto result=env->NewByteArray(static_cast<jsize>(out.size()));
        if(result&&!out.empty())env->SetByteArrayRegion(result,0,static_cast<jsize>(out.size()),reinterpret_cast<const jbyte*>(out.data()));
        return result;
    } catch(...) {return nullptr;}
}
