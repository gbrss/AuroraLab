// Verbo: una voz que canta la letra que se escribe. Cada nota dice la sílaba que sigue.
// También canta con una voz grabada, cortada en sílabas, o con lo que suena en otra máquina.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#pragma once

#include "Garganta.h"
#include "Vocoder.h"

namespace auroralab {

struct VozVerbo : VozBase {
    std::array<double, 4> fase{};
    std::array<double, 4> d{};      // lo que avanza cada onda por muestra
    double tono = 60;
    float edad = 0, amp = 0;        // milisegundos desde que partió
    float tiembla = 1, vacila = 1;  // cada vuelta de las cuerdas sale un poco distinta
    bool espera = false;            // ya se soltó, pero falta decir el final de la sílaba
    Envolvente env;
};

class MaquinaVerbo final : public Polifonica<VozVerbo, 8> {
public:
    static constexpr int kControl = 16, kFila = 40;
    ~MaquinaVerbo() override { delete letra_; delete voz_; }
    void preparar(double fs) override { fs_ = fs; dt_ = float(kControl * 1000 / fs); sube_ = coeficiente(0.002, fs); cae_ = coeficiente(0.15, fs); preparado(fs); gan_.preparar(fs); boca_.preparar(fs); voc_.preparar(fs); callar(); }
    void callar() override {
        callarVoces(); q_.saltar(); boca_.limpiar(); voc_.limpiar(); vPos_ = 0; silabaVoz_ = {}; vSuelta_ = false; fuerte_ = 0; cuenta_ = 0; fila_ = 0; van_ = 0; quieta_ = 1e6f; sigue_ = 0; desde_ = 1e6f; colaEn_ = soltarEn_ = -1; hayCola_ = false; actual_.n = 0; golpe_ = golpeMeta_ = 0; pedida_ = -1; largo_ = 0; baja_[0] = baja_[1] = 0;
    }
    void param(int p, float v) override { q_.poner(p, v); }
    void cantar(int silaba, double segundos) override { pedida_ = silaba; largo_ = float(segundos * 1000); }
    Recurso* recibir(Recurso* r) override { if (r->clase == Recurso::kVoz) { auto* a = voz_; voz_ = static_cast<ParVoz*>(r); sigue_ = 0; vPos_ = 0; silabaVoz_ = {}; vSuelta_ = true; return a; }
        if (r->clase != Recurso::kLetra) return r;
        auto* a = letra_; letra_ = static_cast<ParLetra*>(r); sigue_ = 0; return a; }

    int escucha() const override { return fuente() == 2 ? q_.paso(Verbo::Oido, 14) : -1; }
    void oir(const float* x, int n) override { oye_ = x; if (!activa()) quieta_ += float(n * 1000 / fs_); }

