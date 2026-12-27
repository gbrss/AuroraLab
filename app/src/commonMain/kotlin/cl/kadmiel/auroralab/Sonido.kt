package cl.kadmiel.auroralab

import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Escribe una canción como WAV estéreo de 16 bits, o con el [Codificador] que se le pase, sin pasar por el parlante. */
object Sonido {
    /** Segundos que se dejan al final para que terminen el eco y la reverberación. */
    private const val COLA = 3
    private const val CUADROS = 2048

    fun wav(m: MotorAparte, p: Proyecto, zona: Pair<Int, Int>?, fs: Int, grabaciones: (Int, Grabaciones?) -> Unit, salida: (ByteArray, Int) -> Unit, ogg: Codificador? = null, avance: (Float) -> Boolean): Boolean {
        val per = p.porCompas.toDouble()
        val a = zona?.first ?: 0; val b = zona?.second ?: p.compases
        enviar(m, p.copy(repetir = false), null, grabaciones)
        m.zona(a * per, b * per, false)
        m.tocar(a * per)
        val cuerpo = ceil((b - a) * 60.0 * p.pulsos / p.tempo * fs).toLong(); val total = cuerpo + COLA * fs
        if (ogg == null) cabecera(total, fs).let { salida(it, it.size) }
        val x = FloatArray(CUADROS * 2); val y = ByteArray(CUADROS * 4)
        var hechos = 0L; var azar = 12345; val apaga = fs / 2
        while (hechos < total) {
            m.render(x)
            val n = min(CUADROS.toLong(), total - hechos).toInt()
            if (ogg != null) {
                for (i in 0 until n * 2) { val faltan = total - hechos - i / 2; if (faltan < apaga) x[i] *= faltan / apaga.toFloat() }
                ogg.escribir(x, n).let { salida(it, it.size) }; hechos += n
                if (!avance(hechos.toFloat() / total)) return false
                continue
            }
            for (i in 0 until n * 2) {
                // Un ruido mínimo antes de redondear evita la aspereza en los finales suaves.
                azar = azar * 1103515245 + 12345; val r1 = (azar ushr 16 and 0x7FFF) / 32768f; azar = azar * 1103515245 + 12345; val r2 = (azar ushr 16 and 0x7FFF) / 32768f
                val faltan = total - hechos - i / 2; val g = if (faltan < apaga) faltan / apaga.toFloat() else 1f
                val v = (x[i] * g * 32766f + r1 - r2).roundToInt().coerceIn(-32768, 32767)
                y[i * 2] = v.toByte(); y[i * 2 + 1] = (v shr 8).toByte()
            }
            salida(y, n * 4); hechos += n
            if (!avance(hechos.toFloat() / total)) return false
        }
        if (ogg != null) ogg.escribir(x, 0).let { salida(it, it.size) }
        return true
    }

    private fun cabecera(cuadros: Long, fs: Int): ByteArray {
        val datos = (cuadros * 4).coerceAtMost(0xFFFFFFFFL - 36); val b = ArrayList<Byte>(44)
        fun t(s: String) = s.forEach { b += it.code.toByte() }
        fun n(v: Long, bytes: Int) = repeat(bytes) { b += (v shr (8 * it)).toByte() }
        t("RIFF"); n(datos + 36, 4); t("WAVEfmt "); n(16, 4); n(1, 2); n(2, 2); n(fs.toLong(), 4); n(fs * 4L, 4); n(4, 2); n(16, 2); t("data"); n(datos, 4)
        return b.toByteArray()
    }
}
