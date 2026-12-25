// Pulso: caja de ritmos de ocho golpes. Cada uno se sintetiza o, si se le pone una, toca una grabación.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Muestra.h"

namespace auroralab {

class CajaPulso final : public Maquina {
public:
    ~CajaPulso() override { delete z_; delete antes_; }
    void preparar(double fs) override { fs_ = fs; dt_ = float(1.0 / fs); ruido_ = escalaRuido(fs); callar(); }
    void callar() override { for (auto& g : g_) g = {}; for (auto& m : m_) m = {}; toques_.fill(0); }
    void param(int p, float v) override { if (p < int(v_.size())) v_[size_t(p)] = v; }
    void flexion(float) override {}
    void off(int) override {}  // un golpe suena completo aunque se suelte
    void soltarTodo() override { for (auto& g : g_) if (g.viva) g.corte = 0.006f; for (auto& m : m_) if (m.viva) m.corta = std::exp(-dt_ / 0.006f); }
    bool activa() const override { for (const auto& g : g_) if (g.viva) return true; for (const auto& m : m_) if (m.viva) return true; return false; }

    void on(int altura, float fuerza) override {
        const int i = golpeDe(altura);
        // El plato cerrado apaga el abierto, como en una batería.
        if (i == int(Golpe::Plato) && g_[size_t(Golpe::Abierto)].viva) g_[size_t(Golpe::Abierto)].corte = 0.004f;
        if (i == int(Golpe::Plato)) for (auto& m : m_) if (m.viva && m.golpe == int(Golpe::Abierto)) m.corta = std::exp(-dt_ / 0.004f);
        if (grabado(i, fuerza)) { if (g_[size_t(i)].viva) g_[size_t(i)].corte = 0.002f; return; }
        Voz& g = g_[size_t(i)];
        const float tono = val(i, Pulso::Tono), at = val(i, Pulso::Ataque), ca = val(i, Pulso::Caida);
        // Lo que quedaba sonando se desvanece en vez de cortarse con un clic.
        const float resto = g.viva ? g.ultima + g.resto : 0.f;
        const auto f = g.f;
        g = {};
        g.f = f;
        g.resto = resto;
        g.viva = true;
        g.fuerza = fuerza * fuerza * 0.7f + fuerza * 0.3f;
        g.ataque = at;
        const float oct = (tono - 0.5f) * 2.f, c2 = ca * ca;
        const auto cae = [&](float s) { return std::exp(-dt_ / s); };
        switch (Golpe(i)) {
            case Golpe::Bombo:
                g.base = 47 * std::pow(2.f, oct * 0.9f); g.barrido = g.base * (1.5f + at * 7.f);
                g.kBarrido = cae(0.012f + 0.012f * (1 - at)); g.k = cae(0.05f + c2 * 0.6f); g.kRuido = cae(0.0025f);
                g.f[0].poner(3200, 1, fs_);
                break;
            case Golpe::Caja:
                g.base = 178 * std::pow(2.f, oct * 0.7f); g.barrido = g.base * 0.6f; g.kBarrido = cae(0.01f);
                g.k = cae(0.03f + c2 * 0.16f); g.kRuido = cae(0.035f + c2 * 0.42f);
                g.f[0].poner(1500 * std::pow(2.f, oct * 0.4f), 0.9f, fs_); g.f[1].poner(9000, 1, fs_);
                break;
            case Golpe::Palma:
                g.k = cae(0.03f + c2 * 0.4f); g.kRuido = cae(0.0045f);
                g.f[0].poner(1150 * std::pow(2.f, oct * 0.8f), 0.55f, fs_); g.f[1].poner(700, 1, fs_);
                break;
            case Golpe::Aro:
                g.base = 830 * std::pow(2.f, oct * 0.8f); g.k = cae(0.006f + c2 * 0.09f); g.kRuido = cae(0.0015f);
                g.f[0].poner(2500, 0.7f, fs_);
                break;
            case Golpe::Plato: case Golpe::Abierto:
                g.base = 318 * std::pow(2.f, oct * 0.6f);
                g.k = cae(i == int(Golpe::Plato) ? 0.012f + c2 * 0.14f : 0.05f + c2 * 0.75f); g.kRuido = cae(0.006f);
                g.f[0].poner(7200 * std::pow(2.f, oct * 0.25f), 0.8f, fs_); g.f[1].poner(6200, 1, fs_);
                break;
            case Golpe::Tom: {
                const float n = altura >= 41 && altura <= 50 ? float(altura - 45) : altura >= 60 && altura <= 66 ? 9.f : 0.f;
                g.base = 112 * std::pow(2.f, oct * 0.9f + n / 12.f * 1.25f); g.barrido = g.base * (0.25f + at * 1.3f);
                g.kBarrido = cae(0.035f); g.k = cae(0.06f + c2 * 0.7f); g.kRuido = cae(0.004f);
                g.f[0].poner(1800, 1, fs_);
                break;
            }
            default:
                g.base = 571 * std::pow(2.f, oct * 0.7f); g.k = cae(0.025f + c2 * 0.5f); g.kRuido = cae(0.012f);
                g.f[0].poner(g.base * 1.9f, 0.5f, fs_);
        }
        for (auto& x : g.f) x.limpiar();
    }

