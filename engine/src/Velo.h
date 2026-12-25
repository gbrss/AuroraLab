// Velo: colchón armónico. Dieciséis armónicos dibujados a mano, tres osciladores
// por voz y un soplo de aire.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

struct VozVelo : VozBase { int tabla = 15; float mezcla = 0, env = 0, amp = 0, deriva = 0; std::array<float, 3> f{}, d{}; Svf aire; };

class ColchonVelo final : public Polifonica<VozVelo, 8> {
public:
    static constexpr int kControl = 32, kArmonicos = 16, kTabla = 2048, kPasos = 110;

    void preparar(double fs) override { fs_ = fs; gan_.preparar(fs); preparado(fs); callar(); }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; sucia_ = true; lpL_ = lpR_ = 0; }
    void param(int p, float v) override { sucia_ |= p < kArmonicos || p == int(Velo::Brillo); q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        const float al = 0.5f + 0.5f * ancho_, ba = 0.5f - 0.5f * ancho_;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            if (v.puerta) v.env += (1.f - v.env) * ataque_; else { v.env -= v.env * soltar_; if (v.env < 1e-4f) { v.viva = v.muere = false; continue; } }
            v.amp += (v.env * v.toque - v.amp) * 0.05f;
            const float* t = tablas_[size_t(v.tabla)].data();
            const float* u = tablas_[size_t(std::max(0, v.tabla - 1))].data();
            float s[3];
            for (size_t i = 0; i < 3; ++i) {
                const float x = v.f[i] * kTabla; const int k = int(x) & (kTabla - 1); const float q = x - std::floor(x);
                float y = t[k] + (t[k + 1] - t[k]) * q;
                if (v.mezcla > 0) { const float z = u[k] + (u[k + 1] - u[k]) * q; y += (z - y) * v.mezcla; }
                s[i] = y;
                v.f[i] += v.d[i]; if (v.f[i] >= 1) v.f[i] -= 1;
            }
            v.aire.paso(azar_());
            const float c = s[0] * 0.8f + v.aire.bp * aire_, am = v.amp * v.corte;
            l += (c + (s[1] * al + s[2] * ba) * 0.7f) * am; r += (c + (s[1] * ba + s[2] * al) * 0.7f) * am;
        }
        lpL_ += (l - lpL_) * tapa_ + 1e-20f; lpR_ += (r - lpR_) * tapa_ + 1e-20f;
        const float g = gan_.paso(); l = lpL_ * g; r = lpR_ * g;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; if (sucia_) { dibujar(); acercarTablas(1); sucia_ = false; faltan_ = 0; } lento(); gan_.saltar(); }
    void iniciar(VozVelo& v, bool nueva) override {
        v.fuerza = 0.4f + 0.6f * v.fuerza;
        if (nueva) { for (auto& f : v.f) f = 0.5f + 0.49f * azar_(); v.env = v.amp = 0; v.aire.limpiar(); v.deriva = azar_(); }
        lentoVoz(v);
    }

    // Una tabla por cantidad de armónicos: cada nota usa la que cabe en la frecuencia de
    // muestreo, y el último armónico entra o sale de a poco según la altura.
    void dibujar() {
        const float brillo = std::pow(2.f, (q_.meta[size_t(Velo::Brillo)] - 0.5f) * 3.f);
        const float* seno = tablaSeno().data();
        std::array<float, size_t(kArmonicos)> a{};
        float total = 0;
        for (int h = 1; h <= kArmonicos; ++h) { const float v = q_.meta[size_t(h - 1)]; total += a[size_t(h - 1)] = v * v * std::pow(float(h), std::log2(brillo) * 0.5f) * (h == 1 ? 1.f : 0.9f); }
        const float g = 1.f / std::max(0.7f, 0.45f + total * 0.55f);
        std::array<float, size_t(kTabla)> suma{};
        for (int h = 1; h <= kArmonicos; ++h) {
            // Cada armónico parte en otra fase, para que la suma no tenga picos.
            const int fase = (h * h * 74) & (kTabla - 1); const float x = a[size_t(h - 1)] * g;
            if (x > 0) for (int i = 0; i < kTabla; ++i) suma[size_t(i)] += x * seno[(i * h + fase) & (kTabla - 1)];
            auto& t = metas_[size_t(h - 1)];
            std::copy(suma.begin(), suma.end(), t.begin()); t[size_t(kTabla)] = t[0];
        }
    }
    // Lleva las tablas a lo dibujado: las que están sonando de a poco, y el resto de una vez.
    void acercarTablas(float k) {
        unsigned usa = 0;
        for (const auto& v : voces_) if (v.viva) usa |= 3u << v.tabla;
        for (size_t n = 0; n < size_t(kArmonicos); ++n) {
            if (k < 1 && (usa >> (n + 1) & 1)) { for (size_t i = 0; i <= size_t(kTabla); ++i) tablas_[n][i] += (metas_[n][i] - tablas_[n][i]) * k; }
            else if (faltan_ == kPasos || k >= 1) tablas_[n] = metas_[n];
        }
    }

    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.02f));
        // Al mover una barra la tabla se acerca de a poco, sin clics.
        if (pausa_ > 0) --pausa_;
        if (sucia_ && !pausa_) { sucia_ = false; pausa_ = 8; faltan_ = kPasos; dibujar(); }
        if (faltan_ > 0) { acercarTablas(faltan_ > 1 ? 0.07f : 1.f); --faltan_; }
        const auto c2 = [&](Velo x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Velo::Ataque, 0.004, 1.4); soltar_ = c2(Velo::Soltar, 0.03, 2.2);
        ancho_ = q_[Velo::Anchura]; aire_ = q_[Velo::Aire] * q_[Velo::Aire] * 1.6f * escalaRuido(fs_);
        tapa_ = 1.f - float(std::exp(-2 * kPi * std::min(fs_ * 0.45, 900.0 * std::pow(2.0, double(q_[Velo::Brillo]) * 4.6)) / fs_));
        gan_.meta = q_[Velo::Volumen] * q_[Velo::Volumen] * 0.335f;
        lfo_ += dt * (0.18f + 0.5f * q_[Velo::Vaiven]); if (lfo_ >= 64) lfo_ -= 64;
        for (auto& v : voces_) if (v.viva) lentoVoz(v);
    }
    void lentoVoz(VozVelo& v) {
        const float m = q_[Velo::Vaiven], t = lfo_ + v.deriva;
        const double hz = hercios(double(v.altura) + double(flexion_) + double(m * 0.12f * seno_(t * 2.7f)));
        const double des = double(ancho_) * 0.16;
        static constexpr double lados[3] = {0, 1, -1};
        for (size_t i = 0; i < 3; ++i) v.d[i] = float(std::min(0.45, hz * std::pow(2.0, lados[i] * des * double(1 + 0.5f * m * seno_(t + 0.3f * float(i))) / 12) / fs_));
        const double caben = std::clamp(std::min(18000.0, fs_ * 0.42) / hz, 1.0, double(kArmonicos) + 1);
        const int n = std::min(kArmonicos, int(caben)); v.tabla = n - 1;
        v.mezcla = n > 1 ? float(std::clamp(1 - (caben - n) * 1.5, 0.0, 1.0)) : 0.f;
        v.aire.poner(std::min(9000.0, hz * 3), 0.35f, fs_);
    }

    double fs_ = 48000;
    Perillas<Velo> q_;
    Seno seno_;
    Ganancia gan_;
    Azar azar_;
    std::array<std::array<float, size_t(kTabla + 1)>, size_t(kArmonicos)> tablas_{}, metas_{};
    int cuenta_ = 0, faltan_ = 0, pausa_ = 0;
    bool sucia_ = true;
    float ataque_ = 0.01f, soltar_ = 0.01f, ancho_ = 0.5f, aire_ = 0, tapa_ = 0.5f, lfo_ = 0, lpL_ = 0, lpR_ = 0;
};

}  // namespace auroralab
