package cl.kadmiel.auroralab

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File

class MainActivity : ComponentActivity(), Sistema {
    private lateinit var estudio: Estudio
    private lateinit var midi: EntradaMidi
    private var porGuardar: String? = null
    private var alImportar: ((String, String) -> Unit)? = null

    private val crear = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val texto = porGuardar
        porGuardar = null
        if (uri != null && texto != null) {
            val bien = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(texto.encodeToByteArray()) } }.isSuccess
            estudio.decir(if (bien) "Preset exportado" else "No se pudo guardar el archivo")
        }
    }
    private val abrir = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) leer(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        estudio = Estudio(Nativo, this)
        midi = EntradaMidi(this) { nombres, seFue -> estudio.conexion(nombres, seFue) }
        midi.iniciar()
        setContent {
            BackHandler(estudio.editando || estudio.vista != Vista.ACIDA) { if (estudio.vista != Vista.ACIDA) estudio.vista = Vista.ACIDA else estudio.editando = false }
            App(estudio)
        }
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
        Nativo.cerrar()
    }
    override fun onDestroy() { midi.terminar(); super.onDestroy() }

    // Sistema
    override fun leer(nombre: String): String? = runCatching { File(filesDir, nombre).takeIf { it.exists() }?.readText() }.getOrNull()
    override fun escribir(nombre: String, texto: String) {
        // Se escribe aparte y se reemplaza, para no perder la sesión si algo se corta.
        runCatching { val t = File(filesDir, "$nombre.nuevo"); t.writeText(texto); t.renameTo(File(filesDir, nombre)) }
    }
    override fun exportar(nombre: String, texto: String) { porGuardar = texto; runCatching { crear.launch(nombre) }.onFailure { estudio.decir("No hay dónde guardar archivos") } }
    override fun compartir(nombre: String, texto: String) {
        runCatching {
            val f = File(File(cacheDir, "compartir").apply { mkdirs() }, nombre).apply { writeText(texto) }
            val uri = FileProvider.getUriForFile(this, "$packageName.archivos", f)
            val i = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, nombre))
        }.onFailure { estudio.decir("No se pudo compartir") }
    }
    override fun importar(listo: (String, String) -> Unit) { alImportar = listo; runCatching { abrir.launch(arrayOf("*/*")) }.onFailure { estudio.decir("No se pudo abrir el selector") } }
    override fun audio(api: Int) { if (!Nativo.abrir(api)) estudio.decir("No se pudo abrir el audio") }
    override fun estadoAudio(): String = Nativo.estado()
    override val version: String get() = BuildConfig.VERSION_NAME

    private fun leer(uri: Uri) {
        val texto = runCatching {
            contentResolver.openInputStream(uri)!!.use { e ->
                val b = ByteArray(65537)
                var n = 0
                while (n < b.size) { val k = e.read(b, n, b.size - n); if (k < 0) break; n += k }
                require(n < b.size)
                b.decodeToString(0, n)
            }
        }.getOrNull()
        if (texto == null) estudio.decir("Ese archivo no es un preset de AuroraLab")
        else alImportar?.invoke(uri.lastPathSegment?.substringAfterLast('/') ?: "Importado", texto)
        alImportar = null
    }
}
