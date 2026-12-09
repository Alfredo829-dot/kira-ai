// Kira AI: puente JNI mínimo a llama.cpp (MIT). Sin plantillas: Java arma el prompt ChatML.
#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <chrono>
#include <mutex>
#include <atomic>
#include "llama.h"

#define TAG "KiraLM"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static llama_model *g_model = nullptr;
static llama_context *g_ctx = nullptr;
static llama_batch g_batch; static bool g_batch_ok = false;
static std::vector<llama_token> g_cache;   // tokens que ya están en el KV
static int g_nctx = 2048;
static std::atomic<bool> g_stop{false};
static std::mutex g_mu;
static double g_pp_tps = 0, g_tg_tps = 0; static int g_pp_n = 0, g_tg_n = 0, g_reused = 0;

static void log_cb(enum ggml_log_level lvl, const char *t, void *) { if (lvl >= GGML_LOG_LEVEL_WARN) __android_log_print(ANDROID_LOG_WARN, TAG, "%s", t); }

static void bclear() { g_batch.n_tokens = 0; }
static void badd(llama_token id, llama_pos pos, bool out) { int i = g_batch.n_tokens++; g_batch.token[i] = id; g_batch.pos[i] = pos; g_batch.n_seq_id[i] = 1; g_batch.seq_id[i][0] = 0; g_batch.logits[i] = out; }
static std::string piece(const llama_vocab *v, llama_token t) { char b[256]; int n = llama_token_to_piece(v, t, b, sizeof b, 0, false); if (n < 0) return ""; return std::string(b, n); }
static jbyteArray bytes(JNIEnv *e, const std::string &s) {
    jbyteArray a = e->NewByteArray((jsize) s.size()); if (a) e->SetByteArrayRegion(a, 0, (jsize) s.size(), (const jbyte *) s.data()); return a;
}
// largo del prefijo que son caracteres UTF-8 completos
static size_t utf8_complete(const std::string &s) {
    size_t n = s.size(), i = n; int back = 0;
    while (i > 0 && back < 4) { unsigned char c = s[i - 1]; if ((c & 0xC0) == 0x80) { i--; back++; continue; }
        int need = (c & 0x80) == 0 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3 : (c & 0xF8) == 0xF0 ? 4 : 1;
        return (n - (i - 1)) >= (size_t) need ? n : i - 1; }
    return n;
}

extern "C" JNIEXPORT jint JNICALL Java_com_kiraai_app_Llm_nLoad(JNIEnv *env, jclass, jstring jpath, jint nctx, jint threads) {
    std::lock_guard<std::mutex> lk(g_mu);
    llama_log_set(log_cb, nullptr);
    static bool inited = false; if (!inited) { llama_backend_init(); inited = true; }
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; } if (g_model) { llama_model_free(g_model); g_model = nullptr; } g_cache.clear();
    const char *p = env->GetStringUTFChars(jpath, nullptr);
    llama_model_params mp = llama_model_default_params();
    g_model = llama_model_load_from_file(p, mp); env->ReleaseStringUTFChars(jpath, p);
    if (!g_model) return 1;
    llama_context_params cp = llama_context_default_params();
    g_nctx = nctx; cp.n_ctx = nctx; cp.n_batch = 256; cp.n_ubatch = 256; cp.n_threads = threads; cp.n_threads_batch = threads;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) { llama_model_free(g_model); g_model = nullptr; return 2; }
    if (g_batch_ok) llama_batch_free(g_batch); g_batch = llama_batch_init(256, 0, 1); g_batch_ok = true;
    LOGI("modelo cargado, n_ctx=%d threads=%d", nctx, threads);
    return 0;
}

extern "C" JNIEXPORT void JNICALL Java_com_kiraai_app_Llm_nFree(JNIEnv *, jclass) {
    g_stop = true; std::lock_guard<std::mutex> lk(g_mu);
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; } if (g_model) { llama_model_free(g_model); g_model = nullptr; } g_cache.clear();
}
extern "C" JNIEXPORT void JNICALL Java_com_kiraai_app_Llm_nStop(JNIEnv *, jclass) { g_stop = true; }
extern "C" JNIEXPORT jstring JNICALL Java_com_kiraai_app_Llm_nStats(JNIEnv *env, jclass) {
    char b[200]; snprintf(b, sizeof b, "prompt %d tok (%d reusados) a %.1f tok/s · generó %d tok a %.1f tok/s", g_pp_n, g_reused, g_pp_tps, g_tg_n, g_tg_tps);
    return env->NewStringUTF(b);
}
extern "C" JNIEXPORT jstring JNICALL Java_com_kiraai_app_Llm_nInfo(JNIEnv *env, jclass) { return env->NewStringUTF(llama_print_system_info()); }

