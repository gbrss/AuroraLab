// AuroraLab: motor de audio propio.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
//
// Reglas del hilo de audio: render() no reserva memoria, no bloquea y no llama
// al sistema. Todo lo que entra lo hace por una cola sin bloqueos.
#pragma once

#include <array>
#include <atomic>
#include <bitset>
#include <cstddef>
#include <cstdint>
#include <functional>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace auroralab {

constexpr int kMaxPistas = 14;
constexpr int kMaster = kMaxPistas;  // como pista: eco, espacio y volumen final
constexpr int kMaxCompases = 999;    // un patrón usa hasta 8; una canción entera, lo que haga falta
constexpr int kPasosPorCompas = 16;    // en 4/4; ponerCompas y Patron::pasos sirven para los demás
constexpr int kMaxPasosPorCompas = 28;  // 7/4
constexpr int kTransporte = kMaster + 1;  // como pista, solo para asignar botones: reproducir, detener y grabar

enum class Tipo : int { Ninguna, Acida, Pulso, Prisma, Velo, Cobre, Giro, Fibra, Marea, Pixel, Cinta, Verbo, Trama, Total };

// Cada pista tiene 128 parámetros: los primeros 96 son de su máquina y los
// siguientes, de su canal en la mezcla. Todos van de 0 a 1.
constexpr int kParams = 128;
constexpr int kCanal = 96;
constexpr int kPorEfecto = 6;

// Parámetros de Ácida. El orden es parte del formato de
// los presets y del aprendizaje MIDI: solo se agregan al final.
enum class Acida : int {
    Corte, Resonancia, Envolvente, Caida, Acento, Saturacion,
    Afinar, VaivenRitmo, VaivenFondo, Deslizar, Onda, Volumen,
    Total
};

// Pulso: ocho golpes con cuatro parámetros cada uno (golpe * 4 + parámetro).
enum class Golpe : int { Bombo, Caja, Palma, Aro, Plato, Abierto, Tom, Cencerro, Total };
enum class Pulso : int { Tono, Ataque, Caida, Nivel, Total };
// A qué golpe corresponde cada nota, siguiendo la batería General MIDI.
int golpeDe(int altura);

enum class Prisma : int {
    Onda1, Onda2, Desafinar, Mezcla, Corte, Resonancia, Envolvente,
    Ataque, Caida, Sosten, Soltar, VaivenRitmo, VaivenFondo, Volumen,
    Total
};

// Velo: los primeros dieciséis son la fuerza de cada armónico.
enum class Velo : int { Armonico1 = 0, Ataque = 16, Soltar, Vaiven, Anchura, Brillo, Aire, Volumen, Total };

// Cobre: cuatro operadores con Relación, Nivel, Caída y Sostén (operador * 4 + parámetro).
enum class Cobre : int { Operador1 = 0, Conexion = 16, Realimentacion, Ataque, Soltar, Vaiven, Anchura, Volumen, Total };

// Giro: primero las nueve barras.
enum class Giro : int { Barra1 = 0, Percusion = 9, PercusionCaida, Clic, Vibrato, Velocidad, Fondo, Saturacion, Volumen, Total };

enum class Fibra : int { Pua, Posicion, Duracion, Brillo, Rigidez, Cuerpo, Arco, Desafinar, Soltar, Vaiven, Anchura, Volumen, Total };

enum class Marea : int { Densidad, Mezcla, Anchura, Sub, Ruido, Corte, Resonancia, Envolvente, Ataque, Caida, Sosten, Soltar, VaivenRitmo, VaivenFondo, Deslizar, Volumen, Total };

enum class Pixel : int { A, B, C, Mezcla, Resolucion, Muestreo, Barrido, BarridoTiempo, Arpegio, ArpegioRitmo, Ataque, Caida, Sosten, Soltar, Volumen, Total };

// Cinta: sus grabaciones se entregan aparte, con ponerZonas.
// Filtro: deja pasar graves, banda o agudos. Destino del vaivén: altura, filtro o volumen. Modo: normal, completa o una voz.
enum class Cinta : int { Afinar, Fino, Inicio, Deslizar, Filtro, Corte, Resonancia, Envolvente, Ataque, Caida, Sosten, Soltar, VaivenRitmo, VaivenFondo, VaivenDestino, Toque, Anchura, Modo, Volumen, Total };

