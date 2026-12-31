// Pruebas del motor: miden el audio que sale, no solo que no falle.
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <limits>
#include <thread>
#include <vector>

#include "../src/Muestra.h"
#include "../src/Habla.h"
#include "../src/Vocoder.h"
#include "../src/Sonoridad.h"
#include "auroralab/Analisis.h"

using namespace auroralab;

static int fallas = 0;
#define EXIGIR(c, ...) do { if (!(c)) { ++fallas; std::printf("  FALLA %s:%d %s | ", __FILE__, __LINE__, #c); std::printf(__VA_ARGS__); std::printf("\n"); } } while (0)

static std::vector<float> sacar(Motor& m, double fs, double seg, int bloque = 192) {
    const int n = int(fs * seg);
    std::vector<float> st(size_t(n) * 2), mono(static_cast<size_t>(n));
    for (int i = 0; i < n; i += bloque) m.render(&st[size_t(i) * 2], std::min(bloque, n - i));
    for (int i = 0; i < n; ++i) mono[size_t(i)] = st[size_t(i) * 2];
    return mono;
}
static float pico(const std::vector<float>& x, size_t a = 0, size_t b = std::numeric_limits<size_t>::max()) {
    float p = 0;
    for (size_t i = a; i < std::min(b, x.size()); ++i) p = std::max(p, std::fabs(x[i]));
    return p;
}
static double energia(const std::vector<float>& x, double fs, double f, size_t a, size_t n) {  // Goertzel con ventana
    const double w = 2 * kPi * f / fs, c = 2 * std::cos(w);
    double s1 = 0, s2 = 0;
    for (size_t i = 0; i < n; ++i) {
        const double v = 0.5 - 0.5 * std::cos(2 * kPi * double(i) / double(n - 1));
        const double s = double(x[a + i]) * v + c * s1 - s2; s2 = s1; s1 = s;
    }
    return std::sqrt(std::max(0.0, s1 * s1 + s2 * s2 - c * s1 * s2)) * 4 / double(n);
}
static void param(Motor& m, Acida p, float v) { m.ponerParam(0, int(p), v); }
static void limpio(Motor& m, float onda) {
    param(m, Acida::Corte, 1); param(m, Acida::Resonancia, 0); param(m, Acida::Envolvente, 0);
    param(m, Acida::Saturacion, 0); param(m, Acida::Onda, onda); param(m, Acida::VaivenFondo, 0);
}

static void afinacion() {
    std::puts("afinación");
    for (double fs : {44100.0, 48000.0, 96000.0}) for (int nota : {33, 57, 69, 81}) {
        Motor m; m.prepararSalida(fs); limpio(m, 1); m.notaOn(0, nota, 0.8f);
        auto x = sacar(m, fs, 1.5);
        const double f0 = 440 * std::pow(2, (nota - 69) / 12.0);
        double mejor = 0, fm = 0;
        for (double c = -30; c <= 30; c += 0.5) { const double f = f0 * std::pow(2, c / 1200), e = energia(x, fs, f, size_t(fs * .5), size_t(fs)); if (e > mejor) { mejor = e; fm = c; } }
        EXIGIR(std::fabs(fm) <= 2, "nota %d a %.0f Hz: %.1f cents", nota, fs, fm);
    }
}

static void aliasing() {
    std::puts("aliasing");
    const double fs = 48000; double peor = -200;
    for (int nota : {60, 72, 84}) {
        Motor m; m.prepararSalida(fs); limpio(m, 0); m.notaOn(0, nota, 0.8f);
        auto x = sacar(m, fs, 1.5);
        const double f0 = 440 * std::pow(2, (nota - 69) / 12.0), ref = energia(x, fs, f0, 24000, 48000);
        for (double f = 200; f < 12000; f += 23) {
            const double r = std::fmod(f, f0); if (r < 20 || f0 - r < 20) continue;
            peor = std::max(peor, 20 * std::log10(energia(x, fs, f, 24000, 48000) / ref + 1e-12));
        }
    }
    std::printf("  peor componente ajena: %.1f dB\n", peor);
    EXIGIR(peor < -50, "%.1f dB", peor);
}

static void ritmo() {
    std::puts("ritmo");
    for (float bpm : {90.f, 124.f, 173.f}) for (int bloque : {64, 192, 441, 1024}) {
        const double fs = 48000; Motor m; m.prepararSalida(fs); limpio(m, 1); param(m, Acida::Volumen, 1);
        Patron p; for (int i = 0; i < 16; i += 2) p.notas.push_back({float(i), 0.5f, 60, 0.8f});
        m.ponerPatron(0, p); m.ponerTempo(bpm); m.tocar();
        auto x = sacar(m, fs, 8, bloque);
        const double paso = 15.0 / bpm * fs; std::vector<double> ini; size_t callado = 100000;
        for (size_t i = 0; i < x.size(); ++i) { if (std::fabs(x[i]) > 0.004f) { if (callado > 600) ini.push_back(double(i)); callado = 0; } else ++callado; }
        EXIGIR(ini.size() + 1 >= size_t(x.size() / (paso * 2)), "%zu notas", ini.size());
        double peor = 0; for (size_t k = 0; k < ini.size(); ++k) peor = std::max(peor, std::fabs(ini[k] - ini[0] - double(k) * paso * 2));
        EXIGIR(peor <= 24, "error %.1f muestras a %.0f BPM, bloque %d", peor, bpm, bloque);
    }
}

static void extremos() {
    std::puts("extremos");
    unsigned r = 7; auto az = [&] { r = r * 1664525u + 1013904223u; return float(r >> 8) / float(1u << 24); };
    for (double fs : {44100.0, 48000.0, 192000.0}) {
        Motor m; m.prepararSalida(fs); m.ponerMetronomo(true, 1);
        for (int v = 0; v < 400; ++v) {
            Patron pt0; pt0.compases = 1 + int(az() * 8);
            if (v % 20 == 0) m.ponerTipo(int(az() * 14), Tipo(int(az() * int(Tipo::Total))));
            m.ponerParam(kMaster, int(az() * int(Master::Total)), az()); for (int i = 0; i < 9; ++i) pt0.puntos.push_back({az() * 128, int(az() * kParams), az()}); m.ponerPatron(int(az() * 14), pt0); if (v % 30 == 7) { m.ponerCancion(az() > .5f); m.ponerZona(az() * 20, az() * 40, az() > .5f); }
            for (int p = 0; p < kParams; ++p) { const float a = az(); m.ponerParam(int(az() * 14), p, a < .2f ? 0 : a > .8f ? 1 : az()); }
            Patron pt; pt.compases = 1 + int(az() * 8);
            for (int i = 0; i < 60; ++i) pt.notas.push_back({az() * 128, az() * 8 + .01f, int(az() * 128), az()});
            m.ponerPatron(int(az() * 14), pt); m.ponerTempo(30 + az() * 270); m.ponerShuffle(az(), az() > .5f);
            if (az() > .7f) m.tocar(); if (az() > .9f) m.detener();
            m.notaOn(int(az() * 14), int(az() * 128), az());
            auto x = sacar(m, fs, 0.02, 1 + int(az() * 700));
            for (float y : x) if (!std::isfinite(y) || std::fabs(y) > 1.0001f) { EXIGIR(false, "salida %f", double(y)); return; }
            Evento e; while (m.leerEvento(e)) {}
        }
        m.detener(); m.silencio(); m.ponerParam(kMaster, int(Master::EcoRepeticion), .2f); m.ponerParam(kMaster, int(Master::EspacioTamano), .1f); m.ponerParam(kMaster, int(Master::Efecto1), 0); m.ponerParam(kMaster, int(Master::Efecto2), 0); for (int p = 0; p < 14; ++p) { m.ponerParam(p, int(Acida::Resonancia), 0.3f); m.ponerParam(p, int(Prisma::Soltar), 0.2f); m.ponerParam(p, int(Velo::Soltar), .2f); m.ponerParam(p, int(Canal::Efecto1), 0); m.ponerParam(p, int(Canal::Efecto2), 0); }
        sacar(m, fs, 14); auto x = sacar(m, fs, .2); EXIGIR(pico(x) < 1e-4f, "queda sonando: %f", double(pico(x)));
    }
    Motor m; m.ponerParam(0, 0, NAN); m.ponerParam(99, 0, 1); m.ponerParam(0, -1, 1); m.notaOn(0, 400, 1);
    Patron p; p.compases = 900; p.notas = {{NAN, 1, 60, 1}, {-4, 1, 60, 1}, {2, 1, 999, 1}, {3, INFINITY, 60, 1}}; m.ponerPatron(0, p); m.tocar();
    EXIGIR(pico(sacar(m, 48000, 1)) < 1e-6f, "sonó una nota inválida");
}

static void ligado() {
    std::puts("ligado");
    auto alturas = [](float largo) {
        Motor m; limpio(m, 1); param(m, Acida::Deslizar, 0); Patron p; p.notas = {{0, largo, 48, .8f}, {4, 4, 60, .8f}}; m.ponerPatron(0, p); m.ponerTempo(120); m.tocar();
        auto x = sacar(m, 48000, 1.2); float menor = 9; for (size_t i = 22800; i < 25400; i += 240) menor = std::min(menor, pico(x, i, i + 240)); return menor;
    };
    const float sep = alturas(3.5f), lig = alturas(5);
    EXIGIR(sep < 0.02f, "separadas: %f", double(sep)); EXIGIR(lig > 0.05f, "ligadas: %f", double(lig));
}

static void entradaMidi() {
    std::puts("entrada MIDI");
    Motor m; Evento e; std::vector<Evento> ev;
    auto leer = [&] { sacar(m, 48000, .01); ev.clear(); while (m.leerEvento(e)) ev.push_back(e); };
    // Estado implícito, reloj metido en medio, sysex y nota con fuerza cero.
    const uint8_t d[] = {0xF0, 0x7E, 0x40, 0xF7, 0x90, 60, 0xF8, 100, 62, 90, 60, 0, 0xFE, 0x80, 62, 64};
    for (uint8_t b : d) m.midi(&b, 1);
    leer();
    EXIGIR(ev.size() == 4, "%zu eventos", ev.size());
    if (ev.size() == 4) { EXIGIR(ev[0].tipo == TipoEvento::NotaOn && ev[0].a == 60 && std::fabs(ev[0].b - 100 / 127.f) < 1e-4, "nota 1"); EXIGIR(ev[1].a == 62, "nota 2"); EXIGIR(ev[2].tipo == TipoEvento::NotaOff && ev[2].a == 60, "suelta 1"); EXIGIR(ev[3].tipo == TipoEvento::NotaOff && ev[3].a == 62, "suelta 2"); }
    m.aprender(0, int(Acida::Corte)); const uint8_t cc[] = {0xB0, 74, 127}; m.midi(cc, 3); leer();
    EXIGIR(ev.size() == 2 && ev[0].tipo == TipoEvento::Aprendido && ev[0].a == 74 && ev[0].param == 0, "aprender");
    EXIGIR(m.leerParam(0, 0) == 1.f, "valor %f", double(m.leerParam(0, 0)));
    const uint8_t cc2[] = {0xB3, 74, 0}; m.midi(cc2, 3); leer(); EXIGIR(m.leerParam(0, 0) == 0.f, "segundo giro");
    m.asignarControl(74, 0, -1); m.midi(cc, 3); leer(); EXIGIR(m.leerParam(0, 0) == 0.f, "soltar");
}

static void pedal() {
    std::puts("pedal de sostener");
    Motor m; m.ponerTipo(0, Tipo::Prisma); m.ponerParam(0, int(Prisma::Soltar), 0); const auto midi = [&](uint8_t a, uint8_t b, uint8_t c) { const uint8_t d[] = {a, b, c}; m.midi(d, 3); };
    const auto eventos = [&] { int n = 0; Evento e; while (m.leerEvento(e)) n += e.tipo == TipoEvento::NotaOff; return n; };
    midi(0xB0, 64, 127); midi(0x90, 60, 100); sacar(m, 48000, .2); midi(0x80, 60, 0); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .1)) > .05f && eventos() == 0, "el pedal no sostiene");
    midi(0xB0, 64, 0); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .1)) < .001f && eventos() == 1, "el pedal no suelta");
    // Una tecla que sigue apretada no se corta al levantar el pedal, y repetirla la vuelve a su dedo.
    midi(0xB0, 64, 127); midi(0x90, 60, 100); midi(0x80, 60, 0); midi(0x90, 60, 100); sacar(m, 48000, .1); midi(0xB0, 64, 0); sacar(m, 48000, .3); EXIGIR(pico(sacar(m, 48000, .1)) > .05f, "corta la tecla apretada"); midi(0x80, 60, 0); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .1)) < .001f, "queda sonando");
    // Al cambiar de máquina no queda nada sostenido. Y si el control 64 maneja una perilla, no es pedal.
    midi(0xB0, 64, 127); midi(0x90, 60, 100); midi(0x80, 60, 0); sacar(m, 48000, .1); m.ponerTipo(1, Tipo::Prisma); m.pistaMidi(1); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .1)) < .001f, "sigue tras cambiar de máquina");
    midi(0xB0, 64, 0); m.pistaMidi(0); m.asignarControl(64, 0, int(Prisma::Corte)); midi(0xB0, 64, 127); midi(0x90, 60, 100); sacar(m, 48000, .1); midi(0x80, 60, 0); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .1)) < .001f && m.leerParam(0, int(Prisma::Corte)) == 1, "asignado, sigue siendo pedal");
}

static void grabacion() {
    std::puts("grabación con latencia");
    Motor m; m.ponerTempo(120); m.latenciaSalida(50); m.tocar(); sacar(m, 48000, 1);  // 8 pasos
    m.notaOn(0, 60, 1); sacar(m, 48000, .01); Evento e; EXIGIR(m.leerEvento(e), "sin evento");
    EXIGIR(std::fabs(e.posicion - 7.6) < 0.02, "posición %f", e.posicion);  // 50 ms = 0,4 pasos
}

static void hilos() {
    std::puts("varios hilos");
    Motor m; std::atomic<bool> fin{false}; m.tocar();
    std::thread a([&] { std::vector<float> b(384); while (!fin) m.render(b.data(), 192); });
    std::thread c([&] { while (!fin) { const uint8_t d[] = {0x90, 60, 100, 60, 0, 0xB0, 1, 64}; m.midi(d, 8); std::this_thread::yield(); } });
    Patron p; for (int i = 0; i < 100; ++i) p.notas.push_back({float(i % 16), 1, 40 + i % 30, .8f});
    std::vector<float> onda(3000); for (size_t i = 0; i < onda.size(); ++i) onda[i] = float(std::sin(double(i) * .1));
    for (int i = 0; i < 20000; ++i) { if (i % 50 == 0) { m.ponerTipo(i / 50 % 14, Tipo(i / 50 % int(Tipo::Total))); Zona z; z.grabacion = crearGrabacion(onda.data(), onda.size() - size_t(i % 200), 1, 44100); z.bucle = i / 50 % 3; m.ponerZonas(i / 50 % 14, {z, z});  m.ponerLetra(i / 50 % 14, i % 100 ? "canta conmigo_ glo-ria" : ""); m.ponerVoz(i / 50 % 14, z.grabacion); } m.ponerPatron(i % 14, p); m.ponerParam(i % 14, i % kParams, float(i % 100) / 100); Evento e; while (m.leerEvento(e)) {} float o[256]; m.onda(o, 256); if (i % 64 == 0) std::this_thread::sleep_for(std::chrono::microseconds(200)); }
    fin = true; a.join(); c.join();
}

