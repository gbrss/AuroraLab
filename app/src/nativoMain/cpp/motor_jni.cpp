// Puente entre Kotlin y el motor, igual en Android, Windows y Linux. Cada llamada lleva
// la dirección del motor: el que suena, o uno aparte para escribir archivos.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "motor_jni.h"

#include <algorithm>
#include <array>
#include <vector>

#include "auroralab/Analisis.h"
#include "codificar.h"
#include "decodificar.h"

using namespace auroralab;

Motor& motorVivo() { static Motor m; return m; }

namespace {
Motor& en(jlong h) { return *reinterpret_cast<Motor*>(h); }
const Audio& audio(jlong h) { return *reinterpret_cast<const Audio*>(h); }
size_t lugar(jint i) { return size_t(std::max<jint>(0, i)); }
}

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
JNI(jlong, abrirOgg)(JNIEnv*, jobject, jint fs, jfloat calidad) { return reinterpret_cast<jlong>(Ogg::abrir(fs, calidad).release()); }
JNI(jbyteArray, escribirOgg)(JNIEnv* e, jobject, jlong h, jfloatArray datos, jint cuadros) {
    std::vector<float> x(size_t(std::clamp<jint>(cuadros, 0, e->GetArrayLength(datos) / 2)) * 2);
    e->GetFloatArrayRegion(datos, 0, jsize(x.size()), x.data());
    const auto b = reinterpret_cast<Ogg*>(h)->escribir(x.data(), int(x.size() / 2));
    jbyteArray r = e->NewByteArray(jsize(b.size()));
    if (r) e->SetByteArrayRegion(r, 0, jsize(b.size()), reinterpret_cast<const jbyte*>(b.data()));
    return r;
}
JNI(void, cerrarOgg)(JNIEnv*, jobject, jlong h) { delete reinterpret_cast<Ogg*>(h); }
JNI(void, tipo)(JNIEnv*, jobject, jlong h, jint t, jint q) { en(h).ponerTipo(t, Tipo(q)); }
JNI(void, param)(JNIEnv*, jobject, jlong h, jint t, jint p, jfloat v) { en(h).ponerParam(t, p, v); }
JNI(void, patron)(JNIEnv* e, jobject, jlong h, jint t, jint pasos, jfloatArray notas, jfloatArray puntos, jintArray silabas) {
    Patron p;
    p.pasos = pasos;
    std::vector<float> d(size_t(e->GetArrayLength(notas)));
    e->GetFloatArrayRegion(notas, 0, jsize(d.size()), d.data());
    p.notas.reserve(d.size() / 5);
    for (size_t i = 0; i + 4 < d.size(); i += 5) p.notas.push_back({d[i], d[i + 1], int(d[i + 2]), d[i + 3], -1, d[i + 4]});
    std::vector<jint> q(std::min(p.notas.size(), size_t(e->GetArrayLength(silabas)))); e->GetIntArrayRegion(silabas, 0, jsize(q.size()), q.data());
    for (size_t i = 0; i < q.size(); ++i) p.notas[i].silaba = q[i];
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
// Los módulos de cada lugar y después, por cada destino, de dónde viene cada una de sus cuatro entradas.
JNI(void, montaje)(JNIEnv* e, jobject, jlong h, jint t, jintArray numeros) {
    std::array<jint, size_t(kLugares + (kLugares + 1) * 4)> n; if (e->GetArrayLength(numeros) != jsize(n.size())) return;
    e->GetIntArrayRegion(numeros, 0, jsize(n.size()), n.data()); Montaje m;
    for (size_t i = 0; i < size_t(kLugares); ++i) m.modulos[i] = n[i];
    for (size_t i = 0; i < m.cables.size(); ++i) for (size_t k = 0; k < 4; ++k) m.cables[i][k] = n[size_t(kLugares) + i * 4 + k];
    en(h).ponerMontaje(t, m);
}
JNI(void, letra)(JNIEnv* e, jobject, jlong h, jint t, jbyteArray texto) {
    std::string s(size_t(e->GetArrayLength(texto)), ' '); e->GetByteArrayRegion(texto, 0, jsize(s.size()), reinterpret_cast<jbyte*>(s.data())); en(h).ponerLetra(t, s);
}
// Las sílabas de una letra, una por línea.
JNI(jbyteArray, silabas)(JNIEnv* e, jobject, jbyteArray texto) {
    std::string s(size_t(e->GetArrayLength(texto)), ' '); e->GetByteArrayRegion(texto, 0, jsize(s.size()), reinterpret_cast<jbyte*>(s.data())); const std::string r = silabasDe(s);
    jbyteArray b = e->NewByteArray(jsize(r.size())); if (b) e->SetByteArrayRegion(b, 0, jsize(r.size()), reinterpret_cast<const jbyte*>(r.data()));
    return b;
}
// Grabaciones. La dirección es la de un Audio, que vive hasta que se suelta.
JNI(jlong, abrirAudio)(JNIEnv* e, jobject, jbyteArray datos, jint maximo, jdoubleArray ficha) {
    const jsize n = e->GetArrayLength(datos); jbyte* d = e->GetByteArrayElements(datos, nullptr); if (!d) return 0;
    const Abierta a = decodificar(reinterpret_cast<const uint8_t*>(d), size_t(n), lugar(maximo));
    e->ReleaseByteArrayElements(datos, d, JNI_ABORT);
    if (!a.audio) return 0;
    const Ficha f = fichaDe(a.audio); const Tramo t = sinSilencio(a.audio);
    const double r[] = {double(f.cuadros), double(f.canales), f.frecuencia, double(a.raiz), double(a.afinar), double(a.bucle), double(a.bucleA), double(a.bucleB), a.cortada ? 1.0 : 0.0, double(t.desde), double(t.hasta)};
    e->SetDoubleArrayRegion(ficha, 0, std::min<jsize>(11, e->GetArrayLength(ficha)), r);
    return reinterpret_cast<jlong>(new Audio(a.audio));
}
JNI(void, soltarAudio)(JNIEnv*, jobject, jlong h) { delete reinterpret_cast<Audio*>(h); }
JNI(void, dibujar)(JNIEnv* e, jobject, jlong h, jint desde, jint hasta, jfloatArray destino) {
    std::vector<float> b(size_t(e->GetArrayLength(destino)));
    dibujar(audio(h), lugar(desde), lugar(hasta), int(b.size() / 2), b.data());
    e->SetFloatArrayRegion(destino, 0, jsize(b.size()), b.data());
}
JNI(jfloat, nota)(JNIEnv*, jobject, jlong h, jint desde, jint hasta) { return notaDe(audio(h), lugar(desde), lugar(hasta)); }
JNI(jfloat, pico)(JNIEnv*, jobject, jlong h, jint desde, jint hasta) { return picoDe(audio(h), lugar(desde), lugar(hasta)); }
JNI(jintArray, golpes)(JNIEnv* e, jobject, jlong h, jfloat sensibilidad, jint desde, jint hasta) {
    const auto g = golpesDe(audio(h), sensibilidad, lugar(desde), lugar(hasta)); const std::vector<jint> v(g.begin(), g.end());
    jintArray r = e->NewIntArray(jsize(v.size())); if (r) e->SetIntArrayRegion(r, 0, jsize(v.size()), v.data());
    return r;
}
// Dónde empieza y termina el bucle, los segundos de cruce y cuánto se parecen las puntas.
JNI(void, bucle)(JNIEnv* e, jobject, jlong h, jint desde, jint hasta, jdoubleArray destino) {
    const Vuelta v = buscarBucle(audio(h), lugar(desde), lugar(hasta)); const double r[] = {double(v.a), double(v.b), double(v.cruce), double(v.parecido)};
    e->SetDoubleArrayRegion(destino, 0, std::min<jsize>(4, e->GetArrayLength(destino)), r);
}
// Diecinueve números por zona, en el orden de Zona.
JNI(void, zonas)(JNIEnv* e, jobject, jlong h, jint pista, jlongArray audios, jdoubleArray datos) {
    constexpr size_t K = 19; const size_t n = std::min(size_t(e->GetArrayLength(audios)), size_t(e->GetArrayLength(datos)) / K);
    std::vector<jlong> a(n); std::vector<double> d(n * K); e->GetLongArrayRegion(audios, 0, jsize(n), a.data()); e->GetDoubleArrayRegion(datos, 0, jsize(n * K), d.data());
    std::vector<Zona> z(n);
    for (size_t i = 0; i < n; ++i) {
        const double* v = &d[i * K]; Zona& q = z[i]; if (a[i]) q.grabacion = audio(a[i]);
        q.desde = int(v[0]); q.hasta = int(v[1]); q.suave = int(v[2]); q.fuerte = int(v[3]); q.raiz = int(v[4]); q.afinar = float(v[5]); q.volumen = float(v[6]); q.lado = float(v[7]); q.inicio = int64_t(v[8]); q.fin = int64_t(v[9]);
        q.bucle = int(v[10]); q.bucleA = int64_t(v[11]); q.bucleB = int64_t(v[12]); q.cruce = float(v[13]); q.alReves = v[14] > 0; q.vuelta = int(v[15]); q.vueltas = int(v[16]); q.grupo = int(v[17]); q.caida = float(v[18]);
    }
    en(h).ponerZonas(pista, z);
}
JNI(void, tempo)(JNIEnv*, jobject, jlong h, jfloat v) { en(h).ponerTempo(v); }
JNI(void, shuffle)(JNIEnv*, jobject, jlong h, jfloat v, jboolean s) { en(h).ponerShuffle(v, s); }
JNI(void, metronomo)(JNIEnv*, jobject, jlong h, jboolean a, jfloat v) { en(h).ponerMetronomo(a, v); }
JNI(void, compas)(JNIEnv*, jobject, jlong h, jint pasos) { en(h).ponerCompas(pasos); }
JNI(void, escala)(JNIEnv*, jobject, jlong h, jint t, jint mascara) { en(h).ponerEscala(t, mascara); }
JNI(void, cancion)(JNIEnv*, jobject, jlong h, jboolean a) { en(h).ponerCancion(a); }
JNI(void, zona)(JNIEnv*, jobject, jlong h, jdouble a, jdouble b, jboolean r) { en(h).ponerZona(a, b, r); }
JNI(void, tocar)(JNIEnv*, jobject, jlong h, jdouble d) { en(h).tocar(d); }
JNI(void, detener)(JNIEnv*, jobject, jlong h) { en(h).detener(); }
JNI(void, silencio)(JNIEnv*, jobject, jlong h) { en(h).silencio(); }
JNI(void, soltarTeclas)(JNIEnv*, jobject, jlong h) { en(h).soltarTeclas(); }
JNI(void, repeticion)(JNIEnv*, jobject, jlong h, jfloat pasos) { en(h).ponerRepeticion(pasos); }
JNI(void, presion)(JNIEnv*, jobject, jlong h, jint t, jint n, jfloat f) { en(h).presion(t, n, f); }
JNI(void, notaOn)(JNIEnv*, jobject, jlong h, jint t, jint n, jfloat f, jboolean libre) { en(h).notaOn(t, n, f, libre); }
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
    // Una por pista, y si caben, los dos lados de cada una, los de la salida y su sonoridad.
    constexpr int n = kMaxPistas * 3 + 3; float b[n];
    b[n - 1] = en(h).sonoridad();
    for (int i = 0; i < kMaxPistas; ++i) b[i] = en(h).nivel(i);
    for (int i = 0; i < 2 * (kMaxPistas + 1); ++i) b[kMaxPistas + i] = en(h).nivelLado(i / 2 == kMaxPistas ? kMaster : i / 2, i % 2);
    e->SetFloatArrayRegion(destino, 0, std::min<jsize>(n, e->GetArrayLength(destino)), b);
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
