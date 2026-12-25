// Velo: colchón armónico. Dieciséis armónicos dibujados a mano, tres osciladores
// por voz y un soplo de aire.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

class ColchonVelo final : public Maquina {
public:
    static constexpr int kVoces = 8, kControl = 32, kArmonicos = 16, kTabla = 1024, kNiveles = 5;

    ColchonVelo() { for (int i = 0; i < kTabla; ++i) seno_[size_t(i)] = float(std::sin(2 * kPi * i / kTabla)); }
    void preparar(double fs) override { fs_ = fs; callar(); }
    void callar() override { for (auto& v : voces_) v = {}; suave_ = meta_; flexion_ = 0; sucia_ = true; }
    void param(int p, float v) override { if (p < int(meta_.size())) { sucia_ |= p < kArmonicos || p == int(Velo::Brillo); meta_[size_t(p)] = v; } }
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { for (auto& v : voces_) v.puerta = false; }
    void off(int altura) override { for (auto& v : voces_) if (v.viva && v.altura == altura) v.puerta = false; }
    bool activa() const override { for (const auto& v : voces_) if (v.viva) return true; return false; }

    void on(int altura, float fuerza) override {
        if (!activa()) { suave_ = meta_; cuenta_ = 0; if (sucia_) { dibujar(1.f); sucia_ = false; } }
        Voz* e = nullptr;
        for (auto& v : voces_) if (v.viva && v.altura == altura) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (!v.viva) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (!e || (e->puerta && !v.puerta) || (e->puerta == v.puerta && v.turno < e->turno)) e = &v;
        if (!e->viva) { *e = {}; for (auto& f : e->f) f = 0.5f + 0.5f * azar_(); }
        e->viva = e->puerta = true; e->altura = altura; e->fuerza = 0.4f + 0.6f * fuerza; e->turno = ++turno_;
        e->deriva = azar_();
        lentoVoz(*e);
    }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        const float an = ancho_;
        for (auto& v : voces_) {
            if (!v.viva) continue;
            if (v.puerta) v.env += (1.f - v.env) * ataque_; else { v.env -= v.env * soltar_; if (v.env < 1e-4f) { v.viva = false; continue; } }
            v.amp += (v.env * v.fuerza - v.amp) * 0.05f;
            const auto& t = tablas_[size_t(v.nivel)];
            float s[3];
            for (size_t i = 0; i < 3; ++i) {
                const float x = v.f[i] * kTabla; const int k = int(x); const float q = x - float(k);
                const float a = t[size_t(k & (kTabla - 1))], b = t[size_t((k + 1) & (kTabla - 1))];
                s[i] = a + (b - a) * q;
                v.f[i] += v.d[i]; if (v.f[i] >= 1) v.f[i] -= 1;
            }
            v.aire.paso(azar_());
            const float c = s[0] * 0.8f + v.aire.bp * aire_, al = 0.5f + 0.5f * an, ba = 0.5f - 0.5f * an;
            l += (c + (s[1] * al + s[2] * ba) * 0.7f) * v.amp; r += (c + (s[1] * ba + s[2] * al) * 0.7f) * v.amp;
        }
        lpL_ += (l - lpL_) * tapa_ + 1e-20f; lpR_ += (r - lpR_) * tapa_ + 1e-20f;
        l = lpL_ * gan_; r = lpR_ * gan_;
    }