static std::vector<float> estereo(Motor& m, double fs, double seg, int bloque = 192) {
    const int n = int(fs * seg); std::vector<float> st(size_t(n) * 2);
    for (int i = 0; i < n; i += bloque) m.render(&st[size_t(i) * 2], std::min(bloque, n - i));
    return st;
}

static void pulso() {
    std::puts("Pulso");
    static const int notas[8] = {36, 38, 39, 37, 42, 46, 45, 56};
    for (double fs : {44100.0, 48000.0, 96000.0}) for (int i = 0; i < 8; ++i) {
        EXIGIR(golpeDe(notas[i]) == i, "nota %d da %d", notas[i], golpeDe(notas[i]));
        Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Pulso); m.notaOn(0, notas[i], 1);
        auto x = sacar(m, fs, 4); const float p = pico(x), cola = pico(x, size_t(fs * 3));
        if (fs == 48000) std::printf("  golpe %d: pico %.2f, dura %.0f ms\n", i, double(p), [&] { size_t u = 0; for (size_t j = 0; j < x.size(); ++j) if (std::fabs(x[j]) > p * 0.03f) u = j; return double(u) / 48; }());
        EXIGIR(p > 0.12f && p < 0.95f, "golpe %d a %.0f Hz: pico %f", i, fs, double(p)); EXIGIR(cola < 0.002f, "golpe %d no termina: %f", i, double(cola));
    }
    // El plato cerrado calla al abierto.
    Motor m; m.ponerTipo(0, Tipo::Pulso); m.ponerParam(0, int(Golpe::Abierto) * 4 + 2, 1); m.ponerParam(0, int(Golpe::Plato) * 4 + 2, 0);
    m.notaOn(0, 46, 1); sacar(m, 48000, .2); const float antes = pico(sacar(m, 48000, .02)); m.notaOn(0, 42, 1); sacar(m, 48000, .15); const float despues = pico(sacar(m, 48000, .02));
    EXIGIR(antes > 0.05f && despues < antes * 0.05f, "%f y %f", double(antes), double(despues));
}

static void prisma() {
    std::puts("Prisma");
    for (double fs : {44100.0, 48000.0}) for (int nota : {45, 69, 88}) {
        Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Prisma); m.ponerParam(0, int(Prisma::Mezcla), 0); m.ponerParam(0, int(Prisma::Desafinar), 0); m.ponerParam(0, int(Prisma::Corte), 1); m.ponerParam(0, int(Prisma::Envolvente), 0);
        m.notaOn(0, nota, .8f); auto x = sacar(m, fs, 1.5); const double f0 = 440 * std::pow(2, (nota - 69) / 12.0); double mejor = 0, fm = 0;
        for (double c = -30; c <= 30; c += .5) { const double e = energia(x, fs, f0 * std::pow(2, c / 1200), size_t(fs * .4), size_t(fs)); if (e > mejor) { mejor = e; fm = c; } }
        EXIGIR(std::fabs(fm) <= 2, "nota %d: %.1f cents", nota, fm);
    }
    Motor m; m.ponerTipo(0, Tipo::Prisma); m.ponerParam(0, int(Prisma::Desafinar), 0); for (int n : {60, 64, 67, 71}) m.notaOn(0, n, .8f);
    auto x = sacar(m, 48000, 1.5); for (int n : {60, 64, 67, 71}) EXIGIR(energia(x, 48000, 440 * std::pow(2, (n - 69) / 12.0), 20000, 48000) > 0.005, "falta la nota %d", n);
    std::printf("  acorde de cuatro notas: pico %.2f\n", double(pico(x))); EXIGIR(pico(x) > 0.1f && pico(x) < 0.9f, "pico %f", double(pico(x)));
    for (int n = 40; n < 90; ++n) m.notaOn(0, n, 1);
    x = sacar(m, 48000, .5); EXIGIR(pico(x) <= 1, "voces robadas"); for (int n = 40; n < 90; ++n) m.notaOff(0, n); sacar(m, 48000, 3); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-4f, "queda sonando");
}

static void mezcla() {
    std::puts("mezcla y efectos");
    auto lados = [](std::vector<std::pair<int, float>> ps, double desde, double seg) {
        Motor m; limpio(m, 3); for (auto [p, v] : ps) m.ponerParam(0, p, v);
        m.notaOn(0, 57, .8f); estereo(m, 48000, .3); m.notaOff(0, 57); if (desde > 0) estereo(m, 48000, desde); else m.notaOn(0, 57, .8f);
        auto s = estereo(m, 48000, seg); float l = 0, r = 0; for (size_t i = 0; i < s.size(); i += 2) { l = std::max(l, std::fabs(s[i])); r = std::max(r, std::fabs(s[i + 1])); } return std::pair{l, r};
    };
    auto [cl, cr] = lados({}, 0, .3); EXIGIR(std::fabs(cl - cr) < 1e-5f && cl > 0.1f, "centro %f %f", double(cl), double(cr));
    auto [il, ir] = lados({{int(Canal::Pan), 0}}, 0, .3); EXIGIR(il > 0.1f && ir < 1e-3f, "izquierda %f %f", double(il), double(ir));
    auto [ml, mr] = lados({{int(Canal::Mudo), 1}}, 0, .3); EXIGIR(ml < 1e-3f && mr < 1e-3f, "mudo %f", double(ml));
    auto [sl, sr] = lados({}, .1, 1); EXIGIR(sl < 1e-3f && sr < 1e-3f, "sin efectos queda %f", double(sl));
    auto [el, er] = lados({{int(Canal::Eco), 1}}, .1, 1); EXIGIR(el > 0.03f && er > 0.03f, "eco %f %f", double(el), double(er));
    auto [rl, rr] = lados({{int(Canal::Espacio), 1}}, .1, .5); EXIGIR(rl > 0.01f && rr > 0.01f, "espacio %f %f", double(rl), double(rr));
    auto [gl, gr] = lados({{int(Canal::Graves), 1}}, 0, .3); (void)gr; EXIGIR(gl > cl * 1.2f, "graves %f de %f", double(gl), double(cl));
    // Con todo al máximo los efectos no se descontrolan.
    Motor m; for (int i = 0; i < 14; ++i) { m.ponerTipo(i, Tipo(1 + i % (int(Tipo::Total) - 1))); m.ponerParam(i, int(Canal::Eco), 1); m.ponerParam(i, int(Canal::Espacio), 1); }
    for (int i = 0; i < int(Master::Efecto1); ++i) m.ponerParam(kMaster, i, 1);
    m.ponerParam(kMaster, 0, .1f); m.ponerParam(kMaster, int(Master::EcoApagado), 0); m.ponerParam(kMaster, int(Master::EspacioApagado), 0);
    for (int i = 0; i < 14; ++i) m.notaOn(i, 36 + i, 1);
    auto x = sacar(m, 48000, 10); EXIGIR(pico(x) <= 1.0001f, "pico %f", double(pico(x))); m.silencio(); sacar(m, 48000, 30); const float fin = pico(sacar(m, 48000, 1)); EXIGIR(fin < 0.05f, "no decae: %f", double(fin));
}

static void cancion() {
    std::puts("canción");
    auto inicios = [](const std::vector<float>& x) { std::vector<double> v; size_t callado = 100000; for (size_t i = 0; i < x.size(); ++i) { if (std::fabs(x[i]) > 0.004f) { if (callado > 600) v.push_back(double(i)); callado = 0; } else ++callado; } return v; };
    // Un compás a 120 BPM dura 96000 muestras. Zona del compás 2 al 3, repetida.
    Motor m; limpio(m, 1); Patron p; p.compases = 200; for (int c = 0; c < 200; ++c) p.notas.push_back({float(c * 16), .5f, 60, .8f}); p.notas.push_back({24, .5f, 60, .8f});
    m.ponerPatron(0, p); m.ponerTempo(120); m.ponerCancion(true); m.ponerZona(16, 48, true); m.tocar(16);
    auto v = inicios(sacar(m, 48000, 9, 441)); const double esperado[] = {0, 48000, 96000, 192000, 240000, 288000, 384000}; EXIGIR(v.size() == 7, "%zu notas", v.size());
    for (size_t i = 0; i < std::min<size_t>(7, v.size()); ++i) EXIGIR(std::fabs(v[i] - v[0] - esperado[i]) <= 24, "nota %zu en %.0f", i, v[i] - v[0]);
    // Sin repetir se detiene sola y avisa.
    Evento e; while (m.leerEvento(e)) {} m.ponerZona(0, 32, false); m.tocar(0); auto w = inicios(sacar(m, 48000, 6)); EXIGIR(w.size() == 3, "%zu notas", w.size()); EXIGIR(!m.sonando(), "sigue sonando");
    bool aviso = false; while (m.leerEvento(e)) aviso |= e.tipo == TipoEvento::FinCancion; EXIGIR(aviso, "sin aviso de fin");
    // Partir en la mitad de una canción larga encuentra sus notas.
    m.ponerZona(0, 0, false); m.tocar(16 * 150 - 4); EXIGIR(inicios(sacar(m, 48000, 3)).size() == 2, "desde el compás 150");
    // En modo patrón, cada pista repite el suyo.
    m.ponerCancion(false); p.compases = 1; p.notas = {{0, .5f, 60, .8f}}; m.ponerPatron(0, p); m.tocar(0); EXIGIR(inicios(sacar(m, 48000, 7.9)).size() == 4, "patrón repetido");
}

static void controlesPorPista() {
    std::puts("controles por pista");
    Motor m; m.ponerTipo(2, Tipo::Prisma); m.pistaMidi(0); m.aprender(2, int(Canal::Volumen)); const uint8_t a[] = {0xB0, 7, 127, 7, 0}; m.midi(a, 3); sacar(m, 48000, .01);
    EXIGIR(m.leerParam(2, int(Canal::Volumen)) == 1.f, "volumen de la pista 3"); m.asignarControl(8, kMaster, int(Master::EcoMezcla)); const uint8_t b[] = {0xB0, 8, 0}; m.midi(b, 3); sacar(m, 48000, .01); EXIGIR(m.leerParam(kMaster, int(Master::EcoMezcla)) == 0.f, "máster");
    Evento e; bool bien = false; while (m.leerEvento(e)) bien |= e.tipo == TipoEvento::Aprendido && e.param == 2 * kParams + int(Canal::Volumen); EXIGIR(bien, "aviso con pista");
}

static void velo() {
    std::puts("Velo");
    for (int nota : {40, 69, 96}) {
        Motor m; m.ponerTipo(0, Tipo::Velo); for (int i = 0; i < 16; ++i) m.ponerParam(0, i, i == 0 ? 1.f : i == 2 ? .6f : 0.f);
        for (int p : {int(Velo::Ataque), int(Velo::Vaiven), int(Velo::Anchura), int(Velo::Aire)}) m.ponerParam(0, p, 0);
        m.notaOn(0, nota, 1); auto x = sacar(m, 48000, 2); const double f0 = 440 * std::pow(2, (nota - 69) / 12.0); double mejor = 0, fm = 0;
        for (double c = -30; c <= 30; c += .5) { const double e = energia(x, 48000, f0 * std::pow(2, c / 1200), 40000, 48000); if (e > mejor) { mejor = e; fm = c; } }
        EXIGIR(std::fabs(fm) <= 2, "nota %d: %.1f cents", nota, fm);
        if (nota == 69) { const double e2 = energia(x, 48000, f0 * 2, 40000, 48000), e3 = energia(x, 48000, f0 * 3, 40000, 48000); EXIGIR(e3 > mejor * 0.15 && e2 < mejor * 0.01, "armónicos %f %f %f", mejor, e2, e3); }
        // Nada por encima ni entre los armónicos.
        double peor = 0; for (double f = f0 * 1.37; f < 20000; f += f0 * 0.71) if (std::fabs(std::fmod(f, f0) - f0 / 2) < f0 * 0.4) peor = std::max(peor, energia(x, 48000, f, 40000, 48000)); EXIGIR(peor < mejor * 0.003, "ajeno en la nota %d: %f de %f", nota, peor, mejor);
    }
    Motor m; m.ponerTipo(0, Tipo::Velo); for (int n : {60, 63, 67}) m.notaOn(0, n, .8f); auto x = sacar(m, 48000, 3); std::printf("  acorde: pico %.2f\n", double(pico(x))); EXIGIR(pico(x) > .1f && pico(x) < .9f, "pico %f", double(pico(x)));
    m.silencio(); sacar(m, 48000, 14); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-3f, "queda sonando");
}

static void efectos() {
    std::puts("efectos por máquina");
    static const char* n[] = {"ninguno", "compresor", "distorsión", "bits", "autofiltro", "coro", "trémolo", "flanger", "fases", "retardo", "sala", "limitador", "ecualizador", "octavador", "vibrato", "paneo", "filtro", "cabina", "vinilo", "peine", "anillo", "anchura", "puerta", "transitorios", "pliegue"};
    auto sonar = [](int tipo, float a, float b, float on, bool enMaster) {
        Motor m; limpio(m, 0); const int t = enMaster ? kMaster : 0, p = enMaster ? int(Master::Efecto1) : int(Canal::Efecto1);
        m.ponerParam(t, p, float(tipo) / 100); for (int i = 0; i < 4; ++i) m.ponerParam(t, p + 1 + i, i & 1 ? b : a); m.ponerParam(t, p + 5, on); m.notaOn(0, 45, .8f); sacar(m, 48000, .5); return sacar(m, 48000, 1);
    };
    const auto seco = sonar(0, 0, 0, 1, false);
    for (int t = 1; t < int(Efecto::Total); ++t) for (bool mas : {false, true}) {
        const auto x = sonar(t, .6f, .6f, 1, mas), y = sonar(t, .6f, .6f, 0, mas); double d = 0, e = 0; for (size_t i = 0; i < x.size(); ++i) { d += std::fabs(x[i] - seco[i]); e += std::fabs(y[i] - seco[i]); }
        EXIGIR(d / double(x.size()) > 0.005, "%s no cambia el sonido", n[t]); EXIGIR(e / double(x.size()) < 1e-5, "%s apagado cambia el sonido", n[t]); EXIGIR(pico(x) > .05f && pico(x) <= 1, "%s: pico %f", n[t], double(pico(x)));
        if (!mas) std::printf("  %s: pico %.2f (sin efecto %.2f)\n", n[t], double(pico(x)), double(pico(seco)));
    }
}

