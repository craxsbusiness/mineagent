#include <android/log.h>
#include <jni.h>
#include <unistd.h>
#include <cmath>
#include <iomanip>
#include <sstream>
#include <string>
#include <vector>

#include <sampling.h>
#include "llama.h"
#include "chat.h"
#include "common.h"

#include "logging.h"

// ---------------------------------------------------------------------------
// Tunables. Spec: context 1024 (bump to 2048 after testing), max gen 256,
// temp 0.7, top-p 0.9, conservative thread count, one active inference session.
// ---------------------------------------------------------------------------
constexpr int   CC_CONTEXT_SIZE          = 1024;
constexpr int   CC_MAX_TOKENS_PER_PROMPT = 256;
constexpr float CC_SAMPLER_TEMP          = 0.7f;
constexpr float CC_SAMPLER_TOP_P         = 0.9f;
constexpr int   CC_THREADS_MIN          = 2;
constexpr int   CC_THREADS_MAX          = 4;
constexpr int   CC_THREADS_HEADROOM     = 2;
constexpr int   CC_OVERFLOW_HEADROOM    = 4;
constexpr int   CC_BATCH_SIZE           = 256;

static llama_model *g_model = nullptr;
static llama_context *g_context = nullptr;
static common_batch g_batch;
static common_chat_templates_ptr g_chat_templates;
static common_sampler *g_sampler = nullptr;

// Long-term chat state
static std::vector<common_chat_msg> cc_chat_msgs;
static llama_pos cc_system_prompt_position = 0;
static llama_pos cc_current_position = 0;

// Short-term generation state
static llama_pos cc_stop_generation_position = 0;
static std::string cc_cached_token_chars;
static std::ostringstream cc_assistant_ss;

static void cc_reset_short_term_states() {
    cc_stop_generation_position = 0;
    cc_cached_token_chars.clear();
    cc_assistant_ss.str("");
}

static void cc_reset_long_term_states(const bool clear_kv_cache = true) {
    cc_chat_msgs.clear();
    cc_system_prompt_position = 0;
    cc_current_position = 0;
    if (clear_kv_cache) {
        llama_memory_clear(llama_get_memory(g_context), false);
    }
}

// Discard the older half of tokens appended after the system prompt so the
// context window can be reused for longer conversations.
static void cc_shift_context() {
    const int n_discard = (cc_current_position - cc_system_prompt_position) / 2;
    LOGi("%s: shifting context, discarding %d tokens", __func__, n_discard);
    llama_memory_seq_rm(llama_get_memory(g_context), 0,
                        cc_system_prompt_position, cc_system_prompt_position + n_discard);
    llama_memory_seq_add(llama_get_memory(g_context), 0,
                         cc_system_prompt_position + n_discard, cc_current_position, -n_discard);
    cc_current_position -= n_discard;
    // Positions moved back by n_discard; the stop position must follow or a
    // shift during generation would silently extend the token budget.
    cc_stop_generation_position -= n_discard;
}

static std::string cc_chat_add_and_format(const std::string &role, const std::string &content) {
    common_chat_msg msg;
    msg.role = role;
    msg.content = content;
    auto formatted = common_chat_format_single(g_chat_templates.get(), cc_chat_msgs, msg,
                                                role == "user", /* use_jinja */ false);
    cc_chat_msgs.push_back(msg);
    return formatted;
}

// Record whatever was generated this turn into the chat history so the model
// keeps its own (possibly partial) reply as context for later turns. Safe to
// call more than once: it is a no-op once short-term state has been reset.
static void cc_finalize_generation() {
    const std::string partial = cc_assistant_ss.str();
    if (!partial.empty()) {
        cc_chat_add_and_format("assistant", partial);
    }
    cc_reset_short_term_states();
}

static int cc_decode_tokens_in_batches(llama_context *context, common_batch &batch,
                                       const llama_tokens &tokens, const llama_pos start_pos,
                                       const bool compute_last_logit = false) {
    for (int i = 0; i < (int) tokens.size(); i += CC_BATCH_SIZE) {
        const int cur_batch_size = std::min((int) tokens.size() - i, CC_BATCH_SIZE);
        batch.clear();

        if (start_pos + i + cur_batch_size >= CC_CONTEXT_SIZE - CC_OVERFLOW_HEADROOM) {
            LOGw("%s: batch won't fit, shifting context", __func__);
            cc_shift_context();
        }

        for (int j = 0; j < cur_batch_size; j++) {
            const llama_token token_id = tokens[i + j];
            const llama_pos position = start_pos + i + j;
            const bool want_logit = compute_last_logit && (i + j == (int) tokens.size() - 1);
            batch.add(token_id, position, 0, want_logit);
        }

        if (llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
            LOGe("%s: llama_process failed", __func__);
            return 1;
        }
    }
    return 0;
}

