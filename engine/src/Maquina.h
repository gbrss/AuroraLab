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

class Maquina {
public:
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

}  // namespace auroralab