// Busca la afinación real alrededor de la esperada, en cents.
static double desviacion(const std::vector<float>& x, double fs, double f0, size_t desde, size_t n, double rango = 30) {
    double mejor = 0, fm = 0;
    for (double c = -rango; c <= rango; c += .5) { const double e = energia(x, fs, f0 * std::pow(2, c / 1200), desde, n); if (e > mejor) { mejor = e; fm = c; } }
    return fm;
}

// Lo más agudo del sonido, donde se nota un clic: la cuarta diferencia entre muestras.
static float filo(const std::vector<float>& x, size_t a, size_t b) {
    float p = 0; for (size_t i = std::max<size_t>(a, 4); i < std::min(b, x.size()); ++i) p = std::max(p, std::fabs(x[i] - 4 * x[i - 1] + 6 * x[i - 2] - 4 * x[i - 3] + x[i - 4]));
    return p;
}
// Una grabación inventada: un seno, o lo que se pida.
template <typename Fn> static Audio grabar(double seg, double fs, int canales, Fn fn) {
    std::vector<float> x; for (int i = 0; i < int(seg * fs); ++i) for (int c = 0; c < canales; ++c) x.push_back(float(fn(i / fs, c)));
    return crearGrabacion(x.data(), x.size() / size_t(canales), canales, fs);
}
static Audio seno(double f, double seg = 1, double fs = 44100, double amp = .5) { return grabar(seg, fs, 1, [=](double t, int) { return amp * std::sin(2 * kPi * f * t); }); }
// Elige la máquina. A Cinta, que parte vacía, le pone un la de 440 Hz con bucle.
static void poner(Motor& m, int pista, Tipo t) {
    m.ponerTipo(pista, t); if (t != Tipo::Cinta) return;
    Zona z; z.grabacion = seno(440); z.raiz = 69; z.bucle = 1; z.bucleA = 4410; z.bucleB = 39690; m.ponerZonas(pista, {z});
}

static void nuevas() {
    std::puts("máquinas nuevas");
    static const char* n[] = {"", "Ácida", "Pulso", "Prisma", "Velo", "Cobre", "Giro", "Fibra", "Marea", "Píxel", "Cinta", "Verbo", "Trama"};
    for (int t = int(Tipo::Cobre); t < int(Tipo::Total); ++t) {
        for (double fs : {44100.0, 48000.0, 96000.0}) for (int nota : {33, 45, 57, 69, 81}) {
            Motor m; m.prepararSalida(fs); poner(m, 0, Tipo(t));
            const auto pon = [&](int p, float v) { m.ponerParam(0, p, v); };
            // Cada una en su sonido más simple, para medir la nota.
            if (t == int(Tipo::Cobre)) { pon(int(Cobre::Conexion), 1); for (int i = 1; i < 4; ++i) pon(i * 4 + 1, 0); pon(int(Cobre::Vaiven), 0); pon(3, 1); }
            if (t == int(Tipo::Giro)) { pon(int(Giro::Vibrato), 0); pon(int(Giro::Fondo), 0); }
            if (t == int(Tipo::Fibra)) { pon(int(Fibra::Desafinar), 0); pon(int(Fibra::Duracion), 1); pon(int(Fibra::Rigidez), .3f); }
            if (t == int(Tipo::Marea)) { pon(int(Marea::Densidad), 0); pon(int(Marea::Mezcla), 0); pon(int(Marea::Sub), 0); }
            if (t == int(Tipo::Verbo)) { pon(int(Verbo::Humano), 0); pon(int(Verbo::VaivenFondo), 0); pon(int(Verbo::Aire), 0); }
            m.notaOn(0, nota, .8f); auto x = sacar(m, fs, 1.4); const double f0 = 440 * std::pow(2, (nota - 69) / 12.0), c = desviacion(x, fs, f0, size_t(fs * .3), size_t(fs));
            EXIGIR(std::fabs(c) <= 3, "%s nota %d a %.0f Hz: %.1f cents", n[t], nota, fs, c);
        }
        Motor m; poner(m, 0, Tipo(t)); for (int k : {60, 63, 67}) m.notaOn(0, k, .8f);
        auto x = sacar(m, 48000, 2); for (int k : {60, 63, 67}) EXIGIR(energia(x, 48000, 440 * std::pow(2, (k - 69) / 12.0), 2400, 24000) > .003, "%s: falta la nota %d", n[t], k);
        double rms = 0; for (size_t i = 4800; i < 28800; ++i) rms += double(x[i]) * double(x[i]); rms = std::sqrt(rms / 24000);
        std::printf("  %s: acorde con pico %.2f y nivel %.1f dB", n[t], double(pico(x)), 20 * std::log10(rms)); EXIGIR(pico(x) > .1f && pico(x) < .95f, "%s: pico %f", n[t], double(pico(x)));
        for (int k = 30; k < 100; ++k) m.notaOn(0, k, 1); EXIGIR(pico(sacar(m, 48000, .5)) <= 1, "%s: voces robadas", n[t]);
        m.silencio(); sacar(m, 48000, 9); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-3f, "%s queda sonando", n[t]);
        // Lo que gasta con seis notas sostenidas.
        for (int k : {48, 52, 55, 59, 62, 65}) m.notaOn(0, k, .8f); const auto t0 = std::chrono::steady_clock::now(); sacar(m, 48000, 5);
        std::printf(", gasta %.2f %% de un núcleo\n", std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count() * 20);
    }
    // La cuerda dura más con más duración y el arco la mantiene.
    const auto cola = [](float dur, float arco) { Motor m; m.ponerTipo(0, Tipo::Fibra); m.ponerParam(0, int(Fibra::Duracion), dur); m.ponerParam(0, int(Fibra::Arco), arco); m.notaOn(0, 57, .8f); sacar(m, 48000, 3); return pico(sacar(m, 48000, .3)); };
    EXIGIR(cola(.8f, 0) > cola(.3f, 0) * 5, "duración"); EXIGIR(cola(.3f, .8f) > .03f && cola(.3f, .8f) < .9f, "arco: %f", double(cola(.3f, .8f)));
    // El parlante gira: con fondo, el volumen sube y baja.
    Motor g; g.ponerTipo(0, Tipo::Giro); g.ponerParam(0, int(Giro::Velocidad), 1); g.ponerParam(0, int(Giro::Fondo), 1); g.notaOn(0, 69, .8f); sacar(g, 48000, 6); auto x = sacar(g, 48000, 1); float a = 9, b = 0; for (size_t i = 0; i + 480 < x.size(); i += 480) { const float p = pico(x, i, i + 480); a = std::min(a, p); b = std::max(b, p); } EXIGIR(b > a * 1.25f, "no gira: %f %f", double(a), double(b));
}

static void cinta() {
    std::puts("Cinta");
    const auto una = [](Audio a, int raiz = 69) { Zona z; z.grabacion = std::move(a); z.raiz = raiz; return z; };
    const auto arma = [](Motor& m, double fs, std::vector<Zona> z) { m.prepararSalida(fs); m.ponerTipo(0, Tipo::Cinta); m.ponerZonas(0, z); };
    // Afinación e igual volumen en dos octavas hacia cada lado, y nada ajeno.
    for (double fs : {44100.0, 48000.0, 96000.0}) {
        float antes = 0;
        for (int n : {45, 57, 69, 76, 81, 93}) {
            Motor m; arma(m, fs, {una(seno(440, 6))}); m.notaOn(0, n, .8f); const auto x = sacar(m, fs, 1.4); const double f0 = 440 * std::pow(2, (n - 69) / 12.0), c = desviacion(x, fs, f0, size_t(fs * .2), size_t(fs)), e = energia(x, fs, f0, size_t(fs * .2), size_t(fs));
            EXIGIR(std::fabs(c) <= .5, "nota %d a %.0f Hz: %.1f cents", n, fs, c); const float p = pico(x, size_t(fs * .2)); if (antes > 0) EXIGIR(std::fabs(p / antes - 1) < .02f, "nota %d: volumen %f de %f", n, double(p), double(antes)); antes = p;
            double peor = 0; for (double f = 133; f < 20000; f += 97) if (std::fabs(f - f0) > 60) peor = std::max(peor, energia(x, fs, f, size_t(fs * .2), size_t(fs * .5))); EXIGIR(peor < e * 4e-4, "nota %d a %.0f Hz: ajeno a %.1f dB", n, fs, 20 * std::log10(peor / e));
        }
    }
    // Un tono muy agudo llevado más arriba de lo que cabe no debe volver convertido en otra nota.
    { Motor m; Zona z = una(seno(9000, 3)); arma(m, 48000, {z}); m.notaOn(0, 69 + 12, .8f); const auto a = sacar(m, 48000, .5); Motor o; arma(o, 48000, {z}); o.notaOn(0, 69 + 24, .8f); const auto b = sacar(o, 48000, .5); EXIGIR(pico(a, 4800, 20000) > .05f && pico(b, 4800, 20000) < pico(a, 4800, 20000) * .002f, "agudo %f y %f", double(pico(a, 4800, 20000)), double(pico(b, 4800, 20000))); }
    // Bucles: sigue sonando todo lo que haga falta y la unión no se oye, ni siquiera cuando las puntas no calzan.
    for (int tipo : {1, 2}) for (bool calza : {true, false}) {
        Motor m; Zona z = una(seno(440, 1)); z.bucle = tipo; z.bucleA = 8820; z.bucleB = calza ? 8820 + 22050 : 8820 + 22091; z.cruce = calza ? 0.f : .05f; if (tipo == 2 && !calza) continue; arma(m, 48000, {z});
        m.notaOn(0, 69, .8f); const auto x = sacar(m, 48000, 8); const float limpio = filo(x, 2400, 7000), unido = filo(x, 9000, x.size());
        EXIGIR(pico(x, 47 * 8000) > .05f, "bucle %d no sigue", tipo); EXIGIR(unido < limpio * (tipo == 2 ? 80 : 2.5f) + 1e-4f, "bucle %d (%d): %f de %f", tipo, calza, double(unido), double(limpio));
        m.notaOff(0, 69); sacar(m, 48000, 3); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-5f, "bucle %d queda sonando", tipo);
    }
    // Cada tecla y cada fuerza toca lo suyo. Fuera de las zonas, nada.
    {
        Zona a = una(seno(300, 2), 40), b = una(seno(700, 2), 60), c = una(seno(1500, 2), 60); a.desde = 36; a.hasta = 47; b.desde = 48; b.hasta = 72; b.fuerte = 90; c.desde = 48; c.hasta = 72; c.suave = 91;
        const auto suena = [&](int n, float f, double hz) { Motor m; arma(m, 48000, {a, b, c}); m.notaOn(0, n, f); return energia(sacar(m, 48000, .6), 48000, hz, 4800, 20000); };
        EXIGIR(suena(40, .8f, 300) > .02 && suena(40, .8f, 700) < 1e-5 && suena(60, .5f, 700) > .02 && suena(60, .5f, 1500) < 1e-5 && suena(60, 1, 1500) > .02 && suena(60, 1, 700) < 1e-5 && suena(80, .8f, 700) < 1e-6, "zonas mal repartidas");
    }
    // Completa: aunque se suelte la tecla, termina. Una voz: la nueva corta a la anterior.
    { Motor m; arma(m, 48000, {una(seno(440, 1))}); m.ponerParam(0, int(Cinta::Modo), .5f); m.notaOn(0, 69, .8f); sacar(m, 48000, .05); m.notaOff(0, 69); EXIGIR(pico(sacar(m, 48000, .8), 24000) > .05f, "completa se corta"); EXIGIR(pico(sacar(m, 48000, .3), 9600) < 1e-6f, "completa no termina"); }
    { Motor m; arma(m, 48000, {una(seno(440, 3))}); m.ponerParam(0, int(Cinta::Modo), 1); m.notaOn(0, 57, .8f); sacar(m, 48000, .1); m.notaOn(0, 69, .8f); const auto x = sacar(m, 48000, 1); EXIGIR(energia(x, 48000, 440, 4800, 24000) > .02 && energia(x, 48000, 220, 4800, 24000) < 1e-4, "una voz"); }
    // Al revés y recortada: lo que estaba al final suena primero.
    { Motor m; Zona z = una(grabar(1, 48000, 1, [](double t, int) { return t < .5 ? .5 * std::sin(2 * kPi * 500 * t) : .5 * std::sin(2 * kPi * 1200 * t); })); z.alReves = true; arma(m, 48000, {z}); m.notaOn(0, 69, .8f); const auto x = sacar(m, 48000, 1); EXIGIR(energia(x, 48000, 1200, 2400, 16000) > .02 && energia(x, 48000, 500, 2400, 16000) < 1e-3 && energia(x, 48000, 500, 28000, 16000) > .02, "al revés");
      Motor o; z.alReves = false; z.inicio = 24000; arma(o, 48000, {z}); o.notaOn(0, 69, .8f); const auto y = sacar(o, 48000, 1); EXIGIR(energia(y, 48000, 1200, 1000, 16000) > .02 && pico(y, 24200) < 1e-6f, "recorte"); }
    // En estéreo cada lado queda en su lugar, y la anchura en cero los junta.
    { const Audio e = grabar(2, 44100, 2, [](double t, int c) { return .5 * std::sin(2 * kPi * (c ? 900 : 300) * t); }); const auto lados = [&](float ancho) { Motor m; arma(m, 48000, {una(e)}); m.ponerParam(0, int(Cinta::Anchura), ancho); m.notaOn(0, 69, .8f); const auto s = estereo(m, 48000, 1); std::vector<float> l, r; for (size_t i = 0; i < s.size(); i += 2) { l.push_back(s[i]); r.push_back(s[i + 1]); } return std::array{energia(l, 48000, 300, 9600, 24000), energia(l, 48000, 900, 9600, 24000), energia(r, 48000, 300, 9600, 24000)}; };
      const auto a = lados(.5f), b = lados(0); EXIGIR(a[0] > .02 && a[1] < a[0] * .001 && a[2] < a[0] * .001 && std::fabs(b[0] / b[2] - 1) < .01 && b[1] > .01, "estéreo"); }
    // Cambiar las grabaciones mientras suenan, sin parar, no deja nada colgando.
    { Motor m; arma(m, 48000, {una(seno(440, 1))}); const Audio g = seno(440, 1); for (int i = 0; i < 400; ++i) { Zona z = una(i % 7 == 0 ? seno(200 + i, .2) : g); z.bucle = i & 1; z.bucleA = 100 + i * 20; z.bucleB = 30000; m.ponerZonas(0, i % 11 == 5 ? std::vector<Zona>{} : std::vector<Zona>(size_t(1 + i % 5), z)); if (i % 3 == 0) m.notaOn(0, 50 + i % 40, .8f); if (i % 5 == 0) sacar(m, 48000, .004); } m.silencio(); sacar(m, 48000, 3); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-5f, "queda sonando"); }
    // Repetir la tecla alterna las grabaciones, y las de un mismo grupo se cortan entre sí.
    { Motor m; Zona a = una(seno(300, 1)), b = una(seno(700, 1)); a.vueltas = b.vueltas = 2; b.vuelta = 1; arma(m, 48000, {a, b}); for (int i = 0; i < 4; ++i) { m.notaOn(0, 69, .8f); const auto x = sacar(m, 48000, .3); EXIGIR(energia(x, 48000, i % 2 ? 700 : 300, 2400, 9600) > .02 && energia(x, 48000, i % 2 ? 300 : 700, 2400, 9600) < 1e-4, "vuelta %d", i); }
      Motor o; Zona c = una(seno(300, 2), 40), d = una(seno(700, 2), 41); c.desde = c.hasta = 40; d.desde = d.hasta = 41; c.grupo = d.grupo = 1; arma(o, 48000, {c, c, d}); o.notaOn(0, 40, .8f); EXIGIR(pico(sacar(o, 48000, .2), 4800) > .1f, "grupo: capas"); o.notaOn(0, 41, .8f); const auto y = sacar(o, 48000, .4); EXIGIR(energia(y, 48000, 700, 2400, 9600) > .02 && energia(y, 48000, 300, 2400, 9600) < 1e-4, "grupo: no corta"); }
    // Caída dentro del bucle: baja lo pedido y termina sola, aunque la tecla siga puesta.
    { Motor m; Zona z = una(seno(440, 1)); z.bucle = 1; z.bucleA = 11025; z.bucleB = 33075; z.caida = 20; arma(m, 48000, {z}); m.notaOn(0, 69, .8f); sacar(m, 48000, 1.25); const float a = pico(sacar(m, 48000, .1)); sacar(m, 48000, .9); const float b = pico(sacar(m, 48000, .1)); EXIGIR(std::fabs(20 * std::log10(a / b) - 20) < .5f, "caída de %f dB", 20 * std::log10(double(a / b))); sacar(m, 48000, 5); EXIGIR(pico(sacar(m, 48000, .1)) == 0, "no termina"); }
    // Un golpe conserva su pegada: suena desde la primera muestra.
    { Motor m; arma(m, 44100, {una(grabar(.2, 44100, 1, [](double t, int) { return .8 * std::exp(-t * 60) * std::cos(2 * kPi * 100 * t); }))}); m.notaOn(0, 69, 1); const auto x = sacar(m, 44100, .1); size_t en = 0; for (size_t i = 0; i < x.size(); ++i) if (std::fabs(x[i]) > std::fabs(x[en])) en = i; EXIGIR(en < 130, "la pegada llega %zu muestras tarde", en); }
    // Los tres filtros dejan pasar lo suyo, y abrirlos o cerrarlos con la nota puesta no hace clic.
    { const Audio dos = grabar(3, 44100, 1, [](double t, int) { return .25 * std::sin(2 * kPi * 150 * t) + .25 * std::sin(2 * kPi * 6000 * t); });
      const auto mide = [&](float tipo, float corte) { Motor m; arma(m, 48000, {una(dos)}); m.ponerParam(0, int(Cinta::Filtro), tipo); m.ponerParam(0, int(Cinta::Corte), corte); m.notaOn(0, 69, .8f); const auto x = sacar(m, 48000, 1); return std::array{energia(x, 48000, 150, 9600, 24000), energia(x, 48000, 6000, 9600, 24000)}; };
      const auto g = mide(0, .5f), b = mide(.5f, .16f), a = mide(1, .6f); EXIGIR(g[0] > g[1] * 20 && b[0] > b[1] * 8 && a[1] > a[0] * 20, "filtros %f %f %f %f %f %f", g[0], g[1], b[0], b[1], a[0], a[1]);
      Motor m; arma(m, 48000, {una(seno(440, 4))}); m.notaOn(0, 69, .8f); sacar(m, 48000, .2); const float limpio = filo(sacar(m, 48000, .2), 0, 9000); m.ponerParam(0, int(Cinta::Corte), .9f); const float mueve = filo(sacar(m, 48000, .2), 0, 9000); m.ponerParam(0, int(Cinta::Corte), 1); const float vuelve = filo(sacar(m, 48000, .2), 0, 9000); EXIGIR(mueve < limpio * 12 && vuelve < limpio * 12, "clic del filtro: %f %f de %f", double(mueve), double(vuelve), double(limpio)); }
    // El vaivén llega a la altura, al filtro o al volumen.
    { const auto varia = [&](float destino, bool ruido) { Motor m; arma(m, 48000, {una(ruido ? grabar(4, 44100, 1, [a = uint32_t(7)](double, int) mutable { a = a * 1664525u + 1013904223u; return .3 * double(int32_t(a)) * 4.66e-10; }) : seno(440, 4))}); m.ponerParam(0, int(Cinta::VaivenDestino), destino); m.ponerParam(0, int(Cinta::VaivenFondo), 1); m.ponerParam(0, int(Cinta::VaivenRitmo), .6f); m.ponerParam(0, int(Cinta::Corte), .7f); m.notaOn(0, 69, .8f); sacar(m, 48000, .2); const auto x = sacar(m, 48000, 2); double a = 1e9, b = 0; for (size_t i = 0; i + 1920 < x.size(); i += 1920) { double e = 0; for (size_t k = 0; k < 1920; ++k) e += double(x[i + k]) * double(x[i + k]); a = std::min(a, e); b = std::max(b, e); } return b / a; }; EXIGIR(varia(1, false) > 8 && varia(0, false) < 1.3 && varia(.5f, true) > 2, "vaivén: %f %f %f", varia(1, false), varia(0, false), varia(.5f, true)); }
    // Mover un punto de una zona no rehace las demás.
    { Motor m; std::vector<Zona> z; for (int i = 0; i < 24; ++i) { Zona q = una(seno(200 + i, 4)); q.desde = q.hasta = 40 + i; q.raiz = 40 + i; q.bucle = 1; q.bucleA = 20000; q.bucleB = 160000; q.cruce = .1f; z.push_back(q); } m.ponerTipo(0, Tipo::Cinta); const auto mide = [&] { const auto t0 = std::chrono::steady_clock::now(); m.ponerZonas(0, z); return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count(); }; const double todas = mide(); z[3].bucleA += 100; const double una1 = mide(), nada = mide(); std::printf("  preparar 24 zonas: %.0f ms; mover una: %.1f ms; ninguna: %.2f ms\n", todas, una1, nada); EXIGIR(una1 < todas / 4 && nada < todas / 20, "rehace de más"); }
    // Una vez preparada, la grabación original se puede soltar: lo recortado suena igual.
    { Motor m; Zona z = una(seno(440, 1)); z.inicio = 100; std::weak_ptr<const Grabacion> w = z.grabacion; arma(m, 48000, {z}); z.grabacion.reset(); EXIGIR(w.expired(), "retiene la original"); m.notaOn(0, 69, .8f); EXIGIR(energia(sacar(m, 48000, .5), 48000, 440, 4800, 14400) > .02, "no suena sin la original"); }
    // Datos imposibles no rompen nada.
    { Motor m; Zona z; z.desde = 90; z.hasta = -5; z.raiz = 900; z.afinar = NAN; z.volumen = INFINITY; z.inicio = -5; z.fin = 1; z.bucle = 1; z.bucleA = 99999; z.bucleB = 3; m.ponerTipo(0, Tipo::Cinta); m.ponerZonas(0, {z}); z.grabacion = seno(440, .001); for (int k = 0; k < 60; ++k) { z.inicio = k * 7 - 50; z.fin = k * 3; z.bucleB = k; z.bucleA = -k; z.cruce = float(k); z.alReves = k & 1; z.desde = 0; z.hasta = 127; m.ponerZonas(0, {z}); m.notaOn(0, k, 1); sacar(m, 48000, .01); } m.ponerZonas(-1, {}); m.ponerZonas(3, {z}); EXIGIR(crearGrabacion(nullptr, 5, 1, 44100) == nullptr, "grabación vacía"); }
}