// Verbo: su letra se entrega aparte, con ponerLetra.
// Humano: de una voz exacta, de robot, a una con respiración y pequeñas imperfecciones.
// Fuente: la letra, una grabación u otra máquina. Modo: una sílaba por nota o la frase entera. Voces: varias o una.
enum class Verbo : int { Fuente, Modo, Voces, Formante, Timbre, Humano, Aire, Consonantes, Articulacion, Coro, Sub, Deslizar, VaivenRitmo, VaivenFondo, Ataque, Soltar, Velocidad, Bandas, Oido, Anchura, Volumen, Total };

// Trama: seis perillas por cada uno de sus doce lugares (lugar * 6 + perilla) y las de la salida.
// Qué módulo hay en cada lugar y cómo se unen se entrega aparte, con ponerMontaje.
constexpr int kLugares = 12, kPerillas = 6;
enum class Trama : int { Perilla1 = 0, Soltar = kLugares * kPerillas, Voces, Deslizar, Volumen, Total };
// El orden es parte del formato: solo se agregan al final.
enum class Modulo : int {
    Vacio, Oscilador, Enjambre, Operador, Ruido, Cuerda, Filtro, Escalera, Vocal, Envolvente, Golpe, Vaiven, Azar, Reloj, Secuencia,
    Nivel, Mezcla, Anillo, Pliegue, Eco, Coro, Lados, Cruce, Control, Escala, Bits, Logica, Arpegio, Total
};
struct Montaje {
    std::array<int32_t, size_t(kLugares)> modulos{};
    // De dónde viene cada entrada: lugar * 4 + salida, o -1. El lugar doce como origen es el teclado
    // (nota, puerta, fuerza y azar), y como destino, la salida (izquierda y derecha).
    std::array<std::array<int32_t, 4>, size_t(kLugares + 1)> cables;
    Montaje() { for (auto& c : cables) c.fill(-1); }
};
Montaje montajeInicial();

enum class Canal : int { Volumen = kCanal, Pan, Graves, Medios, Agudos, Eco, Espacio, Mudo, Efecto1, Efecto2 = Efecto1 + kPorEfecto, Ancho = Efecto2 + kPorEfecto,
    // Cuánto baja el canal con cada bombo de Pulso, y qué tan lento vuelve.
    Bombeo, BombeoVuelta, Total = kParams };

// Cada espacio de efecto usa seis parámetros: tipo (en centésimos), cuatro perillas y encendido.
// El orden es parte del formato: solo se agregan al final.
enum class Efecto : int {
    Ninguno, Compresor, Distorsion, Bits, Autofiltro, Coro, Tremolo,
    Flanger, Fases, Retardo, Sala, Limitador, Ecualizador, Octavador, Vibrato, Paneo, Filtro,
    Cabina, Vinilo, Peine, Anillo, Anchura, Puerta, Transitorios, Pliegue, Total
};

enum class Master : int {
    EcoTiempo, EcoRepeticion, EcoApagado, EcoMezcla,
    EspacioTamano, EspacioDistancia, EspacioApagado, EspacioMezcla,
    Volumen, Efecto1, Efecto2 = Efecto1 + kPorEfecto,
    // El ecualizador y el limitador que siempre están en la salida, después de los efectos.
    EqGraves = Efecto2 + kPorEfecto, EqMedios, EqFrecuencia, EqAgudos, LimFuerza, LimTecho, LimSoltar, LimEncendido, Total
};

float valorInicial(Tipo tipo, int param);
float valorInicialMaster(int param);

struct Nota {
    float inicio = 0;   // en pasos (semicorcheas)
    float largo = 1;    // en pasos
    int32_t altura = 60;
    float fuerza = 0.8f;
    int32_t silaba = -1;  // en Verbo, cuál dice; -1: la que siga
    float suerte = 1;     // probabilidad de sonar en cada vuelta, de 0 a 1
};

// Automatización: desde ese paso, el parámetro toma ese valor.
struct Punto {
    float inicio = 0;
    int32_t param = 0;
    float valor = 0;
};

struct Patron {
    int compases = 1;
    int pasos = 0;  // cuánto dura; 0: sus compases en 4/4
    std::vector<Nota> notas;
    std::vector<Punto> puntos;
};

