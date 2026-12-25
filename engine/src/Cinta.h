// Cinta: sampler. Reparte grabaciones por el teclado y las toca a cualquier altura.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Muestra.h"

namespace auroralab {

struct VozCinta : VozBase {
    const ParZonas::Una* z = nullptr;
    int zona = 0, tecla = 60;
    double pos = 0, paso = 1, tono = 60;
    Lector lector;
    Envolvente env;
    float amp = 0, suave = 0.35f, filtro = 0;
    float cola = 1, baja = 1, opaca = 1, oL = 0, oR = 0;  // cómo se apaga dentro del bucle
    bool enCola = false;
    Svf l, r;
};

class MaquinaCinta final : public Maquina {
public:
    static constexpr int kVoces = 24, kControl = 16, kCapas = 4;
    ~MaquinaCinta() override { delete z_; delete antes_; }
    void preparar(double fs) override { fs_ = fs; gan_.preparar(fs); apaga_ = float(1 / (0.002 * fs)); llega_ = coeficiente(0.0015, fs); callar(); }
    void callar() override { for (auto& v : voces_) v = {}; flexion_ = 0; q_.saltar(); cuenta_ = 0; ultimo_ = -1; toques_.fill(0); tiembla_ = 1; }
    void param(int p, float v) override { q_.poner(p, v); }
    void flexion(float s) override { flexion_ = s; }
    void soltarTodo() override { for (auto& v : voces_) v.puerta = false; }
    void off(int altura) override {
        if (modo() == 1) { for (auto& v : voces_) if (v.viva && v.altura == altura && v.z->t.bucleB > 0) v.puerta = false; return; }  // completa: solo se sueltan las que no terminan nunca
        for (auto& v : voces_) if (v.viva && !v.muere && v.altura == altura) v.puerta = false;
    }
    bool activa() const override { for (const auto& v : voces_) if (v.viva) return true; return false; }

