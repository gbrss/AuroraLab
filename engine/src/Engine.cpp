// AuroraLab: secuenciador, mezcla y entrada MIDI.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "auroralab/Engine.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>
#if defined(__SSE__) || defined(_M_X64)
#include <xmmintrin.h>
#endif

#include "Cinta.h"
#include "Cobre.h"
#include "Efectos.h"
#include "Fibra.h"
#include "Giro.h"
#include "Insertos.h"
#include "Marea.h"
#include "Pixel.h"
#include "Prisma.h"
#include "Pulso.h"
#include "Velo.h"
#include "Verbo.h"
#include "Trama.h"
#include "VozAcida.h"
#include "Sonoridad.h"

namespace auroralab {

namespace {
constexpr float kAcida0[] = {0.34f, 0.68f, 0.56f, 0.42f, 0.7f, 0.4f, 0.5f, 0.3f, 0.f, 0.35f, 0.f, 0.75f};
constexpr float kPrisma0[] = {0.f, 1 / 3.f, 0.35f, 0.45f, 0.52f, 0.25f, 0.4f, 0.02f, 0.45f, 0.6f, 0.35f, 0.3f, 0.f, 0.75f};
constexpr float kVelo0[] = {0.95f, 0.45f, 0.32f, 0.55f, 0.2f, 0.38f, 0.12f, 0.28f, 0.1f, 0.2f, 0.06f, 0.14f, 0.05f, 0.1f, 0.05f, 0.07f, 0.3f, 0.55f, 0.35f, 0.6f, 0.5f, 0.15f, 0.75f};
constexpr float kCobre0[] = {2 / 15.f, 0.8f, 0.6f, 0.35f, 4 / 15.f, 0.4f, 0.45f, 0.15f, 2 / 15.f, 0.5f, 0.55f, 0.25f, 1, 0.3f, 0.25f, 0, 3 / 7.f, 0.15f, 0.02f, 0.4f, 0.1f, 0.5f, 0.75f};
constexpr float kGiro0[] = {0.9f, 0.7f, 1, 0.55f, 0, 0, 0, 0, 0.35f, 0.45f, 0.35f, 0.35f, 0.1f, 0.15f, 0.65f, 0.35f, 0.75f};
constexpr float kFibra0[] = {0.55f, 0.6f, 0.7f, 0.72f, 0.1f, 0.4f, 0, 0.2f, 0.25f, 0, 0.5f, 0.75f};
constexpr float kMarea0[] = {0.45f, 0.7f, 0.75f, 0.25f, 0, 0.62f, 0.15f, 0.25f, 0.03f, 0.5f, 0.75f, 0.35f, 0.3f, 0, 0, 0.75f};
constexpr float kPixel0[] = {0.5f, 0.25f, 0.5f, 0, 1, 1, 0.5f, 0.3f, 0, 0.6f, 0, 0.4f, 0.7f, 0.15f, 0.75f};
constexpr float kCinta0[] = {0.5f, 0.5f, 0, 0, 0, 1, 0, 0, 0, 0.5f, 1, 0.3f, 0.5f, 0, 0, 0.7f, 0.5f, 0, 0.75f};
constexpr float kVerbo0[] = {0, 0, 0, 0.5f, 0.5f, 0.5f, 0.12f, 0.5f, 0.5f, 0, 0, 0.12f, 0.45f, 0.35f, 0.02f, 0.18f, 0.5f, 1, 0, 0.5f, 0.75f};
// Un oscilador, la escalera, una envolvente para cada cosa y el nivel. Lo demás, al centro.
constexpr float kTrama0[] = {0.5f, 0.5f, 0.5f, 0, 0, 0,  0.42f, 0.35f, 0.75f, 0.5f, 0.4f, 0.2f,  0.02f, 0.45f, 0.35f, 0.4f, 0.5f, 0.5f,  0.02f, 0.4f, 0.8f, 0.35f, 0.7f, 0.5f,  0.75f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f};
constexpr float kMaster0[] = {4 / 7.f, 0.4f, 0.4f, 0.7f, 0.45f, 0.15f, 0.4f, 0.7f, 0.8f};
constexpr float kSalida0[] = {0.5f, 0.5f, 0.5f, 0.5f, 0, 1, 0.4f, 0};  // plano, y el limitador apagado
constexpr int kMaxSonando = 64;
constexpr int kTramo = 64;
struct Pendiente { int altura; double faltan; };

// Los números casi nulos hacen trabajar de más al procesador: mientras se calcula audio valen cero.
class SinDenormales {
public:
#if defined(__SSE__) || defined(_M_X64)
    SinDenormales() : antes_(_mm_getcsr()) { _mm_setcsr(antes_ | 0x8040u); }
    ~SinDenormales() { _mm_setcsr(antes_); }
private:
    unsigned antes_;
#elif defined(__aarch64__) && !defined(_MSC_VER)
    SinDenormales() { __asm__ volatile("mrs %0, fpcr" : "=r"(antes_)); const uint64_t v = antes_ | (uint64_t(1) << 24); __asm__ volatile("msr fpcr, %0" : : "r"(v)); }
    ~SinDenormales() { __asm__ volatile("msr fpcr, %0" : : "r"(antes_)); }
private:
    uint64_t antes_ = 0;
#elif defined(__arm__) && defined(__ARM_FP)
    SinDenormales() { __asm__ volatile("vmrs %0, fpscr" : "=r"(antes_)); const uint32_t v = antes_ | (1u << 24); __asm__ volatile("vmsr fpscr, %0" : : "r"(v)); }
    ~SinDenormales() { __asm__ volatile("vmsr fpscr, %0" : : "r"(antes_)); }
private:
    uint32_t antes_ = 0;
#else
    SinDenormales() {}
#endif
};
}  // namespace

static float inicialEfecto(int p) { if (p >= 2 * kPorEfecto) return 0; const int k = p % kPorEfecto; return k == 0 ? 0.f : k == kPorEfecto - 1 ? 1.f : 0.5f; }

float valorInicial(Tipo t, int p) {
    switch (p) {
        case int(Canal::Volumen): return 0.75f;
        case int(Canal::Pan): case int(Canal::Graves): case int(Canal::Medios): case int(Canal::Agudos): case int(Canal::Ancho): case int(Canal::BombeoVuelta): return 0.5f;
        default: if (p >= int(Canal::Efecto1)) return inicialEfecto(p - int(Canal::Efecto1)); if (p >= kCanal || p < 0) return 0;
    }
    if (t == Tipo::Acida && p < int(Acida::Total)) return kAcida0[p];
    if (t == Tipo::Prisma && p < int(Prisma::Total)) return kPrisma0[p];
    if (t == Tipo::Velo && p < int(Velo::Total)) return kVelo0[p];
    if (t == Tipo::Cobre && p < int(Cobre::Total)) return kCobre0[p];
    if (t == Tipo::Giro && p < int(Giro::Total)) return kGiro0[p];
    if (t == Tipo::Fibra && p < int(Fibra::Total)) return kFibra0[p];
    if (t == Tipo::Marea && p < int(Marea::Total)) return kMarea0[p];
    if (t == Tipo::Pixel && p < int(Pixel::Total)) return kPixel0[p];
    if (t == Tipo::Cinta && p < int(Cinta::Total)) return kCinta0[p];
    if (t == Tipo::Verbo && p < int(Verbo::Total)) return kVerbo0[p];
    if (t == Tipo::Trama && p < int(Trama::Total)) return p < 30 ? kTrama0[p] : p < int(Trama::Soltar) ? 0.5f : p == int(Trama::Soltar) ? 0.6f : p == int(Trama::Volumen) ? 0.75f : 0.f;
    if (t == Tipo::Pulso && p < 32) return p % 4 == int(Pulso::Nivel) ? 0.75f : 0.5f;
    return 0;
}
float valorInicialMaster(int p) { return p < 0 || p >= int(Master::Total) ? 0 : p < int(Master::Efecto1) ? kMaster0[p] : p >= int(Master::EqGraves) ? kSalida0[p - int(Master::EqGraves)] : inicialEfecto(p - int(Master::Efecto1)); }

Montaje montajeInicial() {
    Montaje m; const Modulo t[] = {Modulo::Oscilador, Modulo::Escalera, Modulo::Envolvente, Modulo::Envolvente, Modulo::Nivel};
    for (size_t i = 0; i < 5; ++i) m.modulos[i] = int32_t(t[i]);
    m.cables[1][0] = 0; m.cables[1][1] = 2 * 4; m.cables[4][0] = 1 * 4; m.cables[4][2] = 3 * 4; m.cables[size_t(kLugares)][0] = 4 * 4;
    return m;
}

static Maquina* crear(Tipo t, double fs) {
    Maquina* m = nullptr;
    switch (t) {
        case Tipo::Acida: m = new VozAcida(); break;
        case Tipo::Pulso: m = new CajaPulso(); break;
        case Tipo::Prisma: m = new SintePrisma(); break;
        case Tipo::Velo: m = new ColchonVelo(); break;
        case Tipo::Cobre: m = new SinteCobre(); break;
        case Tipo::Giro: m = new OrganoGiro(); break;
        case Tipo::Fibra: m = new CuerdasFibra(); break;
        case Tipo::Marea: m = new SinteMarea(); break;
        case Tipo::Pixel: m = new SintePixel(); break;
        case Tipo::Cinta: m = new MaquinaCinta(); break;
        case Tipo::Verbo: m = new MaquinaVerbo(); break;
        case Tipo::Trama: m = new SinteTrama(); m->recibir(ParTrama::armar(montajeInicial(), fs).release()); break;
        default: return nullptr;
    }
    m->preparar(fs);
    return m;
}

int golpeDe(int n) {
    // Notas 27 a 87 de la batería General MIDI, llevadas a los ocho golpes.
    static constexpr char t[] = "3233333700312164646566564544575446666666774477333336645455300";
    return n >= 27 && n <= 87 ? t[n - 27] - '0' : (n & 7);
}

struct Motor::Pista {
    Maquina* m = nullptr;  // se crea fuera del hilo de audio y se cambia aquí
    Tipo tipo = Tipo::Ninguna;
    Patron* patron = nullptr;
    std::array<Pendiente, kMaxSonando> sonando{};
    int nSonando = 0;
    std::array<std::atomic<float>, size_t(kParams)> valores{}, vivos{};  // lo elegido y lo que suena
    std::array<float, size_t(kTramo)> suena{};  // lo último que sonó, para quien la escuche
    std::bitset<size_t(kParams)> movidos;  // parámetros que ahora maneja la automatización
    std::array<Inserto, 2> fx;
    std::atomic<float> nivel{0};
    std::array<std::atomic<float>, 2> lados{};
    float env = 0;
    // Canal: metas y valores suavizados.
    Ecualizador eq;
    Ancho ancho;
    float mL = 1, mR = 1, mEco = 0, mEsp = 0, gL = 1, gR = 1, gEco = 0, gEsp = 0;
    float bomba = 1;  // el bombeo, suavizado