// Una grabación en memoria, que pueden compartir muchas teclas. Se crea una vez, fuera del
// hilo de audio, con muestras intercaladas de -1 a 1.
class Grabacion;
using Audio = std::shared_ptr<const Grabacion>;
// Cómo se corta una letra: una sílaba por línea. Las que alargan la anterior son un guion bajo.
std::string silabasDe(const std::string& letra);
Audio crearGrabacion(const float* muestras, size_t cuadros, int canales, double frecuencia);
// Igual, pero pide el sonido de a trozos para no tenerlo dos veces en memoria. "leer" llena el
// bloque y devuelve cuántos cuadros puso; cero cuando se acaba.
using Fuente = std::function<size_t(float* bloque, size_t cuadros)>;
Audio juntarGrabacion(const Fuente& leer, int canales, double frecuencia, size_t maximo);

// Dónde y cómo suena una grabación. Los puntos van en cuadros del original.
struct Zona {
    Audio grabacion;
    int32_t desde = 0, hasta = 127;       // teclas
    int32_t suave = 0, fuerte = 127;      // fuerza con que se toca
    int32_t raiz = 60;                    // la tecla en que suena como se grabó
    float afinar = 0;                     // semitonos, con decimales
    float volumen = 1, lado = 0;          // lado de -1 a 1
    int64_t inicio = 0, fin = 0;          // fin 0: hasta el final
    int32_t bucle = 0;                    // 0 no, 1 sigue, 2 va y vuelve
    int64_t bucleA = 0, bucleB = 0;
    float cruce = 0;                      // segundos en que se mezclan las puntas del bucle
    bool alReves = false;
    int32_t vuelta = 0, vueltas = 1;      // al repetir la tecla suena una distinta cada vez: esta es la "vuelta" de "vueltas"
    int32_t grupo = 0;                    // las del mismo grupo se cortan entre sí (0: ninguno)
    float caida = 0;                      // decibeles por segundo que baja desde que entra al bucle, como una cuerda
};

constexpr int kExacta = -2;
enum class TipoEvento : int32_t { NotaOn = 1, NotaOff = 2, Control = 3, Aprendido = 4, FinToma = 5, FinCancion = 6, Transporte = 7 };

struct Evento {
    TipoEvento tipo{};
    int32_t a = 0;      // nota o número de control
    float b = 0;        // fuerza o valor
    double posicion = -1; // pasos desde que empezó a sonar; -1 si está detenido
    int32_t param = -1;  // en Control y Aprendido: pista * 64 + parámetro; en NotaOn, kExacta si es un golpe repetido, que ya viene en su lugar
};

template <typename T, size_t N>
class Cola {  // un productor, un consumidor
    static_assert((N & (N - 1)) == 0, "N debe ser potencia de dos");
public:
    bool poner(const T& v) {
        const size_t w = w_.load(std::memory_order_relaxed);
        if (w - r_.load(std::memory_order_acquire) >= N) return false;
        d_[w & (N - 1)] = v;
        w_.store(w + 1, std::memory_order_release);
        return true;
    }
    bool sacar(T& v) {
        const size_t r = r_.load(std::memory_order_relaxed);
        if (r == w_.load(std::memory_order_acquire)) return false;
        v = d_[r & (N - 1)];
        r_.store(r + 1, std::memory_order_release);
        return true;
    }
private:
    // Fuera del objeto: un Motor debe caber en la pila de un hilo, que en Windows es de 1 MB.
    std::unique_ptr<T[]> d_ = std::make_unique<T[]>(N);
    std::atomic<size_t> w_{0}, r_{0};
};

class Maquina;
struct Recurso;

class Motor {
public:
    Motor();
    ~Motor();
    Motor(const Motor&) = delete;
    Motor& operator=(const Motor&) = delete;

    // Solo con el audio detenido.
    void prepararSalida(double frecuencia);

    // Hilo de audio: estéreo intercalado.
    void render(float* salida, int cuadros) noexcept;

