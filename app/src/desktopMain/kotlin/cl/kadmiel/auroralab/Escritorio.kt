package cl.kadmiel.auroralab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Desktop
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.util.Locale
import javax.imageio.ImageIO
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import kotlin.concurrent.thread
import kotlin.system.exitProcess

private val windows = System.getProperty("os.name").startsWith("Windows")

/** La biblioteca del motor viaja dentro del programa y se copia para cargarla. */
private fun cargarMotor() {
    val n = if (windows) "auroralab.dll" else "libauroralab.so"
    val f = File.createTempFile("auroralab", if (windows) ".dll" else ".so").apply { deleteOnExit() }
    val e = SistemaEscritorio::class.java.getResourceAsStream("/nativo/$n") ?: error("Falta el motor: /nativo/$n")
    e.use { x -> f.outputStream().use { x.copyTo(it) } }
    System.load(f.absolutePath)
}

class SistemaEscritorio : Sistema {
    lateinit var estudio: Estudio
    var ventana: Frame? = null
    private val datos = (if (windows) File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "AuroraLab")
        else File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: (System.getProperty("user.home") + "/.local/share"), "auroralab")).apply { mkdirs() }

    override fun leer(nombre: String): String? = runCatching { File(datos, nombre).takeIf { it.exists() }?.readText() }.getOrNull()
    override fun escribir(nombre: String, texto: String): Boolean = runCatching {
        val f = File(datos, nombre); f.parentFile.mkdirs()
        val t = File(f.parentFile, f.name + ".nuevo"); t.writeText(texto)
        java.nio.file.Files.move(t.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); true
    }.getOrDefault(false)
    override fun borrar(nombre: String) { File(datos, nombre).delete() }
    override fun listar(carpeta: String): List<String> = File(datos, carpeta).list()?.toList().orEmpty()

    private fun dialogo(titulo: String, modo: Int, nombre: String? = null): File? {
        val d = FileDialog(ventana, titulo, modo).apply { if (nombre != null) file = nombre; isVisible = true }
        return d.file?.let { File(d.directory, it) }
    }
    override fun entregar(nombre: String, compartir: Boolean, escribir: ((ByteArray, Int) -> Unit) -> Boolean) {
        EventQueue.invokeLater {
            var f = dialogo(tr("Guardar archivo"), FileDialog.SAVE, nombre) ?: return@invokeLater estudio.cancelarExportacion().also { thread { escribir { _, _ -> } } }
            if (f.extension.isEmpty()) f = File(f.path + "." + nombre.substringAfterLast('.'))
            aArchivo(f, escribir)
        }
    }
    fun aArchivo(f: File, escribir: ((ByteArray, Int) -> Unit) -> Boolean) = thread(name = "archivo") {
        val t = File(f.path + ".parte")
        val bien = runCatching { t.outputStream().buffered(1 shl 16).use { s -> escribir { b, n -> s.write(b, 0, n) } } }.getOrNull()
        val listo = bien == true && runCatching { java.nio.file.Files.move(t.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }.isSuccess
        if (!listo) t.delete()
        EventQueue.invokeLater { if (listo) estudio.decir("Archivo guardado") else if (bien != false) estudio.decir("No se pudo guardar el archivo") }
    }
    override fun importar() { EventQueue.invokeLater { dialogo(tr("Importar archivo"), FileDialog.LOAD)?.let(::abrir) } }
    fun abrir(f: File) { val b = runCatching { require(f.length() <= 8_000_000); f.readBytes() }.getOrNull(); if (b == null) estudio.decir("No se pudo leer ese archivo") else estudio.recibir(f.name, b) }

    override fun motorAparte(frecuencia: Int): MotorAparte = MotorNativo(Jni.crear(frecuencia))
    override val salidas = emptyList<String>()
    override val comparte = false
    override val idioma: String get() = Locale.getDefault().language
    override fun audio(api: Int) { if (!Jni.abrir(api)) estudio.decir("No se pudo abrir el audio") }
    override fun estadoAudio(): String = Jni.estado()
    override val version: String = System.getProperty("auroralab.version") ?: "desarrollo"
    private val instalador = Instalador(File(datos, "actualizar"))
    var salir: () -> Unit = {}
    override val paquete get() = instalador.paquete
    override fun consultar(listo: (String?) -> Unit) { thread(isDaemon = true, name = "version") { val t = Red.texto(Actualizacion.FUENTES); EventQueue.invokeLater { listo(t) } } }
    override fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit) {
        if (n.url.isEmpty()) { fin(""); runCatching { Desktop.getDesktop().browse(URI(Actualizacion.PAGINA)) }; return }
        thread(name = "descarga") {
            val f = File(instalador.carpeta, n.url.substringAfterLast('/'))
            val r = when (Red.descargar(n, f, sigue)) {
                null -> ""
                false -> "La descarga falló. Inténtalo otra vez"
                true -> if (runCatching { instalador.instalar(f) }.getOrDefault(false)) null else "No se instaló la actualización"
            }
            EventQueue.invokeLater { if (r != null) fin(r) else salir() }
        }
    }
}

