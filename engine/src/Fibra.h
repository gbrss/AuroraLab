// Fibra: cuerdas por modelo físico. Una línea de retardo hace de cuerda y sus
// pérdidas, rigidez y caja la convierten en guitarra, arpa, clavecín o violín.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <complex>

#include "Maquina.h"

namespace auroralab {

struct CuerdaFibra {
    std::vector<float> d;
    int w = 0; float largo = 100, g = 0.99f, b = 0.3f, a = 0, y1 = 0, ax[2]{}, ay[2]{};
    void limpiar() { std::fill(d.begin(), d.end(), 0.f); y1 = 0; ax[0] = ax[1] = ay[0] = ay[1] = 0; }
    float paso(float entra) {
        const int n = int(d.size());
        float p = float(w) - largo; if (p < 0) p += float(n);
        const int i = int(p); const float q = p - float(i);
        const auto v = [&](int k) { int j = i + k; if (j < 0) j += n; else if (j >= n) j -= n; return d[size_t(j)]; };
        // Interpolación de cuatro puntos: afina sin apagar los agudos.
        const float c0 = v(-1), c1 = v(0), c2 = v(1), c3 = v(2);
        const float y = c1 + 0.5f * q * (c2 - c0 + q * (2 * c0 - 5 * c1 + 4 * c2 - c3 + q * (3 * (c1 - c2) + c3 - c0)));
        // En cada vuelta los agudos pierden un poco más que los graves.
        y1 = (1 - b) * y + b * y1 + 1e-20f;
        float z = g * y1;
        for (int k = 0; k < 2; ++k) { const float s = a * z + ax[k] - a * ay[k]; ax[k] = z; ay[k] = s + 1e-20f; z = s; }
        d[size_t(w)] = z + entra; if (++w == n) w = 0;
        return y;
    }
    // Retardo que agregan los filtros en esa frecuencia, para descontarlo.
    double atraso(double w0) const {
        const std::complex<double> z = std::polar(1.0, -w0), h = 1.0 / (1.0 - double(b) * z), t = (double(a) + z) / (1.0 + double(a) * z);
        return (-std::arg(h) - 2 * std::arg(t)) / w0;
    }
};

struct VozFibra : VozBase {
    std::array<CuerdaFibra, 2> c;
    std::vector<float> golpe;  // lo que ya entró, para restarlo desde el punto donde se pulsa
    int pulsa = 0, hecho = 0;
    float vuelve = 2, lp = 0, env = 0, vivo = 0, roce = 0, oye = 0, ant = 0, filo = 0.5f, gana = 1, azar0 = 0, azar1 = 0, reloj = 1;
    double hz = 100, fase = 0;
    Azar igual;
    int dura() const { return pulsa + int(vuelve) + 1; }
};

class CuerdasFibra final : public Polifonica<VozFibra, 8> {
public:
    static constexpr int kControl = 32;
    void preparar(double fs) override {
        fs_ = fs; gan_.preparar(fs); preparado(fs); grave_ = coeficiente(1 / (2 * kPi * 14), fs);
        ritmo_ = float(48000 / fs); ruido_ = escalaRuido(fs); cerda_ = 1.f - std::pow(0.65f, ritmo_);
        const size_t n = size_t(fs / 26) + 8;
        for (auto& v : voces_) { for (auto& c : v.c) { c.d.assign(n, 0.f); c.w = 0; } v.golpe.assign(n, 0.f); }
        static constexpr double f[3] = {118, 236, 430}; for (size_t i = 0; i < 3; ++i) caja_[i].poner(f[i], 0.16f, fs);
        callar();
    }
    void callar() override {
        for (auto& v : voces_) { v.viva = v.puerta = v.muere = false; v.env = 0; for (auto& c : v.c) c.limpiar(); }
        q_.saltar(); flexion_ = 0; cuenta_ = 0; dcL_ = dcR_ = 0; for (auto& c : caja_) c.limpiar();
    }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            float e = 0;
            if (v.hecho < v.dura()) {
                // La púa entra como un ruido del largo de la cuerda. La onda sale hacia los dos lados y
                // la que rebota en el puente vuelve invertida: así se oye dónde se pulsó, y nada queda empujado.
                float b = 0;
                if (v.hecho < v.pulsa) {
                    const float t = float(v.hecho) / float(v.pulsa);
                    // Casi el mismo golpe cada vez, para que una nota repetida no cambie de timbre.
                    // Se sortea siempre al mismo ritmo, así el timbre no depende de la salida de audio.
                    while (v.reloj >= 1) { v.reloj -= 1; v.azar0 = v.azar1; v.azar1 = v.igual() * 0.95f + azar_() * 0.2f; }
                    v.lp += (v.azar0 + (v.azar1 - v.azar0) * v.reloj - v.lp) * v.filo; v.reloj += ritmo_;
                    b = v.lp * (t < 0.08f ? t * 12.5f : t > 0.8f ? (1 - t) * 5 : 1.f);
                    v.golpe[size_t(v.hecho)] = b;
                }
                const float p = float(v.hecho) - v.vuelve; const int k = int(std::floor(p)); const float q = p - float(k);
                const auto entro = [&](int j) { return j >= 0 && j < v.pulsa ? v.golpe[size_t(j)] : 0.f; };
                e = (b - entro(k) * (1 - q) - entro(k + 1) * q) * v.fuerza * v.gana * (1 - arco_ * 0.8f);
                ++v.hecho;
            }
            if (arco_ > 0.001f) {
                v.env += ((v.puerta ? 1.f : 0.f) - v.env) * (v.puerta ? arcoSube_ : arcoBaja_);
                // El arco pega y suelta la cuerda una vez por ciclo: un diente de sierra, con algo de cerda.
                const double d = v.hz / fs_; const float s = borde_.sierra(v.fase, d); v.fase += d; if (v.fase >= 1) v.fase -= 1;
                v.ant += (azar_() * ruido_ - v.ant) * cerda_; e += (s * v.vivo + v.ant * v.roce) * v.env * arco_ * v.toque;
            }
            const float a = v.c[0].paso(e), b = v.c[1].paso(e * 0.9f);
            v.oye = std::max(std::fabs(a) + std::fabs(b), v.oye * silencio_);
            if (v.oye < 6e-5f && v.hecho >= v.dura() && (arco_ < 0.001f || !v.puerta)) { v.viva = v.muere = false; continue; }
            l += (a * al_ + b * ba_) * v.corte; r += (a * ba_ + b * al_) * v.corte;
        }
        dcL_ += (l - dcL_) * grave_; dcR_ += (r - dcR_) * grave_; l -= dcL_; r -= dcR_;
        // La caja: tres resonancias graves sobre la suma de las cuerdas.
        const float m = (l + r) * 0.5f;
        float c = 0; for (auto& f : caja_) { f.paso(m); c += f.bp; }
        // El golpe de la púa es mucho más fuerte que la cola: se redondea para que la nota se sostenga.
        const float g = gan_.paso(), se = 1 - cuerpo_ * 0.45f, ca = c * cuerpo_ * 0.3f;
        l = std::tanh((l * se + ca) * 1.7f) * 0.78f * g; r = std::tanh((r * se + ca) * 1.7f) * 0.78f * g;
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); dcL_ = dcR_ = 0; for (auto& c : caja_) c.limpiar(); }
    void iniciar(VozFibra& v, bool nueva) override {
        v.fuerza = 0.25f + 0.75f * v.fuerza;
        if (nueva) { for (auto& c : v.c) c.limpiar(); v.env = 0; v.lp = 0; v.ant = 0; v.fase = 0.5; }
        v.hecho = 0; v.oye = 1; v.igual = Azar(); v.reloj = 2; afinar(v);
        const double largo = fs_ / v.hz;
        v.pulsa = std::clamp(int(largo * 0.94), 8, int(v.golpe.size()));
        // Cerca del puente suena metálico; al centro, redondo y hueco.
        v.vuelve = std::max(2.f, float(largo) * (0.05f + q_[Fibra::Posicion] * 0.45f));
        // Con más fuerza la púa entra más filosa.
        const float p = q_[Fibra::Pua];
        const float filo = std::min(1.f, (0.05f + p * p * 0.95f) * (0.45f + 0.65f * v.fuerza)); v.gana = 0.95f / std::sqrt(0.25f + filo);
        v.filo = 1.f - std::pow(1.f - std::min(filo, 0.9999f), ritmo_);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.02f));
        const float v = q_[Fibra::Volumen], an = q_[Fibra::Anchura], ar = q_[Fibra::Arco];
        arco_ = ar * ar;
        arcoSube_ = coeficiente(0.05, fs_); arcoBaja_ = coeficiente(0.06, fs_); silencio_ = 1.f - coeficiente(0.03, fs_);
        cuerpo_ = q_[Fibra::Cuerpo]; al_ = 0.5f + 0.5f * an; ba_ = 0.5f - 0.5f * an; gan_.meta = v * v * 0.8f;
        lfo_ += 5.1f * dt; if (lfo_ >= 1) lfo_ -= 1;
        for (auto& x : voces_) if (x.viva) afinar(x);
    }
    void afinar(VozFibra& v) {
        const float vv = q_[Fibra::Vaiven], b0 = q_[Fibra::Brillo], ri = q_[Fibra::Rigidez], du = q_[Fibra::Duracion];
        const double alt = double(v.altura) + double(flexion_) + double(vv * vv * 0.45f * seno_(lfo_)), des = double(q_[Fibra::Desafinar] * q_[Fibra::Desafinar]) * 0.18;
        double rt = 0.2 * std::pow(2.0, double(du) * 6.6) * std::pow(2.0, -double(v.altura - 48) / 40.0);
        if (!v.puerta) rt = std::min(rt, 0.03 + double(q_[Fibra::Soltar] * q_[Fibra::Soltar]) * 6.0);
        v.hz = std::clamp(hercios(alt), 27.5, fs_ * 0.2);
        // Pérdida de agudos y rigidez, llevadas a la frecuencia de muestreo que haya.
        const double b = 0.5 - double(b0) * 0.485, k = b * (1 - b) * (fs_ / 48000) * (fs_ / 48000), pierde = (2 * k + 1 - std::sqrt(4 * k + 1)) / (2 * k);
        const double a = -double(ri * ri) * 0.72, espera = (1 - a) / (1 + a) * fs_ / 48000, rigida = (1 - espera) / (1 + espera);
        for (size_t i = 0; i < 2; ++i) {
            CuerdaFibra& c = v.c[i];
            const double hz = std::clamp(v.hz * std::pow(2.0, (i ? des : -des) / 12), 27.5, fs_ * 0.2);
            c.b = float(pierde); c.a = float(rigida);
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
    Borde borde_;
    Ganancia gan_;
    Azar azar_;
    std::array<Svf, 3> caja_;
    int cuenta_ = 0;
    float ritmo_ = 1, ruido_ = 1, cerda_ = 0.35f, arco_ = 0, arcoSube_ = 0.01f, arcoBaja_ = 0.01f, silencio_ = 0.99f, cuerpo_ = 0, al_ = 1, ba_ = 0, lfo_ = 0, grave_ = 0.001f, dcL_ = 0, dcR_ = 0;
};

}  // namespace auroralab
