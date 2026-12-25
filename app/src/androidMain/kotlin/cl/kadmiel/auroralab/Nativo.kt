package cl.kadmiel.auroralab

/** Motor en C++. Los métodos coinciden con puente.cpp. */
object Nativo : Motor {
    init { System.loadLibrary("auroralab") }

    external fun abrir(api: Int): Boolean
    external fun cerrar()
    external fun estado(): String
    external fun midi(datos: ByteArray, desde: Int, n: Int)

    external override fun tipo(pista: Int, tipo: Int)
    external override fun param(pista: Int, p: Int, v: Float)
    external override fun patron(pista: Int, compases: Int, notas: FloatArray)
    external override fun tempo(v: Float)
    external override fun shuffle(v: Float, semicorcheas: Boolean)
    external override fun metronomo(activo: Boolean, volumen: Float)
    external override fun cancion(activa: Boolean)
    external override fun zona(desde: Double, hasta: Double, repetir: Boolean)
    external override fun tocar(desde: Double)
    external override fun detener()
    external override fun silencio()
    external override fun notaOn(pista: Int, n: Int, fuerza: Float)
    external override fun notaOff(pista: Int, n: Int)
    external override fun pistaMidi(pista: Int)
    external override fun aprender(pista: Int, p: Int)
    external override fun asignar(cc: Int, pista: Int, p: Int)
    external override fun eventos(destino: DoubleArray): Int
    external override fun posicion(): Double
    external override fun sonando(): Boolean
    external override fun nivel(): Float
    external override fun niveles(destino: FloatArray)
    external override fun carga(): Float
    external override fun onda(destino: FloatArray)
}
