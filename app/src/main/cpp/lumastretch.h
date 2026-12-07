// Shared core used by the JNI wrapper (and the offline test). Streams 16-bit interleaved PCM through
// Signalsmith Stretch: a high-quality (music-grade) time-stretch / pitch-shift.
#pragma once
#include "signalsmith-stretch.h"
#include <vector>
#include <cstdint>
#include <cmath>
#include <algorithm>

struct LumaStretch {
    signalsmith::stretch::SignalsmithStretch<float> s;
    int channels = 2;
    float sampleRate = 44100;
    std::vector<std::vector<float>> in, out;

    // sound: 0 Fuller (longer slices: more bass and body), 1 Balanced (Signalsmith's default), 2 Sharper (crisper drums)
    LumaStretch(int ch, int rate, int sound) : s(1234), channels(ch), sampleRate((float) rate) {
        if (sound == 1) s.presetDefault(ch, (float) rate);
        else if (sound == 2) s.configure(ch, (int) (rate * 0.08f), (int) (rate * 0.02f));
        else s.configure(ch, (int) (rate * 0.18f), (int) (rate * 0.045f));
        in.resize(ch); out.resize(ch);
    }
    void setTranspose(float factor) {
        // Tonality limit 8 kHz, as recommended for music
        s.setTransposeFactor(factor, 8000.0f / sampleRate);
    }
    void reset() { s.reset(); }
    int inputLatency() const { return s.inputLatency(); }
    int outputLatency() const { return s.outputLatency(); }
    int seekLength(float rate) { return s.outputSeekLength(rate); }

    void deinterleave(const int16_t *src, int frames) {
        for (int c = 0; c < channels; ++c) {
            auto &v = in[c]; v.resize(std::max(frames, 1));
            for (int i = 0; i < frames; ++i) v[i] = src[i * channels + c] * (1.0f / 32768.0f);
        }
    }
    void interleave(int16_t *dst, int frames) {
        for (int c = 0; c < channels; ++c) {
            const auto &v = out[c];
            for (int i = 0; i < frames; ++i) {
                float x = v[i] * 32768.0f;
                x = x > 32767.0f ? 32767.0f : (x < -32768.0f ? -32768.0f : x);
                dst[i * channels + c] = (int16_t) std::lrint(x);
            }
        }
    }
    void sizeOut(int frames) { for (auto &v : out) v.assign(std::max(frames, 1), 0.0f); }

    // Primes the stretcher so the next output lines up with the start of this input
    void outputSeek(const int16_t *src, int frames) {
        deinterleave(src, frames);
        s.outputSeek(in, frames);
    }
    void process(const int16_t *src, int inFrames, int16_t *dst, int outFrames) {
        deinterleave(src, inFrames);
        sizeOut(outFrames);
        s.process(in, inFrames, out, outFrames);
        interleave(dst, outFrames);
    }
    void flush(int16_t *dst, int outFrames, float playbackRate) {
        sizeOut(outFrames);
        s.flush(out, outFrames, playbackRate);
        interleave(dst, outFrames);
    }
};
