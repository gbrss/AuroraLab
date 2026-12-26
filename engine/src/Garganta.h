// Una garganta sintética: resonancias que se mueven con inercia, como una boca, y ruido para las
// consonantes. Por ella pasa el sonido de las notas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Habla.h"
#include "Maquina.h"

namespace auroralab {

// Lo que hace la boca en un momento. Las frecuencias son las de una voz adulta.
struct Postura {
    enum { F1, F2, F3, B1, B2, B3, R1, Q1, G1, R2, Q2, G2, Desde, Cierre, Nariz, Hueco, Lentos,  // lo que se mueve con inercia
           Voz = Lentos, Aire, Roce, Total };                                                     // lo que cambia rápido
    std::array<float, Total> v{};
    float& operator[](int i) { return v[size_t(i)]; }
    float operator[](int i) const { return v[size_t(i)]; }
};

// Un movimiento: hacia dónde va la boca, con qué rapidez y cuánto se queda ahí.
struct Gesto {
    Postura p;
    float ms = 0;                   // cero: se queda hasta que termine la nota
    float lento = 12, rapido = 3;   // milisegundos en que recorre buena parte del camino
};

struct SilabaLista {
    std::vector<Gesto> g;           // antes de la vocal, la vocal que se sostiene, y lo que sigue
    int sosten = 0;                 // cuál de ellos es la vocal
    bool sigue = false, fin = false, acento = false, linea = false;
};

// Letra lista para cantar.
struct ParLetra : Recurso {
    ParLetra() : Recurso(kLetra) {}
    std::vector<SilabaLista> s;
};

std::unique_ptr<ParLetra> prepararLetra(const std::string& texto);

class Garganta {
public:
    static constexpr int kPaso = 16, kFormantes = 5;
    void preparar(double fs) { fs_ = fs; ruido_ = escalaRuido(fs); dt_ = float(kPaso * 1000 / fs); limpiar(); }
    void limpiar() {
        for (auto& c : canal_) c = {};
        r1_.limpiar(); r2_.limpiar(); alto_.limpiar(); cuenta_ = 0; vel_.fill(0); van_.fill(0); suben_.fill(0);
        a_ = meta_ = reposo(); lento_ = 20; rapido_ = 5;
    }
    static Postura reposo() { Postura p; p.v = {500, 1500, 2500, 90, 110, 160, 5000, 1, 0, 5000, 1, 0, 200, 0, 0, 1000, 0, 0, 0}; return p; }

    void ir(const Gesto& g, float escala) { meta_ = g.p; lento_ = std::max(1.5f, g.lento * escala); rapido_ = std::max(0.8f, g.rapido * escala); }
    void callar() { meta_[Postura::Voz] = meta_[Postura::Aire] = meta_[Postura::Roce] = 0; }
    void saltar() { a_ = meta_; vel_.fill(0); }
    // Tamaño de la boca (1 es adulta), soplo que se suma siempre, y volumen de las consonantes.
    void poner(float tamano, float soplo, float consonantes) { tamano_ = tamano; soplo_ = soplo; consonantes_ = consonantes; }
    float abertura() const { return a_[Postura::F1]; }
    float fondo() const { return a_[Postura::F2]; }
    const Postura& ahora() const { return a_; }

    // Recibe el sonido de las cuerdas vocales y deja la voz. "respira" abre y cierra el paso del aire con ellas.
    // "nota" es la frecuencia más grave que suena.
    void paso(float& l, float& r, float fuerza, float nota, float respira) {
        if (cuenta_-- <= 0) { mover(nota); cuenta_ = kPaso - 1; }
        for (size_t i = 0; i < van_.size(); ++i) van_[i] += suben_[i];
        const float voz = van_[0], n = azar_() * ruido_, aire = n * van_[1] * fuerza * respira;
        float x[2] = {l * voz + aire, r * voz + aire};
        for (int c = 0; c < 2; ++c) {
            Canal& k = canal_[size_t(c)]; float y = x[c];
            for (int i = kFormantes - 1; i >= 0; --i) y = k.f[size_t(i)].grave(y, f_[size_t(i)]);
            // Una boca tiene infinitas resonancias. Las que faltan levantan los agudos, y sobre las cinco
            // primeras dejan pasar algo de aire. Las constantes salen de comparar con un tubo de verdad.
            k.realce.paso(y, realce_); y += 7.19f * k.realce.hp + 3.62f * k.realce.bp;
            k.alto1.paso(x[c], filo_); k.alto2.paso(k.alto1.hp, filo_); y += k.alto2.hp * brillo_;
            y = k.nariz.hueco(y, nariz_, m1_, m2_);
            x[c] = k.cierre.grave(y, cierre_);
        }
        const float z = n * van_[2] * fuerza;
        const float q = alto_.agudo(r1_.banda(z, c1_) * c1_.k * a_[Postura::G1] + r2_.banda(z, c2_) * c2_.k * a_[Postura::G2], ca_);
        l = x[0] + q; r = x[1] + q;
    }

private:
    struct Coef { float g = 0.1f, k = 1, a1 = 1; };
    struct Estado {
        float s1 = 0, s2 = 0;
        void limpiar() { s1 = s2 = 0; }
        float grave(float x, const Coef& c) { const float hp = (x - (c.g + c.k) * s1 - s2) * c.a1, v1 = c.g * hp, bp = v1 + s1; s1 = bp + v1; const float v2 = c.g * bp, lp = v2 + s2; s2 = lp + v2; return lp; }
        float banda(float x, const Coef& c) { const float hp = (x - (c.g + c.k) * s1 - s2) * c.a1, v1 = c.g * hp, bp = v1 + s1; s1 = bp + v1; const float v2 = c.g * bp, lp = v2 + s2; s2 = lp + v2; return bp; }
        float agudo(float x, const Coef& c) { const float hp = (x - (c.g + c.k) * s1 - s2) * c.a1, v1 = c.g * hp, bp = v1 + s1; s1 = bp + v1; const float v2 = c.g * bp, lp = v2 + s2; s2 = lp + v2; return hp; }
        // Una resonancia y un hueco: cuando están en el mismo lugar se anulan y no cambia nada.
        float hueco(float x, const Coef& c, float m1, float m2) { const float hp = (x - (c.g + c.k) * s1 - s2) * c.a1, v1 = c.g * hp, bp = v1 + s1; s1 = bp + v1; const float v2 = c.g * bp, lp = v2 + s2; s2 = lp + v2; return (hp + bp * m1 + lp * m2) / m2; }
    };
    struct Salidas : Estado {
        float hp = 0, bp = 0;
        void paso(float x, const Coef& c) { hp = (x - (c.g + c.k) * s1 - s2) * c.a1; const float v1 = c.g * hp; bp = v1 + s1; s1 = bp + v1; const float v2 = c.g * bp; s2 += 2 * v2; }
    };
    struct Canal { std::array<Estado, size_t(kFormantes)> f; Estado nariz, cierre; Salidas realce, alto1, alto2; };

