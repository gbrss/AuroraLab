// Lo que toda máquina sabe hacer, y utilidades compartidas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

#include "auroralab/Engine.h"
#include "Sobre.h"

namespace auroralab {

constexpr double kPi = 3.14159265358979323846;

// Lo que una máquina necesita además de sus perillas: fórmulas, muestras, conexiones.
// Se arma fuera del hilo de audio y se entrega ya listo.
struct Recurso {
    enum Clase { kFormulas, kZonas, kLetra, kVoz, kMontaje };
    const Clase clase;
    explicit Recurso(Clase c) : clase(c) {}
    virtual ~Recurso() = default;
};

class Maquina {
public:
    // Recibe un recurso y devuelve el que ya no usa, para borrarlo en otro hilo.
    virtual Recurso* recibir(Recurso* r) { return r; }
    virtual ~Maquina() = default;
    virtual void preparar(double fs) = 0;
    virtual void callar() = 0;
    virtual void param(int p, float v) = 0;
    virtual void flexion(float semitonos) = 0;
    virtual void on(int altura, float fuerza) = 0;
    // Justo antes de una nota del secuenciador: qué sílaba le toca (-1: la que siga) y cuánto dura.
    virtual void cantar(int, double) {}
    // Qué otra pista quiere escuchar (-1: ninguna), y lo que suena en ella: una muestra por cada "siguiente".
    // Se llama en cada tramo, también cuando la máquina está callada.
    virtual int escucha() const { return -1; }
    virtual void oir(const float*, int) {}
    // Cuántos pasos avanza la canción en cada muestra, y en cuál va, o -1 si está detenida. Se llama en cada tramo.
    virtual void ritmo(double, double) {}
    virtual void off(int altura) = 0;
    virtual void soltarTodo() = 0;
    virtual bool activa() const = 0;
    virtual void siguiente(float& l, float& r) = 0;
};

// Los saltos de una onda, dibujados con una sinc en ventana de ±8 muestras. Un salto
// recto suena a ruido digital en las notas agudas; así queda más de 60 dB por debajo.
struct TablasBorde {
    static constexpr int kAncho = 8, kFino = 128, kLargo = kAncho * kFino;
    std::array<float, size_t(kLargo + 2)> salto{}, quiebre{};
    TablasBorde() {
        const auto i0 = [](double x) { double s = 1, t = 1; for (int k = 1; k < 40; ++k) { t *= (x / (2 * k)) * (x / (2 * k)); s += t; } return s; };
        constexpr int n = kLargo * 8;  // integración fina de -8 a 8
        constexpr double paso = 2.0 * kAncho / n, fc = 0.42, beta = 7;
        std::vector<double> S(size_t(n + 1)), R(size_t(n + 1));
        double suma = 0, antes = 0;
        for (int i = 0; i <= n; ++i) {
            const double t = i * paso - kAncho, u = t / kAncho, x = 2 * kPi * fc * t;
            const double h = (std::fabs(x) < 1e-9 ? 1 : std::sin(x) / x) * i0(beta * std::sqrt(std::max(0.0, 1 - u * u)));
            if (i) suma += (h + antes) * 0.5;
            S[size_t(i)] = suma; antes = h;
        }
        for (auto& s : S) s /= suma;
        // El residuo es la curva menos el escalón; el quiebre es su integral, para las esquinas.
        double q = 0;
        for (int i = n; i >= n / 2; --i) { if (i < n) q += ((1 - S[size_t(i)]) + (1 - S[size_t(i + 1)])) * 0.5 * paso; R[size_t(i)] = q; }
        for (int k = 0; k <= kLargo; ++k) { const size_t i = size_t(n / 2 + k * 4); salto[size_t(k)] = float(S[i] - 1); quiebre[size_t(k)] = float(R[i]); }
    }
    static const TablasBorde& una() { static const TablasBorde t; return t; }
};

// Lo que hay que sumar a una onda cerca de un salto de altura uno (o de una esquina de
// pendiente uno) que ocurre cuando la fase pasa por cero. "d" es lo que avanza por muestra.
class Borde {
public:
    float salto(double f, double d) const {
        const double a = double(TablasBorde::kAncho) * d;
        float y = 0;
        if (f < a) y += suma(s_, f / d, 1 / d);
        if (1 - f < a) y -= suma(s_, (1 - f) / d, 1 / d);
        return y;
    }
    float quiebre(double f, double d) const {
        const double a = double(TablasBorde::kAncho) * d;
        float y = 0;
        if (f < a) y += suma(q_, f / d, 1 / d);
        if (1 - f < a) y += suma(q_, (1 - f) / d, 1 / d);
        return y;
    }
    // Ondas de amplitud uno, listas para usar.
    float sierra(double f, double d) const { return float(2.0 * f - 1.0) - 2 * salto(f, d); }
    float cuadrada(double f, double d) const { const double m = f < 0.5 ? f + 0.5 : f - 0.5; return (f < 0.5 ? 1.f : -1.f) + 2 * (salto(f, d) - salto(m, d)); }
    float triangulo(double f, double d) const { const double m = f < 0.5 ? f + 0.5 : f - 0.5; return float(4.0 * std::fabs(f - 0.5) - 1.0) - float(8 * d) * (quiebre(f, d) - quiebre(m, d)); }
private:
    static float suma(const float* t, double x, double periodo) {
        float y = 0;
        for (; x < double(TablasBorde::kAncho); x += periodo) { const float p = float(x) * float(TablasBorde::kFino); const int k = int(p); y += t[k] + (t[k + 1] - t[k]) * (p - float(k)); }
        return y;
    }
    const float* s_ = TablasBorde::una().salto.data();
    const float* q_ = TablasBorde::una().quiebre.data();
};

struct Azar {
    uint32_t x = 0x9E3779B9u;
    float operator()() { x ^= x << 13; x ^= x >> 17; x ^= x << 5; return float(int32_t(x)) * 4.6566e-10f; }
};
// Más muestras por segundo reparten el ruido en más frecuencias: esto lo compensa, para que
// suene igual a cualquier frecuencia de muestreo.
inline float escalaRuido(double fs) { return float(std::sqrt(fs / 48000)); }

// Filtro de estado variable con topología conservada.
struct Svf {
    float g = 0.1f, k = 1, a1 = 1, s1 = 0, s2 = 0, bp = 0, lp = 0, hp = 0;
    void poner(double fc, float res, double fs) {
        g = float(std::tan(kPi * std::clamp(fc, 10.0, fs * 0.45) / fs));
        k = res; a1 = 1.f / (1.f + g * (g + k));
    }
    void paso(float x) {
        hp = (x - (g + k) * s1 - s2) * a1;
        const float v1 = g * hp; bp = v1 + s1; s1 = bp + v1;
        const float v2 = g * bp; lp = v2 + s2; s2 = lp + v2;
    }
    void limpiar() { s1 = s2 = bp = lp = hp = 0; }
};

// Seno por tabla, compartido. La fase va en vueltas.
inline const std::array<float, 2049>& tablaSeno() {
    static const std::array<float, 2049> t = [] { std::array<float, 2049> a{}; for (size_t i = 0; i < a.size(); ++i) a[i] = float(std::sin(2 * kPi * double(i) / 2048)); return a; }();
    return t;
}
struct Seno {
    const float* t = tablaSeno().data();
    float operator()(float f) const { f -= std::floor(f); const float x = f * 2048.f; const int k = int(x) & 2047; const float q = x - std::floor(x); return t[k] + (t[k + 1] - t[k]) * q; }
};

inline double hercios(double altura) { return 440 * std::pow(2.0, (altura - 69) / 12); }
// Coeficiente de un suavizado que recorre dos tercios del camino en esos segundos.
inline float coeficiente(double seg, double fs) { return 1.f - float(std::exp(-1.0 / (seg * fs))); }

struct Envolvente {  // ataque, caída, sostén y soltar, con curvas exponenciales
    float v = 0; bool subiendo = false;
    void partir() { subiendo = true; }
    // Devuelve false cuando ya no suena.
    bool paso(bool puerta, float ataque, float caida, float sosten, float soltar) {
        if (!puerta) { v -= v * soltar; return v > 1e-4f; }
        if (subiendo) { v += ataque * (1.25f - v); if (v >= 1) { v = 1; subiendo = false; } } else v += (sosten - v) * caida;
        return true;
    }
};

// "fuerza" es la que pidió la nota y "toque" la que suena, que llega sin saltar. "corte" baja
// de uno a cero cuando otra nota le quita el lugar.
struct VozBase { bool viva = false, puerta = false, muere = false; int altura = 60, turno = 0; float fuerza = 0, toque = 0, corte = 1; };

// Reparto de voces para las máquinas de varias notas. Cada una define qué pasa al partir
// una voz. Sin voces libres sale la más antigua, y antes una que ya se soltó: se apaga en
// dos milisegundos mientras la nueva parte en una de relevo, para que no se oiga un clic.
template <typename Voz, int N>
class Polifonica : public Maquina {
public:
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { for (auto& v : voces_) v.puerta = false; }
    void off(int altura) override { for (auto& v : voces_) if (v.viva && !v.muere && v.altura == altura) v.puerta = false; }
    bool activa() const override { for (const auto& v : voces_) if (v.viva) return true; return false; }
    void on(int altura, float fuerza) override {
        if (!activa()) despertar();
        Voz* e = nullptr;
        for (auto& v : voces_) if (v.viva && !v.muere && v.altura == altura) { e = &v; break; }
        const bool nueva = !e;
        if (nueva) {
            int n = 0; Voz* sale = nullptr;
            for (auto& v : voces_) if (v.viva && !v.muere) { ++n; if (!sale || (sale->puerta && !v.puerta) || (sale->puerta == v.puerta && v.turno < sale->turno)) sale = &v; }
            if (n >= N) sale->muere = true;
            for (auto& v : voces_) if (!v.viva) { e = &v; break; }
            // Muchas a la vez: se toma la que está más cerca de apagarse.
            if (!e) for (auto& v : voces_) if (v.muere && (!e || v.corte < e->corte)) e = &v;
            e->corte = 1; e->muere = false; e->viva = true;
        }
        e->puerta = true; e->altura = altura; e->fuerza = fuerza; e->turno = ++turno_;
        iniciar(*e, nueva);
        if (nueva) e->toque = e->fuerza;
    }
protected:
    virtual void despertar() = 0;
    // Deja la voz lista. Puede cambiar "fuerza" para darle su propia respuesta.
    virtual void iniciar(Voz& v, bool nueva) = 0;
    void preparado(double fs) { apaga_ = float(1 / (0.002 * fs)); llega_ = coeficiente(0.0015, fs); }
    void callarVoces() { for (auto& v : voces_) v = {}; flexion_ = 0; }
    // Lo que avanza en cada muestra. Devuelve false si la voz ya cedió su lugar.
    bool avanza(Voz& v) {
        v.toque += (v.fuerza - v.toque) * llega_;
        if (v.muere) { v.corte -= apaga_; if (v.corte <= 0) { v.viva = v.muere = v.puerta = false; return false; } }
        return true;
    }
    std::array<Voz, size_t(N + 4)> voces_{};
    int turno_ = 0;
    float flexion_ = 0;
private:
    float apaga_ = 0.01f, llega_ = 0.01f;
};

// Una ganancia que cambia muestra a muestra: por bloques, subir el volumen sonaría a escalera.
struct Ganancia {
    float v = 0, meta = 0, k = 0.01f;
    void preparar(double fs) { k = coeficiente(0.004, fs); }
    void saltar() { v = meta; }
    float paso() { v += (meta - v) * k; return v; }
};

// Perillas que llegan a su valor de a poco, sin escalones.
template <typename P>
struct Perillas {
    std::array<float, size_t(P::Total)> meta{}, v{};
    void poner(int p, float x) { if (p >= 0 && p < int(meta.size())) meta[size_t(p)] = x; }
    void saltar() { v = meta; }
    void acercar(float k) { for (size_t i = 0; i < v.size(); ++i) v[i] += (meta[i] - v[i]) * k; }
    float operator[](P p) const { return v[size_t(p)]; }
    float operator[](int p) const { return v[size_t(p)]; }
    int paso(P p, int pasos) const { return std::clamp(int(meta[size_t(p)] * float(pasos - 1) + 0.5f), 0, pasos - 1); }
};

}  // namespace auroralab
