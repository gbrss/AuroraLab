// Fibra: cuerdas por modelo físico. Una línea de retardo hace de cuerda y sus
// pérdidas, rigidez y caja la convierten en guitarra, arpa, clavecín o violín.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <complex>

#include "Maquina.h"

namespace auroralab {

struct CuerdaFibra {
    std::vector<float> d;
    int w = 0; float largo = 100, g = 0.99f, b = 0.3f, a = 0, x1 = 0, ax[2]{}, ay[2]{};
    void limpiar() { std::fill(d.begin(), d.end(), 0.f); x1 = 0; ax[0] = ax[1] = ay[0] = ay[1] = 0; }
    float paso(float entra) {
        const int n = int(d.size());
        float p = float(w) - largo; if (p < 0) p += float(n);
        const int i = int(p); const float q = p - float(i);
        const auto v = [&](int k) { int j = i + k; if (j < 0) j += n; else if (j >= n) j -= n; return d[size_t(j)]; };
        // Interpolación de cuatro puntos: afina sin apagar los agudos.
        const float c0 = v(-1), c1 = v(0), c2 = v(1), c3 = v(2);
        const float y = c1 + 0.5f * q * (c2 - c0 + q * (2 * c0 - 5 * c1 + 4 * c2 - c3 + q * (3 * (c1 - c2) + c3 - c0)));
        float z = g * ((1 - b) * y + b * x1); x1 = y;
        for (int k = 0; k < 2; ++k) { const float s = a * z + ax[k] - a * ay[k]; ax[k] = z; ay[k] = s + 1e-20f; z = s; }
        d[size_t(w)] = z + entra; if (++w == n) w = 0;
        return y;
    }
    // Retardo que agregan los filtros en esa frecuencia, para descontarlo.
    double atraso(double w0) const {
        const std::complex<double> z = std::polar(1.0, -w0), h = (1.0 - double(b)) + double(b) * z, t = (double(a) + z) / (1.0 + double(a) * z);
        return (-std::arg(h) - 2 * std::arg(t)) / w0;
    }
};

struct VozFibra : VozBase { std::array<CuerdaFibra, 2> c; int pulsa = 0, hecho = 0; float lp = 0, env = 0, vivo = 0, roce = 0, oye = 0, ant = 0; double hz = 100, fase = 0; };

class CuerdasFibra final : public Polifonica<VozFibra, 8> {
public:
    static constexpr int kControl = 32;
    void preparar(double fs) override {
        fs_ = fs;
        for (auto& v : voces_) for (auto& c : v.c) c.d.assign(size_t(fs / 26) + 8, 0.f);
        static constexpr double f[3] = {118, 236, 430}; for (size_t i = 0; i < 3; ++i) caja_[i].poner(f[i], 0.16f, fs);
        callar();
    }
    void callar() override { for (auto& v : voces_) { v.viva = v.puerta = false; for (auto& c : v.c) c.limpiar(); } q_.saltar(); flexion_ = 0; cuenta_ = 0; for (auto& c : caja_) c.limpiar(); }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva) continue;
            float e = 0;
            if (v.hecho < v.pulsa) {
                // El roce de la púa: un golpe corto de ruido, del largo de la cuerda.
                const float t = float(v.hecho) / float(v.pulsa);
                v.lp += (azar_() - v.lp) * pua_; e = v.lp * v.fuerza * (t < 0.1f ? t * 10 : t > 0.8f ? (1 - t) * 5 : 1.f) * puaG_ * (1 - arco_ * 0.8f);
                ++v.hecho;
            }
            if (arco_ > 0.001f) { 
                v.env += ((v.puerta ? 1.f : 0.f) - v.env) * (v.puerta ? arcoSube_ : arcoBaja_); 
                // El arco pega y suelta la cuerda una vez por ciclo: un diente de sierra, con algo de cerda.
                const double d = v.hz / fs_; const float s = float(2.0 * v.fase - 1.0) - blep(v.fase, d); v.fase += d; if (v.fase >= 1) v.fase -= 1;
                v.ant += (azar_() - v.ant) * 0.35f; e += (s * v.vivo + v.ant * v.roce) * v.env * arco_ * v.fuerza;
            }
            const float a = v.c[0].paso(e), b = v.c[1].paso(e * 0.9f);
            v.oye = std::max(std::fabs(a) + std::fabs(b), v.oye * silencio_);
            if (v.oye < 6e-5f && v.hecho >= v.pulsa && (arco_ < 0.001f || !v.puerta)) { v.viva = false; continue; }
            l += a * al_ + b * ba_; r += a * ba_ + b * al_;
        }
        // La caja: tres resonancias graves sobre la suma de las cuerdas.
        const float m = (l + r) * 0.5f;
        float c = 0; for (auto& f : caja_) { f.paso(m); c += f.bp; }
        // El golpe de la púa es mucho más fuerte que la cola: se redondea para que la nota se sostenga.
        l = std::tanh((l * (1 - cuerpo_ * 0.45f) + c * cuerpo_ * 0.3f) * 1.7f) * 0.78f * gan_; r = std::tanh((r * (1 - cuerpo_ * 0.45f) + c * cuerpo_ * 0.3f) * 1.7f) * 0.78f * gan_;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); }
    void iniciar(VozFibra& v, bool nueva) override {
        v.fuerza = 0.25f + 0.75f * v.fuerza;
        if (nueva) { for (auto& c : v.c) c.limpiar(); v.env = 0; v.lp = 0; v.ant = 0; v.fase = 0.5; }
        v.hecho = 0; v.oye = 1; afinar(v);
        // Tocar cerca del puente da un golpe más corto y brillante; al centro, uno redondo.
        v.pulsa = std::max(8, int(fs_ / v.hz * double(0.12f + q_[Fibra::Posicion] * 0.88f)));
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.02f));
        const float p = q_[Fibra::Pua], v = q_[Fibra::Volumen], an = q_[Fibra::Anchura], ar = q_[Fibra::Arco];
        pua_ = 0.06f + p * p * 0.9f; puaG_ = 1.7f / std::sqrt(0.25f + pua_); arco_ = ar * ar;
        arcoSube_ = coeficiente(0.05, fs_); arcoBaja_ = coeficiente(0.06, fs_); silencio_ = 1.f - coeficiente(0.03, fs_);
        cuerpo_ = q_[Fibra::Cuerpo]; al_ = 0.5f + 0.5f * an; ba_ = 0.5f - 0.5f * an; gan_ = v * v * 0.95f;
        lfo_ += 5.1f * dt; if (lfo_ >= 1) lfo_ -= 1;
        for (auto& x : voces_) if (x.viva) afinar(x);
    }
    void afinar(VozFibra& v) {
        const float vv = q_[Fibra::Vaiven], b0 = q_[Fibra::Brillo], ri = q_[Fibra::Rigidez], du = q_[Fibra::Duracion];
        const double alt = double(v.altura) + double(flexion_) + double(vv * vv * 0.45f * seno_(lfo_)), des = double(q_[Fibra::Desafinar] * q_[Fibra::Desafinar]) * 0.18;
        double rt = 0.2 * std::pow(2.0, double(du) * 6.6) * std::pow(2.0, -double(v.altura - 48) / 40.0);
        if (!v.puerta) rt = std::min(rt, 0.03 + double(q_[Fibra::Soltar] * q_[Fibra::Soltar]) * 6.0);
        v.hz = std::clamp(hercios(alt), 27.5, fs_ * 0.2);
        for (size_t k = 0; k < 2; ++k) {
            CuerdaFibra& c = v.c[k];
            const double hz = std::clamp(v.hz * std::pow(2.0, (k ? des : -des) / 12), 27.5, fs_ * 0.2);
            c.b = 0.5f - b0 * 0.485f; c.a = -ri * ri * 0.72f;
            c.g = float(std::pow(10.0, -3.0 / (hz * rt)));
            const float largo = float(std::max(4.0, fs_ / hz - c.atraso(2 * kPi * hz / fs_)));
            c.largo = v.hecho == 0 ? largo : c.largo + (largo - c.largo) * 0.3f;
        }
        // El arco repone justo lo que la cuerda pierde, así el volumen no depende de la duración.
        const float g = v.c[0].g; v.vivo = (1 - g * 0.985f) * 2.1f; v.roce = std::sqrt(std::max(1e-6f, 1 - g * g)) * 0.5f;
    }
    double fs_ = 48000;
    Perillas<Fibra> q_;
    Seno seno_;
    Azar azar_;
    std::array<Svf, 3> caja_;
    int cuenta_ = 0;
    float pua_ = 0.5f, puaG_ = 1, arco_ = 0, arcoSube_ = 0.01f, arcoBaja_ = 0.01f, silencio_ = 0.99f, cuerpo_ = 0, al_ = 1, ba_ = 0, gan_ = 0, lfo_ = 0;
};

}  // namespace auroralab
