#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <cstddef>
#include <string>
#include <cstring>
#include <vector>
#include "llama.h"

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "CASPER_LLAMA", __VA_ARGS__)

struct CasperModel { llama_model * model = nullptr; uint32_t contextSize = 2048; bool k2Horizon = false; };

static std::string fromJString(JNIEnv * env, jstring value) {
    if (!value) return {};
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

static bool addToken(llama_batch_ext * batch, llama_token token, llama_pos position, bool logits) {
    const int32_t index = llama_batch_ext_add_token(batch, 0, token);
    if (index < 0) return false;
    llama_batch_ext_set_pos(batch, index, &position);
    llama_batch_ext_set_output_logits(batch, index, logits);
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_casper_app_data_LocalInferenceEngine_nativeLoadModel(
        JNIEnv * env, jobject, jstring path, jint contextSize) {
    const std::string modelPath = fromJString(env, path);
    if (modelPath.empty()) return 0;
    llama_backend_init();
    llama_model_params params = llama_model_default_params();
    params.n_gpu_layers = 0;
    llama_model * model = llama_model_load_from_file(modelPath.c_str(), params);
    if (!model) {
        LOGE("Unable to load GGUF model: %s", modelPath.c_str());
        return 0;
    }
    auto * state = new CasperModel();
    state->model = model;
    state->contextSize = static_cast<uint32_t>(std::clamp(contextSize, 512, 8192));
    const char * chatTemplate = llama_model_chat_template(model, nullptr);
    state->k2Horizon = chatTemplate && std::strstr(chatTemplate, "<|ifm|im_start|>") != nullptr;
    return reinterpret_cast<jlong>(state);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_casper_app_data_LocalInferenceEngine_nativeGenerate(
        JNIEnv * env, jobject, jlong handle, jstring promptValue, jint maxTokensValue) {
    auto * state = reinterpret_cast<CasperModel *>(handle);
    if (!state || !state->model) return env->NewStringUTF("لم يتم تحميل النموذج المحلي.");
    const std::string rawPrompt = fromJString(env, promptValue);
    if (rawPrompt.empty()) return env->NewStringUTF("");
    // K2 Horizon/Jais embeds a custom chat template. The llama.cpp C chat helper
    // only handles a limited template set, so use its documented plain-text
    // turn markers and low-reasoning generation prefix for this local chat path.
    const std::string prompt = state->k2Horizon
        ? "<|ifm|im_start|>user\\n" + rawPrompt + "<|ifm|im_end|><|ifm|im_start|>assistant\\n<ifm|think_faster>\\n"
        : rawPrompt;

    const llama_vocab * vocab = llama_model_get_vocab(state->model);
    const int tokenCapacity = -llama_tokenize(vocab, prompt.c_str(),
        static_cast<int32_t>(prompt.size()), nullptr, 0, true, true);
    if (tokenCapacity <= 0) return env->NewStringUTF("تعذرت معالجة نص الطلب.");
    std::vector<llama_token> tokens(static_cast<size_t>(tokenCapacity));
    const int tokenized = llama_tokenize(vocab, prompt.c_str(),
        static_cast<int32_t>(prompt.size()), tokens.data(),
        static_cast<int32_t>(tokens.size()), true, true);
    if (tokenized < 0) return env->NewStringUTF("تعذرت معالجة نص الطلب.");
    tokens.resize(static_cast<size_t>(tokenized));
    constexpr size_t maxPromptTokens = 1800;
    if (tokens.size() > maxPromptTokens) {
        tokens.erase(
            tokens.begin() + 1,
            tokens.end() - static_cast<std::ptrdiff_t>(maxPromptTokens - 1)
        );
    }
    const int nPrompt = static_cast<int>(tokens.size());

    llama_context_params contextParams = llama_context_default_params();
    const int maxTokens = std::clamp(static_cast<int>(maxTokensValue), 16, 192);
    contextParams.n_ctx = std::min(state->contextSize, static_cast<uint32_t>(nPrompt + maxTokens + 8));
    contextParams.n_batch = static_cast<uint32_t>(std::max(1, nPrompt));
    contextParams.n_threads = 3;
    contextParams.n_threads_batch = 3;
    llama_context * ctx = llama_init_from_model(state->model, contextParams);
    if (!ctx) return env->NewStringUTF("تعذر إنشاء سياق النموذج؛ قد لا تكفي ذاكرة الهاتف.");

    llama_sampler * sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    llama_batch_ext * batch = llama_batch_ext_init(ctx);
    std::string output;
    int32_t position = 0;
    int status = 0;

    for (size_t i = 0; i < tokens.size(); ++i) {
        if (!addToken(batch, tokens[i], position++, i + 1 == tokens.size())) {
            status = -1;
            break;
        }
    }
    if (status == 0) status = llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch);

    for (int i = 0; status == 0 && i < maxTokens; ++i) {
        const llama_token next = llama_sampler_sample(sampler, ctx, -1);
        if (llama_vocab_is_eog(vocab, next)) break;
        char piece[512];
        const int pieceSize = llama_token_to_piece(vocab, next, piece, sizeof(piece), 0, true);
        if (pieceSize > 0) output.append(piece, static_cast<size_t>(pieceSize));
        llama_batch_ext_clear(batch);
        if (!addToken(batch, next, position++, true)) {
            status = -1;
            break;
        }
        status = llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
    }

    llama_batch_ext_free(batch);
    llama_sampler_free(sampler);
    llama_free(ctx);
    if (status != 0 && output.empty()) {
        return env->NewStringUTF("واجه النموذج المحلي مشكلة أثناء التحليل. جرّب سؤالاً أقصر.");
    }
    return env->NewStringUTF(output.empty() ? "لم ينتج النموذج إجابة." : output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_casper_app_data_LocalInferenceEngine_nativeReleaseModel(
        JNIEnv *, jobject, jlong handle) {
    auto * state = reinterpret_cast<CasperModel *>(handle);
    if (!state) return;
    if (state->model) llama_model_free(state->model);
    delete state;
}
