// Abre WAV, AIFF, FLAC, MP3 y Ogg Vorbis desde la memoria.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "auroralab/Engine.h"

struct Abierta {
    auroralab::Audio audio;      // nulo si no se pudo leer
    bool cortada = false;        // era más larga que el máximo
    // Lo que algunos WAV traen anotado. La raíz queda en -1 si no lo dice.
    int raiz = -1;
    float afinar = 0;            // semitonos que le faltan para estar afinada en esa raíz
    int bucle = 0;               // 0 no, 1 sigue, 2 va y vuelve
    size_t bucleA = 0, bucleB = 0;
};

// Nunca lee más allá de los datos ni pasa de "maximo" cuadros.
Abierta decodificar(const uint8_t* datos, size_t n, size_t maximo);
