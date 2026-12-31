/* JNI bridge between Dalil's Kotlin code and tinyasr (Apache-2.0, https://github.com/dkaraush/tinyasr).
 *
 * It is a thin layer on purpose: every function here is one tinyasr C call plus the Java types around it, so the
 * Kotlin side owns the streaming logic and the library owns the recognition. The library is built as its own
 * cdylib (libtinyasr.so) and this file is compiled against include/tinyasr.h and linked to it, which is why
 * Dalil loads both libraries, tinyasr first.
 *
 * Errors are thrown as IllegalStateException with the library's own reason, never a silent null: a model that
 * failed to load has to say why in the log and on the screen.
 */
#define _GNU_SOURCE

#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "tinyasr.h"

#define DALIL_JNI(name) Java_com_youssefhossam_dalil_TinyAsr_##name

/* The reason a load or a session failed, as a Java exception. */
static void throw_state(JNIEnv *env, const char *message) {
    jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (cls == NULL) return;
    (*env)->ThrowNew(env, cls, (message != NULL && message[0] != 0) ? message : "tinyasr failed");
}

static void throw_oom(JNIEnv *env) {
    jclass cls = (*env)->FindClass(env, "java/lang/OutOfMemoryError");
    if (cls != NULL) (*env)->ThrowNew(env, cls, "tinyasr: out of memory");
}

/* A Java string as C UTF-8, released by the caller. NULL for a null string. */
static const char *get_str(JNIEnv *env, jstring s) {
    return (s == NULL) ? NULL : (*env)->GetStringUTFChars(env, s, NULL);
}

static void free_str(JNIEnv *env, jstring s, const char *c) {
    if (s != NULL && c != NULL) (*env)->ReleaseStringUTFChars(env, s, c);
}

/* The library's JSON answer, copied into a Java string before the next call can overwrite it. */
static jstring take_json(JNIEnv *env, const char *json) {
    if (json == NULL) return NULL;
    return (*env)->NewStringUTF(env, json);
}

JNIEXPORT jint JNICALL DALIL_JNI(nativeVersion)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    return (jint)tinyasr_version();
}

JNIEXPORT jint JNICALL DALIL_JNI(nativeChunkMs)(JNIEnv *env, jobject self, jlong models) {
    (void)env;
    (void)self;
    return (jint)tinyasr_chunk_ms((const tinyasr_models *)(intptr_t)models);
}

/* Load the recogniser and the VAD from disk. Returns the handle, or 0 with the reason thrown. */
JNIEXPORT jlong JNICALL DALIL_JNI(nativeLoadModels)(JNIEnv *env, jobject self, jstring asr_path, jstring vad_path) {
    (void)self;
    char err[512];
    err[0] = 0;
    const char *asr = get_str(env, asr_path);
    const char *vad = get_str(env, vad_path);
    if (asr == NULL) {
        free_str(env, vad_path, vad);
        throw_state(env, "no model path");
        return 0;
    }
    tinyasr_models *models = tinyasr_load_file(asr, vad, err, sizeof err);
    free_str(env, asr_path, asr);
    free_str(env, vad_path, vad);
    if (models == NULL) {
        throw_state(env, err);
        return 0;
    }
    return (jlong)(intptr_t)models;
}

JNIEXPORT void JNICALL DALIL_JNI(nativeFreeModels)(JNIEnv *env, jobject self, jlong models) {
    (void)env;
    (void)self;
    tinyasr_free((tinyasr_models *)(intptr_t)models);
}

/* How many languages the loaded model knows, and their codes: what the settings screen shows. */
JNIEXPORT jint JNICALL DALIL_JNI(nativeLangCount)(JNIEnv *env, jobject self, jlong models) {
    (void)env;
    (void)self;
    return (jint)tinyasr_lang_count((const tinyasr_models *)(intptr_t)models);
}

JNIEXPORT jstring JNICALL DALIL_JNI(nativeLang)(JNIEnv *env, jobject self, jlong models, jint index) {
    (void)self;
    const char *code = tinyasr_lang((const tinyasr_models *)(intptr_t)models, (uint32_t)index);
    return (code == NULL) ? NULL : (*env)->NewStringUTF(env, code);
}

JNIEXPORT void JNICALL DALIL_JNI(nativeSetThreads)(JNIEnv *env, jobject self, jlong models, jint threads) {
    (void)env;
    (void)self;
    tinyasr_set_threads((tinyasr_models *)(intptr_t)models, threads > 0 ? (uint32_t)threads : 0);
}

