// Efectos que se intercalan en una máquina o en la salida: dos espacios por canal,
// cada uno con uno de los 24 efectos y cuatro perillas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <cstdlib>
#include <memory>

#include "Maquina.h"
#include "Red.h"

namespace auroralab {

// Memoria para retardos. calloc entrega páginas que no ocupan nada hasta usarlas, y
// contar lo escrito evita tener que borrarlas al cambiar de efecto.
class Carrete {
public:
    void preparar(size_t n) {
        size_t m = 1; while (m < n) m <<= 1;
        if (m != cabe_) { d_.reset(static_cast<float*>(std::calloc(m * 2, sizeof(float)))); cabe_ = d_ ? m : 0; }
        n_ = cabe_; limpiar();
    }
    void limpiar() { w_ = 0; hay_ = 0; }
    // Ocupa solo lo que pide el efecto: una vuelta corta cabe en la memoria rápida del procesador.
    void usar(size_t n) { size_t m = 1024; while (m < n && m < cabe_) m <<= 1; n_ = std::min(m, cabe_); limpiar(); }
    size_t largo() const { return n_; }
    size_t cabe() const { return cabe_; }
    void escribir(float l, float r) { if (!n_) return; d_[w_] = l; d_[n_ + w_] = r; w_ = (w_ + 1) & (n_ - 1); if (hay_ < n_) ++hay_; }
    // Lo que se escribió hace "atras" muestras, con decimales.
    float leer(int canal, float atras) const {
        const float a = std::clamp(atras, 1.f, float(n_ > 4 ? n_ - 4 : 1)); const size_t i = size_t(a); const float f = a - float(i);
        const float x = en(canal, i), y = en(canal, i + 1);
        return x + (y - x) * f;
    }
    // Con curva de cuatro puntos, para los retardos que se mueven: no apaga los agudos.
    float leerFino(int canal, float atras) const {
        const float a = std::clamp(atras, 2.f, float(n_ > 8 ? n_ - 5 : 2)); const size_t i = size_t(a); const float f = a - float(i);
        const float p = en(canal, i - 1), x = en(canal, i), y = en(canal, i + 1), q = en(canal, i + 2);
        return x + 0.5f * f * (y - p + f * (2 * p - 5 * x + 4 * y - q + f * (3 * (x - y) + q - p)));
    }
    float en(int canal, size_t atras) const { return atras > hay_ || !n_ ? 0.f : d_[size_t(canal) * n_ + ((w_ + n_ - atras) & (n_ - 1))]; }
    // La memoria tal cual, en cero, para quien la reparte a su manera.
    float* prestar(size_t n) { if (n > cabe_ * 2) return nullptr; std::fill_n(d_.get(), n, 0.f); return d_.get(); }
private:
    struct Libre { void operator()(float* p) const { std::free(p); } };
    std::unique_ptr<float[], Libre> d_;
    size_t n_ = 0, cabe_ = 0, w_ = 0, hay_ = 0;
};

// Curvas que saturan, promediadas entre una muestra y la siguiente con su integral. Escritas
// así no hay divisiones por números chicos y nunca pierden precisión.
struct Tubo {  // x / raíz(1 + x²)
    float x = 0, s = 1;
    void limpiar() { x = 0; s = 1; }
    float operator()(float n) { const float t = std::sqrt(1 + n * n), y = (n + x) / (t + s); x = n; s = t; return y; }
};
struct Recta {  // corte recto en uno
    float x = 0;
    void limpiar() { x = 0; }
    float operator()(float n) {
        const float a = x; x = n;
        if (std::fabs(a) <= 1 && std::fabs(n) <= 1) return 0.5f * (a + n);
        if (std::fabs(n - a) < 1e-3f) return std::clamp(0.5f * (a + n), -1.f, 1.f);
        const auto i = [](double v) { const double b = std::fabs(v); return b < 1 ? 0.5 * v * v : b - 0.5; };
        return float((i(double(n)) - i(double(a))) / (double(n) - double(a)));
    }
};
struct Valor {  // valor absoluto: duplica la nota
    float x = 0;
    void limpiar() { x = 0; }
    float operator()(float n) { const float a = x; x = n; return a * n >= 0 ? 0.5f * std::fabs(a + n) : 0.5f * (a * a + n * n) / std::fabs(n - a); }
};
struct Doblez {  // seno de lo que entra, en vueltas
    float x = 0; Seno seno;
    void limpiar() { x = 0; }
    float operator()(float n) { const float m = 0.5f * (n + x), h = 0.5f * (n - x); x = n; const float w = float(2 * kPi) * h; return seno(m) * (std::fabs(w) < 0.02f ? 1 - w * w * (1 / 6.f) : seno(h) / w); }
};

// Limitador que mira un poco adelante. La ganancia baja en línea recta y llega a su lugar
// justo cuando sale el pico, así nunca hay que recortar.
class Tope {
public:
    void preparar(double fs, double seg) { largo_ = std::clamp(int(fs * seg), 8, kMax - 2); limpiar(); }
    void limpiar() { g_.fill(1); suma_ = largo_; rel_ = 1; n_ = 0; a_ = b_ = 0; for (auto& d : d_) d.fill(0); }
    int atraso() const { return largo_; }
    // "baja" es cuánto se recupera por muestra.
    void paso(float& l, float& r, float techo, float baja) {
        const float x = std::max(std::fabs(l), std::fabs(r)), m = x > techo ? techo / x : 1.f;
        // El mínimo de las últimas muestras, con una cola que se mantiene ordenada.
        while (b_ != a_ && v_[size_t((b_ - 1) & kM)] >= m) --b_;
        v_[size_t(b_ & kM)] = m; i_[size_t(b_ & kM)] = n_; ++b_;
        while (n_ - i_[size_t(a_ & kM)] > unsigned(largo_)) ++a_;
        const float mi = v_[size_t(a_ & kM)];
        rel_ = mi < rel_ ? mi : rel_ + (mi - rel_) * baja;
        const size_t k = size_t(n_ & kM), sale = size_t((n_ - unsigned(largo_)) & kM);
        suma_ += double(rel_) - double(g_[sale]); g_[k] = rel_;
        const float g = float(suma_ / largo_);
        const float p = d_[0][sale], q = d_[1][sale];
        d_[0][k] = l; d_[1][k] = r; ++n_;
        l = std::clamp(p * g, -techo, techo); r = std::clamp(q * g, -techo, techo);
    }
private:
    static constexpr int kMax = 1024;
    static constexpr unsigned kM = kMax - 1;
    std::array<float, size_t(kMax)> v_{}, g_{};
    std::array<unsigned, size_t(kMax)> i_{};
    std::array<std::array<float, size_t(kMax)>, 2> d_{};
    int largo_ = 96; unsigned n_ = 0, a_ = 0, b_ = 0;
    double suma_ = 96; float rel_ = 1;
};

class Inserto {
public:
    void preparar(double fs) { fs_ = fs; c_.preparar(size_t(fs * 3.1)); limpiar(); poner(5, on_); }
    void limpiar() {
        const Efecto e = Efecto(tipo_);
        // El eco más largo es de tres segundos. Los demás usan muy poco.
        if (e != Efecto::Retardo) c_.usar(size_t(fs_ * (e == Efecto::Octavador ? 0.12 : 0.06))); else c_.usar(c_.cabe());
        tope_.preparar(fs_, 0.002);
        if (e == Efecto::Sala) { if (float* p = c_.prestar(Red::pide(fs_, 0.92))) red_.preparar(fs_, 0.92, p); sala_ = {-1, -1, -1}; }
        for (auto& c : x4_) c.limpiar();
        for (auto& t : tubo_) t.limpiar();
        for (auto& t : recta_) t.limpiar();
        for (auto& t : valor_) t.limpiar();
        for (auto& t : doblez_) t.limpiar();
        falta_ = 0; ruido_ = 0; pesos_ = {1, 0, 0};
        env_ = env2_ = 0; g_ = metaG_ = 1; tL_ = tR_ = 0; cL_ = cR_ = 0; fase_ = fase2_ = 0; cuenta_ = 0; rl_ = rr_ = 0; dl_ = dr_ = 0; largo_ = 0; octava_ = {};
        for (auto* f : {&a_, &b_, &d_, &e_}) f->limpiar();
        ap_.fill(0);
    }
    // 0 tipo (centésimos), 1 a 4 perillas, 5 encendido.
    void poner(int p, float v) {
        if (p == 0) { const int t = std::clamp(int(v * 100 + 0.5f), 0, int(Efecto::Total) - 1); if (t != tipo_) { tipo_ = t; s_ = p_; limpiar(); mez_ = 0; } }
        else if (p < 5) p_[size_t(p - 1)] = v; else on_ = v;
        meta_ = on_ > 0.5f && tipo_ ? 1.f : 0.f;
    }
    bool usa() const { return meta_ > 0 || mez_ > 1e-3f; }
    // Si todavía queda algo por oír después de que la máquina calló.
    bool colea() const { return usa() && falta_ > 0; }
    // El vinilo suena por sí solo mientras corre la canción.
    bool propio() const { return usa() && Efecto(tipo_) == Efecto::Vinilo; }
    void compas(double bpm, double pos, bool vivo) { bpm_ = bpm; if (pos >= 0) pos_ = pos; vivo_ = vivo; }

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
                const auto curva = [&](size_t k, float v) {
                    v *= d;
                    switch (m) {
                        case 1: return x4_[k].paso(v, [&](float q) { return recta_[k](q); });
                        // Descentrada: agrega armónicos pares.
                        case 2: return x4_[k].paso(v, [&](float q) { return tubo_[k](q * 1.6f + 0.6f); }) - 0.5145f;
                        case 3: return (x4_[k].paso(v, [&](float q) { return valor_[k](tubo_[k](q)); }) - 0.35f) * 1.4f;
                        default: return x4_[k].paso(v, [&](float q) { return tubo_[k](q * 1.15f); });
                    }
                };
                float x = curva(0, a) * c, y = curva(1, b) * c;
                if (m >= 2) sinContinua(x, y);
                tapar(x, y, B, lento); directo(a, b);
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
                const float x = c_.leerFino(0, (9.f + f * s) * o), y = c_.leerFino(1, (9.f + f * c) * o), z = c_.leerFino(0, (16.f - f * c) * o), q = c_.leerFino(1, (16.f - f * s) * o);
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
                rl_ = c_.leerFino(0, (0.4f + f * (0.5f + 0.5f * seno_(fase_))) * o); rr_ = c_.leerFino(1, (0.4f + f * (0.5f + 0.5f * seno_(fase_ + 0.2f))) * o);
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
                if (lento) {
                    double t = pasos[std::clamp(int(p_[0] * 7 + 0.5f), 0, 7)] * 15 / bpm_ * fs_;
                    while (t > double(c_.largo()) - 8) t *= 0.5;  // si no cabe, a la mitad: sigue a tempo
                    if (largo_ <= 0) largo_ = float(t);
                    meta2_ = float(t);
                }
                largo_ += (meta2_ - largo_) * 0.0005f;
                float x = c_.leerFino(0, largo_), y = c_.leerFino(1, largo_);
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
                if (lento) baja_ = coeficiente(0.01 * std::pow(60.0, double(C)), fs_);
                tope_.paso(a, b, 0.1f + B * 0.9f, baja_);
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
                // Abajo, dos abajo y arriba. Las que están en cero no se calculan.
                static constexpr float razon[3] = {0.5f, 0.25f, 2};
                const float cuanto[3] = {A, B, C * 0.8f};
                for (size_t i = 0; i < 3; ++i) if (cuanto[i] > 0.003f) { float x, y; trasladar(octava_[i], razon[i], x, y); a += x * cuanto[i]; b += y * cuanto[i]; }
                break;
            }
            case Efecto::Vibrato: {
                c_.escribir(a, b); girar(1, 0.4f + A * A * 11.f);
                const float hz = 0.4f + A * A * 11.f, am = std::min(12.f, B * B * 11.f / hz) * ms(), o = 1 + ms() + am;
                a = c_.leerFino(0, o + am * seno_(fase_)); b = c_.leerFino(1, o + am * seno_(fase_ + C * 0.5f));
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
                if (D > 0.005f) {
                    // Entra de a poco: con la perilla en cero el sonido pasa intacto.
                    const float x = x4_[0].paso(a * k, [&](float q) { return tubo_[0](q); }) * c, y = x4_[1].paso(b * k, [&](float q) { return tubo_[1](q); }) * c, w = std::min(1.f, D * 12);
                    directo(a, b); a += (x - a) * w; b += (y - b) * w;
                } else { x4_[0].paso(a, [](float q) { return q; }); x4_[1].paso(b, [](float q) { return q; }); directo(a, b); }
                a_.paso(a); b_.paso(b);
                // Al cambiar de tipo, uno se va mientras el otro llega.
                const int t = std::clamp(int(C * 3 + 0.5f), 0, 3);
                static constexpr float tipos[4][3] = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 0, 1}};
                for (size_t i = 0; i < 3; ++i) pesos_[i] += (tipos[t][i] - pesos_[i]) * 0.005f;
                a = a_.lp * pesos_[0] + a_.bp * pesos_[1] + a_.hp * pesos_[2]; b = b_.lp * pesos_[0] + b_.bp * pesos_[1] + b_.hp * pesos_[2];
                break;
            }
            case Efecto::Cabina: {
                if (lento) {
                    const double f = 210 * std::pow(0.42, double(A)), t = 1700 * std::pow(2.0, double(B) * 2);
                    a_.poner(f, 0.8f, fs_); b_.poner(f, 0.8f, fs_); d_.poner(t, 0.75f, fs_); e_.poner(t, 0.75f, fs_); coef_ = 1.f - float(std::exp(-2 * kPi * 4600 / fs_));
                }
                const float k = 1 + C * C * 24.f, c = 1.f / std::sqrt(k);
                const float x = x4_[0].paso(a * k, [&](float q) { return tubo_[0](q * 1.15f); }) * c, y = x4_[1].paso(b * k, [&](float q) { return tubo_[1](q * 1.15f); }) * c;
                a_.paso(x); b_.paso(y); d_.paso(a_.hp + a_.bp * 1.5f); e_.paso(b_.hp + b_.bp * 1.5f);
                tL_ += (d_.lp - tL_) * coef_ + 1e-20f; tR_ += (e_.lp - tR_) * coef_ + 1e-20f; directo(a, b);
                a += (tL_ * 0.8f - a) * D; b += (tR_ * 0.8f - b) * D;
                break;
            }
            case Efecto::Vinilo: {
                c_.escribir(a, b); girar(1, 0.55f);
                fase2_ += 7.3f / float(fs_); if (fase2_ >= 1) fase2_ -= 1;
                const float o = ms() * (2 + C * C * (9 * (1 + seno_(fase_)) + 0.35f * seno_(fase2_)));
                a = c_.leerFino(0, o); b = c_.leerFino(1, o);
                if (lento) { coef_ = coeficiente(0.00022, fs_); a_.poner(30 + double(D) * 260, 1.3f, fs_); b_.poner(30 + double(D) * 260, 1.3f, fs_); }
                a_.paso(a); b_.paso(b); a = a_.hp; b = b_.hp; tapar(a, b, 1 - D * 0.62f, lento);
                if (A > 0 && azar_() > 1.f - A * A * float(26 / fs_)) { env_ = 0.12f + 0.5f * std::fabs(azar_()); env2_ = azar_(); }
                // El polvo y el soplo se van cuando se detiene la música.
                ruido_ += ((vivo_ ? 1.f : 0.f) - ruido_) * float((vivo_ ? 20 : 4) / fs_); if (!vivo_ && ruido_ < 1e-4f) ruido_ = 0;
                env_ -= env_ * coef_; const float ch = azar_() * env_ * env_ * 1.3f * ruido_, so = B * B * 0.035f * ruido_; a += ch * (1 + env2_ * 0.5f) + azar_() * so; b += ch * (1 - env2_ * 0.5f) + azar_() * so;
                break;
            }
            case Efecto::Peine: {
                if (lento) meta2_ = float(fs_ / hercios(24 + double(A) * 60));
                if (largo_ <= 0) largo_ = meta2_;
                largo_ += (meta2_ - largo_) * 0.003f;
                const float k = std::min(0.985f, B * 1.05f); float x = c_.leerFino(0, largo_), y = c_.leerFino(1, largo_);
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
                const float v = g_ * (0.35f + C * 1.3f); a = tubo_[0](a * v); b = tubo_[1](b * v);
                break;
            }
            case Efecto::Pliegue: {
                const float k = (0.6f + A * A * 9.f) * 0.25f, o = (B - 0.5f) * 0.35f;
                float x = x4_[0].paso(a, [&](float q) { return doblez_[0](q * k + o); }), y = x4_[1].paso(b, [&](float q) { return doblez_[1](q * k + o); });
                sinContinua(x, y); x *= 0.7f; y *= 0.7f;
                tapar(x, y, C, lento); directo(a, b); a += (x - a) * D; b += (y - b) * D;
                break;
            }
            default: break;
        }
        l += (a - l) * mez_; r += (b - r) * mez_;
        // Mientras salga algo se sigue calculando; un eco puede callar un rato entre repeticiones.
        if (std::fabs(l) + std::fabs(r) > 2e-5f) falta_ = int(float(fs_) * 0.12f + (Efecto(tipo_) == Efecto::Retardo ? largo_ * 1.05f : 0.f)); else if (falta_ > 0) --falta_;
    }

