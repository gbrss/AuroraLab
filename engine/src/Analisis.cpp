// Análisis de grabaciones.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "auroralab/Analisis.h"

#include <complex>

#include "Muestra.h"

namespace auroralab {

namespace {
using Cx = std::complex<float>;

// Transformada de Fourier de largo potencia de dos.
class Fourier {
public:
    explicit Fourier(size_t n) : n_(n), giro_(n / 2), orden_(n) {
        for (size_t i = 0; i < n / 2; ++i) giro_[i] = Cx(float(std::cos(2 * kPi * double(i) / double(n))), float(-std::sin(2 * kPi * double(i) / double(n))));
        for (size_t i = 1, j = 0; i < n; ++i) { size_t b = n >> 1; for (; j & b; b >>= 1) j ^= b; j ^= b; orden_[i] = j; }
    }
    void operator()(std::vector<Cx>& x) const {
        for (size_t i = 1; i < n_; ++i) if (i < orden_[i]) std::swap(x[i], x[orden_[i]]);
        for (size_t l = 2; l <= n_; l <<= 1) {
            const size_t m = l / 2, p = n_ / l;
            for (size_t i = 0; i < n_; i += l) for (size_t k = 0; k < m; ++k) {
                const Cx w = giro_[k * p], b = x[i + k + m], t(b.real() * w.real() - b.imag() * w.imag(), b.real() * w.imag() + b.imag() * w.real());
                x[i + k + m] = x[i + k] - t; x[i + k] += t;
            }
        }
    }
    size_t largo() const { return n_; }
private:
    size_t n_; std::vector<Cx> giro_; std::vector<size_t> orden_;
};

size_t potencia(size_t n) { size_t m = 1; while (m < n) m <<= 1; return m; }

Tramo acotar(const Grabacion& g, size_t desde, size_t hasta) { hasta = hasta ? std::min(hasta, g.cuadros) : g.cuadros; return {std::min(desde, hasta), hasta}; }

// Los dos lados juntos, una muestra de cada "salto" después de promediar las que se saltan.
std::vector<float> mono(const Grabacion& g, Tramo t, size_t salto) {
    std::vector<float> x((t.hasta - t.desde) / salto);
    for (size_t i = 0; i < x.size(); ++i) { float s = 0; for (size_t k = 0; k < salto; ++k) { const size_t j = t.desde + i * salto + k; s += g.leer(0, j) + (g.estereo ? g.leer(1, j) : 0.f); } x[i] = s / float(salto); }
    return x;
}

// Autocorrelación normalizada (de -1 a 1) de x[0..n) para atrasos de 0 a n.
struct Parecido {
    Fourier f; std::vector<Cx> b; std::vector<float> r; std::vector<double> suma;  // la energía hasta cada frecuencia
    explicit Parecido(size_t n) : f(potencia(n * 2)), b(f.largo()), r(n), suma(f.largo() / 2 + 1, 0.0) {}
    void operator()(const float* x, size_t n) {
        std::fill(b.begin(), b.end(), Cx()); for (size_t i = 0; i < n; ++i) b[i] = x[i];
        f(b); for (auto& v : b) v = std::norm(v);
        for (size_t k = 0; k < suma.size() - 1; ++k) suma[k + 1] = suma[k] + double(b[k].real());
        f(b);
        double m = 0; for (size_t i = 0; i < n; ++i) m += 2 * double(x[i]) * double(x[i]);
        const float e = 1.f / float(b.size());
        for (size_t t = 0; t < n; ++t) { r[t] = m > 1e-9 ? float(2 * double(b[t].real() * e) / m) : 0.f; m -= double(x[t]) * double(x[t]) + double(x[n - 1 - t]) * double(x[n - 1 - t]); }
    }
    // Qué parte de la energía está más abajo de esa frecuencia, dada en vueltas por muestra.
    float debajo(double v) const { return suma.back() > 0 ? float(suma[std::min(suma.size() - 1, size_t(v * double(b.size())))] / suma.back()) : 0.f; }
};

float cima(const std::vector<float>& r, size_t i, float* alto = nullptr) {  // el punto más alto entre muestras
    const float a = r[i - 1], b = r[i], c = r[i + 1], d = a - 2 * b + c, p = std::fabs(d) > 1e-12f ? 0.5f * (a - c) / d : 0.f;
    if (alto) *alto = b - 0.25f * (a - c) * p;
    return float(i) + std::clamp(p, -1.f, 1.f);
}
}  // namespace

Ficha fichaDe(const Audio& a) { return a ? Ficha{a->fs, a->cuadros, a->estereo ? 2 : 1} : Ficha{}; }

float picoDe(const Audio& a, size_t desde, size_t hasta) {
    if (!a) return 0;
    const Tramo t = acotar(*a, desde, hasta); int m = 0;
    for (int c = 0; c < (a->estereo ? 2 : 1); ++c) { const int16_t* d = a->niveles[0].canal(c); for (size_t i = t.desde; i < t.hasta; ++i) m = std::max(m, std::abs(int(d[i]))); }
    return float(m) * Grabacion::kEscala;
}

void dibujar(const Audio& a, size_t desde, size_t hasta, int columnas, float* s) {
    if (columnas < 1) return;
    std::fill(s, s + columnas * 2, 0.f); if (!a) return;
    const Tramo t = acotar(*a, desde, hasta); const double paso = double(t.hasta - t.desde) / columnas; const int canales = a->estereo ? 2 : 1;
    for (int k = 0; k < columnas; ++k) {
        const size_t i0 = t.desde + size_t(k * paso), i1 = std::min(t.hasta, std::max(i0 + 1, t.desde + size_t((k + 1) * paso))); if (i0 >= i1) continue;
        // En un tramo muy largo basta mirar unas dos mil muestras por columna.
        const size_t salto = std::max<size_t>(1, (i1 - i0) / 2048); int lo = 32767, hi = -32768;
        for (int c = 0; c < canales; ++c) { const int16_t* d = a->niveles[0].canal(c); for (size_t i = i0; i < i1; i += salto) { lo = std::min(lo, int(d[i])); hi = std::max(hi, int(d[i])); } }
        s[k * 2] = float(lo) * Grabacion::kEscala; s[k * 2 + 1] = float(hi) * Grabacion::kEscala;
    }
}

Tramo sinSilencio(const Audio& a) {
    if (!a) return {};
    const float pico = picoDe(a); if (pico < 1e-4f) return {0, a->cuadros};
    // A mil veces menos que el punto más fuerte ya no se oye nada. Se deja un pequeño margen.
    const int u = std::max(3, int(pico * 32767 * 0.0012f)); const int canales = a->estereo ? 2 : 1;
    const auto suena = [&](size_t i) { for (int c = 0; c < canales; ++c) if (std::abs(int(a->niveles[0].canal(c)[i])) > u) return true; return false; };
    size_t i = 0, j = a->cuadros; while (i < j && !suena(i)) ++i; while (j > i && !suena(j - 1)) --j;
    const size_t antes = size_t(a->fs * 0.001), despues = size_t(a->fs * 0.01);
    return {i > antes ? i - antes : 0, std::min(a->cuadros, j + despues)};
}

namespace {
struct Voto { float nota, peso; };

// Escucha un trozo del largo de "p" y opina qué nota suena. Un peso de cero es que no hay una clara.
Voto opinar(Parecido& p, const float* x, size_t W, double fs, float nivel) {
    p(x, W); const auto& r = p.r;
    // La primera cima que llega cerca de la más alta es el período. Antes hay que bajar de cero.
    size_t k = 1; const size_t fin = std::min(W * 2 / 3, size_t(fs / 24)); while (k < fin && r[k] > 0) ++k;
    std::vector<std::pair<size_t, float>> cimas; float mejor = 0;
    for (; k + 1 < fin; ++k) if (r[k] > 0 && r[k] >= r[k - 1] && r[k] > r[k + 1]) { float h; cima(r, k, &h); cimas.push_back({k, h}); mejor = std::max(mejor, h); }
    if (mejor >= 0.5f) {
        // Si buena parte del sonido es más grave que la nota propuesta, esa nota no es la base: es
        // un armónico fuerte, como los de una barra de metal.
        float T = 0, claro = 0; for (const auto& c : cimas) if (c.second >= mejor * 0.9f && p.debajo(0.72 / double(c.first)) < 0.2f) { T = cima(r, c.first); claro = c.second; break; }
        if (T >= 2) {
            // Varios períodos más allá, el mismo error pesa menos: se afina por partes.
            for (int n = 2; n <= 64; n *= 2) {
                const float en = T * float(n); if (en + 3 > float(fin)) break;
                const int ancho = std::max(1, int(T * 0.2f)); size_t m = size_t(en); for (int d = -ancho; d <= ancho; ++d) { const size_t q = size_t(int(en) + d); if (r[q] > r[m]) m = q; }
                if (r[m] < claro * 0.85f || r[m] < r[m - 1] || r[m] < r[m + 1]) break;
                T = cima(r, m) / float(n);
            }
            return {float(69 + 12 * std::log2(fs / double(T) / 440)), nivel * claro * claro};
        }
    }
    // Láminas, campanas y placas no repiten una forma exacta: su nota es la frecuencia que más suena.
    const size_t N = p.b.size(), desde = size_t(30 / fs * double(N)) + 1; auto& b = p.b; double suma = 0; size_t m = desde;
    for (size_t i = 0; i < N; ++i) b[i] = i < W ? x[i] * float(0.5 - 0.5 * std::cos(2 * kPi * (double(i) + 0.5) / double(W))) : 0.f;
    p.f(b); for (size_t i = desde; i + 2 < N / 2; ++i) { const float e = std::norm(b[i]); suma += double(e); if (e > std::norm(b[m])) m = i; }
    const size_t junto = 2 * N / W + 1; double cerca = 0; for (size_t i = m > junto ? m - junto : 0; i <= std::min(N / 2, m + junto); ++i) cerca += double(std::norm(b[i]));
    if (suma < 1e-9 || cerca < suma * 0.35 || m < 2) return {0, 0};
    const auto l = [&](size_t i) { return std::log(double(std::norm(b[i])) + 1e-20); }; const double u = l(m - 1), v = l(m), w = l(m + 1), d = u - 2 * v + w, q = std::fabs(d) > 1e-9 ? std::clamp(0.5 * (u - w) / d, -0.5, 0.5) : 0.0;
    return {float(69 + 12 * std::log2((double(m) + q) * fs / double(N) / 440)), nivel * float(cerca / suma) * 0.6f};
}
}  // namespace

float notaDe(const Audio& a, size_t desde, size_t hasta) {
    if (!a) return -1;
    Tramo t = acotar(*a, desde, hasta); if (t.hasta - t.desde < 256) return -1;
    const size_t salto = std::max<size_t>(1, size_t(a->fs / 22050 + 0.5)); const double fs = a->fs / double(salto);
    { const Tramo s = sinSilencio(a); t.desde = std::max(t.desde, std::min(s.desde, t.hasta)); if (s.hasta > t.desde) t.hasta = std::min(t.hasta, s.hasta); }
    const size_t largo = t.hasta - t.desde; if (largo < 256) return -1;
    t.hasta = std::min(t.hasta, t.desde + size_t(a->fs * 2.7));
    std::vector<float> x = mono(*a, t, salto); if (x.size() < 64) return -1;
    { double m = 0; for (float v : x) m += double(v); m /= double(x.size()); for (float& v : x) v -= float(m); }
    // Primero con calma, desde poco después del golpe. Si no se decide, de cerca: un sonido agudo y
    // seco se apaga antes de que termine una ventana larga.
    for (const size_t ventana : {size_t(8192), size_t(2048)}) {
        const size_t W = std::min(ventana, x.size()), ini = std::min(size_t(fs * (ventana > 4096 ? 0.06 : 0.012)), (x.size() - W) / 2 + std::min<size_t>(x.size() / 6, x.size() - W)), paso = std::max<size_t>(1, W / 3);
        Parecido p(W); std::vector<Voto> votos; float total = 0;
        for (size_t i = ini; i + W <= x.size() && int(votos.size()) < (ventana > 4096 ? 24 : 8); i += paso) {
            double e = 0; for (size_t k = 0; k < W; ++k) e += double(x[i + k]) * double(x[i + k]);
            const float nivel = float(std::sqrt(e / double(W))); if (nivel < 1e-4f) continue;
            total += nivel; const Voto v = opinar(p, &x[i], W, fs, nivel); if (v.peso > 0) votos.push_back(v);
        }
        if (votos.empty()) continue;
        std::sort(votos.begin(), votos.end(), [](const Voto& u, const Voto& v) { return u.nota < v.nota; });
        float suma = 0; for (const auto& v : votos) suma += v.peso;
        float q = 0, media = votos[0].nota; for (const auto& v : votos) { q += v.peso; if (q >= suma / 2) { media = v.nota; break; } }
        float cerca = 0, s = 0; for (const auto& v : votos) if (std::fabs(v.nota - media) < 0.6f) { cerca += v.peso; s += v.nota * v.peso; }
        // Solo hay nota si la mayor parte de lo que suena está de acuerdo.
        if (cerca > suma * 0.6f && cerca > total * 0.2f && s / cerca > 10 && s / cerca < 128) return s / cerca;
    }
    return -1;
}

std::vector<size_t> golpesDe(const Audio& a, float sensibilidad, size_t desde, size_t hasta) {
    std::vector<size_t> g; if (!a) return g;
    const Tramo t = acotar(*a, desde, hasta); const auto x = mono(*a, t, 1); if (x.size() < 2048) return g;
    const size_t N = potencia(size_t(a->fs * 0.02)), paso = N / 4; const Fourier f(N);
    std::vector<float> v(N); for (size_t i = 0; i < N; ++i) v[i] = float(0.5 - 0.5 * std::cos(2 * kPi * (double(i) + 0.5) / double(N)));
    const float pico = std::max(1e-3f, picoDe(a, t.desde, t.hasta)), escala = 200.f / (pico * float(N));
    // Cuánto crece cada zona del espectro de un momento al siguiente. Cuentan las dos que más crecen:
    // un bombo se nota solo en los graves y un platillo solo en los agudos.
    std::vector<int> zona(N / 2); for (size_t k = 1; k < N / 2; ++k) zona[k] = std::clamp(int(std::log2(double(k) * a->fs / double(N) / 100)), 0, 7);
    std::vector<float> nov, antes(N / 2, 0.f), antes2(N / 2, 0.f); std::vector<Cx> b(N);
    for (size_t i = 0; i < x.size(); i += paso) {
        for (size_t k = 0; k < N; ++k) { const size_t j = i + k; b[k] = j >= N / 2 && j - N / 2 < x.size() ? x[j - N / 2] * v[k] : 0.f; }
        f(b); std::array<float, 8> s{}, c{}; for (size_t k = 1; k < N / 2; ++k) { const float m = std::log1p(std::abs(b[k]) * escala); const auto q = size_t(zona[k]); s[q] += std::max(0.f, m - std::max(antes[k], antes2[k])); c[q] += 1; antes2[k] = antes[k]; antes[k] = m; }
        for (size_t q = 0; q < 8; ++q) s[q] /= std::max(1.f, c[q]);
        std::partial_sort(s.begin(), s.begin() + 2, s.end(), [](float u, float w) { return u > w; }); nov.push_back((s[0] + s[1]) * 0.5f);
    }
    const float calma = 1 - std::clamp(sensibilidad, 0.f, 1.f), exige = 0.1f + calma * calma * 0.9f; const int cerca = std::max(1, int(a->fs * 0.05 / double(paso))), lejos = cerca * 4;
    long ultimo = -100000;
    for (int i = 0; i < int(nov.size()); ++i) {
        float media = 0; int n = 0; bool alto = true;
        for (int k = -lejos; k <= lejos; ++k) { const int j = i + k; if (j < 0 || j >= int(nov.size())) continue; media += nov[size_t(j)]; ++n; if (std::abs(k) <= cerca && k && (nov[size_t(j)] > nov[size_t(i)] || (nov[size_t(j)] == nov[size_t(i)] && k < 0))) alto = false; }
        if (!alto || nov[size_t(i)] < media / float(n) * 1.5f + exige) continue;
        // El golpe exacto: donde la energía empieza a subir, un poco antes del punto hallado.
        const long centro = long(i) * long(paso), w = std::max(16L, long(a->fs * 0.0015)); const auto e = [&](long p) { double s = 0; for (long k = std::max(0L, p); k < std::min(long(x.size()), p + w); ++k) s += double(x[size_t(k)]) * double(x[size_t(k)]); return s; };
        long mejor = std::max(0L, centro - long(N / 2)); double salto = -1; for (long p = mejor; p < std::min(long(x.size()), centro + long(N / 2)); p += w / 4) { const double d = std::sqrt(e(p)) - std::sqrt(e(p - w)); if (d > salto) { salto = d; mejor = p; } }
        double base = e(mejor) * 0.02; long p = mejor; while (p > std::max(0L, mejor - w * 6) && e(p - w / 4) > base && e(p - w / 4) <= e(p)) p -= w / 4;
        // Un corte brusco también ensucia el espectro, pero después de él hay menos sonido y no más.
        double tras = 0, previo = 0; for (long k = 0; k < w * 8; ++k) { const long u = p + w + k, v2 = p - 1 - k; if (u < long(x.size())) tras += double(x[size_t(u)]) * double(x[size_t(u)]); if (v2 >= 0) previo += double(x[size_t(v2)]) * double(x[size_t(v2)]); }
        if (p - ultimo < long(a->fs * 0.03) || tras < previo * 0.5) continue;
        ultimo = p; g.push_back(t.desde + size_t(p));
    }
    return g;
}

Vuelta buscarBucle(const Audio& a, size_t desde, size_t hasta) {
    Vuelta mejor; if (!a) return mejor;
    const Tramo t = acotar(*a, desde, hasta); const double fs = a->fs; const size_t n = t.hasta - t.desde; if (n < size_t(fs * 0.08)) return mejor;
    const auto x = mono(*a, t, 1);
    // Volumen cada cinco milésimas, para saltar el ataque y el final que se apaga.
    const size_t c = std::max<size_t>(16, size_t(fs * 0.005)); std::vector<float> nivel(n / c); float tope = 0;
    for (size_t i = 0; i < nivel.size(); ++i) { double s = 0; for (size_t k = i * c; k < (i + 1) * c; ++k) s += double(x[k]) * double(x[k]); nivel[i] = float(std::sqrt(s / double(c))); }
    for (size_t i = 1; i + 1 < nivel.size(); ++i) { nivel[i] = std::max({nivel[i - 1] * 0.7f, nivel[i], nivel[i + 1] * 0.7f}); tope = std::max(tope, nivel[i]); }
    if (tope < 1e-4f) return mejor;
    size_t i0 = 0, i1 = nivel.size(); while (i0 < i1 && nivel[i0] < tope * 0.7f) ++i0;
    { std::vector<float> o(nivel.begin() + long(i0), nivel.end()); std::nth_element(o.begin(), o.begin() + long(o.size() / 2), o.end()); const float media = o[o.size() / 2]; while (i1 > i0 && nivel[i1 - 1] < media * 0.6f) --i1; }
    size_t A = std::min(n, i0 * c + std::min(size_t(fs * 0.12), (i1 - i0) * c / 5)), B = i1 * c; if (B < A + size_t(fs * 0.05)) return mejor;
    // La ventana con que se comparan las dos puntas, y el bucle más corto que vale la pena.
    const size_t w = std::min(size_t(fs * 0.04), (B - A) / 6), corto = std::max(w * 2, std::min(size_t(fs * 0.4), (B - A) / 3));
    const size_t N = potencia(B - A + 2 * w); const Fourier f(N); std::vector<Cx> S(N); for (size_t i = A > w ? A - w : 0; i < B; ++i) S[i - (A > w ? A - w : 0)] = x[i];
    const size_t base = A > w ? A - w : 0, largo = B - base; f(S);
    std::vector<double> suma(largo + 1, 0.0); for (size_t i = 0; i < largo; ++i) suma[i + 1] = suma[i] + double(x[base + i]) * double(x[base + i]);
    struct Candidato { size_t a, b; double igual; }; std::vector<Candidato> lista;
    const int intentos = 24; constexpr int kZonas = 4; std::vector<Cx> q(N);
    for (int k = 0; k < intentos; ++k) {
        // Se prueban finales repartidos en el último tercio, cada uno en un cruce por cero hacia arriba.
        size_t b = B - w - size_t(double(B - A) * 0.33 * k / intentos); while (b > A + corto + w && !(x[b - 1] < 0 && x[b] >= 0)) --b;
        if (b < A + corto + w || b + w > x.size()) continue;
        std::fill(q.begin(), q.end(), Cx()); double e = 0; for (size_t i = 0; i < 2 * w; ++i) { const float v = x[b - w + i]; q[i] = v; e += double(v) * double(v); }
        if (e < 1e-9) continue;
        f(q); for (size_t i = 0; i < N; ++i) q[i] = std::conj(S[i] * std::conj(q[i])); f(q);  // correlación contra todo lo anterior
        // Queda el mejor principio de cada cuarto, para que después haya de dónde elegir.
        std::array<double, kZonas> puntaje; puntaje.fill(-1); std::array<Candidato, kZonas> suyo{};
        for (size_t p = 0; p + 2 * w <= largo; ++p) {
            const size_t inicio = base + p + w; if (inicio < A || inicio + corto > b) continue;
            const size_t z = std::min<size_t>(kZonas - 1, (inicio - A) * kZonas / (b - corto - A + 1));
            const double r = double(q[p].real()) / double(N), ee = suma[p + 2 * w] - suma[p]; if (ee < e * 0.25 || ee > e * 4) continue;
            const double igual = r / std::sqrt(e * ee), cambio = std::fabs(std::log(ee / e)), y = igual - 0.05 * cambio + 0.02 * std::min(1.0, double(b - inicio) / (fs * 1.5));
            if (y > puntaje[z]) { puntaje[z] = y; suyo[z] = {inicio, b, igual}; }
        }
        for (size_t z = 0; z < kZonas; ++z) if (puntaje[z] > -1) lista.push_back(suyo[z]);
    }
    // Un cruce largo disimula también los armónicos débiles, que rara vez calzan aunque lo demás sí.
    // Pero con vibrato las dos puntas pueden calzar en la unión y anularse un poco antes: por eso se
    // hace cada cruce de prueba y se mira que el volumen no se hunda ni salte por el camino.
    double costo = 1e9; const size_t v = std::max<size_t>(16, size_t(fs * 0.008));
    for (const Candidato& c : lista) for (const double seg : {0.25, 0.16, 0.1, 0.06, 0.03}) {
        const size_t k = size_t(std::min({seg * fs, double(c.a) * 0.9, double(c.b - c.a) * 0.5})); if (k < 32) continue;
        const float *u = &x[c.b - k], *w2 = &x[c.a - k];
        double ab = 0, aa = 1e-9, bb = 1e-9; for (size_t i = 0; i < k; ++i) { ab += double(u[i]) * double(w2[i]); aa += double(u[i]) * double(u[i]); bb += double(w2[i]) * double(w2[i]); }
        const float igual = float(std::clamp(ab / std::sqrt(aa * bb), 0.0, 1.0)); double peor = 0;
        for (size_t i0b = 0; i0b < k; i0b += v) {
            double e = 1e-12, debe = 1e-12;
            for (size_t i = i0b; i < std::min(k, i0b + v); ++i) { const float g = float(i + 1) / float(k + 1), m = (u[i] * (1 - g) + w2[i] * g) * nivelar(g, igual); e += double(m) * double(m); debe += double(u[i]) * double(u[i]) * double(1 - g) + double(w2[i]) * double(w2[i]) * double(g); }
            peor = std::max(peor, std::fabs(10 * std::log10(e / debe)));
        }
        const double y = std::max(0.0, peor - 0.5) + 8 * (1 - c.igual) + 0.5 * std::log2(0.25 * fs / double(k)) - 0.4 * std::min(1.0, double(c.b - c.a) / (fs * 1.5));
        if (y < costo) { costo = y; mejor.a = t.desde + c.a; mejor.b = t.desde + c.b; mejor.parecido = float(c.igual); mejor.cruce = float(double(k) / fs); }
    }
    return mejor;
}

}  // namespace auroralab
