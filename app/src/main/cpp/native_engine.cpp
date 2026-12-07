#include <jni.h>
#include <llama.h>
#include <atomic>
#include <chrono>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>
#include <algorithm>

namespace {
std::atomic<bool> stopped{false};
std::atomic<int> generated{0};
std::once_flag initialized;
std::mutex engine;
struct Control { std::chrono::steady_clock::time_point deadline; };
bool abort_decode(void * p) {
    return stopped.load() || std::chrono::steady_clock::now() >= static_cast<Control *>(p)->deadline;
}
bool load_progress(float, void * p) { return !abort_decode(p); }
std::string bytes(JNIEnv * env, jbyteArray a, int max) {
    if (!a || env->GetArrayLength(a) > max) throw std::runtime_error("Invalid input size");
    std::string s(env->GetArrayLength(a), '\0');
    env->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte *>(s.data()));
    if(env->ExceptionCheck() || s.find('\0') != std::string::npos) throw std::runtime_error("Invalid input bytes");
    return s;
}
void fail(JNIEnv * env, const char * msg) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), msg);
}
}
extern "C" JNIEXPORT void JNICALL Java_fr_studioniko_automation_LocalAi_nativeReset(JNIEnv *, jclass) {
    stopped=false; generated=0;
}
extern "C" JNIEXPORT void JNICALL Java_fr_studioniko_automation_LocalAi_nativeCancel(JNIEnv *, jclass) { stopped=true; }
extern "C" JNIEXPORT jint JNICALL Java_fr_studioniko_automation_LocalAi_nativeProgress(JNIEnv *, jclass) { return generated.load(); }
extern "C" JNIEXPORT jint JNICALL Java_fr_studioniko_automation_LocalAi_nativeProbe(JNIEnv *, jclass) { return 6500; }
extern "C" JNIEXPORT jbyteArray JNICALL Java_fr_studioniko_automation_LocalAi_nativeGenerate(JNIEnv * env, jclass, jbyteArray path, jbyteArray input, jint threads, jint max_tokens) {
    try {
        std::lock_guard<std::mutex> guard(engine);
        Control control{std::chrono::steady_clock::now()+std::chrono::minutes(10)};
        if(abort_decode(&control)) throw std::runtime_error("Generation cancelled");
        std::call_once(initialized, []{ llama_backend_init(); });
        auto model_path=bytes(env,path,4096); auto prompt=bytes(env,input,20000);
        auto mp=llama_model_default_params();
        mp.n_gpu_layers=0; mp.use_mmap=true; mp.use_mlock=false;
        mp.progress_callback=load_progress; mp.progress_callback_user_data=&control;
        std::unique_ptr<llama_model,decltype(&llama_model_free)> model(llama_model_load_from_file(model_path.c_str(),mp),llama_model_free);
        if(!model) throw std::runtime_error("GGUF load failed or cancelled");
        auto vocab=llama_model_get_vocab(model.get());
        if(!vocab) throw std::runtime_error("Model vocabulary unavailable");
        auto cp=llama_context_default_params(); cp.n_ctx=3072; cp.n_batch=128; cp.n_ubatch=128;
        cp.n_threads=std::clamp<int>(threads,1,4); cp.n_threads_batch=cp.n_threads;
        cp.offload_kqv=false; cp.abort_callback=abort_decode; cp.abort_callback_data=&control;
        std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
        if(!ctx) throw std::runtime_error("Context unavailable (memory)");
        std::vector<llama_token> tokens(3072);
        int n=llama_tokenize(vocab,prompt.data(),prompt.size(),tokens.data(),tokens.size(),false,true);
        if(n<=0 || n>1024) throw std::runtime_error("Prompt too long or invalid");
        tokens.resize(n);
        for(int i=0;i<n;i+=128) {
            if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
            if(llama_decode(ctx.get(),llama_batch_get_one(tokens.data()+i,std::min(128,n-i)))!=0) throw std::runtime_error("Prompt decoding failed");
        }
        std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
        if(!sampler) throw std::runtime_error("Sampler unavailable");
        std::string output;
        const int limit=std::min(std::clamp<int>(max_tokens,1,1900),3072-n-1);
        for(int i=0;i<limit;++i) {
            if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
            auto token=llama_sampler_sample(sampler.get(),ctx.get(),-1);
            if(llama_vocab_is_eog(vocab,token)) break;
            char piece[4096]; int k=llama_token_to_piece(vocab,token,piece,sizeof(piece),0,false);
            if(k<0 || output.size()+k>80000) throw std::runtime_error("Output size exceeded");
            output.append(piece,k); generated=i+1;
            // Stop only after the actual model has emitted the end of the document.
            if(output.find("</html>")!=std::string::npos) { output.resize(output.find("</html>")+7); break; }
            if(llama_decode(ctx.get(),llama_batch_get_one(&token,1))!=0) throw std::runtime_error("Token decoding failed");
        }
        if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
        if(output.empty()) throw std::runtime_error("Model produced no output");
        jbyteArray result=env->NewByteArray(output.size());
        if(result) env->SetByteArrayRegion(result,0,output.size(),reinterpret_cast<const jbyte *>(output.data()));
        return result;
    } catch(const std::exception & e) { fail(env,e.what()); return nullptr; }
}
