// Cómo se pronuncia cada sonido: qué movimientos hace la boca, cuánto duran y qué ruido llevan.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "Garganta.h"

namespace auroralab {

namespace {
using P = Postura;

struct Vocal { float f1, f2, f3, b1, b2, b3; };
Vocal vocal(Fono f) {
    switch (f) {
        case Fono::A: return {740, 1300, 2520, 90, 100, 150};
        case Fono::E: return {460, 1950, 2620, 65, 100, 150};
        case Fono::I: return {290, 2300, 3000, 55, 100, 180};
        case Fono::O: return {480, 900, 2450, 70, 80, 140};
        case Fono::U: return {315, 720, 2350, 60, 80, 140};
        case Fono::Y: return {275, 2280, 2980, 55, 110, 180};
        case Fono::W: return {300, 680, 2300, 60, 90, 150};
        default: return {500, 1500, 2500, 80, 110, 160};  // la boca en reposo
    }
}

// Dónde se cierra la boca. La segunda y la tercera resonancia parten de ahí y se acercan a las de la vocal vecina.
enum Lugar { Labios, Dientes, Paladar, Velo };
void lugar(Postura& p, Lugar l, const Vocal& v, float f1) {
    p[P::F1] = f1; p[P::B1] = 80; p[P::B2] = 120; p[P::B3] = 170;
    switch (l) {
        case Labios: p[P::F2] = 760 + 0.62f * (v.f2 - 760); p[P::F3] = 2100 + 0.35f * (v.f3 - 2100); break;
        case Dientes: p[P::F2] = 1700 + 0.35f * (v.f2 - 1700); p[P::F3] = 2650 + 0.25f * (v.f3 - 2650); break;
        case Paladar: p[P::F2] = 2150 + 0.2f * (v.f2 - 2150); p[P::F3] = 2900 + 0.2f * (v.f3 - 2900); break;
        // Atrás, la segunda y la tercera casi se tocan.
        case Velo: p[P::F2] = 0.9f * v.f2 + 430; p[P::F3] = std::max(p[P::F2] + 320, 0.55f * v.f3 + 850); break;
    }
}
void ruido(Postura& p, float r1, float q1, float g1, float r2, float q2, float g2, float desde) {
    p[P::R1] = r1; p[P::Q1] = q1; p[P::G1] = g1; p[P::R2] = r2; p[P::Q2] = q2; p[P::G2] = g2; p[P::Desde] = desde;
}

class Lengua {
public:
    explicit Lengua(std::vector<Gesto>& sale) : g_(sale) {}
    // Con qué rapidez se llega a lo que sigue: soltar una "p" es un instante, salir de una "ll" toma más.
    float lento = 12, rapido = 4;
    bool tras = false;              // lo anterior fue una consonante de la misma sílaba

