// Salida de audio de Android, con Oboe.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include <oboe/Oboe.h>

#include <memory>
#include <mutex>
#include <string>

#include "motor_jni.h"

using namespace auroralab;

namespace {

class Salida : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    explicit Salida(Motor& m) : motor_(m) {}

    bool abrir(int api) {
        std::lock_guard<std::mutex> l(m_);
        api_ = api;
        quiere_ = true;
        return abrirYa();
    }
    void cerrar() {
        std::lock_guard<std::mutex> l(m_);
        quiere_ = false;
        soltar();
    }
    // "api|milisegundos|medida|frecuencia|cortes"
    std::string estado() {
        std::lock_guard<std::mutex> l(m_);
        if (!s_) return "";
        double ms = 0;
        bool medida = false;
        if (auto r = s_->calculateLatencyMillis(); r && r.value() > 0 && r.value() < 1000) { ms = r.value(); medida = true; }
        else ms = 1000.0 * (s_->getBufferSizeInFrames() + s_->getFramesPerBurst()) / s_->getSampleRate();
        motor_.latenciaSalida(float(ms));
        auto x = s_->getXRunCount();
        return std::string(s_->getAudioApi() == oboe::AudioApi::AAudio ? "AAudio" : "OpenSL ES") + "|" + std::to_string(ms) + "|" +
               (medida ? "1" : "0") + "|" + std::to_string(s_->getSampleRate()) + "|" + std::to_string(x ? x.value() : -1);
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* s, void* datos, int32_t n) override {
        motor_.render(static_cast<float*>(datos), n);
        if (ajuste_) ajuste_->tune();
        (void)s;
        return oboe::DataCallbackResult::Continue;
    }
    // Al conectar audífonos o cambiar de salida, Android cierra el flujo: se abre otro.
    void onErrorAfterClose(oboe::AudioStream*, oboe::Result) override {
        std::lock_guard<std::mutex> l(m_);
        if (quiere_) { ajuste_.reset(); s_.reset(); abrirYa(); }
    }

private:
    void soltar() {
        if (s_) { s_->stop(); s_->close(); }
        ajuste_.reset();
        s_.reset();
    }
    bool abrirYa() {
        soltar();
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setFormatConversionAllowed(true)
            ->setChannelCount(2)
            ->setChannelConversionAllowed(true)
            ->setUsage(oboe::Usage::Game)
            ->setAudioApi(api_ == 1 ? oboe::AudioApi::AAudio : api_ == 2 ? oboe::AudioApi::OpenSLES : oboe::AudioApi::Unspecified)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        if (b.openStream(s_) != oboe::Result::OK) { s_.reset(); return false; }
        motor_.prepararSalida(s_->getSampleRate());
        s_->setBufferSizeInFrames(s_->getFramesPerBurst() * 2);
        ajuste_ = std::make_unique<oboe::LatencyTuner>(*s_);
        if (s_->requestStart() != oboe::Result::OK) { soltar(); return false; }
        return true;
    }

    Motor& motor_;
    std::mutex m_;
    std::shared_ptr<oboe::AudioStream> s_;
    std::unique_ptr<oboe::LatencyTuner> ajuste_;
    int api_ = 0;
    bool quiere_ = false;
};

Salida& salida() { static Salida s(motorVivo()); return s; }

}  // namespace

JNI(jboolean, abrir)(JNIEnv*, jobject, jint api) { return salida().abrir(api); }
JNI(void, cerrar)(JNIEnv*, jobject) { salida().cerrar(); }
JNI(jstring, estado)(JNIEnv* e, jobject) { return e->NewStringUTF(salida().estado().c_str()); }
