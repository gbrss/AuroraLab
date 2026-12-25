// Prisma: sintetizador sustractivo de ocho voces, en estéreo.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

struct VozPrisma : VozBase { double f1 = 0, f2 = 0, d1 = 0, d2 = 0; Envolvente env; float amp = 0, lado = 0; Svf a, b; };

class SintePrisma final : public Polifonica<VozPrisma, 8> {
public:
    static constexpr int kControl = 16;
    void preparar(double fs) override { fs_ = fs; gan_.preparar(fs); preparado(fs); callar(); }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            if (!v.env.paso(v.puerta, ataque_, caida_, sosten_, soltar_)) { v.viva = v.muere = false; continue; }
            v.amp += (v.env.v * v.toque - v.amp) * 0.2f;
            const float a = onda(o1_, v.f1, v.d1) * g1_, b = onda(o2_, v.f2, v.d2) * g2_;
            v.a.paso(a + b); v.b.paso(v.a.lp);
            const float y = v.b.lp * v.amp * v.corte;
            l += y * (1 - v.lado); r += y * (1 + v.lado);
        }
        const float g = gan_.paso(); l *= g; r *= g;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
    void iniciar(VozPrisma& v, bool nueva) override {
        v.fuerza = 0.35f + 0.65f * v.fuerza;
        if (nueva) {
            const double a = 0.5 + 0.5 * double(azar_()); v.f1 = a; v.f2 = a * 0.37; v.env = {}; v.amp = 0; v.a.limpiar(); v.b.limpiar();
            // Un acorde se abre a los lados; una nota sola queda al centro.
            static constexpr float lados[5] = {0, -0.28f, 0.28f, -0.14f, 0.14f};
            int n = 0; for (const auto& x : voces_) n += x.viva && x.puerta && !x.muere && &x != &v;
            v.lado = lados[size_t(n % 5)]; v.toque = v.fuerza;
        }
        v.env.partir(); lentoVoz(v);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        o1_ = q_.paso(Prisma::Onda1, 4); o2_ = q_.paso(Prisma::Onda2, 4);
        const float m = q_[Prisma::Mezcla];
        g1_ = std::cos(m * float(kPi / 2)); g2_ = std::sin(m * float(kPi / 2));
        const auto c2 = [&](Prisma x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Prisma::Ataque, 0.0008, 1.2); caida_ = c2(Prisma::Caida, 0.015, 1.6); soltar_ = c2(Prisma::Soltar, 0.006, 1.5); sosten_ = q_[Prisma::Sosten];
        const float v = q_[Prisma::Volumen], ri = q_[Prisma::VaivenRitmo]; gan_.meta = v * v * 0.31f;
        lfo_ += dt * (0.12f + ri * ri * 12.f); if (lfo_ >= 1) lfo_ -= 1;
        vaiven_ = seno_(lfo_) * q_[Prisma::VaivenFondo] * 2.2f;
        for (auto& x : voces_) if (x.viva) lentoVoz(x);
    }
    void lentoVoz(VozPrisma& v) {
        const double semis = double(v.altura) + double(flexion_), hz = hercios(semis), des = std::pow(2.0, double(q_[Prisma::Desafinar]) * 0.35 / 12);
        v.d1 = std::min(0.45, hz / des / fs_); v.d2 = std::min(0.45, hz * des / fs_);
        const float oct = q_[Prisma::Corte] * 7.6f + q_[Prisma::Envolvente] * 5.f * v.env.v * (0.5f + 0.5f * v.toque) + vaiven_ + float(semis - 60) / 12.f * 0.35f;
        const double fc = std::min(18000.0, 65.0 * std::pow(2.0, double(oct)));
        v.a.poner(fc, 1.42f - q_[Prisma::Resonancia] * 1.3f, fs_); v.b.poner(fc, 1.3f, fs_);
    }
    float onda(int o, double& f, double d) const {
        float y;
        switch (o) {
            case 1: y = 0.75f * borde_.cuadrada(f, d); break;
            case 2: y = 1.1f * borde_.triangulo(f, d); break;
            case 3: y = 1.1f * seno_(float(f)); break;
            default: y = borde_.sierra(f, d);
        }
        f += d; if (f >= 1) f -= 1;
        return y;
    }

    double fs_ = 48000;
    Perillas<Prisma> q_;
    Seno seno_;
    Borde borde_;
    Ganancia gan_;
    Azar azar_;
    int cuenta_ = 0, o1_ = 0, o2_ = 0;
    float g1_ = 1, g2_ = 0, ataque_ = 0.01f, caida_ = 0.01f, soltar_ = 0.01f, sosten_ = 1, lfo_ = 0, vaiven_ = 0;
};

}  // namespace auroralab
