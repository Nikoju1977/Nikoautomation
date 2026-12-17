// Studio Niko Design — experimental JNI bridge. Not part of the production app.
#include <jni.h>
#include <jepa.h>
#include <cmath>
#include <cstring>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>

namespace {
constexpr int side=384, dim=768, frameBytes=side*side*3;
std::mutex nativeMutex;
using Model=std::unique_ptr<jepa_model,decltype(&jepa_model_free)>;
using Context=std::unique_ptr<jepa_context,decltype(&jepa_context_free)>;
using Buffer=std::unique_ptr<float,decltype(&jepa_free)>;
void fail(JNIEnv* env,const char* msg) {
    if (!env->ExceptionCheck()) {
        jclass cls=env->FindClass("java/lang/IllegalStateException");
        if (cls) env->ThrowNew(cls,msg);
    }
}
}
extern "C" JNIEXPORT jfloatArray JNICALL
Java_fr_studioniko_automation_jepalab_JepaLab_nativeEncode(
        JNIEnv* env,jclass,jbyteArray path,jbyteArray rgb,jint frames,jint threads) {
    if (!path || !rgb || (frames!=1 && frames!=2) ||
        threads<1 || threads>2 || env->GetArrayLength(rgb)!=frameBytes*frames ||
        env->GetArrayLength(path)<1 || env->GetArrayLength(path)>4096) {
        fail(env,"Invalid JEPA input"); return nullptr;
    }
    std::lock_guard<std::mutex> lock(nativeMutex);
    try {
        std::string filename(static_cast<size_t>(env->GetArrayLength(path)), '\0');
        env->GetByteArrayRegion(path,0,static_cast<jsize>(filename.size()),
                                reinterpret_cast<jbyte*>(filename.data()));
        if (env->ExceptionCheck()) return nullptr;
        if (filename.find('\0')!=std::string::npos) throw std::runtime_error("Invalid path");
        std::vector<uint8_t> pixels(static_cast<size_t>(frameBytes)*frames);
        env->GetByteArrayRegion(rgb,0,static_cast<jsize>(pixels.size()),
                                reinterpret_cast<jbyte*>(pixels.data()));
        if (env->ExceptionCheck()) return nullptr;
        Model model(jepa_model_load(filename.c_str(),false),jepa_model_free);
        if (!model || jepa_model_img_size(model.get())!=side ||
            jepa_model_embed_dim(model.get())!=dim || jepa_model_patch_size(model.get())!=16)
            throw std::runtime_error("Incompatible model");
        auto params=jepa_context_default_params();
        params.n_threads=threads;
        Context ctx(jepa_context_new(model.get(),params),jepa_context_free);
        if (!ctx) throw std::runtime_error("Context failed");
        const uint8_t* pointers[2]={pixels.data(),frames==2?pixels.data()+frameBytes:nullptr};
        int h=0,w=0;
        Buffer data(frames==1?jepa_preprocess_image_rgb(model.get(),pointers[0],side,side,&h,&w):
                    jepa_preprocess_frames_rgb(model.get(),pointers,frames,side,side,&h,&w),jepa_free);
        if (!data || h!=side || w!=side) throw std::runtime_error("Preprocessing failed");
        jepa_input input{data.get(),1,3,frames,h,w};
        jepa_output encoded{};
        int rc=jepa_encode(ctx.get(),&input,&encoded);
        Buffer enc(encoded.data,jepa_free);
        if (rc || !enc || encoded.dim!=dim || encoded.n_tokens!=576)
            throw std::runtime_error("Encoding failed");
        jepa_output pooled{};
        rc=jepa_pool_mean(model.get(),&encoded,&pooled);
        Buffer out(pooled.data,jepa_free);
        if (rc || !out || pooled.dim!=dim || pooled.n_tokens!=1)
            throw std::runtime_error("Pooling failed");
        double norm=0;
        for(int i=0;i<dim;++i){
            if(!std::isfinite(out.get()[i])) throw std::runtime_error("Nonfinite embedding");
            norm+=double(out.get()[i])*out.get()[i];
        }
        if(!std::isfinite(norm)||norm<=0) throw std::runtime_error("Zero embedding");
        jfloatArray result=env->NewFloatArray(dim);
        if(result) env->SetFloatArrayRegion(result,0,dim,out.get());
        return env->ExceptionCheck()?nullptr:result;
    } catch(const std::exception&) { fail(env,"JEPA inference failed"); }
      catch(...) { fail(env,"Unknown JEPA failure"); }
    return nullptr;
}