static llama_context *cc_init_context(llama_model *model, const int n_ctx) {
    if (!model) {
        LOGe("%s: model cannot be null", __func__);
        return nullptr;
    }

    int n_threads = (int) sysconf(_SC_NPROCESSORS_ONLN) - CC_THREADS_HEADROOM;
    n_threads = std::max(CC_THREADS_MIN, std::min(CC_THREADS_MAX, n_threads));
    LOGi("%s: using %d threads", __func__, n_threads);

    const int trained_ctx = llama_model_n_ctx_train(model);
    if (n_ctx > trained_ctx) {
        LOGw("%s: model trained with %d ctx; using %d", __func__, trained_ctx, n_ctx);
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = n_ctx;
    ctx_params.n_batch = CC_BATCH_SIZE;
    ctx_params.n_ubatch = CC_BATCH_SIZE;
    ctx_params.n_threads = n_threads;
    ctx_params.n_threads_batch = n_threads;

    auto *context = llama_init_from_model(model, ctx_params);
    if (context == nullptr) {
        LOGe("%s: llama_init_from_model returned null", __func__);
    }
    // Clear any partial state on failure
    if (context == nullptr) {
        g_model = nullptr;
        g_sampler = nullptr;
        g_batch = common_batch();
        g_chat_templates.reset();
    }
    return context;
}

static common_sampler *cc_new_sampler() {
    if (!g_model) {
        LOGe("%s: model is null when creating sampler", __func__);
        return nullptr;
    }
    common_params_sampling sp;
    sp.temp = CC_SAMPLER_TEMP;
    sp.top_p = CC_SAMPLER_TOP_P;
    return common_sampler_init(g_model, sp);
}

static bool cc_is_valid_utf8(const char *s) {
    if (!s) return true;
    const auto *b = (const unsigned char *) s;
    while (*b != 0x00) {
        int num;
        if ((*b & 0x80) == 0x00) num = 1;
        else if ((*b & 0xE0) == 0xC0) num = 2;
        else if ((*b & 0xF0) == 0xE0) num = 3;
        else if ((*b & 0xF8) == 0xF0) num = 4;
        else return false;
        b += 1;
        for (int i = 1; i < num; ++i) {
            if ((*b & 0xC0) != 0x80) return false;
            b += 1;
        }
    }
    return true;
}

// ---------------------------------------------------------------------------
// JNI entry points (com.currychawal.engine.InferenceEngineImpl)
// ---------------------------------------------------------------------------

extern "C"
JNIEXPORT void JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeInit(JNIEnv *env, jobject, jstring jlibDir) {
    if (!jlibDir) {
        LOGe("%s: libDir is null", __func__);
        return;
    }
    llama_log_set(cc_android_log_callback, nullptr);
    const auto *libDir = env->GetStringUTFChars(jlibDir, nullptr);
    if (!libDir) {
        LOGe("%s: OOM getting libDir string", __func__);
        return;
    }
    LOGi("%s: loading backends from %s", __func__, libDir);
    ggml_backend_load_all_from_path(libDir);
    env->ReleaseStringUTFChars(jlibDir, libDir);
    llama_backend_init();
    LOGi("%s: backends initialized", __func__);
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeLoad(JNIEnv *env, jobject, jstring jmodelPath) {
    if (!jmodelPath) {
        LOGe("%s: modelPath is null", __func__);
        return 1;
    }
    llama_model_params params = llama_model_default_params();
    const auto *modelPath = env->GetStringUTFChars(jmodelPath, nullptr);
    if (!modelPath) {
        LOGe("%s: OOM getting modelPath string", __func__);
        return 1;
    }
    LOGd("%s: loading model %s", __func__, modelPath);
    auto *model = llama_model_load_from_file(modelPath, params);
    env->ReleaseStringUTFChars(jmodelPath, modelPath);
    if (!model) return 1;
    g_model = model;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativePrepare(JNIEnv *, jobject) {
    if (!g_model) {
        LOGe("%s: model is null in prepare", __func__);
        return 1;
    }
    auto *context = cc_init_context(g_model, CC_CONTEXT_SIZE);
    if (!context) return 1;
    g_context = context;
    g_batch = common_batch(g_context);
    g_chat_templates = common_chat_templates_init(g_model, "");
    if (!g_chat_templates) {
        LOGe("%s: failed to init chat templates", __func__);
        llama_free(context);
        g_context = nullptr;
        return 1;
    }
    g_sampler = cc_new_sampler();
    if (!g_sampler) {
        LOGe("%s: failed to init sampler", __func__);
        g_chat_templates.reset();
        g_batch = common_batch();
        llama_free(context);
        g_context = nullptr;
        return 1;
    }
    return 0;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeSystemInfo(JNIEnv *env, jobject) {
    return env->NewStringUTF(llama_print_system_info());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeBenchModel(JNIEnv *env, jobject,
                                                          jint pp, jint tg, jint pl, jint nr) {
    auto *context = cc_init_context(g_model, pp);
    if (!context) {
        const char *err = "Failed to init context; benchmark aborted.";
        return env->NewStringUTF(err);
    }

    double pp_avg = 0, tg_avg = 0, pp_std = 0, tg_std = 0;
    for (int nri = 0; nri < nr; nri++) {
        common_batch batch(context);
        for (int i = 0; i < pp; i++) batch.add(0, i, 0, false);
        batch.set_output(batch.size() - 1, true);
        llama_memory_clear(llama_get_memory(context), false);

        const auto t_pp_start = ggml_time_us();
        llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch.get());
        const auto t_pp_end = ggml_time_us();

        llama_memory_clear(llama_get_memory(context), false);
        const auto t_tg_start = ggml_time_us();
        for (int i = 0; i < tg; i++) {
            batch.clear();
            for (int j = 0; j < pl; j++) batch.add(0, i, j, true);
            llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch.get());
        }
        const auto t_tg_end = ggml_time_us();
        llama_memory_clear(llama_get_memory(context), false);

        const double t_pp = double(t_pp_end - t_pp_start) / 1e6;
        const double t_tg = double(t_tg_end - t_tg_start) / 1e6;
        const double speed_pp = double(pp) / t_pp;
        const double speed_tg = double(pl * tg) / t_tg;
        pp_avg += speed_pp;
        tg_avg += speed_tg;
        pp_std += speed_pp * speed_pp;
        tg_std += speed_tg * speed_tg;
    }

    llama_free(context);
    pp_avg /= nr;
    tg_avg /= nr;
    if (nr > 1) {
        pp_std = sqrt(pp_std / double(nr - 1) - pp_avg * pp_avg * double(nr) / double(nr - 1));
        tg_std = sqrt(tg_std / double(nr - 1) - tg_avg * tg_avg * double(nr) / double(nr - 1));
    } else {
        pp_std = tg_std = 0;
    }

    char desc[128];
    llama_model_desc(g_model, desc, sizeof(desc));
    std::ostringstream out;
    out << std::setprecision(3);
    out << "| model | pp " << pp << " " << pp_avg << " t/s | tg " << tg << " "
        << tg_avg << " t/s | " << desc << " |\n";
    return env->NewStringUTF(out.str().c_str());
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeProcessSystemPrompt(JNIEnv *env, jobject,
                                                                   jstring jSystemPrompt) {
    if (!g_model || !g_context || !g_sampler) {
        LOGe("%s: engine is not prepared", __func__);
        return 1;
    }
    if (!jSystemPrompt) {
        LOGe("%s: system prompt is null", __func__);
        return 1;
    }
    cc_reset_long_term_states();
    cc_reset_short_term_states();

    const auto *sp = env->GetStringUTFChars(jSystemPrompt, nullptr);
    if (!sp) {
        LOGe("%s: OOM getting system prompt string", __func__);
        return 1;
    }
    std::string formatted(sp);
    const bool has_template = common_chat_templates_was_explicit(g_chat_templates.get());
    if (has_template) {
        formatted = cc_chat_add_and_format("system", sp);
    }
    env->ReleaseStringUTFChars(jSystemPrompt, sp);

    const auto system_tokens = common_tokenize(g_context, formatted, has_template, has_template);
    const int max_batch = CC_CONTEXT_SIZE - CC_OVERFLOW_HEADROOM;
    if ((int) system_tokens.size() > max_batch) {
        LOGe("%s: system prompt too long (%d tokens, max %d)", __func__,
             (int) system_tokens.size(), max_batch);
        return 1;
    }
    if (cc_decode_tokens_in_batches(g_context, g_batch, system_tokens, cc_current_position)) {
        return 2;
    }
    cc_system_prompt_position = cc_current_position = (llama_pos) system_tokens.size();
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeProcessUserPrompt(JNIEnv *env, jobject,
                                                                 jstring jUserPrompt, jint nPredict) {
    if (!g_model || !g_context || !g_sampler) {
        LOGe("%s: engine is not prepared", __func__);
        return 1;
    }
    if (!jUserPrompt) {
        LOGe("%s: user prompt is null", __func__);
        return 1;
    }
    cc_reset_short_term_states();

    const auto *up = env->GetStringUTFChars(jUserPrompt, nullptr);
    if (!up) {
        LOGe("%s: OOM getting user prompt string", __func__);
        return 1;
    }
    std::string formatted(up);
    const bool has_template = common_chat_templates_was_explicit(g_chat_templates.get());
    if (has_template) {
        formatted = cc_chat_add_and_format("user", up);
    }
    env->ReleaseStringUTFChars(jUserPrompt, up);

    auto user_tokens = common_tokenize(g_context, formatted, has_template, has_template);
    const int max_batch = CC_CONTEXT_SIZE - CC_OVERFLOW_HEADROOM;
    if ((int) user_tokens.size() > max_batch) {
        user_tokens.resize(max_batch);
    }

    if (cc_decode_tokens_in_batches(g_context, g_batch, user_tokens, cc_current_position, true)) {
        return 2;
    }

    const int n = (int) user_tokens.size();
    cc_current_position += n;
    cc_stop_generation_position = cc_current_position + nPredict;
    return 0;
}

extern "C"
JNIEXPORT jbyteArray JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeGenerateNextTokenBytes(JNIEnv *env, jobject) {
    if (cc_current_position >= CC_CONTEXT_SIZE - CC_OVERFLOW_HEADROOM) {
        cc_shift_context();
    }
    if (cc_current_position >= cc_stop_generation_position) {
        LOGw("%s: stop position reached", __func__);
        cc_finalize_generation();
        return nullptr;
    }

    if (!g_sampler) {
        LOGe("%s: sampler is null", __func__);
        return nullptr;
    }
    if (!g_context || !g_model) {
        LOGe("%s: context or model is null", __func__);
        return nullptr;
    }

    const auto new_token = common_sampler_sample(g_sampler, g_context, -1);
    common_sampler_accept(g_sampler, new_token, true);

    g_batch.clear();
    g_batch.add(new_token, cc_current_position, 0, true);
    if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
        LOGe("%s: llama_process failed for generated token", __func__);
        return nullptr;
    }
    cc_current_position++;

    if (llama_vocab_is_eog(llama_model_get_vocab(g_model), new_token)) {
        LOGd("%s: EOG token %d", __func__, new_token);
        cc_finalize_generation();
        return nullptr;
    }

    const std::string token_piece = common_token_to_piece(g_context, new_token);
    cc_assistant_ss << token_piece;
    cc_cached_token_chars += token_piece;

    // Return the raw token bytes (not yet decoded as UTF-8)
    // The Kotlin layer buffers and decodes to avoid split UTF-8 issues
    if (cc_cached_token_chars.empty()) {
        return nullptr;
    }

    jbyteArray result = env->NewByteArray(cc_cached_token_chars.size());
    if (!result) {
        LOGe("%s: OOM creating byte array", __func__);
        cc_cached_token_chars.clear();
        return nullptr;
    }
    env->SetByteArrayRegion(result, 0, cc_cached_token_chars.size(),
                            reinterpret_cast<const jbyte*>(cc_cached_token_chars.data()));
    cc_cached_token_chars.clear();
    return result;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeFinalizeGeneration(JNIEnv *, jobject) {
    cc_finalize_generation();
}

extern "C"
JNIEXPORT void JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeUnload(JNIEnv *, jobject) {
    cc_reset_long_term_states();
    cc_reset_short_term_states();
    common_sampler_free(g_sampler);
    g_sampler = nullptr;
    g_chat_templates.reset();
    g_batch = common_batch();
    llama_free(g_context);
    g_context = nullptr;
    llama_model_free(g_model);
    g_model = nullptr;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_currychawal_engine_InferenceEngineImpl_nativeShutdown(JNIEnv *, jobject) {
    llama_backend_free();
}
