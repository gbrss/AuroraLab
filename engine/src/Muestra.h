// Grabaciones: cómo se guardan en memoria, cómo se preparan sus recortes y bucles, y cómo se
// leen a cualquier velocidad sin perder calidad.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <atomic>
#include <memory>

#include "Maquina.h"

namespace auroralab {

// Audio ya decodificado, de solo lectura, que pueden compartir muchas teclas y máquinas. Se
// guarda en 16 bits: ocupa la mitad y su ruido queda bajo lo audible.
class Grabacion {
public:
    static constexpr int kBorde = 16;  // silencio a cada lado, para leer sin preguntar por el final
    // Copias a la mitad de velocidad, una bajo otra: se usan al tocar mucho más agudo.
    struct Nivel {
        std::array<std::vector<int16_t>, 2> d;  // el segundo queda vacío si es mono
        const int16_t* canal(int c) const { return d[size_t(c && !d[1].empty())].data() + kBorde; }
    };
    // Muestras intercaladas, de -1 a 1.
    static std::shared_ptr<const Grabacion> crear(const float* x, size_t cuadros, int canales, double fs, int niveles = 1) {
        if (!x || !cuadros || canales < 1 || !(fs >= 1000)) return nullptr;
        std::vector<float> a(cuadros), b;
        if (canales > 1) b.resize(cuadros);
        for (size_t i = 0; i < cuadros; ++i) { a[i] = x[i * size_t(canales)]; if (canales > 1) b[i] = x[i * size_t(canales) + 1]; }
        return crear(std::move(a), std::move(b), fs, niveles);
    }
    // De a trozos. Se detiene al llegar al máximo.
    static std::shared_ptr<const Grabacion> crear(const Fuente& leer, int canales, double fs, size_t maximo) {
        if (canales < 1 || !(fs >= 1000)) return nullptr;
        constexpr size_t kTrozo = 4096; std::vector<float> x(kTrozo * size_t(canales)); Nivel v; const int c = std::min(canales, 2);
        for (int k = 0; k < c; ++k) v.d[size_t(k)].assign(size_t(kBorde), 0);
        size_t n = 0; while (n < maximo) {
            const size_t m = std::min(leer(x.data(), std::min(kTrozo, maximo - n)), kTrozo); if (!m) break;
            for (int k = 0; k < c; ++k) { auto& d = v.d[size_t(k)]; for (size_t i = 0; i < m; ++i) d.push_back(redondo(x[i * size_t(canales) + size_t(k)])); }
            n += m;
        }
        if (!n) return nullptr;
        for (int k = 0; k < c; ++k) { v.d[size_t(k)].insert(v.d[size_t(k)].end(), size_t(kBorde), 0); v.d[size_t(k)].shrink_to_fit(); }
        auto g = std::make_shared<Grabacion>(); g->numero = ++cuenta(); g->fs = fs; g->cuadros = n; g->estereo = c > 1; g->niveles.push_back(std::move(v));
        return g;
    }
    static std::shared_ptr<const Grabacion> crear(std::vector<float> a, std::vector<float> b, double fs, int niveles) {
        auto g = std::make_shared<Grabacion>();
        g->numero = ++cuenta(); g->fs = fs; g->cuadros = a.size(); g->estereo = !b.empty();
        for (int n = 0; n < std::max(1, niveles); ++n) {
            if (n) { a = mitad(a); if (!b.empty()) b = mitad(b); if (a.size() < 64) break; }
            Nivel v; v.d[0] = guardar(a); if (!b.empty()) v.d[1] = guardar(b); g->niveles.push_back(std::move(v));
        }
        return g;
    }
    float leer(int canal, size_t i) const { return i < cuadros ? float(niveles[0].canal(canal)[i]) * kEscala : 0.f; }
    static constexpr float kEscala = 1 / 32767.f;

