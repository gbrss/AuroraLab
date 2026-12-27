// Trama: un sintetizador modular. Doce lugares para poner módulos, unidos con cables.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
//
// Dentro de los cables todo es un número por muestra. El sonido va de -1 a 1, los controles de
// 0 a 1, y en las alturas uno es una octava, con cero en el do central. Un cable que vuelve hacia
// atrás llega una muestra tarde, así que cualquier conexión es válida, también en círculo.
#pragma once

#include <memory>

#include "Maquina.h"

namespace auroralab {

// Cuántas entradas y salidas tiene cada módulo, en el orden de Modulo.
struct FormaModulo { int entradas, salidas; };
constexpr FormaModulo kFormas[] = {
    {0, 0}, {3, 4}, {1, 2}, {2, 1}, {0, 3}, {3, 1}, {3, 4}, {3, 2}, {2, 1}, {1, 2}, {1, 2}, {2, 2}, {2, 2}, {1, 1}, {2, 2},
    {3, 2}, {4, 2}, {2, 1}, {2, 1}, {2, 1}, {1, 2}, {2, 2}, {3, 1}, {1, 1}, {1, 1}, {1, 1}, {2, 3}, {0, 2}};
static_assert(sizeof(kFormas) / sizeof(kFormas[0]) == size_t(Modulo::Total), "falta la forma de un módulo");

// El montaje listo para sonar: en qué orden se calcula y la memoria que necesitan los retardos.
struct ParTrama final : Recurso {
    static constexpr int kVoces = 6, kCopias = kVoces + 4;
    Montaje m;
    std::array<int, size_t(kLugares)> orden{}; int cuantos = 0, arpegio = -1; bool eco = false;
    std::array<std::vector<float>, size_t(kLugares * kCopias)> memoria;
    ParTrama() : Recurso(kMontaje) {}

    static std::unique_ptr<ParTrama> armar(const Montaje& pide, double fs) {
        auto r = std::make_unique<ParTrama>();
        for (size_t i = 0; i < size_t(kLugares); ++i) { const int t = pide.modulos[i]; r->m.modulos[i] = t > 0 && t < int(Modulo::Total) ? t : 0; }
        for (size_t i = 0; i <= size_t(kLugares); ++i) for (size_t k = 0; k < 4; ++k) {
            const int c = pide.cables[i][k], de = c / 4, hay = i == size_t(kLugares) ? 2 : kFormas[r->m.modulos[i]].entradas;
            const bool vale = c >= 0 && de <= kLugares && int(k) < hay && c % 4 < (de == kLugares ? 4 : kFormas[r->m.modulos[size_t(de)]].salidas);
            r->m.cables[i][k] = vale ? c : -1;
        }
        r->ordenar(); r->reservar(fs);
        return r;
    }
    void reservar(double fs) {
        for (size_t i = 0; i < size_t(kLugares); ++i) {
            const Modulo t = Modulo(m.modulos[i]);
            const size_t n = t == Modulo::Eco ? size_t(fs * 1.1) + 8 : t == Modulo::Cuerda ? size_t(fs / 20) + 8 : t == Modulo::Coro ? size_t(fs * 0.04) + 8 : 0;
            for (size_t v = 0; v < size_t(kCopias); ++v) memoria[i * size_t(kCopias) + v].assign(n, 0.f);
        }
    }
private:
    // Solo cuenta lo que llega a la salida, y cada módulo va después de los que lo alimentan.
    void ordenar() {
        // El arpegio no necesita cables: toca las teclas de toda la máquina. Si hay varios, manda el primero.
        for (int i = kLugares - 1; i >= 0; --i) if (m.modulos[size_t(i)] == int(Modulo::Arpegio)) arpegio = i;
        std::array<bool, size_t(kLugares)> sirve{}, listo{};
        for (int c : m.cables[size_t(kLugares)]) if (c >= 0 && c / 4 < kLugares) sirve[size_t(c / 4)] = true;
        for (int vuelta = 0; vuelta < kLugares; ++vuelta) for (size_t i = 0; i < size_t(kLugares); ++i) if (sirve[i]) for (int c : m.cables[i]) if (c >= 0 && c / 4 < kLugares) sirve[size_t(c / 4)] = true;
        int faltan = 0; for (size_t i = 0; i < size_t(kLugares); ++i) { if (sirve[i] && m.modulos[i]) ++faltan; else { sirve[i] = false; listo[i] = true; } if (sirve[i] && m.modulos[i] == int(Modulo::Eco)) eco = true; }
        while (faltan > 0) {
            int sale = -1, primero = -1;
            for (size_t i = 0; i < size_t(kLugares) && sale < 0; ++i) {
                if (listo[i]) continue;
                if (primero < 0) primero = int(i);
                bool puede = true; for (int c : m.cables[i]) if (c >= 0 && c / 4 < kLugares && !listo[size_t(c / 4)]) puede = false;
                if (puede) sale = int(i);
            }
            if (sale < 0) sale = primero;  // un círculo: se corta aquí
            listo[size_t(sale)] = true; orden[size_t(cuantos++)] = sale; --faltan;
        }
    }
};

struct EstadoModulo { std::array<double, 5> f{}; std::array<float, 16> s{}; std::array<int, 4> n{}; };

struct VozTrama : VozBase {
    std::array<EstadoModulo, size_t(kLugares)> e{};
    std::array<std::array<float, 4>, size_t(kLugares + 1)> sale{};
    double tono = 60; float amp = 0, dl = 0, dr = 0, ul = 0, ur = 0, sl = 0, sr = 0, saltoL = 0, saltoR = 0, suerte = 0;
    int quieta = 0; bool dispara = false, salta = false;
};

class SinteTrama final : public Polifonica<VozTrama, ParTrama::kVoces> {
    using Base = Polifonica<VozTrama, ParTrama::kVoces>;
public:
    static constexpr int kControl = 16;
    ~SinteTrama() override { delete r_; }
    void preparar(double fs) override {
        fs_ = fs; dt_ = 1 / fs; gan_.preparar(fs); preparado(fs); entra_ = coeficiente(0.0006, fs); dc_ = coeficiente(1 / (2 * kPi * 6), fs); ruido_ = escalaRuido(fs);
        if (r_) r_->reservar(fs);
        callar();
    }
    void callar() override { callarVoces(); q_.saltar(); cuenta_ = 0; ultimo_ = -1; nPuestas_ = 0; nTeclas_ = nToca_ = 0; }
    void param(int p, float v) override { if (p >= 0 && p < int(Trama::Total)) q_.poner(p, v); }
    void ritmo(double pasosPorMuestra, double donde) override { paso_ = pasosPorMuestra; arpSuelto_ = donde < 0; if (!arpSuelto_) arpDonde_ = donde; }

