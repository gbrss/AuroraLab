// Efectos que se intercalan en una máquina o en la salida: dos espacios por canal,
// cada uno con uno de los 24 efectos y cuatro perillas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <cstdlib>
#include <memory>

#include "Maquina.h"

namespace auroralab {

// Memoria para retardos. calloc entrega páginas que no ocupan nada hasta usarlas, y
// contar lo escrito evita tener que borrarlas al cambiar de efecto.
class Cinta {
public:
    void preparar(size_t n) {
        size_t m = 1; while (m < n) m <<= 1;
        if (m != n_) { d_.reset(static_cast<float*>(std::calloc(m * 2, sizeof(float)))); n_ = d_ ? m : 0; }
        limpiar();
    }
    void limpiar() { w_ = 0; hay_ = 0; }
    size_t largo() const { return n_; }
    void escribir(float l, float r) { if (!n_) return; d_[w_] = l; d_[n_ + w_] = r; w_ = (w_ + 1) & (n_ - 1); if (hay_ < n_) ++hay_; }
    // Lo que se escribió hace "atras" muestras, con decimales.
    float leer(int canal, float atras) const {
        const float a = std::clamp(atras, 1.f, float(n_ > 4 ? n_ - 4 : 1)); const size_t i = size_t(a); const float f = a - float(i);
        const float x = en(canal, i), y = en(canal, i + 1);
        return x + (y - x) * f;
    }
    float en(int canal, size_t atras) const { return atras > hay_ || !n_ ? 0.f : d_[size_t(canal) * n_ + ((w_ + n_ - atras) & (n_ - 1))]; }
    // La misma cinta repartida en ocho líneas cortas. No se mezcla con la forma de arriba.
    void escribir8(const float* x) { if (!n_) return; const size_t k = n_ / 4; for (size_t i = 0; i < 8; ++i) d_[i * k + w_] = x[i]; w_ = (w_ + 1) & (k - 1); if (hay_ < k) ++hay_; }
    float leer8(size_t i, float atras) const {
        const size_t k = n_ / 4; if (k < 8) return 0;
        const float a = std::clamp(atras, 1.f, float(k - 4)); const size_t j = size_t(a); if (j + 1 > hay_) return 0;
        const float x = d_[i * k + ((w_ + k - j) & (k - 1))], y = d_[i * k + ((w_ + k - j - 1) & (k - 1))];
        return x + (y - x) * (a - float(j));
    }
private:
    struct Libre { void operator()(float* p) const { std::free(p); } };
    std::unique_ptr<float[], Libre> d_;
    size_t n_ = 0, w_ = 0, hay_ = 0;
};

class Inserto {
public:
    void preparar(double fs) { fs_ = fs; c_.preparar(size_t(fs * 1.3)); limpiar(); poner(5, on_); }
    void limpiar() {
        c_.limpiar(); env_ = env2_ = 0; g_ = metaG_ = 1; xL_ = xR_ = tL_ = tR_ = 0; cL_ = cR_ = 0; fase_ = fase2_ = 0; cuenta_ = 0; rl_ = rr_ = 0; dl_ = dr_ = 0; largo_ = 0; golpe_ = 0;
        for (auto* f : {&a_, &b_, &d_, &e_}) f->limpiar();
        ap_.fill(0); fdn_.fill(0);
    }
    // 0 tipo (centésimos), 1 a 4 perillas, 5 encendido.
    void poner(int p, float v) {
        if (p == 0) { const int t = std::clamp(int(v * 100 + 0.5f), 0, int(Efecto::Total) - 1); if (t != tipo_) { tipo_ = t; s_ = p_; limpiar(); } }
        else if (p < 5) p_[size_t(p - 1)] = v; else on_ = v;
        meta_ = on_ > 0.5f && tipo_ ? 1.f : 0.f;
    }
    bool usa() const { return meta_ > 0 || mez_ > 1e-3f; }
    void compas(double bpm, double pos) { bpm_ = bpm; if (pos >= 0) pos_ = pos; }

