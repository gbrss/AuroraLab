// Ácida: bajo monofónico con filtro en escalera de cuatro polos.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
//
// Escrito desde teoría pública: osciladores PolyBLEP y filtro con topología
// conservada (TPT) y retroalimentación sin retardo.
#pragma once

#include <algorithm>
#include <array>
#include <cmath>

#include "auroralab/Engine.h"

namespace auroralab {

constexpr double kPi = 3.14159265358979323846;

class VozAcida {
public:
    static constexpr int kSobre = 2;      // sobremuestreo
    static constexpr int kControl = 16;   // muestras entre cálculos lentos

    void preparar(double fs) {
        fs_ = fs;
        fs2_ = fs * kSobre;
        coefAtaque_ = 1.f - std::exp(-1.f / float(0.0025 * fs));
        coefSoltar_ = 1.f - std::exp(-1.f / float(0.009 * fs));
        coefDC_ = float(std::exp(-2 * kPi * 12.0 / fs));
        callar();
    }

    void callar() {
        nPila_ = 0; puerta_ = false; amp_ = 0; envF_ = 0; fase_ = 0; flexion_ = 0;
        s_.fill(0); dcX_ = dcY_ = 0; retardo_.fill(0); cuenta_ = 0;
    }

    void param(Acida p, float v) { meta_[size_t(p)] = v; }
    void flexion(float semitonos) { flexion_ = semitonos; }

    // Con otra nota sostenida, la nueva se liga: cambia de altura deslizando,
    // sin volver a disparar la envolvente.
    void on(int altura, float fuerza) {
        const bool ligar = nPila_ > 0;
        quitar(altura);
        if (nPila_ == int(pila_.size())) { std::copy(pila_.begin() + 1, pila_.end(), pila_.begin()); --nPila_; }
        pila_[size_t(nPila_++)] = altura;
        destino_ = float(altura);
        if (!ligar) {
            // En silencio no hay nada que suavizar: la nota parte con sus valores.
            if (amp_ < 1e-3f) { suave_ = meta_; s_.fill(0); retardo_.fill(0); cuenta_ = 0; }
            tono_ = destino_;
            fuerza_ = fuerza;
            acento_ = fuerza > 0.88f ? meta_[size_t(Acida::Acento)] : 0.f;
            envF_ = 1; puerta_ = true; faseV_ = 0;
        }
    }
    void off(int altura) {
        const bool era = nPila_ > 0 && pila_[size_t(nPila_ - 1)] == altura;
        quitar(altura);
        if (nPila_ == 0) puerta_ = false;
        else if (era) destino_ = float(pila_[size_t(nPila_ - 1)]);
    }
    void soltarTodo() { nPila_ = 0; puerta_ = false; }

    bool activa() const { return puerta_ || amp_ > 1e-5f; }

    float siguiente() {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        amp_ += ((puerta_ ? 1.f : 0.f) - amp_) * (puerta_ ? coefAtaque_ : coefSoltar_);
        float x = 0;
        for (int i = 0; i < kSobre; ++i) x = diezmar(paso());
        const float y = x - dcX_ + coefDC_ * dcY_;
        dcX_ = x; dcY_ = y;
        return y * amp_ * gan_;
    }

private:
    float v(Acida p) const { return suave_[size_t(p)]; }

    void quitar(int altura) {
        int j = 0;
        for (int i = 0; i < nPila_; ++i) if (pila_[size_t(i)] != altura) pila_[size_t(j++)] = pila_[size_t(i)];
        nPila_ = j;
    }

