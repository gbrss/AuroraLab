package cl.kadmiel.auroralab

/** Motor en C++. Los métodos coinciden con puente.cpp. */
object Nativo : Motor {
    init { System.loadLibrary("auroralab") }

    external fun abrir(api: Int): Boolean
    external fun cerrar()
    external fun estado(): String
    external fun midi(datos: ByteArray, desde: Int, n: Int)

    external override fun param(p: Int, v: Float)
    external override fun leerParam(p: Int): Float
    external override fun patron(compases: Int, notas: FloatArray)
    external override fun tempo(v: Float)
    external override fun shuffle(v: Float, semicorcheas: Boolean)
    external override fun metronomo(activo: Boolean, volumen: Float)
    external override fun tocar()
    external override fun detener()
    external override fun silencio()
    external override fun notaOn(n: Int, fuerza: Float)
    external override fun notaOff(n: Int)
    external override fun aprender(p: Int)
    external override fun asignar(cc: Int, p: Int)
    external override fun eventos(destino: DoubleArray): Int
    external override fun posicion(): Double
    external override fun nivel(): Float
    external override fun carga(): Float
    external override fun onda(destino: FloatArray)
}