    // Al cambiar un cable, las notas que suenan siguen: cada módulo que se queda en su lugar
    // conserva su estado, y el salto que quede al final se reparte en unas milésimas.
    Recurso* recibir(Recurso* r) override {
        if (r->clase != Recurso::kMontaje) return r;
        auto* n = static_cast<ParTrama*>(r); ParTrama* antes = r_;
        for (size_t i = 0; i < size_t(kLugares); ++i) {
            const bool sigue = antes && antes->m.modulos[i] == n->m.modulos[i];
            for (size_t v = 0; v < voces_.size(); ++v) {
                if (sigue) { auto &a = antes->memoria[i * voces_.size() + v], &b = n->memoria[i * voces_.size() + v]; if (a.size() == b.size()) a.swap(b); else voces_[v].e[i] = {}; }
                else { voces_[v].e[i] = {}; voces_[v].sale[i] = {}; estrenar(voces_[v], i, Modulo(n->m.modulos[i])); }
            }
        }
        // Poner, quitar o mover el arpegio cambia quién toca las notas: se parte de cero.
        if ((antes ? antes->arpegio : -1) != n->arpegio) soltarTodo();
        r_ = n; cuenta_ = 0; for (auto& v : voces_) v.salta = v.viva;
        return antes;
    }

    // Con el arpegio puesto, las teclas solo se anotan: quien toca es él.
    bool activa() const override { return nTeclas_ > 0 || Base::activa(); }
    void on(int altura, float fuerza) override {
        if (!r_ || r_->arpegio < 0) { tocar(altura, fuerza); return; }
        if (!activa()) despertar();
        const bool primera = !nTeclas_;
        dejar(altura); if (nTeclas_ == int(teclas_.size())) dejar(teclas_[0].altura);
        teclas_[size_t(nTeclas_++)] = {altura, fuerza};
        if (primera) { arpVa_ = 0; arpEspera_ = true; }
    }
    void off(int altura) override {
        if (!r_ || r_->arpegio < 0) { soltar(altura); return; }
        dejar(altura); if (!nTeclas_) arpCalla();
    }
    void soltarTodo() override { nPuestas_ = nTeclas_ = nToca_ = 0; Base::soltarTodo(); }

    // Con una sola voz, las notas se ligan y al soltar una se vuelve a la anterior.
    void tocar(int altura, float fuerza) {
        if (!una()) { Base::on(altura, fuerza); return; }
        quitar(altura); if (nPuestas_ == int(puestas_.size())) quitar(puestas_[0]);
        puestas_[size_t(nPuestas_++)] = altura;
        VozTrama* e = nullptr; for (auto& v : voces_) if (v.viva && !v.muere) { if (!e || v.turno > e->turno) e = &v; }
        for (auto& v : voces_) if (v.viva && !v.muere && &v != e) v.muere = true;
        if (!e) { Base::on(altura, fuerza); return; }
        e->altura = altura; e->fuerza = fuerza; if (!e->puerta) { e->puerta = true; e->dispara = true; e->suerte = azar_(); } if (q_[Trama::Deslizar] <= 0.01f) e->tono = altura; ultimo_ = altura;
    }
    void soltar(int altura) {
        if (!una()) { Base::off(altura); return; }
        quitar(altura);
        for (auto& v : voces_) { if (!v.viva || v.muere || v.altura != altura) continue; if (nPuestas_) { v.altura = puestas_[size_t(nPuestas_ - 1)]; if (q_[Trama::Deslizar] <= 0.01f) v.tono = v.altura; ultimo_ = v.altura; } else v.puerta = false; }
    }

