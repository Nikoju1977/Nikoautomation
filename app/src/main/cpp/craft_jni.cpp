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
