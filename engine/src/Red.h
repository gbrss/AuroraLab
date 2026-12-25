// Red de dieciséis retardos que se realimentan entre todos: la cola de las salas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

class Red {
public:
    static constexpr int kLineas = 16;
    // Cuántas muestras necesita para una escala máxima.
    static size_t pide(double fs, double escala) { double s = 0; for (double x : ms()) s += x; return size_t(s * escala * fs / 1000) + size_t(holgura(fs) * kLineas); }
    // La memoria la presta quien la usa, y tiene que venir en cero.
    void preparar(double fs, double escala, float* memoria) {
        fs_ = fs;
        for (size_t i = 0; i < kLineas; ++i) { d_[i] = memoria; cabe_[i] = int(ms()[i] * escala * fs / 1000) + holgura(fs); memoria += cabe_[i]; w_[i] = 0; }
        limpiar();
    }
    // Solo el estado: la memoria la limpia su dueño.
    void limpiar() { lp_.fill(0); g_ = metaG_; p_ = metaP_; largo_ = metaL_; mueve_.fill(0); paso_.fill(0); cuenta_ = 0; for (auto& a : dif_) for (auto& x : a) x.fill(0); wd_ = 0; fL_ = fR_ = 0; }
    // Tamaño de los retardos, segundos hasta apagarse y cuánto duran los agudos respecto de los graves.
    void poner(float escala, float seg, float agudos) {
        const float a = std::clamp(agudos, 0.05f, 0.98f);
        for (size_t i = 0; i < kLineas; ++i) {
            metaL_[i] = std::min(std::round(float(ms()[i] * double(escala) * fs_ / 1000)), float(cabe_[i] - holgura(fs_) + 1));
            // Cada retardo pierde lo justo para que todos se apaguen a la vez, y los agudos antes.
            const double g = std::pow(10.0, -3.0 * double(metaL_[i]) / fs_ / double(seg));
            const double p = std::log(10.0) / 4 * std::log10(g) * (1 - 1 / double(a * a)) * std::sqrt(48000 / fs_);
            metaG_[i] = float(g); metaP_[i] = float(std::min(p, 0.93));
        }
    }
    void saltar() { largo_ = metaL_; g_ = metaG_; p_ = metaP_; }
    void paso(float xl, float xr, float& l, float& r) {
        if (cuenta_-- <= 0) lento();
        // Difusores: reparten el golpe antes de que entre a la red.
        const float a = difundir(xl, 0), b = difundir(xr, 1);
        alignas(16) float o[kLineas];
        for (size_t i = 0; i < kLineas; ++i) { largo_[i] += pasoL_[i]; mueve_[i] += paso_[i]; o[i] = leer(i); }
        for (size_t i = 0; i < kLineas; ++i) { lp_[i] = o[i] * g_[i] * (1 - p_[i]) + lp_[i] * p_[i] + 1e-20f; o[i] = lp_[i]; }
        l = (o[0] - o[2] + o[4] - o[6] + o[8] - o[10] + o[12] - o[14]) * 0.5f; r = (o[1] - o[3] + o[5] - o[7] + o[9] - o[11] + o[13] - o[15]) * 0.5f;
        // Mezcla de Hadamard: cada retardo alimenta a todos y la energía se conserva.
        for (size_t s = 1; s < kLineas; s <<= 1) for (size_t i = 0; i < kLineas; i += 2 * s) for (size_t j = i; j < i + s; ++j) { const float u = o[j], v = o[j + s]; o[j] = u + v; o[j + s] = u - v; }
        for (size_t i = 0; i < kLineas; ++i) { d_[i][w_[i]] = o[i] * 0.25f + (i & 1 ? b : a) * ((i >> 1) & 1 ? -0.35f : 0.35f); if (++w_[i] == cabe_[i]) w_[i] = 0; }
    }

private:
    // Espacio de más en cada retardo para el vaivén.
    static int holgura(double fs) { return int(fs * 0.0007) + 16; }
    static const std::array<double, kLineas>& ms() { static constexpr std::array<double, kLineas> t = {22.3, 24.7, 29.3, 31.9, 37.1, 40.7, 46.3, 50.9, 56.3, 61.7, 67.9, 74.3, 81.1, 88.7, 97.3, 107.9}; return t; }
    float leer(size_t i) const {
        const int n = cabe_[i]; const float atras = largo_[i] + mueve_[i];
        const int k = int(atras); const float f = atras - float(k);
        int j = w_[i] - k; if (j < 0) j += n;
        const float x = d_[i][j]; if (f == 0) return x;
        const auto v = [&](int q) { int m = j + q; if (m < 0) m += n; else if (m >= n) m -= n; return d_[i][m]; };
        const float p = v(1), y = v(-1), z = v(-2);
        return x + 0.5f * f * (y - p + f * (2 * p - 5 * x + 4 * y - z + f * (3 * (x - y) + z - p)));
    }
    float difundir(float x, size_t c) {
        static constexpr std::array<int, 4> t[2] = {{142, 107, 379, 277}, {151, 113, 367, 263}};
        for (size_t k = 0; k < 4; ++k) {
            auto& d = dif_[c][k]; const int n = std::min(int(t[c][k] * fs_ / 48000), 1023);
            const float z = d[size_t((wd_ - n) & 1023)], g = k < 2 ? 0.7f : 0.6f, y = z - x * g; d[size_t(wd_)] = x + y * g + 1e-20f; x = y;
        }
        if (c) wd_ = (wd_ + 1) & 1023;
        return x;
    }
    // Cada 32 muestras se decide hacia dónde va cada retardo.
    void lento() {
        cuenta_ = kCada - 1;
        const float k = 1.f - std::exp(-float(kCada / fs_) / 0.08f);
        for (size_t i = 0; i < kLineas; ++i) {
            g_[i] += (metaG_[i] - g_[i]) * k; p_[i] += (metaP_[i] - p_[i]) * k;
            const float falta = metaL_[i] - largo_[i];
            if (std::fabs(falta) < 0.02f) { largo_[i] = metaL_[i]; pasoL_[i] = 0; } else pasoL_[i] = std::clamp(falta * k, -4.f, 4.f) / float(kCada);
            // La mitad se mueve muy lento, para que la cola no resuene en notas fijas.
            if (i & 1) {
                static constexpr float hz[8] = {0.37f, 0.53f, 0.41f, 0.67f, 0.31f, 0.59f, 0.47f, 0.73f};
                float& f = fase_[i >> 1]; f += hz[i >> 1] * float(kCada / fs_); if (f >= 1) f -= 1;
                const float meta = 0.00022f * float(fs_) * (1.5f + seno_(f)); paso_[i] = (meta - mueve_[i]) / float(kCada);
            }
        }
    }
    static constexpr int kCada = 32;
    double fs_ = 48000;
    std::array<float*, kLineas> d_{};
    std::array<int, kLineas> cabe_{}, w_{};
    alignas(16) std::array<float, kLineas> lp_{}, g_{}, p_{}, metaG_{}, metaP_{}, largo_{}, metaL_{}, pasoL_{}, mueve_{}, paso_{};
    std::array<float, 8> fase_{0.f, 0.13f, 0.29f, 0.41f, 0.53f, 0.67f, 0.79f, 0.91f};
    std::array<std::array<std::array<float, 1024>, 4>, 2> dif_{};
    int wd_ = 0, cuenta_ = 0;
    float fL_ = 0, fR_ = 0;
    Seno seno_;
};

}  // namespace auroralab
