package cl.kadmiel.auroralab

import android.Manifest
import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.ExifInterface
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.abs

private const val INSTALA = "cl.kadmiel.auroralab.INSTALA"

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
        if (estudio.primeraVez && savedInstanceState == null) estudio.verGuia()
        midi = EntradaMidi(this, motor) { nombres, seFue -> estudio.conexion(nombres, seFue) }
        midi.iniciar()
        setContent {
            BackHandler(estudio.guia != null || estudio.cuadrito != null || estudio.editando || estudio.muestras.editando || estudio.vista != Vista.MAQUINA) {
                if (estudio.guia != null) estudio.cerrarGuia() else if (estudio.cuadrito == Cuadrito.ESTILOS) estudio.cerrarEstilos(false) else if (estudio.cuadrito != null) estudio.cuadrito = null
                else when (estudio.vista) { Vista.MAQUINA -> if (estudio.muestras.editando) estudio.muestras.editar(false) else estudio.editar(false); Vista.ABRIR, Vista.EXPORTAR, Vista.ACTUALIZAR -> estudio.vista = Vista.MENU; Vista.SKINS -> if (estudio.skins.editando) estudio.skins.cancelar() else estudio.vista = Vista.MENU; Vista.MENU -> estudio.cerrarMenu(); else -> estudio.vista = Vista.MAQUINA }
            }
            App(estudio)
        }
        // Cambia al girar el teléfono al otro lado.
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { v, i -> estudio.camara = buscarCamara(v, i); if (i.isVisible(WindowInsetsCompat.Type.statusBars())) v.postDelayed(::pantallaCompleta, 1200); ViewCompat.onApplyWindowInsets(v, i) }
        getSystemService(NotificationManager::class.java)?.cancel(Renovada.AVISO)
        if (savedInstanceState == null) {
            abrirDesde(intent)
            estudio.buscarAlAbrir()
        }
    }

    /** El recorte que cae sobre alguna de las dos barras de la interfaz. */
    private fun buscarCamara(v: View, i: WindowInsetsCompat): Camara? {
        val w = v.width; val h = v.height; if (w <= h || h == 0) return null
        val barra = h * 74f / 412
        return i.displayCutout?.boundingRects?.mapNotNull { r ->
            val izquierda = r.exactCenterX() < barra
            // Algunos teléfonos informan el recorte hasta el borde: la cámara es redonda, así que vale su lado menor.
            if (!izquierda && r.exactCenterX() < w - barra) null else Camara(if (izquierda) r.exactCenterX() else r.exactCenterX() - (w - barra), r.exactCenterY(), minOf(r.width(), r.height(), h / 9) / 2f, izquierda)
        }?.minByOrNull { abs(it.y - h / 2f) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); abrirDesde(intent) }

    /** Un MIDI, una canción o un sonido que llega desde otra app, como el explorador, la grabadora o un chat. */
    private fun abrirDesde(i: Intent?) {
        if (i?.action == INSTALA) { respuesta(i); return }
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
        if (!hasFocus) estudio.teclado.soltarTodo()
        pantallaCompleta()
    }

    /** El lugar de la tecla en el teclado (scancode) es el mismo en todos los países. Las que no lo traen se miran por su letra. */
    private fun lugar(k: KeyEvent): Char? = when (k.scanCode) {
        in 30..40 -> "asdfghjkl;'"[k.scanCode - 30]
        in 16..25 -> "qwertyuiop"[k.scanCode - 16]
        in 2..11 -> "1234567890"[k.scanCode - 2]
        44 -> 'z'; 45 -> 'x'; 42, 54 -> Teclas.PEDAL; 57 -> ' '
        0 -> when (k.keyCode) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 'a' + (k.keyCode - KeyEvent.KEYCODE_A)
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0' + (k.keyCode - KeyEvent.KEYCODE_0)
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> Teclas.PEDAL
            KeyEvent.KEYCODE_SPACE -> ' '
            else -> null
        }
        else -> null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val t = estudio.teclado
        if (event.action == KeyEvent.ACTION_DOWN && event.isCtrlPressed && event.keyCode == KeyEvent.KEYCODE_Z && t.campos.isEmpty()) { estudio.deshacer(); return true }
        val c = lugar(event)
        if (c != null && (if (event.action == KeyEvent.ACTION_UP) t.sube(c) else event.action == KeyEvent.ACTION_DOWN && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed && t.baja(c))) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // El sistema se quedó con el toque a mitad de camino.
        if (ev.actionMasked == MotionEvent.ACTION_CANCEL && ev.pointerCount >= 3 && estudio.dedos >= 2) estudio.toqueCortado()
        return super.dispatchTouchEvent(ev)
    }
    override fun abrirAjustes() { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }

    /** Esconde las barras de Android. Algunos teléfonos las devuelven solas al girar o al cerrar un aviso, y tapaban el título. */
    private fun pantallaCompleta() {
        if (!hasWindowFocus()) return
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
        estudio.callarTodo()
        Jni.cerrar()
    }
    override fun onDestroy() { midi.terminar(); super.onDestroy() }

    // Sistema
    override val carpeta: File get() = filesDir
    override fun enInterfaz(f: () -> Unit) = runOnUiThread(f)
    override fun traducir(b: ByteArray): ByteArray? = Traductor.wav(b)
    override fun achicar(b: ByteArray, lado: Int): ByteArray? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
        val mayor = maxOf(o.outWidth, o.outHeight); if (mayor <= 0) return null
        var de = 1; while (mayor / (de * 2) >= lado) de *= 2
        val x = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = de }) ?: return null
        val gira = runCatching { ExifInterface(b.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        val k = minOf(1f, lado / maxOf(x.width, x.height).toFloat())
        val m = Matrix().apply { postScale(k, k); when (gira) { 2 -> postScale(-1f, 1f); 3 -> postRotate(180f); 4 -> postScale(1f, -1f); 5 -> { postRotate(90f); postScale(-1f, 1f) }; 6 -> postRotate(90f); 7 -> { postRotate(270f); postScale(-1f, 1f) }; 8 -> postRotate(270f) } }
        val y = Bitmap.createBitmap(x, 0, 0, x.width, x.height, m, true)
        java.io.ByteArrayOutputStream().also { y.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
    }.getOrNull()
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
            val tipo = when (f.extension) { "wav" -> "audio/wav"; "mid" -> "audio/midi"; "ogg" -> "audio/ogg"; "zip" -> "application/zip"; else -> "application/octet-stream" }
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
    /**
     * Hay teléfonos cuyo instalador pierde el ícono en su última ventana, la de "Se instaló la app". Por sesión esa ventana no
     * aparece, y al terminar avisa la propia app. Si no puede avisar, se usa el instalador de siempre, que trae el botón Abrir.
     */
    private fun instalar() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) avisar.launch(Manifest.permission.POST_NOTIFICATIONS) else sigueInstalando()
    }
    private val avisar = registerForActivityResult(ActivityResultContracts.RequestPermission()) { sigueInstalando() }
    private fun sigueInstalando() {
        if (getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != true) { estudio.guardar(); instalarAfuera(); return }
        estudio.guardar()
        thread(name = "instala") {
            val clave = UUID.randomUUID().toString(); ajustes.edit().putString("clave", clave).putString("idioma", estudio.idiomaElegido.ifEmpty { idioma }).commit()
            val bien = runCatching {
                val pi = packageManager.packageInstaller; pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
                val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(packageName); setSize(apk.length()); setAppLabel("AuroraLab"); setInstallReason(PackageManager.INSTALL_REASON_USER)
                    setAppIcon(Renovada.icono(this@MainActivity, 192))
                })
                pi.openSession(id).use { q ->
                    q.openWrite("AuroraLab.apk", 0, apk.length()).use { sale -> apk.inputStream().use { it.copyTo(sale, 1 shl 16) }; q.fsync(sale) }
                    val abre = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
                    q.commit(PendingIntent.getActivity(this, id, Intent(this, MainActivity::class.java).setAction(INSTALA).putExtra("clave", clave), PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0), abre).intentSender)
                }
            }.isSuccess
            if (!bien) runOnUiThread { instalarAfuera() }
        }
    }
    private val ajustes by lazy { getSharedPreferences("instalar", MODE_PRIVATE) }
    /** El camino de siempre, por si el teléfono no acepta sesiones. */
    private fun instalarAfuera() {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.archivos", apk)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { estudio.decir("No se instaló la actualización") }
    }
    /** Lo que responde Android sobre la instalación: pide confirmarla, terminó o falló. */
    private fun respuesta(i: Intent) {
        // Esta pantalla la puede abrir cualquier app: solo se obedece a quien trae la clave que se le dio al instalador.
        val clave = ajustes.getString("clave", null); if (clave == null || i.getStringExtra("clave") != clave) return
        val estado = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (estado != PackageInstaller.STATUS_PENDING_USER_ACTION) ajustes.edit().remove("clave").apply()
        when (estado) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.let { q -> runCatching { startActivity(q) }.onFailure { instalarAfuera() } }
            PackageInstaller.STATUS_SUCCESS -> { apk.delete(); estudio.decir(tr("AuroraLab {0} instalada", BuildConfig.VERSION_NAME.substringBefore('-'))) }
            PackageInstaller.STATUS_FAILURE_ABORTED -> estudio.decir("No se instaló la actualización")
            else -> if (apk.isFile) instalarAfuera()
        }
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
