#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"
#include <jni.h>
#include <memory>
#include <string>
#include <cstdint>

namespace {
// All JNI entry points and SDK callbacks execute on the Android main looper.
// Official SDK OAuth only; encrypted credentials are stored by Java. Never log tokens.
std::shared_ptr<discordpp::Client> client;
constexpr uint64_t application=1582398046057140328ULL;
uint64_t generation=0, session=0;
int result=0, auth=0;
bool stopping=false, connecting=false, firstPump=true;
bool busy=false, haveToken=false, refreshOnReconnect=false, refreshedAfterFailure=false;
std::string refreshToken;
JavaVM* vm=nullptr;
jclass logger=nullptr;
jmethodID recordStage=nullptr, saveSessionMethod=nullptr;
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
    saveSessionMethod=env->GetStaticMethodID(type,"saveSession","(Ljava/lang/String;Ljava/lang/String;I)Z");
    if(env->ExceptionCheck()){env->ExceptionClear();saveSessionMethod=nullptr;}
}
// auth: 0 waiting for authorization, 1 ready, 2 authorize failed,
// 3 token exchange/update failed, 4 connection lost/failed, 5 refresh failed,
// 6 connecting or refreshing.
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
std::string fromJava(JNIEnv* env,jstring value){
    if(!value)return {};
    const char* ptr=env->GetStringUTFChars(value,nullptr);
    if(!ptr)return {};
    std::string out(ptr);env->ReleaseStringUTFChars(value,ptr);return out;
}
bool persist(const std::string& access,const std::string& refresh,int32_t expires){
    if(!vm||!logger||!saveSessionMethod)return false;
    JNIEnv* env=nullptr;
    if(vm->GetEnv(reinterpret_cast<void**>(&env),JNI_VERSION_1_6)!=JNI_OK||!env||env->ExceptionCheck())return false;
    jstring a=env->NewStringUTF(access.c_str());
    if(!a){if(env->ExceptionCheck())env->ExceptionClear();return false;}
    jstring r=env->NewStringUTF(refresh.c_str());
    if(!r){if(env->ExceptionCheck())env->ExceptionClear();env->DeleteLocalRef(a);return false;}
    jboolean ok=env->CallStaticBooleanMethod(logger,saveSessionMethod,a,r,static_cast<jint>(expires));
    if(env->ExceptionCheck()){env->ExceptionClear();ok=JNI_FALSE;}
    env->DeleteLocalRef(a);env->DeleteLocalRef(r);return ok==JNI_TRUE;
}
void refreshSession(uint64_t id);
void useToken(uint64_t id,discordpp::AuthorizationTokenType type,const std::string& access,bool retryRefresh){
    if(!current(id))return;
    busy=true;auth=6;haveToken=false;
    client->UpdateToken(type,access,[id,retryRefresh](discordpp::ClientResult response){
        if(!current(id))return;
        busy=false;
        if(!response.Successful()){
            stage("UpdateToken failed");
            if(retryRefresh&&!refreshToken.empty()){refreshSession(id);return;}
            auth=3;return;
        }
        stage("UpdateToken succeeded");haveToken=true;connecting=true;
        const auto status=client->GetStatus();
        if(status==discordpp::Client::Status::Ready){auth=1;return;}
        auth=6;
        if(status==discordpp::Client::Status::Disconnected){stage("Connect requested");client->Connect();}
    });
}
void acceptTokens(uint64_t id,const std::string& access,const std::string& refresh,
                  discordpp::AuthorizationTokenType type,int32_t expires){
    if(!current(id))return;
    if(access.empty()||refresh.empty()||expires<=0){busy=false;auth=5;stage("Incomplete token response");return;}
    refreshToken=refresh;
    // Refresh rotates both credentials: commit the replacement before using the access token.
    if(!persist(access,refresh,expires))stage("Encrypted storage failed; login may need renewal after restart");
    else stage("Encrypted token pair committed");
    useToken(id,type,access,false);
}
void refreshSession(uint64_t id){
    if(!current(id)||busy)return;
    if(refreshToken.empty()){auth=5;return;}
    busy=true;auth=6;++generation;result=2;
    stage("Refreshing OAuth session");
    try{
        client->RefreshToken(application,refreshToken,
            [id](discordpp::ClientResult response,std::string access,std::string refresh,discordpp::AuthorizationTokenType type,int32_t expires,std::string){
                if(!current(id))return;
                if(!response.Successful()){busy=false;auth=5;stage("RefreshToken failed; saved login retained");return;}
                stage("RefreshToken succeeded");
                acceptTokens(id,access,refresh,type,expires);
            });
    }catch(...){busy=false;auth=5;stage("RefreshToken exception");}
}
void authorize(uint64_t id){
    auth=0;
    auto verifier=client->CreateAuthorizationCodeVerifier();
    discordpp::AuthorizationArgs args{};
    args.SetClientId(application);
    args.SetScopes(discordpp::Client::GetDefaultPresenceScopes());
    args.SetCodeChallenge(verifier.Challenge());
    stage("Opening official Discord authorization");
    client->Authorize(args,[id,verifier](discordpp::ClientResult response,std::string code,std::string redirect){
        if(!current(id))return;
        if(!response.Successful()){auth=2;stage("Authorize failed");return;}
        busy=true;auth=6;
        client->GetToken(application,code,verifier.Verifier(),redirect,
            [id](discordpp::ClientResult response,std::string access,std::string refresh,discordpp::AuthorizationTokenType type,int32_t expires,std::string){
                if(!current(id))return;
                if(!response.Successful()){busy=false;auth=3;stage("GetToken failed");return;}
                acceptTokens(id,access,refresh,type,expires);
            });
    });
}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_nativeInit(JNIEnv* env,jclass type,jstring access,jstring refresh){
    configureLog(env,type);stage("init entered");
    if(client)return;
    try{
        firstPump=true;
        client=std::make_shared<discordpp::Client>();
        const uint64_t id=++session;
        auth=0;result=0;stopping=false;connecting=false;busy=false;haveToken=false;
        refreshOnReconnect=false;refreshedAfterFailure=false;
        refreshToken=fromJava(env,refresh);
        client->SetApplicationId(application);
        client->SetStatusChangedCallback([id](discordpp::Client::Status status,discordpp::Client::Error error,int32_t){
            stage((std::string("SDK status=")+std::to_string(static_cast<int>(status))+" error="+std::to_string(static_cast<int>(error))).c_str());
            if(!current(id)||!connecting||busy||auth==3||auth==5)return;
            if(status==discordpp::Client::Status::Ready){auth=1;refreshOnReconnect=false;refreshedAfterFailure=false;return;}
            if(error==discordpp::Client::Error::UnexpectedClose&&!refreshedAfterFailure)refreshOnReconnect=true;
            if(status==discordpp::Client::Status::Disconnected){auth=4;return;}
            auth=6;
        });
        client->SetTokenExpirationCallback([id](){
            if(current(id)&&!busy)refreshSession(id);
        });
        const std::string saved=fromJava(env,access);
        if(!saved.empty()&&!refreshToken.empty()){
            stage("Restoring encrypted OAuth session");
            useToken(id,discordpp::AuthorizationTokenType::Bearer,saved,true);
        }else if(!refreshToken.empty())refreshSession(id);
        else authorize(id);
    }catch(...){busy=false;auth=2;stage("OAuth initialization exception");failJava(env,"Discord OAuth initialization failed");}
}
extern "C" JNIEXPORT void JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_retryConnection(JNIEnv*,jclass){
    if(!client||stopping||busy||(auth!=4&&auth!=6)||!haveToken)return;
    try{
        if(client->GetStatus()==discordpp::Client::Status::Ready){auth=1;return;}
        if(client->GetStatus()!=discordpp::Client::Status::Disconnected)return;
        if(refreshOnReconnect&&!refreshedAfterFailure){
            refreshOnReconnect=false;refreshedAfterFailure=true;refreshSession(session);return;
        }
        auth=6;connecting=true;stage("Reconnecting saved Discord session");client->Connect();
    }catch(...){busy=false;auth=4;stage("Reconnect exception");}
}
extern "C" JNIEXPORT jboolean JNICALL Java_dev_hafiz_rpc_companion_NativeRpc_tokenBusy(JNIEnv*,jclass){return busy?JNI_TRUE:JNI_FALSE;}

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
    stopping=true;++generation;++session;result=0;auth=0;connecting=false;busy=false;haveToken=false;refreshToken.clear();
    if(client){if(client->GetStatus()!=discordpp::Client::Status::Disconnected)client->Disconnect();client.reset();}
    stage("SDK shutdown returned");
}
