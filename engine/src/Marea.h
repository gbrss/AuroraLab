// Marea: siete sierras por voz, abiertas en estéreo.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

struct VozMarea : VozBase { std::array<double, 7> f{}, d{}; double fs = 0, ds = 0, tono = 60; Envolvente env; float amp = 0; Svf l, r, l2, r2; };

class SinteMarea final : public Polifonica<VozMarea, 7> {
public:
    static constexpr int kControl = 16;
    void preparar(double fs) override { fs_ = fs; gan_.preparar(fs); preparado(fs); callar(); }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; ultimo_ = -1; }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            if (!v.env.paso(v.puerta, ataque_, caida_, sosten_, soltar_)) { v.viva = v.muere = false; continue; }
            v.amp += (v.env.v * v.toque - v.amp) * 0.1f;
            float a = 0, b = 0;
            for (size_t i = 0; i < 7; ++i) {
                const float y = borde_.sierra(v.f[i], v.d[i]);
                a += y * gl_[i]; b += y * gr_[i];
                v.f[i] += v.d[i]; if (v.f[i] >= 1) v.f[i] -= 1;
            }
            float c = azar_() * ruido_;
            if (sub_ > 1e-4f) c += borde_.cuadrada(v.fs, v.ds) * sub_;
            v.fs += v.ds; if (v.fs >= 1) v.fs -= 1;
            v.l.paso(a + c); v.r.paso(b + c); v.l2.paso(v.l.lp); v.r2.paso(v.r.lp);
            const float am = v.amp * v.corte; l += v.l2.lp * am; r += v.r2.lp * am;
        }
        const float g = gan_.paso(); l *= g; r *= g;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
    void iniciar(VozMarea& v, bool nueva) override {
        v.fuerza = 0.35f + 0.65f * v.fuerza;
        if (nueva) { for (auto& f : v.f) f = 0.5 + 0.5 * double(azar_()); v.fs = 0; v.env = {}; v.amp = 0; for (auto* s : {&v.l, &v.r, &v.l2, &v.r2}) s->limpiar(); }
        v.env.partir(); v.tono = ultimo_ >= 0 && q_[Marea::Deslizar] > 0.01f ? ultimo_ : double(v.altura); ultimo_ = double(v.altura);
        lentoVoz(v);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        const float m = q_[Marea::Mezcla], an = q_[Marea::Anchura];
        // Las seis de los lados se reparten alternadas para que el centro no quede hueco.
        static constexpr float lado[7] = {-1, 0.66f, -0.33f, 0, 0.33f, -0.66f, 1};
        const float centro = 1 - m * 0.45f, lados = m * 0.62f, k = 0.62f / std::sqrt(centro * centro + 6 * lados * lados);
        for (size_t i = 0; i < 7; ++i) { const float g = (i == 3 ? centro : lados) * k, p = lado[i] * an; gl_[i] = g * (1 - p); gr_[i] = g * (1 + p); }
        const auto c2 = [&](Marea x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Marea::Ataque, 0.001, 1.4); caida_ = c2(Marea::Caida, 0.015, 1.6); soltar_ = c2(Marea::Soltar, 0.008, 1.8); sosten_ = q_[Marea::Sosten];
        sub_ = q_[Marea::Sub] * q_[Marea::Sub] * 0.7f; ruido_ = q_[Marea::Ruido] * q_[Marea::Ruido] * 0.7f * escalaRuido(fs_);
        const float v = q_[Marea::Volumen], ri = q_[Marea::VaivenRitmo]; gan_.meta = v * v * 0.52f;
        lfo_ += dt * (0.08f + ri * ri * 9.f); if (lfo_ >= 1) lfo_ -= 1;
        vaiven_ = seno_(lfo_) * q_[Marea::VaivenFondo] * 2.4f;
        const float d = q_[Marea::Deslizar]; desliza_ = d < 0.01f ? 1.f : 1.f - std::exp(-dt / (0.01f + d * d * 0.45f));
        for (auto& x : voces_) if (x.viva) lentoVoz(x);
    }
    void lentoVoz(VozMarea& v) {
        v.tono += (double(v.altura) - v.tono) * double(desliza_);
        const double semis = v.tono + double(flexion_), hz = hercios(semis), des = 0.01 + double(q_[Marea::Densidad] * q_[Marea::Densidad]) * 0.95;
        static constexpr double abre[7] = {-1, -0.63, -0.21, 0, 0.19, 0.6, 1};
        for (size_t i = 0; i < 7; ++i) v.d[i] = std::min(0.45, hz * std::pow(2.0, abre[i] * des / 12) / fs_);
        v.ds = std::min(0.45, hz * 0.5 / fs_);
        const float oct = q_[Marea::Corte] * 8.f + q_[Marea::Envolvente] * 5.f * v.env.v * (0.5f + 0.5f * v.fuerza) + vaiven_ + float(semis - 60) / 12.f * 0.35f;
        const double fc = std::min(18500.0, 70.0 * std::pow(2.0, double(oct)));
        const float res = 1.42f - q_[Marea::Resonancia] * 1.3f;
        v.l.poner(fc, res, fs_); v.r = copiar(v.r, v.l); v.l2.poner(fc, 1.3f, fs_); v.r2 = copiar(v.r2, v.l2);
    }
    static Svf copiar(const Svf& estado, const Svf& coef) { Svf s = coef; s.s1 = estado.s1; s.s2 = estado.s2; return s; }
    double fs_ = 48000, ultimo_ = -1;
    Perillas<Marea> q_;
    Seno seno_;
    Borde borde_;
    Ganancia gan_;
    Azar azar_;
    int cuenta_ = 0;
    std::array<float, 7> gl_{}, gr_{};
    float ataque_ = 0.1f, caida_ = 0.01f, soltar_ = 0.01f, sosten_ = 1, sub_ = 0, ruido_ = 0, lfo_ = 0, vaiven_ = 0, desliza_ = 1;
};

}  // namespace auroralab
