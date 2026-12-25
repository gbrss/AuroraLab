package cl.kadmiel.auroralab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import kotlin.concurrent.thread

class MainActivity : ComponentActivity(), SistemaJvm {
    private lateinit var estudio: Estudio
    private lateinit var midi: EntradaMidi
    private var porGuardar: File? = null

    private val crear = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val f = porGuardar
        porGuardar = null
        if (uri != null && f != null) thread {
            val bien = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { s -> f.inputStream().use { it.copyTo(s) } } }.isSuccess
            runOnUiThread { estudio.decir(if (bien) "Archivo guardado" else "No se pudo guardar el archivo") }
        }
    }
    private val abrir = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) leer(l) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        System.loadLibrary("auroralab")
        val motor = MotorNativo(Jni.vivo())
        estudio = Estudio(motor, this)
        midi = EntradaMidi(this, motor) { nombres, seFue -> estudio.conexion(nombres, seFue) }
        midi.iniciar()
        setContent {
            BackHandler(estudio.editando || estudio.muestras.editando || estudio.vista != Vista.MAQUINA) {
                when (estudio.vista) { Vista.MAQUINA -> if (estudio.muestras.editando) estudio.muestras.editar(false) else estudio.editar(false); Vista.ABRIR, Vista.EXPORTAR, Vista.ACTUALIZAR -> estudio.vista = Vista.MENU; else -> estudio.vista = Vista.MAQUINA }
            }
            App(estudio)
        }
        if (savedInstanceState == null) {
            abrirDesde(intent)
            estudio.buscarAlAbrir()
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); abrirDesde(intent) }

    /** Un MIDI, una canción o un sonido que llega desde otra app, como el explorador, la grabadora o un chat. */
    private fun abrirDesde(i: Intent?) {
        val l = when (i?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }.filter { it.scheme == "content" }
        if (l.isNotEmpty()) leer(l)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStart() { super.onStart(); audio(estudio.api) }
    override fun onStop() {
        super.onStop()
        dejarDeGrabar()
        estudio.parar()
        estudio.guardar()
        estudio.callar()
        Jni.cerrar()
    }
    override fun onDestroy() { midi.terminar(); super.onDestroy() }

    // Sistema
    override val carpeta: File get() = filesDir
    override fun enInterfaz(f: () -> Unit) = runOnUiThread(f)
    override fun traducir(b: ByteArray): ByteArray? = Traductor.wav(b)
    override fun entregar(nombre: String, compartir: Boolean, escribir: ((ByteArray, Int) -> Unit) -> Boolean) {
        thread(name = "archivo", priority = Thread.NORM_PRIORITY - 1) {
            val f = File(File(cacheDir, "compartir").apply { mkdirs() }, nombre)
            val bien = runCatching { f.outputStream().buffered(1 shl 16).use { s -> escribir { b, n -> s.write(b, 0, n) } } }.getOrNull()
            runOnUiThread {
                if (bien == null) estudio.decir("No se pudo guardar el archivo")
                else if (bien && compartir) enviar(f)
                else if (bien) { porGuardar = f; runCatching { crear.launch(nombre) }.onFailure { estudio.decir("No hay dónde guardar archivos") } }
            }
        }
    }
    private fun enviar(f: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.archivos", f)
            val tipo = when (f.extension) { "wav" -> "audio/wav"; "mid" -> "audio/midi"; else -> "application/octet-stream" }
            val i = Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, f.name))
        }.onFailure { estudio.decir("No se pudo compartir") }
    }
    override fun motorAparte(frecuencia: Int): MotorAparte = MotorNativo(Jni.crear(frecuencia))
    override val salidas = listOf("Auto", "AAudio", "OpenSL")
    override val comparte = true
    override val idioma: String get() = resources.configuration.locales[0].language
    override fun importar() { runCatching { abrir.launch(arrayOf("*/*")) }.onFailure { estudio.decir("No se pudo abrir el selector") } }
    override fun audio(api: Int) { if (!Jni.abrir(api)) estudio.decir("No se pudo abrir el audio") }
    override fun estadoAudio(): String = Jni.estado()
    override val version: String get() = BuildConfig.VERSION_NAME

    // Actualizar
    override val paquete = "android"
    private val apk get() = File(File(cacheDir, "compartir"), "AuroraLab.apk")
    /** Android puede cerrar la app al dar este permiso: al volver, se sigue con el archivo ya descargado. */
    private val permitir = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls()) instalar() else estudio.decir("Falta tu permiso para instalar")
    }
    override fun consultar(listo: (String?) -> Unit) { thread(name = "version") { val t = Red.texto(Actualizacion.FUENTES); runOnUiThread { listo(t) } } }
    override fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit) {
        if (n.url.isEmpty()) { fin(""); runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Actualizacion.PAGINA))) }; return }
        thread(name = "descarga") {
            val bien = Red.descargar(n, apk, sigue)
            runOnUiThread {
                fin(if (bien == false) "La descarga falló. Inténtalo otra vez" else "")
                if (bien == true) {
                    if (packageManager.canRequestPackageInstalls()) instalar()
                    else runCatching { permitir.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }.onFailure { estudio.decir("Falta tu permiso para instalar") }
                }
            }
        }
    }
    private fun instalar() {
        estudio.guardar()
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.archivos", apk)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { estudio.decir("No se instaló la actualización") }
    }

    // Micrófono
    @Volatile private var grabando = false
    private var alPermitir: ((Boolean) -> Unit)? = null
    private val microfono = registerForActivityResult(ActivityResultContracts.RequestPermission()) { si -> alPermitir?.invoke(si); alPermitir = null }
    override fun dejarDeGrabar() { grabando = false }
    override fun grabar(nivel: (Float, Float) -> Unit, fin: (ByteArray?) -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            alPermitir = { si -> if (si) grabar(nivel, fin) else fin(null) }
            return microfono.launch(Manifest.permission.RECORD_AUDIO)
        }
        grabando = true
        thread(name = "microfono") {
            val r = runCatching { abrirMicrofono() }.getOrNull(); val toma = Toma(48000) { v, s -> runOnUiThread { nivel(v, s) } }
            if (r != null) runCatching {
                r.startRecording(); val b = ByteArray(4096)
                while (grabando && !toma.lleno) { val n = r.read(b, 0, b.size); if (n <= 0) break; toma.sumar(b, n) }
                r.stop()
            }
            r?.release(); grabando = false
            val b = if (r == null) null else toma.terminar(); runOnUiThread { fin(b) }
        }
    }
    /** Primero, sin los filtros que Android le pone a una llamada: ensucian la música. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun abrirMicrofono(): AudioRecord? {
        val crudo = getSystemService(AudioManager::class.java).getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val n = AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096) * 4
        for (f in listOfNotNull(if (crudo) MediaRecorder.AudioSource.UNPROCESSED else null, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
            val r = runCatching { AudioRecord(f, 48000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, n) }.getOrNull() ?: continue
            if (r.state == AudioRecord.STATE_INITIALIZED) return r
            r.release()
        }
        return null
    }

    private fun leer(uris: List<Uri>) {
        val l = ArrayList<Archivo>()
        enFondo({ var total = 0L; for (u in uris.take(512)) runCatching { leer(u, tope - total) }.getOrNull()?.let { l += it; total += it.bytes.size } }) {
            if (l.isEmpty()) estudio.decir("No se pudo leer ese archivo") else estudio.recibir(l)
        }
    }
    private fun leer(uri: Uri, tope: Long): Archivo {
        var nombre: String? = null; var peso = 0L
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { nombre = c.getString(0); if (!c.isNull(1)) peso = c.getLong(1) } }
        }
        require(peso <= tope)
        // Con el peso conocido se lee directo en su lugar: un audio largo no cabría dos veces en la memoria.
        var b = ByteArray(if (peso > 0) peso.toInt() else 1 shl 16); var n = 0
        contentResolver.openInputStream(uri)!!.use { e ->
            while (true) {
                if (n == b.size) { val x = e.read(); if (x < 0) break; require(n < tope); b = b.copyOf((n * 2L).coerceIn(1L shl 16, tope).toInt()); b[n++] = x.toByte() }
                val k = e.read(b, n, b.size - n); if (k < 0) break; n += k
            }
        }
        return Archivo(nombre ?: uri.lastPathSegment?.substringAfterLast('/') ?: tr("Importada"), if (n == b.size) b else b.copyOf(n))
    }
}