    Coef coef(float f, float ancho) const { const double fc = std::clamp(double(f), 40.0, fs_ * 0.46); Coef c; c.g = float(std::tan(kPi * fc / fs_)); c.k = std::max(0.01f, ancho / float(fc)); c.a1 = 1 / (1 + c.g * (c.g + c.k)); return c; }

    void mover(float nota) {
        // Cada cosa llega a su lugar como algo con peso: parte de a poco y frena al llegar.
        for (int i = 0; i < Postura::Total; ++i) {
            const float t = i < Postura::Lentos ? lento_ : rapido_, e = std::exp(-dt_ / t);
            const float d = a_[i] - meta_[i], n = vel_[size_t(i)] + d / t;
            a_[i] = meta_[i] + (d + n * dt_) * e; vel_[size_t(i)] = (vel_[size_t(i)] - n * dt_ / t) * e;
        }
        // Una voz aguda sale de una boca más chica: a medida que sube la nota, también suben sus resonancias.
        const float sube = std::clamp((nota - 150) / 300, 0.f, 1.f), t = tamano_ * (1 + 0.24f * sube);
        // Una nota más aguda que la primera resonancia la empuja hacia arriba, como hace quien canta.
        f_[0] = coef(std::max(a_[Postura::F1] * t, nota * 1.05f), a_[Postura::B1] * t); f_[1] = coef(std::max(a_[Postura::F2] * t, nota * 1.6f), a_[Postura::B2] * t); f_[2] = coef(a_[Postura::F3] * t, a_[Postura::B3] * t);
        f_[3] = coef(3500 * t, 273 * t); f_[4] = coef(4500 * t, 150 * t);
        realce_ = coef(4410 * t, 1102 * t); filo_ = coef(5330 * t, 1777 * t);
        brillo_ = 0.039f * a_[Postura::F1] * a_[Postura::F2] * a_[Postura::F3] / 1.875e9f;
        const float z = a_[Postura::Hueco] * t, w = (1000 + (z - 1000) * a_[Postura::Nariz]) / 1000, b = 300 - 180 * a_[Postura::Nariz];
        nariz_ = coef(1000 * t, 300); m1_ = b / (1000 * t); m2_ = w * w;
        cierre_ = coef(18000 * std::pow(250.f / 18000, std::clamp(a_[Postura::Cierre], 0.f, 1.f)), 0); cierre_.k = 1.42f; cierre_.a1 = 1 / (1 + cierre_.g * (cierre_.g + cierre_.k));
        const float rt = std::sqrt(t);
        c1_ = coef(a_[Postura::R1] * rt, a_[Postura::R1] * rt / std::max(0.2f, a_[Postura::Q1])); c2_ = coef(a_[Postura::R2] * rt, a_[Postura::R2] * rt / std::max(0.2f, a_[Postura::Q2]));
        ca_ = coef(a_[Postura::Desde] * rt, 0); ca_.k = 1.2f; ca_.a1 = 1 / (1 + ca_.g * (ca_.g + ca_.k));
        const float voz = std::max(0.f, a_[Postura::Voz]);
        const std::array<float, 3> van{voz * (1 - soplo_ * soplo_), std::max(0.f, a_[Postura::Aire]) * consonantes_ + voz * soplo_ * 0.9f, std::max(0.f, a_[Postura::Roce]) * consonantes_};
        for (size_t i = 0; i < van.size(); ++i) suben_[i] = (van[i] - van_[i]) / float(kPaso);
    }

    double fs_ = 48000;
    Postura a_, meta_;
    std::array<float, size_t(Postura::Total)> vel_{};
    std::array<Canal, 2> canal_;
    std::array<Coef, size_t(kFormantes)> f_;
    std::array<float, 3> van_{}, suben_{};
    Coef nariz_, cierre_, realce_, filo_, c1_, c2_, ca_;
    Estado r1_, r2_, alto_;
    Azar azar_;
    int cuenta_ = 0;
    float dt_ = 0.33f, lento_ = 12, rapido_ = 3, tamano_ = 1, soplo_ = 0, consonantes_ = 1, ruido_ = 1, m1_ = 0.3f, m2_ = 1, brillo_ = 0;
};

}  // namespace auroralab