/*
 * Pin the calling thread to the fastest cores and return how many there are, exactly as the library's header
 * recommends for Android: the extra threads it starts inherit this thread's affinity, so recognition runs on the
 * big cores instead of being spread over cores of different speeds. 0 means "could not tell" (nothing pinned).
 */
JNIEXPORT jint JNICALL DALIL_JNI(nativePinToBigCores)(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    int capacity[CPU_SETSIZE];
    int n = 0;
    int max = 0;
    int big = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) break;
        if (fscanf(f, "%d", &capacity[n]) != 1) capacity[n] = 0;
        fclose(f);
        if (capacity[n] > max) max = capacity[n];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (max > 0 && capacity[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0 && sched_setaffinity(0, sizeof set, &set) != 0) return 0;
    return big;
}

JNIEXPORT jlong JNICALL DALIL_JNI(nativeSessionNew)(JNIEnv *env, jobject self, jlong models, jstring lang, jint beam,
                                                   jboolean low_cpu) {
    (void)self;
    char err[512];
    err[0] = 0;
    const char *code = get_str(env, lang);
    if (code == NULL) {
        throw_state(env, "no language");
        return 0;
    }
    tinyasr_session *s = tinyasr_session_new((const tinyasr_models *)(intptr_t)models, code, NULL,
                                             beam > 0 ? (uint32_t)beam : 0, low_cpu ? 1 : 0, err, sizeof err);
    free_str(env, lang, code);
    if (s == NULL) {
        throw_state(env, err);
        return 0;
    }
    return (jlong)(intptr_t)s;
}

/* The commands Dalil listens for, as exact phrases, so «كام الساعة» is biased as one phrase and not as two words. */
JNIEXPORT void JNICALL DALIL_JNI(nativeSessionSetPhrases)(JNIEnv *env, jobject self, jlong session, jobjectArray phrases,
                                                          jfloat score) {
    (void)self;
    if (session == 0) return;
    jsize count = (phrases == NULL) ? 0 : (*env)->GetArrayLength(env, phrases);
    if (count <= 0) {
        tinyasr_session_set_phrases((tinyasr_session *)(intptr_t)session, NULL, 0, score);
        return;
    }
    const char **list = (const char **)calloc((size_t)count, sizeof(char *));
    jstring *items = (jstring *)calloc((size_t)count, sizeof(jstring));
    if (list == NULL || items == NULL) {
        free(list);
        free(items);
        throw_oom(env);
        return;
    }
    jsize kept = 0;
    for (jsize i = 0; i < count; i++) {
        jstring item = (jstring)(*env)->GetObjectArrayElement(env, phrases, i);
        if (item == NULL) continue;
        const char *text = (*env)->GetStringUTFChars(env, item, NULL);
        if (text == NULL) {
            (*env)->DeleteLocalRef(env, item);
            continue;
        }
        if (text[0] != 0) {
            list[kept] = text;
            items[kept] = item;
            kept++;
        } else {
            (*env)->ReleaseStringUTFChars(env, item, text);
            (*env)->DeleteLocalRef(env, item);
        }
    }
    /* The library copies what it keeps into its own graph, so the Java strings can go right after the call. */
    tinyasr_session_set_phrases((tinyasr_session *)(intptr_t)session, list, (size_t)kept, score);
    for (jsize i = 0; i < kept; i++) {
        (*env)->ReleaseStringUTFChars(env, items[i], list[i]);
        (*env)->DeleteLocalRef(env, items[i]);
    }
    free(list);
    free(items);
}

JNIEXPORT jstring JNICALL DALIL_JNI(nativeSessionPush)(JNIEnv *env, jobject self, jlong session, jfloatArray pcm,
                                                       jint count) {
    (void)self;
    if (session == 0 || pcm == NULL || count <= 0) return NULL;
    jsize available = (*env)->GetArrayLength(env, pcm);
    if (count > available) count = available;
    jfloat *samples = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (samples == NULL) return NULL;
    const char *json = tinyasr_session_push((tinyasr_session *)(intptr_t)session, samples, (size_t)count);
    jstring out = take_json(env, json);
    (*env)->ReleaseFloatArrayElements(env, pcm, samples, JNI_ABORT);
    return out;
}

JNIEXPORT jstring JNICALL DALIL_JNI(nativeSessionFinish)(JNIEnv *env, jobject self, jlong session) {
    (void)self;
    if (session == 0) return NULL;
    return take_json(env, tinyasr_session_finish((tinyasr_session *)(intptr_t)session));
}

JNIEXPORT void JNICALL DALIL_JNI(nativeSessionFree)(JNIEnv *env, jobject self, jlong session) {
    (void)env;
    (void)self;
    if (session != 0) tinyasr_session_free((tinyasr_session *)(intptr_t)session);
}