    void paso(float& l, float& r) {
        for (size_t i = 0; i < 4; ++i) s_[i] += (p_[i] - s_[i]) * 0.001f;
        mez_ += (meta_ - mez_) * 0.002f;
        const bool lento = cuenta_-- <= 0;
        if (lento) cuenta_ = 15;
        const float A = s_[0], B = s_[1], C = s_[2], D = s_[3];
        float a = l, b = r;
        switch (Efecto(tipo_)) {
            case Efecto::Compresor: {
                const float x = std::max(std::fabs(a), std::fabs(b));
                if (lento) {
                    sube_ = coeficiente(0.0003 * std::pow(180.0, double(C)), fs_); baja_ = coeficiente(0.02 * std::pow(36.0, double(D)), fs_);
                    const float u = -6.f - A * 30.f, razon = 1.f - 1.f / (1.f + B * 9.f), db = 20.f * std::log10(env_ + 1e-6f);
                    metaG_ = std::pow(10.f, (-std::max(0.f, db - u) * razon - u * razon * 0.7f) / 20.f);
                }
                env_ += (x - env_) * (x > env_ ? sube_ : baja_);
                g_ += (metaG_ - g_) * 0.02f; a *= g_; b *= g_;
                break;
            }
            case Efecto::Distorsion: {
                const float d = 1.f + A * A * 40.f, c = 1.f / std::pow(d, 0.45f);
                const int m = std::clamp(int(C * 3 + 0.5f), 0, 3);
                float x, y;
                if (m == 1) { x = suave<Recta>(a * d, xL_) * c; y = suave<Recta>(b * d, xR_) * c; }
                else if (m == 2) { x = (suave<Tubo>(a * d * 1.6f + 0.6f, xL_) - 0.537f) * c; y = (suave<Tubo>(b * d * 1.6f + 0.6f, xR_) - 0.537f) * c; }
                else if (m == 3) { x = (std::fabs(suave<Tubo>(a * d, xL_)) - 0.35f) * c * 1.4f; y = (std::fabs(suave<Tubo>(b * d, xR_)) - 0.35f) * c * 1.4f; dl_ += (x - dl_) * 0.002f; dr_ += (y - dr_) * 0.002f; x -= dl_; y -= dr_; }
                else { x = suave<Tubo>(a * d, xL_) * c; y = suave<Tubo>(b * d, xR_) * c; }
                tapar(x, y, B, lento);
                a += (x - a) * D; b += (y - b) * D;
                break;
            }
            case Efecto::Bits: {
                fase_ += 1.f / (1.f + A * A * float(fs_ / 1600));
                if (fase_ >= 1) { fase_ -= std::floor(fase_); const float n = std::pow(2.f, 1.f + B * 11.f); cL_ = std::round(a * n) / n; cR_ = std::round(b * n) / n; }
                float x = cL_, y = cR_; tapar(x, y, C, lento);
                a += (x - a) * D; b += (y - b) * D;
                break;
            }
            case Efecto::Autofiltro: {
                if (lento) {
                    girar(16, 0.05f + A * A * 9.f);
                    const double f = 90 * std::pow(2.0, double(D) * 5.2 + double(B) * 2.6 * double(seno_(fase_)));
                    const float q = 1.3f - C * 1.18f; a_.poner(f, q, fs_); b_.poner(f, q, fs_);
                }
                a_.paso(a); b_.paso(b); a = a_.lp * 0.9f; b = b_.lp * 0.9f;
                break;
            }
            case Efecto::Coro: {
                c_.escribir(a, b); girar(1, 0.08f + A * A * 5.f);
                const float o = ms(), s = seno_(fase_), c = seno_(fase_ + 0.25f), f = 0.4f + B * 6.f;
                const float x = c_.leer(0, (9.f + f * s) * o), y = c_.leer(1, (9.f + f * c) * o), z = c_.leer(0, (16.f - f * c) * o), q = c_.leer(1, (16.f - f * s) * o);
                const float an = C * 1.2f, hu = D * 1.f, se = 1 - D * 0.56f;
                a = a * se + (x + q * an) * hu; b = b * se + (y + z * an) * hu;
                break;
            }
            case Efecto::Tremolo: {
                girar(1, 0.3f + A * A * 14.f);
                const auto forma = [&](float s) { return 0.5f + 0.5f * (C < 0.02f ? s : std::tanh(s * (1 + C * 12.f)) / std::tanh(1 + C * 12.f)); };
                a *= 1.f - B * forma(seno_(fase_)); b *= 1.f - B * forma(seno_(fase_ + D * 0.5f));
                break;
            }
            case Efecto::Flanger: {
                girar(1, 0.03f + A * A * 4.f);
                const float o = ms(), k = C * 1.8f - 0.9f, f = 0.2f + B * 4.5f;
                c_.escribir(a + rl_ * k, b + rr_ * k);
                rl_ = c_.leer(0, (0.4f + f * (0.5f + 0.5f * seno_(fase_))) * o); rr_ = c_.leer(1, (0.4f + f * (0.5f + 0.5f * seno_(fase_ + 0.2f))) * o);
                a = a * (1 - D * 0.35f) + rl_ * D * 0.8f; b = b * (1 - D * 0.35f) + rr_ * D * 0.8f;
                break;
            }
            case Efecto::Fases: {
                if (lento) {
                    girar(16, 0.04f + A * A * 6.f);
                    for (int k = 0; k < 2; ++k) { const double f = 320 * std::pow(2.0, 1.6 + double(B) * 2.4 * double(seno_(fase_ + 0.18f * float(k)))), t = std::tan(kPi * std::min(f, fs_ * 0.4) / fs_); (k ? cR_ : cL_) = float((t - 1) / (t + 1)); }
                }
                float x = a + rl_ * C * 0.85f, y = b + rr_ * C * 0.85f;
                for (size_t k = 0; k < 6; ++k) { x = pasaTodo(x, cL_, ap_[k * 2], ap_[k * 2 + 1]); y = pasaTodo(y, cR_, ap_[12 + k * 2], ap_[13 + k * 2]); }
                rl_ = x; rr_ = y; a = a * (1 - D * 0.5f) + x * D * 0.75f; b = b * (1 - D * 0.5f) + y * D * 0.75f;
                break;
            }
            case Efecto::Retardo: {
                static constexpr double pasos[8] = {0.5, 1, 1.3333, 2, 3, 4, 6, 8};
                if (lento) { const double t = std::min(pasos[std::clamp(int(p_[0] * 7 + 0.5f), 0, 7)] * 15 / bpm_, 1.25) * fs_; if (largo_ <= 0) largo_ = float(t); meta2_ = float(t); }
                largo_ += (meta2_ - largo_) * 0.0005f;
                float x = c_.leer(0, largo_), y = c_.leer(1, largo_);
                const float so = std::tanh(x * B * 1.02f), sp = std::tanh(y * B * 1.02f);
                float u = so, v = sp; tapar(u, v, 0.25f + C * 0.75f, lento);
                // Con anchura, cada repetición cambia de lado.
                c_.escribir(a + v * 0.8f + u * 0.2f, b + u * 0.8f + v * 0.2f);
                a += x * D; b += y * D;
                break;
            }
            case Efecto::Sala: sala(a, b, A, B, C, D, lento); break;
            case Efecto::Limitador: {
                a *= 1 + A * A * 11.f; b *= 1 + A * A * 11.f;
                c_.escribir(a, b);
                const float techo = 0.1f + B * 0.9f, x = std::max(std::fabs(a), std::fabs(b)), m = x > techo ? techo / x : 1.f;
                if (lento) baja_ = coeficiente(0.01 * std::pow(60.0, double(C)), fs_);
                // Mira cinco milisegundos adelante: baja antes de que llegue el pico.
                if (m < metaG_) { metaG_ = m; golpe_ = int(fs_ * 0.005); } else if (golpe_ > 0) --golpe_; else metaG_ += (m - metaG_) * baja_;
                g_ += (metaG_ - g_) * float(1000.0 / fs_);
                a = std::clamp(c_.leer(0, 5 * ms()) * g_, -techo, techo); b = std::clamp(c_.leer(1, 5 * ms()) * g_, -techo, techo);
                break;
            }
            case Efecto::Ecualizador: {
                // Una campana y un estante de agudos.
                if (lento) {
                    const double f = 40 * std::pow(2.0, double(A) * 8.6), g = std::pow(10.0, (double(B) - 0.5) * 36 / 40), q = 0.35 * std::pow(20.0, 1 - double(C));
                    const float k = float(1 / (q * g)); a_.poner(f, k, fs_); b_.poner(f, k, fs_); cL_ = float(k * (g * g - 1));
                    a2_ = std::pow(10.f, (D - 0.5f) * 24 / 20) - 1; tono_ = 1.f - float(std::exp(-2 * kPi * 4500 / fs_));
                }
                a_.paso(a); b_.paso(b); a += a_.bp * cL_; b += b_.bp * cL_;
                tL_ += (a - tL_) * tono_ + 1e-20f; tR_ += (b - tR_) * tono_ + 1e-20f; a += (a - tL_) * a2_; b += (b - tR_) * a2_;
                break;
            }
            case Efecto::Octavador: {
                c_.escribir(a, b);
                a *= D * 1.2f; b *= D * 1.2f;
                if (A > 0.003f) { a += mover(0, fase_) * A; b += mover(1, fase_) * A; }
                if (B > 0.003f) { a += mover(0, fase2_) * B; b += mover(1, fase2_) * B; }
                if (C > 0.003f) { a += mover(0, fase3_) * C * 0.8f; b += mover(1, fase3_) * C * 0.8f; }
                avanzarGrano(fase_, 0.5f); avanzarGrano(fase2_, 0.25f); avanzarGrano(fase3_, 2.f);
                break;
            }
            case Efecto::Vibrato: {
                c_.escribir(a, b); girar(1, 0.4f + A * A * 11.f);
                const float hz = 0.4f + A * A * 11.f, am = std::min(12.f, B * B * 11.f / hz) * ms(), o = 1 + ms() + am;
                a = c_.leer(0, o + am * seno_(fase_)); b = c_.leer(1, o + am * seno_(fase_ + C * 0.5f));
                break;
            }
            case Efecto::Paneo: {
                girar(1, 0.05f + A * A * 12.f);
                float s = seno_(fase_); if (C > 0.02f) s = std::tanh(s * (1 + C * 14.f)) / std::tanh(1 + C * 14.f);
                s = (s * B + (D - 0.5f) * 2) * 0.5f + 0.5f; s = std::clamp(s, 0.f, 1.f);
                a *= seno_((1 - s) * 0.25f) * 1.414f; b *= seno_(s * 0.25f) * 1.414f;
                break;
            }
            case Efecto::Filtro: {
                if (lento) { const double f = 30 * std::pow(2.0, double(A) * 9.2); const float q = 1.42f - B * 1.36f; a_.poner(f, q, fs_); b_.poner(f, q, fs_); }
                const float k = 1 + D * D * 9.f, c = 1.f / std::sqrt(k);
                if (D > 0.01f) { a = suave<Tubo>(a * k, xL_) * c; b = suave<Tubo>(b * k, xR_) * c; }
                a_.paso(a); b_.paso(b);
                switch (std::clamp(int(C * 3 + 0.5f), 0, 3)) { case 1: a = a_.bp; b = b_.bp; break; case 2: a = a_.hp; b = b_.hp; break; case 3: a = a_.lp + a_.hp; b = b_.lp + b_.hp; break; default: a = a_.lp; b = b_.lp; }
                break;
            }
            case Efecto::Cabina: {
                if (lento) { const double f = 210 * std::pow(0.42, double(A)); a_.poner(f, 0.8f, fs_); b_.poner(f, 0.8f, fs_); const double t = 1700 * std::pow(2.0, double(B) * 2); d_.poner(t, 0.75f, fs_); e_.poner(t, 0.75f, fs_); }
                const float k = 1 + C * C * 24.f, c = 1.f / std::pow(k, 0.5f);
                const float x = suave<Tubo>(a * k, xL_) * c, y = suave<Tubo>(b * k, xR_) * c;
                a_.paso(x); b_.paso(y); d_.paso(a_.hp + a_.bp * 1.5f); e_.paso(b_.hp + b_.bp * 1.5f);
                tL_ += (d_.lp - tL_) * 0.45f; tR_ += (e_.lp - tR_) * 0.45f;
                a += (tL_ * 0.8f - a) * D; b += (tR_ * 0.8f - b) * D;
                break;
            }
            case Efecto::Vinilo: {
                c_.escribir(a, b); girar(1, 0.55f);
                fase2_ += 7.3f / float(fs_); if (fase2_ >= 1) fase2_ -= 1;
                const float o = ms() * (2 + C * C * (9 * (1 + seno_(fase_)) + 0.35f * seno_(fase2_)));
                a = c_.leer(0, o); b = c_.leer(1, o);
                if (lento) { a_.poner(30 + double(D) * 260, 1.3f, fs_); b_.poner(30 + double(D) * 260, 1.3f, fs_); }
                a_.paso(a); b_.paso(b); a = a_.hp; b = b_.hp; tapar(a, b, 1 - D * 0.62f, lento);
                if (A > 0 && azar_() > 1.f - A * A * float(26 / fs_)) { golpe_ = 1; env_ = 0.12f + 0.5f * std::fabs(azar_()); env2_ = azar_(); }
                env_ -= env_ * 0.09f; const float ch = azar_() * env_ * env_ * 1.3f, si = azar_() * B * B * 0.035f; a += ch * (1 + env2_ * 0.5f) + si; b += ch * (1 - env2_ * 0.5f) + azar_() * B * B * 0.035f;
                break;
            }
            case Efecto::Peine: {
                if (lento) meta2_ = float(fs_ / hercios(24 + double(A) * 60));
                if (largo_ <= 0) largo_ = meta2_;
                largo_ += (meta2_ - largo_) * 0.003f;
                const float k = std::min(0.985f, B * 1.05f); float x = c_.leer(0, largo_), y = c_.leer(1, largo_);
                tL_ += (x - tL_) * (1 - C * 0.85f) + 1e-20f; tR_ += (y - tR_) * (1 - C * 0.85f) + 1e-20f;
                c_.escribir(a + tL_ * k, b + tR_ * k); const float g = std::sqrt(1 - k * k * 0.9f);
                a += (tL_ * g * 1.6f - a) * D + a * D * 0.35f; b += (tR_ * g * 1.6f - b) * D + b * D * 0.35f;
                break;
            }
            case Efecto::Anillo: {
                fase2_ += (0.1f + C * C * 9.f) / float(fs_); if (fase2_ >= 1) fase2_ -= 1;
                girar(1, 20.f * std::pow(2.f, A * 7.6f + B * 1.5f * seno_(fase2_)));
                const float s = seno_(fase_); a += (a * s * 1.3f - a) * D; b += (b * s * 1.3f - b) * D;
                break;
            }
            case Efecto::Anchura: {
                c_.escribir(a, b);
                float m = (a + b) * 0.5f, s = (a - b) * 0.5f;
                if (lento) a_.poner(60 + double(C) * 340, 1.42f, fs_);
                s += (c_.leer(0, 11.3f * ms()) - c_.leer(1, 17.9f * ms())) * B * 0.45f;
                a_.paso(s); if (C > 0.01f) s = a_.hp;
                s *= A * 2; a = m + s; b = m - s;
                break;
            }
            case Efecto::Puerta: {
                static constexpr uint16_t dibujos[8] = {0x5555, 0x1111, 0x7777, 0xB6DB, 0x5B5B, 0xF5F5, 0xD6B5, 0x9249};
                static constexpr double vel[4] = {0.5, 1, 2, 4};
                pos_ += bpm_ / 15.0 / fs_;
                const double x = pos_ * vel[std::clamp(int(B * 3 + 0.5f), 0, 3)]; const int k = int(x) & 15; const float q = float(x - std::floor(x));
                const bool si = (dibujos[std::clamp(int(A * 7 + 0.5f), 0, 7)] >> k & 1) && q < 0.92f;
                g_ += ((si ? 1.f : 0.f) - g_) * coef_; if (lento) coef_ = coeficiente(0.0008 + double(C * C) * 0.06, fs_);
                a *= 1 - D * (1 - g_); b *= 1 - D * (1 - g_);
                break;
            }
            case Efecto::Transitorios: {
                const float x = std::max(std::fabs(a), std::fabs(b));
                if (lento) { sube_ = coeficiente(0.0008, fs_); baja_ = coeficiente(0.03, fs_); coef_ = coeficiente(0.02, fs_); tono_ = coeficiente(0.25, fs_); }
                env_ += (x - env_) * (x > env_ ? sube_ : baja_); env2_ += (x - env2_) * (x > env2_ ? coef_ : baja_); rl_ += (x - rl_) * (x > rl_ ? sube_ : tono_);
                const float go = std::clamp((env_ - env2_) / (env_ + 1e-3f), 0.f, 1.f), co = std::clamp((rl_ - env_) / (rl_ + 1e-3f), 0.f, 1.f);
                g_ += (std::exp((A - 0.5f) * 3.6f * go + (B - 0.5f) * 4.f * co) - g_) * 0.05f;
                const float v = g_ * (0.35f + C * 1.3f); a = suave<Tubo>(a * v, xL_); b = suave<Tubo>(b * v, xR_);
                break;
            }
            case Efecto::Pliegue: {
                const float k = 0.6f + A * A * 9.f, o = (B - 0.5f) * 1.4f;
                float x = seno_((a * k + o) * 0.25f), y = seno_((b * k + o) * 0.25f); dl_ += (x - dl_) * 0.001f; dr_ += (y - dr_) * 0.001f; x = (x - dl_) * 0.7f; y = (y - dr_) * 0.7f;
                tapar(x, y, C, lento); a += (x - a) * D; b += (y - b) * D;
                break;
            }
            default: break;
        }
        l += (a - l) * mez_; r += (b - r) * mez_;
    }

private:
    float ms() const { return float(fs_) * 0.001f; }
    void girar(int n, float hz) { fase_ += float(n) * hz / float(fs_); if (fase_ >= 1) fase_ -= std::floor(fase_); }
    // Un tono que oscurece: 0 tapado, 1 abierto.
    void tapar(float& x, float& y, float v, bool lento) {
        if (lento) tono_ = 1.f - float(std::exp(-2 * kPi * std::min(fs_ * 0.45, 500.0 * std::pow(2.0, double(v) * 5.3)) / fs_));
        tL_ += (x - tL_) * tono_ + 1e-20f; tR_ += (y - tR_) * tono_ + 1e-20f; x = tL_; y = tR_;
    }
    // Curvas con su integral: promediarlas entre muestras genera menos aliasing.
    struct Tubo { static float f(float x) { return std::tanh(x); } static float i(float x) { const float a = std::fabs(x); return a + std::log1p(std::exp(-2 * a)) - 0.6931472f; } };
    struct Recta { static float f(float x) { return std::clamp(x, -1.f, 1.f); } static float i(float x) { const float a = std::fabs(x); return a < 1 ? 0.5f * x * x : a - 0.5f; } };
    template <typename K> static float suave(float x, float& antes) { const float d = x - antes, y = std::fabs(d) < 1e-3f ? K::f(0.5f * (x + antes)) : (K::i(x) - K::i(antes)) / d; antes = x; return y; }
    static float pasaTodo(float x, float c, float& x1, float& y1) { const float y = c * x + x1 - c * y1; x1 = x; y1 = y + 1e-20f; return y; }
    // Cambio de altura por granos: dos lecturas que se cruzan.
    float mover(int canal, float f) const {
        const float w = 48 * ms(), g = f + 0.5f - std::floor(f + 0.5f);
        const float p = seno_(f * 0.5f), q = seno_(g * 0.5f);
        return (c_.leer(canal, 2 + f * w) * p * p + c_.leer(canal, 2 + g * w) * q * q);
    }
    void avanzarGrano(float& f, float razon) { f += (1 - razon) / (48 * ms()); f -= std::floor(f); }
    // Una sala pequeña: ocho retardos que se realimentan, dentro de la misma cinta.
    void sala(float& a, float& b, float tam, float cola, float apagado, float mezcla, bool lento) {
        static constexpr float ms8[8] = {23.1f, 29.7f, 34.9f, 39.1f, 43.3f, 48.7f, 55.1f, 61.3f};
        if (lento) { meta2_ = 0.35f + tam * 1.3f; if (largo_ <= 0) largo_ = meta2_; const double rt = 0.15 + double(cola * cola) * 5; for (size_t i = 0; i < 8; ++i) gan_[i] = float(std::pow(10.0, -3 * double(ms8[i] * largo_) * 0.001 / rt)); coef_ = 0.95f - apagado * 0.82f; }
        largo_ += (meta2_ - largo_) * 0.0002f;
        float o[8], suma = 0;
        for (size_t i = 0; i < 8; ++i) { fdn_[i] += (c_.leer8(i, ms8[i] * largo_ * ms()) * gan_[i] - fdn_[i]) * coef_ + 1e-20f; o[i] = fdn_[i]; suma += o[i]; }
        const float x = pasaTodo(pasaTodo(a, 0.6f, ap_[0], ap_[1]), -0.55f, ap_[2], ap_[3]), y = pasaTodo(pasaTodo(b, 0.6f, ap_[4], ap_[5]), -0.55f, ap_[6], ap_[7]);
        // La mezcla entre líneas conserva la energía, así la cola nunca crece.
        suma *= 0.25f; float n[8]; for (size_t i = 0; i < 8; ++i) n[i] = (i & 1 ? y : x) * 0.5f + o[i] - suma;
        c_.escribir8(n);
        const float k = mezcla * 0.62f; a = a * (1 - mezcla * 0.5f) + (o[0] - o[2] + o[4] - o[6]) * k; b = b * (1 - mezcla * 0.5f) + (o[1] - o[3] + o[5] - o[7]) * k;
    }

    double fs_ = 48000, bpm_ = 124, pos_ = 0;
    int tipo_ = 0, cuenta_ = 0, golpe_ = 0;
    std::array<float, 4> p_{0.5f, 0.5f, 0.5f, 0.5f}, s_{0.5f, 0.5f, 0.5f, 0.5f};
    float on_ = 1, meta_ = 0, mez_ = 0;
    float env_ = 0, env2_ = 0, g_ = 1, metaG_ = 1, sube_ = 0.01f, baja_ = 0.001f, coef_ = 0.1f, a2_ = 0, xL_ = 0, xR_ = 0, tL_ = 0, tR_ = 0, tono_ = 0.5f, cL_ = 0, cR_ = 0, dl_ = 0, dr_ = 0, rl_ = 0, rr_ = 0;
    float fase_ = 0, fase2_ = 0, fase3_ = 0, largo_ = 0, meta2_ = 0;
    std::array<float, 24> ap_{};
    std::array<float, 8> fdn_{}, gan_{};
    Svf a_, b_, d_, e_;
    Cinta c_;
    Seno seno_;
    Azar azar_;
};

}  // namespace auroralab
