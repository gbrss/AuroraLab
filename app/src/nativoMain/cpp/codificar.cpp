// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "codificar.h"

#include <vorbis/vorbisenc.h>

struct Ogg::Dentro {
    vorbis_info info; vorbis_comment nota; vorbis_dsp_state dsp; vorbis_block bloque; ogg_stream_state flujo;
    bool listo = false, cabecera = false, termino = false;
};

Ogg::Ogg() : d_(new Dentro()) {}

std::unique_ptr<Ogg> Ogg::abrir(int fs, float calidad) {
    std::unique_ptr<Ogg> o(new Ogg()); Dentro& d = *o->d_;
    vorbis_info_init(&d.info);
    if (vorbis_encode_init_vbr(&d.info, 2, fs, calidad)) { vorbis_info_clear(&d.info); return nullptr; }
    vorbis_comment_init(&d.nota); vorbis_comment_add_tag(&d.nota, "ENCODER", "AuroraLab");
    vorbis_analysis_init(&d.dsp, &d.info); vorbis_block_init(&d.dsp, &d.bloque);
    ogg_stream_init(&d.flujo, 0x4155524F);
    d.listo = true;
    return o;
}

Ogg::~Ogg() {
    if (!d_->listo) return;
    ogg_stream_clear(&d_->flujo); vorbis_block_clear(&d_->bloque); vorbis_dsp_clear(&d_->dsp); vorbis_comment_clear(&d_->nota); vorbis_info_clear(&d_->info);
}

std::vector<uint8_t> Ogg::escribir(const float* x, int n) {
    Dentro& d = *d_; std::vector<uint8_t> s; ogg_page p;
    if (d.termino) return s;
    const auto guardar = [&] { s.insert(s.end(), p.header, p.header + p.header_len); s.insert(s.end(), p.body, p.body + p.body_len); };
    if (!d.cabecera) {
        d.cabecera = true; ogg_packet a, b, c;
        vorbis_analysis_headerout(&d.dsp, &d.nota, &a, &b, &c);
        ogg_stream_packetin(&d.flujo, &a); ogg_stream_packetin(&d.flujo, &b); ogg_stream_packetin(&d.flujo, &c);
        while (ogg_stream_flush(&d.flujo, &p)) guardar();
    }
    if (n > 0) {
        float** y = vorbis_analysis_buffer(&d.dsp, n);
        for (int i = 0; i < n; ++i) { y[0][i] = x[i * 2]; y[1][i] = x[i * 2 + 1]; }
    }
    vorbis_analysis_wrote(&d.dsp, n > 0 ? n : 0);
    while (vorbis_analysis_blockout(&d.dsp, &d.bloque) == 1) {
        vorbis_analysis(&d.bloque, nullptr); vorbis_bitrate_addblock(&d.bloque);
        ogg_packet q;
        while (vorbis_bitrate_flushpacket(&d.dsp, &q)) {
            ogg_stream_packetin(&d.flujo, &q);
            while (ogg_stream_pageout(&d.flujo, &p)) { guardar(); if (ogg_page_eos(&p)) d.termino = true; }
        }
    }
    if (n <= 0) { while (ogg_stream_flush(&d.flujo, &p)) guardar(); d.termino = true; }
    return s;
}