static void pulsoGrabado() {
    std::puts("Pulso con grabaciones");
    const auto z = [](int golpe, Audio a) { Zona q; q.grabacion = std::move(a); q.desde = q.hasta = q.raiz = golpe; return q; };
    const auto toca = [](Motor& m, int nota, double seg = .5) { m.notaOn(0, nota, .8f); return sacar(m, 48000, seg); };
    Motor m; m.ponerTipo(0, Tipo::Pulso); m.ponerZonas(0, {z(0, seno(300, .3)), z(5, seno(900, 2))}); for (int i = 0; i < 8; ++i) m.ponerParam(0, i * 4 + int(Pulso::Caida), 1);
    const auto a = toca(m, 36); EXIGIR(energia(a, 48000, 300, 480, 9600) > .02 && pico(a, 15000) < 1e-5f, "bombo grabado: %f y después %f", energia(a, 48000, 300, 480, 9600), double(pico(a, 15000)));
    EXIGIR(pico(toca(m, 38)) > .05f && energia(toca(m, 38), 48000, 300, 480, 9600) < .01, "la caja debe seguir sintetizada");
    // El plato cerrado apaga el abierto, y repetir un golpe no hace clic.
    toca(m, 46, .2); const auto c = toca(m, 42, .3); EXIGIR(energia(c, 48000, 900, 4800, 9600) < .002, "el abierto no se apaga: %f", energia(c, 48000, 900, 4800, 9600)); sacar(m, 48000, 1); toca(m, 46, .1); const float limpio = filo(sacar(m, 48000, .1), 0, 4000); const auto d = toca(m, 46, .1); EXIGIR(filo(d, 300, 4000) < limpio * 3 && pico(d) < .8f, "repetición");
    // Tono, golpe y caída.
    sacar(m, 48000, 3); m.ponerParam(0, int(Pulso::Tono), 1); EXIGIR(energia(toca(m, 36), 48000, 600, 480, 6000) > .02, "tono"); m.ponerParam(0, int(Pulso::Tono), .5f); m.ponerParam(0, int(Pulso::Caida), .2f); EXIGIR(pico(toca(m, 36), 6000) < .01f, "caída"); m.ponerParam(0, int(Pulso::Caida), 1);
    m.ponerParam(0, int(Pulso::Ataque), 1); const float fuerte = pico(toca(m, 36), 0, 700); m.ponerParam(0, int(Pulso::Ataque), 0); const float suave = pico(toca(m, 36), 0, 700); EXIGIR(fuerte > suave * 3, "golpe: %f y %f", double(fuerte), double(suave));
    // Cambiarlas mientras suenan y quitarlas: vuelve a sintetizar.
    for (int i = 0; i < 200; ++i) { m.ponerZonas(0, i % 3 ? std::vector<Zona>{z(i % 8, seno(200 + i, .5))} : std::vector<Zona>{}); m.notaOn(0, 36 + i % 12, .8f); if (i % 4 == 0) sacar(m, 48000, .003); }
    m.ponerZonas(0, {}); sacar(m, 48000, 12); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-4f && pico(toca(m, 36)) > .1f, "no vuelve a sintetizar");
}

static void analisis() {
    std::puts("análisis de grabaciones");
    // La nota de un sonido con armónicos, a varias frecuencias de muestreo, y con su afinación exacta.
    double peor = 0;
    for (double fs : {22050.0, 44100.0, 48000.0, 96000.0}) for (int n = 21; n <= 105; n += 3) {
        const double real = n + (n % 4 - 1.5) * .15, f0 = 440 * std::pow(2, (real - 69) / 12);
        const Audio a = grabar(1.2, fs, 1 + n % 2, [=](double t, int) { double y = 0; for (int k = 1; k <= 12 && k * f0 < fs * .45; ++k) y += std::sin(2 * kPi * k * f0 * t + k) / k * (k % 2 ? 1 : .6); return .3 * y * std::exp(-t * 1.5); });
        const float r = notaDe(a); peor = std::max(peor, std::fabs(double(r) - real)); EXIGIR(std::fabs(double(r) - real) < .06, "nota %.2f a %.0f Hz: dice %.2f", real, fs, double(r));
    }
    std::printf("  la nota se equivoca hasta en %.1f cents\n", peor * 100);
    uint32_t az = 5; const auto ruido = [&] { az = az * 1664525u + 1013904223u; return double(int32_t(az)) * 4.66e-10; };
    EXIGIR(notaDe(grabar(1, 44100, 1, [&](double, int) { return .4 * ruido(); })) < 0 && notaDe(grabar(1, 44100, 1, [](double, int) { return 0.; })) < 0 && notaDe(nullptr) < 0, "encuentra nota en el ruido");
    // Golpes: ni uno más ni uno menos, y cada uno en su lugar.
    const double en[] = {.1, .35, .6, .74, 1.1, 1.6, 1.75, 2.2}; double seg = 0;
    const Audio g = grabar(3, 44100, 2, [&](double t, int) { double y = .02 * std::sin(2 * kPi * 80 * t); int k = 0; for (double q : en) { if (t >= q) y += (k % 2 ? ruido() * std::exp(-(t - q) * 40) * .5 : std::sin(2 * kPi * 120 * (t - q)) * std::exp(-(t - q) * 15) * .7); ++k; } return y; });
    const auto o = golpesDe(g, .5f); EXIGIR(o.size() == 8, "encontró %zu golpes de 8", o.size()); for (size_t i = 0; i < std::min<size_t>(8, o.size()); ++i) { seg = std::max(seg, std::fabs(double(o[i]) / 44100 - en[i])); EXIGIR(std::fabs(double(o[i]) / 44100 - en[i]) < .004, "golpe %zu en %.4f y no en %.4f", i, double(o[i]) / 44100, en[i]); }
    EXIGIR(golpesDe(seno(440, 2)).size() <= 1, "un tono parejo tiene golpes"); std::printf("  los golpes se equivocan hasta en %.1f ms\n", seg * 1000);
    // Bucle de un tono con vibrato y un ataque distinto: la unión no se debe oír.
    const Audio v = grabar(4, 44100, 1, [&](double t, int) { double y = 0; for (int k = 1; k <= 8; ++k) y += std::sin(k * (2 * kPi * 220 * t + .35 * std::sin(2 * kPi * 5.3 * t))) / k; return .25 * y * std::min(1., t * 8) * (t > 3.7 ? (4 - t) / .3 : 1) + (t < .08 ? ruido() * .2 : 0); });
    const Vuelta b = buscarBucle(v); EXIGIR(b.b > b.a + 17640 && b.parecido > .95f && b.a > 8000 && b.b < 44100 * 38 / 10, "bucle de %zu a %zu, parecido %.3f", b.a, b.b, double(b.parecido));
    Zona z; z.grabacion = v; z.raiz = 57; z.bucle = 1; z.bucleA = int64_t(b.a); z.bucleB = int64_t(b.b); z.cruce = b.cruce; Motor m; m.prepararSalida(44100); m.ponerTipo(0, Tipo::Cinta); m.ponerZonas(0, {z}); m.notaOn(0, 57, .8f); sacar(m, 44100, .5); const auto y = sacar(m, 44100, 12);
    const float limpio = filo(y, 0, 20000), todo = filo(y, 20000, y.size()); EXIGIR(todo < limpio * 1.6f, "la unión se oye: %f de %f", double(todo), double(limpio)); std::printf("  bucle de %.2f s, parecido %.3f\n", double(b.b - b.a) / 44100, double(b.parecido));
    EXIGIR(buscarBucle(grabar(.03, 44100, 1, [](double, int) { return .5; })).b == 0 && buscarBucle(nullptr).b == 0, "bucle en algo muy corto");
    // Silencios, volumen y dibujo.
    const Audio s = grabar(1, 48000, 2, [](double t, int c) { return t > .2 && t < .7 ? (c ? -.6 : .3) * std::cos(2 * kPi * 500 * t) : 0; }); const Tramo t = sinSilencio(s); EXIGIR(std::fabs(double(t.desde) - 9600) < 100 && std::fabs(double(t.hasta) - 33600) < 600, "silencios: %zu a %zu", t.desde, t.hasta);
    float d[20]; dibujar(s, 0, 0, 10, d); EXIGIR(std::fabs(picoDe(s) - .6f) < .001f && picoDe(s, 40000) == 0 && d[0] == 0 && d[1] == 0 && d[8] < -.55f && d[9] > .55f && d[18] == 0, "dibujo %f %f", double(d[8]), double(d[9]));
    const Ficha f = fichaDe(s); EXIGIR(f.canales == 2 && f.cuadros == 48000 && f.frecuencia == 48000, "ficha");
    // De a trozos queda lo mismo que de una vez.
    { std::vector<float> x(20000); for (size_t i = 0; i < x.size(); ++i) x[i] = float(std::sin(double(i) * .03)); size_t en = 0; const auto leer = [&](float* b, size_t n) { n = std::min({n, size_t(777), 10000 - en}); std::copy_n(x.data() + en * 2, n * 2, b); en += n; return n; };
      const Audio p = juntarGrabacion(leer, 2, 44100, 1000000), q = crearGrabacion(x.data(), 10000, 2, 44100); std::array<float, 64> u, w; dibujar(p, 0, 0, 32, u.data()); dibujar(q, 0, 0, 32, w.data()); EXIGIR(fichaDe(p).cuadros == 10000 && fichaDe(p).canales == 2 && u == w, "de a trozos"); en = 0; EXIGIR(fichaDe(juntarGrabacion(leer, 2, 44100, 5000)).cuadros == 5000 && !juntarGrabacion([](float*, size_t) { return size_t(0); }, 1, 44100, 100), "máximo"); }
    // Trozos imposibles.
    for (size_t i : {size_t(0), size_t(5), size_t(47999), size_t(90000)}) for (size_t j : {size_t(0), size_t(1), size_t(6), size_t(200), size_t(90000)}) { notaDe(s, i, j); golpesDe(s, 1, i, j); buscarBucle(s, i, j); picoDe(s, i, j); dibujar(s, i, j, 10, d); }
}