    void siguiente(float& l, float& r) override {
        if (cuenta_-- <= 0) { lento(); cuenta_ = kControl - 1; }
        if (nTeclas_) arpegiar();
        l = r = 0;
        for (size_t i = 0; i < voces_.size(); ++i) {
            VozTrama& v = voces_[i];
            if (!v.viva || !avanza(v)) continue;
            auto& t = v.sale[size_t(kLugares)];
            t[0] = float((v.tono + double(flexion_) - 60) / 12); t[1] = v.puerta && !v.dispara ? 1.f : 0.f; t[2] = v.toque; t[3] = v.suerte; v.dispara = false;
            float a = 0, b = 0;
            if (r_) {
                for (int k = 0; k < r_->cuantos; ++k) { const size_t s = size_t(r_->orden[size_t(k)]); calcular(v, i, s); for (float& x : v.sale[s]) x = acotar(x); }
                const auto& c = r_->m.cables[size_t(kLugares)];
                a = c[0] >= 0 ? v.sale[size_t(c[0] / 4)][size_t(c[0] % 4)] : c[1] >= 0 ? v.sale[size_t(c[1] / 4)][size_t(c[1] % 4)] : 0;
                b = c[1] >= 0 ? v.sale[size_t(c[1] / 4)][size_t(c[1] % 4)] : a;
            }
            // Lo que no se mueve no suena: se quita, sin tocar los graves.
            v.dl += (a - v.dl) * dc_; v.dr += (b - v.dr) * dc_; a -= v.dl; b -= v.dr;
            // La puerta de salida garantiza que toda nota se apague, tenga o no envolvente.
            if (v.puerta) { v.amp += (1 - v.amp) * entra_; v.quieta = 0; } else {
                v.amp -= v.amp * soltar_;
                if (std::fabs(a) + std::fabs(b) < 3e-5f) ++v.quieta; else v.quieta = 0;
                if (v.amp < 1e-4f || v.quieta > calma_) { v.viva = v.muere = false; continue; }
            }
            a *= v.amp * v.corte; b *= v.amp * v.corte;
            if (v.salta) { v.saltoL = v.ul - a; v.saltoR = v.ur - b; v.salta = false; }
            a += v.saltoL; b += v.saltoR; v.saltoL -= v.saltoL * junta_; v.saltoR -= v.saltoR * junta_;
            v.ul = a; v.ur = b; l += a; r += b;
        }
        const float g = gan_.paso(); l = curva(l * g); r = curva(r * g);
    }

private:
    bool una() const { return q_.paso(Trama::Voces, 2) == 1; }
    void quitar(int n) { int k = 0; for (int i = 0; i < nPuestas_; ++i) if (puestas_[size_t(i)] != n) puestas_[size_t(k++)] = puestas_[size_t(i)]; nPuestas_ = k; }
    struct Tecla { int altura; float fuerza; };
    void dejar(int n) { int k = 0; for (int i = 0; i < nTeclas_; ++i) if (teclas_[size_t(i)].altura != n) teclas_[size_t(k++)] = teclas_[size_t(i)]; nTeclas_ = k; }
    void arpCalla() { for (int i = 0; i < nToca_; ++i) soltar(toca_[size_t(i)]); nToca_ = 0; }
    // Una muestra del arpegio. Los pasos caen en la rejilla de la canción: si se toca apenas tarde
    // suena de inmediato, y si no, espera al paso que viene. Con la canción detenida, parte al tocar.
    void arpegiar() {
        const size_t lugar = size_t(r_->arpegio); const double paso = kCompas[1 + posicion(lugar, 0, kCompases - 1)];
        if (arpEspera_ && arpSuelto_) arpDonde_ = 0;
        const double t = arpDonde_ / paso + 1e-7, k = std::floor(t); const float q = float(t - k);
        const bool cerca = double(q) * paso < 0.3, nuevo = k != arpUltimo_ ? cerca || k == arpUltimo_ + 1 : arpEspera_ && cerca;
        arpDonde_ += paso_; arpUltimo_ = k;
        const float largo = 0.05f + perilla(lugar, 3) * 0.95f;
        if (!nuevo) { if (nToca_ && largo < 0.995f && q >= largo) arpCalla(); return; }
        arpEspera_ = false;
        const int n = nTeclas_, orden = posicion(lugar, 1, 6), oct = 1 + posicion(lugar, 2, 4), total = n * oct, va = arpVa_++;
        std::array<Tecla, 16> s = teclas_; if (orden != 4) std::sort(s.begin(), s.begin() + n, [](const Tecla& a, const Tecla& b) { return a.altura < b.altura; });
        const int vuelta = orden == 5 ? oct : orden == 2 ? std::max(1, 2 * total - 2) : total, i = va % vuelta;
        const std::array<int, 16> antes = toca_; const int habia = nToca_; nToca_ = 0;
        if (std::fabs(azar_()) <= perilla(lugar, 5) + 0.001f) {
            const float peso = i == 0 ? 1.f : 1 - perilla(lugar, 4) * 0.65f; arpValor_ = vuelta > 1 ? float(i) / float(vuelta - 1) : 0.f;
            const auto suena = [&](int cual) { const Tecla& x = s[size_t(cual % n)]; const int h = x.altura + 12 * (cual / n); if (h > 127) return; toca_[size_t(nToca_++)] = h; };
            int cual = i;
            if (orden == 1) cual = total - 1 - i; else if (orden == 2) cual = i < total ? i : 2 * total - 2 - i;
            else if (orden == 3) { cual = std::min(total - 1, int(std::fabs(azar_()) * float(total))); if (cual == arpCual_ && total > 1) cual = (cual + 1) % total; arpCual_ = cual; }
            if (orden == 5) for (int j = 0; j < n; ++j) suena(i * n + j); else suena(cual);
            // Primero las nuevas y después se sueltan las de antes, para que con una sola voz se liguen.
            const bool liga = largo >= 0.995f; if (!liga) for (int j = 0; j < habia; ++j) soltar(antes[size_t(j)]);
            const std::array<int, 16> ahora = toca_;
            for (int j = 0; j < nToca_; ++j) { float f = 0.8f; for (int z = 0; z < n; ++z) if ((ahora[size_t(j)] - s[size_t(z)].altura) % 12 == 0) f = s[size_t(z)].fuerza; tocar(ahora[size_t(j)], std::max(0.05f, f * peso)); }
            if (liga) for (int j = 0; j < habia; ++j) { bool sigue = false; for (int z = 0; z < nToca_; ++z) sigue |= ahora[size_t(z)] == antes[size_t(j)]; if (!sigue) soltar(antes[size_t(j)]); }
        } else for (int j = 0; j < habia; ++j) soltar(antes[size_t(j)]);
    }
    static float acotar(float x) { return x > -8.f ? (x < 8.f ? x : 8.f) : -8.f; }  // también arregla lo que no es un número
    // Recta hasta la mitad y redonda después: un círculo que se descontrola satura, no revienta.
    static float curva(float x) { const float a = std::fabs(x); if (a <= 0.6f) return x; const float y = 0.6f + 0.4f * std::tanh((a - 0.6f) / 0.4f); return x < 0 ? -y : y; }
    static float satura(float x) { x = x < -3 ? -3 : x > 3 ? 3 : x; return x * (27 + x * x) / (27 + 9 * x * x); }
    static float tangente(float x) { const float q = x * x; return x * (15 - q) / (15 - 6 * q); }

