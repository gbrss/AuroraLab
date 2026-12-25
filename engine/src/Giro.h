// Giro: órgano de ruedas con nueve barras, percusión, clic y parlante giratorio.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

class OrganoGiro final : public Maquina {
public:
    static constexpr int kRuedas = 128, kControl = 32, kLinea = 512;
    void preparar(double fs) override {
        fs_ = fs; gan_.preparar(fs); for (int i = 0; i < kRuedas; ++i) base_[size_t(i)] = float(std::min(0.45, hercios(i) / fs));
        cruce_.poner(800, 1.4f, fs); tapa_.poner(5200, 1.2f, fs); callar();
    }
    void callar() override {
        q_.saltar(); gan_.saltar(); teclas_.fill(0); amp_.fill(0); meta_.fill(0); nAct_ = 0; nTeclas_ = 0; perc_ = clic_ = 0; percN_ = 0; cuenta_ = 0; flexion_ = 0; lineaA_.fill(0); lineaB_.fill(0);
        for (int i = 0; i < kRuedas; ++i) fase_[size_t(i)] = float((i * 37) % 128) / 128.f;
        cruce_.limpiar(); tapa_.limpiar(); quieto_ = 0; hzA_ = 0.8f; hzB_ = 0.7f;
    }
    void param(int p, float v) override { q_.poner(p, v); if (p < 9) sucia_ = true; }
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { teclas_.fill(0); nTeclas_ = 0; sucia_ = true; }
    void off(int n) override { if (teclas_[size_t(n)]) { teclas_[size_t(n)] = 0; --nTeclas_; sucia_ = true; } }
    void on(int n, float fuerza) override {
        if (!activa()) { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
        // La percusión suena solo si no había otra tecla abajo, como en los órganos de ruedas.
        if (!nTeclas_) { perc_ = 1; percN_ = 0; }
        if (percN_ < int(percT_.size()) && perc_ > 0.5f) percT_[size_t(percN_++)] = {n, 0.f};
        if (!teclas_[size_t(n)]) ++nTeclas_;
        teclas_[size_t(n)] = 0.6f + 0.4f * fuerza; clic_ = 1; sucia_ = true; quieto_ = 0;
    }
    bool activa() const override { return nTeclas_ > 0 || nAct_ > 0 || quieto_ < 4000; }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        float x = 0;
        for (int k = 0; k < nAct_; ++k) {
            const size_t i = size_t(act_[size_t(k)]);
            amp_[i] += (meta_[i] - amp_[i]) * 0.012f;
            x += seno_(fase_[i]) * amp_[i];
            fase_[i] += base_[i] * tono_; if (fase_[i] >= 1) fase_[i] -= 1;
        }
        if (perc_ > 1e-3f && percNivel_ > 0) {
            float y = 0;
            for (int k = 0; k < percN_; ++k) { auto& t = percT_[size_t(k)]; y += seno_(t.f); t.f += base_[size_t(std::min(t.n + 19, 127))] * tono_; if (t.f >= 1) t.f -= 1; }
            x += y * perc_ * percNivel_; perc_ -= perc_ * (nTeclas_ ? percBaja_ : std::max(percBaja_, clicBaja_ * 0.3f));
        }
        if (clic_ > 1e-3f) { x += azar_() * clic_ * clicNivel_; clic_ -= clic_ * clicBaja_; }
        x *= 0.33f;
        // Preamplificador a válvulas: con poca saturación casi no toca el sonido.
        x = std::tanh(x * empuje_) / empujeC_;
        quieto_ = std::fabs(x) > 1e-4f ? 0 : std::min(quieto_ + 1, 100000);
        girar(x, l, r);
        const float g = gan_.paso(); l *= g; r *= g;
    }

private:
    void repartir() {
        static constexpr int salto[9] = {-12, 7, 0, 12, 19, 24, 28, 31, 36};
        meta_.fill(0);
        for (int n = 0; n < 128; ++n) if (teclas_[size_t(n)] > 0) for (int b = 0; b < 9; ++b) {
            const float v = q_.meta[size_t(b)]; if (v <= 0.01f) continue;
            int i = n + salto[b]; while (i > 114) i -= 12; while (i < 12) i += 12;
            meta_[size_t(i)] += v * v * teclas_[size_t(n)];
        }
        // Muchas teclas a la vez no se suman enteras: las ruedas comparten el mismo eje.
        const float k = 1.f / std::sqrt(1.f + 0.22f * float(std::max(0, nTeclas_ - 1)));
        for (auto& m : meta_) m = std::min(m * k, 1.6f);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        if (sucia_) { sucia_ = false; repartir(); }
        nAct_ = 0;
        for (int i = 0; i < kRuedas; ++i) { if (meta_[size_t(i)] > 0 || amp_[size_t(i)] > 1e-4f) act_[size_t(nAct_++)] = i; else amp_[size_t(i)] = 0; }
        const float vib = q_[Giro::Vibrato];
        lfo_ += 6.8f * dt; if (lfo_ >= 1) lfo_ -= 1;
        tono_ = std::pow(2.f, (flexion_ + vib * vib * 0.55f * seno_(lfo_)) / 12.f);
        percNivel_ = q_[Giro::Percusion] * q_[Giro::Percusion] * 1.6f; percBaja_ = coeficiente(0.04 + double(q_[Giro::PercusionCaida]) * 0.7, fs_);
        clicNivel_ = q_[Giro::Clic] * q_[Giro::Clic] * 1.1f * escalaRuido(fs_); clicBaja_ = coeficiente(0.0025, fs_);
        const float s = q_[Giro::Saturacion], v = q_[Giro::Volumen];
        empuje_ = 0.6f + s * s * 6.f; empujeC_ = std::pow(empuje_, 0.72f); gan_.meta = v * v * 0.8f;
        // La bocina cambia de velocidad rápido y el tambor, más pesado, tarda.
        const float m = q_[Giro::Velocidad];
        hzA_ += (0.8f + m * 5.9f - hzA_) * (1.f - std::exp(-dt / 0.35f)); hzB_ += (0.7f + m * 4.9f - hzB_) * (1.f - std::exp(-dt / 1.6f));
        fondo_ = q_[Giro::Fondo];
    }
    void girar(float x, float& l, float& r) {
        cruce_.paso(x);
        tapa_.paso(cruce_.hp + cruce_.bp * 0.5f);
        const float grave = cruce_.lp + cruce_.bp * 0.7f, agudo = tapa_.lp;
        lineaA_[size_t(w_)] = agudo; lineaB_[size_t(w_)] = grave;
        fA_ += hzA_ / float(fs_); if (fA_ >= 1) fA_ -= 1;
        fB_ -= hzB_ / float(fs_); if (fB_ < 0) fB_ += 1;
        const float ms = float(fs_) * 0.001f, a = seno_(fA_), b = seno_(fA_ + 0.25f), c = seno_(fB_), d = seno_(fB_ + 0.25f), k = fondo_;
        const auto leer = [&](const std::array<float, kLinea>& t, float atras) { const float p = float(w_) - std::min(atras, float(kLinea - 3)) + float(kLinea); const int i = int(p); const float q = p - float(i); const float u = t[size_t(i & (kLinea - 1))]; return u + (t[size_t((i + 1) & (kLinea - 1))] - u) * q; };
        const float mm = std::min(ms, float(kLinea) / 3.f);
        l = leer(lineaA_, (0.9f + 0.55f * k * a) * mm) * (1 - k * 0.38f * (0.5f + 0.5f * b)) + leer(lineaB_, (0.7f + 0.3f * k * c) * mm) * (1 - k * 0.22f * (0.5f + 0.5f * d));
        r = leer(lineaA_, (0.9f - 0.55f * k * a) * mm) * (1 - k * 0.38f * (0.5f - 0.5f * b)) + leer(lineaB_, (0.7f - 0.3f * k * c) * mm) * (1 - k * 0.22f * (0.5f - 0.5f * d));
        w_ = (w_ + 1) & (kLinea - 1);
    }
    struct Toque { int n; float f; };
    double fs_ = 48000;
    Perillas<Giro> q_;
    Seno seno_;
    Ganancia gan_;
    Azar azar_;
    std::array<float, 128> teclas_{}, base_{}, fase_{}, amp_{}, meta_{};
    std::array<int, 128> act_{};
    std::array<Toque, 6> percT_{};
    std::array<float, kLinea> lineaA_{}, lineaB_{};
    int nAct_ = 0, nTeclas_ = 0, percN_ = 0, cuenta_ = 0, w_ = 0, quieto_ = 100000;
    bool sucia_ = true;
    float perc_ = 0, percNivel_ = 0, percBaja_ = 0.001f, clic_ = 0, clicNivel_ = 0, clicBaja_ = 0.01f, tono_ = 1, lfo_ = 0, empuje_ = 1, empujeC_ = 1;
    float hzA_ = 0.8f, hzB_ = 0.7f, fA_ = 0, fB_ = 0, fondo_ = 0.6f, flexion_ = 0;
    Svf cruce_, tapa_;
};

}  // namespace auroralab
