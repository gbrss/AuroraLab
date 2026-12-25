// Decodificadores de dominio público: dr_libs (David Reid) y stb_vorbis (Sean Barrett).
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "decodificar.h"

#include <algorithm>
#include <cstring>

#define DR_WAV_IMPLEMENTATION
#define DR_WAV_NO_STDIO
#include "dr_wav.h"
#define DR_FLAC_IMPLEMENTATION
#define DR_FLAC_NO_STDIO
#include "dr_flac.h"
#define DR_MP3_IMPLEMENTATION
#define DR_MP3_NO_STDIO
#include "dr_mp3.h"
#define STB_VORBIS_NO_STDIO
#define STB_VORBIS_NO_PUSHDATA_API
#include "stb_vorbis.c"
// stb_vorbis deja definidos nombres muy cortos.
#undef L
#undef C
#undef R

using namespace auroralab;

namespace {
constexpr int kMaxCanales = 16;
bool sirve(uint32_t canales, uint32_t fs) { return canales >= 1 && canales <= uint32_t(kMaxCanales) && fs >= 4000 && fs <= 384000; }
bool empieza(const uint8_t* d, size_t n, const char* s) { const size_t k = std::strlen(s); return n >= k && !std::memcmp(d, s, k); }

template <typename Leer> void llenar(Abierta& a, uint32_t canales, uint32_t fs, size_t maximo, Leer leer) {
    if (!sirve(canales, fs)) return;
    // Se pide un cuadro de más para saber si quedó algo fuera.
    size_t van = 0; a.audio = juntarGrabacion([&](float* b, size_t c) { const size_t k = leer(b, c); van += k; return k; }, int(canales), fs, maximo);
    if (a.audio && van >= maximo) { float resto[kMaxCanales]; a.cortada = leer(resto, 1) > 0; }
}

bool wav(Abierta& a, const uint8_t* d, size_t n, size_t maximo) {
    drwav w; if (!drwav_init_memory_with_metadata(&w, d, n, 0, nullptr)) return false;
    llenar(a, w.channels, w.sampleRate, maximo, [&](float* b, size_t c) { return size_t(drwav_read_pcm_frames_f32(&w, c, b)); });
    for (uint32_t i = 0; i < w.metadataCount; ++i) {
        const auto& m = w.pMetadata[i]; if (m.type != drwav_metadata_type_smpl) continue;
        const auto& s = m.data.smpl;
        // Muchos programas dejan la nota en cero cuando no la saben.
        if (s.midiUnityNote > 0 && s.midiUnityNote < 128) { a.raiz = int(s.midiUnityNote); a.afinar = -float(double(s.midiPitchFraction) / 4294967296.0); }
        if (s.sampleLoopCount > 0 && s.pLoops) {
            const auto& l = s.pLoops[0]; const uint64_t x = l.firstSampleOffset, y = uint64_t(l.lastSampleOffset) + 1;
            if (y > x + 16 && y <= w.totalPCMFrameCount && y <= maximo) { a.bucle = l.type == drwav_smpl_loop_type_pingpong ? 2 : 1; a.bucleA = size_t(x); a.bucleB = size_t(y); }
        }
        break;
    }
    drwav_uninit(&w);
    return a.audio != nullptr;
}
bool flac(Abierta& a, const uint8_t* d, size_t n, size_t maximo) {
    drflac* f = drflac_open_memory(d, n, nullptr); if (!f) return false;
    llenar(a, f->channels, f->sampleRate, maximo, [&](float* b, size_t c) { return size_t(drflac_read_pcm_frames_f32(f, c, b)); });
    drflac_close(f);
    return a.audio != nullptr;
}
bool mp3(Abierta& a, const uint8_t* d, size_t n, size_t maximo) {
    drmp3 m; if (!drmp3_init_memory(&m, d, n, nullptr)) return false;
    llenar(a, m.channels, m.sampleRate, maximo, [&](float* b, size_t c) { return size_t(drmp3_read_pcm_frames_f32(&m, c, b)); });
    drmp3_uninit(&m);
    return a.audio != nullptr;
}
bool vorbis(Abierta& a, const uint8_t* d, size_t n, size_t maximo) {
    if (n > 0x7FFFFFFF) return false;
    int error = 0; stb_vorbis* v = stb_vorbis_open_memory(d, int(n), &error, nullptr); if (!v) return false;
    const stb_vorbis_info i = stb_vorbis_get_info(v);
    llenar(a, uint32_t(i.channels), i.sample_rate, maximo, [&](float* b, size_t c) { return size_t(std::max(0, stb_vorbis_get_samples_float_interleaved(v, i.channels, b, int(c) * i.channels))); });
    stb_vorbis_close(v);
    return a.audio != nullptr;
}
}  // namespace

Abierta decodificar(const uint8_t* d, size_t n, size_t maximo) {
    Abierta a; if (!d || n < 16 || !maximo) return a;
    static const uint8_t w64[] = {'r', 'i', 'f', 'f', 0x2E, 0x91, 0xCF, 0x11};
    if (empieza(d, n, "RIFF") || empieza(d, n, "RIFX") || empieza(d, n, "RF64") || empieza(d, n, "FORM") || !std::memcmp(d, w64, sizeof w64)) { if (wav(a, d, n, maximo)) return a; return {}; }
    if (empieza(d, n, "OggS")) { if (vorbis(a, d, n, maximo) || flac(a, d, n, maximo)) return a; return {}; }
    // Un FLAC puede venir con una etiqueta ID3 delante, igual que un MP3.
    if (empieza(d, n, "fLaC") || empieza(d, n, "ID3")) { if (flac(a, d, n, maximo)) return a; a = {}; }
    if (empieza(d, n, "ID3") || (d[0] == 0xFF && (d[1] & 0xE0) == 0xE0)) { if (mp3(a, d, n, maximo)) return a; }
    return {};
}