static void formulas() {
    std::puts("fórmulas");
    Motor m; m.ponerTipo(0, Tipo::Pixel);
    for (const char* s : {"t", "t&a", "(t*3>>2)|t>>4", "t&128?255:0", "sin(t)+sin(t*2)>>1", "rnd(t>>3)", "t<a?255:0", "-t", "~t^b", "!(t&64)*255", "t%(c+1)", "((t>>1)&(t<<1))|n", " t * ( 5 & t >> 7 ) "}) EXIGIR(m.ponerFormulas(0, s, "t") == -1, "no entiende %s", s);
    for (const char* s : {"", "t+", "(t", "t)", "hola", "t 5", "sin t", "t??1", "1:2", "t&&"}) EXIGIR(m.ponerFormulas(0, s, "t") >= 0, "aceptó %s", s);
    EXIGIR(m.ponerFormulas(0, "t", "t+") >= 1000, "error en la segunda"); std::string larga(4000, '('), suma = "t"; for (int i = 0; i < 200; ++i) suma += "+t"; EXIGIR(m.ponerFormulas(0, larga, "t") >= 0 && m.ponerFormulas(0, suma, "t") >= 0, "sin límite");
    // Prioridades como en C, y nada que rompa al dividir por cero o desplazar de más.
    const auto suena = [](const char* s) { Motor q; q.ponerTipo(0, Tipo::Pixel); q.ponerParam(0, int(Pixel::Muestreo), 1); q.ponerFormulas(0, s, "0"); q.notaOn(0, 45, .8f); return sacar(q, 48000, .2); };
    const auto igual = [&](const char* s, const char* t) { const auto x = suena(s), y = suena(t); float d = 0; for (size_t i = 0; i < x.size(); ++i) d = std::max(d, std::fabs(x[i] - y[i])); return d < 1e-6f; };
    EXIGIR(igual("t&3+4", "t&7") && igual("t*2+1", "1+2*t") && igual("t>>1&127", "(t>>1)&127") && igual("t|1&2", "t") && igual("t&255?t:9", "(t&255)?t:9") && !igual("t", "t*2"), "prioridades");
    for (const char* s : {"t/0", "t%0", "t<<99", "t>>(0-1)", "(0-2147483647-1)/(0-1)", "(0-2147483647-1)%(0-1)", "t*t*t*t*2147483647"}) suena(s);
    uint32_t r = 7; const char letras[] = "tabcn0123456789+-*/%&|^<>=!~?:() sinrd"; for (int k = 0; k < 30000; ++k) { std::string s; r = r * 1664525u + 1013904223u; const int l = int(r >> 24) % 24; for (int i = 0; i < l; ++i) { r = r * 1664525u + 1013904223u; s += letras[(r >> 20) % (sizeof(letras) - 1)]; } if (m.ponerFormulas(0, s, "t") == -1) { m.notaOn(0, 60, 1); sacar(m, 48000, .002); } }
    // A otra máquina no le hace nada.
    m.ponerTipo(1, Tipo::Prisma); m.ponerFormulas(1, "t", "t"); m.ponerFormulas(99, "t", "t"); sacar(m, 48000, .01);
}

static void limpieza() {
    std::puts("limpieza");
    const double fs = 48000;
    // Los ecos y las salas de un efecto siguen después de que la máquina calla, y terminan.
    for (Efecto e : {Efecto::Retardo, Efecto::Sala, Efecto::Vinilo}) {
        Motor m; m.ponerTipo(0, Tipo::Pulso); m.ponerParam(0, int(Canal::Efecto1), float(e) / 100); m.ponerParam(0, int(Canal::Efecto1) + 1, e == Efecto::Retardo ? 4 / 7.f : .6f); m.ponerParam(0, int(Canal::Efecto1) + 2, .75f); m.ponerParam(0, int(Canal::Efecto1) + 4, .6f);
        m.notaOn(0, 37, 1); const auto x = sacar(m, fs, 25); const float sigue = pico(x, 72000, 110000), fin = pico(x, 24 * 48000);
        EXIGIR(sigue > (e == Efecto::Vinilo ? 1e-6f : 1e-3f), "efecto %d se corta: %f", int(e), double(sigue)); EXIGIR(fin < 1e-4f, "efecto %d no termina: %f", int(e), double(fin));
    }
    // Un eco de medio compás a 40 BPM cae a los tres segundos justos.
    {
        Motor m; m.ponerTempo(40); m.ponerTipo(0, Tipo::Pulso); m.ponerParam(0, int(Canal::Efecto1), int(Efecto::Retardo) / 100.f); m.ponerParam(0, int(Canal::Efecto1) + 1, 1); m.ponerParam(0, int(Canal::Efecto1) + 4, 1); m.notaOn(0, 37, 1);
        const auto x = sacar(m, fs, 4); size_t i = 96000; while (i < x.size() && std::fabs(x[i]) < .01f) ++i;
        EXIGIR(std::fabs(double(i) - 144000) < 200, "eco en %zu", i);
    }
    // Repetir una nota, robar voces o soltar no agrega clics.
    for (Tipo t : {Tipo::Acida, Tipo::Prisma, Tipo::Velo, Tipo::Cobre, Tipo::Giro, Tipo::Marea}) {
        const int n = t == Tipo::Acida ? 36 : 60; auto arma = [&](Motor& m) { m.ponerTipo(0, t); if (t == Tipo::Giro) m.ponerParam(0, int(Giro::Clic), 0); };
        Motor a; arma(a); a.notaOn(0, n, 1); const auto x = sacar(a, fs, 1); const float natural = std::max(filo(x, 0, 4800), filo(x, 24000, 48000));
        Motor b; arma(b); b.notaOn(0, n, 1); sacar(b, fs, .5); b.notaOff(0, n); sacar(b, fs, .001); b.notaOn(0, n, .3f); const float repite = filo(sacar(b, fs, .1), 8, 4800);
        EXIGIR(repite < natural * 2.5f + 2e-3f, "máquina %d, repetir: %f de %f", int(t), double(repite), double(natural));
        if (t == Tipo::Acida) continue;
        Motor c; arma(c); for (int i = 0; i < 8; ++i) c.notaOn(0, 48 + i * 2, 1); sacar(c, fs, .7); c.notaOn(0, 64, .1f); const float roba = filo(sacar(c, fs, .05), 8, 2400);
        Motor d; arma(d); for (int i = 0; i < 8; ++i) d.notaOn(0, 48 + i * 2, 1); sacar(d, fs, .7); const float antes = filo(sacar(d, fs, .05), 8, 2400);
        EXIGIR(roba < antes * 2 + natural * 1.5f + 2e-3f, "máquina %d, robar: %f de %f", int(t), double(roba), double(antes));
    }
    // Sin corriente continua, y con los dos lados parejos.
    for (int t = 1; t < int(Tipo::Total); ++t) {
        if (Tipo(t) == Tipo::Pulso) continue;
        Motor m; poner(m, 0, Tipo(t)); for (int n : {48, 55, 64}) m.notaOn(0, n, .9f); estereo(m, fs, .2); const auto s = estereo(m, fs, 1.5); double l = 0, r = 0, el = 0, er = 0;
        for (size_t i = 0; i < s.size(); i += 2) { l += s[i]; r += s[i + 1]; el += s[i] * s[i]; er += s[i + 1] * s[i + 1]; }
        const double k = double(s.size() / 2), vl = std::sqrt(el / k), vr = std::sqrt(er / k); EXIGIR(std::fabs(l / k) < vl * .03 && std::fabs(r / k) < vr * .03, "máquina %d: continua %f %f de %f", t, l / k, r / k, vl);
        EXIGIR(std::fabs(20 * std::log10(vl / vr)) < 2, "máquina %d: %.1f dB entre lados", t, 20 * std::log10(vl / vr));
    }
    // Notas muy agudas: nada importante fuera de los armónicos.
    for (Tipo t : {Tipo::Prisma, Tipo::Marea, Tipo::Cobre}) for (int n : {84, 96, 103}) {
        Motor m; m.ponerTipo(0, t);
        if (t == Tipo::Prisma) for (auto [p, v] : {std::pair{Prisma::Mezcla, 0.f}, {Prisma::Corte, 1.f}, {Prisma::Envolvente, 0.f}, {Prisma::Sosten, 1.f}, {Prisma::Desafinar, 0.f}}) m.ponerParam(0, int(p), v);
        if (t == Tipo::Marea) for (auto [p, v] : {std::pair{Marea::Mezcla, 0.f}, {Marea::Sub, 0.f}, {Marea::Corte, 1.f}, {Marea::Envolvente, 0.f}, {Marea::Sosten, 1.f}}) m.ponerParam(0, int(p), v);
        if (t == Tipo::Cobre) { m.ponerParam(0, int(Cobre::Conexion), 0); m.ponerParam(0, int(Cobre::Vaiven), 0); m.ponerParam(0, int(Cobre::Realimentacion), 0); m.ponerParam(0, int(Cobre::Anchura), 0); for (int o = 0; o < 4; ++o) { m.ponerParam(0, o * 4, o == 0 ? 2 / 15.f : 1); m.ponerParam(0, o * 4 + 1, o < 2 ? .8f : 0); m.ponerParam(0, o * 4 + 3, 1); } }
        m.notaOn(0, n, 1); const auto x = sacar(m, fs, 2); const double f0 = 440 * std::pow(2, (n - 69) / 12.0), base = [&] { double b = 0; for (int k = 1; k * f0 < 18000; ++k) b = std::max(b, energia(x, fs, k * f0 * (t == Tipo::Cobre && k > 1 ? 1.0011 : 1), 40000, 4096)); return b; }(); double peor = 0;
        for (double f = f0 * .37; f < 18000; f += 41) { const double r = std::fmod(f + f0 / 2, f0) - f0 / 2; if (std::fabs(r) > std::max(25.0, f0 * .07)) peor = std::max(peor, energia(x, fs, f, 40000, 16384)); }
        EXIGIR(peor < base * (t == Tipo::Cobre ? 0.02 : 0.0015), "máquina %d, nota %d: ajeno a %.1f dB", int(t), n, 20 * std::log10(peor / base));
    }
    // Más notas a la vez de las que caben: al detener no queda ninguna.
    {
        Motor m; m.ponerTipo(0, Tipo::Giro); Patron p; p.compases = 8; for (int i = 0; i < 100; ++i) p.notas.push_back({float(i) * .25f, 90, 20 + i, .5f}); m.ponerPatron(0, p); m.tocar(); sacar(m, fs, 4); m.detener(); sacar(m, fs, 3);
        EXIGIR(pico(sacar(m, fs, .2)) < 1e-5f, "quedan teclas abajo");
    }
    // Muchas máquinas fuertes: el final no pasa de uno ni se recorta.
    {
        Motor m; for (int i = 0; i < 14; ++i) { m.ponerTipo(i, Tipo::Marea); m.ponerParam(i, int(Marea::Volumen), 1); m.ponerParam(i, int(Canal::Volumen), 1); for (int n : {48, 55, 60}) m.notaOn(i, n, 1); }
        const auto x = sacar(m, fs, 2); size_t topa = 0; for (float y : x) topa += std::fabs(y) >= .9799f; EXIGIR(pico(x) <= .9801f && pico(x) > .7f && topa < x.size() / 50, "pico %f, %zu recortadas", double(pico(x)), topa);
    }
}

