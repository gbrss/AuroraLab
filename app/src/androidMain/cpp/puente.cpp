// Salida de audio con Oboe y puente entre Kotlin y el motor.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include <jni.h>
#include <oboe/Oboe.h>

#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "auroralab/Engine.h"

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

Motor& motor() { static Motor m; return m; }
Salida& salida() { static Salida s(motor()); return s; }

}  // namespace

#define JNI(tipo, nombre) extern "C" JNIEXPORT tipo JNICALL Java_cl_kadmiel_auroralab_Nativo_##nombre

JNI(jboolean, abrir)(JNIEnv*, jobject, jint api) { return salida().abrir(api); }
JNI(void, cerrar)(JNIEnv*, jobject) { salida().cerrar(); }
JNI(jstring, estado)(JNIEnv* e, jobject) { return e->NewStringUTF(salida().estado().c_str()); }
JNI(void, tipo)(JNIEnv*, jobject, jint t, jint q) { motor().ponerTipo(t, Tipo(q)); }
JNI(void, param)(JNIEnv*, jobject, jint t, jint p, jfloat v) { motor().ponerParam(t, p, v); }
JNI(void, patron)(JNIEnv* e, jobject, jint t, jint compases, jfloatArray notas) {
    Patron p;
    p.compases = compases;
    std::vector<float> d(size_t(e->GetArrayLength(notas)));
    e->GetFloatArrayRegion(notas, 0, jsize(d.size()), d.data());
    p.notas.reserve(d.size() / 4);
    for (size_t i = 0; i + 3 < d.size(); i += 4) p.notas.push_back({d[i], d[i + 1], int(d[i + 2]), d[i + 3]});
    motor().ponerPatron(t, p);
}
JNI(void, tempo)(JNIEnv*, jobject, jfloat v) { motor().ponerTempo(v); }
JNI(void, shuffle)(JNIEnv*, jobject, jfloat v, jboolean s) { motor().ponerShuffle(v, s); }
JNI(void, metronomo)(JNIEnv*, jobject, jboolean a, jfloat v) { motor().ponerMetronomo(a, v); }
JNI(void, cancion)(JNIEnv*, jobject, jboolean a) { motor().ponerCancion(a); }
JNI(void, zona)(JNIEnv*, jobject, jdouble a, jdouble b, jboolean r) { motor().ponerZona(a, b, r); }
JNI(void, tocar)(JNIEnv*, jobject, jdouble d) { motor().tocar(d); }
JNI(void, detener)(JNIEnv*, jobject) { motor().detener(); }
JNI(void, silencio)(JNIEnv*, jobject) { motor().silencio(); }
JNI(void, notaOn)(JNIEnv*, jobject, jint t, jint n, jfloat f) { motor().notaOn(t, n, f); }
JNI(void, notaOff)(JNIEnv*, jobject, jint t, jint n) { motor().notaOff(t, n); }
JNI(void, pistaMidi)(JNIEnv*, jobject, jint t) { motor().pistaMidi(t); }
JNI(void, aprender)(JNIEnv*, jobject, jint t, jint p) { motor().aprender(t, p); }
JNI(void, asignar)(JNIEnv*, jobject, jint cc, jint t, jint p) { motor().asignarControl(cc, t, p); }
JNI(void, midi)(JNIEnv* e, jobject, jbyteArray d, jint desde, jint n) {
    jbyte b[256];
    while (n > 0) {
        const jint k = std::min<jint>(n, 256);
        e->GetByteArrayRegion(d, desde, k, b);
        if (e->ExceptionCheck()) return;
        motor().midi(reinterpret_cast<uint8_t*>(b), size_t(k));
        desde += k; n -= k;
    }
}
JNI(jint, eventos)(JNIEnv* e, jobject, jdoubleArray destino) {
    const jsize cupo = e->GetArrayLength(destino) / 5;
    std::vector<double> d;
    Evento v;
    while (jsize(d.size() / 5) < cupo && motor().leerEvento(v)) d.insert(d.end(), {double(v.tipo), double(v.a), double(v.b), v.posicion, double(v.param)});
    e->SetDoubleArrayRegion(destino, 0, jsize(d.size()), d.data());
    return jint(d.size() / 5);
}
JNI(jdouble, posicion)(JNIEnv*, jobject) { return motor().posicion(); }
JNI(jboolean, sonando)(JNIEnv*, jobject) { return motor().sonando(); }
JNI(void, niveles)(JNIEnv* e, jobject, jfloatArray destino) {
    float b[kMaxPistas];
    for (int i = 0; i < kMaxPistas; ++i) b[i] = motor().nivel(i);
    e->SetFloatArrayRegion(destino, 0, std::min<jsize>(kMaxPistas, e->GetArrayLength(destino)), b);
}
JNI(jfloat, nivel)(JNIEnv*, jobject) { return motor().nivelSalida(); }
JNI(jfloat, carga)(JNIEnv*, jobject) { return motor().carga(); }
JNI(void, onda)(JNIEnv* e, jobject, jfloatArray destino) {
    float b[1024];
    const int n = std::min<int>(e->GetArrayLength(destino), 1024);
    motor().onda(b, n);
    e->SetFloatArrayRegion(destino, 0, n, b);
}