    void on(int altura, float fuerza) override {
        if (!z_ || z_->z.empty()) return;
        if (!activa()) { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
        const int f = fuerzaMidi(fuerza), tecla = std::clamp(altura + transporte(), 0, 127);
        const bool sola = modo() == 2;
        // En una voz, la nota nueva reemplaza a la anterior.
        if (sola) for (auto& v : voces_) if (v.viva && v.altura != altura) v.muere = true;
        ++turno_;
        const unsigned van = toques_[size_t(altura & 127)]++;
        int capas = 0;
        for (size_t i = 0; i < z_->z.size() && capas < kCapas; ++i) {
            const auto& z = z_->z[i];
            if (!z.para(altura, f, van)) continue;
            ++capas; partir(int(i), z, altura, tecla, fuerza);
        }
        ultimo_ = tecla;
    }

    // Las voces que suenan siguen con la grabación nueva si es la misma, así se puede mover un
    // bucle con la nota apretada. Lo anterior se guarda un cambio más, hasta que nadie lo lea.
    Recurso* recibir(Recurso* r) override {
        if (r->clase != Recurso::kZonas) return r;
        auto* n = static_cast<ParZonas*>(r);
        for (auto& v : voces_) {
            if (!v.viva) continue;
            if (antes_ && antes_->tiene(v.z)) { v.viva = v.muere = false; continue; }
            if (!v.muere && size_t(v.zona) < n->z.size() && n->z[size_t(v.zona)].origen == v.z->origen && v.pos < n->z[size_t(v.zona)].t.fin) { v.z = &n->z[size_t(v.zona)]; lentoVoz(v); }
            else v.muere = true;
        }
        Recurso* sale = antes_; antes_ = z_; z_ = n;
        return sale;
    }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        l = r = 0;
        for (auto& v : voces_) {
            if (!v.viva) continue;
            v.toque += (v.fuerza - v.toque) * llega_;
            if (v.muere) { v.corte -= apaga_; if (v.corte <= 0) { v.viva = v.muere = false; continue; } }
            if (!v.env.paso(v.puerta, ataque_, caida_, sosten_, soltar_)) { v.viva = v.muere = false; continue; }
            v.amp += (v.env.v * v.toque - v.amp) * v.suave;
            float a, b; v.lector.leer(*v.z->t.g, v.pos, a, b);
            // Una cuerda pierde primero los agudos: a medida que baja, también se opaca.
            if (v.baja < 1 && (v.enCola || v.pos >= v.z->t.bucleA)) {
                if (!v.enCola) { v.enCola = true; v.oL = a; v.oR = b; }
                v.cola *= v.baja; if (v.cola < 1e-5f) { v.viva = v.muere = false; continue; }
                v.oL += (a - v.oL) * v.opaca; v.oR += (b - v.oR) * v.opaca; a = v.oL * v.cola; b = v.oR * v.cola;
            }
            // El filtro entra y sale mezclándose: aun abierto atrasa un poco, y ese salto se oiría.
            if (filtra_ || v.filtro > 0) {
                v.filtro += ((filtra_ ? 1.f : 0.f) - v.filtro) * llega_; if (!filtra_ && v.filtro < 1e-4f) v.filtro = 0;
                v.l.paso(a); v.r.paso(b);
                a += (v.l.lp * pasa_[0] + v.l.bp * pasa_[1] + v.l.hp * pasa_[2] - a) * v.filtro; b += (v.r.lp * pasa_[0] + v.r.bp * pasa_[1] + v.r.hp * pasa_[2] - b) * v.filtro;
            } else { v.l.s2 = a; v.r.s2 = b; v.l.s1 = v.r.s1 = 0; }
            const float g = v.amp * v.corte * tiembla_; l += a * g * v.z->gl; r += b * g * v.z->gr;
            v.pos += v.paso;
            if (v.z->t.bucleB > 0) { if (v.pos >= v.z->t.bucleB) { const double d = v.z->t.bucleB - v.z->t.bucleA; v.pos -= d; if (v.pos >= v.z->t.bucleB) v.pos = v.z->t.bucleA; } }
            else if (v.pos >= v.z->t.fin) v.viva = v.muere = false;
        }
        tiembla_ += (tiemblaMeta_ - tiembla_) * 0.01f;
        const float m = (l + r) * 0.5f, s = (l - r) * 0.5f * ancho_, g = gan_.paso();
        l = (m + s) * g; r = (m - s) * g;
    }

private:
    int modo() const { return q_.paso(Cinta::Modo, 3); }
    int transporte() const { return int(std::lround((q_.meta[size_t(Cinta::Afinar)] - 0.5f) * 48)); }
    void partir(int i, const ParZonas::Una& z, int altura, int tecla, float fuerza) {
        VozCinta* e = nullptr;
        // La misma tecla otra vez: la anterior se apaga rápido y la nueva parte desde el principio.
        int n = 0; VozCinta* sale = nullptr;
        for (auto& v : voces_) {
            if (!v.viva || v.muere) continue;
            // En la misma tecla, o entre las de un mismo grupo, lo nuevo corta a lo anterior.
            if (v.turno != turno_ && (v.altura == altura || (z.grupo && v.z->grupo == z.grupo))) { v.muere = true; continue; }
            ++n; if (!sale || (sale->puerta && !v.puerta) || (sale->puerta == v.puerta && v.turno < sale->turno)) sale = &v;
        }
        if (n >= kVoces) sale->muere = true;
        for (auto& v : voces_) if (!v.viva) { e = &v; break; }
        if (!e) for (auto& v : voces_) if (v.muere && (!e || v.corte < e->corte)) e = &v;
        if (!e) return;
        *e = {};
        e->viva = e->puerta = true; e->altura = altura; e->tecla = tecla; e->turno = turno_; e->z = &z; e->zona = i;
        const float t = q_[Cinta::Toque]; e->fuerza = e->toque = 1 - t + t * fuerza * fuerza;
        e->tono = ultimo_ >= 0 && q_[Cinta::Deslizar] > 0.01f ? ultimo_ : double(tecla);
        e->pos = double(q_[Cinta::Inicio]) * 0.98 * (z.t.bucleB > 0 ? z.t.bucleA : z.t.fin);
        // Desde el principio suena de inmediato, para no ablandar un golpe. Desde más adentro, entra en dos milésimas.
        if (e->pos <= 0 && q_[Cinta::Ataque] < 0.005f) { e->env.v = 1; e->env.subiendo = false; } else e->env.partir();
        e->suave = e->pos > 0 ? llega_ : 0.35f; e->filtro = filtra_ ? 1.f : 0.f; lentoVoz(*e);
    }
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        const auto c2 = [&](Cinta x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Cinta::Ataque, 0.0005, 1.4); caida_ = c2(Cinta::Caida, 0.015, 2.5); soltar_ = c2(Cinta::Soltar, 0.006, 2.2); sosten_ = q_[Cinta::Sosten];
        const float v = q_[Cinta::Volumen], ri = q_[Cinta::VaivenRitmo], d = q_[Cinta::Deslizar]; gan_.meta = v * v * 0.62f;
        ancho_ = q_[Cinta::Anchura] * 2;
        lfo_ += dt * (0.1f + ri * ri * 11.f); if (lfo_ >= 1) lfo_ -= 1;
        const float onda = seno_(lfo_), fondo = q_[Cinta::VaivenFondo]; const int destino = q_.paso(Cinta::VaivenDestino, 3);
        vibra_ = destino == 0 ? onda * fondo * fondo * 1.2f : 0.f;
        abre_ = destino == 1 ? onda * fondo * 2.5f : 0.f;
        tiemblaMeta_ = destino == 2 ? 1 - fondo * 0.9f * (0.5f + 0.5f * onda) : 1.f;
        desliza_ = d < 0.01f ? 1.f : 1.f - std::exp(-dt / (0.01f + d * d * 0.45f));
        const int tipo = q_.paso(Cinta::Filtro, 3); amortigua_ = 1.42f - q_[Cinta::Resonancia] * 1.32f;
        pasa_ = {tipo == 0 ? 1.f : 0.f, tipo == 1 ? amortigua_ : 0.f, tipo == 2 ? 1.f : 0.f};
        filtra_ = tipo != 0 || q_[Cinta::Corte] < 0.995f || q_[Cinta::Resonancia] > 0.005f || abre_ < 0;
        for (auto& x : voces_) if (x.viva) lentoVoz(x);
    }
    void lentoVoz(VozCinta& v) {
        v.tono += (double(v.tecla) - v.tono) * double(desliza_);
        const double semis = v.tono + double(flexion_) + double(vibra_) + (double(q_[Cinta::Fino]) - 0.5) * 2;
        v.paso = std::min(v.z->t.porTecla(0, v.z->raiz - semis, fs_), 64.0);
        v.lector.velocidad(*v.z->t.g, v.paso);
        // Más agudo se apaga más rápido, igual que la grabación.
        v.baja = v.z->caida > 0 && v.z->t.bucleB > 0 ? float(std::pow(10.0, -double(v.z->caida) * v.paso / (v.z->t.g->fs * 20))) : 1.f;
        if (v.baja < 1) v.opaca = coeficiente(1 / (2 * kPi * std::max(12000 * std::pow(double(v.cola), 1.25), 3 * hercios(semis))), fs_);
        if (filtra_ || v.filtro > 0) {
            const float oct = q_[Cinta::Corte] * 8.6f + q_[Cinta::Envolvente] * 5.f * v.env.v * (0.5f + 0.5f * v.toque) + float(semis - 60) / 12.f * 0.3f + abre_;
            v.l.poner(std::min(20000.0, 52.0 * std::pow(2.0, double(oct))), amortigua_, fs_);
            Svf s = v.l; s.s1 = v.r.s1; s.s2 = v.r.s2; v.r = s;
        }
    }

    double fs_ = 48000, ultimo_ = -1;
    Perillas<Cinta> q_;
    Seno seno_;
    Ganancia gan_;
    ParZonas *z_ = nullptr, *antes_ = nullptr;
    std::array<VozCinta, size_t(kVoces + 6)> voces_{};
    std::array<uint8_t, 128> toques_{};  // cuántas veces se ha tocado cada tecla, para alternar grabaciones
    std::array<float, 3> pasa_{1, 0, 0};
    int cuenta_ = 0, turno_ = 0;
    bool filtra_ = false;
    float apaga_ = 0.01f, llega_ = 0.01f, flexion_ = 0, ataque_ = 0.1f, caida_ = 0.01f, soltar_ = 0.01f, sosten_ = 1, ancho_ = 1, lfo_ = 0, vibra_ = 0, abre_ = 0, tiembla_ = 1, tiemblaMeta_ = 1, amortigua_ = 1.42f, desliza_ = 1;
};

}  // namespace auroralab
