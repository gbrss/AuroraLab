// Salida de audio de Windows y Linux, con miniaudio (WASAPI, PulseAudio, ALSA o JACK).
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#define MINIAUDIO_IMPLEMENTATION
#define MA_NO_DECODING
#define MA_NO_ENCODING
#define MA_NO_GENERATION
#define MA_NO_RESOURCE_MANAGER
#define MA_NO_NODE_GRAPH
#define MA_NO_ENGINE
#include <miniaudio.h>

#include <mutex>
#include <string>

#include "motor_jni.h"

namespace {

class Salida {
public:
    bool abrir() {
        std::lock_guard<std::mutex> l(m_);
        soltar();
        ma_device_config c = ma_device_config_init(ma_device_type_playback);
        c.playback.format = ma_format_f32;
        c.playback.channels = 2;
        c.sampleRate = 48000;
        c.performanceProfile = ma_performance_profile_low_latency;
        c.periodSizeInMilliseconds = 8;
        c.periods = 3;
        c.noClip = MA_TRUE;
        c.dataCallback = [](ma_device*, void* salida, const void*, ma_uint32 n) { motorVivo().render(static_cast<float*>(salida), int(n)); };
        if (ma_device_init(nullptr, &c, &d_) != MA_SUCCESS) return false;
        abierta_ = true;
        motorVivo().prepararSalida(d_.sampleRate);
        ms_ = 1000.f * float(d_.playback.internalPeriodSizeInFrames * d_.playback.internalPeriods) / float(d_.playback.internalSampleRate);
        motorVivo().latenciaSalida(ms_);
        if (ma_device_start(&d_) != MA_SUCCESS) { soltar(); return false; }
        return true;
    }
    void cerrar() { std::lock_guard<std::mutex> l(m_); soltar(); }
    // "api|milisegundos|medida|frecuencia|cortes"
    std::string estado() {
        std::lock_guard<std::mutex> l(m_);
        if (!abierta_) return "";
        return std::string(ma_get_backend_name(d_.pContext->backend)) + "|" + std::to_string(ms_) + "|0|" + std::to_string(d_.playback.internalSampleRate) + "|-1";
    }
private:
    void soltar() { if (abierta_) { ma_device_uninit(&d_); abierta_ = false; } }
    std::mutex m_;
    ma_device d_{};
    bool abierta_ = false;
    float ms_ = 0;
};

Salida& salida() { static Salida s; return s; }

}  // namespace

JNI(jboolean, abrir)(JNIEnv*, jobject, jint) { return salida().abrir(); }
JNI(void, cerrar)(JNIEnv*, jobject) { salida().cerrar(); }
JNI(jstring, estado)(JNIEnv* e, jobject) { return e->NewStringUTF(salida().estado().c_str()); }