    // Cualquier hilo.
    void ponerTipo(int pista, Tipo tipo);    // deja los valores iniciales de esa máquina
    void ponerParam(int pista, int param, float valor);  // pista kMaster: salida final
    float leerParam(int pista, int param) const;
    float leerVivo(int pista, int param) const;  // con la automatización aplicada
    void ponerPatron(int pista, const Patron& p);
    // Las dos fórmulas de Píxel. Devuelve -1 si se entienden, o el lugar del error
    // (más 1000 si está en la segunda); en ese caso sigue sonando lo anterior.
    int ponerFormulas(int pista, const std::string& una, const std::string& otra);
    // Las grabaciones de Cinta, o las de Pulso: ahí las teclas van de 0 a 7, una por golpe, y la
    // raíz es el mismo número. Se preparan aquí mismo, así que la primera vez puede tardar. Las
    // que no cambiaron se reutilizan. Puede llamarse desde cualquier hilo menos el de audio.
    void ponerZonas(int pista, const std::vector<Zona>& zonas);
    // Lo que canta Verbo. Cada nota dice una sílaba.
    void ponerLetra(int pista, const std::string& texto);
    // O una voz grabada, para que las notas canten con ella. Los puntos van en cuadros; cero a cero es entera.
    void ponerVoz(int pista, const Audio& voz, size_t desde = 0, size_t hasta = 0);
    // Los módulos y cables de Trama. Lo que no calza se ignora.
    void ponerMontaje(int pista, const Montaje& m);
    void ponerTempo(float bpm);
    void ponerShuffle(float cantidad, bool semicorcheas);
    void ponerMetronomo(bool activo, float volumen);
    void ponerCompas(int pasos);  // cada cuánto acentúa el metrónomo
    // Qué notas del teclado se pueden tocar, un bit por semitono desde el do. Las otras suenan en la más cercana.
    void ponerEscala(int pista, int mascara);
    void tocar(double desde = 0);
    // Al llegar a "hasta" vuelve a "desde" o se detiene. Con hasta <= desde no hay zona.
    void ponerZona(double desde, double hasta, bool repetir);
    void ponerCancion(bool activa);          // los patrones suenan una vez, en su posición
    void detener();
    void silencio();
    // Suelta solo lo que se toca a mano: teclas, controlador y pedal. Lo que toca la canción sigue.
    void soltarTeclas();
    // Libre: tal cual, aunque la pista tenga una escala.
    void notaOn(int pista, int altura, float fuerza, bool libre = false);
    void notaOff(int pista, int altura);
    // Mientras se mantiene apretado un golpe de Pulso, se repite cada tantos pasos. Cero no repite.
    void ponerRepeticion(float pasos);
    // Con qué fuerza sigue repitiéndose un golpe que está apretado.
    void presion(int pista, int altura, float fuerza);

    // MIDI crudo del controlador, en trozos de cualquier tamaño.
    void midi(const uint8_t* datos, size_t n);
    void pistaMidi(int pista);
    void aprender(int pista, int param);              // param -1 cancela
    void asignarControl(int cc, int pista, int param);  // param -1 lo suelta
    void latenciaSalida(float ms) { latenciaMs_.store(ms, std::memory_order_relaxed); }

    // Hilo de la interfaz.
    bool leerEvento(Evento& e) { return eventos_.sacar(e); }
    double posicion() const { return posPublica_.load(std::memory_order_relaxed); }
    bool sonando() const { return sonandoPublico_.load(std::memory_order_relaxed); }
    float nivel(int pista) const;
    float nivelLado(int pista, int lado) const;  // 0 izquierda, 1 derecha; kMaster: la salida
    float sonoridad() const;  // cuánto se oye la salida, en LUFS de los últimos 3 s; -70 es silencio
    float nivelSalida() const { return nivelSalida_.load(std::memory_order_relaxed); }
    float carga() const { return carga_.load(std::memory_order_relaxed); }
    void onda(float* destino, int n) const;
    uint32_t perdidos() const { return perdidos_.load(std::memory_order_relaxed); }

private:
    std::array<std::atomic<Tipo>, size_t(kMaxPistas)> tipos_{};  // lo que se pidió poner en cada pista
    enum class Op : uint8_t { Param, Patron, Tempo, Shuffle, Metronomo, Tocar, Detener, Silencio,
                              NotaOn, NotaOff, Control, Flexion, PistaMidi, Aprender, Asignar,
                              Tipo, Zona, Cancion, Recurso, Compas, Escala, Transporte, Teclas, Repeticion, Presion };
    struct Orden { Op op{}; int32_t a = 0, b = 0; double v = 0, w = 0; Patron* p = nullptr; Maquina* m = nullptr; auroralab::Recurso* r = nullptr; };
    struct Basura { Patron* p = nullptr; Maquina* m = nullptr; auroralab::Recurso* r = nullptr; };
    struct Pista;
    struct Salida;

