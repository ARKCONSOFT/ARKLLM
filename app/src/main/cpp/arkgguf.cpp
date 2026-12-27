#include <jni.h>
#include "llama.h"
#include <atomic>
#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <cstdint>
#include <limits>

struct Runner {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    int batch_size = 256;
    std::atomic<bool> stop{false};
    ~Runner() {
        if (ctx) llama_free(ctx);
        if (model) llama_model_free(model);
    }
};
static std::once_flag initialized;
static Runner * runner(jlong id) { return reinterpret_cast<Runner *>(id); }
static void error(JNIEnv *env, const char *message) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),message);
}
static std::string bytes(JNIEnv *env, jbyteArray value) {
    if (!value) return {};
    jsize n = env->GetArrayLength(value);
    std::string text(n,'\0');
    if (n) env->GetByteArrayRegion(value,0,n,reinterpret_cast<jbyte *>(text.data()));
    return text;
}
extern "C" JNIEXPORT jlong JNICALL Java_dev_arkcon_llm_GgufNative_open(
    JNIEnv *env,jobject,jbyteArray path,jint context,jint threads) {
    std::call_once(initialized,[] { llama_backend_init(); });
    auto r=std::make_unique<Runner>();
    auto mp=llama_model_default_params();
    mp.n_gpu_layers=0;
    mp.load_mode=LLAMA_LOAD_MODE_MMAP;
    r->model=llama_model_load_from_file(bytes(env,path).c_str(),mp);
    if (!r->model) {error(env,"Unable to open GGUF model");return 0;}
    auto cp=llama_context_default_params();
    cp.n_ctx=context;cp.n_batch=256;cp.n_ubatch=128;
    cp.n_threads=threads;cp.n_threads_batch=std::min(threads+2,6);
    r->ctx=llama_init_from_model(r->model,cp);
    if (!r->ctx) {error(env,"Unable to allocate GGUF context");return 0;}
    llama_set_abort_callback(r->ctx,[](void *p)->bool {return static_cast<Runner *>(p)->stop.load();},r.get());
    return reinterpret_cast<jlong>(r.release());
}
extern "C" JNIEXPORT void JNICALL Java_dev_arkcon_llm_GgufNative_cancel(JNIEnv *,jobject,jlong id) {
    if(id) runner(id)->stop.store(true);
}
extern "C" JNIEXPORT void JNICALL Java_dev_arkcon_llm_GgufNative_close(JNIEnv *,jobject,jlong id) {
    delete runner(id);
}
extern "C" JNIEXPORT jint JNICALL Java_dev_arkcon_llm_GgufNative_generate(
    JNIEnv *env,jobject,jlong id,jobjectArray texts,jint templateMode,jint limit,jfloat temperature,jobject callback) {
    auto *r=runner(id);
    if (!r || !callback) {error(env,"GGUF engine not loaded");return -1;}
    const auto *v=llama_model_get_vocab(r->model);
    const int count=env->GetArrayLength(texts);
    if(count<2 || count%2!=0) {error(env,"Invalid conversation");return -1;}
    std::vector<std::string> storage;storage.reserve(count);
    for(int i=0;i<count;++i) {
        auto a=static_cast<jbyteArray>(env->GetObjectArrayElement(texts,i));
        storage.push_back(bytes(env,a));env->DeleteLocalRef(a);
    }
    std::vector<llama_chat_message> msgs;
    for(int i=0;i<count;i+=2) msgs.push_back({storage[i].c_str(),storage[i+1].c_str()});
    auto format=[&](const char *tmpl)->std::string {
        if(!tmpl) return {};
        std::vector<char> out(32768);
        int n=llama_chat_apply_template(tmpl,msgs.data(),msgs.size(),true,out.data(),out.size());
        if(n>static_cast<int>(out.size()) && n<262144) {
            out.resize(n);
            n=llama_chat_apply_template(tmpl,msgs.data(),msgs.size(),true,out.data(),out.size());
        }
        if(n<1 || n>static_cast<int>(out.size())) return {};
        return std::string(out.data(),n);
    };
    // SmolLM3 uses ChatML with explicit empty thinking turns for concise
    // replies; the Kotlin layer supplies its non-thinking metadata header.
    std::string prompt=templateMode==2?format("chatml"):format(llama_model_chat_template(r->model,nullptr));
    if(prompt.empty() && templateMode==1) prompt=format("chatml");
    if(prompt.empty()) {error(env,"Unsupported GGUF chat template");return -1;}
    if(templateMode==2) prompt+="<think>\n\n</think>\n";
    int n=-llama_tokenize(v,prompt.data(),prompt.size(),nullptr,0,true,true);
    if(n<=0 || n>=static_cast<int>(llama_n_ctx(r->ctx))) {error(env,"Prompt too long for local model");return -1;}
    std::vector<llama_token> tokens(n);
    if(llama_tokenize(v,prompt.data(),prompt.size(),tokens.data(),tokens.size(),true,true)<0) {error(env,"Tokenization failed");return -1;}
    limit=std::min(limit,static_cast<jint>(llama_n_ctx(r->ctx))-n);
    if(limit<1) {error(env,"No context space for response");return -1;}
    llama_memory_clear(llama_get_memory(r->ctx),true);
    auto batch=std::unique_ptr<llama_batch_ext,decltype(&llama_batch_ext_free)>(llama_batch_ext_init(r->ctx),llama_batch_ext_free);
    auto sampler=std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)>(llama_sampler_chain_init(llama_sampler_chain_default_params()),llama_sampler_free);
    if(!batch || !sampler) {error(env,"Unable to allocate generation buffers");return -1;}
    llama_sampler_chain_add(sampler.get(),llama_sampler_init_penalties(llama_vocab_n_tokens(v),64,1.08f,0.0f,0.0f));
    llama_sampler_chain_add(sampler.get(),llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler.get(),llama_sampler_init_top_p(.9f,1));
    llama_sampler_chain_add(sampler.get(),llama_sampler_init_temp(std::max(.05f,temperature)));
    llama_sampler_chain_add(sampler.get(),llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    auto decode=[&](const llama_token *data,int num,int position)->bool {
        llama_batch_ext_clear(batch.get());
        for(int i=0;i<num;++i) {
            auto idx=llama_batch_ext_add_token(batch.get(),0,data[i]);
            llama_pos pos=position+i;
            llama_batch_ext_set_pos(batch.get(),idx,&pos);
        }
        llama_batch_ext_set_output_logits(batch.get(),num-1,true);
        return llama_process(r->ctx,LLAMA_PROCESS_TYPE_DECODE,batch.get())==0;
    };
    for(int pos=0;pos<n;) {
        if(r->stop.load()) return 0;
        int amount=std::min(r->batch_size,n-pos);
        if(!decode(tokens.data()+pos,amount,pos)) {
            if(!r->stop.load()) error(env,"GGUF prompt evaluation failed");
            return -1;
        }
        pos+=amount;
    }
    jclass callbackClass=env->GetObjectClass(callback);
    jmethodID piece=env->GetMethodID(callbackClass,"onPiece","([B)Z");
    env->DeleteLocalRef(callbackClass);
    if(!piece) return -1;
    int generated=0;
    while(generated<limit && !r->stop.load()) {
        auto token=llama_sampler_sample(sampler.get(),r->ctx,-1);
        if(llama_vocab_is_eog(v,token)) break;
        std::vector<char> buffer(256);
        int size=llama_token_to_piece(v,token,buffer.data(),buffer.size(),0,false);
        if(size<0) {buffer.resize(-size);size=llama_token_to_piece(v,token,buffer.data(),buffer.size(),0,false);}
        if(size<0) {error(env,"GGUF token decode failed");return -1;}
        if(size>0) {
            auto a=env->NewByteArray(size);
            if(!a) return -1;
            env->SetByteArrayRegion(a,0,size,reinterpret_cast<jbyte *>(buffer.data()));
            bool keep=env->CallBooleanMethod(callback,piece,a);
            env->DeleteLocalRef(a);
            if(env->ExceptionCheck() || !keep) break;
        }
        ++generated;
        if(generated==limit || r->stop.load()) break;
        if(!decode(&token,1,n+generated-1)) {
            if(!r->stop.load()) error(env,"GGUF generation failed");
            return -1;
        }
    }
    return generated;
}
extern "C" JNIEXPORT void JNICALL Java_dev_arkcon_llm_GgufNative_reset(JNIEnv *,jobject,jlong id) {
    if(id) runner(id)->stop.store(false);
}

