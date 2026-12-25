// El motor de AuroraLab para el navegador. Se usa desde un AudioWorklet.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "auroralab/Engine.h"

using namespace auroralab;

static Motor& m() { static Motor x; return x; }
static float salida[2 * 1024];
static float vista[1024];
static float notas[4 * 256];

#define WEB(nombre) extern "C" __attribute__((export_name(#nombre)))

WEB(preparar) void preparar(float fs) { m().prepararSalida(fs); }
WEB(render) float* render(int n) { m().render(salida, n); return salida; }
WEB(param) void param(int p, float v) { m().ponerParam(0, p, v); }
WEB(bufferNotas) float* bufferNotas() { return notas; }
WEB(patron) void patron(int compases, int n) {
    Patron p;
    p.compases = compases;
    for (int i = 0; i < n && i < 256; ++i) p.notas.push_back({notas[4 * i], notas[4 * i + 1], int(notas[4 * i + 2]), notas[4 * i + 3]});
    m().ponerPatron(0, p);
}
WEB(tempo) void tempo(float v) { m().ponerTempo(v); }
WEB(tocar) void tocar() { m().tocar(); }
WEB(detener) void detener() { m().detener(); }
WEB(notaOn) void notaOn(int n, float f) { m().notaOn(0, n, f); }
WEB(notaOff) void notaOff(int n) { m().notaOff(0, n); }
WEB(posicion) double posicion() { return m().posicion(); }
WEB(nivel) float nivel() { return m().nivelSalida(); }
WEB(onda) float* onda(int n) { m().onda(vista, n); return vista; }