    void on(int altura, float fuerza) override {
        const bool callada = !activa();
        // En una voz, la nota nueva toma el lugar de la anterior y la melodía se liga.
        VozVerbo* e = nullptr; if (sola()) for (auto& v : voces_) if (v.viva && !v.muere && (v.puerta || v.espera)) e = &v;
        if (e) { e->altura = altura; e->fuerza = toque(fuerza); e->puerta = true; e->turno = ++turno_; }
        else Polifonica::on(altura, fuerza);
        for (auto& v : voces_) if (v.espera) { v.espera = false; if (!v.muere && &v != e && v.altura != altura) v.puerta = false; }
        golpeMeta_ = toque(fuerza); if (callada) golpe_ = golpeMeta_;
        decir(callada);
        pedida_ = -1; largo_ = 0;
    }
    void off(int altura) override {
        int quedan = 0; for (const auto& v : voces_) if (v.viva && !v.muere && v.puerta && !v.espera && v.altura != altura) ++quedan;
        if (!quedan && hayCola_) {
            // La última nota no se apaga hasta decir lo que falta: la "l" de "sol".
            for (auto& v : voces_) if (v.viva && !v.muere && v.altura == altura && v.puerta) v.espera = true;
            soltarEn_ = terminar(1);
            return;
        }
        Polifonica::off(altura);
    }
    void soltarTodo() override { Polifonica::soltarTodo(); quieta_ = 1e6f; for (auto& v : voces_) v.espera = false; }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        float a = 0, b = 0, abre = 0, suma = 0;
        for (auto& v : voces_) {
            if (!v.viva || !avanza(v)) continue;
            if (!v.env.paso(v.puerta, ataque_, 0, 1, soltar_)) { v.viva = false; continue; }
            v.amp += (v.env.v * v.toque - v.amp) * 0.05f;
            const float g = v.amp * v.corte * v.vacila;
            // La onda de unas cuerdas vocales tiene más cuerpo en su nota que una sierra.
            const float c = onda_.sierra(v.fase[0], v.d[0]) - (humano_ > 0.001f ? 0.3f * humano_ * seno_(float(v.fase[0])) : 0.f);
            abre += float(v.fase[0]) * v.amp; suma += v.amp;
            float i = c, d = c;
            if (coro_ > 0.001f) { const float x = onda_.sierra(v.fase[1], v.d[1]) * coro_, y = onda_.sierra(v.fase[2], v.d[2]) * coro_; i += x * junta_ + y * separa_; d += y * junta_ + x * separa_; }
            if (sub_ > 0.001f) { const float x = onda_.sierra(v.fase[3], v.d[3]) * sub_; i += x; d += x; }
            a += i * g; b += d * g;
            for (size_t k = 0; k < 4; ++k) { v.fase[k] += v.d[k]; if (v.fase[k] >= 1) { v.fase[k] -= 1; if (!k && humano_ > 0.001f) { v.tiembla = 1 + 0.006f * humano_ * azar_(); v.vacila = 1 + 0.06f * humano_ * azar_(); } } }
        }
        // El timbre inclina el sonido de las cuerdas: suave y oscuro, o tenso y brillante.
        baja_[0] += (a - baja_[0]) * corte_; baja_[1] += (b - baja_[1]) * corte_;
        l = (baja_[0] + (a - baja_[0]) * agudos_) * nivel_; r = (baja_[1] + (b - baja_[1]) * agudos_) * nivel_;
        golpe_ += (golpeMeta_ - golpe_) * 0.002f;
        if (fuente_ == 2) voc_.escuchar(oye_ ? *oye_++ : 0.f);
        if (fuente_) voc_.paso(l, r, golpe_);
        else boca_.paso(l, r, golpe_, grave_, suma > 1e-4f ? 1 + humano_ * (1.3f * abre / suma - 0.65f) : 1.f);
        // Hay vocales y acordes mucho más fuertes que otros. Se emparejan, como se hace al grabar a quien canta.
        const float e = std::max(std::fabs(l), std::fabs(r)); fuerte_ += (e - fuerte_) * (e > fuerte_ ? sube_ : cae_);
        const float g = gan_.paso() / (1 + std::max(0.f, fuerte_ / 0.5f - 1) * 0.7f); l *= g; r *= g;
    }

    const Garganta& boca() const { return boca_; }

protected:
    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); boca_.limpiar(); voc_.limpiar(); van_ = fila_ = 0; hayCola_ = false; colaEn_ = soltarEn_ = -1; actual_.n = 0; baja_[0] = baja_[1] = 0; }
    void iniciar(VozVerbo& v, bool nueva) override {
        v.fuerza = toque(v.fuerza); v.espera = false; v.env.partir();
        if (nueva) { const double t = v.altura; const bool llega = q_[Verbo::Deslizar] > 0.01f && ultimo_ >= 0; v.tono = llega ? ultimo_ : t - 0.7 * double(q_[Verbo::Humano]); v.tiembla = v.vacila = 1; v.edad = 0; v.env.v = 0; v.amp = 0; for (size_t k = 0; k < 4; ++k) v.fase[k] = 0.5 + 0.137 * double(k) - std::floor(0.5 + 0.137 * double(k)); }
        ultimo_ = v.altura; notas(v, 0);
    }

