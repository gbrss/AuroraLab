// Escribe Ogg Vorbis de a trozos, sin guardar el archivo entero en memoria.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once
#include <cstdint>
#include <memory>
#include <vector>

class Ogg {
public:
    // Calidad de -0.1 a 1. Null si no se puede con esa frecuencia.
    static std::unique_ptr<Ogg> abrir(int frecuencia, float calidad);
    ~Ogg();
    // Estéreo intercalado. Con cero cuadros termina el archivo. Devuelve lo que ya se puede guardar.
    std::vector<uint8_t> escribir(const float* x, int cuadros);
private:
    Ogg();
    struct Dentro;
    std::unique_ptr<Dentro> d_;
};