    uint64_t numero = 0;  // distinto en cada una, para reconocerla sin retenerla
    double fs = 44100;
    size_t cuadros = 0;
    bool estereo = false;
    std::vector<Nivel> niveles;

private:
    static std::atomic<uint64_t>& cuenta() { static std::atomic<uint64_t> n{0}; return n; }
    static int16_t redondo(float x) { return int16_t(std::lrint(std::clamp(std::isfinite(x) ? x : 0.f, -1.f, 1.f) * 32767.f)); }
    static std::vector<int16_t> guardar(const std::vector<float>& x) {
        std::vector<int16_t> r(x.size() + size_t(2 * kBorde), 0);
        for (size_t i = 0; i < x.size(); ++i) r[i + size_t(kBorde)] = redondo(x[i]);
        return r;
    }
    static std::vector<float> mitad(const std::vector<float>& x) {
        constexpr int K = 24; std::array<double, K> h; double s = 0;
        for (int i = 0; i < K; ++i) { const double t = i + 0.5, u = t / K; h[size_t(i)] = std::sin(kPi * t) / (kPi * t) * (0.5 + 0.5 * std::cos(kPi * u)); s += h[size_t(i)]; }
        std::vector<float> r(x.size() / 2); const auto en = [&](long i) { return i < 0 || i >= long(x.size()) ? 0.0 : double(x[size_t(i)]); };
        for (size_t i = 0; i < r.size(); ++i) { const long c = long(i) * 2; double y = 0.5 * en(c); for (int k = 0; k < K; ++k) y += 0.25 * h[size_t(k)] / s * (en(c - 2 * k - 1) + en(c + 2 * k + 1)); r[i] = float(y); }
        return r;
    }
};

// Filtros para leer entre muestras: una sinc de dieciséis puntos por cada fracción. Hay cinco
// juegos, con el corte cada vez más bajo, para cuando la lectura va más rápido que el original.
struct TablasLectura {
    static constexpr int kPuntos = 16, kFases = 256, kCortes = 5;
    alignas(16) std::array<std::array<std::array<float, kPuntos>, size_t(kFases + 1)>, kCortes> t{};
    TablasLectura() {
        const auto i0 = [](double x) { double s = 1, q = 1; for (int k = 1; k < 30; ++k) { q *= (x / (2 * k)) * (x / (2 * k)); s += q; } return s; };
        for (int c = 0; c < kCortes; ++c) {
            const double fc = 0.94 * std::pow(2.0, -c / 4.0);
            for (int f = 0; f <= kFases; ++f) {
                double s = 0; std::array<double, kPuntos> h;
                for (int i = 0; i < kPuntos; ++i) {
                    const double x = i - (kPuntos / 2 - 1) - double(f) / kFases, u = x / (kPuntos / 2), y = kPi * fc * x;
                    h[size_t(i)] = std::fabs(u) >= 1 ? 0 : (std::fabs(y) < 1e-9 ? 1 : std::sin(y) / y) * i0(6.5 * std::sqrt(1 - u * u)); s += h[size_t(i)];
                }
                for (int i = 0; i < kPuntos; ++i) t[size_t(c)][size_t(f)][size_t(i)] = float(h[size_t(i)] / s);
            }
        }
    }
    static const TablasLectura& una() { static const TablasLectura x; return x; }
};

// Un trozo de grabación listo para sonar: recortado, con su bucle cerrado y a la velocidad justa.
struct Trozo {
    std::shared_ptr<const Grabacion> g;
    double inicio = 0, fin = 0;       // en muestras del original
    double bucleA = 0, bucleB = 0;    // con bucleB en cero no hay bucle
    double porTecla(int altura, double raiz, double fs) const { return std::pow(2.0, (altura - raiz) / 12) * g->fs / fs; }
};

class Lector {
public:
    // Elige qué copia y qué filtro corresponden a esta velocidad.
    void velocidad(const Grabacion& g, double paso) {
        nivel_ = 0; double r = paso;
        while (r >= 2 && nivel_ + 1 < int(g.niveles.size())) { r *= 0.5; ++nivel_; }
        escala_ = std::ldexp(1.0, -nivel_);
        corte_ = r <= 1.02 ? 0 : std::min(TablasLectura::kCortes - 1, int(std::ceil(std::log2(r) * 4 - 0.02)));
    }
    // Lo que suena en esa posición. Quien llama cuida que esté dentro de la grabación.
    void leer(const Grabacion& g, double pos, float& l, float& r) const {
        const auto& n = g.niveles[size_t(nivel_)];
        const double p = pos * escala_; const long k = long(p); const float x = float(p - double(k)) * float(TablasLectura::kFases);
        // Muy cerca del punto siguiente, la fracción puede redondearse a uno: ahí se usa la última fila entera.
        const int f = std::min(int(x), TablasLectura::kFases - 1); const float q = x - float(f);
        const float* a = t_->t[size_t(corte_)][size_t(f)].data(); const float* b = t_->t[size_t(corte_)][size_t(f + 1)].data();
        alignas(16) float h[TablasLectura::kPuntos];
        for (int i = 0; i < TablasLectura::kPuntos; ++i) h[i] = a[i] + (b[i] - a[i]) * q;
        l = sumar(n.canal(0) + k - (TablasLectura::kPuntos / 2 - 1), h);
        r = g.estereo ? sumar(n.canal(1) + k - (TablasLectura::kPuntos / 2 - 1), h) : l;
    }

private:
    static float sumar(const int16_t* d, const float* h) { float s = 0; for (int i = 0; i < TablasLectura::kPuntos; ++i) s += float(d[i]) * h[i]; return s * Grabacion::kEscala; }
    const TablasLectura* t_ = &TablasLectura::una();
    double escala_ = 1;
    int nivel_ = 0, corte_ = 0;
};

// Lo que define un trozo: con la misma receta se obtiene lo mismo y no hace falta rehacerlo. No
// guarda la grabación original, para que la app pueda soltarla cuando ya está todo listo.
struct Receta {
    uint64_t numero = 0;
    size_t ini = 0, fin = 0, a = 0, b = 0, cruce = 0;  // en cuadros del original
    int bucle = 0, niveles = 1;
    bool alReves = false;
    bool operator==(const Receta& o) const { return numero == o.numero && ini == o.ini && fin == o.fin && a == o.a && b == o.b && cruce == o.cruce && bucle == o.bucle && niveles == o.niveles && alReves == o.alReves; }
};
struct Preparada { Receta r; Trozo t; };

// "agudo" son los semitonos sobre la raíz de la tecla más alta que la usa.
inline Receta receta(const Zona& z, double agudo, double fsSalida) {
    Receta c; if (!z.grabacion || !z.grabacion->cuadros) return c;
    const Grabacion& g = *z.grabacion; c.numero = g.numero; const int64_t n = int64_t(g.cuadros);
    const int64_t ini = std::clamp<int64_t>(z.inicio, 0, n - 1), fin = z.fin > 0 ? std::clamp<int64_t>(z.fin, ini + 1, n) : n;
    const int64_t a = std::clamp<int64_t>(z.bucleA, ini, fin), b = z.bucleB > 0 ? std::clamp<int64_t>(z.bucleB, a, fin) : fin;
    c.ini = size_t(ini); c.fin = size_t(fin); c.alReves = z.alReves;
    if (z.bucle != 0 && b - a >= 16) {
        c.bucle = z.bucle == 2 ? 2 : 1; c.a = size_t(a); c.b = size_t(b);
        if (c.bucle == 1 && z.cruce > 0) c.cruce = size_t(std::min(double(z.cruce), 30.0) * g.fs);
    }
    // Cuántas copias a media velocidad hacen falta para no perder calidad en esa tecla. Dos
    // semitonos más dejan espacio a la flexión y al vaivén.
    const double r = std::pow(2.0, (agudo + 2) / 12) * g.fs / fsSalida;
    c.niveles = 1 + std::clamp(int(std::floor(std::log2(std::max(1.0, r)) + 0.3)), 0, 6);
    return c;
}

// Cuánto subir la mezcla en un punto del cruce (q va de 0 a 1). Si las dos puntas se parecen basta
// sumarlas; si no, hay que compensar el hueco que dejarían.
inline float nivelar(float q, float igual) { return 1 / std::sqrt((1 - q) * (1 - q) + q * q + 2 * q * (1 - q) * igual); }

// Prepara un trozo: recorta, da vuelta, y hornea el cruce del bucle para que no se note la unión.
inline Trozo preparar(const Receta& c, const std::shared_ptr<const Grabacion>& g) {
    Trozo t; if (!c.numero) return t;
    const Grabacion& o = *g;
    if (!c.alReves && !c.bucle && c.ini == 0 && c.fin == o.cuadros && c.niveles <= int(o.niveles.size())) { t.g = g; t.fin = double(o.cuadros); return t; }
    const size_t largo = c.fin - c.ini;
    std::array<std::vector<float>, 2> x;
    for (int k = 0; k < (o.estereo ? 2 : 1); ++k) { auto& d = x[size_t(k)]; d.resize(largo); for (size_t i = 0; i < largo; ++i) d[i] = o.leer(k, c.ini + (c.alReves ? largo - 1 - i : i)); }
    // Un recorte en medio del sonido partiría y terminaría con un golpe.
    const bool corta = c.ini > 0 || c.alReves, termina = c.fin < o.cuadros || c.alReves;
    if (corta) for (auto& d : x) for (size_t i = 0; i < std::min<size_t>(48, d.size() / 4); ++i) d[i] *= float(i) / 48.f;
    if (c.bucle) {
        size_t A = c.a - c.ini, B = c.b - c.ini; if (c.alReves) { const size_t q = largo - B; B = largo - A; A = q; }
        const size_t k = c.bucle == 1 ? std::min({c.cruce, A, (B - A) * 9 / 10}) : 0;
        // Se mide con los dos lados juntos, para que ninguno cambie de volumen por su cuenta.
        double ab = 0, aa = 1e-9, bb = 1e-9;
        if (k) for (const auto& d : x) if (!d.empty()) for (size_t i = 0; i < k; ++i) { const double u = double(d[B - k + i]), v = double(d[A - k + i]); ab += u * v; aa += u * u; bb += v * v; }
        const float igual = float(std::clamp(ab / std::sqrt(aa * bb), 0.0, 1.0));
        for (auto& d : x) {
            if (d.empty()) continue;
            d.resize(B);
            if (c.bucle == 2) { const size_t v = B - A; for (size_t i = 0; i < v; ++i) d.push_back(d[B - 1 - i]); }  // ida y vuelta
            // Al acercarse al final, entra de a poco lo que hay antes del principio.
            for (size_t i = 0; i < k; ++i) { const float q = float(i + 1) / float(k + 1); const size_t p = B - k + i; d[p] = (d[p] * (1 - q) + d[A - k + i] * q) * nivelar(q, igual); }
            // La vuelta queda escrita un poco más allá, para leer la unión de corrido.
            const size_t v = d.size() - A; for (size_t i = 0; i < size_t(64 << c.niveles); ++i) d.push_back(d[A + i % v]);
            t.bucleA = double(A); t.bucleB = double(A + v);
        }
        t.fin = t.bucleB;
    } else {
        if (termina) for (auto& d : x) for (size_t i = 0; i < std::min<size_t>(96, d.size() / 4); ++i) d[d.size() - 1 - i] *= float(i) / 96.f;
        t.fin = double(largo);
    }
    t.g = Grabacion::crear(std::move(x[0]), std::move(x[1]), o.fs, c.niveles);
    return t;
}

// Las grabaciones de una máquina, ya preparadas. El hilo de audio solo las lee.
struct ParZonas : Recurso {
    struct Una {
        Trozo t; uint64_t origen = 0;
        int desde = 0, hasta = 127, suave = 0, fuerte = 127, vuelta = 0, vueltas = 1, grupo = 0;
        double raiz = 60; float gl = 1, gr = 1, caida = 0;
        bool para(int altura, int fuerza, unsigned van) const { return t.g && altura >= desde && altura <= hasta && fuerza >= suave && fuerza <= fuerte && int(van % unsigned(vueltas)) == vuelta; }
    };
    ParZonas() : Recurso(kZonas) {}
    std::vector<Una> z;
    bool tiene(const Una* u) const { return u >= z.data() && u < z.data() + z.size(); }
};
inline int fuerzaMidi(float f) { return std::clamp(int(f * 127 + 0.5f), 1, 127); }

}  // namespace auroralab
