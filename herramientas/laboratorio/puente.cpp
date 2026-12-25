// Puente en C para manejar el motor desde Python. Lo compila laboratorio.py.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "Efectos.h"
#include "Insertos.h"
#include "auroralab/Engine.h"

using namespace auroralab;

extern "C" {
Motor* m_crear(double fs) { auto* m = new Motor(); m->prepararSalida(fs); return m; }
void m_borrar(Motor* m) { delete m; }
void m_tipo(Motor* m, int p, int t) { m->ponerTipo(p, Tipo(t)); }
void m_param(Motor* m, int p, int i, float v) { m->ponerParam(p, i, v); }
int m_formulas(Motor* m, int p, const char* a, const char* b) { return m->ponerFormulas(p, a, b); }
void m_on(Motor* m, int p, int n, float f) { m->notaOn(p, n, f); }
void m_off(Motor* m, int p, int n) { m->notaOff(p, n); }
void m_render(Motor* m, float* x, int n) { m->render(x, n); }
void m_tempo(Motor* m, float b) { m->ponerTempo(b); }
void m_tocar(Motor* m, double d) { m->tocar(d); }
void m_detener(Motor* m) { m->detener(); }
void m_silencio(Motor* m) { m->silencio(); }
void m_patron(Motor* m, int p, int compases, const float* n, int k, const float* q, int j) {
    Patron t; t.compases = compases;
    for (int i = 0; i < k; ++i) t.notas.push_back({n[4 * i], n[4 * i + 1], int(n[4 * i + 2]), n[4 * i + 3]});
    for (int i = 0; i < j; ++i) t.puntos.push_back({q[3 * i], int(q[3 * i + 1]), q[3 * i + 2]});
    m->ponerPatron(p, t);
}

// Un efecto suelto, con cualquier sonido de entrada.
void efecto(double fs, int tipo, const float* p, float* o, int n, const float* x, int nx) {
    auto e = std::make_unique<Inserto>(); e->preparar(fs); e->poner(0, float(tipo) / 100); for (int i = 0; i < 4; ++i) e->poner(1 + i, p[i]); e->poner(5, 1);
    for (int i = 0; i < int(fs / 5); ++i) { float l = 0, r = 0; e->paso(l, r); }
    for (int i = 0; i < n; ++i) { float l = i < nx ? x[2 * i] : 0, r = i < nx ? x[2 * i + 1] : 0; e->paso(l, r); o[2 * i] = l; o[2 * i + 1] = r; }
}
void espacio(double fs, float tam, float dis, float apa, float* o, int n, const float* x, int nx) {
    Espacio e; e.mezcla = 1; e.preparar(fs); e.poner(tam, dis, apa); e.preparar(fs);
    for (int i = 0; i < n; ++i) { float l = 0, r = 0; e.paso(i < nx ? x[2 * i] : 0, i < nx ? x[2 * i + 1] : 0, l, r); o[2 * i] = l; o[2 * i + 1] = r; }
}
}
