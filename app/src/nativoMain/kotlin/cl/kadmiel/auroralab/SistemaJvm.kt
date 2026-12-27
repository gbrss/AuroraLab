package cl.kadmiel.auroralab

import cl.kadmiel.auroralab.recursos.Res
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.math.abs
import kotlin.math.min

/** Las grabaciones, abiertas y analizadas por la parte en C++. */
internal object AudiosNativos : Audios {
    override fun abrir(b: ByteArray, maximo: Int): Audio? {
        val f = DoubleArray(11); val h = Jni.abrirAudio(b, maximo, f); if (h == 0L) return null
        return Audio(h, f[0].toInt(), f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4].toFloat(), f[5].toInt(), f[6].toInt(), f[7].toInt(), f[8] != 0.0, f[9].toInt(), f[10].toInt())
    }
    override fun soltar(a: Audio) = Jni.soltarAudio(a.h)
    override fun dibujar(a: Audio, desde: Int, hasta: Int, destino: FloatArray) = Jni.dibujar(a.h, desde, hasta, destino)
    override fun nota(a: Audio, desde: Int, hasta: Int) = Jni.nota(a.h, desde, hasta)
    override fun pico(a: Audio, desde: Int, hasta: Int) = Jni.pico(a.h, desde, hasta)
    override fun golpes(a: Audio, sensibilidad: Float, desde: Int, hasta: Int): IntArray = Jni.golpes(a.h, sensibilidad, desde, hasta)
    override fun bucle(a: Audio, desde: Int, hasta: Int) = DoubleArray(4).also { Jni.bucle(a.h, desde, hasta, it) }
}

/** Un solo hilo para lo que puede tardar: así los pedidos se cumplen en orden. */
private object Fondo {
    // Los decodificadores usan más pila que la que Android le da a un hilo.
    val hilo = Executors.newSingleThreadExecutor { r -> Thread(null, r, "grabaciones", 4L shl 20).apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
}

/** Lo que se hace igual en Android que en un computador. */
interface SistemaJvm : Sistema {
    /** Donde la app guarda lo suyo. */
    val carpeta: File
    fun enInterfaz(f: () -> Unit)
    /** Lo más grande que conviene tener en memoria al importar. */
    val tope: Long get() = min(Runtime.getRuntime().maxMemory() / 3, 200_000_000L)

    override val audios: Audios get() = AudiosNativos

    override fun leer(nombre: String): String? = leerBytes(nombre)?.decodeToString()
    override fun leerBytes(nombre: String): ByteArray? = runCatching { File(carpeta, nombre).takeIf { it.isFile }?.readBytes() }.getOrNull()
    override fun escribir(nombre: String, texto: String): Boolean = escribirBytes(nombre, texto.encodeToByteArray())
    override fun escribirBytes(nombre: String, b: ByteArray): Boolean = runCatching {
        // Se escribe aparte y se reemplaza, para no perder nada si algo se corta.
        val f = File(carpeta, nombre); f.parentFile?.mkdirs()
        val t = File(f.parentFile, f.name + ".nuevo"); t.writeBytes(b)
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }.isSuccess
    override fun borrar(nombre: String) { File(carpeta, nombre).delete() }
    override fun listar(carpeta: String): List<String> = File(this.carpeta, carpeta).list()?.toList().orEmpty()
    override fun recurso(nombre: String): ByteArray? = runCatching {
        var r: Result<ByteArray>? = null; val listo = CountDownLatch(1)
        suspend { Res.readBytes("files/$nombre") }.startCoroutine(Continuation(EmptyCoroutineContext) { r = it; listo.countDown() })
        listo.await(); r!!.getOrThrow()
    }.getOrNull()

