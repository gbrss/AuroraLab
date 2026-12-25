// AuroraLab: motor de audio propio.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
//
// Reglas del hilo de audio: render() no reserva memoria, no bloquea y no llama
// al sistema. Todo lo que entra lo hace por una cola sin bloqueos.
#pragma once

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace auroralab {

constexpr int kMaxPistas = 14;
constexpr int kMaxCompases = 8;
constexpr int kPasosPorCompas = 16;

// Parámetros de Ácida. Todos van de 0 a 1. El orden es parte del formato de
// los presets y del aprendizaje MIDI: solo se agregan al final.
enum class Acida : int {
    Corte, Resonancia, Envolvente, Caida, Acento, Saturacion,
    Afinar, VaivenRitmo, VaivenFondo, Deslizar, Onda, Volumen,
    Total
};
constexpr int kParams = static_cast<int>(Acida::Total);

struct Nota {
    float inicio = 0;   // en pasos (semicorcheas)
    float largo = 1;    // en pasos
    int32_t altura = 60;
    float fuerza = 0.8f;
};

struct Patron {
    int compases = 1;
    std::vector<Nota> notas;
};

enum class TipoEvento : int32_t { NotaOn = 1, NotaOff = 2, Control = 3, Aprendido = 4, FinToma = 5 };

struct Evento {
    TipoEvento tipo{};
    int32_t a = 0;      // nota o número de control
    float b = 0;        // fuerza o valor
    double posicion = -1; // pasos desde que empezó a sonar; -1 si está detenido
    int32_t param = -1;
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
    std::array<T, N> d_{};
    std::atomic<size_t> w_{0}, r_{0};
};

class VozAcida;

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
    void ponerParam(int pista, int param, float valor);
    float leerParam(int pista, int param) const;
    void ponerPatron(int pista, const Patron& p);
    void ponerTempo(float bpm);
    void ponerShuffle(float cantidad, bool semicorcheas);
    void ponerMetronomo(bool activo, float volumen);
    void ponerVolumen(float v);
    void tocar();
    void detener();
    void silencio();
    void notaOn(int pista, int altura, float fuerza);
    void notaOff(int pista, int altura);

    // MIDI crudo del controlador, en trozos de cualquier tamaño.
    void midi(const uint8_t* datos, size_t n);
    void pistaMidi(int pista);
    void aprender(int param);                 // -1 cancela
    void asignarControl(int cc, int param);   // -1 lo suelta
    void latenciaSalida(float ms) { latenciaMs_.store(ms, std::memory_order_relaxed); }

    // Hilo de la interfaz.
    bool leerEvento(Evento& e) { return eventos_.sacar(e); }
    double posicion() const { return posPublica_.load(std::memory_order_relaxed); }
    bool sonando() const { return sonandoPublico_.load(std::memory_order_relaxed); }
    float nivel(int pista) const;
    float nivelSalida() const { return nivelSalida_.load(std::memory_order_relaxed); }
    float carga() const { return carga_.load(std::memory_order_relaxed); }
    void onda(float* destino, int n) const;
    uint32_t perdidos() const { return perdidos_.load(std::memory_order_relaxed); }

private:
    enum class Op : uint8_t { Param, Patron, Tempo, Shuffle, Metronomo, Volumen, Tocar, Detener, Silencio,
                              NotaOn, NotaOff, Control, Flexion, PistaMidi, Aprender, Asignar };
    struct Orden { Op op{}; int32_t a = 0, b = 0; float v = 0, w = 0; Patron* p = nullptr; };
    struct Pista;

    void enviar(const Orden& o);
    void aplicar(const Orden& o) noexcept;
    void tramo(float* salida, int cuadros) noexcept;
    void avisar(TipoEvento t, int a, float b, int param = -1) noexcept;
    float desfase(double paso) const noexcept;
    void vaciarBasura();

    double fs_ = 48000;
    std::array<std::unique_ptr<Pista>, kMaxPistas> pistas_;

    std::mutex entrada_;  // solo entre productores; el hilo de audio nunca lo toca
    Cola<Orden, 2048> ordenes_;
    Cola<Evento, 512> eventos_;
    Cola<Patron*, 512> basura_;

    // Estado del hilo de audio.
    bool sonando_ = false;
    double pos_ = 0;
    float bpm_ = 124, shuffle_ = 0;
    bool shuffle16_ = true, metronomo_ = false;
    float volMetro_ = 0.5f, volumen_ = 0.8f, volSuave_ = 0.8f;
    double faseClic_ = 0;
    float envClic_ = 0, tonoClic_ = 1300;
    int pistaMidi_ = 0, aprender_ = -1;
    std::array<int8_t, 128> controles_{};

    // Publicado hacia la interfaz.
    std::atomic<double> posPublica_{-1};
    std::atomic<bool> sonandoPublico_{false};
    std::atomic<float> nivelSalida_{0}, carga_{0}, latenciaMs_{0};
    std::atomic<uint32_t> perdidos_{0};
    static constexpr int kOnda = 4096;
    std::array<std::atomic<float>, kOnda> onda_{};
    std::atomic<uint32_t> ondaPos_{0};

    // Lector MIDI (hilo del controlador).
    uint8_t estadoMidi_ = 0, datoMidi_[2]{};
    int nDatosMidi_ = 0;
    bool sysex_ = false;
};

}  // namespace auroralab