static void automatizacion() {
    std::puts("automatización");
    Motor m; limpio(m, 1); m.ponerTempo(120); Patron p; p.compases = 1; p.notas = {{0, 16, 45, .8f}}; for (int i = 0; i < 16; ++i) p.puntos.push_back({float(i), int(Canal::Volumen), i < 8 ? 0.f : .75f});
    m.ponerPatron(0, p); m.tocar(); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .3)) < 1e-3f, "debía callar"); sacar(m, 48000, .3); EXIGIR(m.leerVivo(0, int(Canal::Volumen)) == .75f, "valor vivo"); EXIGIR(pico(sacar(m, 48000, .3)) > .05f, "debía sonar"); sacar(m, 48000, .8); EXIGIR(m.leerVivo(0, int(Canal::Volumen)) == 0.f, "segunda vuelta %f", double(m.leerVivo(0, int(Canal::Volumen))));
    EXIGIR(m.leerParam(0, int(Canal::Volumen)) == .75f, "lo elegido no cambia"); m.detener(); sacar(m, 48000, .01); EXIGIR(m.leerVivo(0, int(Canal::Volumen)) == .75f, "al detener vuelve");
    // Partir en medio de una canción toma el último valor; quitar la curva lo devuelve.
    m.ponerCancion(true); p.compases = 40; p.puntos = {{0, 0, .1f}, {100, 0, .9f}, {400, 0, .2f}}; m.ponerPatron(0, p); m.tocar(200); sacar(m, 48000, .01); EXIGIR(m.leerVivo(0, 0) == .9f, "persigue: %f", double(m.leerVivo(0, 0)));
    m.ponerZona(192, 208, true); m.ponerPatron(0, p); sacar(m, 48000, 3); EXIGIR(m.leerVivo(0, 0) == .9f, "vuelta"); p.puntos.clear(); m.ponerPatron(0, p); sacar(m, 48000, .01); EXIGIR(m.leerVivo(0, 0) == 1.f, "sin curva: %f", double(m.leerVivo(0, 0)));
    p.puntos = {{NAN, 0, 1}, {1, 999, 1}, {1, -1, 1}, {1, 0, NAN}, {1e9f, 0, 1}}; m.ponerPatron(0, p); sacar(m, 48000, 1);
}

static void rendimiento() {
    {
        // Una canción importada exigente: batería, bajo y ocho pistas de acordes.
        Motor m; Patron a, b; for (int i = 0; i < 16; i += 4) for (int n : {48, 52, 55, 59}) a.notas.push_back({float(i), 3.9f, n, .8f}); for (int i = 0; i < 16; ++i) { b.notas.push_back({float(i), 1, 42, .8f}); if (i % 4 == 0) b.notas.push_back({float(i), 1, i % 8 ? 38 : 36, 1}); }
        m.ponerTipo(0, Tipo::Pulso); m.ponerPatron(0, b); m.ponerPatron(1, a); for (int i = 2; i < 10; ++i) { m.ponerTipo(i, Tipo::Prisma); m.ponerPatron(i, a); m.ponerParam(i, int(Canal::Espacio), .5f); m.ponerParam(i, int(Canal::Eco), .4f); }
        m.tocar(); const auto t = std::chrono::steady_clock::now(); sacar(m, 48000, 10);
        std::printf("rendimiento: canción de 10 pistas usa %.1f %% de un núcleo\n", std::chrono::duration<double>(std::chrono::steady_clock::now() - t).count() * 10);
    }
    Motor m; Patron p; for (int i = 0; i < 16; ++i) p.notas.push_back({float(i), 1.2f, 36 + i % 12, .9f});
    for (int i = 0; i < 14; ++i) m.ponerPatron(i, p);
    m.tocar(); const auto t = std::chrono::steady_clock::now(); sacar(m, 48000, 10);
    std::printf("rendimiento: 14 máquinas usan %.1f %% de un núcleo\n", std::chrono::duration<double>(std::chrono::steady_clock::now() - t).count() * 10);
}

// Una posición apenas antes de una muestra se redondea a la muestra misma: no debe leer más allá de los filtros.
static void lecturaJusta() {
    std::puts("lectura de grabaciones en el borde entre muestras");
    std::vector<float> x(400); for (size_t i = 0; i < x.size(); ++i) x[i] = float(std::sin(double(i) * 0.05));
    const auto g = Grabacion::crear(x.data(), x.size(), 1, 48000); Lector l; float peor = 0;
    for (const double paso : {1.0, 1.15, 1.35, 1.6, 1.99}) {
        l.velocidad(*g, paso);
        for (int k = 20; k < 380; ++k) for (const double antes : {1e-9, 1e-12}) { float a, b, c; l.leer(*g, k - antes, a, c); l.leer(*g, k, b, c); peor = std::max(peor, std::fabs(a - b)); }
    }
    EXIGIR(peor < 1e-4f, "salta %f", double(peor));
}

// Verbo: sílabas, afinación con las tres fuentes, y que nada quede sonando.
static void verbo() {
    std::puts("Verbo");
    const auto corta = [](const char* t) { std::string r; for (const auto& q : leerLetra(t)) { if (!r.empty()) r += '|'; r += q.texto; } return r; };
    for (const auto& [t, bien] : std::vector<std::pair<const char*, const char*>>{{"transporte construcción", "trans|por|te|cons|truc|ción"}, {"Murciélago Uruguay", "Mur|cié|la|go|U|ru|guay"}, {"examen pingüino", "e|xa|men|pin|güi|no"}, {"te'amo glo_ria", "te'a|mo|glo|_|ria"}, {"país búho", "pa|ís|bú|ho"}, {" ¿...? ", ""}})
        EXIGIR(corta(t) == bien, "\"%s\" se cortó %s", t, corta(t).c_str());
    const int F = int(Verbo::Fuente); const auto nuda = [](Motor& m) { m.ponerParam(0, int(Verbo::Humano), 0); m.ponerParam(0, int(Verbo::VaivenFondo), 0); m.ponerParam(0, int(Verbo::Aire), 0); };
    for (double fs : {44100.0, 48000.0, 96000.0}) for (int n : {45, 57, 69}) {
        Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Verbo); nuda(m); m.ponerLetra(0, "la"); m.notaOn(0, n, .8f); const auto x = sacar(m, fs, 1.4);
        const double c = desviacion(x, fs, 440 * std::pow(2, (n - 69) / 12.0), size_t(fs * .4), size_t(fs * .9)); EXIGIR(std::fabs(c) <= 3, "Verbo, nota %d a %.0f Hz: %.1f cents", n, fs, c);
    }
    // Una voz de juguete: tres golpes de un tono con silencio entre ellos son tres sílabas.
    std::vector<float> v(48000 * 2, 0.f); for (int k = 0; k < 3; ++k) for (int i = 0; i < 14400; ++i) { double y = 0; for (int h = 1; h < 30; ++h) y += std::sin(2 * kPi * 140 * h * i / 48000) / h; v[size_t(4800 + k * 28800 + i)] = float(.3 * y * std::sin(kPi * i / 14400)); }
    const Audio voz = crearGrabacion(v.data(), v.size(), 1, 48000); const auto e = estudiarVoz(voz);
    EXIGIR(e->silabas.size() == 3, "encontró %d sílabas y eran 3", int(e->silabas.size())); for (size_t k = 0; k < std::min<size_t>(3, e->silabas.size()); ++k) EXIGIR(std::abs(e->silabas[k].sosten - (50 + int(k) * 120)) <= 6, "la vocal %d quedó en %d", int(k), e->silabas[k].sosten);
    EXIGIR(estudiarVoz(nullptr)->silabas.empty(), "sin voz no hay sílabas"); { std::vector<float> nada(20000, 0.f); EXIGIR(estudiarVoz(crearGrabacion(nada.data(), nada.size(), 1, 44100))->silabas.empty(), "el silencio no tiene sílabas"); }
    { Motor m; m.prepararSalida(48000); m.ponerTipo(0, Tipo::Verbo); nuda(m); m.ponerParam(0, F, .5f); m.ponerVoz(0, voz); m.notaOn(0, 57, .8f); auto x = sacar(m, 48000, 2); const double c = desviacion(x, 48000, 220, 28800, 48000);
      EXIGIR(std::fabs(c) <= 3, "con la voz grabada: %.1f cents", c); EXIGIR(pico(x, 72000) > .02f, "la vocal no se sostuvo"); m.notaOff(0, 57); x = sacar(m, 48000, 3); EXIGIR(pico(x, 96000) < 1e-4f, "la voz grabada quedó sonando"); }
    // Con otra máquina: suena cuando ella suena y calla cuando ella calla, también si está antes o después.
    for (int otra : {1, 5}) for (int yo : {0, 6}) { Motor m; m.prepararSalida(48000); m.ponerTipo(yo, Tipo::Verbo); m.ponerParam(yo, F, 1); m.ponerParam(yo, int(Verbo::Oido), float(otra) / 13); m.ponerTipo(otra, Tipo::Prisma); m.ponerParam(otra, int(Canal::Mudo), 1);
      m.notaOn(yo, 45, .8f); auto x = sacar(m, 48000, .6); const float solo = pico(x, 0); m.notaOn(otra, 57, .9f); x = sacar(m, 48000, .8); const float junto = pico(x, 9600); m.notaOff(otra, 57); sacar(m, 48000, 4); x = sacar(m, 48000, .5);
      EXIGIR(solo < 1e-4f, "suena %.4f sin que la otra toque", solo); EXIGIR(junto > .02f, "no oye a la otra: %.4f", junto); EXIGIR(pico(x, 0) < 1e-3f, "sigue %.4f después de la otra", pico(x, 0)); }
    // En modo frase, una nota dice la línea entera y la siguiente dice la otra: la segunda termina en "s" y la primera no.
    { Motor m; m.prepararSalida(48000); m.ponerTipo(0, Tipo::Verbo); m.ponerParam(0, int(Verbo::Modo), 1); m.ponerLetra(0, "luna mia\nsisisisisi"); const auto agudo = [&](const std::vector<float>& x) { double s = 0; float a = 0; for (float y : x) { s += double((y - a) * (y - a)); a = y; } double t = 1e-9; for (float y : x) t += double(y * y); return s / t; };
      m.notaOn(0, 48, .8f); const double una = agudo(sacar(m, 48000, 1.2)); m.notaOff(0, 48); sacar(m, 48000, 1); m.notaOn(0, 48, .8f); const double otra = agudo(sacar(m, 48000, 1.2)); m.notaOff(0, 48); sacar(m, 48000, 4); m.notaOn(0, 48, .8f); const double vuelve = agudo(sacar(m, 48000, 1.2));
      EXIGIR(otra > una * 2 && vuelve < otra / 2, "las líneas no avanzan: %.4f, %.4f, %.4f", una, otra, vuelve); }
    // Cambiar la letra, la voz y la fuente mientras canta no lo rompe, y al soltar se calla.
    { Motor m; m.prepararSalida(48000); m.ponerTipo(0, Tipo::Verbo); for (int i = 0; i < 300; ++i) { if (i % 3 == 0) m.ponerLetra(0, i % 2 ? "sol y mar" : "extraordinario"); if (i % 7 == 0) m.ponerVoz(0, i % 2 ? voz : nullptr); m.ponerParam(0, F, float(i % 3) / 2); m.ponerParam(0, int(Verbo::Modo), float(i / 5 % 2)); m.notaOn(0, 50 + i % 20, .7f); const auto x = sacar(m, 48000, .03); for (float y : x) if (!std::isfinite(y) || std::fabs(y) > 1.01f) { EXIGIR(false, "se salió en la vuelta %d", i); break; } if (i % 2) m.notaOff(0, 50 + (i - 1) % 20); }
      for (int n = 50; n < 70; ++n) m.notaOff(0, n); sacar(m, 48000, 3); EXIGIR(pico(sacar(m, 48000, .3), 0) < 1e-4f, "quedó una nota sonando"); }
}

