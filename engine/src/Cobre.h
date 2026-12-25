// Cobre: síntesis FM de cuatro operadores, con ocho formas de conectarlos.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"

namespace auroralab {

// Para cada conexión: quién modula a cada operador (bits) y quiénes se oyen.
struct Conexion { uint8_t entra[4]; uint8_t suena; };
constexpr Conexion kConexiones[8] = {
    {{0b0010, 0b0100, 0b1000, 0}, 0b0001},  // 4>3>2>1
    {{0b0010, 0b1100, 0, 0}, 0b0001},       // 3 y 4>2>1
    {{0b0110, 0, 0b1000, 0}, 0b0001},       // 2 y 4>3 a 1
    {{0b0010, 0, 0b1000, 0}, 0b0101},       // 2>1 y 4>3
    {{0b1000, 0b1000, 0b1000, 0}, 0b0111},  // 4 a los tres
    {{0, 0b0100, 0b1000, 0}, 0b0011},       // 4>3>2, y 1 solo
    {{0, 0, 0b1000, 0}, 0b0111},            // 4>3, y 1 y 2 solos
    {{0, 0, 0, 0}, 0b1111},                 // los cuatro sumados
};
constexpr float kRelaciones[16] = {0.25f, 0.5f, 1, 1.414f, 2, 2.5f, 3, 3.5f, 4, 5, 6, 7, 8, 9, 11, 14};

struct VozCobre : VozBase { std::array<float, 4> f{}, d{}, s{}, env{}; float sal = 0, amp = 0, clave = 1; std::array<bool, 4> sube{}; };

class SinteCobre final : public Polifonica<VozCobre, 8> {
public:
    static constexpr int kControl = 32;
    void preparar(double fs) override { fs_ = fs; callar(); }
    void callar() override { for (auto& v : voces_) v = {}; q_.saltar(); flexion_ = 0; cuenta_ = 0; }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        const Conexion& c = kConexiones[con_];
        for (auto& v : voces_) {
            if (!v.viva) continue;
            bool queda = false;
            float o[4];
            for (int k = 3; k >= 0; --k) {
                const size_t i = size_t(k);
                float& e = v.env[i];
                if (!v.puerta) e -= e * soltar_;
                else if (v.sube[i]) { e += ataque_ * (1.25f - e); if (e >= 1) { e = 1; v.sube[i] = false; } }
                else e += (sosten_[i] - e) * caida_[i];
                const bool portador = c.suena >> k & 1;
                if (portador && (e > 1e-4f || v.sube[i])) queda = true;
                float m = 0;
                for (int j = k + 1; j < 4; ++j) if (c.entra[k] >> j & 1) m += o[j];
                if (k == 3) m += v.sal * realim_;
                const float y = seno_(v.f[i] + m) * e;
                if (k == 3) v.sal += (y - v.sal) * 0.5f;
                v.f[i] += v.d[i]; if (v.f[i] >= 1) v.f[i] -= std::floor(v.f[i]);
                o[i] = y * (portador ? nivel_[i] : indice_[i] * v.clave);
            }
            if (!queda && (!v.puerta || !v.sube[0])) { v.viva = false; continue; }
            v.amp += (v.fuerza - v.amp) * 0.05f;
            float a = 0, b = 0;
            for (int k = 0; k < 4; ++k) if (c.suena >> k & 1) { const float p = lado_[k] * ancho_; a += o[k] * (1 - p); b += o[k] * (1 + p); }
            l += a * v.amp; r += b * v.amp;
        }
        l *= gan_; r *= gan_;
    }

private:
    static constexpr float lado_[4] = {-0.5f, 0.5f, -0.8f, 0.8f};
    void despertar() override { q_.saltar(); cuenta_ = 0; }
    void iniciar(VozCobre& v, bool nueva) override {
        v.fuerza = 0.3f + 0.7f * v.fuerza;
        // Más fuerza, más brillo; y las notas agudas modulan menos, para que no chillen.
        v.clave = (0.35f + 0.65f * v.fuerza) * std::clamp(1.35f - float(v.altura - 48) / 60.f, 0.25f, 1.25f);
        if (nueva) { const float f = v.fuerza, c = v.clave; const int n = v.altura, t = v.turno; v = {}; v.viva = v.puerta = true; v.fuerza = f; v.clave = c; v.altura = n; v.turno = t; }
        v.sube.fill(true);
        lentoVoz(v);
    }
    void lento() {
        q_.acercar(1.f - std::exp(-float(kControl / fs_) / 0.01f));
        con_ = size_t(q_.paso(Cobre::Conexion, 8));
        const int suena = cuantos(kConexiones[con_].suena);
        for (int k = 0; k < 4; ++k) {
            const size_t i = size_t(k); const float n = q_[k * 4 + 1], c = q_[k * 4 + 2];
            nivel_[i] = n * n; indice_[i] = n * n * 1.5f;
            caida_[i] = coeficiente(0.012 + double(c * c) * 3.2, fs_); sosten_[i] = q_[k * 4 + 3];
            rel_[i] = kRelaciones[std::clamp(int(q_.meta[size_t(k * 4)] * 15 + 0.5f), 0, 15)];
        }
        const float a = q_[Cobre::Ataque], s = q_[Cobre::Soltar], v = q_[Cobre::Volumen];
        ataque_ = coeficiente(0.0007 + double(a * a) * 1.1, fs_); soltar_ = coeficiente(0.008 + double(s * s) * 1.6, fs_);
        realim_ = q_[Cobre::Realimentacion] * q_[Cobre::Realimentacion] * 0.75f; ancho_ = q_[Cobre::Anchura];
        gan_ = v * v * 0.42f / std::sqrt(float(suena));
        lfo_ += 5.3f * float(kControl / fs_); if (lfo_ >= 1) lfo_ -= 1;
        for (auto& x : voces_) if (x.viva) lentoVoz(x);
    }
    static int cuantos(unsigned x) { int n = 0; for (; x; x >>= 1) n += int(x & 1); return n; }
    void lentoVoz(VozCobre& v) {
        const double hz = hercios(double(v.altura) + double(flexion_) + double(q_[Cobre::Vaiven] * q_[Cobre::Vaiven] * 0.6f * seno_(lfo_)));
        static constexpr double des[4] = {0, 0.0011, -0.0014, 0.0007};
        for (size_t i = 0; i < 4; ++i) v.d[i] = float(std::min(0.45, hz * double(rel_[i]) * (1 + des[i]) / fs_));
    }
    double fs_ = 48000;
    Perillas<Cobre> q_;
    Seno seno_;
    size_t con_ = 0;
    int cuenta_ = 0;
    std::array<float, 4> nivel_{}, indice_{}, caida_{}, sosten_{}, rel_{1, 1, 1, 1};
    float ataque_ = 0.1f, soltar_ = 0.01f, realim_ = 0, ancho_ = 0, gan_ = 0, lfo_ = 0;
};

}  // namespace auroralab