/** Busca controladores cada dos segundos y abre los nuevos. */
private class EntradaMidiEscritorio(private val motor: MotorNativo, private val alCambiar: (List<String>, Boolean) -> Unit) {
    private val abiertos = LinkedHashMap<String, MidiDevice>()
    fun iniciar() = thread(isDaemon = true, name = "midi") {
        while (true) {
            runCatching { revisar() }
            Thread.sleep(2000)
        }
    }
    private fun revisar() {
        val hay = MidiSystem.getMidiDeviceInfo().mapNotNull { i -> runCatching { MidiSystem.getMidiDevice(i) }.getOrNull()?.takeIf { it.maxTransmitters != 0 && it !is javax.sound.midi.Sequencer && it !is javax.sound.midi.Synthesizer } }.associateBy { it.deviceInfo.toString() + "/" + it.deviceInfo.description }
        val fueron = abiertos.keys - hay.keys
        fueron.forEach { k -> abiertos.remove(k)?.let { d -> thread(isDaemon = true) { runCatching { d.close() } } } }
        val antes = abiertos.size
        for ((k, d) in hay) if (k !in abiertos) runCatching {
            d.open()
            d.transmitter.receiver = object : Receiver { override fun send(m: MidiMessage, t: Long) { motor.midi(m.message, 0, m.length) }; override fun close() {} }
            abiertos[k] = d
        }
        val nombres = abiertos.values.map { it.deviceInfo.name }
        if (fueron.isNotEmpty()) EventQueue.invokeLater { alCambiar(nombres, true) } else if (abiertos.size > antes) EventQueue.invokeLater { alCambiar(nombres, false) }
    }
}

/** Las dos filas de letras tocan como un piano: Z es el primer do y Q el de la octava siguiente. */
private val PIANO = listOf(Key.Z, Key.S, Key.X, Key.D, Key.C, Key.V, Key.G, Key.B, Key.H, Key.N, Key.J, Key.M).withIndex().associate { it.value to it.index } +
    listOf(Key.Q, Key.Two, Key.W, Key.Three, Key.E, Key.R, Key.Five, Key.T, Key.Six, Key.Y, Key.Seven, Key.U, Key.I).withIndex().associate { it.value to it.index + 12 }

fun main(args: Array<String>) {
    cargarMotor()
    val motor = MotorNativo(Jni.vivo()); val sistema = SistemaEscritorio(); val e = Estudio(motor, sistema); sistema.estudio = e
    sistema.audio(0)
    EntradaMidiEscritorio(motor) { n, seFue -> e.conexion(n, seFue) }.iniciar()
    if (args.firstOrNull() == "--prueba") return prueba(e, sistema, File(args[1]))
    e.buscarAlAbrir()
    if (args.firstOrNull() == "--prueba-actualizar") return pruebaActualizar(e, sistema, File(args[1]))
    args.firstOrNull()?.let { File(it) }?.takeIf { it.isFile }?.let(sistema::abrir)
    abrirVentana(e, sistema)
}

private fun abrirVentana(e: Estudio, sistema: SistemaEscritorio, alAbrir: ((Frame) -> Unit)? = null) = application {
    fun salir() { e.parar(); e.guardar(); Jni.cerrar(); exitApplication() }
    sistema.salir = { salir() }
    val icono = BitmapPainter(ImageIO.read(SistemaEscritorio::class.java.getResource("/icono.png")).toComposeImageBitmap())
    val sonando = HashMap<Key, Pair<Int, Int>>()
    Window(::salir, rememberWindowState(size = DpSize(1240.dp, 600.dp), position = WindowPosition(androidx.compose.ui.Alignment.Center)), title = "AuroraLab", icon = icono, onKeyEvent = { k ->
        val n = PIANO[k.key]
        when {
            k.type == KeyEventType.KeyUp && k.key in sonando -> { sonando.remove(k.key)?.let { (t, x) -> e.motor.notaOff(t, x) }; true }
            k.type != KeyEventType.KeyDown -> false
            k.isCtrlPressed && k.key == Key.Z -> { e.deshacer(); true }
            k.isCtrlPressed || k.isAltPressed -> false
            k.key == Key.Spacebar -> { e.tocar(); true }
            n != null -> { if (k.key !in sonando) { val x = if (e.pista.tipo == Tipo.PULSO) NOTAS_PULSO[n % 8] else e.pista.octava + n; sonando[k.key] = e.p.sel to x; e.motor.notaOn(e.p.sel, x, .85f) }; true }
            else -> false
        }
    }) {
        window.minimumSize = Dimension(860, 420)
        sistema.ventana = window
        androidx.compose.runtime.LaunchedEffect(Unit) { alAbrir?.invoke(window) }
        Box(Modifier.fillMaxSize()) { App(e) }
    }
}

