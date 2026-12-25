package cl.kadmiel.auroralab

import android.content.Intent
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
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread

class MainActivity : ComponentActivity(), Sistema {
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
    private val abrir = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) leer(uri) }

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
            BackHandler(estudio.editando || estudio.vista != Vista.MAQUINA) {
                when (estudio.vista) { Vista.MAQUINA -> estudio.editar(false); Vista.ABRIR, Vista.EXPORTAR, Vista.ACTUALIZAR -> estudio.vista = Vista.MENU; else -> estudio.vista = Vista.MAQUINA }
            }
            App(estudio)
        }
        if (savedInstanceState == null) {
            abrirDesde(intent)
            estudio.buscarAlAbrir()
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); abrirDesde(intent) }

    /** Un MIDI o una canción abiertos desde otra app, como el explorador o un chat. */
    private fun abrirDesde(i: Intent?) {
        val uri = when (i?.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null && uri.scheme == "content") leer(uri)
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
        estudio.parar()
        estudio.guardar()
        estudio.callar()
        Jni.cerrar()
    }
    override fun onDestroy() { midi.terminar(); super.onDestroy() }

    // Sistema
    override fun leer(nombre: String): String? = runCatching { File(filesDir, nombre).takeIf { it.exists() }?.readText() }.getOrNull()
    override fun escribir(nombre: String, texto: String): Boolean = runCatching {
        // Se escribe aparte y se reemplaza, para no perder nada si algo se corta.
        val f = File(filesDir, nombre); f.parentFile?.mkdirs()
        val t = File(f.parentFile, f.name + ".nuevo"); t.writeText(texto); t.renameTo(f)
    }.getOrDefault(false)
    override fun borrar(nombre: String) { File(filesDir, nombre).delete() }
    override fun listar(carpeta: String): List<String> = File(filesDir, carpeta).list()?.toList().orEmpty()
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

    private fun leer(uri: Uri) {
        val datos = runCatching {
            contentResolver.openInputStream(uri)!!.use { e ->
                val s = ByteArrayOutputStream(); val b = ByteArray(65536)
                while (true) { val k = e.read(b); if (k < 0) break; s.write(b, 0, k); require(s.size() <= 8_000_000) }
                s.toByteArray()
            }
        }.getOrNull() ?: return estudio.decir("No se pudo leer ese archivo")
        val nombre = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: tr("Importada")
        estudio.recibir(nombre, datos)
    }
}
