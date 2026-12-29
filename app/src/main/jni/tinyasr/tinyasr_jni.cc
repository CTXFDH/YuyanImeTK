// JNI bridge for the TinyASR independent offline backend.
//
// TinyASR itself: https://github.com/dkaraush/tinyasr (GPL-3.0-or-later,
// including its model files). This bridge is a separate path from the
// onnxruntime/sherpa-onnx ASR stack and does not share native handles with it.
//
// The Rust side returns UTF-8 JSON event arrays; this layer only forwards
// those strings to Kotlin, which parses the partial/commit text. Audio is
// converted from little-endian 16-bit PCM to float32 [-1, 1], 16 kHz mono,
// the format TinyASR expects.
#include <jni.h>
#include <android/log.h>

#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "tinyasr.h"

#define LOG_TAG "TinyAsrJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Convert little-endian int16 PCM bytes to normalized [-1, 1] float samples.
std::vector<float> PcmToFloat(const jbyte *bytes, jsize n) {
    std::vector<float> out;
    if (n <= 0) return out;
    out.resize(static_cast<size_t>(n / 2));
    for (jsize i = 0; i + 1 < n; i += 2) {
        int16_t s = static_cast<int16_t>(
            static_cast<uint8_t>(bytes[i]) |
            (static_cast<uint8_t>(bytes[i + 1]) << 8));
        out[static_cast<size_t>(i / 2)] = static_cast<float>(s) / 32768.0f;
    }
    return out;
}

const char *ToCString(JNIEnv *env, jstring jstr, std::string &holder) {
    if (jstr == nullptr) return "";
    const char *c = env->GetStringUTFChars(jstr, nullptr);
    if (c == nullptr) return "";
    holder = std::string(c);
    env->ReleaseStringUTFChars(jstr, c);
    return holder.c_str();
}

}  // namespace

#ifdef __cplusplus
extern "C" {
#endif

// Load recognizer + VAD + optional paragraphing model from disk.
// Returns a models handle, or 0 on failure.
JNIEXPORT jlong JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeLoadModels(
        JNIEnv *env, jclass /*clazz*/, jstring asrPath, jstring vadPath,
        jstring paraPath) {
    std::string asrHolder, vadHolder, paraHolder;
    const char *asr = ToCString(env, asrPath, asrHolder);
    const char *vad = ToCString(env, vadPath, vadHolder);
    const char *para = ToCString(env, paraPath, paraHolder);

    char err[1024] = {0};
    tinyasr_models *models = tinyasr_load_file(asr, vad, err, sizeof err);
    if (models == nullptr) {
        LOGE("load models failed: %s", err);
        return 0;
    }

    if (para != nullptr && para[0] != '\0') {
        if (tinyasr_set_para_file(models, para, err, sizeof err) != 1) {
            LOGE("set para failed: %s", err);
            // Paragraphing is optional: continue without it.
        }
    }

    return reinterpret_cast<jlong>(models);
}

// Open a recognition session on the loaded models. Returns a session handle,
// or 0 on failure.
JNIEXPORT jlong JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeStartSession(
        JNIEnv *env, jclass /*clazz*/, jlong modelsHandle, jstring lang) {
    auto *models = reinterpret_cast<tinyasr_models *>(modelsHandle);
    if (models == nullptr) return 0;

    std::string langHolder;
    const char *langCode = ToCString(env, lang, langHolder);

    char err[1024] = {0};
    // beam=4, low_cpu=0; clock callback left null.
    tinyasr_session *session =
        tinyasr_session_new(models, langCode, nullptr, 4, 0, err, sizeof err);
    if (session == nullptr) {
        LOGE("session_new failed: %s", err);
        return 0;
    }
    return reinterpret_cast<jlong>(session);
}

// Push a chunk of 16-bit PCM. Returns the push event JSON string, or null if
// there is no event.
JNIEXPORT jstring JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativePush(
        JNIEnv *env, jclass /*clazz*/, jlong sessionHandle, jbyteArray pcm) {
    auto *session = reinterpret_cast<tinyasr_session *>(sessionHandle);
    if (session == nullptr || pcm == nullptr) return nullptr;

    jsize len = env->GetArrayLength(pcm);
    if (len <= 0) return nullptr;

    jbyte *bytes = env->GetByteArrayElements(pcm, nullptr);
    std::vector<float> samples = PcmToFloat(bytes, len);
    env->ReleaseByteArrayElements(pcm, bytes, JNI_ABORT);

    if (samples.empty()) return nullptr;

    const char *events = tinyasr_session_push(session, samples.data(), samples.size());
    if (events == nullptr || events[0] == '\0') return nullptr;
    return env->NewStringUTF(events);
}

// Finish the current session and return the final event JSON string, or null.
JNIEXPORT jstring JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeStop(
        JNIEnv *env, jclass /*clazz*/, jlong sessionHandle) {
    auto *session = reinterpret_cast<tinyasr_session *>(sessionHandle);
    if (session == nullptr) return nullptr;

    const char *events = tinyasr_session_finish(session);
    if (events == nullptr || events[0] == '\0') return nullptr;
    return env->NewStringUTF(events);
}

// Release the session handle.
JNIEXPORT void JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeReleaseSession(
        JNIEnv * /*env*/, jclass /*clazz*/, jlong sessionHandle) {
    auto *session = reinterpret_cast<tinyasr_session *>(sessionHandle);
    if (session != nullptr) tinyasr_session_free(session);
}

// Release the models handle.
JNIEXPORT void JNICALL
Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeReleaseModels(
        JNIEnv * /*env*/, jclass /*clazz*/, jlong modelsHandle) {
    auto *models = reinterpret_cast<tinyasr_models *>(modelsHandle);
    if (models != nullptr) tinyasr_free(models);
}

#ifdef __cplusplus
}
#endif
