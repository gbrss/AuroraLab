// El motor de AuroraLab para el navegador. Se usa desde un AudioWorklet.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "auroralab/Engine.h"
#include <string>

using namespace auroralab;

static Motor& m() { static Motor x; return x; }
static float salida[2 * 1024];
static float vista[1024];
static float notas[4 * 256];
static char texto[4096];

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

// Varias máquinas a la vez, y la letra de Verbo. Cada nota trae además su sílaba, en el lugar 5.
static float notasDe[5 * 256];
static std::string silabas;
WEB(maquina) void maquina(int pista, int tipo) { m().ponerTipo(pista, Tipo(tipo)); }
WEB(paramDe) void paramDe(int pista, int p, float v) { m().ponerParam(pista, p, v); }
WEB(bufferNotasDe) float* bufferNotasDe() { return notasDe; }
WEB(patronDe) void patronDe(int pista, int compases, int n) {
    Patron p;
    p.compases = compases;
    for (int i = 0; i < n && i < 256; ++i) p.notas.push_back({notasDe[5 * i], notasDe[5 * i + 1], int(notasDe[5 * i + 2]), notasDe[5 * i + 3], int(notasDe[5 * i + 4])});
    m().ponerPatron(pista, p);
}
WEB(bufferTexto) char* bufferTexto() { return texto; }
// Escribe la letra y deja en el mismo lugar sus sílabas, una por línea. Devuelve cuántos bytes ocupan.
WEB(letra) int letra(int pista, int n) {
    const std::string t(texto, size_t(n < int(sizeof texto) ? n : int(sizeof texto)));
    m().ponerLetra(pista, t);
    silabas = silabasDe(t);
    const int k = silabas.size() < sizeof texto ? int(silabas.size()) : int(sizeof texto);
    for (int i = 0; i < k; ++i) texto[i] = silabas[size_t(i)];
    return k;
}
