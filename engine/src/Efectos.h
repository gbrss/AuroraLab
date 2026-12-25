// Ecualizador del canal, eco sincronizado y espacio (reverberación).
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

// Tres bandas: 200 Hz, 1 kHz y 5 kHz, de -12 a +12 dB. Plano no gasta nada.
class Ecualizador {
public:
    void preparar(double fs) { fs_ = fs; k_ = 1.f - float(std::exp(-kCada / (0.012 * fs))); limpiar(); }
    void limpiar() { v_ = meta_; mueve_ = false; for (int i = 0; i < 3; ++i) { b_[size_t(i)].z = {}; calcular(i); } }
    void poner(int banda, float v) { if (meta_[size_t(banda)] != v) { meta_[size_t(banda)] = v; mueve_ = true; } }
    bool plano() const { return !mueve_ && !b_[0].usa && !b_[1].usa && !b_[2].usa; }
    void paso(float& l, float& r) {
        // Las bandas se mueven de a poco hasta donde se pidió.
        if (mueve_ && --cuenta_ <= 0) {
            cuenta_ = kCada; mueve_ = false;
            for (size_t i = 0; i < 3; ++i) {
                if (v_[i] == meta_[i]) continue;
                v_[i] += (meta_[i] - v_[i]) * k_; if (std::fabs(v_[i] - meta_[i]) < 5e-4f) v_[i] = meta_[i]; else mueve_ = true;
                calcular(int(i));
            }
        }
        for (auto& b : b_) if (b.usa) { l = b.paso(l, 0); r = b.paso(r, 2); }
    }

private:
    static constexpr int kCada = 8;
    // Filtros de estado variable: aguantan que los muevan mientras suenan.
    struct Banda {
        bool usa = false;
        float a1 = 1, a2 = 0, a3 = 0, m0 = 1, m1 = 0, m2 = 0;
        std::array<float, 4> z{};
        float paso(float x, size_t c) {
            const float v3 = x - z[c + 1], v1 = a1 * z[c] + a2 * v3, v2 = z[c + 1] + a2 * z[c] + a3 * v3;
            z[c] = 2 * v1 - z[c]; z[c + 1] = 2 * v2 - z[c + 1];
            return m0 * x + m1 * v1 + m2 * v2;
        }
    };
    void calcular(int i) {
        Banda& b = b_[size_t(i)];
        const double db = (double(v_[size_t(i)]) - 0.5) * 24;
        const bool antes = b.usa;
        b.usa = std::fabs(db) > 0.02;
        if (!antes) b.z = {};
        const double A = std::pow(10, db / 40), t = std::tan(kPi * std::min(fs_ * 0.4, i == 0 ? 200.0 : i == 1 ? 1000.0 : 5000.0) / fs_);
        double g, k, m0 = 1, m1, m2;
        if (i == 0) { g = t / std::sqrt(A); k = std::sqrt(2.0); m1 = k * (A - 1); m2 = A * A - 1; }
        else if (i == 1) { g = t; k = 1.43 / A; m1 = k * (A * A - 1); m2 = 0; }
        else { g = t * std::sqrt(A); k = std::sqrt(2.0); m0 = A * A; m1 = k * (1 - A) * A; m2 = 1 - A * A; }
        const double a1 = 1 / (1 + g * (g + k));
        b.a1 = float(a1); b.a2 = float(g * a1); b.a3 = float(g * g * a1); b.m0 = float(m0); b.m1 = float(m1); b.m2 = float(m2);
    }
    double fs_ = 48000;
    float k_ = 0.02f;
    int cuenta_ = 0;
    bool mueve_ = false;
    std::array<float, 3> v_{0.5f, 0.5f, 0.5f}, meta_{0.5f, 0.5f, 0.5f};
    std::array<Banda, 3> b_{};
};