    void despertar() override { q_.saltar(); cuenta_ = 0; lento(); gan_.saltar(); }
    void iniciar(VozTrama& v, bool nueva) override {
        const double desde = ultimo_ >= 0 && q_[Trama::Deslizar] > 0.01f ? ultimo_ : double(v.altura);
        if (nueva) {
            v.e = {}; v.sale = {}; v.amp = v.dl = v.dr = v.ul = v.ur = v.saltoL = v.saltoR = 0; v.quieta = 0; v.tono = desde; v.salta = false;
            if (r_) for (size_t i = 0; i < size_t(kLugares); ++i) estrenar(v, i, Modulo(r_->m.modulos[i]));
            if (una() && !nPuestas_) puestas_[size_t(nPuestas_++)] = v.altura;
        }
        v.dispara = true; v.suerte = azar_(); ultimo_ = double(v.altura);
    }
    void estrenar(VozTrama& v, size_t i, Modulo t) {
        EstadoModulo& e = v.e[i]; e.s[14] = -99;  // nada guardado todavía
        if (t == Modulo::Oscilador) e.f[0] = 0.5;
        if (t == Modulo::Enjambre) for (auto& f : e.f) f = 0.5 + 0.5 * double(azar_());
        if (t == Modulo::Secuencia) e.n[0] = -1;
    }

    float perilla(size_t i, int k) const { return q_[int(i) * kPerillas + k]; }
    int posicion(size_t i, int k, int n) const { return std::clamp(int(q_.meta[i * size_t(kPerillas) + size_t(k)] * float(n - 1) + 0.5f), 0, n - 1); }
    static float doble(float x) { return x * 2 - 1; }
    static float libre(float x) { return std::fabs(x) < 0.02f ? 0.f : x; }  // al centro, nada
    // Cuántos pasos dura cada división. La primera es "libre".
    static constexpr double kCompas[] = {0, 0.5, 1, 4 / 3.0, 2, 8 / 3.0, 3, 4, 8, 16, 32, 64};
    static constexpr int kCompases = 12;

    // Lo que cambia despacio se calcula una vez cada 16 muestras, y es igual para todas las voces.
    void lento() {
        const float dt = float(kControl / fs_);
        q_.acercar(1.f - std::exp(-dt / 0.01f));
        const float v = q_[Trama::Volumen], d = q_[Trama::Deslizar], s = q_[Trama::Soltar];
        gan_.meta = v * v * 0.6f; soltar_ = coeficiente(0.004 + double(s * s * s) * 4, fs_); junta_ = coeficiente(0.004, fs_);
        desliza_ = d < 0.01f ? 1.f : 1.f - std::exp(-dt / (0.01f + d * d * 0.45f));
        calma_ = int(fs_ * (r_ && r_->eco ? 1.2 : 0.25));
        for (auto& x : voces_) if (x.viva) x.tono += (double(x.altura) - x.tono) * double(desliza_);
        if (!r_) return;
        const auto seg = [&](float x, double a, double b) { return coeficiente(a + double(x * x) * b, fs_); };
        for (int k = 0; k < r_->cuantos; ++k) {
            const size_t i = size_t(r_->orden[size_t(k)]); auto& c = c_[i]; const auto p = [&](int n) { return perilla(i, n); };
            const auto afina = [&](int oct, int semi, int fino) { return float(posicion(i, oct, 7) - 3) + float(posicion(i, semi, 25) - 12) / 12 + (fino < 0 ? 0.f : doble(p(fino)) / 12); };
            switch (Modulo(r_->m.modulos[i])) {
                case Modulo::Oscilador: c[0] = afina(0, 1, 2); c[1] = 0.5f - p(3) * 0.47f; c[2] = p(4) * p(4) * 6; c[3] = p(5) * 0.47f; break;
                case Modulo::Enjambre: { c[0] = afina(0, 1, -1); const float an = p(2) * p(2) * 0.9f; static constexpr float ab[5] = {0, -1, 0.93f, -0.46f, 0.51f}; for (int n = 0; n < 5; ++n) c[size_t(1 + n)] = std::exp2(ab[n] * an / 12); const float m = p(3), g = 1 / std::sqrt(1 + 4 * m * m); c[6] = g; c[7] = m * g; break; }
                case Modulo::Operador: { static constexpr float rel[16] = {0.25f, 0.5f, 1, 1.41f, 2, 2.5f, 3, 3.5f, 4, 5, 6, 7, 8, 9, 11, 14}; c[0] = std::log2(rel[posicion(i, 0, 16)]) + doble(p(1)) / 12; c[1] = p(2) * p(2) * 2.2f; c[2] = p(3) * p(3) * 0.32f; break; }
                case Modulo::Ruido: c[0] = coeficiente(1 / (2 * kPi * 60 * std::pow(2.0, double(p(0)) * 8.4)), fs_); c[1] = float((0.5 + std::pow(double(p(1)), 3) * 900) / fs_); break;
                case Modulo::Cuerda: c[0] = float(posicion(i, 0, 7) - 3); c[1] = 0.08f + p(1) * p(1) * p(1) * 14; c[2] = (1 - p(2)) * 0.72f; c[3] = p(3); break;
                case Modulo::Filtro: c[0] = p(0) * 9 - 3.7f; c[1] = 2 - p(1) * 1.93f; c[2] = libre(doble(p(2))) * 6; c[3] = libre(doble(p(3))) * 6; c[4] = p(4); break;
                case Modulo::Escalera: c[0] = p(0) * 9 - 3.7f; c[1] = p(1) * 4.15f; c[2] = libre(doble(p(2))) * 6; c[3] = libre(doble(p(3))) * 6; c[4] = p(4); c[5] = 0.7f + p(5) * p(5) * 7; c[6] = (1 + p(1) * 1.6f) / std::max(1.f, c[5] * 0.6f); break;
                case Modulo::Vocal: c[0] = p(0) * 4; c[1] = 0.35f - p(1) * 0.3f; c[2] = p(2) * 4; break;
                case Modulo::Envolvente: c[0] = seg(p(0), 0.0006, 2.2); c[1] = seg(p(1), 0.004, 2.6); c[2] = p(2); c[3] = seg(p(3), 0.004, 2.6); c[4] = p(4); break;
                case Modulo::Golpe: c[0] = p(0) * p(0) * float(fs_) * 2; c[1] = float(dt_ / (0.0005 + double(p(1) * p(1)) * 2)); c[2] = float(dt_ / (0.004 + double(p(2) * p(2) * p(2)) * 6)); c[3] = 1 + p(3) * 7; c[4] = float(posicion(i, 4, 2)); break;
                case Modulo::Vaiven: { const int n = posicion(i, 3, kCompases); c[0] = n ? float(paso_ / kCompas[n]) : float(0.03 * std::pow(2.0, double(p(0)) * 10.5) * dt_); c[1] = float(posicion(i, 1, 5)); c[2] = float(dt_ / (0.001 + double(p(2) * p(2)) * 4)); break; }
                case Modulo::Azar: c[0] = float(0.1 * std::pow(2.0, double(p(0)) * 9) * dt_); c[1] = coeficiente(0.0008 + double(p(1) * p(1)) * 0.6, fs_); break;
                case Modulo::Reloj: c[0] = float(paso_ / kCompas[1 + posicion(i, 0, kCompases - 1)]); c[1] = 0.05f + p(1) * 0.9f; c[2] = p(2); break;
                case Modulo::Secuencia: for (int n = 0; n < 6; ++n) { c[size_t(n)] = float(posicion(i, n, 25) - 12) / 12; c[size_t(6 + n)] = p(n); } break;
                case Modulo::Nivel: c[0] = p(0) * p(0) * 1.6f; break;
                case Modulo::Mezcla: for (int n = 0; n < 4; ++n) c[size_t(n)] = p(n) * p(n); c[4] = p(4) * p(4) * 1.6f; break;
                case Modulo::Anillo: c[0] = p(0); break;
                case Modulo::Pliegue: c[0] = float(posicion(i, 0, 3)); c[1] = p(1); c[2] = doble(p(2)) * 0.8f; c[3] = p(3) * p(3) * 1.6f; break;
                case Modulo::Eco: { const int n = posicion(i, 1, kCompases); c[0] = float(std::min(n ? kCompas[n] / std::max(1e-9, paso_) : (0.001 + double(p(0) * p(0)) * 0.99) * fs_, fs_)); c[1] = p(2) * 1.02f; c[2] = 0.08f + p(3) * 0.92f; c[3] = p(4); c[4] = coeficiente(0.05, fs_); break; }
                case Modulo::Coro: c[0] = float((0.05 + double(p(0) * p(0)) * 6) * dt_); c[1] = float((0.0002 + double(p(1)) * 0.006) * fs_); c[2] = p(2); c[3] = float(0.012 * fs_); break;
                case Modulo::Lados: c[0] = doble(p(0)); c[1] = doble(p(1)); break;
                case Modulo::Cruce: c[0] = p(0); c[1] = doble(p(1)); break;
                case Modulo::Control: c[0] = libre(doble(p(0))) * 2; c[1] = libre(doble(p(1))) * 2; c[2] = p(2) < 0.005f ? 1.f : coeficiente(double(p(2) * p(2)) * 1.5, fs_); break;
                case Modulo::Escala: c[0] = float(posicion(i, 0, 7)); c[1] = p(1) * 4; break;
                case Modulo::Bits: c[0] = std::exp2(1 + p(0) * 13); c[1] = float(std::min(1.0, 200 * std::pow(2.0, double(p(1)) * 8) * dt_)); break;
                case Modulo::Logica: c[0] = p(0); break;
                default: break;
            }
        }
    }