    void siguiente(float& l, float& r) override {
        l = r = 0;
        for (int i = 0; i < 8; ++i) {
            Voz& g = g_[size_t(i)];
            if (!g.viva) continue;
            const float niv = val(i, Pulso::Nivel);
            static constexpr float gan[8] = {1.1f, 0.75f, 0.75f, 0.57f, 0.65f, 0.65f, 1.f, 0.53f};
            float y = golpe(Golpe(i), g) * g.fuerza * niv * niv * gan[i];
            if (g.corte > 0) { g.cierre *= std::exp(-dt_ / g.corte); y *= g.cierre; }
            g.ultima = y;
            g.resto *= 1.f - 500.f * dt_;
            y += g.resto;
            static constexpr float pan[8] = {0, 0, 0.12f, -0.2f, 0.25f, 0.25f, -0.25f, -0.32f};
            l += y * (1 - std::max(0.f, pan[i])); r += y * (1 + std::min(0.f, pan[i]));
            if (++g.edad > 64 && (g.env + g.envR < 2e-4f || g.cierre < 1e-3f)) g.viva = false;
        }
        for (auto& m : m_) {
            if (!m.viva) continue;
            float a, b; m.lector.leer(*m.z->t.g, m.pos, a, b);
            const float niv = val(m.golpe, Pulso::Nivel), g = m.fuerza * niv * niv * 0.62f * m.cola * (1 + m.pega);
            l += a * g * m.z->gl; r += b * g * m.z->gr;
            m.cola *= m.baja * m.corta; m.pega *= m.kPega; m.pos += m.paso;
            if (m.pos >= m.z->t.fin || m.cola < 1e-4f) m.viva = false;
        }
    }

    // Lo que suena termina con su grabación, que se guarda un cambio más.
    Recurso* recibir(Recurso* r) override {
        if (r->clase != Recurso::kZonas) return r;
        for (auto& m : m_) if (m.viva) { if (antes_ && antes_->tiene(m.z)) m.viva = false; else m.corta = std::exp(-dt_ / 0.002f); }
        Recurso* sale = antes_; antes_ = z_; z_ = static_cast<ParZonas*>(r);
        return sale;
    }

private:
    struct Voz {
        bool viva = false;
        int edad = 0;
        float fuerza = 0, ataque = 0.5f, base = 0, barrido = 0, kBarrido = 0, env = 1, k = 0.99f, envR = 1, kRuido = 0.9f;
        float ultima = 0, resto = 0, corte = 0, cierre = 1;
        std::array<double, 6> fase{};
        std::array<Svf, 2> f{};
    };

    struct Grabado {
        bool viva = false; int golpe = 0;
        const ParZonas::Una* z = nullptr;
        double pos = 0, paso = 1;
        Lector lector;
        float fuerza = 0, cola = 1, baja = 1, corta = 1, pega = 0, kPega = 0.99f;
    };

    // Toca la grabación de ese golpe. Devuelve false si no tiene.
    bool grabado(int i, float fuerza) {
        if (!z_) return false;
        const int f = fuerzaMidi(fuerza); const unsigned van = toques_[size_t(i)];
        const ParZonas::Una* z = nullptr; bool alguna = false;
        for (const auto& u : z_->z) { if (u.t.g && i >= u.desde && i <= u.hasta) alguna = true; if (u.para(i, f, van)) { z = &u; break; } }
        if (!alguna) return false;
        ++toques_[size_t(i)]; if (!z) return true;
        // La anterior del mismo golpe se apaga en dos milésimas mientras parte la nueva.
        Grabado* e = nullptr; for (auto& m : m_) { if (m.viva && m.golpe == i) m.corta = std::min(m.corta, std::exp(-dt_ / 0.002f)); if (!m.viva && !e) e = &m; }
        if (!e) { e = &m_[0]; for (auto& m : m_) if (m.cola < e->cola) e = &m; }
        const float tono = val(i, Pulso::Tono), at = val(i, Pulso::Ataque), ca = val(i, Pulso::Caida);
        *e = {}; e->viva = true; e->golpe = i; e->z = z;
        e->fuerza = fuerza * fuerza * 0.7f + fuerza * 0.3f;
        e->paso = std::min(z->t.porTecla(0, z->raiz - i - double(tono - 0.5f) * 24, fs_), 64.0); e->lector.velocidad(*z->t.g, e->paso);
        // A fondo, la caída es la de la grabación. "Golpe" refuerza o ablanda los primeros instantes.
        e->baja = ca > 0.98f ? 1.f : std::exp(-dt_ / (0.012f + ca * ca * ca * 1.6f));
        e->pega = at >= 0.5f ? (at - 0.5f) * 2.4f : (at - 0.5f) * 1.8f; e->kPega = std::exp(-dt_ / 0.014f);
        return true;
    }