// Eco que rebota de lado a lado, a tempo.
class Eco {
public:
    void preparar(double fs) { fs_ = fs; const size_t n = size_t(fs * 3.1) + 4; l_.assign(n, 0); r_.assign(n, 0); w_ = 0; lpL_ = lpR_ = 0; largo_ = meta_; quieto_ = 0; }
    void tiempo(float v, double bpm) {
        static constexpr float pasos[8] = {1, 1.3333f, 2, 2.6667f, 3, 4, 6, 8};
        const double s = double(pasos[std::clamp(int(v * 7.f + 0.5f), 0, 7)]) * 15.0 / bpm;
        double t = s; while (t > 3.05) t *= 0.5;  // muy lento no cabe: a la mitad sigue a tempo
        meta_ = float(t * fs_);
        if (largo_ <= 0) largo_ = meta_;
    }
    float repite = 0.4f, apagado = 0.4f, mezcla = 0.7f;
    bool activo() const { return quieto_ < int(fs_ * 5); }
    void paso(float xl, float xr, float& l, float& r) {
        if (std::fabs(xl) + std::fabs(xr) > 1e-5f) quieto_ = 0; else if (!activo()) return; else ++quieto_;
        largo_ += (meta_ - largo_) * 0.0004f;  // al cambiar el tiempo se estira como una cinta
        re_ += (repite - re_) * 0.001f; ap_ += (apagado - ap_) * 0.001f; me_ += (mezcla - me_) * 0.001f;
        const float a = leer(l_), b = leer(r_), c = 0.9f - ap_ * 0.78f;
        lpL_ += (a - lpL_) * c + 1e-20f; lpR_ += (b - lpR_) * c + 1e-20f;
        const float fb = re_ * 0.92f;
        l_[w_] = (xl + xr) * 0.5f + lpR_ * fb; r_[w_] = lpL_;
        if (std::fabs(l_[w_]) + std::fabs(r_[w_]) > 3e-5f) quieto_ = 0;
        if (++w_ == l_.size()) w_ = 0;
        l += (lpL_ + 0.25f * lpR_) * me_; r += (lpR_ + 0.25f * lpL_) * me_;
    }

private:
    float leer(const std::vector<float>& d) const {
        double p = double(w_) - double(largo_); if (p < 0) p += double(d.size());
        const size_t i = std::min(size_t(p), d.size() - 1), j = i + 1 == d.size() ? 0 : i + 1; const float f = float(p - double(i));
        return d[i] + (d[j] - d[i]) * f;
    }
    double fs_ = 48000;
    std::vector<float> l_, r_;
    size_t w_ = 0;
    int quieto_ = 1 << 30;
    float largo_ = 0, meta_ = 0, lpL_ = 0, lpR_ = 0, re_ = 0.4f, ap_ = 0.4f, me_ = 0.7f;
};

// Red de ocho retardos realimentados con matriz de Householder.
class Espacio {
public:
    void preparar(double fs) {
        fs_ = fs;
        static constexpr double ms[8] = {29.7, 37.1, 41.1, 43.7, 53.3, 61.9, 71.3, 79.1};
        for (size_t i = 0; i < 8; ++i) { d_[i].assign(size_t(ms[i] * fs / 1000), 0); p_[i] = 0; lp_[i] = 0; }
        for (size_t i = 0; i < 4; ++i) { static constexpr double a[4] = {4.7, 7.9, 11.3, 5.9}; dif_[i].assign(size_t(a[i] * fs / 1000), 0); q_[i] = 0; }
        pre_.assign(size_t(fs * 0.13) + 2, 0); wp_ = 0; quieto_ = 1 << 30;
        poner(tam_, dis_, apa_);
    }
    void poner(float tam, float dis, float apa) {
        tam_ = tam; dis_ = dis; apa_ = apa;
        const double rt = 0.35 + double(tam * tam) * 7.5;
        for (size_t i = 0; i < 8; ++i) if (!d_[i].empty()) g_[i] = float(std::pow(10.0, -3.0 * double(d_[i].size()) / fs_ / rt));
        c_ = 0.92f - apa * 0.8f;
        antes_ = size_t(double(dis) * 0.12 * fs_);
        limite_ = int(fs_ * (rt + 0.3));
    }
    float mezcla = 0.7f;
    void paso(float xl, float xr, float& l, float& r) {
        if (std::fabs(xl) + std::fabs(xr) > 1e-5f) quieto_ = 0; else if (quieto_ > limite_) return; else ++quieto_;
        pre_[wp_] = (xl + xr) * 0.5f;
        size_t k = wp_ + pre_.size() - antes_; if (k >= pre_.size()) k -= pre_.size();
        float x = pre_[k]; if (++wp_ == pre_.size()) wp_ = 0;
        for (size_t i = 0; i < 4; ++i) { float& z = dif_[i][q_[i]]; const float y = z - x * 0.6f; z = x + y * 0.6f; x = y; if (++q_[i] == dif_[i].size()) q_[i] = 0; }
        std::array<float, 8> o;
        float suma = 0;
        for (size_t i = 0; i < 8; ++i) { lp_[i] += (d_[i][p_[i]] - lp_[i]) * c_ + 1e-20f; o[i] = lp_[i] * g_[i]; suma += o[i]; }
        suma *= 0.25f;
        for (size_t i = 0; i < 8; ++i) { d_[i][p_[i]] = x * 0.5f + o[i] - suma; if (++p_[i] == d_[i].size()) p_[i] = 0; }
        l += (o[0] - o[2] + o[4] - o[6]) * mezcla * 0.8f; r += (o[1] - o[3] + o[5] - o[7]) * mezcla * 0.8f;
    }

private:
    double fs_ = 48000;
    std::array<std::vector<float>, 8> d_;
    std::array<std::vector<float>, 4> dif_;
    std::vector<float> pre_;
    std::array<size_t, 8> p_{};
    std::array<size_t, 4> q_{};
    std::array<float, 8> lp_{}, g_{};
    size_t wp_ = 0, antes_ = 0;
    int quieto_ = 1 << 30, limite_ = 0;
    float c_ = 0.6f, tam_ = 0.45f, dis_ = 0.15f, apa_ = 0.4f;
};

}  // namespace auroralab
