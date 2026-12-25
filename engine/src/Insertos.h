// Efectos que se intercalan en una máquina o en la salida: dos espacios por canal.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

class Inserto {
public:
    void preparar(double fs) { fs_ = fs; l_.assign(size_t(fs * 0.04) + 4, 0); r_ = l_; limpiar(); poner(3, on_); }
    void limpiar() { std::fill(l_.begin(), l_.end(), 0.f); std::fill(r_.begin(), r_.end(), 0.f); w_ = 0; env_ = 0; xL_ = xR_ = tL_ = tR_ = 0; cL_ = cR_ = 0; fase_ = 0; cuenta_ = 0; a_.limpiar(); b_.limpiar(); }
    // 0 tipo (décimos), 1 y 2 perillas, 3 encendido.
    void poner(int p, float v) {
        if (p == 0) { const int t = std::clamp(int(v * 10 + 0.5f), 0, int(Efecto::Total) - 1); if (t != tipo_) { tipo_ = t; limpiar(); } }
        else if (p == 1) p1_ = v; else if (p == 2) p2_ = v; else on_ = v;
        meta_ = on_ > 0.5f && tipo_ ? 1.f : 0.f;
    }
    bool usa() const { return meta_ > 0 || mez_ > 1e-3f; }

    void paso(float& l, float& r) {
        s1_ += (p1_ - s1_) * 0.001f; s2_ += (p2_ - s2_) * 0.001f; mez_ += (meta_ - mez_) * 0.002f;
        float a = l, b = r;
        switch (Efecto(tipo_)) {
            case Efecto::Compresor: {
                const float x = std::max(std::fabs(a), std::fabs(b));
                env_ += (x - env_) * (x > env_ ? sube_ : baja_);
                if (cuenta_-- <= 0) {
                    cuenta_ = 15; sube_ = ck(0.004); baja_ = ck(0.12);
                    const float u = -6.f - s1_ * 30.f, razon = 1.f - 1.f / (1.f + s2_ * 9.f), db = 20.f * std::log10(env_ + 1e-6f);
                    metaG_ = std::pow(10.f, (-std::max(0.f, db - u) * razon - u * razon * 0.7f) / 20.f);
                }
                g_ += (metaG_ - g_) * 0.02f; a *= g_; b *= g_;
                break;
            }
            case Efecto::Distorsion: {
                const float d = 1.f + s1_ * s1_ * 40.f, c = 1.f / std::pow(d, 0.45f);
                a = tanhSuave(a * d, xL_) * c; b = tanhSuave(b * d, xR_) * c;
                if (cuenta_-- <= 0) { cuenta_ = 31; tono_ = 1.f - float(std::exp(-2 * kPi * std::min(fs_ * 0.45, 500.0 * std::pow(2.0, double(s2_) * 5.3)) / fs_)); }
                tL_ += (a - tL_) * tono_ + 1e-20f; tR_ += (b - tR_) * tono_ + 1e-20f; a = tL_; b = tR_;
                break;
            }
            case Efecto::Bits: {
                fase_ += 1.f / (1.f + s1_ * s1_ * float(fs_ / 1600));
                if (fase_ >= 1) { fase_ -= std::floor(fase_); const float n = std::pow(2.f, 12.f - s1_ * 9.f); cL_ = std::round(a * n) / n; cR_ = std::round(b * n) / n; }
                a += (cL_ - a) * s2_; b += (cR_ - b) * s2_;
                break;
            }
            case Efecto::Autofiltro: {
                if (cuenta_-- <= 0) {
                    cuenta_ = 15; avanzar(16, 0.05f + s1_ * s1_ * 9.f);
                    const double f = 380 * std::pow(2.0, 2.2 + double(s2_) * 2.6 * std::sin(2 * kPi * double(fase_)));
                    a_.poner(f, 0.45f, fs_); b_.poner(f, 0.45f, fs_);
                }
                a_.paso(a); b_.paso(b); a = a_.lp * 0.9f; b = b_.lp * 0.9f;
                break;
            }
            case Efecto::Coro: {
                l_[w_] = a; r_[w_] = b;
                avanzar(1, 0.08f + s1_ * s1_ * 5.f);
                const float o = float(fs_) * 0.001f, s = std::sin(float(2 * kPi) * fase_), c = std::cos(float(2 * kPi) * fase_), f = 0.4f + s2_ * 6.f;
                const float x = leer(l_, (9.f + f * s) * o), y = leer(r_, (9.f + f * c) * o), z = leer(l_, (16.f - f * c) * o), q = leer(r_, (16.f - f * s) * o);
                if (++w_ == l_.size()) w_ = 0;
                a = a * 0.72f + (x + q * 0.6f) * 0.5f; b = b * 0.72f + (y + z * 0.6f) * 0.5f;
                break;
            }
            case Efecto::Tremolo: {
                avanzar(1, 0.3f + s1_ * s1_ * 14.f);
                const float s = std::sin(float(2 * kPi) * fase_), c = std::sin(float(2 * kPi) * (fase_ + 0.12f));
                a *= 1.f - s2_ * (0.5f + 0.5f * s); b *= 1.f - s2_ * (0.5f + 0.5f * c);
                break;
            }
            default: break;
        }
        l += (a - l) * mez_; r += (b - r) * mez_;
    }

private:
    float ck(double s) const { return 1.f - float(std::exp(-1.0 / (s * fs_))); }
    void avanzar(int n, float hz) { fase_ += float(n) * hz / float(fs_); if (fase_ >= 1) fase_ -= std::floor(fase_); }
    // tanh con integral: promedia la curva entre muestras y así genera menos aliasing.
    static float integral(float x) { const float a = std::fabs(x); return a + std::log1p(std::exp(-2 * a)) - 0.6931472f; }
    static float tanhSuave(float x, float& antes) { const float d = x - antes, y = std::fabs(d) < 1e-3f ? std::tanh(0.5f * (x + antes)) : (integral(x) - integral(antes)) / d; antes = x; return y; }
    float leer(const std::vector<float>& d, float atras) const {
        float p = float(w_) - std::min(atras, float(d.size() - 3)); if (p < 0) p += float(d.size());
        const size_t i = std::min(size_t(p), d.size() - 1), j = i + 1 == d.size() ? 0 : i + 1; const float f = p - float(i);
        return d[i] + (d[j] - d[i]) * f;
    }
    double fs_ = 48000;
    int tipo_ = 0, cuenta_ = 0;
    float p1_ = 0.5f, p2_ = 0.5f, on_ = 1, s1_ = 0.5f, s2_ = 0.5f, meta_ = 0, mez_ = 0;
    float env_ = 0, g_ = 1, metaG_ = 1, sube_ = 0.01f, baja_ = 0.001f, xL_ = 0, xR_ = 0, tL_ = 0, tR_ = 0, tono_ = 0.5f, cL_ = 0, cR_ = 0, fase_ = 0;
    Svf a_, b_;
    std::vector<float> l_, r_;
    size_t w_ = 0;
};

}  // namespace auroralab
