// Qué hay en una grabación: su nota, sus golpes, un buen bucle y su dibujo. Todo esto se
// calcula fuera del hilo de audio.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "auroralab/Engine.h"

namespace auroralab {

struct Ficha { double frecuencia = 0; size_t cuadros = 0; int canales = 0; };
Ficha fichaDe(const Audio& a);

// Entre qué cuadros hay sonido, sin los silencios de las puntas.
struct Tramo { size_t desde = 0, hasta = 0; };
Tramo sinSilencio(const Audio& a);

// Nota MIDI con decimales (69 es el la de 440 Hz), o -1 si no hay una altura clara. En todas,
// "hasta" en cero significa hasta el final.
float notaDe(const Audio& a, size_t desde = 0, size_t hasta = 0);

// Dónde empieza cada golpe. La sensibilidad va de 0 a 1.
std::vector<size_t> golpesDe(const Audio& a, float sensibilidad = 0.5f, size_t desde = 0, size_t hasta = 0);

// El par de puntos que mejor calzan para repetir sin que se note, y los segundos de cruce que
// conviene usar. "parecido" llega a 1 cuando son iguales. Si no hay sonido sostenido, b es cero.
struct Vuelta { size_t a = 0, b = 0; float cruce = 0, parecido = 0; };
Vuelta buscarBucle(const Audio& a, size_t desde = 0, size_t hasta = 0);

// El mayor valor, de 0 a 1.
float picoDe(const Audio& a, size_t desde = 0, size_t hasta = 0);

// El dibujo de la onda: por cada columna, el valor más bajo y el más alto.
void dibujar(const Audio& a, size_t desde, size_t hasta, int columnas, float* bajoAlto);

}  // namespace auroralab
