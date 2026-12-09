#include <jni.h>
#include <cstdint>
#include <cstddef>
extern "C" int32_t niko_craft_identify(const uint8_t*,size_t,uint8_t*,size_t);
extern "C" JNIEXPORT jstring JNICALL
Java_fr_studioniko_automation_CraftFormats_identifyNative(JNIEnv* env,jclass,jbyteArray input){
    if(!input)return nullptr;
    jsize n=env->GetArrayLength(input);
    if(n<0||n>4096)return nullptr;
    jbyte head[4096]={};uint8_t result[256]={};
    if(n)env->GetByteArrayRegion(input,0,n,head);
    if(env->ExceptionCheck())return nullptr;
    int32_t len=niko_craft_identify(reinterpret_cast<const uint8_t*>(head),static_cast<size_t>(n),result,sizeof(result));
    if(len<0||len>=static_cast<int32_t>(sizeof(result)))return nullptr;
    return env->NewStringUTF(reinterpret_cast<const char*>(result));
}

#include <vector>
extern "C" int32_t niko_craft_audio(const uint8_t*,size_t,uint8_t*,size_t,uint32_t,uint32_t,uint32_t);
extern "C" JNIEXPORT jbyteArray JNICALL
Java_fr_studioniko_automation_CraftAudio_convertNative(JNIEnv* env,jclass,jbyteArray input,jint format,jint rate,jboolean normalize){
    if(!input)return nullptr;
    jsize n=env->GetArrayLength(input);
    if(n<12||n>12000000)return nullptr;
    try{
        std::vector<uint8_t> in(static_cast<size_t>(n)),out(6000000);
        env->GetByteArrayRegion(input,0,n,reinterpret_cast<jbyte*>(in.data()));
        if(env->ExceptionCheck())return nullptr;
        int32_t len=niko_craft_audio(in.data(),in.size(),out.data(),out.size(),format,rate,normalize?1:0);
        if(len<=0||static_cast<size_t>(len)>out.size())return nullptr;
        jbyteArray result=env->NewByteArray(len);
        if(result)env->SetByteArrayRegion(result,0,len,reinterpret_cast<const jbyte*>(out.data()));
        return result;
    }catch(...){return nullptr;}
}

extern "C" int32_t niko_craft_jpeg(const uint8_t*,size_t,uint8_t*,size_t);
extern "C" JNIEXPORT jstring JNICALL
Java_fr_studioniko_automation_CraftImage_probeJpegNative(JNIEnv* env,jclass,jbyteArray input){
    if(!input)return nullptr;
    jsize n=env->GetArrayLength(input);
    if(n<4||n>2097152)return nullptr;
    try{
        std::vector<uint8_t> in(static_cast<size_t>(n));uint8_t result[256]={};
        env->GetByteArrayRegion(input,0,n,reinterpret_cast<jbyte*>(in.data()));
        if(env->ExceptionCheck())return nullptr;
        int32_t len=niko_craft_jpeg(in.data(),in.size(),result,sizeof(result));
        if(len<=0||len>=static_cast<int32_t>(sizeof(result)))return nullptr;
        return env->NewStringUTF(reinterpret_cast<const char*>(result));
    }catch(...){return nullptr;}
}

extern "C" int32_t niko_craft_mesh(const uint8_t*,size_t,uint8_t*,size_t,uint32_t,uint32_t);
extern "C" JNIEXPORT jbyteArray JNICALL
Java_fr_studioniko_automation_CraftMesh_convertNative(JNIEnv* env,jclass,jbyteArray input,jint from,jint to){
    if(!input)return nullptr;
    jsize n=env->GetArrayLength(input);
    if(n<=0||n>8388608)return nullptr;
    try{
        std::vector<uint8_t> in(static_cast<size_t>(n)),out(16777216);
        env->GetByteArrayRegion(input,0,n,reinterpret_cast<jbyte*>(in.data()));
        if(env->ExceptionCheck())return nullptr;
        int32_t len=niko_craft_mesh(in.data(),in.size(),out.data(),out.size(),from,to);
        if(len<=0||static_cast<size_t>(len)>out.size())return nullptr;
        jbyteArray result=env->NewByteArray(len);
        if(result)env->SetByteArrayRegion(result,0,len,reinterpret_cast<const jbyte*>(out.data()));
        return result;
    }catch(...){return nullptr;}
}