    // "v" es la vocal vecina que más influye. "hay" dice si algo venía sonando y "cierra", si va al final de la sílaba.
    void decir(Fono f, const Vocal& v, bool hay, bool cierra) {
        Postura p = Garganta::reposo();
        switch (f) {
            case Fono::P: case Fono::T: case Fono::K: {
                const Lugar l = f == Fono::P ? Labios : f == Fono::T ? Dientes : Velo;
                lugar(p, l, v, 300);
                if (hay || cierra) { p[P::Cierre] = 0.9f; pon(p, cierra ? 55.f : 50.f, 9, 2.5f); }
                p[P::Cierre] = 0; sale(9, 2); if (cierra && f == Fono::P) break;
                if (f == Fono::P) ruido(p, 800, 0.7f, 0.8f, 2200, 0.6f, 0.4f, 250);
                else if (f == Fono::T) ruido(p, 3600, 1.0f, 1.0f, 5600, 1, 0.6f, 1700);
                else ruido(p, std::clamp(p[P::F2] * 1.05f, 1050.f, 3000.f), 3.2f, 2.4f, 4200, 1, 0.22f, 500);
                p[P::Roce] = (f == Fono::P ? 0.28f : f == Fono::T ? 0.45f : 0.75f) * (cierra ? 0.6f : 1.f); p[P::Aire] = 0.1f;
                pon(p, f == Fono::P ? 6.f : f == Fono::T ? 11.f : 24.f, 4, 0.9f);
                p[P::Roce] = f == Fono::K ? 0.12f : 0; p[P::Aire] = f == Fono::K ? 0.5f : 0.32f; pon(p, f == Fono::K ? 15.f : 7.f, 9, 2);
                break;
            }
            case Fono::B: case Fono::D: case Fono::G: {
                const Lugar l = f == Fono::B ? Labios : f == Fono::D ? Dientes : Velo;
                lugar(p, l, v, 220); p[P::Voz] = 0.4f; p[P::Cierre] = 0.86f; pon(p, hay ? 42.f : 36.f, 7, 3);
                p[P::Cierre] = 0.05f; p[P::Voz] = 0.5f; ruido(p, f == Fono::B ? 800.f : f == Fono::D ? 3600.f : p[P::F2], f == Fono::G ? 3.f : 1.f, 1, 5000, 1, 0.2f, 300); p[P::Roce] = f == Fono::G ? 0.3f : 0.2f; pon(p, f == Fono::G ? 12.f : 6.f, 5, 1);
                sale(10, 2.5f); break;
            }
            case Fono::Be: lugar(p, Labios, v, 360); suave(p, 46); break;
            case Fono::De: lugar(p, Dientes, v, 340); p[P::F2] = 1580 + 0.35f * (v.f2 - 1580); ruido(p, 4500, 0.7f, 0.5f, 7000, 0.7f, 0.4f, 1500); p[P::Roce] = 0.05f; suave(p, cierra ? 36.f : 40.f); break;
            case Fono::Ge: lugar(p, Velo, v, 340); suave(p, 48); break;
            case Fono::F: lugar(p, Labios, v, 330); ruido(p, 1700, 0.5f, 0.5f, 6500, 0.5f, 0.45f, 700); p[P::Roce] = 0.24f; p[P::Aire] = 0.08f; pon(p, cierra ? 72.f : 82.f, 12, 7); sale(12, 4); break;
            case Fono::S: lugar(p, Dientes, v, 330); ruido(p, 5400, 1.8f, 0.9f, 7800, 1.5f, 0.9f, 3500); p[P::Roce] = 0.6f; pon(p, cierra ? 82.f : 92.f, 11, 8); sale(11, 4); break;
            case Fono::J: {
                lugar(p, Velo, v, 420); const bool aguda = v.f2 > 1700;
                ruido(p, aguda ? 2900.f : std::max(1100.f, p[P::F2]), aguda ? 2.2f : 2.6f, 1.4f, aguda ? 4300.f : 3300.f, 1.5f, 0.4f, 600); p[P::Roce] = 0.5f; p[P::Aire] = 0.3f; pon(p, 82, 12, 8); sale(12, 4); break;
            }
            case Fono::Ch:
                lugar(p, Paladar, v, 280); if (hay || cierra) { p[P::Cierre] = 0.9f; pon(p, 46, 9, 2.5f); }
                p[P::Cierre] = 0; ruido(p, 3300, 2.2f, 1.2f, 5600, 1.3f, 0.7f, 1900); p[P::Roce] = 0.72f; pon(p, 76, 9, 2); sale(14, 4); break;
            case Fono::M: lugar(p, Labios, v, 270); p[P::F2] = 1000; p[P::F3] = 2150; nasal(p, 750, cierra); break;
            case Fono::N: lugar(p, Dientes, v, 270); p[P::F2] = 1500; p[P::F3] = 2550; nasal(p, 1550, cierra); break;
            case Fono::Nh: lugar(p, Paladar, v, 270); nasal(p, 2400, cierra); g_.back().ms += 10; sale(17, 4); break;
            case Fono::Ng: lugar(p, Velo, v, 270); nasal(p, 2800, cierra); break;
            case Fono::L: lugar(p, Dientes, v, 360); p[P::F2] = 1550 + 0.3f * (v.f2 - 1550); p[P::F3] = 2750; p[P::B2] = 160; p[P::B3] = 220; p[P::Voz] = 0.75f; p[P::Cierre] = 0.1f; pon(p, cierra ? 64.f : 55.f, 7, 3); sale(8, 3); break;
            case Fono::R:
                // Junto a otra consonante, la r se oye por la vocal brevísima que la acompaña: "t(e)ren", "pue(r)eta".
                if (tras) { abierta(p, v); pon(p, 24, std::max(6.f, lento), rapido); }
                toque(p, v);
                if (cierra) { abierta(p, v); p[P::Voz] = 0.6f; pon(p, 26, 5, 2); sale(8, 3); }
                break;
            case Fono::Rr:
                if (!hay) { abierta(p, v); pon(p, 22, 8, 4); }
                for (int i = 0; i < 3; ++i) { toque(p, v); if (i < 2) { abierta(p, v); pon(p, 18, 5, 2); } }
                break;
            case Fono::Ye: lugar(p, Paladar, v, 290); ruido(p, 3000, 2, 0.8f, 5000, 1.2f, 0.3f, 1500); p[P::F2] = 2230; p[P::F3] = 2950; p[P::Voz] = 0.5f; p[P::Roce] = 0.1f; p[P::Cierre] = 0.08f; pon(p, 64, 10, 5); sale(17, 6); break;
            default: break;
        }
    }
    void vocal(const Postura& p, float ms, float minimo) { pon(p, ms, std::max(minimo, lento), rapido); sale(12, 4); }
    static Postura abre(Fono f) {
        const Vocal v = auroralab::vocal(f); Postura p = Garganta::reposo();
        p[P::F1] = v.f1; p[P::F2] = v.f2; p[P::F3] = v.f3; p[P::B1] = v.b1; p[P::B2] = v.b2; p[P::B3] = v.b3; p[P::Voz] = 1; return p;
    }

private:
    void pon(const Postura& p, float ms, float lento1, float rapido1) { Gesto g; g.p = p; g.ms = ms; g.lento = lento1; g.rapido = rapido1; g_.push_back(g); }
    void sale(float l, float r) { lento = l; rapido = r; }
    void suave(Postura& p, float ms) { p[P::Voz] = 0.4f; p[P::Cierre] = 0.15f; pon(p, ms, 9, 7); sale(11, 6); }
    void nasal(Postura& p, float hueco, bool cierra) { p[P::Voz] = 0.85f; p[P::Nariz] = 1; p[P::Hueco] = hueco; p[P::Cierre] = 0.55f; p[P::B1] = 65; p[P::B2] = 220; p[P::B3] = 280; pon(p, cierra ? 74.f : 60.f, 6, 3); sale(9, 3); }
    void abierta(Postura& p, const Vocal& v) { p = Garganta::reposo(); lugar(p, Dientes, v, 470); p[P::F2] = 1450 + 0.3f * (v.f2 - 1450); p[P::F3] = 2250; p[P::Voz] = 0.75f; }
    void toque(Postura& p, const Vocal& v) { p = Garganta::reposo(); lugar(p, Dientes, v, 370); p[P::F2] = 1500 + 0.45f * (v.f2 - 1500); p[P::F3] = 2350; p[P::Voz] = 0.14f; p[P::Cierre] = 0.35f; pon(p, 17, 5, 1.8f); sale(6, 2); }
    std::vector<Gesto>& g_;
};
}  // namespace

std::unique_ptr<ParLetra> prepararLetra(const std::string& texto) {
    auto r = std::make_unique<ParLetra>(); const auto l = leerLetra(texto);
    Vocal ultima = vocal(Fono::Nada); bool hay = false;
    for (const auto& q : l) {
        SilabaLista s; s.fin = q.fin; s.acento = q.acento; s.sigue = q.sigue; s.linea = q.linea;
        if (q.sigue) { r->s.push_back(std::move(s)); continue; }
        Lengua b(s.g); const bool canta = !q.nucleo.empty();
        const Fono fuerte = canta ? q.nucleo[size_t(q.fuerte)] : Fono::Nada;
        // La consonante se acomoda a la vocal que viene, y un poco a la que pasó.
        const Vocal primera = canta ? vocal(q.nucleo[0]) : ultima; Vocal cerca = primera; if (hay) { cerca.f2 = 0.75f * primera.f2 + 0.25f * ultima.f2; cerca.f3 = 0.75f * primera.f3 + 0.25f * ultima.f3; }
        for (Fono f : q.antes) { b.decir(f, cerca, hay, false); hay = b.tras = true; }
        b.tras = false;
        for (int i = 0; i < int(q.nucleo.size()); ++i) {
            const Fono f = q.nucleo[size_t(i)];
            if (i == q.fuerte) s.sosten = int(s.g.size());
            // Las vocales que solo pasan son breves; la que se sostiene no tiene duración propia.
            const bool pasa = i != q.fuerte; Postura p = Lengua::abre(f);
            if (pasa) p[P::Voz] = 0.85f;
            b.vocal(p, pasa ? (i < q.fuerte ? 58.f : 95.f) : 0.f, pasa ? 14.f : i ? 20.f : 0.f);
        }
        if (!canta) { s.sosten = int(s.g.size()) - 1; if (s.sosten >= 0) s.g.back().ms = 0; }
        else ultima = vocal(fuerte);
        hay = true;
        for (Fono f : q.despues) { b.decir(f, ultima, true, true); b.tras = true; }
        if (canta && int(q.nucleo.size()) > q.fuerte + 1) ultima = vocal(q.nucleo.back());
        r->s.push_back(std::move(s));
    }
    return r;
}

}  // namespace auroralab
