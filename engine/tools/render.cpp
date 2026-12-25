// Escribe en un WAV lo que suena, para oír y medir el motor sin un teléfono.
#include <cstdint>
#include <cstdio>
#include <vector>

#include "auroralab/Engine.h"

int main(int argc, char** argv) {
    using namespace auroralab;
    Motor m;
    Patron p;
    p.notas = {{0, 1, 36, 1}, {2, 1, 36, .7f}, {3, 1, 46, .7f}, {5, 1.2f, 36, .7f}, {6, 2, 39, 1}, {8, 1, 36, .7f}, {10, 1, 43, .8f},
               {11, 1, 36, 1}, {13, 1.2f, 41, .7f}, {14, 1.2f, 46, .8f}, {15, 1, 39, .7f}};
    m.ponerPatron(0, p);
    m.ponerTempo(124);
    m.tocar();
    const uint32_t fs = 48000, n = fs * 8;
    std::vector<int16_t> pcm;
    std::vector<float> b(384);
    for (uint32_t i = 0; i < n; i += 192) {
        m.ponerParam(0, int(Acida::Corte), 0.15f + 0.45f * float(i) / float(n));
        m.render(b.data(), 192);
        for (float x : b) pcm.push_back(int16_t(x * 32000));
    }
    FILE* f = std::fopen(argc > 1 ? argv[1] : "acida.wav", "wb");
    if (!f) return 1;
    const uint32_t datos = uint32_t(pcm.size() * 2), riff = datos + 36, dieciseis = 16, bps = fs * 4;
    const uint16_t formato = 1, canales = 2, marco = 4, bits = 16;
    std::fwrite("RIFF", 1, 4, f); std::fwrite(&riff, 4, 1, f); std::fwrite("WAVEfmt ", 1, 8, f); std::fwrite(&dieciseis, 4, 1, f);
    std::fwrite(&formato, 2, 1, f); std::fwrite(&canales, 2, 1, f); std::fwrite(&fs, 4, 1, f); std::fwrite(&bps, 4, 1, f);
    std::fwrite(&marco, 2, 1, f); std::fwrite(&bits, 2, 1, f); std::fwrite("data", 1, 4, f); std::fwrite(&datos, 4, 1, f);
    std::fwrite(pcm.data(), 2, pcm.size(), f);
    return std::fclose(f);
}
