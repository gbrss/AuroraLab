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

// Seno con fase entera: la vuelta es exacta y no hay que redondear nunca.
struct SenoEntero {
    const float* t = tablaSeno().data();
    float operator()(uint32_t f) const { const uint32_t k = f >> 21; return t[k] + (t[k + 1] - t[k]) * (float(f & 0x1FFFFFu) * 4.76837158e-7f); }
    static uint32_t fase(double vueltas) { return uint32_t(int64_t(vueltas * 4294967296.0)); }
    // Para modular: hasta ocho vueltas a cada lado.
    static uint32_t desvio(float vueltas) { return uint32_t(int32_t(vueltas * 268435456.f)) << 4; }
};

struct VozCobre : VozBase {
    std::array<uint32_t, 4> f{}, d{};
    std::array<float, 4> env{}, alcance{1, 1, 1, 1}, tope{8, 8, 8, 8};
    float sal = 0, clave = 1, claveMeta = 1;
    std::array<bool, 4> sube{};
};

class SinteCobre final : public Polifonica<VozCobre, 8> {
public:
    static constexpr int kControl = 32;
    void preparar(double fs) override { fs_ = fs; fs2_ = fs * 2; gan_.preparar(fs); preparado(fs); grave_ = coeficiente(1 / (2 * kPi * 12), fs); callar(); }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; mitL_.limpiar(); mitR_.limpiar(); dcL_ = dcR_ = 0; }
    void param(int p, float v) override { q_.poner(p, v); }

    // Modular en frecuencia llena el espectro muy arriba: se calcula al doble de velocidad
    // y se filtra al final.
    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        float L[2] = {}, R[2] = {};
        const Conexion& c = kConexiones[con_];
        for (size_t i = 0; i < 4; ++i) abre_[i] += pasoAbre_[i];
        for (auto& v : voces_) {
            if (!v.viva) continue;
            if (!avanza(v)) continue;
            bool queda = false;
            float g[4];
            v.clave += (v.claveMeta - v.clave) * 0.01f;
            for (size_t i = 0; i < 4; ++i) {
                float& e = v.env[i];
                if (!v.puerta) e -= e * soltar_;
                else if (v.sube[i]) { e += ataque_ * (1.25f - e); if (e >= 1) { e = 1; v.sube[i] = false; } }
                else e += (sosten_[i] - e) * caida_[i];
                const bool portador = c.suena >> i & 1;
                if (portador && (e > 1e-4f || v.sube[i])) queda = true;
                g[i] = portador ? e * v.alcance[i] * nivel_[i] * v.toque * v.corte : std::min(e * v.alcance[i] * indice_[i] * v.clave, v.tope[i]);
            }
            if (!queda) { v.viva = v.muere = false; continue; }
            for (int s = 0; s < 2; ++s) {
                float o[4], a = 0, b = 0;
                for (int k = 3; k >= 0; --k) {
                    const size_t i = size_t(k);
                    float m = 0;
                    if (k == 3) m = v.sal * realim_; else for (size_t j = i + 1; j < 4; ++j) if (c.entra[k] >> j & 1) m += o[j];
                    const uint32_t f = v.f[i] + SenoEntero::desvio(m);
                    v.f[i] += v.d[i];
                    if (c.suena >> k & 1) {
                        // Cada lado oye la onda un poco antes o después, y eso se mueve lento: abre sin cargar a un lado.
                        const float x = seno_(f + abre_[i]), y = seno_(f - abre_[i]);
                        a += x * g[i]; b += y * g[i];
                        if (k == 3) v.sal += ((x + y) * 0.5f * v.env[3] - v.sal) * 0.5f;
                        o[k] = 0;
                    } else {
                        const float x = seno_(f);
                        if (k == 3) v.sal += (x * v.env[3] - v.sal) * 0.5f;
                        o[k] = x * g[i];
                    }
                }
                L[s] += a; R[s] += b;
            }
        }
        l = mitL_.paso(L[0], L[1]); r = mitR_.paso(R[0], R[1]);
        // Dos operadores casi iguales dejan un vaivén bajo lo audible, que solo quita espacio.
        dcL_ += (l - dcL_) * grave_; dcR_ += (r - dcR_) * grave_;
        const float g = gan_.paso(); l = (l - dcL_) * g; r = (r - dcR_) * g;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); mitL_.limpiar(); mitR_.limpiar(); dcL_ = dcR_ = 0; }
    void iniciar(VozCobre& v, bool nueva) override {
        v.fuerza = 0.3f + 0.7f * v.fuerza;
        // Más fuerza, más brillo; y las notas agudas modulan menos, para que no chillen.
        v.claveMeta = (0.35f + 0.65f * v.fuerza) * std::clamp(1.35f - float(v.altura - 48) / 60.f, 0.25f, 1.25f);
        if (nueva) { v.f.fill(0); v.env.fill(0); v.sal = 0; v.clave = v.claveMeta; }
        v.sube.fill(true);
        lentoVoz(v);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        con_ = size_t(q_.paso(Cobre::Conexion, 8));
        const int suena = cuantos(kConexiones[con_].suena);
        for (int k = 0; k < 4; ++k) {
            const size_t i = size_t(k); const float n = q_[k * 4 + 1], c = q_[k * 4 + 2];
            nivel_[i] = n * n; indice_[i] = n * n * 1.5f;
            caida_[i] = coeficiente(0.012 + double(c * c) * 3.2, fs_); sosten_[i] = q_[k * 4 + 3];
            rel_[i] = kRelaciones[std::clamp(int(q_.meta[size_t(k * 4)] * 15 + 0.5f), 0, 15)];
            static constexpr float vel[4] = {0.31f, 0.43f, 0.37f, 0.53f};
            giro_[i] += vel[i] * dt; if (giro_[i] >= 1) giro_[i] -= 1;
            pasoAbre_[i] = uint32_t(int32_t(SenoEntero::fase(double(q_[Cobre::Anchura]) * 0.11 * std::sin(2 * kPi * (double(giro_[i]) + 0.25 * k))) - abre_[i]) / kControl);
        }
        const float a = q_[Cobre::Ataque], s = q_[Cobre::Soltar], v = q_[Cobre::Volumen];
        ataque_ = coeficiente(0.0007 + double(a * a) * 1.1, fs_); soltar_ = coeficiente(0.008 + double(s * s) * 1.6, fs_);
        realim_ = q_[Cobre::Realimentacion] * q_[Cobre::Realimentacion] * 0.75f;
        gan_.meta = v * v * 0.42f / std::sqrt(float(suena));
        lfo_ += 5.3f * dt; if (lfo_ >= 1) lfo_ -= 1;
        for (auto& x : voces_) if (x.viva) lentoVoz(x);
    }
    static int cuantos(unsigned x) { int n = 0; for (; x; x >>= 1) n += int(x & 1); return n; }
    void lentoVoz(VozCobre& v) {
        const double hz = hercios(double(v.altura) + double(flexion_) + double(q_[Cobre::Vaiven] * q_[Cobre::Vaiven] * 0.6f) * std::sin(2 * kPi * double(lfo_)));
        static constexpr double des[4] = {0, 0.0011, -0.0014, 0.0007};
        for (size_t i = 0; i < 4; ++i) {
            const double x = hz * double(rel_[i]) * (1 + des[i]) / fs2_;
            v.d[i] = SenoEntero::fase(std::min(x, 0.45));
            // Un operador que no cabe en la frecuencia de muestreo se apaga, en vez de sonar en otra nota.
            v.alcance[i] = float(std::clamp((0.44 - x) / 0.1, 0.0, 1.0));
            // Y si modula muy agudo, se le pone un límite para que lo que genera no dé la vuelta.
            v.tope[i] = float(std::max(0.02, (0.62 / x - 1.2) / (2 * kPi)));
        }
    }
    double fs_ = 48000, fs2_ = 96000;
    Perillas<Cobre> q_;
    SenoEntero seno_;
    Mitad<10> mitL_, mitR_;
    Ganancia gan_;
    size_t con_ = 0;
    int cuenta_ = 0;
    std::array<float, 4> nivel_{}, indice_{}, caida_{}, sosten_{}, rel_{1, 1, 1, 1}, giro_{};
    std::array<uint32_t, 4> abre_{}, pasoAbre_{};
    float ataque_ = 0.1f, soltar_ = 0.01f, realim_ = 0, lfo_ = 0, grave_ = 0.001f, dcL_ = 0, dcR_ = 0;
};

}  // namespace auroralab