    void lento() {
        const float dt = float(kControl / fs_);
        const float k = 1.f - std::exp(-dt / 0.008f);
        for (size_t i = 0; i < suave_.size(); ++i) suave_[i] += (meta_[i] - suave_[i]) * k;

        const float tDes = 0.004f + v(Acida::Deslizar) * 0.14f;
        tono_ += (destino_ - tono_) * (1.f - std::exp(-dt / tDes));
        const float semis = tono_ + flexion_ + (v(Acida::Afinar) - 0.5f) * 24.f - 69.f;
        inc_ = std::min(0.45, 440.0 * std::pow(2.0, double(semis) / 12.0) / fs2_);

        // El acento abre más el filtro y acorta la caída.
        const float caida = (0.05f + v(Acida::Caida) * v(Acida::Caida) * 1.6f) * (1.f - 0.45f * acento_);
        envF_ *= std::exp(-dt / caida);

        faseV_ += dt * (0.15f + v(Acida::VaivenRitmo) * v(Acida::VaivenRitmo) * 14.f);
        if (faseV_ >= 1) faseV_ -= 1;
        const float vaiven = std::sin(float(2 * kPi) * faseV_) * v(Acida::VaivenFondo) * 2.5f;

        const float oct = v(Acida::Corte) * 6.3f + v(Acida::Envolvente) * (3.2f + 1.6f * acento_) * envF_ + vaiven;
        const double fc = std::clamp(75.0 * std::pow(2.0, double(oct)), 20.0, std::min(17000.0, fs_ * 0.45));
        const float g = float(std::tan(kPi * fc / fs2_));
        G_ = g / (1.f + g);
        k_ = v(Acida::Resonancia) * 4.15f + acento_ * 0.25f * v(Acida::Resonancia);
        comp_ = 1.f + k_ * 0.32f;

        const float sat = v(Acida::Saturacion);
        empuje_ = 1.f + sat * sat * 22.f;
        igual_ = 1.f / std::pow(empuje_, 0.55f);
        gan_ = v(Acida::Volumen) * v(Acida::Volumen) * (0.35f + 0.65f * fuerza_) * (1.f + 0.45f * acento_) * 0.95f;
        onda_ = std::clamp(int(meta_[size_t(Acida::Onda)] * 3.f + 0.5f), 0, 3);
    }

    static float blep(double t, double dt) {
        if (t < dt) { t /= dt; return float(t + t - t * t - 1.0); }
        if (t > 1.0 - dt) { t = (t - 1.0) / dt; return float(t * t + t + t + 1.0); }
        return 0;
    }

    float oscilador() {
        float y;
        switch (onda_) {
            case 1: {
                double m = fase_ + 0.5; if (m >= 1) m -= 1;
                y = (fase_ < 0.5 ? 0.8f : -0.8f) + 0.8f * (blep(fase_, inc_) - blep(m, inc_));
                break;
            }
            case 2: y = float(4.0 * std::fabs(fase_ - 0.5) - 1.0) * 1.2f; break;
            case 3: y = float(std::sin(2 * kPi * fase_)) * 1.2f; break;
            default: y = float(2.0 * fase_ - 1.0) - blep(fase_, inc_);
        }
        fase_ += inc_;
        if (fase_ >= 1) fase_ -= 1;
        return y;
    }

    // tanh racional: exacta en el origen y acotada a ±1.
    static float curva(float x) {
        x = std::clamp(x, -3.f, 3.f);
        return x * (27.f + x * x) / (27.f + 9.f * x * x);
    }

    float paso() {
        const float x = oscilador() * comp_ * 0.7f;
        const float H = 1.f - G_, G2 = G_ * G_;
        const float S = H * (G2 * G_ * s_[0] + G2 * s_[1] + G_ * s_[2] + s_[3]);
        float u = curva((x - k_ * S) / (1.f + k_ * G2 * G2));
        for (float& s : s_) { const float a = (u - s) * G_; u = a + s; s = u + a; if (std::fabs(s) < 1e-18f) s = 0; }
        return curva(u * 1.3f * empuje_) * igual_;
    }

    // Filtro de media banda de 23 coeficientes para volver a la frecuencia base.
    float diezmar(float x) {
        static constexpr std::array<float, 6> h = {0.3140356f, -0.0933503f, 0.0432235f, -0.0195046f, 0.0074651f, -0.0018693f};
        for (size_t i = retardo_.size() - 1; i > 0; --i) retardo_[i] = retardo_[i - 1];
        retardo_[0] = x;
        float y = 0.5f * retardo_[11];
        for (size_t i = 0; i < h.size(); ++i) y += h[i] * (retardo_[10 - 2 * i] + retardo_[12 + 2 * i]);
        return y;
    }

    double fs_ = 48000, fs2_ = 96000, fase_ = 0, inc_ = 0;
    std::array<float, size_t(kParams)> meta_{}, suave_{};
    std::array<int, 16> pila_{};
    int nPila_ = 0, cuenta_ = 0, onda_ = 0;
    bool puerta_ = false;
    float amp_ = 0, envF_ = 0, fuerza_ = 0.8f, acento_ = 0, tono_ = 60, destino_ = 60, flexion_ = 0, faseV_ = 0;
    float G_ = 0.1f, k_ = 0, comp_ = 1, empuje_ = 1, igual_ = 1, gan_ = 0;
    float coefAtaque_ = 0.01f, coefSoltar_ = 0.01f, coefDC_ = 0.999f, dcX_ = 0, dcY_ = 0;
    std::array<float, 4> s_{};
    std::array<float, 23> retardo_{};
};

}  // namespace auroralab
