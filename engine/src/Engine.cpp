// AuroraLab: secuenciador, mezcla y entrada MIDI.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "auroralab/Engine.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>

#include "VozAcida.h"

namespace auroralab {

namespace {
constexpr float kInicial[kParams] = {0.34f, 0.68f, 0.56f, 0.42f, 0.7f, 0.4f, 0.5f, 0.3f, 0.f, 0.35f, 0.f, 0.75f};
constexpr int kMaxSonando = 64;
constexpr int kTramo = 64;
struct Pendiente { int altura; double faltan; };
float limitar(float x) {  // limpio hasta 0,8 y suave desde ahí
    const float a = std::fabs(x);
    if (a <= 0.8f) return x;
    return std::copysign(0.8f + 0.2f * std::tanh((a - 0.8f) / 0.2f), x);
}
}  // namespace

struct Motor::Pista {
    VozAcida voz;
    Patron* patron = nullptr;
    std::array<Pendiente, kMaxSonando> sonando{};
    int nSonando = 0;
    std::array<std::atomic<float>, size_t(kParams)> valores{};
    std::atomic<float> nivel{0};
    float env = 0;
    ~Pista() { delete patron; }
};

Motor::Motor() {
    controles_.fill(-1);
    for (auto& p : pistas_) {
        p = std::make_unique<Pista>();
        for (int i = 0; i < kParams; ++i) {
            p->valores[size_t(i)].store(kInicial[i]);
            p->voz.param(Acida(i), kInicial[i]);
        }
    }
    prepararSalida(48000);
}

Motor::~Motor() {
    Orden o;
    while (ordenes_.sacar(o)) delete o.p;
    vaciarBasura();
}

void Motor::prepararSalida(double fs) {
    fs_ = std::clamp(fs, 8000.0, 192000.0);
    for (auto& p : pistas_) p->voz.preparar(fs_);
}

void Motor::vaciarBasura() { Patron* p; while (basura_.sacar(p)) delete p; }

void Motor::enviar(const Orden& o) {
    std::lock_guard<std::mutex> l(entrada_);
    vaciarBasura();
    if (!ordenes_.poner(o)) { delete o.p; perdidos_.fetch_add(1, std::memory_order_relaxed); }
}

static bool pistaValida(int p) { return p >= 0 && p < kMaxPistas; }

void Motor::ponerParam(int pista, int param, float valor) {
    if (!pistaValida(pista) || param < 0 || param >= kParams || !std::isfinite(valor)) return;
    valor = std::clamp(valor, 0.f, 1.f);
    pistas_[size_t(pista)]->valores[size_t(param)].store(valor, std::memory_order_relaxed);
    enviar({Op::Param, pista, param, valor});
}
float Motor::leerParam(int pista, int param) const {
    if (!pistaValida(pista) || param < 0 || param >= kParams) return 0;
    return pistas_[size_t(pista)]->valores[size_t(param)].load(std::memory_order_relaxed);
}
void Motor::ponerPatron(int pista, const Patron& p) {
    if (!pistaValida(pista)) return;
    auto* c = new Patron();
    c->compases = std::clamp(p.compases, 1, kMaxCompases);
    const float total = float(c->compases * kPasosPorCompas);
    for (Nota n : p.notas) {
        if (!std::isfinite(n.inicio) || !std::isfinite(n.largo) || !std::isfinite(n.fuerza)) continue;
        if (n.inicio < 0 || n.inicio >= total || n.largo <= 0 || n.altura < 0 || n.altura > 127) continue;
        n.largo = std::min(n.largo, total - n.inicio);
        n.fuerza = std::clamp(n.fuerza, 0.f, 1.f);
        c->notas.push_back(n);
    }
    std::stable_sort(c->notas.begin(), c->notas.end(), [](const Nota& a, const Nota& b) { return a.inicio < b.inicio; });
    Orden o{Op::Patron, pista}; o.p = c;
    enviar(o);
}
void Motor::ponerTempo(float bpm) { if (std::isfinite(bpm)) enviar({Op::Tempo, 0, 0, std::clamp(bpm, 30.f, 300.f)}); }
void Motor::ponerShuffle(float c, bool s) { if (std::isfinite(c)) enviar({Op::Shuffle, s, 0, std::clamp(c, 0.f, 1.f)}); }
void Motor::ponerMetronomo(bool a, float v) { if (std::isfinite(v)) enviar({Op::Metronomo, a, 0, std::clamp(v, 0.f, 1.f)}); }
void Motor::ponerVolumen(float v) { if (std::isfinite(v)) enviar({Op::Volumen, 0, 0, std::clamp(v, 0.f, 1.f)}); }
void Motor::tocar() { enviar({Op::Tocar}); }
void Motor::detener() { enviar({Op::Detener}); }
void Motor::silencio() { enviar({Op::Silencio}); }
void Motor::notaOn(int p, int n, float f) { if (pistaValida(p) && n >= 0 && n < 128) enviar({Op::NotaOn, p, n, std::clamp(f, 0.f, 1.f)}); }
void Motor::notaOff(int p, int n) { if (pistaValida(p) && n >= 0 && n < 128) enviar({Op::NotaOff, p, n}); }
void Motor::pistaMidi(int p) { if (pistaValida(p)) enviar({Op::PistaMidi, p}); }
void Motor::aprender(int p) { if (p >= -1 && p < kParams) enviar({Op::Aprender, p}); }
void Motor::asignarControl(int cc, int p) { if (cc >= 0 && cc < 120 && p >= -1 && p < kParams) enviar({Op::Asignar, cc, p}); }

float Motor::nivel(int p) const { return pistaValida(p) ? pistas_[size_t(p)]->nivel.load(std::memory_order_relaxed) : 0; }

void Motor::onda(float* d, int n) const {
    n = std::min(n, kOnda);
    const uint32_t w = ondaPos_.load(std::memory_order_acquire);
    for (int i = 0; i < n; ++i) d[i] = onda_[(w - uint32_t(n) + uint32_t(i)) % kOnda].load(std::memory_order_relaxed);
}

void Motor::midi(const uint8_t* d, size_t n) {
    for (size_t i = 0; i < n; ++i) {
        const uint8_t b = d[i];
        if (b >= 0xF8) continue;  // reloj y mensajes de tiempo real
        if (b & 0x80) {
            sysex_ = b == 0xF0;
            estadoMidi_ = b < 0xF0 ? b : 0;
            nDatosMidi_ = 0;
            continue;
        }
        if (sysex_ || !estadoMidi_) continue;
        const uint8_t tipo = estadoMidi_ & 0xF0;
        datoMidi_[nDatosMidi_++] = b;
        if (nDatosMidi_ < ((tipo == 0xC0 || tipo == 0xD0) ? 1 : 2)) continue;
        nDatosMidi_ = 0;
        const int a = datoMidi_[0], v = datoMidi_[1];
        if (tipo == 0x90 && v > 0) enviar({Op::NotaOn, -1, a, float(v) / 127.f});
        else if (tipo == 0x80 || tipo == 0x90) enviar({Op::NotaOff, -1, a});
        else if (tipo == 0xB0) enviar({Op::Control, a, 0, float(v) / 127.f});
        else if (tipo == 0xE0) enviar({Op::Flexion, 0, 0, float(((v << 7) | a) - 8192) / 8192.f * 2.f});
    }
}

void Motor::avisar(TipoEvento t, int a, float b, int param) noexcept {
    double p = -1;
    if (sonando_) {
        // Quien toca sigue lo que oye, y eso salió del motor hace un rato.
        const double atraso = double(latenciaMs_.load(std::memory_order_relaxed)) / 1000.0 * double(bpm_) / 15.0;
        p = std::max(0.0, pos_ - atraso);
    }
    eventos_.poner({t, a, b, p, param});
}

void Motor::aplicar(const Orden& o) noexcept {
    switch (o.op) {
        case Op::Param: pistas_[size_t(o.a)]->voz.param(Acida(o.b), o.v); break;
        case Op::Patron: {
            Pista& p = *pistas_[size_t(o.a)];
            if (p.patron && !basura_.poner(p.patron)) perdidos_.fetch_add(1, std::memory_order_relaxed);
            p.patron = o.p;
            break;
        }
        case Op::Tempo: bpm_ = o.v; break;
        case Op::Shuffle: shuffle_ = o.v; shuffle16_ = o.a != 0; break;
        case Op::Metronomo: metronomo_ = o.a != 0; volMetro_ = o.v; break;
        case Op::Volumen: volumen_ = o.v; break;
        case Op::Tocar: sonando_ = true; pos_ = 0; break;
        case Op::Detener:
            if (sonando_) avisar(TipoEvento::FinToma, 0, 0);
            sonando_ = false; pos_ = 0; envClic_ = 0;
            for (auto& p : pistas_) { for (int i = 0; i < p->nSonando; ++i) p->voz.off(p->sonando[size_t(i)].altura); p->nSonando = 0; }
            break;
        case Op::Silencio: for (auto& p : pistas_) { p->voz.soltarTodo(); p->nSonando = 0; } break;
        case Op::NotaOn: pistas_[size_t(o.a < 0 ? pistaMidi_ : o.a)]->voz.on(o.b, o.v); avisar(TipoEvento::NotaOn, o.b, o.v); break;
        case Op::NotaOff: pistas_[size_t(o.a < 0 ? pistaMidi_ : o.a)]->voz.off(o.b); avisar(TipoEvento::NotaOff, o.b, 0); break;
        case Op::Flexion: pistas_[size_t(pistaMidi_)]->voz.flexion(o.v); break;
        case Op::PistaMidi:
            if (o.a != pistaMidi_) { pistas_[size_t(pistaMidi_)]->voz.soltarTodo(); pistas_[size_t(pistaMidi_)]->voz.flexion(0); pistaMidi_ = o.a; }
            break;
        case Op::Aprender: aprender_ = o.a; break;
        case Op::Asignar: controles_[size_t(o.a)] = int8_t(o.b); break;
        case Op::Control: {
            if (o.a == 120 || o.a == 123) { pistas_[size_t(pistaMidi_)]->voz.soltarTodo(); break; }
            if (o.a > 119) break;
            if (aprender_ >= 0) {
                for (auto& c : controles_) if (c == aprender_) c = -1;
                controles_[size_t(o.a)] = int8_t(aprender_);
                avisar(TipoEvento::Aprendido, o.a, o.v, aprender_);
                aprender_ = -1;
            }
            const int p = controles_[size_t(o.a)];
            if (p >= 0) {
                Pista& t = *pistas_[size_t(pistaMidi_)];
                t.valores[size_t(p)].store(o.v, std::memory_order_relaxed);
                t.voz.param(Acida(p), o.v);
            }
            avisar(TipoEvento::Control, o.a, o.v, p);
            break;
        }
    }
}

float Motor::desfase(double paso) const noexcept {
    const int n = int(std::floor(paso));
    if (shuffle16_) return (n & 1) ? shuffle_ * 0.5f : 0.f;
    static constexpr float t[4] = {0.f, 0.4f, 0.9f, 0.45f};
    return t[n & 3] * shuffle_;
}

void Motor::tramo(float* out, int n) noexcept {
    struct Suceso { int cuadro; int altura; float fuerza; double largo; };
    const double porMuestra = double(bpm_) / 15.0 / fs_;
    float mezcla[kTramo] = {};

    for (auto& pp : pistas_) {
        Pista& p = *pp;
        std::array<Suceso, 32> s;
        int ns = 0;
        if (sonando_ && p.patron) {
            const double total = p.patron->compases * kPasosPorCompas, base = std::fmod(pos_, total), fin = base + n * porMuestra;
            for (const Nota& nota : p.patron->notas) {
                double t = nota.inicio + desfase(nota.inicio);
                if (t < base) t += total;
                if (t < base || t >= fin || ns == int(s.size())) continue;
                s[size_t(ns++)] = {std::clamp(int((t - base) / porMuestra), 0, n - 1), nota.altura, nota.fuerza, nota.largo / porMuestra};
            }
            std::sort(s.begin(), s.begin() + ns, [](const Suceso& a, const Suceso& b) { return a.cuadro < b.cuadro; });
        }
        if (!ns && !p.nSonando && !p.voz.activa()) {
            p.env *= 0.9f; if (p.env < 1e-4f) p.env = 0;
            p.nivel.store(p.env, std::memory_order_relaxed);
            continue;
        }
        int k = 0;
        float pico = 0;
        for (int i = 0; i < n; ++i) {
            // Primero se apaga lo que termina: dos notas seguidas suenan separadas
            // y solo las que se montan una sobre otra se ligan.
            for (int j = 0; j < p.nSonando;) {
                Pendiente& q = p.sonando[size_t(j)];
                if ((q.faltan -= 1) <= 0) { p.voz.off(q.altura); q = p.sonando[size_t(--p.nSonando)]; } else ++j;
            }
            while (k < ns && s[size_t(k)].cuadro == i) {
                const Suceso& e = s[size_t(k++)];
                for (int j = 0; j < p.nSonando; ++j) if (p.sonando[size_t(j)].altura == e.altura) { p.voz.off(e.altura); p.sonando[size_t(j)] = p.sonando[size_t(--p.nSonando)]; break; }
                p.voz.on(e.altura, e.fuerza);
                if (p.nSonando < kMaxSonando) p.sonando[size_t(p.nSonando++)] = {e.altura, std::max(8.0, e.largo - 0.5)};
            }
            const float y = p.voz.siguiente();
            mezcla[i] += y;
            pico = std::max(pico, std::fabs(y));
        }
        p.env = std::max(pico, p.env * 0.97f);
        p.nivel.store(p.env, std::memory_order_relaxed);
    }

    uint32_t w = ondaPos_.load(std::memory_order_relaxed);
    float pico = 0;
    for (int i = 0; i < n; ++i) {
        if (sonando_ && metronomo_) {
            const double a = pos_ + i * porMuestra, b = a + porMuestra;
            if (i == 0 && a == 0) { envClic_ = 1; tonoClic_ = 1900; faseClic_ = 0; }
            if (std::floor(a / 4) != std::floor(b / 4)) { envClic_ = std::fmod(b, 16.0) < 1 ? 1.f : 0.6f; tonoClic_ = std::fmod(b, 16.0) < 1 ? 1900.f : 1300.f; faseClic_ = 0; }
        }
        volSuave_ += (volumen_ - volSuave_) * 0.002f;
        float y = mezcla[i] * volSuave_ * volSuave_ * 1.4f;
        if (envClic_ > 1e-4f) {
            y += float(std::sin(2 * kPi * faseClic_)) * envClic_ * volMetro_ * 0.6f;
            faseClic_ += tonoClic_ / fs_;
            envClic_ *= float(1.0 - 110.0 / fs_);
        }
        y = limitar(y);
        pico = std::max(pico, std::fabs(y));
        onda_[w++ % kOnda].store(y, std::memory_order_relaxed);
        out[2 * i] = out[2 * i + 1] = y;
    }
    ondaPos_.store(w, std::memory_order_release);
    nivelSalida_.store(std::max(pico, nivelSalida_.load(std::memory_order_relaxed) * 0.97f), std::memory_order_relaxed);
    if (sonando_) pos_ += n * porMuestra;
}

void Motor::render(float* salida, int cuadros) noexcept {
    const auto t0 = std::chrono::steady_clock::now();
    Orden o;
    while (ordenes_.sacar(o)) aplicar(o);
    for (int i = 0; i < cuadros; i += kTramo) tramo(salida + 2 * i, std::min(kTramo, cuadros - i));
    posPublica_.store(sonando_ ? pos_ : -1, std::memory_order_relaxed);
    sonandoPublico_.store(sonando_, std::memory_order_relaxed);
    const float c = float(std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count() * fs_ / std::max(1, cuadros));
    carga_.store(carga_.load(std::memory_order_relaxed) * 0.95f + c * 0.05f, std::memory_order_relaxed);
}

}  // namespace auroralab
