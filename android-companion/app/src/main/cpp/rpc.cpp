#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"
#include <jni.h>
#include <memory>
#include <string>
#include <cstdint>

namespace {
// All JNI entry points and SDK callbacks execute on the Android main looper.
// No raw Discord user token, client secret, or persistent OAuth token storage.
std::shared_ptr<discordpp::Client> client;
constexpr uint64_t application=1582398046057140328ULL;
uint64_t generation=0, session=0;
int result=0, auth=0;
bool stopping=false, connecting=false, firstPump=true;
JavaVM* vm=nullptr;
jclass logger=nullptr;
jmethodID recordStage=nullptr;
// Constant labels only. Call from the SDK main callback looper.
void stage(const char* name){
    if(!vm||!logger||!recordStage)return;
    JNIEnv* env=nullptr;
    if(vm->GetEnv(reinterpret_cast<void**>(&env),JNI_VERSION_1_6)!=JNI_OK||!env||env->ExceptionCheck())return;
    jstring value=env->NewStringUTF(name);
    if(value){env->CallStaticVoidMethod(logger,recordStage,value);env->DeleteLocalRef(value);}
    if(env->ExceptionCheck())env->ExceptionClear();
}
void configureLog(JNIEnv* env,jclass type){
    if(logger)return;
    if(env->GetJavaVM(&vm)!=JNI_OK)return;
    jmethodID method=env->GetStaticMethodID(type,"recordStage","(Ljava/lang/String;)V");
    if(env->ExceptionCheck()){env->ExceptionClear();return;}
    if(!method)return;
    logger=static_cast<jclass>(env->NewGlobalRef(type));
    if(env->ExceptionCheck()){env->ExceptionClear();logger=nullptr;return;}
    recordStage=method;
}
// auth: 0 waiting for authorization, 1 ready, 2 authorize failed,
// 3 token exchange/update failed, 4 connection lost/failed, 5 expired,
// 6 connecting.
bool current(uint64_t id){return client && session==id && !stopping;}
bool ready(){return client && !stopping && auth==1 && client->GetStatus()==discordpp::Client::Status::Ready;}
std::string bytes(JNIEnv* env,jbyteArray array){
    if(!array)return {};
    jsize n=env->GetArrayLength(array);
    std::string s(static_cast<size_t>(n),'\0');
    if(n)env->GetByteArrayRegion(array,0,n,reinterpret_cast<jbyte*>(s.data()));
    return s;
}
bool matches(JNIEnv* env,jstring app){
    if(!app)return false;
    const char* ptr=env->GetStringUTFChars(app,nullptr);
    if(!ptr)return false;
    bool ok=std::string(ptr)=="1582398046057140328";
    env->ReleaseStringUTFChars(app,ptr);
    return ok;
}
void failJava(JNIEnv* env,const char* msg){
    jclass cls=env->FindClass("java/lang/IllegalStateException");
    if(cls)env->ThrowNew(cls,msg);
}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_init(JNIEnv* env,jclass type){
    configureLog(env,type);
    stage("init entered");
    if(client){stage("client already exists");return;}
    try{
        firstPump=true;
        stage("before Client constructor");
        client=std::make_shared<discordpp::Client>();
        stage("Client constructed");
        const uint64_t id=++session;
        auth=0;result=0;stopping=false;connecting=false;
        stage("before SetApplicationId");
        client->SetApplicationId(application);
        stage("SetApplicationId returned");
        stage("before SetStatusChangedCallback");
        client->SetStatusChangedCallback([id](discordpp::Client::Status status,discordpp::Client::Error error,int32_t){
            if(!current(id)||!connecting||auth==5)return;
            if(status==discordpp::Client::Status::Ready){auth=1;return;}
            if(error!=discordpp::Client::Error::None||status==discordpp::Client::Status::Disconnected){auth=4;return;}
            auth=6;
        });
        stage("before SetTokenExpirationCallback");
        client->SetTokenExpirationCallback([id](){
            if(!current(id))return;
            // Alpha 4 keeps credentials only for this service lifetime.
            // End the session and ask for explicit authorization again.
            if(ready())client->ClearRichPresence();
            auth=5;++generation;result=2;client->Disconnect();
        });
        stage("before CreateAuthorizationCodeVerifier");
        auto verifier=client->CreateAuthorizationCodeVerifier();
        stage("PKCE verifier created (value omitted)");
        discordpp::AuthorizationArgs args{};
        stage("before AuthorizationArgs configuration");
        args.SetClientId(application);
        args.SetScopes(discordpp::Client::GetDefaultPresenceScopes());
        args.SetCodeChallenge(verifier.Challenge());
        stage("before Authorize");
        client->Authorize(args,[id,verifier](discordpp::ClientResult response,std::string code,std::string redirect){
            stage("Authorize callback entered");
            if(!current(id))return;
            if(!response.Successful()){stage("Authorize failed");auth=2;return;}
            stage("Authorize succeeded; before GetToken");
            client->GetToken(application,code,verifier.Verifier(),redirect,
                [id](discordpp::ClientResult response,std::string access,std::string,discordpp::AuthorizationTokenType type,int32_t,std::string){
                    stage("GetToken callback entered");
                    if(!current(id))return;
                    if(!response.Successful()||access.empty()){stage("GetToken failed");auth=3;return;}
                    stage("GetToken succeeded; before UpdateToken");
                    client->UpdateToken(type,access,[id](discordpp::ClientResult response){
                        stage("UpdateToken callback entered");
                        if(!current(id))return;
                        if(!response.Successful()){stage("UpdateToken failed");auth=3;return;}
                        stage("before Connect");
                        auth=6;connecting=true;client->Connect();
                        stage("Connect returned");
                    });
                });
        });
        stage("Authorize returned");
    }catch(...){stage("native initialization caught C++ exception");auth=2;failJava(env,"Discord OAuth initialization failed");}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_pump(JNIEnv*,jclass){
    if(firstPump)stage("before first RunCallbacks");
    discordpp::RunCallbacks();
    if(firstPump){firstPump=false;stage("first RunCallbacks returned");}
}
extern "C" JNIEXPORT jint JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_authState(JNIEnv*,jclass){
    if(auth==1&&!ready())return 6;
    return auth;
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_update(JNIEnv* env,jclass,jstring app,jbyteArray details,jbyteArray state,jlong started){
    uint64_t request=++generation;result=0;
    if(!ready()||!matches(env,app)){result=2;return;}
    try{
        discordpp::Activity activity;
        activity.SetType(discordpp::ActivityTypes::Playing);
        activity.SetDetails(bytes(env,details));activity.SetState(bytes(env,state));
        if(started>0){discordpp::ActivityTimestamps t;t.SetStart(static_cast<uint64_t>(started)*1000);activity.SetTimestamps(t);}
        client->UpdateRichPresence(activity,[request](const discordpp::ClientResult& response){
            if(request==generation)result=response.Successful()?1:2;
        });
    }catch(...){result=2;}
}
extern "C" JNIEXPORT jint JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_result(JNIEnv*,jclass){return result;}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_clearForApp(JNIEnv* env,jclass,jstring app){
    ++generation;result=0;
    // Do not call this API while disconnected: that could select no-auth RPC.
    if(!ready()||!matches(env,app)){failJava(env,"Authenticated Discord session not ready");return;}
    try{client->ClearRichPresence();}
    catch(...){failJava(env,"SDK clear call failed");}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_disconnect(JNIEnv*,jclass){
    stage("before Disconnect");
    stopping=true;++generation;result=0;
    if(client)client->Disconnect();
    stage("Disconnect returned");
}
extern "C" JNIEXPORT jboolean JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_disconnected(JNIEnv*,jclass){
    return !client||client->GetStatus()==discordpp::Client::Status::Disconnected;
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_shutdown(JNIEnv*,jclass){
    stage("before SDK shutdown");
    stopping=true;++generation;++session;result=0;auth=0;connecting=false;
    if(client){if(client->GetStatus()!=discordpp::Client::Status::Disconnected)client->Disconnect();client.reset();}
    stage("SDK shutdown returned");
}