    // Un módulo, una muestra.
    void calcular(VozTrama& v, size_t copia, size_t i) {
        const auto& cable = r_->m.cables[i]; auto& c = c_[i]; auto& y = v.sale[i]; auto& e = v.e[i]; auto& s = e.s;
        const auto hay = [&](size_t k) { return cable[k] >= 0; };
        const auto en = [&](size_t k, float normal) { const int d = cable[k]; return d >= 0 ? v.sale[size_t(d / 4)][size_t(d % 4)] : normal; };
        const auto& tecla = v.sale[size_t(kLugares)];
        // La nota de una fuente es la de la tecla más lo que llegue por el cable, así una secuencia se toca en cualquier tono.
        const auto nota = [&] { return cable[0] < 0 || cable[0] == kLugares * 4 ? tecla[0] : tecla[0] + en(0, 0); };
        // La frecuencia de una altura, que se recalcula solo si cambió. Queda en fracción de la de muestreo.
        const auto avance = [&](float o) { if (o != s[14]) { s[14] = o; s[15] = float(std::min(0.45, 261.6255653 * dt_ * double(std::exp2(std::clamp(o, -8.f, 7.f))))); } return s[15]; };
        // Una puerta que se acaba de abrir.
        const auto abre = [&](float x, size_t k) { const bool si = x > 0.5f, antes = s[k] > 0.5f; s[k] = si ? 1.f : 0.f; return si && !antes; };
        const auto memoria = [&]() -> std::vector<float>& { return r_->memoria[i * size_t(ParTrama::kCopias) + copia]; };
        // Lee una memoria circular "atras" muestras antes. Lo que aún no se escribe en esta nota es silencio.
        const auto lee = [&](const std::vector<float>& d, int w, int lleno, float atras) {
            const int n = int(d.size()), k = int(atras); const float q = atras - float(k);
            const auto m = [&](int j) { if (j > lleno) return 0.f; int x = w - j; if (x < 0) x += n; return d[size_t(x)]; };
            const float c0 = m(k - 1), c1 = m(k), c2 = m(k + 1), c3 = m(k + 2);
            return c1 + 0.5f * q * (c2 - c0 + q * (2 * c0 - 5 * c1 + 4 * c2 - c3 + q * (3 * (c1 - c2) + c3 - c0)));
        };
        const auto corta = [&](float en1, float en2, float nota) { const float o = c[0] + c[2] * en1 + c[3] * en2 + c[4] * nota; if (o != s[14]) { s[14] = o; s[15] = tangente(float(kPi) * std::min(0.44f, float(261.6255653 * dt_) * std::exp2(std::clamp(o, -4.f, 7.f)))); } return s[15]; };
        switch (Modulo(r_->m.modulos[i])) {
            case Modulo::Oscilador: {
                double d = double(avance(nota() + c[0]));
                if (hay(1)) d = std::clamp(d * double(1 + c[2] * en(1, 0)), 0.0, 0.45);
                const float a = std::clamp(c[1] + (hay(2) ? c[3] * en(2, 0) : 0.f), 0.02f, 0.98f);
                const double f = e.f[0]; double g = f + double(a); if (g >= 1) g -= 1;
                if (d < 1e-7) d = 1e-7;
                const float z1 = borde_.sierra(f, d); y[0] = z1 * 0.8f; y[1] = (borde_.sierra(g, d) - z1) * 0.7f; y[2] = borde_.triangulo(f, d) * 0.95f; y[3] = seno_(float(f));
                e.f[0] = f + d; if (e.f[0] >= 1) e.f[0] -= 1; break;
            }
            case Modulo::Enjambre: {
                const double d = double(avance(nota() + c[0])); float l = 0, r = 0; static constexpr float lado[5] = {0, -0.9f, 0.9f, 0.55f, -0.55f};
                for (size_t n = 0; n < 5; ++n) { const double q = std::min(0.45, d * double(c[1 + n])); const float x = borde_.sierra(e.f[n], q) * (n ? c[7] : c[6]) * 0.62f; l += x * (1 - lado[n]); r += x * (1 + lado[n]); e.f[n] += q; if (e.f[n] >= 1) e.f[n] -= 1; }
                y[0] = l; y[1] = r; break;
            }
            case Modulo::Operador: {
                const double d = double(avance(nota() + c[0]));
                const float x = seno_(float(e.f[0]) + (hay(1) ? c[1] * en(1, 0) : 0.f) + c[2] * (s[0] + s[1])); s[1] = s[0]; s[0] = x; y[0] = x; e.f[0] += d; if (e.f[0] >= 1) e.f[0] -= 1; break;
            }
            case Modulo::Ruido: {
                const float w = azar_();
                s[0] += (w - s[0]) * c[0]; y[0] = s[0] * ruido_ * 0.8f;
                // Rosa: tres filtros sumados siguen de cerca los tres decibeles por octava.
                s[1] = 0.99765f * s[1] + w * 0.099046f; s[2] = 0.963f * s[2] + w * 0.2965164f; s[3] = 0.57f * s[3] + w * 1.0526913f; y[1] = (s[1] + s[2] + s[3] + w * 0.1848f) * 0.2f * ruido_;
                s[4] = std::fabs(azar_()) < c[1] ? azar_() : s[4] * 0.55f; y[2] = s[4]; break;
            }
            case Modulo::Cuerda: {
                auto& d = memoria(); if (d.empty()) break;
                const float a = std::clamp(avance(nota() + c[0]), float(20.5 * dt_), 0.2f), periodo = 1 / a;
                if (s[13] != a || s[12] != c[1] || s[11] != c[2]) { s[13] = a; s[12] = c[1]; s[11] = c[2]; const float w0 = 2 * float(kPi) * a, b = c[2]; s[10] = (std::atan2(b * std::sin(w0), 1 - b * std::cos(w0)) - std::atan(dc_ / w0)) / w0; s[9] = std::pow(10.f, -3 * periodo / (float(fs_) * c[1])); }
                if (abre(en(2, tecla[1]), 0)) { e.n[2] = int(periodo); s[8] = 0.35f + 0.65f * tecla[2]; }
                float x = en(1, 0) * 0.5f;
                if (e.n[2] > 0) { --e.n[2]; s[2] += (azar_() * ruido_ - s[2]) * (0.25f + 0.6f * (1 - c[2])); x += s[2] * c[3] * s[8]; }
                const float z = lee(d, e.n[0], e.n[1], std::max(1.f, periodo - s[10] - 1)); s[1] = (1 - c[2]) * z + c[2] * s[1];
                if (++e.n[0] >= int(d.size())) e.n[0] = 0;
                if (e.n[1] < int(d.size()) - 4) ++e.n[1];
                const float w = s[9] * s[1] + x; s[3] += (w - s[3]) * dc_; d[size_t(e.n[0])] = acotar(w - s[3]); y[0] = z * 2.4f + x * 0.7f; break;
            }
            case Modulo::Filtro: {
                const float g = corta(en(1, 0), en(2, 0), tecla[0]), k = c[1], x = en(0, 0), hp = (x - (g + k) * s[0] - s[1]) / (1 + g * (g + k));
                const float v1 = g * hp, bp = v1 + s[0]; s[0] = acotar(bp + v1); const float v2 = g * bp, lp = v2 + s[1]; s[1] = acotar(lp + v2);
                y[0] = lp; y[1] = bp * std::min(k, 1.f) * 1.2f; y[2] = hp; y[3] = lp + hp; break;
            }
            case Modulo::Escalera: {
                const float g = corta(en(1, 0), en(2, 0), tecla[0]), G = g / (1 + g), h = 1 / (1 + g), x = en(0, 0) * c[5];
                const float S = (((s[0] * G + s[1]) * G + s[2]) * G + s[3]) * h, G4 = G * G * G * G;
                float u = satura((x - c[1] * S) / (1 + c[1] * G4)); float dos = 0;
                for (size_t n = 0; n < 4; ++n) { const float q = (u - s[n]) * G, z = q + s[n]; s[n] = z + q; u = z; if (n == 1) dos = z; }
                y[0] = u * c[6]; y[1] = dos * c[6]; break;
            }
            case Modulo::Vocal: {
                if (e.n[0]-- <= 0) {
                    e.n[0] = kControl - 1; static constexpr float F[5][3] = {{750, 1250, 2550}, {480, 1900, 2600}, {290, 2250, 3000}, {480, 850, 2500}, {320, 700, 2350}};
                    const float q = std::clamp(c[0] + c[2] * en(1, 0), 0.f, 4.f); const size_t k = std::min(size_t(3), size_t(q)); const float m = q - float(k);
                    for (size_t n = 0; n < 3; ++n) s[6 + n] = tangente(float(kPi) * std::min(0.4f, (F[k][n] + (F[k + 1][n] - F[k][n]) * m) * float(dt_)));
                }
                static constexpr float A[3] = {1, 0.6f, 0.32f}; const float x = en(0, 0); float t = 0;
                for (size_t n = 0; n < 3; ++n) { const float g = s[6 + n], k = c[1] / (1 + float(n) * 0.5f), hp = (x - (g + k) * s[2 * n] - s[2 * n + 1]) / (1 + g * (g + k)), v1 = g * hp, bp = v1 + s[2 * n], v2 = g * bp; s[2 * n] = acotar(bp + v1); const float lp = v2 + s[2 * n + 1]; s[2 * n + 1] = acotar(lp + v2); t += bp * k * A[n]; }
                y[0] = t * (1.6f + (0.35f - c[1]) * 5); break;
            }
            case Modulo::Envolvente: {
                const float p = en(0, tecla[1]); if (abre(p, 1)) { s[2] = 1; s[3] = 1 - c[4] + c[4] * tecla[2]; }
                if (p <= 0.5f) { s[0] -= s[0] * c[3]; s[2] = 0; } else if (s[2] > 0) { s[0] += c[0] * (1.25f - s[0]); if (s[0] >= 1) { s[0] = 1; s[2] = 0; } } else s[0] += (c[2] - s[0]) * c[1];
                s[4] += (s[3] - s[4]) * 0.05f; y[0] = s[0] * s[4]; y[1] = 1 - y[0]; break;
            }
            case Modulo::Golpe: {
                // Espera, sube y baja sin importar cuánto dure la nota. Puede repetirse sola.
                if (abre(en(0, tecla[1]), 1)) { e.n[0] = 1; s[2] = 0; }
                if (e.n[0] == 1) { if ((s[2] += 1) >= c[0]) e.n[0] = 2; } else if (e.n[0] == 2) { s[0] += c[1]; if (s[0] >= 1) { s[0] = 1; e.n[0] = 3; } } else if (e.n[0] == 3) { s[0] -= c[2]; if (s[0] <= 0) { s[0] = 0; e.n[0] = c[4] > 0 ? 1 : 0; s[2] = 0; } }
                if (e.n[0] == 2) y[0] = s[0]; else { const float q = c[3]; y[0] = s[0] * std::exp((s[0] - 1) * (q - 1)); }
                y[1] = 1 - y[0]; break;
            }
            case Modulo::Vaiven: {
                if (hay(0) ? abre(en(0, 0), 1) : e.n[0] == 0) { e.f[0] = 0; s[2] = 0; } e.n[0] = 1;
                const float f = float(e.f[0]); float x = 0;
                switch (int(c[1])) { case 0: x = seno_(f); break; case 1: x = f < 0.25f ? 4 * f : f < 0.75f ? 2 - 4 * f : 4 * f - 4; break; case 2: x = 2 * f - 1; break; case 3: x = 1 - 2 * f; break; default: x = f < 0.5f ? 1.f : -1.f; }
                s[2] = std::min(1.f, s[2] + c[2]); s[3] += (x * s[2] - s[3]) * std::min(1.f, 0.02f + c[0] * 40);
                y[0] = s[3]; y[1] = 0.5f + 0.5f * s[3];
                e.f[0] += std::min(0.45, double(c[0]) * (hay(1) ? double(std::exp2(std::clamp(en(1, 0) * 3, -6.f, 6.f))) : 1.0)); if (e.f[0] >= 1) e.f[0] -= 1; break;
            }
            case Modulo::Azar: {
                bool ya = !e.n[0]; e.n[0] = 1;
                if (hay(0)) ya |= abre(en(0, 0), 1); else { e.f[0] += double(c[0]); if (e.f[0] >= 1) { e.f[0] -= 1; ya = true; } }
                if (ya) s[2] = hay(1) ? en(1, 0) : azar_();
                s[3] += (s[2] - s[3]) * 0.03f; s[4] += (s[2] - s[4]) * c[1]; y[0] = s[3]; y[1] = s[4]; break;
            }
            case Modulo::Reloj: {
                if (abre(en(0, tecla[1]), 1) || !e.n[0]) { e.n[0] = 1; e.f[0] = 0; s[2] = std::fabs(azar_()) <= c[2] ? 1.f : 0.f; }
                y[0] = e.f[0] < double(c[1]) ? s[2] : 0.f; e.f[0] += double(c[0]); if (e.f[0] >= 1) { e.f[0] -= std::floor(e.f[0]); s[2] = std::fabs(azar_()) <= c[2] ? 1.f : 0.f; } break;
            }
            case Modulo::Secuencia: {
                if (abre(en(1, tecla[1]), 1)) { e.n[0] = -1; e.f[0] = 1; if (hay(0) && en(0, 0) <= 0.5f) e.n[0] = 0; }
                bool ya; if (hay(0)) ya = abre(en(0, 0), 2); else { e.f[0] += paso_; ya = e.f[0] >= 1; if (ya) e.f[0] -= std::floor(e.f[0]); }
                if (ya) e.n[0] = (e.n[0] + 1) % 6;
                const size_t k = size_t(std::max(0, e.n[0])); y[0] = c[k]; s[3] += (c[6 + k] - s[3]) * 0.03f; y[1] = s[3]; break;
            }
            case Modulo::Nivel: { const float g = c[0] * en(2, 1); y[0] = en(0, 0) * g; y[1] = en(1, 0) * g; break; }
            case Modulo::Mezcla: { float t = 0; for (size_t n = 0; n < 4; ++n) if (hay(n)) t += en(n, 0) * c[n]; y[0] = t * c[4]; y[1] = -y[0]; break; }
            case Modulo::Anillo: { const float a = en(0, 0); y[0] = a + (a * en(1, 0) - a) * c[0]; break; }
            case Modulo::Pliegue: {
                // Se usa la integral de la curva entre una muestra y la siguiente: así dobla sin ruido digital.
                const float q = std::clamp(c[1] + (hay(1) ? en(1, 0) : 0.f), 0.f, 1.5f); const int f = int(c[0]);
                const double x = double(en(0, 0) + c[2]) * (f == 2 ? 0.25 + double(q) * 2.2 : 0.6 + double(q * q) * 14);
                const auto F = [&](double z) { if (f == 2) return -std::cos(kPi * z) / kPi; if (f == 1) { const double a = std::fabs(z); return a < 1 ? 0.5 * z * z : a - 0.5; } const double a = std::fabs(z); return a + std::log1p(std::exp(-2 * a)) - 0.6931471805599453; };
                const double X = e.f[0], dx = x - X, Fx = F(x);
                const double medio = 0.5 * (x + X), sale = e.n[0] == f + 1 && std::fabs(dx) > 1e-4 ? (Fx - e.f[1]) / dx : f == 2 ? std::sin(kPi * medio) : f == 1 ? std::clamp(medio, -1.0, 1.0) : std::tanh(medio);
                e.f[0] = x; e.f[1] = Fx; e.n[0] = f + 1; y[0] = float(sale) * c[3]; break;
            }
            case Modulo::Eco: {
                auto& d = memoria(); if (d.empty()) break;
                const float meta = std::clamp(c[0] * (hay(1) ? std::exp2(std::clamp(en(1, 0), -4.f, 4.f)) : 1.f), 4.f, float(d.size()) - 6);
                s[0] = s[0] <= 0 ? meta : s[0] + (meta - s[0]) * (hay(1) ? 0.02f : c[4]);
                const float z = lee(d, e.n[0], e.n[1], s[0] - 1), x = en(0, 0); s[1] += (z - s[1]) * c[2]; s[2] += (s[1] - s[2]) * dc_;
                if (++e.n[0] >= int(d.size())) e.n[0] = 0;
                if (e.n[1] < int(d.size()) - 4) ++e.n[1];
                d[size_t(e.n[0])] = 1.5f * satura((x + (s[1] - s[2]) * c[1]) / 1.5f); y[0] = x + (z - x) * c[3]; break;
            }
            case Modulo::Coro: {
                auto& d = memoria(); if (d.empty()) break;
                const float x = en(0, 0); if (++e.n[0] >= int(d.size())) e.n[0] = 0;
                if (e.n[1] < int(d.size()) - 4) ++e.n[1];
                d[size_t(e.n[0])] = x; const float f = float(e.f[0]), t = float(d.size()) - 8;
                const float a = lee(d, e.n[0], e.n[1], std::clamp(c[3] + c[1] * seno_(f), 2.f, t)), b = lee(d, e.n[0], e.n[1], std::clamp(c[3] * 1.21f + c[1] * seno_(f + 0.31f), 2.f, t));
                y[0] = x * (1 - 0.5f * c[2]) + a * c[2] * 0.7f; y[1] = x * (1 - 0.5f * c[2]) + b * c[2] * 0.7f; e.f[0] += double(c[0]); if (e.f[0] >= 1) e.f[0] -= 1; break;
            }
            case Modulo::Lados: { const float x = en(0, 0), p = std::clamp(c[0] + c[1] * en(1, 0), -1.f, 1.f); y[0] = x * std::min(1.f, 1 - p); y[1] = x * std::min(1.f, 1 + p); break; }
            case Modulo::Cruce: { const float a = en(0, 0), m = std::clamp(c[0] + c[1] * en(2, 0), 0.f, 1.f); y[0] = a + (en(1, 0) - a) * m; break; }
            case Modulo::Control: { const float x = en(0, 0) * c[0] + c[1]; if (!e.n[0]) { e.n[0] = 1; s[0] = x; } s[0] += (x - s[0]) * c[2]; y[0] = s[0]; break; }
            case Modulo::Escala: {
                static constexpr uint16_t E[7] = {0xFFF, 0xAB5, 0x5AD, 0x295, 0x4A9, 0x555, 0x001}; const int m = int(c[0]);
                const float t = std::clamp(en(0, 0) * c[1], -5.f, 5.f) * 12; if (e.n[0] != m + 1 || std::fabs(t - s[0]) > 0.02f) {
                    e.n[0] = m + 1; s[0] = t; const int k = int(std::floor(t + 0.5f)); int mejor = k; for (int j = 0; j < 12; ++j) { const int q = k + ((j & 1) ? -(j + 1) / 2 : j / 2); if (E[m] >> (((q % 12) + 12) % 12) & 1) { mejor = q; break; } } s[1] = float(mejor) / 12; }
                y[0] = s[1]; break;
            }
            case Modulo::Bits: { e.f[0] += double(c[1]); if (e.f[0] >= 1) { e.f[0] -= 1; s[0] = std::floor(en(0, 0) * c[0] + 0.5f) / c[0]; } y[0] = s[0]; break; }
            case Modulo::Logica: { const float a = en(0, 0), b = en(1, c[0]); y[0] = a > b ? 1.f : 0.f; y[1] = std::max(a, b); y[2] = std::min(a, b); break; }
            // El sonido lo pone la máquina entera; de aquí salen el golpe y el lugar de la nota en la vuelta.
            case Modulo::Arpegio: { if (abre(tecla[1], 0) || !e.n[0]) { e.n[0] = 1; s[2] = arpValor_; } s[1] += (s[2] - s[1]) * 0.05f; y[0] = tecla[1]; y[1] = s[1]; break; }
            default: break;
        }
    }

    double fs_ = 48000, dt_ = 1 / 48000.0, ultimo_ = -1, paso_ = 1 / 5806.0;
    Perillas<Trama> q_;
    Seno seno_; Borde borde_; Ganancia gan_; Azar azar_;
    ParTrama* r_ = nullptr;
    std::array<std::array<float, 12>, size_t(kLugares)> c_{};
    std::array<int, 16> puestas_{}; int nPuestas_ = 0;
    std::array<Tecla, 16> teclas_{}; std::array<int, 16> toca_{}; int nTeclas_ = 0, nToca_ = 0, arpVa_ = 0, arpCual_ = -1;
    double arpDonde_ = 0, arpUltimo_ = -1; bool arpEspera_ = false, arpSuelto_ = true; float arpValor_ = 0;
    int cuenta_ = 0, calma_ = 12000;
    float entra_ = 0.03f, soltar_ = 0.001f, desliza_ = 1, dc_ = 0.001f, junta_ = 0.005f, ruido_ = 1;
};

}  // namespace auroralab
