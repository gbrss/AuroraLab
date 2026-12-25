// Lo que toda máquina sabe hacer, y utilidades compartidas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

#include "auroralab/Engine.h"

namespace auroralab {

constexpr double kPi = 3.14159265358979323846;

// Lo que una máquina necesita además de sus perillas: fórmulas, muestras, conexiones.
// Se arma fuera del hilo de audio y se entrega ya listo.
struct Recurso {
    enum Clase { kFormulas };
    const Clase clase;
    explicit Recurso(Clase c) : clase(c) {}
    virtual ~Recurso() = default;
};

class Maquina {
public:
    // Recibe un recurso y devuelve el que ya no usa, para borrarlo en otro hilo.
    virtual Recurso* recibir(Recurso* r) { return r; }
    virtual ~Maquina() = default;
    virtual void preparar(double fs) = 0;
    virtual void callar() = 0;
    virtual void param(int p, float v) = 0;
    virtual void flexion(float semitonos) = 0;
    virtual void on(int altura, float fuerza) = 0;
    virtual void off(int altura) = 0;
    virtual void soltarTodo() = 0;
    virtual bool activa() const = 0;
    virtual void siguiente(float& l, float& r) = 0;
};

// Corrección PolyBLEP: redondea el salto de una onda para que no genere aliasing.
inline float blep(double t, double dt) {
    if (t < dt) { t /= dt; return float(t + t - t * t - 1.0); }
    if (t > 1.0 - dt) { t = (t - 1.0) / dt; return float(t * t + t + t + 1.0); }
    return 0;
}

struct Azar {
    uint32_t x = 0x9E3779B9u;
    float operator()() { x ^= x << 13; x ^= x >> 17; x ^= x << 5; return float(int32_t(x)) * 4.6566e-10f; }
};

// Filtro de estado variable con topología conservada.
struct Svf {
    float g = 0.1f, k = 1, a1 = 1, s1 = 0, s2 = 0, bp = 0, lp = 0, hp = 0;
    void poner(double fc, float res, double fs) {
        g = float(std::tan(kPi * std::clamp(fc, 10.0, fs * 0.45) / fs));
        k = res; a1 = 1.f / (1.f + g * (g + k));
    }
    void paso(float x) {
        hp = (x - (g + k) * s1 - s2) * a1;
        const float v1 = g * hp; bp = v1 + s1; s1 = bp + v1;
        const float v2 = g * bp; lp = v2 + s2; s2 = lp + v2;
    }
    void limpiar() { s1 = s2 = bp = lp = hp = 0; }
};

// Seno por tabla, compartido. La fase va en vueltas.
inline const std::array<float, 2049>& tablaSeno() {
    static const std::array<float, 2049> t = [] { std::array<float, 2049> a{}; for (size_t i = 0; i < a.size(); ++i) a[i] = float(std::sin(2 * kPi * double(i) / 2048)); return a; }();
    return t;
}
struct Seno {
    const float* t = tablaSeno().data();
    float operator()(float f) const { f -= std::floor(f); const float x = f * 2048.f; const int k = int(x) & 2047; const float q = x - std::floor(x); return t[k] + (t[k + 1] - t[k]) * q; }
};

inline double hercios(double altura) { return 440 * std::pow(2.0, (altura - 69) / 12); }
// Coeficiente de un suavizado que recorre dos tercios del camino en esos segundos.
inline float coeficiente(double seg, double fs) { return 1.f - float(std::exp(-1.0 / (seg * fs))); }

struct Envolvente {  // ataque, caída, sostén y soltar, con curvas exponenciales
    float v = 0; bool subiendo = false;
    void partir() { subiendo = true; }
    // Devuelve false cuando ya no suena.
    bool paso(bool puerta, float ataque, float caida, float sosten, float soltar) {
        if (!puerta) { v -= v * soltar; return v > 1e-4f; }
        if (subiendo) { v += ataque * (1.25f - v); if (v >= 1) { v = 1; subiendo = false; } } else v += (sosten - v) * caida;
        return true;
    }
};

struct VozBase { bool viva = false, puerta = false; int altura = 60, turno = 0; float fuerza = 0; };

// Reparto de voces para las máquinas de varias notas. Cada una define qué pasa al
// partir una voz; sin voces libres se toma la más antigua, y antes una que ya se soltó.
template <typename Voz, int N>
class Polifonica : public Maquina {
public:
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { for (auto& v : voces_) v.puerta = false; }
    void off(int altura) override { for (auto& v : voces_) if (v.viva && v.altura == altura) v.puerta = false; }
    bool activa() const override { for (const auto& v : voces_) if (v.viva) return true; return false; }
    void on(int altura, float fuerza) override {
        if (!activa()) despertar();
        Voz* e = nullptr;
        for (auto& v : voces_) if (v.viva && v.altura == altura) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (!v.viva) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (!e || (e->puerta && !v.puerta) || (e->puerta == v.puerta && v.turno < e->turno)) e = &v;
        const bool nueva = !e->viva;
        e->viva = e->puerta = true; e->altura = altura; e->fuerza = fuerza; e->turno = ++turno_;
        iniciar(*e, nueva);
    }
protected:
    virtual void despertar() = 0;
    virtual void iniciar(Voz& v, bool nueva) = 0;
    std::array<Voz, size_t(N)> voces_{};
    int turno_ = 0;
    float flexion_ = 0;
};

// Perillas que llegan a su valor de a poco, sin escalones.
template <typename P>
struct Perillas {
    std::array<float, size_t(P::Total)> meta{}, v{};
    void poner(int p, float x) { if (p >= 0 && p < int(meta.size())) meta[size_t(p)] = x; }
    void saltar() { v = meta; }
    void acercar(float k) { for (size_t i = 0; i < v.size(); ++i) v[i] += (meta[i] - v[i]) * k; }
    float operator[](P p) const { return v[size_t(p)]; }
    float operator[](int p) const { return v[size_t(p)]; }
    int paso(P p, int pasos) const { return std::clamp(int(meta[size_t(p)] * float(pasos - 1) + 0.5f), 0, pasos - 1); }
};

}  // namespace auroralab
