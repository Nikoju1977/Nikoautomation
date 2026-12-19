#include "wan_job.h"
#include <jni.h>
#include <memory>
#include <string>

namespace {
niko::WanJob* job(jlong handle) {
    return reinterpret_cast<niko::WanJob*>(static_cast<intptr_t>(handle));
}
bool from_bytes(JNIEnv* env, jbyteArray data, std::string& out) {
    if (!data) return false;
    jsize n = env->GetArrayLength(data);
    if (n <= 0 || n > 8000) return false;
    out.resize(static_cast<size_t>(n));
    env->GetByteArrayRegion(data, 0, n, reinterpret_cast<jbyte*>(out.data()));
    return !env->ExceptionCheck() && out.find('\0') == std::string::npos;
}
struct Sink {
    JNIEnv* env;
    jobject target;
    jmethodID accept;
};
bool accept_rgb(int index, const uint8_t* data, size_t bytes, void* opaque) {
    auto& s = *static_cast<Sink*>(opaque);
    jbyteArray arr = s.env->NewByteArray(static_cast<jsize>(bytes));
    if (!arr) return false;
    s.env->SetByteArrayRegion(arr, 0, static_cast<jsize>(bytes),
                             reinterpret_cast<const jbyte*>(data));
    bool ok = false;
    if (!s.env->ExceptionCheck())
        ok = s.env->CallBooleanMethod(s.target, s.accept, static_cast<jint>(index), arr) == JNI_TRUE;
    s.env->DeleteLocalRef(arr);
    return ok && !s.env->ExceptionCheck();
}
}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_fr_studioniko_automation_WanNativeBridge_nativeCreate(JNIEnv*, jclass) {
    try { return static_cast<jlong>(reinterpret_cast<intptr_t>(new niko::WanJob())); }
    catch (...) { return 0; }
}
extern "C" JNIEXPORT void JNICALL
Java_fr_studioniko_automation_WanNativeBridge_nativeCancel(JNIEnv*, jclass, jlong h) {
    if (h) job(h)->cancel();
}
extern "C" JNIEXPORT void JNICALL
Java_fr_studioniko_automation_WanNativeBridge_nativeDestroy(JNIEnv*, jclass, jlong h) {
    delete job(h);
}
extern "C" JNIEXPORT jint JNICALL
Java_fr_studioniko_automation_WanNativeBridge_nativeRun(
        JNIEnv* env, jclass, jlong h, jbyteArray diffusion, jbyteArray text,
        jbyteArray vae, jbyteArray prompt, jint threads, jlong seed, jobject target) {
    using niko::Status;
    try {
        std::string d, t, v, p;
        if (!h || !target || !from_bytes(env, diffusion, d) || !from_bytes(env, text, t) ||
            !from_bytes(env, vae, v) || !from_bytes(env, prompt, p))
            return static_cast<jint>(Status::invalid);
        jclass cls = env->GetObjectClass(target);
        if (!cls) return static_cast<jint>(Status::invalid);
        auto method = env->GetMethodID(cls, "accept", "(I[B)Z");
        env->DeleteLocalRef(cls);
        if (!method || env->ExceptionCheck()) return static_cast<jint>(Status::invalid);
        Sink sink{env, target, method};
        return static_cast<jint>(job(h)->run(d,t,v,p,threads,seed,accept_rgb,&sink));
    } catch (...) {
        return static_cast<jint>(Status::inference_error);
    }
}
