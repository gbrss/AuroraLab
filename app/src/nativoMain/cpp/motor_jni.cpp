// Puente entre Kotlin y el motor, igual en Android, Windows y Linux. Cada llamada lleva
// la dirección del motor: el que suena, o uno aparte para escribir archivos.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "motor_jni.h"

#include <algorithm>
#include <vector>

using namespace auroralab;

Motor& motorVivo() { static Motor m; return m; }

namespace { Motor& en(jlong h) { return *reinterpret_cast<Motor*>(h); } }

JNI(jlong, vivo)(JNIEnv*, jobject) { return reinterpret_cast<jlong>(&motorVivo()); }
JNI(jlong, crear)(JNIEnv*, jobject, jint fs) { auto* m = new Motor(); m->prepararSalida(fs); return reinterpret_cast<jlong>(m); }
JNI(void, borrar)(JNIEnv*, jobject, jlong h) { delete reinterpret_cast<Motor*>(h); }
JNI(void, render)(JNIEnv* e, jobject, jlong h, jfloatArray destino) {
    const jsize n = e->GetArrayLength(destino);
    static thread_local std::vector<float> b;
    b.resize(size_t(n));
    en(h).render(b.data(), n / 2);
    e->SetFloatArrayRegion(destino, 0, n, b.data());
}
JNI(void, tipo)(JNIEnv*, jobject, jlong h, jint t, jint q) { en(h).ponerTipo(t, Tipo(q)); }
JNI(void, param)(JNIEnv*, jobject, jlong h, jint t, jint p, jfloat v) { en(h).ponerParam(t, p, v); }
JNI(void, patron)(JNIEnv* e, jobject, jlong h, jint t, jint compases, jfloatArray notas, jfloatArray puntos) {
    Patron p;
    p.compases = compases;
    std::vector<float> d(size_t(e->GetArrayLength(notas)));
    e->GetFloatArrayRegion(notas, 0, jsize(d.size()), d.data());
    p.notas.reserve(d.size() / 4);
    for (size_t i = 0; i + 3 < d.size(); i += 4) p.notas.push_back({d[i], d[i + 1], int(d[i + 2]), d[i + 3]});
    d.resize(size_t(e->GetArrayLength(puntos)));
    e->GetFloatArrayRegion(puntos, 0, jsize(d.size()), d.data());
    p.puntos.reserve(d.size() / 3);
    for (size_t i = 0; i + 2 < d.size(); i += 3) p.puntos.push_back({d[i], int(d[i + 1]), d[i + 2]});
    en(h).ponerPatron(t, p);
}
JNI(jint, formulas)(JNIEnv* e, jobject, jlong h, jint t, jstring una, jstring otra) {
    const auto texto = [&](jstring s) { const char* c = e->GetStringUTFChars(s, nullptr); std::string r = c ? c : ""; if (c) e->ReleaseStringUTFChars(s, c); return r; };
    return en(h).ponerFormulas(t, texto(una), texto(otra));
}
JNI(void, tempo)(JNIEnv*, jobject, jlong h, jfloat v) { en(h).ponerTempo(v); }
JNI(void, shuffle)(JNIEnv*, jobject, jlong h, jfloat v, jboolean s) { en(h).ponerShuffle(v, s); }
JNI(void, metronomo)(JNIEnv*, jobject, jlong h, jboolean a, jfloat v) { en(h).ponerMetronomo(a, v); }
JNI(void, cancion)(JNIEnv*, jobject, jlong h, jboolean a) { en(h).ponerCancion(a); }
JNI(void, zona)(JNIEnv*, jobject, jlong h, jdouble a, jdouble b, jboolean r) { en(h).ponerZona(a, b, r); }
JNI(void, tocar)(JNIEnv*, jobject, jlong h, jdouble d) { en(h).tocar(d); }
JNI(void, detener)(JNIEnv*, jobject, jlong h) { en(h).detener(); }
JNI(void, silencio)(JNIEnv*, jobject, jlong h) { en(h).silencio(); }
JNI(void, notaOn)(JNIEnv*, jobject, jlong h, jint t, jint n, jfloat f) { en(h).notaOn(t, n, f); }
JNI(void, notaOff)(JNIEnv*, jobject, jlong h, jint t, jint n) { en(h).notaOff(t, n); }
JNI(void, pistaMidi)(JNIEnv*, jobject, jlong h, jint t) { en(h).pistaMidi(t); }
JNI(void, aprender)(JNIEnv*, jobject, jlong h, jint t, jint p) { en(h).aprender(t, p); }
JNI(void, asignar)(JNIEnv*, jobject, jlong h, jint cc, jint t, jint p) { en(h).asignarControl(cc, t, p); }
JNI(void, midi)(JNIEnv* e, jobject, jlong h, jbyteArray d, jint desde, jint n) {
    jbyte b[256];
    while (n > 0) {
        const jint k = std::min<jint>(n, 256);
        e->GetByteArrayRegion(d, desde, k, b);
        if (e->ExceptionCheck()) return;
        en(h).midi(reinterpret_cast<uint8_t*>(b), size_t(k));
        desde += k; n -= k;
    }
}
JNI(jint, eventos)(JNIEnv* e, jobject, jlong h, jdoubleArray destino) {
    const jsize cupo = e->GetArrayLength(destino) / 5;
    std::vector<double> d;
    Evento v;
    while (jsize(d.size() / 5) < cupo && en(h).leerEvento(v)) d.insert(d.end(), {double(v.tipo), double(v.a), double(v.b), v.posicion, double(v.param)});
    e->SetDoubleArrayRegion(destino, 0, jsize(d.size()), d.data());
    return jint(d.size() / 5);
}
JNI(jdouble, posicion)(JNIEnv*, jobject, jlong h) { return en(h).posicion(); }
JNI(jboolean, sonando)(JNIEnv*, jobject, jlong h) { return en(h).sonando(); }
JNI(jfloat, nivel)(JNIEnv*, jobject, jlong h) { return en(h).nivelSalida(); }
JNI(void, niveles)(JNIEnv* e, jobject, jlong h, jfloatArray destino) {
    float b[kMaxPistas];
    for (int i = 0; i < kMaxPistas; ++i) b[i] = en(h).nivel(i);
    e->SetFloatArrayRegion(destino, 0, std::min<jsize>(kMaxPistas, e->GetArrayLength(destino)), b);
}
JNI(void, vivos)(JNIEnv* e, jobject, jlong h, jint t, jfloatArray destino) {
    float b[kParams];
    for (int i = 0; i < kParams; ++i) b[i] = en(h).leerVivo(t, i);
    e->SetFloatArrayRegion(destino, 0, std::min<jsize>(kParams, e->GetArrayLength(destino)), b);
}
JNI(jfloat, carga)(JNIEnv*, jobject, jlong h) { return en(h).carga(); }
JNI(void, onda)(JNIEnv* e, jobject, jlong h, jfloatArray destino) {
    float b[1024];
    const int n = std::min<int>(e->GetArrayLength(destino), 1024);
    en(h).onda(b, n);
    e->SetFloatArrayRegion(destino, 0, n, b);
}
