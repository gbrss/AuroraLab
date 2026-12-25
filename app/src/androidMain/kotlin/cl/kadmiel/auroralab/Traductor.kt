package cl.kadmiel.auroralab

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder

/** Pasa a WAV lo que el motor no abre pero Android sí, como AAC u Opus: son los formatos de las grabadoras y los chats. */
internal object Traductor {
    fun wav(b: ByteArray): ByteArray? = runCatching {
        val x = MediaExtractor()
        try {
            x.setDataSource(object : MediaDataSource() {
                override fun getSize() = b.size.toLong()
                override fun readAt(p: Long, destino: ByteArray, o: Int, n: Int): Int {
                    if (p >= b.size) return -1
                    val k = minOf(n, b.size - p.toInt()); b.copyInto(destino, o, p.toInt(), p.toInt() + k); return k
                }
                override fun close() {}
            })
            val pista = (0 until x.trackCount).first { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
            x.selectTrack(pista); decodificar(x, x.getTrackFormat(pista))
        } finally { x.release() }
    }.getOrNull()

    private fun decodificar(x: MediaExtractor, f: MediaFormat): ByteArray? {
        val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
        try {
            c.configure(f, null, null, 0); c.start()
            var canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var frecuencia = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var decimales = false
            val s = ByteArrayOutputStream(); val info = MediaCodec.BufferInfo(); var quedan = true; var espera = 0
            while (s.size() < Taller.MAXIMO.toLong() * 2 * canales && espera < 500) {
                if (quedan) c.dequeueInputBuffer(4000).let { i ->
                    if (i < 0) return@let
                    val n = x.readSampleData(c.getInputBuffer(i)!!, 0)
                    if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); quedan = false } else { c.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() }
                }
                val o = c.dequeueOutputBuffer(info, 4000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val g = c.outputFormat; canales = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); frecuencia = g.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    decimales = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                if (o < 0) { espera++; continue }
                espera = 0
                val d = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()); d.position(info.offset); d.limit(info.offset + info.size)
                if (decimales) while (d.remaining() >= 4) { val v = (d.getFloat() * 32767).toInt().coerceIn(-32768, 32767); s.write(v); s.write(v shr 8) }
                else ByteArray(info.size).let { d.get(it); s.write(it, 0, it.size) }
                c.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            return if (s.size() == 0) null else wav(s.toByteArray(), canales, frecuencia)
        } finally { c.release() }
    }
}