    void enviar(const Orden& o);
    void aplicar(const Orden& o) noexcept;
    void tramo(float* salida, int cuadros) noexcept;
    void avisar(TipoEvento t, int a, float b, int param = -1) noexcept;
    float desfase(double paso) const noexcept;
    void fijar(int pista, int param, float v) noexcept;
    void cortarNotas() noexcept;
    void perseguir(Pista& p) noexcept;
    void soltarPedal() noexcept;
    void soltarManos(int pista) noexcept;
    int enEscala(int pista, int nota) const noexcept;
    int apagar(int pista, int tecla) noexcept;
    void repetir(int cuadros, double porMuestra) noexcept;
    void bombo(const Pista& p, int altura) noexcept;
    void vaciarBasura();
    void tirar(const Basura& b) noexcept;
    static void borrar(const Basura& b);

    double fs_ = 48000;
    std::array<std::unique_ptr<Pista>, kMaxPistas> pistas_;
    std::unique_ptr<Salida> salida_;

    std::mutex entrada_;  // solo entre productores; el hilo de audio nunca lo toca
    std::mutex estudio_;  // cuida lo ya preparado de cada pista
    struct Preparadas;
    std::array<std::unique_ptr<Preparadas>, kMaxPistas> preparadas_;
    Cola<Orden, 8192> ordenes_;  // abrir una canción de 14 máquinas usa cerca de 1.900
    Cola<Evento, 512> eventos_;
    Cola<Basura, 512> basura_;

    // Estado del hilo de audio.
    bool sonando_ = false;
    double pos_ = 0;
    float bpm_ = 124, shuffle_ = 0;
    bool shuffle16_ = true, metronomo_ = false;
    float volMetro_ = 0.5f, volSuave_ = 0.8f;
    bool cancion_ = false, repetir_ = true;
    double zonaA_ = 0, zonaB_ = 0;
    int compas_ = kPasosPorCompas;
    double faseClic_ = 0;
    float envClic_ = 0, tonoClic_ = 1300;
    int pistaMidi_ = 0, aprender_ = -1;
    bool pedal_ = false;                   // pedal de sostener (control 64)
    std::bitset<128> sostenidas_;          // teclas ya soltadas que siguen por el pedal
    std::array<int16_t, 128> controles_{};
    std::array<uint16_t, size_t(kMaxPistas)> escalas_{};
    // Con una escala, qué nota suena por cada tecla abajo; -1 si ninguna.
    std::array<std::array<int8_t, 128>, size_t(kMaxPistas)> suenaPor_{};

    // Golpes apretados que se repiten. Con la canción andando siguen su rejilla; detenida, un reloj propio.
    struct Repetido { int pista = 0, tecla = 0, altura = 0; float fuerza = 0; double falta = 0; };
    std::array<Repetido, 16> repetidos_{};
    int nRepetidos_ = 0;
    double repeticion_ = 0;
    // Segundos desde el último bombo, para el bombeo.
    // Para la probabilidad de cada nota. Parte igual en cada Tocar: exportar da siempre lo mismo.
    static constexpr uint32_t kSemilla = 0x9E3779B9u;
    uint32_t dado_ = kSemilla;
    float dado() noexcept { dado_ ^= dado_ << 13; dado_ ^= dado_ >> 17; dado_ ^= dado_ << 5; return float(dado_ >> 8) / 16777216.f; }
    double desdeBombo_ = 1e9;
    bool hayBombo_ = false;

    // Publicado hacia la interfaz.
    std::atomic<double> posPublica_{-1};
    std::atomic<bool> sonandoPublico_{false};
    std::array<std::atomic<float>, 2> ladosSalida_{};
    std::atomic<float> sonoridad_{-70};
    std::atomic<float> nivelSalida_{0}, carga_{0}, latenciaMs_{0};
    std::atomic<uint32_t> perdidos_{0};
    static constexpr int kOnda = 4096;
    std::array<std::atomic<float>, kOnda> onda_{};
    std::atomic<uint32_t> ondaPos_{0};

    // Lector MIDI (hilo del controlador).
    uint8_t estadoMidi_ = 0, datoMidi_[2]{};
    int nDatosMidi_ = 0;
    bool sysex_ = false;
    uint8_t mmc_[5]{};
    int nMmc_ = 0;
};

}  // namespace auroralab
