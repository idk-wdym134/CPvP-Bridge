#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"
#include <jni.h>
#include <memory>
#include <string>
#include <cstdint>

namespace {
std::shared_ptr<discordpp::Client> client;
uint64_t generation=0, application=0;
int result=0; // 0 pending, 1 SDK acknowledged, 2 failed; all calls on main looper.
std::string bytes(JNIEnv* env,jbyteArray array){
    if(!array)return {};
    jsize n=env->GetArrayLength(array);
    std::string s(static_cast<size_t>(n),'\0');
    if(n)env->GetByteArrayRegion(array,0,n,reinterpret_cast<jbyte*>(s.data()));
    return s;
}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_init(JNIEnv*,jclass){
    if(!client)client=std::make_shared<discordpp::Client>();
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_pump(JNIEnv*,jclass){
    discordpp::RunCallbacks();
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_update(JNIEnv* env,jclass,jstring app,jbyteArray details,jbyteArray state,jlong started){
    uint64_t current=++generation;result=0;
    if(!client){result=2;return;}
    const char* ptr=env->GetStringUTFChars(app,nullptr);
    if(!ptr){result=2;return;}
    std::string id(ptr);env->ReleaseStringUTFChars(app,ptr);
    try{
        uint64_t numeric=std::stoull(id);
        if(application!=numeric){client->SetApplicationId(numeric);application=numeric;}
        discordpp::Activity activity;
        activity.SetType(discordpp::ActivityTypes::Playing);
        activity.SetDetails(bytes(env,details));activity.SetState(bytes(env,state));
        if(started>0){discordpp::ActivityTimestamps t;t.SetStart(static_cast<uint64_t>(started)*1000);activity.SetTimestamps(t);}
        client->UpdateRichPresence(activity,[current](const discordpp::ClientResult& response){
            if(current==generation)result=response.Successful()?1:2;
        });
    }catch(...){result=2;}
}
extern "C" JNIEXPORT jint JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_result(JNIEnv*,jclass){return result;}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_clearForApp(JNIEnv* env,jclass,jstring app){
    ++generation;result=0;
    if(!client||!app)return;
    const char* ptr=env->GetStringUTFChars(app,nullptr);
    if(!ptr)return;
    std::string id(ptr);env->ReleaseStringUTFChars(app,ptr);
    try{
        uint64_t numeric=std::stoull(id);
        if(application!=numeric){client->SetApplicationId(numeric);application=numeric;}
        client->ClearRichPresence();
    }catch(...){
        jclass error=env->FindClass("java/lang/IllegalStateException");
        if(error)env->ThrowNew(error,"SDK clear call failed");
    }
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_shutdown(JNIEnv*,jclass){
    ++generation;result=0;application=0;
    if(client){client->ClearRichPresence();discordpp::RunCallbacks();client.reset();}
}