static void trama() {
    std::puts("Trama");
    const auto pon = [](Montaje& m, int lugar, Modulo t) { m.modulos[size_t(lugar)] = int(t); };
    const auto une = [](Montaje& m, int de, int sale, int a, int entra) { m.cables[size_t(a)][size_t(entra)] = de * 4 + sale; };
    const auto perilla = [](Motor& m, int lugar, int k, float v) { m.ponerParam(0, lugar * kPerillas + k, v); };
    // Cada fuente afina, en todas las frecuencias de muestreo.
    for (double fs : {44100.0, 48000.0, 96000.0}) for (Modulo t : {Modulo::Oscilador, Modulo::Enjambre, Modulo::Cuerda}) for (int sale = 0; sale < (t == Modulo::Oscilador ? 4 : 1); ++sale) for (int nota : {33, 45, 57, 69, 81}) {
        Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Trama); Montaje q; pon(q, 0, t); une(q, 0, sale, kLugares, 0); m.ponerMontaje(0, q);
        if (t == Modulo::Enjambre) { perilla(m, 0, 2, 0); perilla(m, 0, 3, 0); } if (t == Modulo::Cuerda) { perilla(m, 0, 1, 1); perilla(m, 0, 2, .8f); perilla(m, 0, 3, 1); }
        m.notaOn(0, nota, .8f); const auto x = sacar(m, fs, 1.4); const double f0 = 440 * std::pow(2, (nota - 69) / 12.0), c = desviacion(x, fs, f0, size_t(fs * .3), size_t(fs));
        EXIGIR(std::fabs(c) <= 3, "módulo %d salida %d nota %d a %.0f Hz: %.1f cents", int(t), sale, nota, fs, c);
    }
    // Cada módulo, alimentado por todos lados: suena algo distinto de cero en alguna salida, no se dispara, y al soltar se calla.
    for (int t = 1; t < int(Modulo::Total); ++t) for (int sale = 0; sale < 3; ++sale) {
        Motor m; m.ponerTipo(0, Tipo::Trama); Montaje q; pon(q, 0, Modulo::Oscilador); pon(q, 1, Modulo::Ruido); pon(q, 2, Modulo::Vaiven); pon(q, 3, Modulo(t)); pon(q, 4, Modulo::Nivel);
        une(q, 0, 0, 3, 0); une(q, 1, 0, 3, 1); une(q, 2, 1, 3, 2); une(q, 0, 0, 4, 0); une(q, 3, sale, 4, 2); if (t >= int(Modulo::Envolvente) && t <= int(Modulo::Secuencia)) { q.cables[3].fill(-1); une(q, 4, 0, kLugares, 0); } else une(q, 3, sale, kLugares, 0); m.ponerMontaje(0, q);
        for (int k = 0; k < 6; ++k) perilla(m, 3, k, t == int(Modulo::Golpe) ? .3f : .6f);
        m.notaOn(0, 57, .9f); const auto x = sacar(m, 48000, 1); EXIGIR(sale > 0 || pico(x) > .003f, "módulo %d mudo", t); EXIGIR(pico(x) <= 1, "módulo %d se pasa", t); m.notaOff(0, 57); sacar(m, 48000, 14); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-3f, "módulo %d queda sonando", t);
    }
    // Un círculo que se alimenta a sí mismo satura, pero no revienta ni queda pegado.
    { Motor m; m.ponerTipo(0, Tipo::Trama); Montaje q; pon(q, 0, Modulo::Mezcla); pon(q, 1, Modulo::Filtro); pon(q, 2, Modulo::Oscilador); une(q, 2, 0, 0, 0); une(q, 1, 0, 0, 1); une(q, 0, 0, 1, 0); une(q, 1, 1, 2, 1); une(q, 0, 0, kLugares, 0); m.ponerMontaje(0, q); for (int k = 0; k < 12; ++k) perilla(m, k / 6, k % 6, 1); for (int n : {40, 52, 64, 76}) m.notaOn(0, n, 1); const auto x = sacar(m, 48000, 2); EXIGIR(pico(x) > .1f && pico(x) <= 1, "círculo %f", double(pico(x))); m.silencio(); sacar(m, 48000, 14); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-3f, "el círculo queda sonando"); }
    // Mover un cable con la nota apretada no chasquea ni corta el sonido.
    { Motor m; m.ponerTipo(0, Tipo::Trama); Montaje q; pon(q, 0, Modulo::Oscilador); une(q, 0, 3, kLugares, 0); m.ponerMontaje(0, q); m.notaOn(0, 45, .9f); sacar(m, 48000, .5); const auto a = sacar(m, 48000, .1); float paso = 0; for (size_t i = 1; i < a.size(); ++i) paso = std::max(paso, std::fabs(a[i] - a[i - 1]));
      float peor = 0; std::vector<float> y; for (int v = 0; v < 12; ++v) { q.cables[size_t(kLugares)][0] = v % 2 ? 3 : 2; m.ponerMontaje(0, q); const auto b = sacar(m, 48000, .0313); y.insert(y.end(), b.begin(), b.end()); } for (size_t i = 1; i < y.size(); ++i) peor = std::max(peor, std::fabs(y[i] - y[i - 1]));
      EXIGIR(peor < paso * 2.5f && pico(y) > pico(a) * .6f, "al cambiar un cable salta %f, y la onda %f", double(peor), double(paso)); }
    // La secuencia va con el tempo: seis alturas, una por semicorchea.
    { Motor m; m.ponerTipo(0, Tipo::Trama); m.ponerTempo(120); Montaje q; pon(q, 0, Modulo::Secuencia); pon(q, 1, Modulo::Oscilador); une(q, 0, 0, 1, 0); une(q, 1, 3, kLugares, 0); m.ponerMontaje(0, q); const int st[] = {0, 12, -12, 7, 0, 5}; for (int k = 0; k < 6; ++k) perilla(m, 0, k, float(st[k] + 12) / 24.f); for (int k = 0; k < 3; ++k) perilla(m, 1, k, .5f); sacar(m, 48000, .1); m.notaOn(0, 60, .8f); const auto x = sacar(m, 48000, 1.5);
      for (int k = 0; k < 12; ++k) { const double f = 440 * std::pow(2, (60 + st[k % 6] - 69) / 12.0); const size_t a = size_t((k * .125 + .02) * 48000), b = 4700; double mejor = 0, otra = 0; for (int s : {-12, 0, 5, 7, 12}) { const double g = 440 * std::pow(2, (60 + s - 69) / 12.0), n = energia(x, 48000, g, a, b); if (std::fabs(g - f) < .1) mejor = n; else otra = std::max(otra, n); } EXIGIR(mejor > otra * 2, "paso %d de la secuencia: %f contra %f", k, mejor, otra); } }
    // Una sola voz: liga, y al soltar vuelve a la nota que sigue apretada.
    { Motor m; m.ponerTipo(0, Tipo::Trama); Montaje q; pon(q, 0, Modulo::Oscilador); une(q, 0, 3, kLugares, 0); m.ponerMontaje(0, q); m.ponerParam(0, int(Trama::Voces), 1); const auto suena = [&](int n) { sacar(m, 48000, .05); const auto x = sacar(m, 48000, .3); return std::fabs(desviacion(x, 48000, 440 * std::pow(2, (n - 69) / 12.0), 0, 14000)) < 3; };
      m.notaOn(0, 60, .8f); EXIGIR(suena(60), "una voz"); m.notaOn(0, 67, .8f); EXIGIR(suena(67), "liga"); m.notaOff(0, 67); EXIGIR(suena(60), "vuelve"); m.notaOff(0, 60); sacar(m, 48000, 14); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-4f, "se calla"); }
    // El arpegio toca el acorde de a una nota, en orden y a tempo, y se calla al soltar.
    { const auto arma = [&](Motor& m, float orden, float octavas, float largo) { m.ponerTipo(0, Tipo::Trama); m.ponerTempo(120); Montaje q; pon(q, 0, Modulo::Oscilador); pon(q, 5, Modulo::Arpegio); une(q, 0, 3, kLugares, 0); m.ponerMontaje(0, q); m.ponerParam(0, int(Trama::Soltar), 0); const float v[] = {.1f, orden, octavas, largo, 0, 1}; for (int k = 0; k < 6; ++k) perilla(m, 5, k, v[k]); sacar(m, 48000, .1); };
      const auto cual = [&](const std::vector<float>& x, size_t a) { double mejor = 0; int nota = -1; for (int n = 48; n < 90; ++n) { const double y = energia(x, 48000, 440 * std::pow(2, (n - 69) / 12.0), a, 3600); if (y > mejor) { mejor = y; nota = n; } } return nota; };
      const std::vector<std::vector<int>> espera = {{60, 64, 67, 72, 76, 79, 60, 64}, {79, 76, 72, 67, 64, 60, 79, 76}, {60, 64, 67, 72, 76, 79, 76, 72}};
      for (size_t o = 0; o < 3; ++o) { Motor m; arma(m, float(o) / 5.f, 1 / 3.f, .7f); for (int n : {67, 60, 64}) m.notaOn(0, n, .9f); const auto x = sacar(m, 48000, 1.1); for (size_t k = 0; k < 8; ++k) { const int n = cual(x, size_t((double(k) * .125 + .004) * 48000)); EXIGIR(n == espera[o][k], "arpegio %zu, paso %zu: %d en vez de %d", o, k, n, espera[o][k]); }
        for (int n : {67, 60, 64}) m.notaOff(0, n); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .3)) < 1e-3f, "el arpegio %zu sigue al soltar", o); }
      { Motor m; arma(m, .8f, 0, .7f); for (int n : {67, 60, 64}) m.notaOn(0, n, .9f); const auto x = sacar(m, 48000, .5); const int ve[] = {67, 60, 64}; for (size_t k = 0; k < 3; ++k) EXIGIR(cual(x, size_t((double(k) * .125 + .004) * 48000)) == ve[k], "como se toca, paso %zu", k); }
      // Dentro de un patrón cae justo en la rejilla, aunque la nota empiece entre dos pasos.
      { Motor m; arma(m, 0, 0, .5f); Patron p; p.compases = 1; for (int n : {60, 64, 67}) p.notas.push_back({0, 15.9f, n, .9f}); m.ponerPatron(0, p); m.tocar(); const auto x = sacar(m, 48000, 4); for (size_t k = 0; k < 32; ++k) { const int n = cual(x, size_t((double(k) * .125 + .004) * 48000)), v[] = {60, 64, 67}; EXIGIR(n == v[(k % 16) % 3], "patrón, paso %zu: %d", k, n); } m.detener(); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .3)) < 1e-3f, "el arpegio sigue al detener"); }
      // Quitarlo con las teclas apretadas no deja notas pegadas.
      { Motor m; arma(m, 0, 0, 1); for (int n : {60, 64}) m.notaOn(0, n, .9f); sacar(m, 48000, .3); Montaje q; pon(q, 0, Modulo::Oscilador); une(q, 0, 3, kLugares, 0); m.ponerMontaje(0, q); sacar(m, 48000, .5); EXIGIR(pico(sacar(m, 48000, .2)) < 1e-3f, "quedó pegada"); m.notaOff(0, 60); m.notaOff(0, 64); m.notaOn(0, 72, .9f); EXIGIR(pico(sacar(m, 48000, .2)) > .05f, "vuelve a tocar normal"); } }
    // Lo que gasta un montaje completo con todas las voces.
    { Motor m; m.ponerTipo(0, Tipo::Trama); Montaje q; const Modulo t[] = {Modulo::Oscilador, Modulo::Oscilador, Modulo::Enjambre, Modulo::Mezcla, Modulo::Escalera, Modulo::Filtro, Modulo::Pliegue, Modulo::Eco, Modulo::Envolvente, Modulo::Envolvente, Modulo::Vaiven, Modulo::Nivel}; for (int i = 0; i < 12; ++i) pon(q, i, t[i]);
      une(q, 10, 0, 0, 1); une(q, 0, 0, 3, 0); une(q, 1, 1, 3, 1); une(q, 2, 0, 3, 2); une(q, 3, 0, 4, 0); une(q, 8, 0, 4, 1); une(q, 4, 0, 5, 0); une(q, 10, 0, 5, 1); une(q, 5, 0, 6, 0); une(q, 6, 0, 11, 0); une(q, 9, 0, 11, 2); une(q, 11, 0, 7, 0); une(q, 7, 0, kLugares, 0); m.ponerMontaje(0, q); for (int n : {48, 52, 55, 59, 62, 65}) m.notaOn(0, n, .8f);
      const auto t0 = std::chrono::steady_clock::now(); sacar(m, 48000, 5); std::printf("  doce módulos y seis voces: %.1f %% de un núcleo\n", std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count() * 20); }
}

static void compases() {
    std::puts("compases");
    const double fs = 48000; const float bpm = 120; const double paso = 15.0 / 120 * fs;
    for (int c : {12, 16, 20, 28}) {
        Motor m; m.prepararSalida(fs); limpio(m, 1); m.ponerTempo(bpm); m.ponerCompas(c);
        Patron p; p.pasos = c; p.notas = {{0, 0.5f, 60, 0.8f}, {float(c - 1), 4, 60, 0.8f}, {float(c), 1, 60, 1}}; m.ponerPatron(0, p); m.tocar();
        auto x = sacar(m, fs, paso * c * 3.4 / fs);
        std::vector<double> ini; size_t callado = 100000;
        for (size_t i = 0; i < x.size(); ++i) { if (std::fabs(x[i]) > 0.004f) { if (callado > 600) ini.push_back(double(i) / paso); callado = 0; } else ++callado; }
        // La primera, y después una por vuelta: la última del patrón queda pegada a la que sigue.
        EXIGIR(ini.size() == 4, "%d pasos: %zu comienzos", c, ini.size());
        for (size_t k = 1; k < ini.size(); ++k) EXIGIR(std::fabs(ini[k] - (double(k) * c - 1)) < .1, "%d pasos: vuelta %zu en %f", c, k, ini[k]);
        // El metrónomo marca más agudo el comienzo de cada compás.
        Motor q; q.prepararSalida(fs); q.ponerTempo(bpm); q.ponerCompas(c); q.ponerMetronomo(true, 1); q.tocar();
        auto y = sacar(q, fs, paso * c * 2 / fs);
        for (int k = 0; k < c * 2 / 4; ++k) { const size_t a = size_t(k * 4 * paso) + 20; const bool uno = k * 4 % c == 0; EXIGIR((energia(y, fs, 1900, a, 900) > energia(y, fs, 1300, a, 900)) == uno, "%d pasos, pulso %d", c, k); }
    }
}

static void salidaFinal() {
    std::puts("salida final");
    const double fs = 48000;
    auto tono = [&](double hz, int par, float v, float centro = 0.5f) {
        Motor m; m.prepararSalida(fs); limpio(m, 1); m.ponerParam(0, int(Acida::Volumen), .3f);
        if (par) m.ponerParam(kMaster, par, v);
        m.ponerParam(kMaster, int(Master::EqFrecuencia), centro);
        const int n = int(std::lround(69 + 12 * std::log2(hz / 440))); m.notaOn(0, n, .8f); auto x = sacar(m, fs, 1.4);
        return energia(x, fs, 440 * std::pow(2, (n - 69) / 12.0), 30000, 32768);
    };
    auto db = [&](double hz, Master p, float v, float centro = 0.5f) { return 20 * std::log10(tono(hz, int(p), v, centro) / tono(hz, 0, 0)); };
    const double g = db(65, Master::EqGraves, 1), g2 = db(1500, Master::EqGraves, 1), m1 = db(1100, Master::EqMedios, 1), m2 = db(300, Master::EqMedios, 1, .12f), m3 = db(1100, Master::EqMedios, 1, .12f);
    std::printf("  graves %+.1f dB en 65 Hz y %+.1f en 1500; medios %+.1f en su centro, %+.1f corrido a 300 y %+.1f donde ya no está\n", g, g2, m1, m2, m3);
    EXIGIR(g > 9 && std::fabs(g2) < 2 && m1 > 10 && m2 > 10 && m3 < 5, "ecualizador");
    // Plano y apagado no cambian ni una muestra.
    auto igual = [&](bool toca) { Motor m; m.prepararSalida(fs); if (toca) { m.ponerParam(kMaster, int(Master::EqGraves), .5f); m.ponerParam(kMaster, int(Master::LimFuerza), .9f); m.ponerParam(0, int(Canal::Ancho), .5f); } m.notaOn(0, 45, 1); return sacar(m, fs, .5); };
    EXIGIR(igual(false) == igual(true), "apagado cambia el sonido");
    // El limitador sube lo suave y nunca pasa del techo, que después baja con el volumen.
    auto lim = [&](float fuerza, float techo) { Motor m; m.prepararSalida(fs); for (int i = 0; i < 4; ++i) { m.ponerTipo(i, Tipo::Marea); m.notaOn(i, 40 + 7 * i, 1); } m.ponerParam(kMaster, int(Master::Volumen), 1 / std::sqrt(1.4f)); m.ponerParam(kMaster, int(Master::LimEncendido), 1); m.ponerParam(kMaster, int(Master::LimFuerza), fuerza); m.ponerParam(kMaster, int(Master::LimTecho), techo); return sacar(m, fs, 2); };
    auto rms = [](const std::vector<float>& x) { double s = 0; for (size_t i = x.size() / 4; i < x.size(); ++i) s += double(x[i]) * double(x[i]); return std::sqrt(s / double(x.size() * 3 / 4)); };
    const auto a = lim(0, .5f), b = lim(.8f, .5f); EXIGIR(pico(b, 9600) <= .551f && rms(b) > rms(a) * 1.15, "pico %.3f, de %.3f a %.3f", double(pico(b, 9600)), rms(a), rms(b));
}