private:
    int fuente() const { return q_.paso(Verbo::Fuente, 3); }
    bool sola() const { return q_.paso(Verbo::Voces, 2) == 1; }
    bool frase() const { return q_.paso(Verbo::Modo, 2) == 1; }
    static float toque(float f) { return 0.3f + 0.7f * f * f; }
    // Las consonantes se dicen más rápido o más lento, y nunca ocupan más de la mitad de una nota breve.
    float rapidez() const { return std::pow(2.f, (0.5f - q_[Verbo::Articulacion]) * 2.4f); }

    void encolar(const Gesto& g, float escala) { if (fila_ < kFila) { cola_[size_t(fila_)] = g; cola_[size_t(fila_)].ms *= escala; cola_[size_t(fila_)].lento *= std::max(0.6f, escala); ++fila_; } }
    void partir() { if (van_ < fila_) { boca_.ir(cola_[size_t(van_)], 1); falta_ = cola_[size_t(van_)].ms; } }
    // Dice lo que sigue a la vocal y devuelve cuánto se demora.
    float terminar(float apuro) {
        hayCola_ = false; colaEn_ = -1;
        if (fuente() == 1) { vSuelta_ = true; return std::clamp(float(double(silabaVoz_.fin) - vPos_) * 5 / prisa_, 0.f, 300.f); }
        if (!actual_.n) return 0;
        const float e = rapidez() * apuro * aprieta_; float t = 0; vaciar();
        for (int i = actual_.sosten + 1; i < actual_.n; ++i) { const Gesto& g = actual_.g[size_t(i)]; encolar(g, e); t += g.ms * e; }
        partir(); return t;
    }
    void vaciar() { fila_ = van_ = 0; }

    void decirVoz(bool callada) {
        if (!voz_ || voz_->silabas.empty() || (!callada && desde_ < 35)) return;
        const int n = int(voz_->silabas.size());
        prisa_ = std::pow(2.f, (q_[Verbo::Velocidad] - 0.5f) * 2);
        if (frase()) { if (callada) { silabaVoz_ = {voz_->silabas[0].ini, int(voz_->marcos.size()) - 1, int(voz_->marcos.size()) - 1}; vPos_ = silabaVoz_.ini; vSuelta_ = false; hayCola_ = false; } return; }
        if (pedida_ >= 0) sigue_ = pedida_ % n; else if (quieta_ > 2500) sigue_ = 0;
        silabaVoz_ = voz_->silabas[size_t(sigue_ % n)]; sigue_ = (sigue_ + 1) % n; desde_ = quieta_ = 0; vPos_ = silabaVoz_.ini; vSuelta_ = false; colaEn_ = -1;
        const float antes = float(silabaVoz_.sosten - silabaVoz_.ini) * 5, cierre = float(silabaVoz_.fin - silabaVoz_.sosten) * 5; hayCola_ = cierre > 10;
        // En una nota breve la sílaba se dice más rápido, para que quepa.
        if (largo_ > 0) { prisa_ = std::max(prisa_, std::min(4.f, (antes + cierre) / std::max(30.f, largo_ * 0.9f))); if (hayCola_) colaEn_ = std::max(1.f, largo_ - cierre / prisa_); }
    }
    void bandas() {
        Bandas::Fila s{}; const float s1 = dt_ / 1000;
        if (fuente_ == 2) voc_.escuchado(s, s1);
        else if (voz_ && !voz_->marcos.empty()) {
            vPos_ += double(prisa_ * dt_) / 5;
            // Mientras la nota se sostiene, la voz se queda en la vocal y se mueve apenas, para que no suene congelada.
            double p = vPos_; if (!vSuelta_ && vPos_ > silabaVoz_.sosten && !frase()) { vPos_ = silabaVoz_.sosten; mece_ += s1 * 1.3f; if (mece_ >= 1) mece_ -= 1; p = vPos_ + 5 * double(seno_(mece_)); }
            const int n = int(voz_->marcos.size());
            if (vPos_ <= silabaVoz_.fin && p >= 0) { const int k = std::min(int(p), n - 1); const auto &a = voz_->marcos[size_t(k)], &b = voz_->marcos[size_t(std::min(k + 1, n - 1))]; const float r = float(p - k); for (size_t i = 0; i < s.size(); ++i) s[i] = a[i] + (b[i] - a[i]) * r; }
        }
        voc_.ir(s, (q_[Verbo::Formante] - 0.5f) * 4.65f, 3 - q_.paso(Verbo::Bandas, 3), q_[Verbo::Aire], 2 * q_[Verbo::Consonantes], kControl);
    }

    void decir(bool callada) {
        if (fuente() == 1) { decirVoz(callada); return; }
        if (fuente() == 2) { hayCola_ = false; return; }
        if (!letra_ || letra_->s.empty()) { if (callada) { Gesto g; g.p = vacia(); boca_.ir(g, 1); boca_.saltar(); } return; }
        const int n = int(letra_->s.size());
        // Las notas de un acorde llegan juntas y dicen la misma sílaba.
        if (!callada && desde_ < 35) return;
        if (frase()) {
            // Una nota dice una línea entera, y la siguiente nota, la línea que sigue. Mientras se liguen, solo cambian el tono.
            if (!callada && !avanzaFrase_) return;
            if (callada) { if (quieta_ > 2500) sigue_ = 0; for (int i = 0; i < n && !letra_->s[size_t(sigue_ % n)].linea; ++i) ++sigue_; sigue_ %= n; }
        }
        else if (pedida_ >= 0) sigue_ = pedida_ % n;
        else if (quieta_ > 2500) sigue_ = 0;
        const SilabaLista& s = letra_->s[size_t(sigue_)]; sigue_ = (sigue_ + 1) % n; desde_ = 0; quieta_ = 0;
        if (frase()) { quedaFrase_ = sigue_ && !letra_->s[size_t(sigue_)].linea; cede_ = (s.acento ? 150.f : 110.f) * (s.fin ? 1.2f : 1.f); } else quedaFrase_ = false;
        // Un guion bajo alarga la vocal que venía sonando.
        if (s.sigue && actual_.n && !callada) { if (!hayCola_ && actual_.sosten + 1 < actual_.n) { vaciar(); encolar(actual_.g[size_t(actual_.sosten)], 1); partir(); hayCola_ = true; } medir(); return; }
        // Si a la anterior le faltaba el final, se dice rápido antes de seguir.
        // La vocal que se sostenía cede su turno; lo que aún se esté diciendo, termina.
        if (callada) vaciar(); else if (hayCola_) terminar(0.6f); else if (van_ >= fila_ || cola_[size_t(van_)].ms <= 0) vaciar();
        const int desde = fila_;
        if (!s.sigue) { actual_.n = std::min(int(s.g.size()), kFila); actual_.sosten = s.sosten; std::copy_n(s.g.begin(), actual_.n, actual_.g.begin()); }
        aprieta_ = 1;
        float ataque = 0, cierre = 0; for (int i = 0; i < actual_.n; ++i) (i < actual_.sosten ? ataque : cierre) += actual_.g[size_t(i)].ms;
        const float e = rapidez(); if (largo_ > 0 && !frase()) aprieta_ = std::min(1.f, largo_ * 0.6f / std::max(1.f, (ataque + cierre) * e));
        for (int i = s.sigue ? actual_.sosten : 0; i <= actual_.sosten && i < actual_.n; ++i) encolar(actual_.g[size_t(i)], e * aprieta_);
        hayCola_ = actual_.sosten + 1 < actual_.n;
        if (desde == van_) partir();
        if (callada) { boca_.saltar(); }
        medir();
    }
    // Con el largo de la nota a la vista, el final de la sílaba cae justo antes de que termine.
    void medir() {
        colaEn_ = -1; if (largo_ <= 0 || !hayCola_ || frase()) return;
        float cierre = 0; for (int i = actual_.sosten + 1; i < actual_.n; ++i) cierre += actual_.g[size_t(i)].ms * rapidez() * aprieta_;
        colaEn_ = std::max(1.f, largo_ - cierre);
    }
    static Postura vacia() { Postura p = Garganta::reposo(); p[Postura::F1] = 740; p[Postura::F2] = 1300; p[Postura::Voz] = 1; return p; }

    void lento() {
        const float s = dt_ / 1000; fuente_ = fuente();
        q_.acercar(1.f - std::exp(-s / 0.01f));
        const auto c2 = [&](Verbo x, double a, double b) { return coeficiente(a + double(q_[x] * q_[x]) * b, fs_); };
        ataque_ = c2(Verbo::Ataque, 0.003, 1.2); soltar_ = c2(Verbo::Soltar, 0.02, 2.0);
        const float v = q_[Verbo::Volumen], t = q_[Verbo::Timbre], c = q_[Verbo::Coro], an = q_[Verbo::Anchura]; gan_.meta = v * v * 0.8f;
        corte_ = coeficiente(1 / (2 * kPi * 1500), fs_); agudos_ = std::pow(10.f, (t < 0.5f ? (t - 0.5f) * 36 : (t - 0.5f) * 20) / 20);
        coro_ = c * 0.8f; sub_ = q_[Verbo::Sub] * 0.9f; junta_ = 0.5f + 0.5f * an; separa_ = 1 - junta_; nivel_ = 0.5f / std::sqrt(1 + 2 * coro_ * coro_ + sub_ * sub_);
        boca_.poner(std::pow(2.f, (q_[Verbo::Formante] - 0.5f) * 1.3f), q_[Verbo::Aire], 2 * q_[Verbo::Consonantes]);
        const float ri = q_[Verbo::VaivenRitmo]; humano_ = q_[Verbo::Humano]; lfo_ += s * (3.0f + ri * 6.0f) * (1 + 6 * humano_ * vaga_); if (lfo_ >= 1) lfo_ -= 1;
        vaga_ += (azar_() - vaga_) * s * 2.5f;  // una voz nunca está del todo quieta
        desliza_ = 1.f - std::exp(-s / (0.004f + 0.022f * humano_ + q_[Verbo::Deslizar] * q_[Verbo::Deslizar] * 0.35f));
        grave_ = 1e6f; bool hay = false;
        for (auto& x : voces_) if (x.viva) { notas(x, dt_); hay = true; }
        if (!hay) grave_ = 0;
        // El reloj de la boca.
        desde_ += dt_;
        if (soltarEn_ >= 0 && (soltarEn_ -= dt_) < 0) { for (auto& x : voces_) if (x.espera) { x.espera = x.puerta = false; } calla(); }
        if (colaEn_ >= 0 && (colaEn_ -= dt_) < 0) terminar(1);
        if (fuente_) { bandas(); return; }
        if (quedaFrase_ && frase() && van_ < fila_ && cola_[size_t(van_)].ms <= 0 && (cede_ -= dt_ * std::pow(2.f, (q_[Verbo::Velocidad] - 0.5f) * 2)) <= 0) { avanzaFrase_ = true; desde_ = 1e6f; decir(false); avanzaFrase_ = false; }
        if (van_ < fila_ && cola_[size_t(van_)].ms > 0 && (falta_ -= dt_) <= 0) { const float sobra = falta_; if (++van_ < fila_) { partir(); falta_ += sobra; } else calla(); }
    }
    // Al terminar una sílaba en consonante, el ruido no sigue.
    void calla() { Gesto g; g.p = boca_.ahora(); if (fila_ > 0) g.p = cola_[size_t(fila_ - 1)].p; g.p[Postura::Roce] = g.p[Postura::Aire] = 0; g.lento = 15; g.rapido = 12; boca_.ir(g, 1); }

    void notas(VozVerbo& v, float ms) {
        v.edad += ms; v.tono += (double(v.altura) - v.tono) * double(desliza_);
        // El vibrato entra cuando la nota ya se asentó.
        const float f = q_[Verbo::VaivenFondo], entra = std::clamp((v.edad - 180) / 350, 0.f, 1.f);
        const double t = v.tono + double(flexion_) + double(seno_(lfo_) * f * f * 1.6f * entra + humano_ * (8 * vaga_ - 0.45f * (1 - std::min(1.f, boca_.ahora()[Postura::Voz]))));
        // Al cerrar la boca para una consonante, el tono cae un poco: pasa al hablar y al cantar.
        const double h = std::min(hercios(t) * double(v.tiembla), fs_ * 0.4), a = std::pow(2.0, (0.03 + 0.17 * double(q_[Verbo::Coro])) / 12);
        v.d = {h / fs_, h * a / fs_, h / a / fs_, h * 0.5 / fs_}; grave_ = std::min(grave_, float(h));
    }

    double fs_ = 48000, ultimo_ = -1;
    Perillas<Verbo> q_;
    Borde onda_;
    Seno seno_;
    Azar azar_;
    Ganancia gan_;
    Garganta boca_;
    ParLetra* letra_ = nullptr;
    Vocoder voc_;
    ParVoz* voz_ = nullptr;
    ParVoz::Corte silabaVoz_;
    double vPos_ = 0;           // por dónde va la grabación, en marcos
    bool vSuelta_ = false;      // ya pasó de la vocal al final de la sílaba
    const float* oye_ = nullptr;
    int fuente_ = 0;
    float prisa_ = 1, mece_ = 0;
    // La sílaba que se está diciendo, copiada: la letra puede cambiar mientras tanto.
    struct Actual { std::array<Gesto, size_t(kFila)> g{}; int n = 0, sosten = 0; } actual_;
    std::array<Gesto, size_t(kFila)> cola_{};
    int cuenta_ = 0, fila_ = 0, van_ = 0, sigue_ = 0, pedida_ = -1;
    bool hayCola_ = false, quedaFrase_ = false, avanzaFrase_ = false;  // si la línea sigue, y si es ella la que avanza
    float cede_ = 0;
    float dt_ = 0.33f, falta_ = 0, largo_ = 0, desde_ = 0, quieta_ = 0, colaEn_ = -1, soltarEn_ = -1, aprieta_ = 1, golpe_ = 0, golpeMeta_ = 0;
    float fuerte_ = 0, sube_ = 0.01f, cae_ = 0.001f, humano_ = 0, ataque_ = 0.1f, soltar_ = 0.01f, coro_ = 0, sub_ = 0, junta_ = 1, separa_ = 0, nivel_ = 0.5f, corte_ = 0.1f, agudos_ = 1, lfo_ = 0, vaga_ = 0, desliza_ = 1, grave_ = 0;
    std::array<float, 2> baja_{};
};

}  // namespace auroralab
