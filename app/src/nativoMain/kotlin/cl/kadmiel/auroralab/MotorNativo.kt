package cl.kadmiel.auroralab

/** Funciones de motor_jni.cpp. "h" es la dirección del motor. */
internal object Jni {
    external fun vivo(): Long
    external fun crear(frecuencia: Int): Long
    external fun borrar(h: Long)
    external fun render(h: Long, destino: FloatArray)
    external fun midi(h: Long, datos: ByteArray, desde: Int, n: Int)
    external fun tipo(h: Long, pista: Int, tipo: Int)
    external fun param(h: Long, pista: Int, p: Int, v: Float)
    external fun patron(h: Long, pista: Int, pasos: Int, notas: FloatArray, puntos: FloatArray, silabas: IntArray)
    external fun letra(h: Long, pista: Int, texto: ByteArray)
    external fun silabas(texto: ByteArray): ByteArray
    external fun montaje(h: Long, pista: Int, numeros: IntArray)
    external fun formulas(h: Long, pista: Int, una: String, otra: String): Int
    external fun zonas(h: Long, pista: Int, audios: LongArray, datos: DoubleArray)
    external fun tempo(h: Long, v: Float)
    external fun shuffle(h: Long, v: Float, semicorcheas: Boolean)
    external fun metronomo(h: Long, activo: Boolean, volumen: Float)
    external fun cancion(h: Long, activa: Boolean)
    external fun compas(h: Long, pasos: Int)
    external fun escala(h: Long, pista: Int, mascara: Int)
    external fun abrirOgg(frecuencia: Int, calidad: Float): Long
    external fun escribirOgg(h: Long, x: FloatArray, cuadros: Int): ByteArray
    external fun cerrarOgg(h: Long)
    external fun zona(h: Long, desde: Double, hasta: Double, repetir: Boolean)
    external fun tocar(h: Long, desde: Double)
    external fun detener(h: Long)
    external fun silencio(h: Long)
    external fun soltarTeclas(h: Long)
    external fun notaOn(h: Long, pista: Int, n: Int, fuerza: Float, libre: Boolean)
    external fun repeticion(h: Long, pasos: Float)
    external fun presion(h: Long, pista: Int, n: Int, fuerza: Float)
    external fun notaOff(h: Long, pista: Int, n: Int)
    external fun pistaMidi(h: Long, pista: Int)
    external fun aprender(h: Long, pista: Int, p: Int)
    external fun asignar(h: Long, cc: Int, pista: Int, p: Int)
    external fun eventos(h: Long, destino: DoubleArray): Int
    external fun posicion(h: Long): Double
    external fun sonando(h: Long): Boolean
    external fun nivel(h: Long): Float
    external fun niveles(h: Long, destino: FloatArray)
    external fun vivos(h: Long, pista: Int, destino: FloatArray)
    external fun carga(h: Long): Float
    external fun onda(h: Long, destino: FloatArray)

    // Grabaciones. La dirección hay que soltarla cuando ya no se use.
    external fun abrirAudio(datos: ByteArray, maximo: Int, ficha: DoubleArray): Long
    external fun soltarAudio(h: Long)
    external fun dibujar(h: Long, desde: Int, hasta: Int, destino: FloatArray)
    external fun nota(h: Long, desde: Int, hasta: Int): Float
    external fun pico(h: Long, desde: Int, hasta: Int): Float
    external fun golpes(h: Long, sensibilidad: Float, desde: Int, hasta: Int): IntArray
    external fun bucle(h: Long, desde: Int, hasta: Int, destino: DoubleArray)

    // Salida de audio, propia de cada sistema.
    external fun abrir(api: Int): Boolean
    external fun cerrar()
    external fun estado(): String
}

/** El motor en C++. */
class MotorNativo internal constructor(private val h: Long) : MotorAparte {
    override fun tipo(pista: Int, tipo: Int) = Jni.tipo(h, pista, tipo)
    override fun param(pista: Int, p: Int, v: Float) = Jni.param(h, pista, p, v)
    override fun patron(pista: Int, pasos: Int, notas: FloatArray, puntos: FloatArray, silabas: IntArray) = Jni.patron(h, pista, pasos, notas, puntos, silabas)
    override fun letra(pista: Int, texto: String) = Jni.letra(h, pista, texto.encodeToByteArray())
    override fun silabas(texto: String) = Jni.silabas(texto.encodeToByteArray()).decodeToString().let { if (it.isEmpty()) emptyList() else it.split('\n') }
    override fun montaje(pista: Int, numeros: IntArray) = Jni.montaje(h, pista, numeros)
    override fun formulas(pista: Int, una: String, otra: String) = Jni.formulas(h, pista, una, otra)
    override fun zonas(pista: Int, audios: LongArray, datos: DoubleArray) = Jni.zonas(h, pista, audios, datos)
    override fun tempo(v: Float) = Jni.tempo(h, v)
    override fun shuffle(v: Float, semicorcheas: Boolean) = Jni.shuffle(h, v, semicorcheas)
    override fun metronomo(activo: Boolean, volumen: Float) = Jni.metronomo(h, activo, volumen)
    override fun cancion(activa: Boolean) = Jni.cancion(h, activa)
    override fun compas(pasos: Int) = Jni.compas(h, pasos)
    override fun escala(pista: Int, mascara: Int) = Jni.escala(h, pista, mascara)
    override fun zona(desde: Double, hasta: Double, repetir: Boolean) = Jni.zona(h, desde, hasta, repetir)
    override fun tocar(desde: Double) = Jni.tocar(h, desde)
    override fun detener() = Jni.detener(h)
    override fun silencio() = Jni.silencio(h)
    override fun soltarTeclas() = Jni.soltarTeclas(h)
    override fun notaOn(pista: Int, n: Int, fuerza: Float, libre: Boolean) = Jni.notaOn(h, pista, n, fuerza, libre)
    override fun repeticion(pasos: Float) = Jni.repeticion(h, pasos)
    override fun presion(pista: Int, n: Int, fuerza: Float) = Jni.presion(h, pista, n, fuerza)
    override fun notaOff(pista: Int, n: Int) = Jni.notaOff(h, pista, n)
    override fun pistaMidi(pista: Int) = Jni.pistaMidi(h, pista)
    override fun aprender(pista: Int, p: Int) = Jni.aprender(h, pista, p)
    override fun asignar(cc: Int, pista: Int, p: Int) = Jni.asignar(h, cc, pista, p)
    override fun eventos(destino: DoubleArray) = Jni.eventos(h, destino)
    override fun posicion() = Jni.posicion(h)
    override fun sonando() = Jni.sonando(h)
    override fun nivel() = Jni.nivel(h)
    override fun niveles(destino: FloatArray) = Jni.niveles(h, destino)
    override fun vivos(pista: Int, destino: FloatArray) = Jni.vivos(h, pista, destino)
    override fun carga() = Jni.carga(h)
    override fun onda(destino: FloatArray) = Jni.onda(h, destino)
    override fun render(destino: FloatArray) = Jni.render(h, destino)
    override fun cerrar() = Jni.borrar(h)
    /** Varios controladores pueden escribir a la vez: se turnan para no mezclar mensajes. */
    @Synchronized fun midi(datos: ByteArray, desde: Int, n: Int) = Jni.midi(h, datos, desde, n)
}
