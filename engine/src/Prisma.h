// Prisma: sintetizador sustractivo de ocho voces, en estéreo.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

class SintePrisma final : public Maquina {
public:
    static constexpr int kVoces = 8, kControl = 16;

    void preparar(double fs) override { fs_ = fs; callar(); }
    void callar() override { for (auto& v : voces_) v = {}; suave_ = meta_; flexion_ = 0; }
    void param(int p, float v) override { if (p < int(meta_.size())) meta_[size_t(p)] = v; }
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { for (auto& v : voces_) v.puerta = false; }
    bool activa() const override { for (const auto& v : voces_) if (v.viva) return true; return false; }

    void on(int altura, float fuerza) override {
        if (!activa()) { suave_ = meta_; cuenta_ = 0; }
        Voz* e = nullptr;
        for (auto& v : voces_) if (v.viva && v.altura == altura) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (!v.viva) { e = &v; break; }
        // Sin voces libres se toma la más antigua, y antes una que ya se soltó.
        if (!e) for (auto& v : voces_) if (!e || (e->puerta && !v.puerta) || (e->puerta == v.puerta && v.turno < e->turno)) e = &v;
        const bool nueva = !e->viva;
        if (nueva) { *e = {}; const double a = 0.5 + 0.5 * double(azar_()); e->f1 = a; e->f2 = a * 0.37; }
        e->viva = e->puerta = true; e->subiendo = true;
        e->altura = altura; e->fuerza = 0.35f + 0.65f * fuerza; e->turno = ++turno_;
        e->pan = 0.28f * float((turno_ % 3) - 1);
        lentoVoz(*e);
    }
    void off(int altura) override { for (auto& v : voces_) if (v.viva && v.altura == altura) v.puerta = false; }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva) continue;
            if (!v.puerta) { v.env -= v.env * soltar_; if (v.env < 1e-4f) { v.viva = false; continue; } }
            else if (v.subiendo) { v.env += ataque_ * (1.25f - v.env); if (v.env >= 1) { v.env = 1; v.subiendo = false; } }
            else v.env += (sosten_ - v.env) * caida_;
            v.amp += (v.env * v.fuerza - v.amp) * 0.2f;
            const float a = onda(o1_, v.f1, v.d1) * g1_, b = onda(o2_, v.f2, v.d2) * g2_;
            v.a.paso(a + b); v.b.paso(v.a.lp);
            const float y = v.b.lp * v.amp;
            l += y * (1 - v.pan); r += y * (1 + v.pan);
        }
        l *= gan_; r *= gan_;
    }

private:
    struct Voz {
        bool viva = false, puerta = false, subiendo = false;
        int altura = 60, turno = 0;
        float fuerza = 0, env = 0, amp = 0, pan = 0;
        double f1 = 0, f2 = 0, d1 = 0, d2 = 0;
        Svf a, b;
    };
    float p(Prisma x) const { return suave_[size_t(x)]; }

    void lento() {
        const float dt = float(kControl / fs_), k = 1.f - std::exp(-dt / 0.01f);
        for (size_t i = 0; i < suave_.size(); ++i) suave_[i] += (meta_[i] - suave_[i]) * k;
        o1_ = std::clamp(int(meta_[size_t(Prisma::Onda1)] * 3.f + 0.5f), 0, 3);
        o2_ = std::clamp(int(meta_[size_t(Prisma::Onda2)] * 3.f + 0.5f), 0, 3);
        const float m = p(Prisma::Mezcla);
        g1_ = std::cos(m * float(kPi / 2)); g2_ = std::sin(m * float(kPi / 2));
        const auto coef = [&](float s) { return 1.f - float(std::exp(-1.0 / (double(s) * fs_))); };
        const auto c2 = [&](Prisma x, float a, float b) { return a + p(x) * p(x) * b; };
        ataque_ = coef(c2(Prisma::Ataque, 0.0008f, 1.2f)); caida_ = coef(c2(Prisma::Caida, 0.015f, 1.6f)); soltar_ = coef(c2(Prisma::Soltar, 0.006f, 1.5f));
        sosten_ = p(Prisma::Sosten);
        gan_ = p(Prisma::Volumen) * p(Prisma::Volumen) * 0.34f;
        lfo_ += dt * (0.12f + p(Prisma::VaivenRitmo) * p(Prisma::VaivenRitmo) * 12.f);
        if (lfo_ >= 1) lfo_ -= 1;
        vaiven_ = std::sin(float(2 * kPi) * lfo_) * p(Prisma::VaivenFondo) * 2.2f;
        for (auto& v : voces_) if (v.viva) lentoVoz(v);
    }
    void lentoVoz(Voz& v) {
        const double semis = double(v.altura) + double(flexion_) - 69, hz = 440 * std::pow(2.0, semis / 12);
        const double des = std::pow(2.0, double(p(Prisma::Desafinar)) * 0.35 / 12);
        v.d1 = std::min(0.45, hz / des / fs_); v.d2 = std::min(0.45, hz * des / fs_);
        const float oct = p(Prisma::Corte) * 7.6f + p(Prisma::Envolvente) * 5.f * v.env * (0.5f + 0.5f * v.fuerza) + vaiven_ + float(semis + 9) / 12.f * 0.35f;
        const double fc = std::min(18000.0, 65.0 * std::pow(2.0, double(oct)));
        const float q = 1.42f - p(Prisma::Resonancia) * 1.3f;
        v.a.poner(fc, q, fs_); v.b.poner(fc, 1.3f, fs_);
    }
    static float onda(int o, double& f, double d) {
        float y;
        switch (o) {
            case 1: { double m = f + 0.5; if (m >= 1) m -= 1; y = (f < 0.5 ? 0.75f : -0.75f) + 0.75f * (blep(f, d) - blep(m, d)); break; }
            case 2: y = float(4.0 * std::fabs(f - 0.5) - 1.0) * 1.1f; break;
            case 3: y = float(std::sin(2 * kPi * f)) * 1.1f; break;
            default: y = float(2.0 * f - 1.0) - blep(f, d);
        }
        f += d; if (f >= 1) f -= 1;
        return y;
    }

    double fs_ = 48000;
    std::array<Voz, kVoces> voces_{};
    std::array<float, size_t(Prisma::Total)> meta_{}, suave_{};
    int cuenta_ = 0, turno_ = 0, o1_ = 0, o2_ = 0;
    float g1_ = 1, g2_ = 0, ataque_ = 0.01f, caida_ = 0.01f, soltar_ = 0.01f, sosten_ = 1, gan_ = 0, lfo_ = 0, vaiven_ = 0, flexion_ = 0;
    Azar azar_;
};

}  // namespace auroralab
