// JNI bridge for app.luma.music.playback.HqStretch: music-quality time-stretch and pitch-shift
// (Signalsmith Stretch, MIT licence) for Shir Player's speed and pitch controls.
#include <jni.h>
#include "lumastretch.h"

static LumaStretch *S(jlong h) { return reinterpret_cast<LumaStretch *>(h); }

extern "C" {

JNIEXPORT jlong JNICALL Java_app_luma_music_playback_HqStretch_nCreate(JNIEnv *, jclass, jint channels, jint rate, jint sound) {
    return reinterpret_cast<jlong>(new LumaStretch(channels, rate, sound));
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nDestroy(JNIEnv *, jclass, jlong h) {
    delete S(h);
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nReset(JNIEnv *, jclass, jlong h) {
    S(h)->reset();
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nSetTranspose(JNIEnv *, jclass, jlong h, jfloat factor) {
    S(h)->setTranspose(factor);
}

JNIEXPORT jint JNICALL Java_app_luma_music_playback_HqStretch_nSeekLength(JNIEnv *, jclass, jlong h, jfloat rate) {
    return S(h)->seekLength(rate);
}

JNIEXPORT jint JNICALL Java_app_luma_music_playback_HqStretch_nTailLength(JNIEnv *, jclass, jlong h, jfloat rate) {
    return (jint) lrint(S(h)->inputLatency() / rate) + S(h)->outputLatency();
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nOutputSeek(JNIEnv *env, jclass, jlong h, jshortArray in, jint frames) {
    jshort *p = env->GetShortArrayElements(in, nullptr);
    S(h)->outputSeek(reinterpret_cast<int16_t *>(p), frames);
    env->ReleaseShortArrayElements(in, p, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nProcess(JNIEnv *env, jclass, jlong h, jshortArray in, jint inFrames,
                                                                     jshortArray out, jint outFrames) {
    jshort *pi = env->GetShortArrayElements(in, nullptr);
    jshort *po = env->GetShortArrayElements(out, nullptr);
    S(h)->process(reinterpret_cast<int16_t *>(pi), inFrames, reinterpret_cast<int16_t *>(po), outFrames);
    env->ReleaseShortArrayElements(in, pi, JNI_ABORT);
    env->ReleaseShortArrayElements(out, po, 0);
}

JNIEXPORT void JNICALL Java_app_luma_music_playback_HqStretch_nFlush(JNIEnv *env, jclass, jlong h, jshortArray out, jint outFrames, jfloat rate) {
    jshort *po = env->GetShortArrayElements(out, nullptr);
    S(h)->flush(reinterpret_cast<int16_t *>(po), outFrames, rate);
    env->ReleaseShortArrayElements(out, po, 0);
}

}
