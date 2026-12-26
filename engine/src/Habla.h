// De texto a sonidos: separa una letra en sílabas y cada sílaba en los sonidos que la forman.
// Se usa fuera del hilo de audio.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace auroralab {

// Los sonidos que la voz sabe hacer. Los nombres siguen al español cuando se puede.
enum class Fono : uint8_t {
    Nada,
    // Vocales, y las que solo pasan (como la i de "aire" o la u de "agua").
    A, E, I, O, U, Y, W,
    // Consonantes.
    P, T, K, B, D, G, Be, De, Ge,  // las tres últimas son suaves, entre vocales
    F, S, J, Ch, M, N, Nh, Ng, L, R, Rr, Ye,
    Total
};

struct Silaba {
    std::string texto;              // como se escribió, para mostrarla
    std::vector<Fono> antes, nucleo, despues;
    int fuerte = 0;                 // en el núcleo, la vocal que se sostiene
    bool sigue = false;             // no trae sonidos nuevos: alarga la vocal anterior
    bool fin = false;               // última de su palabra
    bool linea = false;             // con ella parte una línea
    bool acento = false;
};

std::vector<Silaba> leerLetra(const std::string& texto);

}  // namespace auroralab