/** Comprobación sin manos: abre, suena, exporta y deja una foto. La usa GitHub Actions. */
private fun prueba(e: Estudio, sistema: SistemaEscritorio, carpeta: File) {
    carpeta.mkdirs()
    val informe = StringBuilder(); var bien = true
    fun ver(que: String, si: Boolean, d: Any = "") { informe.append(if (si) "bien  " else "FALLA ").append(que).append(' ').append(d).append('\n'); File(carpeta, "informe.txt").writeText(informe.toString()); if (!si) bien = false }
    informe.append("${System.getProperty("os.name")} ${System.getProperty("os.version")}, idioma ${Idioma.codigo}\n")
    thread(isDaemon = true) { Thread.sleep(150_000); println("se pasó el tiempo\n$informe"); exitProcess(3) }
    abrirVentana(e, sistema) { v ->
        thread {
            runCatching {
                Thread.sleep(3000)
                ver("audio", e.audio.isNotEmpty() || Jni.estado().isNotEmpty(), Jni.estado())
                if (System.getenv("AURORALAB_MIDI") != null) {
                    var toco = false; var k = 0
                    while (!toco && k++ < 600) { Thread.sleep(50); toco = e.teclas.isNotEmpty() }
                    ver("controlador MIDI", e.controladores.isNotEmpty(), e.controladores); ver("suenan sus teclas", toco)
                }
                EventQueue.invokeAndWait { e.modoCancion(true); e.vista = Vista.CANCION; e.partir = 6; e.tocar() }
                var pico = 0f; repeat(40) { Thread.sleep(75); pico = maxOf(pico, e.motor.nivel()) }
                ver("suena", pico > .05f, pico); ver("avanza", e.posicion > 97, e.posicion)
                runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "ventana.png")) }.onFailure { informe.append("sin foto: $it\n") }
                val w = File(carpeta, "cancion.wav"); val p = e.p.paraArchivo(false)
                val m = sistema.motorAparte(48000); val t = System.nanoTime()
                w.outputStream().buffered().use { s -> Sonido.wav(m, p, null, 48000, { b, n -> s.write(b, 0, n) }) { true } }; m.cerrar()
                val s = p.compases * 240.0 / p.tempo + 3
                ver("exporta", kotlin.math.abs(w.length() - 44 - s * 48000 * 4) < 9000, "${w.length()} bytes, ${"%.0f".format(s / ((System.nanoTime() - t) / 1e9))} veces más rápido que en vivo")
                EventQueue.invokeAndWait { e.parar() }
            }.onFailure { ver("sin errores", false, it.stackTraceToString()) }
            File(carpeta, "informe.txt").writeText(informe.toString()); println(informe); System.out.flush()
            Runtime.getRuntime().halt(if (bien) 0 else 1)
        }
    }
}

/** Usa el botón de actualizar de verdad, sin manos, y deja un informe. La usa GitHub Actions. */
private fun pruebaActualizar(e: Estudio, sistema: SistemaEscritorio, carpeta: File) {
    carpeta.mkdirs(); val informe = File(carpeta, "actualizar.txt")
    fun ver(t: String) { informe.appendText(t + "\n"); println(t) }
    thread(isDaemon = true) { Thread.sleep(300_000); ver("FALLA se pasó el tiempo"); Runtime.getRuntime().halt(3) }
    abrirVentana(e, sistema) { v ->
        thread(isDaemon = true) {
            fun esperar() = repeat(120) { if (e.consulta == Estudio.Consulta.NINGUNA || e.consulta == Estudio.Consulta.BUSCANDO) Thread.sleep(500) }
            esperar()
            // Si la red de la máquina de pruebas no responde, se anota la causa y se vuelve a buscar.
            for (k in 1..3) if (e.consulta == Estudio.Consulta.SIN_RESPUESTA) { ver("sin respuesta: ${Red.causa}"); Thread.sleep(15_000); EventQueue.invokeAndWait { e.buscarVersion() }; esperar() }
            ver("${e.version} ${sistema.paquete}: ${e.consulta}, ${e.nueva?.version} ${e.nueva?.url} ${Red.causa}")
            EventQueue.invokeAndWait { e.vista = Vista.ACTUALIZAR }
            Thread.sleep(1500)
            runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "actualizar-${sistema.paquete}.png")) }
            if (e.nueva == null) { ver("FALLA no encontró una versión nueva"); Runtime.getRuntime().halt(1) }
            EventQueue.invokeAndWait { e.actualizar() }
            var visto = 0f
            while (true) { Thread.sleep(200); e.descarga?.let { visto = it }; if (e.descarga == null) { ver("FALLA ${e.falla}, avance $visto"); Runtime.getRuntime().halt(1) } else if (visto >= 1f) { ver("descargada"); break } }
        }
    }
}