private:
    float ms() const { return float(fs_) * 0.001f; }
    void girar(int n, float hz) { fase_ += float(n) * hz / float(fs_); if (fase_ >= 1) fase_ -= std::floor(fase_); }
    // Un tono que oscurece: 0 tapado, 1 abierto.
    void tapar(float& x, float& y, float v, bool lento) {
        if (lento) tono_ = 1.f - float(std::exp(-2 * kPi * std::min(fs_ * 0.45, 500.0 * std::pow(2.0, double(v) * 5.3)) / fs_));
        tL_ += (x - tL_) * tono_ + 1e-20f; tR_ += (y - tR_) * tono_ + 1e-20f; x = tL_; y = tR_;
    }
    void sinContinua(float& x, float& y) { const float k = float(16 / fs_); dl_ += (x - dl_) * k; dr_ += (y - dr_) * k; x -= dl_; y -= dr_; }
    // El sonido sin efecto espera lo mismo que tarda el sobremuestreo: mezclados quedan juntos.
    void directo(float& a, float& b) { c_.escribir(a, b); a = c_.en(0, size_t(Cuatro::kAtraso) + 1); b = c_.en(1, size_t(Cuatro::kAtraso) + 1); }
    static float pasaTodo(float x, float c, float& x1, float& y1) { const float y = c * x + x1 - c * y1; x1 = x; y1 = y + 1e-20f; return y; }
    // Cambio de altura: se lee la cinta más lento o más rápido, y cuando la lectura se aleja
    // mucho salta a otro punto. El salto se busca donde la onda se parece más a sí misma, así
    // cae en un número entero de ciclos y casi no se nota.
    struct Lectura { float d = 0, d2 = 0, f = 1; };
    void trasladar(Lectura& o, float razon, float& x, float& y) {
        const float m = ms(), v = 1 - razon, cerca = (razon > 1 ? 9.f : 2.f) * m, lejos = cerca + 33 * m;
        if (o.d <= 0) o.d = cerca;
        o.d += v;
        if (o.f < 1) { o.d2 += v; o.f += 1 / (6 * m); }
        else if (v > 0 ? o.d > lejos : o.d < cerca) { o.d2 = o.d; o.d += buscar(o.d, v > 0 ? -1.f : 1.f); o.f = 0; }
        x = c_.leerFino(0, o.d); y = c_.leerFino(1, o.d);
        if (o.f < 1) { const float k = o.f * o.f * (3 - 2 * o.f); x = x * k + c_.leerFino(0, o.d2) * (1 - k); y = y * k + c_.leerFino(1, o.d2) * (1 - k); }
    }
    // Cuánto saltar, entre 4 y 33 ms, en el sentido pedido.
    float buscar(float d, float sentido) const {
        const size_t base = size_t(d); const float m = ms();
        const int salto = std::max(1, int(fs_ / 8000)), largo = int(9 * m), n = largo / salto;
        std::array<float, 128> a; const int N = std::min(n, 128);
        for (int i = 0; i < N; ++i) a[size_t(i)] = mono(base + size_t(i * salto));
        const auto parecido = [&](int j) {
            float ab = 0, bb = 1e-9f;
            for (int i = 0; i < N; ++i) { const float b = mono(size_t(int(base) + int(sentido) * j + i * salto)); ab += a[size_t(i)] * b; bb += b * b; }
            return ab / std::sqrt(bb);
        };
        int mejor = int(33 * m); float mas = -1e9f;
        // Primero a grandes rasgos y después muestra por muestra. A igual parecido, el salto más largo.
        for (int j = int(4 * m); j <= int(33 * m); j += salto) { const float p = parecido(j) * (1 + 0.004f * float(j) / m); if (p > mas) { mas = p; mejor = j; } }
        const int centro = mejor; mas = -1e9f;
        for (int j = std::max(int(3 * m), centro - salto); j <= std::min(centro + salto, int(33 * m)); ++j) { const float p = parecido(j); if (p > mas) { mas = p; mejor = j; } }
        // El ciclo rara vez cabe en muestras justas: se afina con la curva que pasa por los tres mejores.
        const float p = parecido(mejor - 1), q = parecido(mejor + 1), c = p - 2 * mas + q;
        return sentido * (float(mejor) + (c < -1e-9f ? std::clamp(0.5f * (p - q) / c, -0.5f, 0.5f) : 0.f));
    }
    float mono(size_t atras) const { return c_.en(0, atras) + c_.en(1, atras); }
    // Una sala propia: la misma red del espacio general, más chica y a la medida de cada máquina.
    void sala(float& a, float& b, float tam, float cola, float apagado, float mezcla, bool lento) {
        if (lento) {
            const std::array<float, 3> pide{tam, cola, apagado}; float d = 0; for (size_t i = 0; i < 3; ++i) d = std::max(d, std::fabs(pide[i] - sala_[i]));
            if (d > 0.0015f) { sala_ = pide; red_.poner(0.22f + tam * 0.68f, 0.15f + cola * cola * 5, 0.95f - apagado * 0.85f); if (largo_ <= 0) { largo_ = 1; red_.saltar(); } }
        }
        float x, y; red_.paso(a, b, x, y);
        const float k = mezcla * 0.8f; a = a * (1 - mezcla * 0.5f) + x * k; b = b * (1 - mezcla * 0.5f) + y * k;
    }

    double fs_ = 48000, bpm_ = 124, pos_ = 0;
    int tipo_ = 0, cuenta_ = 0, falta_ = 0;
    bool vivo_ = true;
    std::array<float, 4> p_{0.5f, 0.5f, 0.5f, 0.5f}, s_{0.5f, 0.5f, 0.5f, 0.5f};
    float on_ = 1, meta_ = 0, mez_ = 0;
    float env_ = 0, env2_ = 0, g_ = 1, metaG_ = 1, sube_ = 0.01f, baja_ = 0.001f, coef_ = 0.1f, a2_ = 0, ruido_ = 0, tL_ = 0, tR_ = 0, tono_ = 0.5f, cL_ = 0, cR_ = 0, dl_ = 0, dr_ = 0, rl_ = 0, rr_ = 0;
    float fase_ = 0, fase2_ = 0, largo_ = 0, meta2_ = 0;
    std::array<float, 24> ap_{};
    std::array<float, 3> pesos_{1, 0, 0};
    Svf a_, b_, d_, e_;
    Carrete c_;
    Tope tope_;
    std::array<Lectura, 3> octava_{};
    Red red_;
    std::array<float, 3> sala_{-1, -1, -1};
    std::array<Cuatro, 2> x4_;
    std::array<Tubo, 2> tubo_;
    std::array<Recta, 2> recta_;
    std::array<Valor, 2> valor_;
    std::array<Doblez, 2> doblez_;
    Seno seno_;
    Azar azar_;
};

}  // namespace auroralab
