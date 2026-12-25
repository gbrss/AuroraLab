// Píxel: sonido de consola antigua a partir de dos fórmulas que escribe la persona.
// La variable t avanza 256 pasos por ciclo de la nota; a, b y c son perillas.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <string>

#include "Maquina.h"

namespace auroralab {

class Formula {
public:
    static constexpr size_t kMax = 96;
    enum class Op : uint8_t { Num, T, A, B, C, N, Mas, Menos, Por, Div, Resto, Y, O, X, Izq, Der, Menor, Mayor, Igual, No, Neg, Inv, Seno, Azar, Elegir };
    struct Ins { Op op; int32_t v; };

    // Devuelve false y deja la posición del error si no se entiende.
    bool compilar(const std::string& s, int* error = nullptr) {
        s_ = &s; i_ = 0; c_.clear(); fondo_ = maximo_ = 0; bien_ = true;
        elegir(); espacios();
        const bool ok = bien_ && i_ == s.size() && !c_.empty() && c_.size() <= kMax && maximo_ <= 24;
        if (!ok) { if (error) *error = int(i_); c_.assign(1, Ins{Op::T, 0}); }
        s_ = nullptr;
        return ok;
    }
    int32_t valor(uint32_t t, int32_t a, int32_t b, int32_t c, int32_t n) const {
        int32_t p[32]; int k = 0;
        for (const Ins& x : c_) {
            const auto doble = [&](auto f) { --k; p[k - 1] = int32_t(f(uint32_t(p[k - 1]), uint32_t(p[k]))); };
            switch (x.op) {
                case Op::Num: p[k++] = x.v; break;
                case Op::T: p[k++] = int32_t(t); break;
                case Op::A: p[k++] = a; break;
                case Op::B: p[k++] = b; break;
                case Op::C: p[k++] = c; break;
                case Op::N: p[k++] = n; break;
                case Op::Mas: doble([](uint32_t u, uint32_t v) { return u + v; }); break;
                case Op::Menos: doble([](uint32_t u, uint32_t v) { return u - v; }); break;
                case Op::Por: doble([](uint32_t u, uint32_t v) { return u * v; }); break;
                case Op::Div: doble([](uint32_t u, uint32_t v) { const int32_t d = int32_t(v), m = int32_t(u); return uint32_t(d == 0 ? 0 : d == -1 ? int32_t(0u - u) : m / d); }); break;
                case Op::Resto: doble([](uint32_t u, uint32_t v) { const int32_t d = int32_t(v), m = int32_t(u); return uint32_t(d == 0 || d == -1 ? 0 : m % d); }); break;
                case Op::Y: doble([](uint32_t u, uint32_t v) { return u & v; }); break;
                case Op::O: doble([](uint32_t u, uint32_t v) { return u | v; }); break;
                case Op::X: doble([](uint32_t u, uint32_t v) { return u ^ v; }); break;
                case Op::Izq: doble([](uint32_t u, uint32_t v) { return u << (v & 31); }); break;
                case Op::Der: doble([](uint32_t u, uint32_t v) { return u >> (v & 31); }); break;
                case Op::Menor: doble([](uint32_t u, uint32_t v) { return uint32_t(int32_t(u) < int32_t(v)); }); break;
                case Op::Mayor: doble([](uint32_t u, uint32_t v) { return uint32_t(int32_t(u) > int32_t(v)); }); break;
                case Op::Igual: doble([](uint32_t u, uint32_t v) { return uint32_t(u == v); }); break;
                case Op::No: p[k - 1] = !p[k - 1]; break;
                case Op::Neg: p[k - 1] = int32_t(0u - uint32_t(p[k - 1])); break;
                case Op::Inv: p[k - 1] = ~p[k - 1]; break;
                case Op::Seno: p[k - 1] = 128 + int32_t(127.f * tablaSeno()[size_t(uint32_t(p[k - 1]) & 255u) * 8]); break;
                case Op::Azar: { uint32_t h = uint32_t(p[k - 1]) * 2654435761u; h ^= h >> 15; h *= 2246822519u; h ^= h >> 13; p[k - 1] = int32_t(h & 255u); break; }
                case Op::Elegir: k -= 2; p[k - 1] = p[k - 1] ? p[k] : p[k + 1]; break;
            }
        }
        return p[0];
    }

private:
    void espacios() { while (i_ < s_->size() && (*s_)[i_] == ' ') ++i_; }
    bool sigue(const char* t) { espacios(); const std::string x(t); if (s_->compare(i_, x.size(), x) != 0) return false; i_ += x.size(); return true; }
    void emite(Op o, int32_t v, int cambia) { c_.push_back({o, v}); fondo_ += cambia; maximo_ = std::max(maximo_, fondo_); if (c_.size() > kMax) bien_ = false; }
    void elegir() {
        if (++anida_ > 40) bien_ = false;
        if (bien_) { binario(0); if (bien_ && sigue("?")) { elegir(); if (!sigue(":")) bien_ = false; else elegir(); emite(Op::Elegir, 0, -2); } }
        --anida_;
    }
    // De menor a mayor prioridad, como en C.
    void binario(int nivel) {
        static const struct { const char* t; Op op; int n; } ops[] = {{"|", Op::O, 0}, {"^", Op::X, 1}, {"&", Op::Y, 2}, {"==", Op::Igual, 3}, {"<<", Op::Izq, 5}, {">>", Op::Der, 5}, {"<", Op::Menor, 4}, {">", Op::Mayor, 4}, {"+", Op::Mas, 6}, {"-", Op::Menos, 6}, {"*", Op::Por, 7}, {"/", Op::Div, 7}, {"%", Op::Resto, 7}};
        if (nivel == 8) return unario();
        binario(nivel + 1);
        for (bool otra = true; otra && bien_;) {
            otra = false;
            for (const auto& o : ops) {
                if (o.n != nivel) continue;
                espacios();
                if (nivel == 4 && i_ + 1 < s_->size() && (*s_)[i_ + 1] == (*s_)[i_]) continue;  // es << o >>
                if (sigue(o.t)) { binario(nivel + 1); emite(o.op, 0, -1); otra = true; break; }
            }
        }
    }
    void unario() {
        if (++anida_ > 40) bien_ = false;
        if (!bien_) { --anida_; return; }
        espacios();
        if (sigue("-")) { unario(); emite(Op::Neg, 0, 0); }
        else if (sigue("~")) { unario(); emite(Op::Inv, 0, 0); }
        else if (sigue("!")) { unario(); emite(Op::No, 0, 0); }
        else if (sigue("(")) { elegir(); if (!sigue(")")) bien_ = false; }
        else if (sigue("sin(")) { elegir(); if (!sigue(")")) bien_ = false; emite(Op::Seno, 0, 0); }
        else if (sigue("rnd(")) { elegir(); if (!sigue(")")) bien_ = false; emite(Op::Azar, 0, 0); }
        else if (sigue("t")) emite(Op::T, 0, 1); else if (sigue("a")) emite(Op::A, 0, 1); else if (sigue("b")) emite(Op::B, 0, 1); else if (sigue("c")) emite(Op::C, 0, 1); else if (sigue("n")) emite(Op::N, 0, 1);
        else {
            if (i_ >= s_->size() || (*s_)[i_] < '0' || (*s_)[i_] > '9') bien_ = false;
            int64_t v = 0; while (i_ < s_->size() && (*s_)[i_] >= '0' && (*s_)[i_] <= '9') { v = std::min<int64_t>(v * 10 + ((*s_)[i_] - '0'), 2147483647); ++i_; }
            if (bien_) emite(Op::Num, int32_t(v), 1);
        }
        --anida_;
    }
    std::vector<Ins> c_{{Op::T, 0}};
    const std::string* s_ = nullptr;
    size_t i_ = 0;
    int fondo_ = 0, maximo_ = 0, anida_ = 0;
    bool bien_ = true;
};

struct ParFormulas : Recurso { ParFormulas() : Recurso(kFormulas) {} Formula una, otra; };

struct VozPixel : VozBase { double t = 0, d = 0, seg = 0; Envolvente env; float amp = 0, queda = 0, dc = 0; double muestra = 1; };

class SintePixel final : public Polifonica<VozPixel, 6> {
public:
    static constexpr int kControl = 32;
    SintePixel() { auto* f = new ParFormulas(); f->otra.compilar("t&128?255:0"); f_ = f; }
    ~SintePixel() override { delete f_; }
    Recurso* recibir(Recurso* r) override { if (r->clase != Recurso::kFormulas) return r; ParFormulas* v = f_; f_ = static_cast<ParFormulas*>(r); return v; }
    void preparar(double fs) override { fs_ = fs; gan_.preparar(fs); preparado(fs); callar(); }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; lp_ = 0; }
    void param(int p, float v) override { q_.poner(p, v); }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        float y = 0;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            if (!v.env.paso(v.puerta, ataque_, caida_, sosten_, soltar_)) { v.viva = v.muere = false; continue; }
            v.amp += (v.env.v * v.toque - v.amp) * 0.15f;
            v.muestra += ritmo_;
            if (v.muestra >= 1) {
                v.muestra -= std::floor(v.muestra);
                const uint32_t t = uint32_t(int64_t(v.t));
                float x = 0;
                if (g1_ > 0.001f) x += (float(f_->una.valor(t, a_, b_, c_, v.altura) & 255) / 127.5f - 1) * g1_;
                if (g2_ > 0.001f) x += (float(f_->otra.valor(t, a_, b_, c_, v.altura) & 255) / 127.5f - 1) * g2_;
                v.queda = std::round(x * niveles_) / niveles_;
            }
            v.t += v.d; if (v.t > 4e9) v.t -= 4e9;
            v.dc += (v.queda - v.dc) * 0.0012f;
            y += (v.queda - v.dc) * v.amp * v.corte;
        }
        lp_ += (y - lp_) * tapa_ + 1e-20f;
        l = r = lp_ * gan_.paso();
    }

private:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
    void iniciar(VozPixel& v, bool nueva) override {
        v.fuerza = 0.35f + 0.65f * v.fuerza; v.t = 0; v.seg = 0;
        if (nueva) { v.env = {}; v.amp = 0; v.queda = v.dc = 0; v.muestra = 1; }
        v.env.partir(); lentoVoz(v, 0);
    }
    void lento() {
        const float dt = float(kControl / fs_), m = q_[Pixel::Mezcla], v = q_[Pixel::Volumen], rr = q_[Pixel::Muestreo];
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        a_ = int(q_[Pixel::A] * 255 + 0.5f); b_ = int(q_[Pixel::B] * 255 + 0.5f); c_ = int(q_[Pixel::C] * 255 + 0.5f);
        g1_ = std::cos(m * float(kPi / 2)); g2_ = std::sin(m * float(kPi / 2));
        niveles_ = std::pow(2.f, q_[Pixel::Resolucion] * 7.f) * 0.5f + 0.5f;
        ritmo_ = std::min(1.0, 700.0 * std::pow(2.0, double(rr) * 6.2) / fs_);
        const auto c2 = [&](Pixel x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Pixel::Ataque, 0.0007, 0.9); caida_ = c2(Pixel::Caida, 0.01, 1.3); soltar_ = c2(Pixel::Soltar, 0.005, 1.2); sosten_ = q_[Pixel::Sosten];
        gan_.meta = v * v * 0.4f; tapa_ = 1.f - float(std::exp(-2 * kPi * std::min(15000.0, fs_ * 0.45) / fs_));
        arp_ = q_.paso(Pixel::Arpegio, 8); arpHz_ = 4.0 * std::pow(2.0, double(q_[Pixel::ArpegioRitmo]) * 4);
        for (auto& x : voces_) if (x.viva) lentoVoz(x, double(dt));
    }
    void lentoVoz(VozPixel& v, double dt) {
        // El arpegio de consola: una sola voz recorre el acorde tan rápido que parece junto.
        static constexpr int acordes[8][4] = {{0, 0, 0, 0}, {0, 12, 0, 12}, {0, 7, 12, 7}, {0, 4, 7, 12}, {0, 3, 7, 12}, {0, 4, 7, 11}, {0, 3, 7, 10}, {0, 5, 7, 12}};
        const double ba = (double(q_[Pixel::Barrido]) - 0.5) * 2, bt = 0.01 + double(q_[Pixel::BarridoTiempo] * q_[Pixel::BarridoTiempo]) * 1.2;
        const double tono = double(v.altura) + double(flexion_) + acordes[arp_][int(v.seg * arpHz_) & 3] + ba * std::fabs(ba) * 36 * std::exp(-v.seg / bt);
        v.d = std::min(hercios(tono), fs_ * 0.45) * 256 / fs_; v.seg += dt;
    }
    double fs_ = 48000, ritmo_ = 1, arpHz_ = 10;
    Perillas<Pixel> q_;
    Ganancia gan_;
    ParFormulas* f_ = nullptr;
    int cuenta_ = 0, a_ = 0, b_ = 0, c_ = 0, arp_ = 0;
    float g1_ = 1, g2_ = 0, niveles_ = 128, ataque_ = 0.1f, caida_ = 0.01f, soltar_ = 0.01f, sosten_ = 1, lp_ = 0, tapa_ = 1;
};

}  // namespace auroralab