static void anchura() {
    std::puts("anchura");
    const double fs = 48000; const int n = 48000;
    auto suena = [&](float v) { Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Marea); m.ponerParam(0, int(Canal::Ancho), v); m.notaOn(0, 48, .8f); std::vector<float> x(size_t(n) * 2); m.render(x.data(), n); return x; };
    double lado[3], medio[3]; const float vv[3] = {0, .5f, 1};
    for (int k = 0; k < 3; ++k) { const auto x = suena(vv[k]); double s = 0, m = 0; for (size_t i = size_t(n) / 2; i < size_t(n); ++i) { const double l = double(x[i * 2]), r = double(x[i * 2 + 1]); s += (l - r) * (l - r); m += (l + r) * (l + r); } lado[k] = std::sqrt(s); medio[k] = std::sqrt(m); }
    std::printf("  lados: %.1f, %.1f y %.1f\n", lado[0], lado[1], lado[2]);
    EXIGIR(lado[0] < lado[1] * .01 && lado[2] > lado[1] * 1.6, "no abre ni cierra"); EXIGIR(std::fabs(medio[0] / medio[1] - 1) < .01 && std::fabs(medio[2] / medio[1] - 1) < .01, "cambia lo que se oye en un parlante");
    // Algo igual en los dos lados también se abre, y al callar no deja restos.
    Motor m; m.prepararSalida(fs); limpio(m, 1); m.ponerParam(0, int(Canal::Ancho), 1); m.notaOn(0, 60, .8f); std::vector<float> x(size_t(n) * 2); m.render(x.data(), n); double s = 0; for (size_t i = 0; i < size_t(n); ++i) s = std::max(s, double(std::fabs(x[i * 2] - x[i * 2 + 1]))); EXIGIR(s > .02, "mono no se abre: %f", s);
    m.notaOff(0, 60); sacar(m, fs, 4); EXIGIR(pico(sacar(m, fs, .1)) < 1e-5f, "queda sonando");
}

static void escalaYTransporte() {
    std::puts("escala y transporte");
    Motor m; m.prepararSalida(48000); m.ponerTipo(0, Tipo::Marea); std::vector<float> b(256); Evento e; std::vector<std::pair<int, int>> v;
    auto lee = [&] { m.render(b.data(), 128); v.clear(); while (m.leerEvento(e)) v.push_back({int(e.tipo), e.a}); return v; };
    using V = std::vector<std::pair<int, int>>;
    m.ponerEscala(0, 0xAB5);  // do mayor
    m.notaOn(0, 61, 1); EXIGIR(lee() == V({{1, 60}}), "do sostenido no va al do");
    m.notaOn(0, 60, 1); lee(); m.notaOff(0, 60); EXIGIR(lee().empty(), "se apagó con otra tecla abajo"); m.notaOff(0, 61); EXIGIR(lee() == V({{2, 60}}), "no se apagó");
    m.notaOn(0, 61, 1, true); EXIGIR(lee() == V({{1, 61}}), "la nota libre se corrió"); m.notaOff(0, 61); lee();
    // Si cambia la escala con la tecla abajo, se apaga la que sonaba.
    const uint8_t on[] = {0x90, 66, 100}, off[] = {0x80, 66, 0}; m.midi(on, 3); EXIGIR(lee() == V({{1, 65}}), "el controlador no sigue la escala"); m.ponerEscala(0, 0xFFF); m.midi(off, 3); EXIGIR(lee() == V({{2, 65}}), "quedó colgada");
    sacar(m, 48000, 6); EXIGIR(pico(sacar(m, 48000, .1)) < 1e-4f, "sigue sonando");
    // Botones: mensajes de tiempo real, MMC, y un control asignado.
    const uint8_t t[] = {0xFA, 0xFC, 0xF0, 0x7F, 0x00, 0x06, 0x02, 0xF7, 0xF0, 0x7F, 0x7F, 0x06, 0x01, 0xF7, 0xF0, 0x7F, 0x01, 0x06, 0x06, 0xF7, 0xF0, 0x7E, 0x01, 0x06, 0x02, 0xF7, 0xF0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 0xF8, 0xF7};
    m.midi(t, sizeof t); EXIGIR(lee() == V({{7, 0}, {7, 1}, {7, 0}, {7, 1}, {7, 2}}), "%zu avisos", v.size());
    m.aprender(kTransporte, 2); const uint8_t cc[] = {0xB0, 41, 127}; m.midi(cc, 3); lee(); EXIGIR(v == V({{4, 41}, {3, 41}}), "no aprende el botón"); m.midi(cc, 3); m.render(b.data(), 128); EXIGIR(m.leerEvento(e) && e.param == kTransporte * kParams + 2, "destino %d", e.param);
}

// Cambiar de máquina mientras suena no puede tocar lo que lleva la canción, muestra por muestra.
static void cambiarDeMaquina() {
    std::puts("cambiar de máquina");
    const double fs = 48000;
    for (int t = 1; t <= 12; ++t) {
        auto suena = [&](bool cambia) {
            Motor m; m.prepararSalida(fs); m.ponerTempo(120);
            for (int i = 0; i < 2; ++i) { m.ponerTipo(i, Tipo(t)); Patron p; p.compases = 2; p.notas = {{0, 30, 48 + i * 7, .8f}, {4, 20, 55 + i * 7, .7f}, {9, 3, 60, .7f}}; m.ponerPatron(i, p); }
            m.pistaMidi(0); m.tocar(); std::vector<float> x(size_t(fs) * 2 * 3), b(960 * 2);
            for (int k = 0; k < 150; ++k) {
                if (cambia && k % 7 == 3) { m.soltarTeclas(); m.pistaMidi((k / 7) % 2 ? 0 : 1); }
                m.render(b.data(), 960); std::copy(b.begin(), b.end(), x.begin() + k * 1920);
            }
            return x;
        };
        EXIGIR(suena(false) == suena(true), "la máquina %d se corta", t);
    }
    // Lo tocado a mano sí se apaga, y la nota que lleva la canción sigue aunque se haya tocado encima.
    Motor m; m.prepararSalida(fs); m.ponerTipo(0, Tipo::Marea); m.ponerTipo(1, Tipo::Marea); m.pistaMidi(0);
    m.notaOn(0, 60, 1); const uint8_t on[] = {0xB0, 64, 127, 0x90, 64, 100, 0x80, 64, 0}; m.midi(on, sizeof on); sacar(m, fs, .5); m.pistaMidi(1); sacar(m, fs, 8); EXIGIR(pico(sacar(m, fs, .1)) < 1e-4f, "quedó pegada una tecla");
    m.notaOn(1, 60, 1); sacar(m, fs, .3); m.soltarTeclas(); sacar(m, fs, 8); EXIGIR(pico(sacar(m, fs, .1)) < 1e-4f, "no se soltaron las teclas");
    Patron p; p.compases = 8; p.notas = {{0, 127, 60, .8f}}; m.ponerPatron(1, p); m.tocar(); sacar(m, fs, .5); m.notaOn(1, 60, .8f); sacar(m, fs, .2); m.soltarTeclas(); sacar(m, fs, 3); EXIGIR(pico(sacar(m, fs, .2)) > .01f, "se cortó la nota de la canción");
}

// Con cada bombo bajan las máquinas que lo piden, y las demás suenan igual que siempre.
static void bombeo() {
    std::puts("bombeo");
    const double fs = 48000;
    auto suena = [&](float baja, float vuelta, bool mudo, bool antes) {
        const int b = antes ? 0 : 1, l = 1 - b;
        Motor m; m.prepararSalida(fs); m.ponerTempo(120); m.ponerTipo(b, Tipo::Pulso); m.ponerTipo(l, Tipo::Giro);
        Patron p; p.notas = {{0, 1, 36, 1}, {8, 1, 36, 1}, {4, 1, 38, 1}}; m.ponerPatron(b, p); m.ponerParam(b, int(Canal::Volumen), 0); if (mudo) m.ponerParam(b, int(Canal::Mudo), 1);
        Patron q; q.compases = 4; q.notas = {{0, 64, 60, .8f}}; m.ponerPatron(l, q); m.ponerParam(l, int(Canal::Bombeo), baja); m.ponerParam(l, int(Canal::BombeoVuelta), vuelta);
        m.tocar(); return sacar(m, fs, 2);
    };
    // El bombo cae en 0 y 1 segundos.
    auto en = [&](const std::vector<float>& x, double a, double b) { return pico(x, size_t(a * fs), size_t(b * fs)); };
    const auto nada = suena(0, .5f, false, true), todo = suena(1, .5f, false, true), medio = suena(.5f, .5f, false, true);
    EXIGIR(en(todo, 1.012, 1.022) < en(nada, 1.012, 1.022) * .12f, "no baja: %f de %f", double(en(todo, 1.012, 1.022)), double(en(nada, 1.012, 1.022)));
    EXIGIR(en(medio, 1.012, 1.022) > en(nada, 1.012, 1.022) * .4f && en(medio, 1.012, 1.022) < en(nada, 1.012, 1.022) * .65f, "a la mitad no baja la mitad");
    EXIGIR(std::fabs(en(todo, 1.3, 1.45) - en(nada, 1.3, 1.45)) < 1e-3f, "no vuelve");
    EXIGIR(en(todo, 1.51, 1.53) > en(nada, 1.51, 1.53) * .95f, "baja con la caja");
    EXIGIR(en(suena(1, 1, false, true), 1.2, 1.22) < en(nada, 1.2, 1.22) * .5f, "la vuelta lenta no es más lenta");
    EXIGIR(suena(1, .5f, true, true) == suena(0, .5f, true, true), "bombea con la batería en silencio");
    EXIGIR(suena(0, .1f, false, true) == nada, "cambia sin bombeo");
    EXIGIR(en(suena(1, .5f, false, false), 1.012, 1.022) < en(nada, 1.012, 1.022) * .12f, "depende del orden de las máquinas");
}

// Un golpe apretado se repite en su rejilla, y se detiene al soltarlo.
static void repeticion() {
    std::puts("repetición de golpes");
    const double fs = 48000; Evento e;
    auto golpes = [&](Motor& m, double s) { std::vector<double> v; std::vector<float> b(256); for (int i = 0; i < int(fs * s) / 128; ++i) { m.render(b.data(), 128); while (m.leerEvento(e)) if (e.tipo == TipoEvento::NotaOn && e.a == 38) v.push_back(e.posicion); } return v; };
    Motor m; m.prepararSalida(fs); m.ponerTempo(120); m.ponerTipo(0, Tipo::Pulso); m.ponerTipo(1, Tipo::Marea);
    m.notaOn(0, 38, 1); EXIGIR(golpes(m, 1).size() == 1, "se repite sin pedirlo"); m.notaOff(0, 38);
    m.ponerRepeticion(1);  // semicorcheas a 120: ocho por segundo
    m.notaOn(0, 38, 1); auto v = golpes(m, 1.02); EXIGIR(v.size() == 9, "detenida: %zu golpes", v.size()); m.notaOff(0, 38); EXIGIR(golpes(m, 1).empty(), "sigue después de soltar");
    // Con la canción andando caen justo en la rejilla, y el primero no se dobla.
    for (float paso : {2.f, 1.f, .5f, 4 / 3.f, 2 / 3.f}) {
        m.ponerRepeticion(paso); m.tocar(); golpes(m, .11); m.notaOn(0, 38, 1); v = golpes(m, 1.5); m.notaOff(0, 38); m.detener(); golpes(m, .1);
        bool bien = v.size() >= 3; for (size_t i = 1; i < v.size(); ++i) { const double k = v[i] / double(paso); bien = bien && std::fabs(k - std::round(k)) < 1e-4; if (i > 1) bien = bien && std::fabs(v[i] - v[i - 1] - double(paso)) < 1e-4; }
        EXIGIR(bien && std::fabs(double(v.size()) - 12 / double(paso)) <= 2, "rejilla de %f: %zu golpes", double(paso), v.size());
    }
    // La fuerza sigue al dedo, y las otras máquinas no repiten.
    m.ponerRepeticion(1); m.notaOn(0, 38, 1); m.presion(0, 38, .3f); float f = 1; std::vector<float> b(256); for (int i = 0; i < 200; ++i) { m.render(b.data(), 128); while (m.leerEvento(e)) if (e.tipo == TipoEvento::NotaOn) f = e.b; }
    EXIGIR(std::fabs(f - .3f) < 1e-6f, "la fuerza no cambia: %f", double(f)); m.soltarTeclas(); EXIGIR(golpes(m, 1).empty(), "sigue al soltar todo");
    m.notaOn(1, 38, 1); EXIGIR(golpes(m, 1).size() == 1, "repite una máquina que no es Pulso"); m.notaOff(1, 38);
    m.notaOn(0, 38, 1); m.ponerRepeticion(0); golpes(m, .1); EXIGIR(golpes(m, 1).empty(), "sigue al apagarla");
}

static void sonoridad() {
    for (const double fs : {44100.0, 48000.0}) {
        auroralab::Sonoridad s; s.preparar(fs);
        for (int i = 0; i < int(fs * 4); ++i) { const float v = 0.1f * float(std::sin(2 * 3.14159265358979 * 997 * i / fs)); s.paso(v, v); }
        EXIGIR(std::fabs(s.lufs() + 20.0f) < 0.3f, "un tono de -20 en los dos lados mide -20 LUFS: %f", double(s.lufs()));
        for (int i = 0; i < int(fs * 4); ++i) s.paso(0, 0);
        EXIGIR(s.lufs() == auroralab::Sonoridad::kSilencio, "el silencio: %f", double(s.lufs()));
    }
    Motor m; limpio(m, 1); Patron p; p.notas = {{0, 16, 60, .8f}}; m.ponerPatron(0, p); m.tocar(); sacar(m, 48000, 3.5);
    EXIGIR(m.sonoridad() > -50 && m.sonoridad() < 0, "la salida: %f", double(m.sonoridad()));
}

static void suerte() {
    const auto cuenta = [](float s) {
        Motor m; limpio(m, 1); Patron p; p.notas = {{0, .5f, 60, .8f, -1, s}}; m.ponerPatron(0, p); m.ponerTempo(120); m.tocar();
        const auto x = sacar(m, 48000, 63.9); size_t n = 0, callado = 100000; for (float v : x) { if (std::fabs(v) > 0.004f) { if (callado > 600) ++n; callado = 0; } else ++callado; } return n;
    };
    EXIGIR(cuenta(1) == 32, "siempre: %zu", cuenta(1));
    EXIGIR(cuenta(0) == 0, "nunca");
    const auto media = cuenta(.5f);
    EXIGIR(media > 7 && media < 25, "a medias: %zu", media);
    EXIGIR(cuenta(.5f) == media, "cada Tocar repite lo mismo");
}

int main() {
    std::setvbuf(stdout, nullptr, _IONBF, 0);  // si algo se cae, que se vea hasta dónde llegó
    trama(); verbo(); afinacion(); aliasing(); ritmo(); extremos(); ligado(); entradaMidi(); pedal(); grabacion(); pulso(); prisma(); velo(); nuevas(); cinta(); lecturaJusta(); pulsoGrabado(); analisis(); formulas(); efectos(); limpieza(); automatizacion(); mezcla(); cancion(); controlesPorPista(); compases(); salidaFinal(); anchura(); escalaYTransporte(); cambiarDeMaquina(); bombeo(); repeticion(); suerte(); sonoridad(); hilos(); rendimiento();
    std::printf(fallas ? "%d fallas\n" : "todo en orden\n", fallas);
    return fallas ? 1 : 0;
}