    override fun huella(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    /** Calidad 0,7: cerca de 220 kb/s. */
    override fun ogg(frecuencia: Int): Codificador = object : Codificador {
        private val h = Jni.abrirOgg(frecuencia, .7f).also { check(it != 0L) }
        override fun escribir(x: FloatArray, cuadros: Int) = Jni.escribirOgg(h, x, cuadros)
        override fun cerrar() = Jni.cerrarOgg(h)
    }
    override fun paquete(salida: (ByteArray, Int) -> Unit): Paquete = object : Paquete {
        private val z = ZipOutputStream(object : java.io.OutputStream() {
            override fun write(b: Int) = salida(byteArrayOf(b.toByte()), 1)
            override fun write(b: ByteArray, desde: Int, n: Int) = if (desde == 0) salida(b, n) else salida(b.copyOfRange(desde, desde + n), n)
        // El audio casi no se achica: comprimir poco es mucho más rápido.
        }.buffered(1 shl 16)).apply { setLevel(1) }
        override fun abrir(nombre: String) = z.putNextEntry(ZipEntry(nombre))
        override fun escribir(b: ByteArray, n: Int) = z.write(b, 0, n)
        override fun cerrar() = z.finish().also { z.flush() }
    }
    override fun empaquetar(a: List<Archivo>): ByteArray {
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z -> a.forEach { z.putNextEntry(ZipEntry(it.nombre)); z.write(it.bytes); z.closeEntry() } }
        return s.toByteArray()
    }
    /** Los nombres con tilde de un ZIP antiguo no vienen en UTF-8: se prueba también con otro alfabeto. */
    override fun desempaquetar(b: ByteArray): List<Archivo>? = listOf(Charsets.UTF_8, Charsets.ISO_8859_1).firstNotNullOfOrNull { alfabeto ->
        runCatching {
            val l = ArrayList<Archivo>(); var total = 0L; val t = ByteArray(1 shl 16)
            ZipInputStream(ByteArrayInputStream(b), alfabeto).use { z ->
                while (l.size < 4000) {
                    val e = z.nextEntry ?: break; if (e.isDirectory) continue
                    val s = ByteArrayOutputStream()
                    while (true) { val k = z.read(t); if (k < 0) break; total += k; require(total <= tope) { "demasiado grande" }; s.write(t, 0, k) }
                    l += Archivo(e.name.replace('\\', '/'), s.toByteArray())
                }
            }
            l.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    override fun <T> turno(f: () -> T): T = synchronized(Fondo) { f() }
    override fun enFondo(trabajo: () -> Unit, luego: () -> Unit) { Fondo.hilo.execute { runCatching(trabajo).onFailure { it.printStackTrace() }; enInterfaz(luego) } }
}

/** Un WAV de 16 bits. */
internal fun wav(datos: ByteArray, canales: Int, frecuencia: Int): ByteArray {
    val s = ByteArrayOutputStream(datos.size + 44)
    fun t(x: String) = s.write(x.encodeToByteArray())
    fun n(v: Int, b: Int) { for (i in 0 until b) s.write(v shr (8 * i)) }
    t("RIFF"); n(36 + datos.size, 4); t("WAVEfmt "); n(16, 4); n(1, 2); n(canales, 2); n(frecuencia, 4); n(frecuencia * canales * 2, 4); n(canales * 2, 2); n(16, 2); t("data"); n(datos.size, 4)
    s.write(datos); return s.toByteArray()
}

/** Lo que va entrando por el micrófono: 16 bits, un canal. */
internal class Toma(private val frecuencia: Int, private val nivel: (Float, Float) -> Unit) {
    private val s = ByteArrayOutputStream(); private var pico = 0; private var van = 0; private var aviso = 0
    val lleno get() = van >= Taller.MAXIMO
    /** [b] trae los bytes en el orden de un WAV. */
    fun sumar(b: ByteArray, n: Int) {
        s.write(b, 0, n); for (i in 0 until n - 1 step 2) pico = maxOf(pico, abs((b[i].toInt() and 255) or (b[i + 1].toInt() shl 8)))
        van += n / 2; if (van - aviso >= frecuencia / 15) { nivel(pico / 32768f, van.toFloat() / frecuencia); aviso = van; pico = 0 }
    }
    /** Null si no alcanzó a grabar nada. */
    fun terminar(): ByteArray? = if (van < frecuencia / 20) null else wav(s.toByteArray(), 1, frecuencia)
}
