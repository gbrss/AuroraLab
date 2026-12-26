// Un vocoder: mide cómo se reparte la fuerza de una voz entre 24 bandas y se lo presta a las notas.
// La voz puede ser una grabación, que se estudia antes de tocar, u otra máquina, al vuelo.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Maquina.h"
#include "Muestra.h"

namespace auroralab {

// Bandas repartidas como el oído: cada una, 21 % más aguda que la anterior.
struct Bandas {
    static constexpr int kN = 24;
    static constexpr double kPrimera = 110, kRazon = 1.2138;
    using Fila = std::array<float, size_t(kN)>;
    static double centro(int i) { return kPrimera * std::pow(kRazon, i); }
};

// Un grupo de filtros, dos por banda, que avanzan todos juntos.
class Banco {
public:
    void preparar(double fs) {
        for (int i = 0; i < Bandas::kN; ++i) { const double g = std::tan(kPi * std::min(Bandas::centro(i), fs * 0.45) / fs), k = 1 / 3.31; g_[size_t(i)] = float(g); gk_[size_t(i)] = float(g + k); a_[size_t(i)] = float(1 / (1 + g * (g + k))); k_[size_t(i)] = float(k); }
        limpiar();
    }
    void limpiar() { for (auto* s : {&s1_, &s2_, &s3_, &s4_}) s->fill(0); }
    void paso(float x, Bandas::Fila& y) {
        for (size_t i = 0; i < y.size(); ++i) {
            const float h1 = (x - gk_[i] * s1_[i] - s2_[i]) * a_[i], v1 = g_[i] * h1, b1 = v1 + s1_[i], w1 = g_[i] * b1; s1_[i] = b1 + v1; s2_[i] += 2 * w1;
            const float h2 = (b1 * k_[i] - gk_[i] * s3_[i] - s4_[i]) * a_[i], v2 = g_[i] * h2, b2 = v2 + s3_[i], w2 = g_[i] * b2; s3_[i] = b2 + v2; s4_[i] += 2 * w2;
            y[i] = b2 * k_[i];
        }
    }
private:
    Bandas::Fila g_{}, gk_{}, a_{}, k_{}, s1_{}, s2_{}, s3_{}, s4_{};
};

// Sigue la fuerza de cada banda.
class Seguidor {
public:
    void preparar(double fs) { banco_.preparar(fs); limpiar(); for (int i = 0; i < Bandas::kN; ++i) { const double t = std::clamp(1.2 / Bandas::centro(i), 0.0025, 0.008); c_[size_t(i)] = float(1 - std::exp(-1 / (fs * t))); } }
    void limpiar() { banco_.limpiar(); p_.fill(0); q_.fill(0); }
    void paso(float x) { banco_.paso(x, y_); for (size_t i = 0; i < y_.size(); ++i) { p_[i] += (y_[i] * y_[i] - p_[i]) * c_[i]; q_[i] += (p_[i] - q_[i]) * c_[i]; } }
    void leer(Bandas::Fila& s) const { for (size_t i = 0; i < s.size(); ++i) s[i] = std::sqrt(std::max(0.f, q_[i])); }
private:
    Banco banco_;
    Bandas::Fila c_{}, p_{}, q_{}, y_{};
};
// Cuánto de lo que suena es siseo (una s, una f) y no voz: de 0 a 1.
inline float siseo(const Bandas::Fila& s) {
    float bajo = 1e-9f, alto = 0; for (size_t i = 0; i < s.size(); ++i) (i < 17 ? bajo : alto) += s[i] * s[i];
    return std::clamp((alto / (alto + bajo) - 0.3f) / 0.4f, 0.f, 1.f);
}

// Una voz grabada, ya estudiada: sus bandas cada cinco milisegundos y dónde está cada sílaba.
struct ParVoz : Recurso {
    static constexpr double kPaso = 0.005;
    struct Corte { int ini = 0, sosten = 0, fin = 0; };
    ParVoz() : Recurso(kVoz) {}
    std::vector<Bandas::Fila> marcos;
    std::vector<Corte> silabas;
};

inline std::unique_ptr<ParVoz> estudiarVoz(const Audio& a, size_t desde = 0, size_t hasta = 0) {
    auto r = std::make_unique<ParVoz>(); if (!a) return r;
    const size_t fin = hasta > desde ? std::min(hasta, a->cuadros) : a->cuadros; const double salto = a->fs * ParVoz::kPaso;
    Seguidor s; s.preparar(a->fs); double falta = salto;
    for (size_t i = desde; i < fin; ++i) {
        s.paso(a->estereo ? 0.5f * (a->leer(0, i) + a->leer(1, i)) : a->leer(0, i));
        if (--falta <= 0) { falta += salto; r->marcos.emplace_back(); s.leer(r->marcos.back()); }
    }
    auto& m = r->marcos; const int n = int(m.size()); if (!n) return r;
    // Todas las grabaciones quedan a la misma altura, sin importar cuán lejos estaba el micrófono.
    std::vector<float> f(size_t(n), 0.f), voz(size_t(n), 0.f);
    for (int i = 0; i < n; ++i) for (int b = 0; b < Bandas::kN; ++b) { const float x = m[size_t(i)][size_t(b)] * m[size_t(i)][size_t(b)]; f[size_t(i)] += x; if (b >= 4 && b < 17) voz[size_t(i)] += x; }
    { auto o = f; const size_t k = size_t(n) * 9 / 10; std::nth_element(o.begin(), o.begin() + long(k), o.end()); const float g = o[k] > 1e-10f ? std::min(100.f, 0.16f / std::sqrt(o[k])) : 0.f; for (auto& x : m) for (auto& y : x) y *= g; for (auto& x : voz) x *= g * g; }
    if (*std::max_element(voz.begin(), voz.end()) < 1e-6f) return r;
    // Una sílaba es un cerro de fuerza entre dos valles. Se suaviza a ojo de sílaba: 35 ms a cada lado.
    std::vector<float> e(size_t(n), 0.f);
    for (int i = 0; i < n; ++i) { double t = 0, p = 0; for (int k = -10; k <= 10; ++k) { const int j = i + k; if (j < 0 || j >= n) continue; const double w = 0.5 + 0.5 * std::cos(kPi * k / 11); t += w * double(voz[size_t(j)]); p += w; } e[size_t(i)] = float(10 * std::log10(t / p + 1e-9)); }
    const float techo = *std::max_element(e.begin(), e.end()), piso = techo - 24;
    std::vector<int> cima, valle; bool sube = true; int alto = 0, bajo = 0; constexpr float kHondo = 2.5f;
    for (int i = 0; i < n; ++i) {
        if (sube) { if (e[size_t(i)] > e[size_t(alto)]) alto = i; else if (e[size_t(i)] < e[size_t(alto)] - kHondo) { if (e[size_t(alto)] > piso) { cima.push_back(alto); valle.push_back(bajo); } sube = false; bajo = i; } }
        else { if (e[size_t(i)] < e[size_t(bajo)]) bajo = i; else if (e[size_t(i)] > e[size_t(bajo)] + kHondo) { sube = true; alto = i; } }
    }
    if (sube && e[size_t(alto)] > piso) { cima.push_back(alto); valle.push_back(bajo); }
    // El silencio de los bordes no se canta, pero sí el siseo con que parte o termina una palabra.
    std::vector<float> todo(size_t(n), 0.f); for (int i = 0; i < n; ++i) { float t = 0; for (float y : m[size_t(i)]) t += y * y; todo[size_t(i)] = t; }
    const float suena = 0.16f * 0.16f * 0.0025f;
    for (size_t k = 0; k < cima.size(); ++k) {
        ParVoz::Corte c; c.sosten = cima[k]; c.ini = k ? valle[k] : 0; c.fin = k + 1 < cima.size() ? valle[k + 1] : n - 1;
        while (c.ini < c.sosten && todo[size_t(c.ini)] < suena) ++c.ini;
        while (c.fin > c.sosten && todo[size_t(c.fin)] < suena) --c.fin;
        r->silabas.push_back(c);
    }
    return r;
}

// Le da a un sonido la forma de la voz.
class Vocoder {
public:
    void preparar(double fs) { fs_ = fs; for (auto& b : banco_) b.preparar(fs); oido_.preparar(fs); ruido_ = escalaRuido(fs) * 4.9f; for (int i = 0; i < Bandas::kN; ++i) iguala_[size_t(i)] = float(145 * std::sqrt(Bandas::centro(i) / 1000)) * (i % 2 ? -1.f : 1.f); limpiar(); }
    void limpiar() { for (auto& b : banco_) b.limpiar(); oido_.limpiar(); van_.fill(0); suben_.fill(0); aire_ = subeAire_ = baja_ = 0; tope_ = 0.01f; }
    void escuchar(float x) { oido_.paso(x); }
    // Lo que suena en la otra máquina, llevado a una fuerza pareja.
    void escuchado(Bandas::Fila& s, float dt) { oido_.leer(s); float t = 0; for (float y : s) t += y * y; t = std::sqrt(t); tope_ = t > tope_ ? tope_ + (t - tope_) * std::min(1.f, dt * 30) : std::max(0.004f, tope_ * (1 - dt * 0.25f)); for (float& y : s) y *= 0.18f / tope_; }
    // Las bandas que hay que alcanzar en "pasos" muestras. "corre" las mueve: la misma voz en una boca más grande o más chica.
    void ir(const Bandas::Fila& s, float corre, int junta, float soplo, float consonantes, int pasos) {
        Bandas::Fila q = s;
        if (junta > 1) for (int i = 0; i < Bandas::kN; i += junta) { float t = 0; for (int k = 0; k < junta; ++k) t += s[size_t(i + k)] * s[size_t(i + k)]; t = std::sqrt(t / float(junta)); for (int k = 0; k < junta; ++k) q[size_t(i + k)] = t; }
        const float si = siseo(s);
        for (int i = 0; i < Bandas::kN; ++i) {
            const float x = std::clamp(float(i) - corre * (1 - 0.6f * si), 0.f, float(Bandas::kN) - 1.001f); const size_t k = size_t(x); const float r = x - float(k);
            suben_[size_t(i)] = ((q[k] + (q[k + 1] - q[k]) * r) * iguala_[size_t(i)] * (1 + (consonantes - 1) * si) - van_[size_t(i)]) / float(pasos);
        }
        subeAire_ = (std::max(si, soplo) - aire_) / float(pasos);
    }
    void paso(float& l, float& r, float fuerza) {
        aire_ += subeAire_; baja_ += (azar_() * ruido_ - baja_) * 0.0385f;
        const float n = baja_ * aire_ * fuerza, v = 1 - aire_ * aire_;
        banco_[0].paso(l * v + n, y_[0]); banco_[1].paso(r * v + n, y_[1]);
        float a = 0, b = 0; for (size_t i = 0; i < van_.size(); ++i) { van_[i] += suben_[i]; a += y_[0][i] * van_[i]; b += y_[1][i] * van_[i]; }
        l = a; r = b;
    }
private:
    double fs_ = 48000;
    std::array<Banco, 2> banco_;
    std::array<Bandas::Fila, 2> y_{};
    Seguidor oido_;
    Azar azar_;
    Bandas::Fila iguala_{}, van_{}, suben_{};
    float ruido_ = 1, aire_ = 0, subeAire_ = 0, baja_ = 0, tope_ = 0.01f;
};

}  // namespace auroralab
