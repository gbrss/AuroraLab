package cl.kadmiel.auroralab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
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
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.awt.event.KeyEvent
import java.io.File
import java.net.URI
import java.util.Locale
import javax.imageio.ImageIO
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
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

/** Skia ya entrega la foto derecha, según lo que anotó la cámara. */
internal fun achicarFoto(b: ByteArray, lado: Int): ByteArray? = runCatching {
    val x = org.jetbrains.skia.Image.makeFromEncoded(b); if (x.width.toLong() * x.height > 120_000_000L) return null
    val k = minOf(1f, lado / maxOf(x.width, x.height).toFloat()); val w = (x.width * k).toInt().coerceAtLeast(1); val h = (x.height * k).toInt().coerceAtLeast(1)
    val s = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h); s.canvas.clear(-0x1000000)
    s.canvas.drawImageRect(x, org.jetbrains.skia.Rect.makeWH(x.width.toFloat(), x.height.toFloat()), org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()), org.jetbrains.skia.SamplingMode.MITCHELL, null, true)
    s.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 86)!!.bytes
}.getOrNull()

class SistemaEscritorio : SistemaJvm {
    lateinit var estudio: Estudio
    var ventana: Frame? = null
    private val datos = (if (windows) File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "AuroraLab")
        else File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: (System.getProperty("user.home") + "/.local/share"), "auroralab")).apply { mkdirs() }

    override val carpeta get() = datos
    override fun enInterfaz(f: () -> Unit) = EventQueue.invokeLater(f)
    override fun traducir(b: ByteArray): ByteArray? = null
    override fun achicar(b: ByteArray, lado: Int): ByteArray? = achicarFoto(b, lado)

    private fun dialogo(titulo: String, modo: Int, nombre: String? = null): List<File> = FileDialog(ventana, titulo, modo).apply { isMultipleMode = modo == FileDialog.LOAD; if (nombre != null) file = nombre; isVisible = true }.files.toList()
    /** En la prueba sin manos, dónde quedan los archivos en vez de preguntar. */
    var paraPrueba: File? = null
    override fun entregar(nombre: String, compartir: Boolean, escribir: ((ByteArray, Int) -> Unit) -> Boolean) {
        paraPrueba?.let { aArchivo(File(it, nombre), escribir); return }
        EventQueue.invokeLater {
            var f = dialogo(tr("Guardar archivo"), FileDialog.SAVE, nombre).firstOrNull() ?: return@invokeLater estudio.cancelarExportacion().also { thread { escribir { _, _ -> } } }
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
    override fun importar() { EventQueue.invokeLater { dialogo(tr("Importar archivo"), FileDialog.LOAD).takeIf { it.isNotEmpty() }?.let(::abrir) } }
    fun abrir(f: List<File>) {
        val l = ArrayList<Archivo>()
        enFondo({
            var total = 0L; fun sumar(x: File, nombre: String) = runCatching { require(x.length() + total <= tope); l += Archivo(nombre, x.readBytes()); total += x.length() }.isSuccess
            f.take(1024).forEach { sumar(it, it.name) }
            // Un SFZ solo nombra sus sonidos: se buscan en su carpeta.
            if (f.size == 1 && l.size == 1 && f[0].extension.equals("sfz", true)) Sfz.leer(l[0].bytes.decodeToString()) { r -> if (sumar(File(f[0].parentFile, r), r)) l.last().bytes.decodeToString() else null }.archivos.take(1024).forEach { r -> sumar(File(f[0].parentFile, r), r) }
        }) { if (l.isEmpty()) estudio.decir("No se pudo leer ese archivo") else estudio.recibir(l) }
    }

    // Micrófono
    @Volatile private var grabando = false
    override fun dejarDeGrabar() { grabando = false }
    override fun grabar(nivel: (Float, Float) -> Unit, fin: (ByteArray?) -> Unit) {
        grabando = true
        thread(name = "microfono", isDaemon = true) {
            var b: ByteArray? = null
            for (fs in listOf(48000, 44100)) {
                val toma = Toma(fs) { v, s -> EventQueue.invokeLater { nivel(v, s) } }
                val bien = runCatching {
                    val x = AudioSystem.getTargetDataLine(AudioFormat(fs.toFloat(), 16, 1, true, false)); x.open(x.format, fs / 2); x.start()
                    try { val t = ByteArray(4096); while (grabando && !toma.lleno) { val n = x.read(t, 0, t.size); if (n <= 0) break; toma.sumar(t, n) } } finally { x.stop(); x.close() }
                }.isSuccess
                b = toma.terminar(); if (bien || b != null) break
            }
            grabando = false; EventQueue.invokeLater { fin(b) }
        }
    }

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

/** Archivos arrastrados hasta la ventana. */
private class Soltar(private val sistema: SistemaEscritorio) : DropTarget() {
    override fun drop(d: DropTargetDropEvent) {
        d.acceptDrop(DnDConstants.ACTION_COPY)
        val l = runCatching { (d.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>().filter { it.isFile } }.getOrNull().orEmpty()
        d.dropComplete(l.isNotEmpty()); if (l.isNotEmpty()) sistema.abrir(l)
    }
}

/** Java no dice el lugar de la tecla, solo su letra: aquí se vuelve al lugar según el idioma del teclado. */
private fun lugar(k: KeyEvent, idioma: String): Char? {
    val suya = (k.extendedKeyCode - 0x1000000).takeIf { it in 1..0xffff }?.toChar()?.lowercaseChar()
    if (idioma == "fr") when (k.keyCode) {
        KeyEvent.VK_A -> return 'q'; KeyEvent.VK_Q -> return 'a'; KeyEvent.VK_Z -> return 'w'; KeyEvent.VK_W -> return 'z'; KeyEvent.VK_M -> return ';'
        KeyEvent.VK_AMPERSAND -> return '1'; KeyEvent.VK_QUOTEDBL -> return '3'; KeyEvent.VK_QUOTE -> return '4'; KeyEvent.VK_LEFT_PARENTHESIS -> return '5'; KeyEvent.VK_MINUS -> return '6'; KeyEvent.VK_UNDERSCORE -> return '8'
        else -> when (suya) { 'é' -> return '2'; 'è' -> return '7'; 'ç' -> return '9'; 'à' -> return '0'; else -> {} }
    }
    if (idioma == "de") when (k.keyCode) { KeyEvent.VK_Y -> return 'z'; KeyEvent.VK_Z -> return 'y' }
    return when (k.keyCode) {
        in KeyEvent.VK_A..KeyEvent.VK_Z -> 'a' + (k.keyCode - KeyEvent.VK_A)
        in KeyEvent.VK_0..KeyEvent.VK_9 -> '0' + (k.keyCode - KeyEvent.VK_0)
        KeyEvent.VK_SEMICOLON -> ';'
        KeyEvent.VK_QUOTE, KeyEvent.VK_DEAD_ACUTE, KeyEvent.VK_DEAD_TILDE, KeyEvent.VK_BRACELEFT -> '\''
        KeyEvent.VK_SHIFT -> Teclas.PEDAL
        KeyEvent.VK_SPACE -> ' '
        else -> when (suya) { 'ñ', 'ö', 'ç', 'ж' -> ';'; 'ä', 'ù', 'э' -> '\''; else -> null }
    }
}

fun main(args: Array<String>) {
    cargarMotor()
    val motor = MotorNativo(Jni.vivo()); val sistema = SistemaEscritorio(); val e = Estudio(motor, sistema); sistema.estudio = e
    sistema.audio(0)
    EntradaMidiEscritorio(motor) { n, seFue -> e.conexion(n, seFue) }.iniciar()
    if (args.firstOrNull() == "--prueba") return prueba(e, sistema, File(args[1]))
    e.buscarAlAbrir()
    if (args.firstOrNull() == "--prueba-actualizar") return pruebaActualizar(e, sistema, File(args[1]))
    if (e.primeraVez) e.verGuia()
    args.map(::File).filter { it.isFile }.takeIf { it.isNotEmpty() }?.let(sistema::abrir)
    abrirVentana(e, sistema)
}

private fun abrirVentana(e: Estudio, sistema: SistemaEscritorio, alAbrir: ((Frame) -> Unit)? = null) = application {
    fun salir() { e.parar(); e.guardar(); Jni.cerrar(); exitApplication() }
    sistema.salir = { salir() }
    val icono = BitmapPainter(ImageIO.read(SistemaEscritorio::class.java.getResource("/icono.png")).toComposeImageBitmap())
    val t = e.teclado; runCatching { t.idioma = java.awt.im.InputContext.getInstance().locale.language }
    Window(::salir, rememberWindowState(size = DpSize(1240.dp, 600.dp), position = WindowPosition(androidx.compose.ui.Alignment.Center)), title = "AuroraLab", icon = icono, onKeyEvent = { k ->
        val c = k.awtEventOrNull?.let { lugar(it, t.idioma) }
        when {
            k.type == KeyEventType.KeyDown && k.isCtrlPressed && k.key == Key.Z && t.campos.isEmpty() -> { e.deshacer(); true }
            k.type == KeyEventType.KeyDown && k.isCtrlPressed && k.key == Key.Y && t.campos.isEmpty() -> { e.rehacer(); true }
            c == null -> false
            k.type == KeyEventType.KeyUp -> t.sube(c)
            k.type != KeyEventType.KeyDown || k.isCtrlPressed || k.isAltPressed || k.isMetaPressed -> false
            else -> t.baja(c)
        }
    }) {
        window.minimumSize = Dimension(860, 420)
        sistema.ventana = window
        androidx.compose.runtime.LaunchedEffect(window) { runCatching { window.contentPane.dropTarget = Soltar(sistema) } }
        androidx.compose.runtime.LaunchedEffect(window) {
            window.addWindowFocusListener(object : java.awt.event.WindowAdapter() {
                override fun windowGainedFocus(x: java.awt.event.WindowEvent) { runCatching { t.idioma = window.inputContext.locale.language } }
                override fun windowLostFocus(x: java.awt.event.WindowEvent) = t.soltarTodo()
            })
        }
        androidx.compose.runtime.LaunchedEffect(Unit) { alAbrir?.invoke(window) }
        Box(Modifier.fillMaxSize()) { App(e) }
    }
}

/** Quién recibe las teclas, por si no llegan. */
private fun foco(v: Frame) = "ventana con foco: ${v.isFocused}, lo tiene ${java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner?.javaClass?.name}"

/** Comprobación sin manos: abre, suena, exporta y deja una foto. La usa GitHub Actions. */
private fun prueba(e: Estudio, sistema: SistemaEscritorio, carpeta: File) {
    carpeta.mkdirs()
    val informe = StringBuilder(); var bien = true
    fun ver(que: String, si: Boolean, d: Any = "") { informe.append(if (si) "bien  " else "FALLA ").append(que).append(' ').append(d).append('\n'); File(carpeta, "informe.txt").writeText(informe.toString()); if (!si) bien = false }
    informe.append("${System.getProperty("os.name")} ${System.getProperty("os.version")}, idioma ${Idioma.codigo}\n")
    thread(isDaemon = true) { Thread.sleep(240_000); println("se pasó el tiempo\n$informe"); exitProcess(3) }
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
                // El teclado del computador, con las teclas de verdad del sistema.
                EventQueue.invokeAndWait { e.elegirPista(e.p.pistas.first { it.tipo == Tipo.PRISMA }.id); v.toFront() }; Thread.sleep(1200)
                var llegan = 0; var suben = 0; java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ x -> if (x.id == KeyEvent.KEY_PRESSED) llegan++; if (x.id == KeyEvent.KEY_RELEASED) suben++ }, java.awt.AWTEvent.KEY_EVENT_MASK)
                val r = java.awt.Robot(); val base = e.pista.octava; val acorde = listOf(KeyEvent.VK_A, KeyEvent.VK_D, KeyEvent.VK_G)
                fun suenan() = e.teclas.map { it - base }.sorted()
                acorde.forEach(r::keyPress); Thread.sleep(1500); ver("el teclado toca un acorde", suenan() == listOf(0, 4, 7), "${suenan()} ${foco(v)}, llegaron $llegan"); ver("mantenerlas no las repite", suben == 0, suben)
                runCatching { ImageIO.write(r.createScreenCapture(v.bounds), "png", File(carpeta, "teclado.png")) }
                r.keyPress(KeyEvent.VK_SHIFT); Thread.sleep(300); acorde.forEach(r::keyRelease); Thread.sleep(500); ver("Shift sostiene", suenan() == listOf(0, 4, 7), suenan())
                r.keyRelease(KeyEvent.VK_SHIFT); Thread.sleep(500); ver("al soltar calla", suenan().isEmpty(), suenan())
                r.keyPress(KeyEvent.VK_X); Thread.sleep(200); r.keyRelease(KeyEvent.VK_X); Thread.sleep(400); ver("X sube la octava", e.pista.octava == base + 12, e.pista.octava)
                r.keyPress(KeyEvent.VK_Z); Thread.sleep(200); r.keyRelease(KeyEvent.VK_Z); Thread.sleep(400); ver("Z la baja", e.pista.octava == base, e.pista.octava)
                EventQueue.invokeAndWait { e.modoCancion(true); e.vista = Vista.CANCION; e.partir = 6; e.tocar() }
                var pico = 0f; repeat(40) { Thread.sleep(75); pico = maxOf(pico, e.motor.nivel()) }
                ver("suena", pico > .05f, pico); ver("avanza", e.posicion > 97, e.posicion)
                runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "ventana.png")) }.onFailure { informe.append("sin foto: $it\n") }
                val w = File(carpeta, "cancion.wav"); val p = e.p.paraArchivo(false)
                val m = sistema.motorAparte(48000); val t = System.nanoTime()
                w.outputStream().buffered().use { s -> Sonido.wav(m, p, null, 48000, { t, g -> e.muestras.mandar(m, t, g) }, { b, n -> s.write(b, 0, n) }) { true } }; m.cerrar()
                val s = p.compases * 240.0 / p.tempo + 3
                ver("exporta", kotlin.math.abs(w.length() - 44 - s * 48000 * 4) < 9000, "${w.length()} bytes, ${"%.0f".format(s / ((System.nanoTime() - t) / 1e9))} veces más rápido que en vivo")
                EventQueue.invokeAndWait { e.parar() }
                fun esperar(si: () -> Boolean): Boolean { repeat(600) { if (si()) return true; Thread.sleep(50) }; return false }
                // En OGG, y cada máquina por su lado, como lo haría el botón Guardar.
                sistema.paraPrueba = carpeta; val antes = e.p
                fun guardar(nombre: String): File { val f = File(carpeta, Archivos.nombreDe(e.p.nombre, nombre)); f.delete(); EventQueue.invokeAndWait { e.entregar(false) }; esperar { f.isFile && e.avance == null }; return f }
                val cuadros = 48000 * (2 * 240.0 / e.p.tempo + 3)
                fun revisar(b: ByteArray) = sistema.audios.abrir(b, Int.MAX_VALUE)?.let { a -> (a.cuadros to sistema.audios.pico(a, 0, 0)).also { sistema.audios.soltar(a) } }
                EventQueue.invokeAndWait { e.ponerZona(8, 10); e.queExportar = 1; e.formato = 3 }
                val ogg = revisar(guardar("ogg").readBytes()); ver("exporta en OGG", ogg != null && kotlin.math.abs(ogg.first - cuadros) < 3000 && ogg.second > .1f, "$ogg de $cuadros")
                EventQueue.invokeAndWait { e.porMaquina = true }
                val partes = sistema.desempaquetar(guardar("zip").readBytes()).orEmpty(); val suenanTodas = partes.map { it.nombre to revisar(it.bytes) }
                ver("exporta por máquina", suenanTodas.size == 4 && suenanTodas.all { (n, a) -> n.endsWith(".ogg") && a != null && kotlin.math.abs(a.first - cuadros) < 3000 && a.second > .01f }, suenanTodas)
                sistema.paraPrueba = null; EventQueue.invokeAndWait { e.porMaquina = false; e.formato = 0; e.queExportar = 0; e.poner(antes) }
                // Una skin con una foto grande.
                val foto = java.io.ByteArrayOutputStream().also { o -> ImageIO.write(java.awt.image.BufferedImage(3200, 1800, java.awt.image.BufferedImage.TYPE_INT_RGB).also { b -> b.createGraphics().run { paint = java.awt.GradientPaint(0f, 0f, java.awt.Color(20, 30, 90), 3200f, 1800f, java.awt.Color(240, 130, 90)); fillRect(0, 0, 3200, 1800); dispose() } }, "png", o) }.toByteArray()
                EventQueue.invokeAndWait { e.recibir("foto.png", foto) }
                ver("pone una foto en la skin", esperar { e.skins.foto != null && e.skins.colores != null } && ImageIO.read(e.skins.foto!!.inputStream()).let { it.width == 1600 && it.height == 900 }, "${foto.size} a ${e.skins.foto?.size} bytes")
                EventQueue.invokeAndWait { e.skins.coloresDeLaFoto() }; Thread.sleep(700); runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "skin.png")) }
                EventQueue.invokeAndWait { e.skins.guardar("De prueba") }; ver("la guarda y la reconoce", Estudio(sistema.motorAparte(48000), sistema).skins.let { it.actual.nombre == "De prueba" && it.foto != null }, e.skins.actual.nombre)
                EventQueue.invokeAndWait { e.skins.borrar(e.skins.actual); e.vista = Vista.CANCION }
                // Un compás de 3/4 en el motor de verdad: la canción dura tres cuartos.
                EventQueue.invokeAndWait { e.ponerPulsos(3); e.partir = 13; e.modoCancion(true); e.tocar() }; Thread.sleep(400); val en = e.posicion
                ver("toca en 3/4", en in 156.0..168.0 && esperar { !e.sonando }, en); EventQueue.invokeAndWait { e.ponerPulsos(4) }
                fun tocar(n: Int): Float { val t = e.p.sel; e.motor.notaOn(t, n, .9f); var p = 0f; repeat(25) { Thread.sleep(25); p = maxOf(p, e.motor.nivel()) }; e.motor.notaOff(t, n); Thread.sleep(1200); return p }
                fun enCinta() = e.muestras.cargando.isEmpty() && !e.muestras.pensando && e.pista.tipo == Tipo.CINTA && e.muestras.deTecla()?.let { e.muestras.entera(it.audio) } != null
                EventQueue.invokeAndWait { e.agregar(Tipo.CINTA) }
                ver("carga un instrumento grabado", esperar(::enCinta), e.muestras.todas.size); val piano = tocar(60); ver("suena el piano", piano > .02f, piano)
                val la = File(carpeta, "propio.wav").apply { writeBytes(wav(ByteArray(96_000 * 2) { i -> val v = (9000 * kotlin.math.sin(2 * kotlin.math.PI * 220 * (i / 2) / 48000)).toInt(); (if (i % 2 == 0) v else v shr 8).toByte() }, 1, 48000)) }
                EventQueue.invokeAndWait { sistema.abrir(listOf(la)) }
                ver("recibe un sonido y reconoce su nota", esperar { enCinta() && e.pista.grabaciones?.zonas?.singleOrNull()?.raiz == 57 }, "${e.mensaje} ${e.pista.grabaciones?.zonas}"); val propio = tocar(57); ver("suena el propio", propio > .02f, propio)
                EventQueue.invokeAndWait { e.muestras.editar(true) }; Thread.sleep(1200)
                runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "cinta.png")) }
                EventQueue.invokeAndWait { e.agregar(Tipo.VERBO); e.ponerLetra("Qué lindo es cantar") }
                ver("separa la letra en sílabas", e.silabas(e.letra).size == 6, e.silabas(e.letra)); val voz = tocar(60); ver("canta la letra", voz > .02f, voz)
                EventQueue.invokeAndWait { e.agregar(Tipo.TRAMA) }; val modulos = tocar(60); ver("suena Trama", modulos > .02f, modulos)
                EventQueue.invokeAndWait { e.cargar(Fabrica.preset(Tipo.TRAMA, "Cascada")) }; val arpegio = tocar(60); ver("suena un arpegio", arpegio > .02f, arpegio); EventQueue.invokeAndWait { e.cargar(Montajes.todos[0]) }; Thread.sleep(2500)  // que se apague la cola del arpegio
                EventQueue.invokeAndWait { e.unir(BORDE, 0, -1) }; val suelta = tocar(60); ver("sin el cable de salida calla", suelta < .002f, suelta); EventQueue.invokeAndWait { e.deshacer(); e.editandoTrama = true }; Thread.sleep(800)
                runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "trama.png")) }; EventQueue.invokeAndWait { e.quitarPista(); e.elegirPista(e.p.pistas.last { it.tipo == Tipo.VERBO }.id) }
                // Desde "Tus grabaciones" va a Verbo; desde fuera iría a una máquina nueva.
                EventQueue.invokeAndWait { e.vista = Vista.GRABACIONES; sistema.abrir(listOf(la)) }
                ver("canta con una grabación", esperar { e.muestras.cargando.isEmpty() && !e.muestras.pensando && e.pista.tipo == Tipo.VERBO && e.pista.grabaciones?.zonas?.size == 1 && e.pista.valores[Vb.FUENTE] == .5f }, "${e.mensaje} ${e.pista.grabaciones?.zonas}"); val suya = tocar(60); ver("suena la voz grabada", suya > .02f, suya); Thread.sleep(300)
                runCatching { ImageIO.write(java.awt.Robot().createScreenCapture(v.bounds), "png", File(carpeta, "verbo.png")) }
                File("herramientas/prueba.mid").takeIf { it.isFile }?.let { mid ->
                    EventQueue.invokeAndWait { sistema.abrir(listOf(mid)) }; ver("importa la canción", esperar { e.p.compases == 24 && e.muestras.cargando.isEmpty() }, e.p.pistas.map { it.nombre })
                    val q = e.p.paraArchivo(false); val x = sistema.motorAparte(48000); var suma = 0.0; var n = 0L
                    Sonido.wav(x, q, null, 48000, { t, g -> e.muestras.mandar(x, t, g) }, { b, k -> for (i in 0 until k - 1 step 2) { val y = ((b[i].toInt() and 255) or (b[i + 1].toInt() shl 8)) / 32768.0; suma += y * y; n++ } }) { true }; x.cerrar()
                    val r = kotlin.math.sqrt(suma / n); ver("se exporta con sus instrumentos", r > .02 && r < .4, r)
                }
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