    float val(int i, Pulso p) const { return v_[size_t(i * 4 + int(p))]; }
    float seno(double& f, float hz) { f += hz * dt_; if (f >= 1) f -= 1; return float(std::sin(2 * kPi * f)); }
    float cuadrada(double& f, float hz) {
        const double d = std::min(0.45, double(hz) * double(dt_));
        f += d; if (f >= 1) f -= 1;
        return borde_.cuadrada(f, d);
    }

    float golpe(Golpe i, Voz& g) {
        const float ru = azar_() * ruido_;
        float y = 0;
        switch (i) {
            case Golpe::Bombo: {
                g.f[0].paso(ru);
                const float x = seno(g.fase[0], g.base + g.barrido) * g.env * 1.5f;
                y = std::tanh(x) * 0.95f + g.f[0].lp * g.envR * g.ataque * 0.9f;
                break;
            }
            case Golpe::Caja:
                g.f[0].paso(ru); g.f[1].paso(g.f[0].hp);
                y = (seno(g.fase[0], g.base + g.barrido) * 0.6f + seno(g.fase[1], (g.base + g.barrido) * 1.83f) * 0.35f) * g.env
                    + g.f[1].lp * g.envR * (0.35f + 0.75f * g.ataque);
                break;
            case Golpe::Palma: {
                // Tres aplausos muy juntos y la cola de la sala.
                const float t = float(g.edad) * dt_;
                if ((t > 0.0095f && g.fase[0] < 1) || (t > 0.0205f && g.fase[0] < 2)) { g.fase[0] += 1; g.envR = 0.9f; }
                if (t < 0.0205f) g.env = 1;
                g.f[0].paso(ru); g.f[1].paso(g.f[0].bp);
                y = g.f[1].hp * (g.envR * (0.5f + g.ataque) + (t >= 0.0205f ? g.env * 0.75f : 0.f)) * 1.5f;
                break;
            }
            case Golpe::Aro:
                g.f[0].paso(ru);
                y = (seno(g.fase[0], g.base) * 0.7f + seno(g.fase[1], g.base * 2.12f) * 0.5f) * g.env + g.f[0].bp * g.envR * g.ataque * 1.4f;
                break;
            case Golpe::Plato: case Golpe::Abierto: {
                static constexpr float m[6] = {1.f, 1.413f, 1.571f, 1.917f, 2.236f, 2.741f};
                float x = 0;
                for (int j = 0; j < 6; ++j) x += cuadrada(g.fase[size_t(j)], g.base * m[j]);
                g.f[0].paso(x * 0.16f + ru * (0.25f + 0.5f * g.ataque)); g.f[1].paso(g.f[0].hp);
                y = g.f[1].hp * (g.env * 0.8f + g.envR * g.ataque * 0.8f);
                break;
            }
            case Golpe::Tom:
                g.f[0].paso(ru);
                y = std::tanh(seno(g.fase[0], g.base + g.barrido) * g.env * 1.2f) * 0.95f + g.f[0].lp * g.envR * g.ataque * 0.6f;
                break;
            default:
                g.f[0].paso(cuadrada(g.fase[0], g.base) * 0.5f + cuadrada(g.fase[1], g.base * 1.483f) * 0.5f);
                y = (g.f[0].bp * 0.7f + g.f[0].lp * 0.25f) * (g.env * 0.7f + g.envR * g.ataque * 0.7f);
        }
        g.barrido *= g.kBarrido; g.env *= g.k; g.envR *= g.kRuido;
        return y;
    }

    double fs_ = 48000;
    float dt_ = 1.f / 48000, ruido_ = 1;
    std::array<Voz, 8> g_{};
    std::array<float, 32> v_{};
    ParZonas *z_ = nullptr, *antes_ = nullptr;
    std::array<Grabado, 14> m_{};
    std::array<unsigned, 8> toques_{};
    Azar azar_;
    Borde borde_;
};

}  // namespace auroralab
