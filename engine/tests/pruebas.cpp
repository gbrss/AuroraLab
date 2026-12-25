// Pruebas del motor: miden el audio que sale, no solo que no falle.
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <limits>
#include <thread>
#include <vector>

#include "auroralab/Engine.h"

using namespace auroralab;

static constexpr double kPi = 3.14159265358979323846;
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
        Motor m; m.prepararSalida(fs); m.ponerVolumen(1); m.ponerMetronomo(true, 1);
        for (int v = 0; v < 400; ++v) {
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
        m.detener(); m.silencio(); for (int p = 0; p < 14; ++p) m.ponerParam(p, int(Acida::Resonancia), 0.3f);
        sacar(m, fs, 1); auto x = sacar(m, fs, .2); EXIGIR(pico(x) < 1e-4f, "queda sonando: %f", double(pico(x)));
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
    m.aprender(int(Acida::Corte)); const uint8_t cc[] = {0xB0, 74, 127}; m.midi(cc, 3); leer();
    EXIGIR(ev.size() == 2 && ev[0].tipo == TipoEvento::Aprendido && ev[0].a == 74 && ev[0].param == 0, "aprender");
    EXIGIR(m.leerParam(0, 0) == 1.f, "valor %f", double(m.leerParam(0, 0)));
    const uint8_t cc2[] = {0xB3, 74, 0}; m.midi(cc2, 3); leer(); EXIGIR(m.leerParam(0, 0) == 0.f, "segundo giro");
    m.asignarControl(74, -1); m.midi(cc, 3); leer(); EXIGIR(m.leerParam(0, 0) == 0.f, "soltar");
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
    for (int i = 0; i < 20000; ++i) { m.ponerPatron(i % 14, p); m.ponerParam(i % 14, i % kParams, float(i % 100) / 100); Evento e; while (m.leerEvento(e)) {} float o[256]; m.onda(o, 256); if (i % 64 == 0) std::this_thread::sleep_for(std::chrono::microseconds(200)); }
    fin = true; a.join(); c.join();
}

static void rendimiento() {
    Motor m; Patron p; for (int i = 0; i < 16; ++i) p.notas.push_back({float(i), 1.2f, 36 + i % 12, .9f});
    for (int i = 0; i < 14; ++i) m.ponerPatron(i, p);
    m.tocar(); const auto t = std::chrono::steady_clock::now(); sacar(m, 48000, 10);
    std::printf("rendimiento: 14 máquinas usan %.1f %% de un núcleo\n", std::chrono::duration<double>(std::chrono::steady_clock::now() - t).count() * 10);
}

int main() {
    afinacion(); aliasing(); ritmo(); extremos(); ligado(); entradaMidi(); grabacion(); hilos(); rendimiento();
    std::printf(fallas ? "%d fallas\n" : "todo en orden\n", fallas);
    return fallas ? 1 : 0;
}