    float val(Canal c) const { return vivos[size_t(c)].load(std::memory_order_relaxed); }
    void canal() {
        const float v = val(Canal::Volumen) / 0.75f, g = val(Canal::Mudo) > 0.5f ? 0.f : v * v, a = val(Canal::Pan) * float(kPi / 2);
        mL = g * std::cos(a) * float(std::sqrt(2.0)); mR = g * std::sin(a) * float(std::sqrt(2.0));
        mEco = val(Canal::Eco) * val(Canal::Eco); mEsp = val(Canal::Espacio) * val(Canal::Espacio);
    }
    void poner(Tipo t, Maquina* nueva) {
        tipo = t; nSonando = 0; m = nueva;
        for (int i = 0; i < kParams; ++i) { valores[size_t(i)].store(valorInicial(t, i), std::memory_order_relaxed); vivos[size_t(i)].store(valorInicial(t, i), std::memory_order_relaxed); }
        movidos.reset();
        for (int i = 0; i < 2 * kPorEfecto; ++i) fx[size_t(i / kPorEfecto)].poner(i % kPorEfecto, valorInicial(t, int(Canal::Efecto1) + i));
        for (auto& f : fx) f.limpiar();
        if (m) { for (int i = 0; i < kCanal; ++i) m->param(i, valorInicial(t, i)); m->callar(); }
        for (int i = 0; i < 3; ++i) eq.poner(i, 0.5f);
        eq.limpiar(); ancho.poner(0.5f); ancho.limpiar(); canal(); gL = mL; gR = mR; gEco = gEsp = 0;
    }
    // Lleva un valor a donde suena, sin tocar lo que eligió la persona.
    void sonar(int p, float v) {
        vivos[size_t(p)].store(v, std::memory_order_relaxed);
        if (p < kCanal) { if (m) m->param(p, v); return; }
        if (p == int(Canal::Ancho)) { ancho.poner(v); return; }
        if (p >= int(Canal::Efecto1)) { const int k = p - int(Canal::Efecto1); if (k < 2 * kPorEfecto) fx[size_t(k / kPorEfecto)].poner(k % kPorEfecto, v); return; }
        if (p >= int(Canal::Graves) && p <= int(Canal::Agudos)) eq.poner(p - int(Canal::Graves), v);
        canal();
    }
    void soltarPuntos(const std::bitset<size_t(kParams)>& menos = {}) {
        if (movidos.none()) return;
        for (int i = 0; i < kParams; ++i) if (movidos[size_t(i)] && !menos[size_t(i)]) sonar(i, valores[size_t(i)].load(std::memory_order_relaxed));
        movidos &= menos;
    }
    ~Pista() { delete m; delete patron; }
};

struct Motor::Salida {
    Eco eco;
    Espacio espacio;
    std::array<Inserto, 2> fx;
    Ecualizador eq;
    Inserto limitador;
    Tope tope;  // último cuidado: ningún pico pasa de uno
    Sonoridad sonoridad;
    float baja = 0.001f;
    std::array<std::atomic<float>, size_t(Master::Total)> valores{};
    float val(Master p) const { return valores[size_t(p)].load(std::memory_order_relaxed); }
    void aplicar(double bpm) {
        eco.tiempo(val(Master::EcoTiempo), bpm);
        eco.repite = val(Master::EcoRepeticion); eco.apagado = val(Master::EcoApagado); eco.mezcla = val(Master::EcoMezcla);
        espacio.poner(val(Master::EspacioTamano), val(Master::EspacioDistancia), val(Master::EspacioApagado)); espacio.mezcla = val(Master::EspacioMezcla);
        for (int i = 0; i < 2 * kPorEfecto; ++i) fx[size_t(i / kPorEfecto)].poner(i % kPorEfecto, valores[size_t(int(Master::Efecto1) + i)].load(std::memory_order_relaxed));
        eq.centro(val(Master::EqFrecuencia)); eq.poner(0, val(Master::EqGraves)); eq.poner(1, val(Master::EqMedios)); eq.poner(2, val(Master::EqAgudos));
        limitador.poner(1, val(Master::LimFuerza)); limitador.poner(2, val(Master::LimTecho)); limitador.poner(3, val(Master::LimSoltar)); limitador.poner(5, val(Master::LimEncendido));
    }
};

Motor::Motor() : salida_(std::make_unique<Salida>()) {
    controles_.fill(-1); escalas_.fill(0xFFF); for (auto& s : suenaPor_) s.fill(-1);
    salida_->limitador.poner(0, float(Efecto::Limitador) / 100.f);
    for (int i = 0; i < int(Master::Total); ++i) salida_->valores[size_t(i)].store(valorInicialMaster(i));
    for (auto& p : pistas_) { p = std::make_unique<Pista>(); p->poner(Tipo::Acida, crear(Tipo::Acida, fs_)); }
    prepararSalida(48000);
}

Motor::~Motor() {
    Orden o;
    while (ordenes_.sacar(o)) borrar({o.p, o.m, o.r});
    vaciarBasura();
}

void Motor::prepararSalida(double fs) {
    std::lock_guard<std::mutex> l(entrada_);
    // Lo pendiente se aplica ahora: las máquinas de la cola vienen con la frecuencia anterior.
    Orden o;
    while (ordenes_.sacar(o)) aplicar(o);
    fs_ = std::clamp(fs, 8000.0, 192000.0);
    for (auto& p : pistas_) { if (p->m) p->m->preparar(fs_); for (auto& f : p->fx) f.preparar(fs_); p->eq.preparar(fs_); p->ancho.preparar(fs_); p->nSonando = 0; }
    salida_->aplicar(double(bpm_));
    salida_->eco.preparar(fs_); salida_->espacio.preparar(fs_); for (auto& f : salida_->fx) f.preparar(fs_); salida_->eq.preparar(fs_); salida_->limitador.preparar(fs_);
    salida_->tope.preparar(fs_, 0.0012); salida_->sonoridad.preparar(fs_); sonoridad_.store(-70); salida_->baja = coeficiente(0.09, fs_);
    salida_->aplicar(double(bpm_));
}

void Motor::borrar(const Basura& b) { delete b.p; delete b.m; delete b.r; }
void Motor::vaciarBasura() { Basura b; while (basura_.sacar(b)) borrar(b); }
void Motor::tirar(const Basura& b) noexcept { if ((b.p || b.m || b.r) && !basura_.poner(b)) perdidos_.fetch_add(1, std::memory_order_relaxed); }

void Motor::enviar(const Orden& o) {
    std::lock_guard<std::mutex> l(entrada_);
    vaciarBasura();
    if (!ordenes_.poner(o)) { borrar({o.p, o.m, o.r}); perdidos_.fetch_add(1, std::memory_order_relaxed); }
}

static bool pistaValida(int p) { return p >= 0 && p < kMaxPistas; }

static bool asignable(int pista, int param) { return pista == kTransporte && param >= 0 && param < 3; }
static bool paramValido(int pista, int param) { return param >= 0 && ((pistaValida(pista) && param < kParams) || (pista == kMaster && param < int(Master::Total))); }

void Motor::ponerTipo(int pista, Tipo t) {
    if (!pistaValida(pista) || int(t) < 0 || t >= Tipo::Total) return;
    tipos_[size_t(pista)].store(t, std::memory_order_relaxed);
    { std::lock_guard<std::mutex> l(estudio_); preparadas_[size_t(pista)].reset(); }
    double fs; { std::lock_guard<std::mutex> l(entrada_); fs = fs_; }
    Orden o{Op::Tipo, pista, int(t)}; o.m = crear(t, fs); enviar(o);
}
int Motor::ponerFormulas(int pista, const std::string& una, const std::string& otra) {
    if (!pistaValida(pista)) return 0;
    auto f = std::make_unique<ParFormulas>(); int e = 0;
    if (!f->una.compilar(una, &e)) return e;
    if (!f->otra.compilar(otra, &e)) return 1000 + e;
    Orden o{Op::Recurso, pista}; o.r = f.release(); enviar(o);
    return -1;
}
void Motor::ponerMontaje(int pista, const Montaje& m) {
    if (!pistaValida(pista)) return;
    double fs; { std::lock_guard<std::mutex> l(entrada_); fs = fs_; }
    Orden o{Op::Recurso, pista}; o.r = ParTrama::armar(m, fs).release(); enviar(o);
}
void Motor::ponerLetra(int pista, const std::string& texto) {
    if (!pistaValida(pista)) return;
    Orden o{Op::Recurso, pista}; o.r = prepararLetra(texto).release(); enviar(o);
}
void Motor::ponerVoz(int pista, const Audio& voz, size_t desde, size_t hasta) {
    if (!pistaValida(pista)) return;
    Orden o{Op::Recurso, pista}; o.r = estudiarVoz(voz, desde, hasta).release(); enviar(o);
}
Audio crearGrabacion(const float* x, size_t n, int canales, double fs) { return Grabacion::crear(x, n, canales, fs); }
Audio juntarGrabacion(const Fuente& leer, int canales, double fs, size_t maximo) { return Grabacion::crear(leer, canales, fs, maximo); }
// Lo último que se preparó en cada pista: al mover un punto de una zona, las demás no se rehacen.
struct Motor::Preparadas { std::vector<Preparada> v; };
void Motor::ponerZonas(int pista, const std::vector<Zona>& zonas) {
    if (!pistaValida(pista)) return;
    // Verbo canta con la primera: la estudia entera, o el pedazo que se marcó.
    if (tipos_[size_t(pista)].load(std::memory_order_relaxed) == Tipo::Verbo) { if (zonas.empty()) ponerVoz(pista, nullptr); else ponerVoz(pista, zonas[0].grabacion, size_t(std::max<int64_t>(0, zonas[0].inicio)), size_t(std::max<int64_t>(0, zonas[0].fin))); return; }
    double fs; { std::lock_guard<std::mutex> l(entrada_); fs = fs_; }
    std::lock_guard<std::mutex> l(estudio_);
    auto r = std::make_unique<ParZonas>();
    auto listas = std::make_unique<Preparadas>();
    auto& antes = preparadas_[size_t(pista)];
    for (const Zona& z : zonas) {
        ParZonas::Una u; u.desde = std::clamp(z.desde, 0, 127); u.hasta = std::clamp(z.hasta, u.desde, 127); u.suave = std::clamp(z.suave, 0, 127); u.fuerte = std::clamp(z.fuerte, u.suave, 127);
        u.raiz = double(std::clamp(z.raiz, 0, 127)) - double(std::isfinite(z.afinar) ? std::clamp(z.afinar, -24.f, 24.f) : 0.f);
        const float v = std::isfinite(z.volumen) ? std::clamp(z.volumen, 0.f, 8.f) : 1.f, l = std::isfinite(z.lado) ? std::clamp(z.lado, -1.f, 1.f) : 0.f;
        u.gl = v * std::min(1.f, 1 - l); u.gr = v * std::min(1.f, 1 + l);
        u.caida = std::isfinite(z.caida) ? std::clamp(z.caida, 0.f, 400.f) : 0.f; u.vueltas = std::clamp(z.vueltas, 1, 64); u.vuelta = std::clamp(z.vuelta, 0, u.vueltas - 1); u.grupo = z.grupo;
        const Receta c = receta(z, double(u.hasta) - u.raiz, fs);
        const auto busca = [&](const std::vector<Preparada>& x) { for (const auto& p : x) if (p.r == c) { u.t = p.t; return true; } return false; };
        if (!busca(listas->v)) { if (!antes || !busca(antes->v)) u.t = preparar(c, z.grabacion); listas->v.push_back({c, u.t}); }
        u.origen = c.numero;
        r->z.push_back(std::move(u));  // también las vacías, para que cada una conserve su lugar
    }
    antes = std::move(listas);
    Orden o{Op::Recurso, pista}; o.r = r.release(); enviar(o);
}
void Motor::ponerParam(int pista, int param, float valor) {
    if (paramValido(pista, param) && std::isfinite(valor)) enviar({Op::Param, pista, param, std::clamp(valor, 0.f, 1.f)});
}
float Motor::leerParam(int pista, int param) const {
    if (pista == kMaster && paramValido(pista, param)) return salida_->val(Master(param));
    if (!pistaValida(pista) || param < 0 || param >= kParams) return 0;
    return pistas_[size_t(pista)]->valores[size_t(param)].load(std::memory_order_relaxed);
}
float Motor::leerVivo(int pista, int param) const {
    return pistaValida(pista) && paramValido(pista, param) ? pistas_[size_t(pista)]->vivos[size_t(param)].load(std::memory_order_relaxed) : leerParam(pista, param);
}
void Motor::ponerPatron(int pista, const Patron& p) {
    if (!pistaValida(pista)) return;
    auto* c = new Patron();
    c->compases = std::clamp(p.compases, 1, kMaxCompases);
    c->pasos = std::clamp(p.pasos > 0 ? p.pasos : c->compases * kPasosPorCompas, 1, kMaxCompases * kMaxPasosPorCompas);
    const float total = float(c->pasos);
    for (Nota n : p.notas) {
        if (!std::isfinite(n.inicio) || !std::isfinite(n.largo) || !std::isfinite(n.fuerza)) continue;
        if (n.inicio < 0 || n.inicio >= total || n.largo <= 0 || n.altura < 0 || n.altura > 127) continue;
        n.largo = std::min(n.largo, total - n.inicio);
        n.fuerza = std::clamp(n.fuerza, 0.f, 1.f);
        n.suerte = std::isfinite(n.suerte) ? std::clamp(n.suerte, 0.f, 1.f) : 1.f;
        c->notas.push_back(n);
    }
    std::stable_sort(c->notas.begin(), c->notas.end(), [](const Nota& a, const Nota& b) { return a.inicio < b.inicio; });
    for (const Punto& q : p.puntos) if (std::isfinite(q.inicio) && std::isfinite(q.valor) && q.inicio >= 0 && q.inicio < total && paramValido(pista, q.param)) c->puntos.push_back({q.inicio, q.param, std::clamp(q.valor, 0.f, 1.f)});
    std::stable_sort(c->puntos.begin(), c->puntos.end(), [](const Punto& a, const Punto& b) { return a.inicio < b.inicio; });
    Orden o{Op::Patron, pista}; o.p = c;
    enviar(o);
}
void Motor::ponerTempo(float bpm) { if (std::isfinite(bpm)) enviar({Op::Tempo, 0, 0, double(std::clamp(bpm, 30.f, 300.f))}); }
void Motor::ponerShuffle(float c, bool s) { if (std::isfinite(c)) enviar({Op::Shuffle, s, 0, std::clamp(c, 0.f, 1.f)}); }
void Motor::ponerMetronomo(bool a, float v) { if (std::isfinite(v)) enviar({Op::Metronomo, a, 0, std::clamp(v, 0.f, 1.f)}); }
void Motor::ponerCompas(int pasos) { enviar({Op::Compas, std::clamp(pasos, 1, 64)}); }
void Motor::ponerEscala(int p, int m) { if (pistaValida(p)) enviar({Op::Escala, p, (m & 0xFFF) ? m & 0xFFF : 0xFFF}); }
void Motor::tocar(double desde) { enviar({Op::Tocar, 0, 0, std::isfinite(desde) ? std::max(0.0, desde) : 0.0}); }
void Motor::ponerZona(double a, double b, bool rep) { if (std::isfinite(a) && std::isfinite(b)) enviar({Op::Zona, rep, 0, std::max(0.0, a), b}); }
void Motor::ponerCancion(bool a) { enviar({Op::Cancion, a}); }
void Motor::detener() { enviar({Op::Detener}); }
void Motor::silencio() { enviar({Op::Silencio}); }
void Motor::soltarTeclas() { enviar({Op::Teclas}); }
void Motor::notaOn(int p, int n, float f, bool libre) { if (pistaValida(p) && n >= 0 && n < 128) enviar({Op::NotaOn, p, n, std::clamp(f, 0.f, 1.f), libre ? 1.0 : 0.0}); }
void Motor::ponerRepeticion(float p) { if (std::isfinite(p)) enviar({Op::Repeticion, 0, 0, p <= 0 ? 0.0 : double(std::clamp(p, 0.125f, 16.f))}); }
void Motor::presion(int p, int n, float f) { if (pistaValida(p) && n >= 0 && n < 128 && std::isfinite(f)) enviar({Op::Presion, p, n, std::clamp(f, 0.f, 1.f)}); }
void Motor::notaOff(int p, int n) { if (pistaValida(p) && n >= 0 && n < 128) enviar({Op::NotaOff, p, n}); }
void Motor::pistaMidi(int p) { if (pistaValida(p)) enviar({Op::PistaMidi, p}); }
void Motor::aprender(int t, int p) { if (p == -1 || paramValido(t, p) || asignable(t, p)) enviar({Op::Aprender, p < 0 ? -1 : t * kParams + p}); }
void Motor::asignarControl(int cc, int t, int p) { if (cc >= 0 && cc < 120 && (p == -1 || paramValido(t, p) || asignable(t, p))) enviar({Op::Asignar, cc, p < 0 ? -1 : t * kParams + p}); }

float Motor::nivel(int p) const { return pistaValida(p) ? pistas_[size_t(p)]->nivel.load(std::memory_order_relaxed) : 0; }
float Motor::sonoridad() const { return sonoridad_.load(std::memory_order_relaxed); }
float Motor::nivelLado(int p, int l) const { return l < 0 || l > 1 ? 0 : p == kMaster ? ladosSalida_[size_t(l)].load(std::memory_order_relaxed) : pistaValida(p) ? pistas_[size_t(p)]->lados[size_t(l)].load(std::memory_order_relaxed) : 0; }

void Motor::onda(float* d, int n) const {
    n = std::min(n, kOnda);
    const uint32_t w = ondaPos_.load(std::memory_order_acquire);
    for (int i = 0; i < n; ++i) d[i] = onda_[(w - uint32_t(n) + uint32_t(i)) % kOnda].load(std::memory_order_relaxed);
}

void Motor::midi(const uint8_t* d, size_t n) {
    for (size_t i = 0; i < n; ++i) {
        const uint8_t b = d[i];
        // Del tiempo real solo importan partir, seguir y detener; el reloj se ignora.
        if (b >= 0xF8) { if (b == 0xFA || b == 0xFB) enviar({Op::Transporte, 0}); else if (b == 0xFC) enviar({Op::Transporte, 1}); continue; }
        if (sysex_ && !(b & 0x80)) { if (nMmc_ < 5) mmc_[nMmc_] = b; ++nMmc_; continue; }
        if (b & 0x80) {
            // Los botones de transporte de muchos controladores: F0 7F aparato 06 orden F7.
            if (sysex_ && b == 0xF7 && nMmc_ == 4 && mmc_[0] == 0x7F && mmc_[2] == 0x06) {
                const int o = mmc_[3];
                if (o == 1 || o == 9) enviar({Op::Transporte, 1}); else if (o == 2 || o == 3) enviar({Op::Transporte, 0}); else if (o >= 6 && o <= 8) enviar({Op::Transporte, 2});
            }
            nMmc_ = 0;
            sysex_ = b == 0xF0;
            estadoMidi_ = b < 0xF0 ? b : 0;
            nDatosMidi_ = 0;
            continue;
        }
        if (sysex_ || !estadoMidi_) continue;
        const uint8_t tipo = estadoMidi_ & 0xF0;
        datoMidi_[nDatosMidi_++] = b;
        if (nDatosMidi_ < ((tipo == 0xC0 || tipo == 0xD0) ? 1 : 2)) continue;
        nDatosMidi_ = 0;
        const int a = datoMidi_[0], v = datoMidi_[1];
        if (tipo == 0x90 && v > 0) enviar({Op::NotaOn, -1, a, float(v) / 127.f});
        else if (tipo == 0x80 || tipo == 0x90) enviar({Op::NotaOff, -1, a});
        else if (tipo == 0xB0) enviar({Op::Control, a, 0, float(v) / 127.f});
        else if (tipo == 0xE0) enviar({Op::Flexion, 0, 0, float(((v << 7) | a) - 8192) / 8192.f * 2.f});
    }
}

void Motor::avisar(TipoEvento t, int a, float b, int param) noexcept {
    double p = -1;
    if (sonando_) {
        // Quien toca sigue lo que oye, y eso salió del motor hace un rato.
        const double atraso = double(latenciaMs_.load(std::memory_order_relaxed)) / 1000.0 * double(bpm_) / 15.0;
        p = std::max(0.0, pos_ - atraso);
    }
    eventos_.poner({t, a, b, p, param});
}

void Motor::fijar(int pista, int param, float v) noexcept {
    if (pista == kMaster) {
        salida_->valores[size_t(param)].store(v, std::memory_order_relaxed);
        salida_->aplicar(double(bpm_));
        return;
    }
    if (pista >= kMaxPistas) return;  // un botón de transporte: lo atiende la interfaz
    Pista& t = *pistas_[size_t(pista)];
    t.valores[size_t(param)].store(v, std::memory_order_relaxed);
    t.sonar(param, v);
}

// Al partir en medio, cada perilla automatizada toma el último valor que habría tenido.
void Motor::perseguir(Pista& p) noexcept {
    if (!p.patron || p.patron->puntos.empty()) return;
    const double x = cancion_ ? pos_ : std::fmod(pos_, double(p.patron->pasos));
    std::array<float, size_t(kParams)> u;
    u.fill(-1);
    for (const Punto& q : p.patron->puntos) { if (double(q.inicio) > x) break; u[size_t(q.param)] = q.valor; }
    for (int i = 0; i < kParams; ++i) if (u[size_t(i)] >= 0) { p.sonar(i, u[size_t(i)]); p.movidos.set(size_t(i)); }
}

void Motor::cortarNotas() noexcept {
    for (auto& p : pistas_) { if (p->m) for (int i = 0; i < p->nSonando; ++i) p->m->off(p->sonando[size_t(i)].altura); p->nSonando = 0; }
}

void Motor::soltarPedal() noexcept {
    pedal_ = false; if (sostenidas_.none()) return;
    for (int n = 0; n < 128; ++n) if (sostenidas_[size_t(n)]) { const int q = apagar(pistaMidi_, n); if (q >= 0) avisar(TipoEvento::NotaOff, q, 0); }
    sostenidas_.reset();
}

// La nota de la escala más cercana; si hay dos, la de abajo.
int Motor::enEscala(int pista, int n) const noexcept {
    const int m = escalas_[size_t(pista)];
    for (int d = 0; d < 12; ++d) { if (n - d >= 0 && (m >> ((n - d) % 12) & 1)) return n - d; if (n + d < 128 && (m >> ((n + d) % 12) & 1)) return n + d; }
    return n;
}
// Suelta lo que sonaba por esa tecla y dice qué nota era, o -1 si otra tecla abajo toca la misma.
int Motor::apagar(int pista, int n) noexcept {
    for (int i = 0; i < nRepetidos_;) { const Repetido& x = repetidos_[size_t(i)]; if (x.pista == pista && x.tecla == n) repetidos_[size_t(i)] = repetidos_[size_t(--nRepetidos_)]; else ++i; }
    auto& s = suenaPor_[size_t(pista)]; const int q = s[size_t(n)] < 0 ? n : s[size_t(n)]; s[size_t(n)] = -1;
    for (int8_t x : s) if (x == q) return -1;
    // Si la canción está tocando esa misma nota, la termina ella.
    const Pista& p = *pistas_[size_t(pista)];
    for (int i = 0; i < p.nSonando; ++i) if (p.sonando[size_t(i)].altura == q) return q;
    if (p.m) p.m->off(q);
    return q;
}
void Motor::soltarManos(int pista) noexcept {
    for (int n = 0; n < 128; ++n) if (suenaPor_[size_t(pista)][size_t(n)] >= 0) { const int q = apagar(pista, n); if (q >= 0) avisar(TipoEvento::NotaOff, q, 0); }
}

void Motor::bombo(const Pista& p, int n) noexcept { if (p.tipo == Tipo::Pulso && golpeDe(n) == 0 && p.val(Canal::Mudo) <= 0.5f) hayBombo_ = true; }

// Los golpes repetidos caen al empezar un tramo: a poco más de un milisegundo de su lugar.
void Motor::repetir(int cuadros, double porMuestra) noexcept {
    if (repeticion_ <= 0) return;
    const double avance = cuadros * porMuestra;
    double en = -1;
    if (sonando_ && nRepetidos_) {
        // El lugar de la rejilla que cae en este tramo, con el shuffle que tenga la canción.
        const double k = std::floor(pos_ / repeticion_ + 1e-9);
        for (double q = k - 1; q <= k + 1; ++q) { const double g = q * repeticion_, t = g + double(desfase(g + 1e-6)); if (g >= 0 && t >= pos_ && t < pos_ + avance) { en = g; break; } }
    }
    for (int i = 0; i < nRepetidos_; ++i) {
        Repetido& x = repetidos_[size_t(i)];
        x.falta -= avance;
        // El primero sonó al apretar: si la rejilla viene pegada, no suena dos veces.
        if (sonando_ ? en < 0 || x.falta > 0 : x.falta > 0) continue;
        Pista& p = *pistas_[size_t(x.pista)];
        if (!p.m) continue;
        p.m->on(x.altura, x.fuerza); bombo(p, x.altura);
        if (sonando_) { x.falta = 0; eventos_.poner({TipoEvento::NotaOn, x.altura, x.fuerza, en, kExacta}); }
        else { x.falta += repeticion_; if (x.falta < 0) x.falta = repeticion_; avisar(TipoEvento::NotaOn, x.altura, x.fuerza, kExacta); }
    }
}

void Motor::aplicar(const Orden& o) noexcept {
    const auto maquina = [&](int i) { return pistas_[size_t(i < 0 ? pistaMidi_ : i)]->m; };
    switch (o.op) {
        case Op::Param: fijar(o.a, o.b, float(o.v)); break;
        case Op::Tipo: { Pista& p = *pistas_[size_t(o.a)]; tirar({nullptr, p.m, nullptr}); p.poner(Tipo(o.b), o.m); suenaPor_[size_t(o.a)].fill(-1); nRepetidos_ = 0; break; }
        case Op::Recurso: { Maquina* m = pistas_[size_t(o.a)]->m; tirar({nullptr, nullptr, m ? m->recibir(o.r) : o.r}); break; }
        case Op::Patron: {
            Pista& p = *pistas_[size_t(o.a)];
            tirar({p.patron, nullptr, nullptr});
            p.patron = o.p;
            if (p.movidos.any()) { std::bitset<size_t(kParams)> sigue; for (const Punto& q : p.patron->puntos) sigue.set(size_t(q.param)); p.soltarPuntos(sigue); }
            if (sonando_) perseguir(p);
            break;
        }
        case Op::Tempo: bpm_ = float(o.v); salida_->aplicar(double(bpm_)); break;
        case Op::Shuffle: shuffle_ = float(o.v); shuffle16_ = o.a != 0; break;
        case Op::Metronomo: metronomo_ = o.a != 0; volMetro_ = float(o.v); break;
        case Op::Compas: compas_ = o.a; break;
        case Op::Escala: escalas_[size_t(o.a)] = uint16_t(o.b); break;
        case Op::Transporte: avisar(TipoEvento::Transporte, o.a, 1); break;
        case Op::Zona: zonaA_ = o.v; zonaB_ = o.w; repetir_ = o.a != 0; break;
        case Op::Cancion: cancion_ = o.a != 0; cortarNotas(); for (auto& p : pistas_) p->soltarPuntos(); break;
        case Op::Tocar: dado_ = kSemilla; desdeBombo_ = 1e9; cortarNotas(); sonando_ = true; pos_ = o.v; for (auto& p : pistas_) { p->soltarPuntos(); perseguir(*p); } break;
        case Op::Detener:
            if (sonando_) avisar(TipoEvento::FinToma, 0, 0);
            sonando_ = false; pos_ = 0; envClic_ = 0;
            cortarNotas();
            for (auto& p : pistas_) p->soltarPuntos();
            break;
        case Op::Silencio: nRepetidos_ = 0; sostenidas_.reset(); pedal_ = false; for (auto& x : suenaPor_) x.fill(-1); for (auto& p : pistas_) { if (p->m) p->m->soltarTodo(); p->nSonando = 0; } break;
        case Op::Teclas: soltarPedal(); for (int i = 0; i < kMaxPistas; ++i) soltarManos(i); break;
        case Op::NotaOn: if (o.a < 0 || o.a == pistaMidi_) sostenidas_.reset(size_t(o.b)); {
            const int t = o.a < 0 ? pistaMidi_ : o.a, q = o.w > 0 ? o.b : enEscala(t, o.b); suenaPor_[size_t(t)][size_t(o.b)] = int8_t(q);
            if (auto* m = maquina(o.a)) m->on(q, float(o.v));
            bombo(*pistas_[size_t(t)], q);
            if (repeticion_ > 0 && pistas_[size_t(t)]->tipo == Tipo::Pulso && nRepetidos_ < int(repetidos_.size())) repetidos_[size_t(nRepetidos_++)] = {t, o.b, q, float(o.v), sonando_ ? repeticion_ * 0.4 : repeticion_};
            avisar(TipoEvento::NotaOn, q, float(o.v)); break;
        }
        case Op::NotaOff:
            // Con el pedal abajo, la nota sigue hasta que se levante. En la grabación queda igual de larga.
            if (pedal_ && o.a < 0) { sostenidas_.set(size_t(o.b)); break; }
            { const int q = apagar(o.a < 0 ? pistaMidi_ : o.a, o.b); if (q >= 0) avisar(TipoEvento::NotaOff, q, 0); }
            break;
        case Op::Repeticion: if (o.v <= 0) nRepetidos_ = 0; repeticion_ = o.v; break;
        case Op::Presion: for (int i = 0; i < nRepetidos_; ++i) if (repetidos_[size_t(i)].pista == o.a && repetidos_[size_t(i)].tecla == o.b) repetidos_[size_t(i)].fuerza = float(o.v); break;
        case Op::Flexion: if (auto* m = maquina(-1)) m->flexion(float(o.v)); break;
        case Op::PistaMidi:
            if (o.a != pistaMidi_) { soltarPedal(); soltarManos(pistaMidi_); if (auto* m = maquina(-1)) m->flexion(0); pistaMidi_ = o.a; }
            break;
        case Op::Aprender: aprender_ = o.a; break;
        case Op::Asignar: controles_[size_t(o.a)] = int16_t(o.b); break;
        case Op::Control: {
            if (o.a == 120 || o.a == 123) { soltarPedal(); soltarManos(pistaMidi_); if (auto* m = maquina(-1); m && !pistas_[size_t(pistaMidi_)]->nSonando) m->soltarTodo(); break; }
            if (o.a > 119) break;
            if (aprender_ >= 0) {
                for (auto& c : controles_) if (c == aprender_) c = -1;
                controles_[size_t(o.a)] = int16_t(aprender_);
                avisar(TipoEvento::Aprendido, o.a, float(o.v), aprender_);
                aprender_ = -1;
            }
            const int c = controles_[size_t(o.a)];
            // Si no se le ha dado otro uso, el control 64 es el pedal de sostener.
            if (o.a == 64 && c < 0) { if (o.v >= 0.5) pedal_ = true; else soltarPedal(); }
            if (c >= 0) fijar(c / kParams, c % kParams, float(o.v));
            avisar(TipoEvento::Control, o.a, float(o.v), c);
            break;
        }
    }
}

float Motor::desfase(double paso) const noexcept {
    const int n = int(std::floor(paso));
    if (shuffle16_) return (n & 1) ? shuffle_ * 0.5f : 0.f;
    static constexpr float t[4] = {0.f, 0.4f, 0.9f, 0.45f};
    return t[n & 3] * shuffle_;
}

void Motor::tramo(float* out, int n) noexcept {
    struct Suceso { int cuadro; int altura; float fuerza; double largo; int silaba; };
    const double porMuestra = double(bpm_) / 15.0 / fs_;
    float izq[kTramo] = {}, der[kTramo] = {}, ecoL[kTramo] = {}, ecoR[kTramo] = {}, espL[kTramo] = {}, espR[kTramo] = {};

    // El bombeo parte del tramo anterior, así todas las máquinas bajan a la vez, estén antes o después de la batería.
    if (hayBombo_) { desdeBombo_ = 0; hayBombo_ = false; }
    const double desdeBombo = desdeBombo_; desdeBombo_ = std::min(1e9, desdeBombo_ + n / fs_);
    const float suaveBomba = float(1 - std::exp(-1 / (0.003 * fs_)));
    repetir(n, porMuestra);

    const auto marcar = [](std::array<std::atomic<float>, 2>& l, float a, float b) { l[0].store(std::max(a, l[0].load(std::memory_order_relaxed) * 0.97f), std::memory_order_relaxed); l[1].store(std::max(b, l[1].load(std::memory_order_relaxed) * 0.97f), std::memory_order_relaxed); };
    for (auto& pp : pistas_) {
        Pista& p = *pp;
        if (!p.m) { marcar(p.lados, 0, 0); p.nivel.store(0, std::memory_order_relaxed); p.suena.fill(0); continue; }
        p.m->ritmo(porMuestra, sonando_ ? pos_ : -1);
        // Quien escucha a una pista posterior la oye un tramo tarde: poco más de un milisegundo.
        { const int q = p.m->escucha(); p.m->oir(q >= 0 && q < int(pistas_.size()) && pistas_[size_t(q)].get() != &p ? pistas_[size_t(q)]->suena.data() : nullptr, n); }
        std::array<Suceso, 32> s;
        int ns = 0;
        if (sonando_ && p.patron) {
            const auto& nn = p.patron->notas;
            const double total = p.patron->pasos, base = cancion_ ? pos_ : std::fmod(pos_, total), fin = base + n * porMuestra;
            // Las notas están ordenadas: se miran solo las que pueden caer aquí. El
            // shuffle atrasa menos de un paso.
            const auto mirar = [&](double suma) {
                auto it = std::lower_bound(nn.begin(), nn.end(), float(base - suma - 1), [](const Nota& a, float v) { return a.inicio < v; });
                for (; it != nn.end() && double(it->inicio) + suma < fin; ++it) {
                    const double t = it->inicio + double(desfase(it->inicio)) + suma;
                    if (t < base || t >= fin || ns == int(s.size())) continue;
                    if (it->suerte < 1 && dado() >= it->suerte) continue;
                    s[size_t(ns++)] = {std::clamp(int((t - base) / porMuestra), 0, n - 1), it->altura, it->fuerza, it->largo / porMuestra, it->silaba};
                }
            };
            mirar(0);
            if (!cancion_) { if (fin > total) mirar(total); if (base < 1) mirar(-total); }
            // La automatización se aplica por tramo: 64 muestras, cerca de un milisegundo.
            const auto mover = [&](double suma) {
                const auto& pp2 = p.patron->puntos;
                auto it = std::lower_bound(pp2.begin(), pp2.end(), base - suma, [](const Punto& a, double v) { return double(a.inicio) < v; });
                for (; it != pp2.end() && double(it->inicio) + suma < fin; ++it) { p.sonar(it->param, it->valor); p.movidos.set(size_t(it->param)); }
            };
            if (!p.patron->puntos.empty()) { mover(0); if (!cancion_ && fin > total) mover(total); }
            std::sort(s.begin(), s.begin() + ns, [](const Suceso& a, const Suceso& b) { return a.cuadro < b.cuadro; });
        }
        // Aunque la máquina haya callado, los ecos y las salas de sus efectos siguen hasta apagarse.
        const bool viva = ns || p.nSonando || p.m->activa();
        bool cola = false;
        for (auto& f : p.fx) { f.compas(double(bpm_), sonando_ ? pos_ : -1, viva || sonando_); cola |= f.colea() || (sonando_ && f.propio()); }
        cola |= p.ancho.colea();
        if (!viva && !cola) {
            marcar(p.lados, 0, 0); p.env *= 0.9f; if (p.env < 1e-4f) p.env = 0;
            p.gL = p.mL; p.gR = p.mR; p.gEco = p.mEco; p.gEsp = p.mEsp; p.bomba = 1;
            p.nivel.store(p.env, std::memory_order_relaxed); p.suena.fill(0);
            continue;
        }
        const bool eq = !p.eq.plano(), an = p.ancho.usa(), f1 = p.fx[0].usa(), f2 = p.fx[1].usa();
        const float baja = p.val(Canal::Bombeo); const double vuelta = 0.06 * std::pow(10.0, double(p.val(Canal::BombeoVuelta)));
        const bool bombea = baja > 0.001f || p.bomba < 0.9999f;
        int k = 0;
        float picoL = 0, picoR = 0;
        for (int i = 0; i < n; ++i) {
            // Primero se apaga lo que termina: dos notas seguidas suenan separadas
            // y solo las que se montan una sobre otra se ligan.
            for (int j = 0; j < p.nSonando;) {
                Pendiente& q = p.sonando[size_t(j)];
                if ((q.faltan -= 1) <= 0) { p.m->off(q.altura); q = p.sonando[size_t(--p.nSonando)]; } else ++j;
            }
            while (k < ns && s[size_t(k)].cuadro == i) {
                const Suceso& e = s[size_t(k++)];
                for (int j = 0; j < p.nSonando; ++j) if (p.sonando[size_t(j)].altura == e.altura) { p.m->off(e.altura); p.sonando[size_t(j)] = p.sonando[size_t(--p.nSonando)]; break; }
                p.m->cantar(e.silaba, e.largo / fs_);
                p.m->on(e.altura, e.fuerza); bombo(p, e.altura);
                // Si ya no caben más, sale la que está por terminar: ninguna queda sonando para siempre.
                if (p.nSonando == kMaxSonando) {
                    int j = 0; for (int q = 1; q < p.nSonando; ++q) if (p.sonando[size_t(q)].faltan < p.sonando[size_t(j)].faltan) j = q;
                    p.m->off(p.sonando[size_t(j)].altura); p.sonando[size_t(j)] = p.sonando[size_t(--p.nSonando)];
                }
                p.sonando[size_t(p.nSonando++)] = {e.altura, std::max(8.0, e.largo - 0.5)};
            }
            float l = 0, r = 0;
            if (viva) p.m->siguiente(l, r);
            if (f1) p.fx[0].paso(l, r);
            if (f2) p.fx[1].paso(l, r);
            if (eq) p.eq.paso(l, r);
            if (an) p.ancho.paso(l, r);
            p.suena[size_t(i)] = 0.5f * (l + r);
            constexpr float c = 0.004f;
            p.gL += (p.mL - p.gL) * c; p.gR += (p.mR - p.gR) * c; p.gEco += (p.mEco - p.gEco) * c; p.gEsp += (p.mEsp - p.gEsp) * c;
            l *= p.gL; r *= p.gR;
            if (bombea) {
                const double x = (desdeBombo + i / fs_) / vuelta;
                const float meta = x >= 1 ? 1.f : 1 - baja * float(1 - x * x * (3 - 2 * x));
                p.bomba += (meta - p.bomba) * suaveBomba; l *= p.bomba; r *= p.bomba;
            }
            izq[i] += l; der[i] += r;
            ecoL[i] += l * p.gEco; ecoR[i] += r * p.gEco; espL[i] += l * p.gEsp; espR[i] += r * p.gEsp;
            picoL = std::max(picoL, std::fabs(l)); picoR = std::max(picoR, std::fabs(r));
        }
        const float pico = std::max(picoL, picoR); marcar(p.lados, picoL, picoR);
        p.env = std::max(pico, p.env * 0.97f);
        p.nivel.store(p.env, std::memory_order_relaxed);
    }

    const bool eqSalida = !salida_->eq.plano();
    salida_->limitador.compas(double(bpm_), sonando_ ? pos_ : -1, true);
    for (auto& f : salida_->fx) f.compas(double(bpm_), sonando_ ? pos_ : -1, sonando_ || nivelSalida_.load(std::memory_order_relaxed) > 1e-3f);
    uint32_t w = ondaPos_.load(std::memory_order_relaxed);
    float picoL = 0, picoR = 0;
    const float volumen = salida_->val(Master::Volumen);
    for (int i = 0; i < n; ++i) {
        if (sonando_ && metronomo_) {
            const double a = pos_ + i * porMuestra, b = a + porMuestra;
            if (i == 0 && std::fmod(a, 4.0) == 0) { const bool uno = std::fmod(a, double(compas_)) == 0; envClic_ = uno ? 1.f : 0.6f; tonoClic_ = uno ? 1900 : 1300; faseClic_ = 0; }
            if (std::floor(a / 4) != std::floor(b / 4)) { const bool uno = std::fmod(b, double(compas_)) < 1; envClic_ = uno ? 1.f : 0.6f; tonoClic_ = uno ? 1900.f : 1300.f; faseClic_ = 0; }
        }
        salida_->eco.paso(ecoL[i], ecoR[i], izq[i], der[i]);
        salida_->espacio.paso(espL[i], espR[i], izq[i], der[i]);
        for (auto& f : salida_->fx) if (f.usa()) f.paso(izq[i], der[i]);
        if (eqSalida) salida_->eq.paso(izq[i], der[i]);
        if (salida_->limitador.usa()) salida_->limitador.paso(izq[i], der[i]);
        volSuave_ += (volumen - volSuave_) * 0.002f;
        const float g = volSuave_ * volSuave_ * 1.4f;
        float y = 0;
        if (envClic_ > 1e-4f) {
            y += float(std::sin(2 * kPi * faseClic_)) * envClic_ * volMetro_ * 0.6f;
            faseClic_ += tonoClic_ / fs_;
            envClic_ *= float(1.0 - 110.0 / fs_);
        }
        float l = izq[i] * g + y, r = der[i] * g + y;
        salida_->tope.paso(l, r, 0.98f, salida_->baja);
        picoL = std::max(picoL, std::fabs(l)); picoR = std::max(picoR, std::fabs(r));
        salida_->sonoridad.paso(l, r);
        onda_[w++ % kOnda].store((l + r) * 0.5f, std::memory_order_relaxed);
        out[2 * i] = l; out[2 * i + 1] = r;
    }
    ondaPos_.store(w, std::memory_order_release);
    sonoridad_.store(salida_->sonoridad.lufs(), std::memory_order_relaxed);
    const float pico = std::max(picoL, picoR); marcar(ladosSalida_, picoL, picoR);
    nivelSalida_.store(std::max(pico, nivelSalida_.load(std::memory_order_relaxed) * 0.97f), std::memory_order_relaxed);
    if (sonando_) pos_ += n * porMuestra;
}

void Motor::render(float* salida, int cuadros) noexcept {
    const SinDenormales listo;
    const auto t0 = std::chrono::steady_clock::now();
    Orden o;
    while (ordenes_.sacar(o)) aplicar(o);
    for (int i = 0; i < cuadros;) {
        int n = std::min(kTramo, cuadros - i);
        // El tramo termina justo en el fin de la zona, para que la vuelta sea exacta.
        if (sonando_ && zonaB_ > zonaA_) {
            double faltan = (zonaB_ - pos_) / (double(bpm_) / 15.0 / fs_);
            if (faltan < 0.5) {
                cortarNotas();
                if (repetir_) { pos_ = zonaA_; for (auto& p : pistas_) perseguir(*p); faltan = kTramo; }
                else { avisar(TipoEvento::FinToma, 0, 0); avisar(TipoEvento::FinCancion, 0, 0); sonando_ = false; pos_ = 0; envClic_ = 0; faltan = kTramo; for (auto& p : pistas_) p->soltarPuntos(); }
            }
            n = std::clamp(int(faltan + 0.5), 1, n);
        }
        tramo(salida + 2 * i, n);
        i += n;
    }
    posPublica_.store(sonando_ ? pos_ : -1, std::memory_order_relaxed);
    sonandoPublico_.store(sonando_, std::memory_order_relaxed);
    const float c = float(std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count() * fs_ / std::max(1, cuadros));
    carga_.store(carga_.load(std::memory_order_relaxed) * 0.95f + c * 0.05f, std::memory_order_relaxed);
}

}  // namespace auroralab
