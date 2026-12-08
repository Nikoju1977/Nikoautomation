#include <jni.h>
#include <llama.h>
#include "inference_progress.h"
#include "decode_status.h"
#include "inference_budget.h"
#include <android/log.h>
#include <atomic>
#include <chrono>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>
#include <algorithm>

namespace {
InferenceProgress progress;
std::mutex partial_mutex;
std::string partial_output;
std::once_flag initialized;
std::mutex engine;
struct Control { std::chrono::steady_clock::time_point deadline; };
bool abort_decode(void * p) {
    return progress.expired(static_cast<Control *>(p)->deadline);
}
bool load_progress(float value, void * p) { progress.loading(value); return !abort_decode(p); }
std::string bytes(JNIEnv * env, jbyteArray a, int max) {
    if (!a || env->GetArrayLength(a) > max) throw std::runtime_error("Invalid input size");
    std::string s(env->GetArrayLength(a), '\0');
    env->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte *>(s.data()));
    if(env->ExceptionCheck() || s.find('\0') != std::string::npos) throw std::runtime_error("Invalid input bytes");
    return s;
}
// Own the batch memory and set sequence, position, and logits explicitly.
struct OwnedBatch {
    llama_batch batch;
    explicit OwnedBatch(int capacity) : batch(llama_batch_init(capacity,0,1)) {
        if(!batch.token || !batch.pos || !batch.n_seq_id || !batch.seq_id || !batch.logits) {
            llama_batch_free(batch); throw std::runtime_error("Allocation du lot impossible");
        }
    }
    ~OwnedBatch() { llama_batch_free(batch); }
    OwnedBatch(const OwnedBatch &) = delete;
    OwnedBatch & operator=(const OwnedBatch &) = delete;
    void prepare(const llama_token * tokens, int count, int start) {
        batch.n_tokens=count;
        for(int i=0;i<count;++i) {
            batch.token[i]=tokens[i]; batch.pos[i]=start+i;
            batch.n_seq_id[i]=1; batch.seq_id[i][0]=0;
            batch.logits[i]=(i==count-1);
        }
    }
};
void decode_checked(llama_context * ctx, OwnedBatch & batch, const llama_token * tokens,
                    int count, int start, const Control & control) {
    batch.prepare(tokens,count,start);
    const int rc=llama_decode(ctx,batch.batch);
    if(rc!=0) {
        const bool cancelled=progress.stopped.load();
        const bool timed_out=std::chrono::steady_clock::now()>=control.deadline;
        throw std::runtime_error(decode_status(rc,start,count,cancelled,timed_out));
    }
}
void native_log(ggml_log_level level, const char * msg, void *) {
    if(level==GGML_LOG_LEVEL_ERROR || level==GGML_LOG_LEVEL_WARN)
        __android_log_write(level==GGML_LOG_LEVEL_ERROR?ANDROID_LOG_ERROR:ANDROID_LOG_WARN,"NikoLLM",msg);
}
void fail(JNIEnv * env, const char * msg) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), msg);
}
}
extern "C" JNIEXPORT void JNICALL Java_fr_studioniko_automation_LocalAi_nativeReset(JNIEnv *, jclass) {
    progress.reset();
    std::lock_guard<std::mutex> lock(partial_mutex); partial_output.clear();
}
extern "C" JNIEXPORT void JNICALL Java_fr_studioniko_automation_LocalAi_nativeCancel(JNIEnv *, jclass) { progress.cancel(); }
extern "C" JNIEXPORT jint JNICALL Java_fr_studioniko_automation_LocalAi_nativeProgress(JNIEnv *, jclass) { return progress.tokens.load(); }
extern "C" JNIEXPORT jintArray JNICALL Java_fr_studioniko_automation_LocalAi_nativeMetrics(JNIEnv *env, jclass) {
    jint values[]={progress.phase.load(),progress.percent.load(),progress.prompt_done.load(),progress.prompt_total.load(),progress.tokens.load()};
    auto result=env->NewIntArray(5); if(result) env->SetIntArrayRegion(result,0,5,values); return result;
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_fr_studioniko_automation_LocalAi_nativePartial(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(partial_mutex);
    auto result=env->NewByteArray(partial_output.size());
    if(result&&!partial_output.empty())env->SetByteArrayRegion(result,0,partial_output.size(),reinterpret_cast<const jbyte *>(partial_output.data()));
    return result;
}
extern "C" JNIEXPORT jint JNICALL Java_fr_studioniko_automation_LocalAi_nativeProbe(JNIEnv *, jclass) { return 6500; }
extern "C" JNIEXPORT jbyteArray JNICALL Java_fr_studioniko_automation_LocalAi_nativeGenerate(JNIEnv * env, jclass, jbyteArray path, jbyteArray input, jint threads, jint max_tokens, jint route_choices) {
    const char * stage="Initialisation";
    try {
        std::lock_guard<std::mutex> guard(engine);
        if(route_choices<0 || route_choices>6) throw std::runtime_error("Invalid routing choices");
        Control control{std::chrono::steady_clock::now()+std::chrono::seconds(route_choices?180:600)};
        if(abort_decode(&control)) throw std::runtime_error("Generation cancelled");
        progress.phase=InferenceProgress::backend;
        std::call_once(initialized, []{ llama_log_set(native_log,nullptr); llama_backend_init(); });
        auto model_path=bytes(env,path,4096); auto prompt=bytes(env,input,20000);
        stage="Chargement GGUF"; progress.phase=InferenceProgress::load;
        auto mp=llama_model_default_params();
        mp.n_gpu_layers=0; mp.use_mmap=true; mp.use_mlock=false; mp.use_extra_bufts=false;
        mp.progress_callback=load_progress; mp.progress_callback_user_data=&control;
        std::unique_ptr<llama_model,decltype(&llama_model_free)> model(llama_model_load_from_file(model_path.c_str(),mp),llama_model_free);
        if(!model) throw std::runtime_error("GGUF load failed or cancelled");
        auto vocab=llama_model_get_vocab(model.get());
        if(!vocab) throw std::runtime_error("Model vocabulary unavailable");
        stage="Tokenisation"; progress.phase=InferenceProgress::tokenize;
        std::vector<llama_token> tokens(2048);
        int n=llama_tokenize(vocab,prompt.data(),prompt.size(),tokens.data(),tokens.size(),false,true);
        if(n<=0 || n>1024) throw std::runtime_error("Prompt too long or invalid");
        tokens.resize(n); progress.prompt_total=n;
        stage="Allocation du contexte"; progress.phase=InferenceProgress::context;
        const int context_size=niko::inference_context(n,max_tokens);
        constexpr int batch_size=64;
        auto cp=llama_context_default_params(); cp.n_ctx=context_size; cp.n_batch=batch_size; cp.n_ubatch=batch_size;
        cp.n_threads=std::clamp<int>(threads,1,4); cp.n_threads_batch=cp.n_threads;
        cp.n_seq_max=1; cp.offload_kqv=false; cp.op_offload=false; cp.abort_callback=abort_decode; cp.abort_callback_data=&control;
        std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
        if(!ctx) throw std::runtime_error("Context unavailable (memory)");
        stage="Analyse du prompt"; progress.phase=InferenceProgress::prefill;
        OwnedBatch batch(batch_size);
        for(int i=0;i<n;i+=batch_size) {
            if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
            decode_checked(ctx.get(),batch,tokens.data()+i,std::min(batch_size,n-i),i,control);
            progress.prompt_done=std::min(i+batch_size,n);
        }
        std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(
            route_choices?llama_sampler_chain_init(llama_sampler_chain_default_params()):llama_sampler_init_greedy(),llama_sampler_free);
        if(!sampler) throw std::runtime_error("Sampler unavailable");
        if(route_choices) {
            // Single ASCII digit: 0 declines, 1..N are actual shortlist entries.
            std::string grammar="root ::= [0-"+std::to_string(route_choices)+"]";
            auto * constrained=llama_sampler_init_grammar(vocab,grammar.c_str(),"root");
            if(!constrained) throw std::runtime_error("Routing grammar unavailable");
            llama_sampler_chain_add(sampler.get(),constrained);
            auto * greedy=llama_sampler_init_greedy();
            if(!greedy) throw std::runtime_error("Routing sampler unavailable");
            llama_sampler_chain_add(sampler.get(),greedy);
        }
        stage="Generation"; progress.phase=InferenceProgress::decode;
        std::string output;
        const int limit=std::min(std::clamp<int>(max_tokens,1,1900),context_size-n-1);
        for(int i=0;i<limit;++i) {
            if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
            auto token=llama_sampler_sample(sampler.get(),ctx.get(),-1);
            if(llama_vocab_is_eog(vocab,token)) break;
            char piece[4096]; int k=llama_token_to_piece(vocab,token,piece,sizeof(piece),0,false);
            if(k<0 || output.size()+k>80000) throw std::runtime_error("Output size exceeded");
            output.append(piece,k); {std::lock_guard<std::mutex> lock(partial_mutex);partial_output.append(piece,k);} progress.tokens=i+1;
            if(route_choices) {
                if(output.size()!=1 || output[0]<'0' || output[0]>'0'+route_choices) throw std::runtime_error("Invalid constrained choice");
                break; // No extra decode after the sole routing token.
            }
            // Stop only after the actual model has emitted the end of the document.
            if(output.find("</html>")!=std::string::npos) { output.resize(output.find("</html>")+7); break; }
            decode_checked(ctx.get(),batch,&token,1,n+i,control);
        }
        if(abort_decode(&control)) throw std::runtime_error("Generation cancelled or timed out");
        if(output.empty()) throw std::runtime_error("Model produced no output");
        progress.phase=InferenceProgress::validate;
        jbyteArray result=env->NewByteArray(output.size());
        if(result) env->SetByteArrayRegion(result,0,output.size(),reinterpret_cast<const jbyte *>(output.data()));
        return result;
    } catch(const std::exception & e) {
        progress.phase=progress.stopped.load()?InferenceProgress::cancelled:InferenceProgress::failed;
        std::string msg=std::string(stage)+": "+e.what(); fail(env,msg.c_str()); return nullptr;
    }
}