// devuelve bytes UTF-8 del texto generado, o null si hubo error (nErr tiene el motivo)
static std::string g_err;
extern "C" JNIEXPORT jstring JNICALL Java_com_kiraai_app_Llm_nErr(JNIEnv *env, jclass) { return env->NewStringUTF(g_err.c_str()); }

extern "C" JNIEXPORT jbyteArray JNICALL Java_com_kiraai_app_Llm_nGen(JNIEnv *env, jclass, jstring jprompt, jint maxTok, jfloat temp, jfloat topP, jint topK, jfloat rep, jobject cb) {
    std::lock_guard<std::mutex> lk(g_mu); g_err.clear();
    if (!g_ctx) { g_err = "sin modelo"; return nullptr; }
    g_stop = false;
    jclass cc = env->GetObjectClass(cb); jmethodID onTok = env->GetMethodID(cc, "onToken", "([B)Z");
    const char *cp = env->GetStringUTFChars(jprompt, nullptr); std::string prompt(cp); env->ReleaseStringUTFChars(jprompt, cp);
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> toks(prompt.size() + 16);
    int n = llama_tokenize(vocab, prompt.c_str(), (int) prompt.size(), toks.data(), (int) toks.size(), false, true);
    if (n < 0) { toks.resize(-n); n = llama_tokenize(vocab, prompt.c_str(), (int) prompt.size(), toks.data(), (int) toks.size(), false, true); }
    if (n <= 0) { g_err = "no tokenizó"; return nullptr; }
    toks.resize(n);
    if (n + maxTok + 8 > g_nctx) { g_err = "prompt muy largo (" + std::to_string(n) + ")"; return nullptr; }
    // reutiliza el prefijo que ya está en el KV
    size_t c = 0; while (c < g_cache.size() && c < toks.size() && g_cache[c] == toks[c]) c++;
    if (c >= toks.size()) c = toks.size() - 1;
    if (c < g_cache.size()) { if (!llama_memory_seq_rm(llama_get_memory(g_ctx), 0, (llama_pos) c, -1)) { llama_memory_clear(llama_get_memory(g_ctx), false); c = 0; } }
    g_cache.resize(c); g_reused = (int) c;
    auto t0 = std::chrono::steady_clock::now();
    const int B = 256;
    for (size_t i = c; i < toks.size(); i += B) {
        size_t m = std::min((size_t) B, toks.size() - i);
        bclear();
        for (size_t j = 0; j < m; j++) badd(toks[i + j], (llama_pos) (i + j), i + j == toks.size() - 1);
        if (llama_decode(g_ctx, g_batch) != 0) { g_err = "falló decode (prompt)"; g_cache.clear(); return nullptr; }
        for (size_t j = 0; j < m; j++) g_cache.push_back(toks[i + j]);
        if (g_stop) { g_err = "detenido"; return nullptr; }
    }
    auto t1 = std::chrono::steady_clock::now();
    g_pp_n = (int) (toks.size() - c); double dt = std::chrono::duration<double>(t1 - t0).count(); g_pp_tps = dt > 0 ? g_pp_n / dt : 0;
    llama_sampler *smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 96, rep, 0.0f, 0.0f));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(topK));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(topP, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.04f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist((uint32_t) std::chrono::steady_clock::now().time_since_epoch().count()));
    for (size_t i = (toks.size() > 96 ? toks.size() - 96 : 0); i < toks.size(); i++) llama_sampler_accept(smpl, toks[i]);
    std::string out, pend; int pos = (int) toks.size(); int gen = 0;
    auto t2 = std::chrono::steady_clock::now();
    while (gen < maxTok && pos < g_nctx - 2 && !g_stop) {
        llama_token id = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, id)) { bclear(); badd(id, pos, true); llama_decode(g_ctx, g_batch); g_cache.push_back(id); break; }
        pend += piece(vocab, id);
        size_t ok = utf8_complete(pend);
        if (ok > 0) { std::string chunk = pend.substr(0, ok); pend.erase(0, ok); out += chunk;
            jbyteArray ba = bytes(env, chunk); jboolean go = env->CallBooleanMethod(cb, onTok, ba); env->DeleteLocalRef(ba); if (!go) g_stop = true; }
        bclear(); badd(id, pos, true);
        if (llama_decode(g_ctx, g_batch) != 0) { g_err = "falló decode"; break; }
        g_cache.push_back(id); pos++; gen++;
    }
    auto t3 = std::chrono::steady_clock::now();
    g_tg_n = gen; double d2 = std::chrono::duration<double>(t3 - t2).count(); g_tg_tps = d2 > 0 ? gen / d2 : 0;
    llama_sampler_free(smpl);
    return bytes(env, out);
}
