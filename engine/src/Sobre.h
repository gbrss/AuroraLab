// Cambios de frecuencia de muestreo, para lo que genera agudos que no caben: se calcula a dos
// o cuatro veces la velocidad y se filtra antes de volver.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <array>
#include <cstddef>

namespace auroralab {

// Filtros de media banda: los coeficientes de un lado del centro, que vale 0,5.
// El de 10 separa 18 kHz de 30 kHz con más de 70 dB; el de 5 sirve para el paso de dos a cuatro.
template <int K> struct MediaBanda;
template <> struct MediaBanda<10> { static constexpr std::array<float, 10> h = {0.31545768f, -0.09782354f, 0.05068131f, -0.02886989f, 0.01639691f, -0.00884342f, 0.00434561f, -0.00184054f, 0.00060071f, -0.00009937f}; };
template <> struct MediaBanda<5> { static constexpr std::array<float, 5> h = {0.30391226f, -0.06923229f, 0.01820091f, -0.00297139f, 0.00008272f}; };

// Memoria en la que las últimas muestras siempre están de corrido.
template <int N> class Ventana {
    static_assert((N & (N - 1)) == 0, "N debe ser potencia de dos");
public:
    void limpiar() { d_.fill(0); w_ = 0; }
    void poner(float x) { d_[size_t(w_)] = d_[size_t(w_ + N)] = x; w_ = (w_ + 1) & (N - 1); }
    // Puntero a la más antigua de las últimas n.
    const float* ver(int n) const { return &d_[size_t(w_ + N - n)]; }
private:
    std::array<float, size_t(N * 2)> d_{};
    int w_ = 0;
};

// De una frecuencia a la mitad: entran dos muestras y sale una.
template <int K> class Mitad {
public:
    void limpiar() { d_.limpiar(); }
    float paso(float x0, float x1) {
        d_.poner(x0); d_.poner(x1);
        const float* c = d_.ver(4 * K - 1) + 2 * K - 1;
        float y = 0.5f * c[0];
        for (int i = 0; i < K; ++i) y += MediaBanda<K>::h[size_t(i)] * (c[-1 - 2 * i] + c[1 + 2 * i]);
        return y;
    }
private:
    Ventana<K == 10 ? 64 : 32> d_;
};

// De una frecuencia al doble: entra una muestra y salen dos.
template <int K> class Doble {
public:
    void limpiar() { d_.limpiar(); }
    void paso(float x, float& y0, float& y1) {
        d_.poner(x);
        const float* p = d_.ver(2 * K);
        float y = 0;
        for (int i = 0; i < K; ++i) y += MediaBanda<K>::h[size_t(i)] * (p[K - 1 - i] + p[K + i]);
        y0 = 2 * y; y1 = p[K];
    }
private:
    Ventana<K == 10 ? 32 : 16> d_;
};

// Aplica una curva a cuatro veces la velocidad. Atrasa el sonido kAtraso muestras justas.
class Cuatro {
public:
    static constexpr int kAtraso = 24;
    void limpiar() { a_.limpiar(); b_.limpiar(); c_.limpiar(); d_.limpiar(); e_.fill(0); }
    template <typename F> float paso(float x, F&& f) {
        float p[2], q[4];
        a_.paso(x, p[0], p[1]); b_.paso(p[0], q[0], q[1]); b_.paso(p[1], q[2], q[3]);
        for (float& s : q) s = f(s);
        // Cinco muestras más de espera, para que el atraso total sea un número entero.
        const float r[4] = {e_[0], e_[1], e_[2], e_[3]};
        e_[0] = e_[4]; for (size_t i = 0; i < 4; ++i) e_[i + 1] = q[i];
        const float m = c_.paso(r[0], r[1]), n = c_.paso(r[2], r[3]);
        return d_.paso(m, n);
    }
private:
    Doble<10> a_;
    Doble<5> b_;
    Mitad<5> c_;
    Mitad<10> d_;
    std::array<float, 5> e_{};
};

}  // namespace auroralab
