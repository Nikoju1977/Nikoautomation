#include "inference_progress.h"
#include "decode_status.h"
#include <cassert>
#include <limits>
#include <thread>
int main() {
    assert(decode_status(1,64,16,false,false)=="llama_decode rc=1 | cache KV sans emplacement | position=64 | lot=16");
    assert(decode_status(2,0,8,true,false).find("annulation demandee")!=std::string::npos);
    assert(decode_status(2,0,8,false,true).find("delai depasse")!=std::string::npos);
    assert(decode_status(2,0,8,false,false).find("calcul interrompu")!=std::string::npos);
    assert(decode_status(-1,0,8,false,false).find("lot de tokens invalide")!=std::string::npos);
    assert(decode_status(-2,0,8,false,false).find("erreur interne du moteur")!=std::string::npos);
    InferenceProgress p;
    assert(p.phase==InferenceProgress::idle);
    p.reset(); assert(p.phase==InferenceProgress::queued && p.tokens==0 && !p.stopped);
    p.loading(0.42f); assert(p.percent==42);
    p.loading(2.f); assert(p.percent==100);
    p.loading(-1.f); assert(p.percent==0);
    p.loading(std::numeric_limits<float>::quiet_NaN()); assert(p.percent==0);
    p.prompt_total=64; p.prompt_done=32; p.tokens=5;
    const auto future=std::chrono::steady_clock::now()+std::chrono::seconds(1);
    assert(!p.expired(future));
    std::thread t([&]{p.cancel();});t.join();assert(p.expired(future));
    p.reset(); assert(!p.stopped && p.prompt_done==0 && p.prompt_total==0 && p.tokens==0);
    assert(p.expired(std::chrono::steady_clock::now()-std::chrono::seconds(1)));
}