private:
    struct Voz {
        bool viva = false, puerta = false;
        int altura = 60, turno = 0, nivel = 0;
        float fuerza = 0, env = 0, amp = 0, deriva = 0;
        std::array<float, 3> f{}, d{};
        Svf aire;
    };
    float p(Velo x) const { return suave_[size_t(x)]; }

    // Suma los armónicos en cinco tablas, con 1, 2, 4, 8 y 16: las notas agudas usan
    // las que no pasan del límite de la frecuencia de muestreo.
    void dibujar(float mezcla) {
        const float brillo = std::pow(2.f, (meta_[size_t(Velo::Brillo)] - 0.5f) * 3.f);
        std::array<float, kTabla> suma{};
        float total = 0;
        for (int h = 1, nivel = 0; h <= kArmonicos; ++h) {
            const float v = meta_[size_t(h - 1)], a = v * v * std::pow(float(h), std::log2(brillo) * 0.5f) * (h == 1 ? 1.f : 0.9f);
            total += a;
            // Cada armónico parte en otra fase, para que la suma no tenga picos.
            const int fase = (h * h * 37) & (kTabla - 1);
            if (a > 0) for (int i = 0; i < kTabla; ++i) suma[size_t(i)] += a * seno_[size_t((i * h + fase) & (kTabla - 1))];
            if (h == (1 << nivel)) { crudas_[size_t(nivel)] = suma; ++nivel; }
        }
        const float g = 1.f / std::max(0.7f, 0.45f + total * 0.55f);
        for (size_t n = 0; n < size_t(kNiveles); ++n) for (size_t i = 0; i < size_t(kTabla); ++i) tablas_[n][i] += (crudas_[n][i] * g - tablas_[n][i]) * mezcla;
    }

    void lento() {
        const float dt = float(kControl / fs_), k = 1.f - std::exp(-dt / 0.02f);
        for (size_t i = kArmonicos; i < suave_.size(); ++i) suave_[i] += (meta_[i] - suave_[i]) * k;
        // Al mover una barra la tabla se acerca de a poco, sin clics.
        if (sucia_) { sucia_ = false; faltan_ = 24; }
        if (faltan_ > 0 && ++pausa_ >= 6) { pausa_ = 0; --faltan_; dibujar(0.3f); }
        const auto coef = [&](float s) { return 1.f - float(std::exp(-1.0 / (double(s) * fs_))); };
        ataque_ = coef(0.004f + p(Velo::Ataque) * p(Velo::Ataque) * 1.4f); soltar_ = coef(0.03f + p(Velo::Soltar) * p(Velo::Soltar) * 2.2f);
        ancho_ = p(Velo::Anchura); aire_ = p(Velo::Aire) * p(Velo::Aire) * 1.6f;
        tapa_ = 1.f - float(std::exp(-2 * kPi * std::min(fs_ * 0.45, 900.0 * std::pow(2.0, double(p(Velo::Brillo)) * 4.6)) / fs_));
        gan_ = p(Velo::Volumen) * p(Velo::Volumen) * 0.36f;
        lfo_ += dt * (0.18f + 0.5f * p(Velo::Vaiven)); if (lfo_ >= 64) lfo_ -= 64;
        for (auto& v : voces_) if (v.viva) lentoVoz(v);
    }
    void lentoVoz(Voz& v) {
        const float m = p(Velo::Vaiven), t = lfo_ + v.deriva;
        const double hz = 440 * std::pow(2.0, (double(v.altura) + double(flexion_) - 69 + double(m) * 0.12 * std::sin(2 * kPi * double(t) * 2.7)) / 12);
        const double des = double(ancho_) * 0.16;
        static constexpr double lados[3] = {0, 1, -1};
        for (size_t i = 0; i < 3; ++i) v.d[i] = float(std::min(0.45, hz * std::pow(2.0, lados[i] * des * (1 + 0.5 * double(m) * std::sin(2 * kPi * (double(t) + 0.3 * double(i)))) / 12) / fs_));
        v.nivel = 0;
        for (int n = kNiveles - 1; n > 0; --n) if (hz * (1 << n) < std::min(18000.0, fs_ * 0.42)) { v.nivel = n; break; }
        v.aire.poner(std::min(9000.0, hz * 3), 0.35f, fs_);
    }

    double fs_ = 48000;
    std::array<Voz, kVoces> voces_{};
    std::array<float, size_t(Velo::Total)> meta_{}, suave_{};
    std::array<float, kTabla> seno_{};
    std::array<std::array<float, kTabla>, kNiveles> tablas_{}, crudas_{};
    int cuenta_ = 0, turno_ = 0, faltan_ = 0, pausa_ = 0;
    bool sucia_ = true;
    float ataque_ = 0.01f, soltar_ = 0.01f, ancho_ = 0.5f, aire_ = 0, tapa_ = 0.5f, gan_ = 0, lfo_ = 0, flexion_ = 0, lpL_ = 0, lpR_ = 0;
    Azar azar_;
};

}  // namespace auroralab
