@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package cl.kadmiel.auroralab

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.sin

/** Dibuja las pantallas en PNG para el README y para revisarlas sin un teléfono. */
private object MotorMudo : Motor {
    override fun tipo(pista: Int, tipo: Int) {}
    override fun param(pista: Int, p: Int, v: Float) {}
    override fun patron(pista: Int, compases: Int, notas: FloatArray) {}
    override fun tempo(v: Float) {}
    override fun shuffle(v: Float, semicorcheas: Boolean) {}
    override fun metronomo(activo: Boolean, volumen: Float) {}
    override fun cancion(activa: Boolean) {}
    override fun zona(desde: Double, hasta: Double, repetir: Boolean) {}
    override fun tocar(desde: Double) {}
    override fun detener() {}
    override fun silencio() {}
    override fun notaOn(pista: Int, n: Int, fuerza: Float) {}
    override fun notaOff(pista: Int, n: Int) {}
    override fun pistaMidi(pista: Int) {}
    override fun aprender(pista: Int, p: Int) {}
    override fun asignar(cc: Int, pista: Int, p: Int) {}
    override fun eventos(destino: DoubleArray) = 0
    var donde = 6.4
    override fun posicion() = donde
    override fun sonando() = true
    override fun nivel() = .5f
    override fun niveles(destino: FloatArray) { for (i in destino.indices) destino[i] = .18f + .3f * ((i * 7 + 3) % 5) / 5f }
    override fun carga() = .06f
    override fun onda(destino: FloatArray) { for (i in destino.indices) destino[i] = .4f * sin(i * .045f) + .16f * sin(i * .13f + 1) + .07f * sin(i * .41f) }
}

private object SistemaMudo : Sistema {
    override fun leer(nombre: String): String? = null
    override fun escribir(nombre: String, texto: String) = true
    override fun borrar(nombre: String) {}
    override fun listar(carpeta: String) = listOf("Viento sur.auroralab", "Noche en Parral.auroralab", "Prueba con teclado.auroralab")
    override fun exportar(nombre: String, texto: String) {}
    override fun compartir(nombre: String, texto: String) {}
    override fun importar() {}
    override fun audio(api: Int) {}
    override fun estadoAudio() = "AAudio|24|1|48000|0"
    override val version = "0.2.0"
}

fun main(args: Array<String>) {
    val dir = File(args.firstOrNull() ?: ".").apply { mkdirs() }
    fun foto(nombre: String, ancho: Int = 1830, alto: Int = 824, preparar: Estudio.() -> Unit) {
        val e = Estudio(MotorMudo, SistemaMudo).apply(preparar)
        ImageComposeScene(ancho, alto, Density(2f)) { App(e, animar = false) }.let { s ->
            // Las tipografías se cargan en segundo plano: se dibuja hasta que estén.
            var t = 0L
            repeat(40) { s.render(t); t += 16_000_000; Thread.sleep(25) }
            e.latido(); if (nombre == "cancion" || nombre == "importada") e.verDesde = 0
            s.render(t)
            File(dir, "$nombre.png").writeBytes(s.render(t + 16_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            s.close()
        }
        println("$nombre listo")
    }
    foto("acida") { tocar() }
    foto("pulso") { elegirPista(1); tocar() }
    foto("prisma") { elegirPista(2); tocar() }
    foto("editor") { tocar(); editar(true) }
    foto("editor-pulso") { elegirPista(1); tocar(); editar(true) }
    foto("mezcla") { vista = Vista.MEZCLA; tocar() }
    foto("master") { vista = Vista.MASTER; tocar() }
    MotorMudo.donde = 16 * 5.4
    foto("cancion") { modoCancion(true); ponerZona(4, 8); vista = Vista.CANCION; tocar() }
    args.getOrNull(1)?.let { m -> File(m).takeIf { it.exists() }?.let { f -> foto("importada") { recibir(f.name, f.readBytes()); mensajeN = 0; tocar() } } }
    MotorMudo.donde = 6.4
    foto("rack") { vista = Vista.AGREGAR }
    foto("presets") { guardarPreset("Mi bajo"); mensajeN = 0; vista = Vista.PRESETS }
    foto("midi") { conexion(listOf("Controlador de prueba"), false); mensajeN = 0; vista = Vista.MIDI }
    foto("menu") { vista = Vista.MENU }
    foto("abrir") { verCanciones() }
}
