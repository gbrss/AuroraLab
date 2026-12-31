#pragma once
#include <algorithm>
#include <array>
#include <cmath>

namespace auroralab {

// Cuánto se oye una señal, en LUFS de "corto plazo" (ITU-R BS.1770): se le da el peso
// con que escucha el oído y se promedian los últimos tres segundos.
class Sonoridad {
public:
    void preparar(double fs) noexcept {
        const double pi = 3.14159265358979323846;
        {   // Un realce de agudos, como el que hace la cabeza.
            const double k = std::tan(pi * 1681.974450955533 / fs), q = 0.7071752369554196, vh = std::pow(10.0, 3.999843853973347 / 20), vb = std::pow(vh, 0.4996667741545416), a0 = 1 + k / q + k * k;
            f_[0] = {(vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0};
        }
        {   // Los graves más hondos casi no cuentan.
            const double k = std::tan(pi * 38.13547087602444 / fs), q = 0.5003270373238773, a0 = 1 + k / q + k * k;
            f_[1] = {1, -2, 1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0};
        }
        por_ = std::max(1, int(fs / 10));
        limpiar();
    }
    void limpiar() noexcept { z_ = {}; bloques_ = {}; suma_ = 0; n_ = 0; i_ = 0; llenos_ = 0; valor_ = kSilencio; }
    void paso(float l, float r) noexcept {
        const double a = filtrar(0, l), b = filtrar(1, r);
        suma_ += a * a + b * b;
        if (++n_ < por_) return;
        bloques_[size_t(i_)] = suma_ / n_; suma_ = 0; n_ = 0;
        i_ = (i_ + 1) % int(bloques_.size()); llenos_ = std::min(llenos_ + 1, int(bloques_.size()));
        double m = 0; for (int j = 0; j < llenos_; ++j) m += bloques_[size_t(j)];
        m /= llenos_;
        valor_ = m > 1e-12 ? std::max(kSilencio, float(-0.691 + 10 * std::log10(m))) : kSilencio;
    }
    float lufs() const noexcept { return valor_; }
    static constexpr float kSilencio = -70;

private:
    struct Coef { double b0, b1, b2, a1, a2; };
    double filtrar(int canal, double x) noexcept {
        for (int e = 0; e < 2; ++e) {
            const Coef& c = f_[size_t(e)]; auto& z = z_[size_t(canal * 2 + e)];
            const double y = c.b0 * x + z[0];
            z[0] = c.b1 * x - c.a1 * y + z[1]; z[1] = c.b2 * x - c.a2 * y;
            x = y;
        }
        return x;
    }
    std::array<Coef, 2> f_{};
    std::array<std::array<double, 2>, 4> z_{};
    std::array<double, 30> bloques_{};
    double suma_ = 0;
    int n_ = 0, i_ = 0, por_ = 4800, llenos_ = 0;
    float valor_ = kSilencio;
};

}  // namespace auroralab
