@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package cl.kadmiel.auroralab

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.sin

/** Dibuja las pantallas en PNG para el README y para revisarlas sin un teléfono. */
private object MotorMudo : Motor {
    private val p = FloatArray(32)
    override fun param(p: Int, v: Float) { this.p[p] = v }
    override fun leerParam(p: Int) = this.p[p]
    override fun patron(compases: Int, notas: FloatArray) {}
    override fun tempo(v: Float) {}
    override fun shuffle(v: Float, semicorcheas: Boolean) {}
    override fun metronomo(activo: Boolean, volumen: Float) {}
    override fun tocar() {}
    override fun detener() {}
    override fun silencio() {}
    override fun notaOn(n: Int, fuerza: Float) {}
    override fun notaOff(n: Int) {}
    override fun aprender(p: Int) {}
    override fun asignar(cc: Int, p: Int) {}
    override fun eventos(destino: DoubleArray) = 0
    override fun posicion() = 6.4
    override fun nivel() = .5f
    override fun carga() = .02f
    override fun onda(destino: FloatArray) { for (i in destino.indices) destino[i] = .4f * sin(i * .045f) + .16f * sin(i * .13f + 1) + .07f * sin(i * .41f) }
}

private object SistemaMudo : Sistema {
    override fun leer(nombre: String): String? = null
    override fun escribir(nombre: String, texto: String) {}
    override fun exportar(nombre: String, texto: String) {}
    override fun compartir(nombre: String, texto: String) {}
    override fun importar(listo: (String, String) -> Unit) {}
    override fun audio(api: Int) {}
    override fun estadoAudio() = ""
    override val version = "0.1.0"
}

fun main(args: Array<String>) {
    val dir = File(args.firstOrNull() ?: ".").apply { mkdirs() }
    fun foto(nombre: String, ancho: Int = 1830, alto: Int = 824, preparar: Estudio.() -> Unit) {
        val e = Estudio(MotorMudo, SistemaMudo).apply(preparar)
        ImageComposeScene(ancho, alto, Density(2f)) { App(e, animar = false) }.let { s ->
            // Las tipografías se cargan en segundo plano: se dibuja hasta que estén.
            var t = 0L
            repeat(40) { s.render(t); t += 16_000_000; Thread.sleep(25) }
            e.latido()
            s.render(t)
            File(dir, "$nombre.png").writeBytes(s.render(t + 16_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            s.close()
        }
        println("$nombre listo")
    }
    foto("acida") { tocar() }
    foto("editor") { tocar(); editando = true }
    foto("editor-2") { elegirTodo(); copiar(); pegar(); editando = true }
    foto("presets") { guardarPreset("Mi bajo"); vista = Vista.PRESETS }
    foto("midi") { controladores = listOf("Controlador de prueba"); vista = Vista.MIDI }
    foto("menu") { vista = Vista.MENU }
    foto("acida-16x9", 1920, 1080) {}
}
