@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package cl.kadmiel.auroralab

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.sin

/** Dibuja las pantallas en PNG para el README y para revisarlas sin un teléfono. */
private object MotorMudo : Motor {
    override fun tipo(pista: Int, tipo: Int) {}
    override fun param(pista: Int, p: Int, v: Float) {}
    override fun patron(pista: Int, pasos: Int, notas: FloatArray, puntos: FloatArray, silabas: IntArray) {}
    override fun letra(pista: Int, texto: String) {}
    override fun montaje(pista: Int, numeros: IntArray) {}
    override fun silabas(texto: String) = if (texto.startsWith("Aurora")) listOf("Au", "ro", "ra", "luz", "de", "la", "ma", "ña", "na") else texto.split(' ', '-', '\n').filter { it.isNotBlank() }
    override fun tempo(v: Float) {}
    override fun shuffle(v: Float, semicorcheas: Boolean) {}
    override fun metronomo(activo: Boolean, volumen: Float) {}
    override fun cancion(activa: Boolean) {}
    override fun zona(desde: Double, hasta: Double, repetir: Boolean) {}
    override fun tocar(desde: Double) {}
    override fun detener() {}
    override fun silencio() {}
    override fun soltarTeclas() {}
    val tocadas = ArrayList<Pair<Int, Float>>()
    override fun notaOn(pista: Int, n: Int, fuerza: Float, libre: Boolean) { tocadas += n to fuerza }
    override fun compas(pasos: Int) {}
    override fun escala(pista: Int, mascara: Int) {}
    override fun repeticion(pasos: Float) {}
    override fun presion(pista: Int, n: Int, fuerza: Float) {}
    override fun notaOff(pista: Int, n: Int) {}
    override fun pistaMidi(pista: Int) {}
    override fun aprender(pista: Int, p: Int) {}
    override fun asignar(cc: Int, pista: Int, p: Int) {}
    override fun eventos(destino: DoubleArray) = 0
    var donde = 6.4
    override fun posicion() = donde
    override fun sonando() = true
    override fun nivel() = .5f
    override fun niveles(destino: FloatArray) { for (i in destino.indices) destino[i] = .18f + .3f * ((i * 7 + 3) % 5) / 5f; destino[destino.size - 1] = -13f }
    override fun formulas(pista: Int, una: String, otra: String) = -1
    override fun zonas(pista: Int, audios: LongArray, datos: DoubleArray) {}
    override fun vivos(pista: Int, destino: FloatArray) { destino.fill(.6f) }
    override fun carga() = .06f
    override fun onda(destino: FloatArray) { for (i in destino.indices) destino[i] = .4f * sin(i * .045f) + .16f * sin(i * .13f + 1) + .07f * sin(i * .41f) }
}

/** Aquí no está el motor: la onda es la de una cuerda inventada. */
private object AudiosMudos : Audios {
    override fun abrir(b: ByteArray, maximo: Int) = Audio(1, 9_000_000, 1, 44100)
    override fun soltar(a: Audio) {}
    override fun dibujar(a: Audio, desde: Int, hasta: Int, destino: FloatArray) {
        val n = destino.size / 2; val h = if (hasta == 0) a.cuadros else hasta
        for (i in 0 until n) { val s = (h - desde).toFloat() * i / n / 44100; val v = minOf(1f, s * 60) * kotlin.math.exp(-s * 1.1f) * (.72f + .28f * sin(s * 31 + sin(s * 9f))); destino[i * 2] = -v * (.8f + .12f * sin(i * 1.7f)); destino[i * 2 + 1] = v * (.86f + .12f * sin(i * 2.3f)) }
    }
    override fun nota(a: Audio, desde: Int, hasta: Int) = 60f
    override fun pico(a: Audio, desde: Int, hasta: Int) = 1f
    override fun golpes(a: Audio, sensibilidad: Float, desde: Int, hasta: Int) = intArrayOf()
    override fun bucle(a: Audio, desde: Int, hasta: Int) = doubleArrayOf(70_000.0, 118_000.0, .05, .9)
}

private object SistemaMudo : Sistema {
    var guardadas = emptyList<Muestrario.Guardada>()
    override fun leer(nombre: String): String? = if (nombre == Muestrario.LISTA) Archivos.guardadas(guardadas) else null
    override val audios = AudiosMudos
    override fun leerBytes(nombre: String) = if (nombre.endsWith(".jpg")) fotos[nombre] else ByteArray(9)
    val fotos = HashMap<String, ByteArray>()
    override fun escribirBytes(nombre: String, b: ByteArray): Boolean { if (nombre.endsWith(".jpg")) fotos[nombre] = b; return true }
    override fun recurso(nombre: String): ByteArray? = File("src/commonMain/composeResources/files", nombre).takeIf { it.isFile }?.readBytes()
    override fun huella(b: ByteArray) = "0".repeat(64)
    override fun traducir(b: ByteArray): ByteArray? = null
    override fun achicar(b: ByteArray, lado: Int) = achicarFoto(b, lado)
    override fun empaquetar(a: List<Archivo>) = ByteArray(0)
    override fun desempaquetar(b: ByteArray): List<Archivo>? = null
    override fun <T> turno(f: () -> T) = f()
    override fun enFondo(trabajo: () -> Unit, luego: () -> Unit) { trabajo(); luego() }
    override fun grabar(nivel: (Float, Float) -> Unit, fin: (ByteArray?) -> Unit) = nivel(.4f, 83f)
    override fun dejarDeGrabar() {}
    override fun escribir(nombre: String, texto: String) = true
    override fun borrar(nombre: String) {}
    override fun listar(carpeta: String) = listOf("Viento sur.auroralab", "Noche en Parral.auroralab", "Prueba con teclado.auroralab")
    override fun entregar(nombre: String, compartir: Boolean, escribir: ((ByteArray, Int) -> Unit) -> Boolean) {}
    override fun motorAparte(frecuencia: Int): MotorAparte = error("sin motor")
    override fun ogg(frecuencia: Int): Codificador = error("sin motor")
    override fun paquete(salida: (ByteArray, Int) -> Unit): Paquete = error("sin motor")
    override val salidas = listOf("Auto", "AAudio", "OpenSL")
    override val comparte = true
    override val idioma = "es"
    override fun importar() {}
    override fun audio(api: Int) {}
    override fun estadoAudio() = "AAudio|24|1|48000|0"
    override val version = "0.4.0"
    override val paquete = "android"
    override fun consultar(listo: (String?) -> Unit) = listo("""{"version":"0.4.1","resumen":${File(System.getProperty("resumen") ?: "../docs/resumen.json").readText()},"archivos":{"android":{"url":"https://github.com/gbrss/AuroraLab/releases/download/v0.4.0/AuroraLab-Android.apk","sha256":"${"0".repeat(64)}","bytes":11000000}}}""")
    override fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit) { sigue(.62f) }
}

fun main(args: Array<String>) {
    val dir = File(args.firstOrNull() ?: ".").apply { mkdirs() }
    var cargadas = false
    fun foto(nombre: String, ancho: Int = 1830, alto: Int = 824, preparar: Estudio.() -> Unit) {
        val e = Estudio(MotorMudo, SistemaMudo).apply(preparar)
        ImageComposeScene(ancho, alto, Density(2f)) { App(e, animar = false) }.let { s ->
            // Las tipografías se cargan en segundo plano: se dibuja hasta que estén.
            var t = 0L
            repeat(if (cargadas) 3 else 40) { s.render(t); t += 16_000_000; Thread.sleep(25) }; cargadas = true
            e.latido(); if (nombre == "cancion" || nombre == "importada") e.verDesde = 0
            s.render(t)
            File(dir, "$nombre.png").apply { parentFile.mkdirs() }.writeBytes(s.render(t + 16_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            s.close()
        }
        println("$nombre listo")
    }
    // Dos toques en el título le cambian el nombre a la máquina. Uno solo, dos lentos o en la barra de la izquierda, no.
    run {
        fun abre(x: Float, y: Float, vararg horas: Long): Boolean {
            val e = Estudio(MotorMudo, SistemaMudo); val s = ImageComposeScene(1830, 824, Density(2f)) { App(e, animar = false) }; var t = 0L
            repeat(5) { s.render(t); t += 16_000_000; Thread.sleep(20) }
            for (h in horas) for ((d, tipo) in listOf(0L to PointerEventType.Press, 50L to PointerEventType.Release)) { s.sendPointerEvent(tipo, Offset(x, y), timeMillis = 1000 + h + d, type = PointerType.Touch); s.render(t); t += 16_000_000 }
            return (e.cuadrito == Cuadrito.NOMBRE).also { s.close() }
        }
        check(abre(240f, 40f, 0, 150)) { "dos toques en el título no abren el nombre" }
        check(!abre(240f, 40f, 0) && !abre(240f, 40f, 0, 900) && !abre(64f, 150f, 0, 150)) { "el nombre se abre cuando no debe" }
        println("doble toque listo")
    }
    // En los pads de Pulso, más abajo suena más fuerte.
    run {
        val e = Estudio(MotorMudo, SistemaMudo).apply { elegirPista(1) }; val s = ImageComposeScene(1830, 824, Density(2f)) { App(e, animar = false) }; var t = 0L
        repeat(5) { s.render(t); t += 16_000_000; Thread.sleep(20) }; MotorMudo.tocadas.clear()
        for ((k, y) in listOf(536f, 670f, 806f).withIndex()) for (tipo in listOf(PointerEventType.Press, PointerEventType.Release)) { s.sendPointerEvent(tipo, Offset(440f, y), timeMillis = 5000L + k * 400 + if (tipo == PointerEventType.Press) 0 else 60, type = PointerType.Touch); s.render(t); t += 16_000_000 }
        s.close(); val f = MotorMudo.tocadas.toList()
        check(f.map { it.first } == listOf(38, 38, 38) && f[0].second < .25f && f[1].second in .55f..<.8f && f[2].second == 1f) { "la fuerza de los pads no sigue al dedo: $f" }
        println("fuerza de los pads lista")
    }
    foto("acida") { tocar() }
    foto("pulso") { elegirPista(1); tocar() }
    foto("prisma") { elegirPista(2); tocar() }
    foto("velo") { elegirPista(3); tocar() }
    for (t in listOf(Tipo.COBRE, Tipo.GIRO, Tipo.FIBRA, Tipo.MAREA, Tipo.PIXEL)) foto(t.clave) { agregar(t); mensajeN = 0; tocar() }
    fun Estudio.verbo() { agregar(Tipo.VERBO); mensajeN = 0; notas { listOf(60, 64, 67, 65, 64, 62, 64, 62).mapIndexed { i, n -> Nota(900 + i, i * 2f, n, 1.8f, .85f) } } }
    foto("verbo") { verbo(); tocar() }
    // Con la cámara a un lado y al otro, como en un teléfono.
    foto("camara") { camara = Camara(52f, 412f, 30f, true); mensajeN = 0; tocar() }
    foto("camara-alta") { camara = Camara(52f, 385f, 40f, true); mensajeN = 0; tocar() }
    foto("camara-baja") { camara = Camara(52f, 470f, 34f, true); mensajeN = 0; tocar() }
    foto("teclas") { elegirPista(2); teclado.idioma = "es"; teclado.visibles = true; mensajeN = 0; tocar() }
    foto("teclas-pulso") { elegirPista(1); teclado.idioma = "es"; teclado.visibles = true; mensajeN = 0; tocar() }
    foto("aviso-gestos") { elegirPista(2); toqueCortado(); tocar() }
    foto("camara-derecha") { camara = Camara(92f, 412f, 30f, false); mensajeN = 0; tocar() }
    foto("trama-arpegio") { agregar(Tipo.TRAMA); cargar(Fabrica.preset(Tipo.TRAMA, "Cascada")); mensajeN = 0; camara = Camara(52f, 412f, 30f, true); editandoTrama = true; tocar() }
    foto("trama") { agregar(Tipo.TRAMA); mensajeN = 0; tocar() }
    foto("trama-cables") { agregar(Tipo.TRAMA); cargar(Fabrica.preset(Tipo.TRAMA, "Luciérnaga")); mensajeN = 0; lugar = 3; editandoTrama = true; tocar() }
    foto("verbo-letra") { verbo(); editandoLetra = true }
    foto("verbo-maquina") { agregar(Tipo.VERBO); param(p.sel, Tipo.VERBO.params[Vb.FUENTE], 1f); param(p.sel, Tipo.VERBO.params[Vb.ESCUCHA], 2 / 13f); mensajeN = 0; pantalla = null; tocar() }
    foto("verbo-notas") { verbo(); tocar(); editar(true) }
    foto("cinta") { agregar(Tipo.CINTA); mensajeN = 0; tocar() }
    foto("cinta-editor") { agregar(Tipo.CINTA); mensajeN = 0; muestras.editar(true); muestras.elegir(21); tocar() }
    foto("pulso-editor") { elegirPista(1); cargar(presets(Tipo.PULSO).first { it.nombre == "Acústica" }); mensajeN = 0; pantalla = null; muestras.editar(true, 1); tocar() }
    SistemaMudo.guardadas = listOf("Mi voz" to 4.2f, "Lluvia en el techo" to 21.4f, "Copa del comedor" to 3.1f, "Bombo de caja" to .6f, "Guitarra vieja" to 8.8f, "Risa" to 1.9f, "Puerta" to .9f).mapIndexed { i, (n, s) -> Muestrario.Guardada("#" + "$i".padStart(32, '0'), n, s, (s * 96_000).toInt()) }
    foto("grabaciones") { agregar(Tipo.CINTA); mensajeN = 0; vista = Vista.GRABACIONES }
    foto("grabando") { agregar(Tipo.CINTA); mensajeN = 0; vista = Vista.GRABACIONES; muestras.grabar() }
    foto("formulas") { agregar(Tipo.PIXEL); mensajeN = 0; editandoFormula = true }
    foto("efectos") { listOf(Triple(0, 0, 17), Triple(0, 1, 9), Triple(1, 0, 23), Triple(1, 1, 10), Triple(2, 1, 8)).forEach { (p, k, n) -> ponerEfecto(p, k, n) }; vista = Vista.EFECTOS; tocar() }
    foto("automatizacion") { tocar(); carril = Ac.CORTE; trazar(Ac.CORTE, 0f, .15f, 9f, .85f); trazar(Ac.CORTE, 9f, .85f, 15f, .3f); editar(true) }
    foto("actualizar") { vista = Vista.ACTUALIZAR; buscarVersion() }
    foto("exportar") { vista = Vista.EXPORTAR }
    foto("editor") { tocar(); editar(true) }
    foto("editor-pulso") { elegirPista(1); tocar(); editar(true) }
    foto("mezcla") { vista = Vista.MEZCLA; tocar() }
    foto("master") { vista = Vista.MASTER; tocar() }
    fun Estudio.llena() { listOf(Tipo.COBRE, Tipo.GIRO, Tipo.FIBRA, Tipo.MAREA, Tipo.CINTA).forEach { agregar(it) }; elegirPista(2); ponerEfecto(0, 0, 9); ponerEfecto(2, 1, 5); mensajeN = 0; pantalla = null; vista = Vista.MEZCLA; tocar() }
    foto("mezcla-llena") { llena(); solo(0); mudo(2); param(0, Mezcla.canal[0], .62f) }
    foto("mezcla-todos") { llena(); mudo(3); verMezcla = 1 }
    foto("bombeo") { llena(); cambiarBombeo(0); cambiarBombeo(6); verMezcla = 2 }
    foto("bombeo-pocas") { vista = Vista.MEZCLA; cambiarBombeo(2); verMezcla = 2 }
    foto("acordes") { elegirPista(2); ponerEscala(9, 2); conAcordes = true; apretarAcorde(3); mensajeN = 0; tocar() }
    foto("estilos-bajo") { elegirPista(0); abrirEstilos(); ponerEstilo(7); mensajeN = 0 }
    foto("estilo-puesto") { elegirPista(2); abrirEstilos(); ponerEstilo(2); cerrarEstilos(true); mensajeN = 0; tocar(); editar(true) }
    foto("probabilidad") { elegirPista(2); tocar(); editar(true); notas { l -> l.mapIndexed { i, n -> if (i % 2 == 1) n.copy(suerte = .5f) else n } }; carril = -1; mensajeN = 0 }
    foto("untoque") { vista = Vista.MASTER; ponerUnToque(1); niveles[niveles.size - 1] = -13f; mensajeN = 0; tocar() }
    foto("guia") { verGuia(0) }
    foto("guia-cancion") { abrirEjemplo(0); verGuia(3) }
    foto("ejemplo") { abrirEjemplo(1); mensajeN = 0 }
    foto("ejemplos") { verCanciones() }
    foto("repetir") { elegirPista(1); ponerRepeticion(2); eligiendoRepeticion = true; tocar() }
    foto("respaldo") { vista = Vista.MENU; cuadrito = Cuadrito.RESPALDO }
    MotorMudo.donde = 16 * 5.4
    foto("secciones") { modoCancion(true); vista = Vista.CANCION; for (i in listOf(0, 4, 8)) secciones.agregar(i); tocar() }
    foto("seccion") { modoCancion(true); vista = Vista.CANCION; for (i in listOf(0, 4, 8)) secciones.agregar(i); cuadrito = Cuadrito.SECCION }
    foto("cancion") { modoCancion(true); ponerZona(4, 8); vista = Vista.CANCION; tocar() }
    args.getOrNull(1)?.let { m -> File(m).takeIf { it.exists() }?.let { f -> foto("importada") { recibir(f.name, f.readBytes()); mensajeN = 0; tocar() } } }
    MotorMudo.donde = 6.4
    foto("rack") { listOf(Tipo.COBRE, Tipo.GIRO, Tipo.FIBRA).forEach { agregar(it) }; mensajeN = 0; vista = Vista.AGREGAR }
    foto("rack-reemplazar") { renombrar("Bajo del coro"); reemplazando = true; mensajeN = 0; vista = Vista.AGREGAR }
    foto("compas") { ponerPulsos(3); mensajeN = 0; cuadrito = Cuadrito.COMPAS; tocar() }
    foto("estilos") { elegirPista(1); abrirEstilos(); ponerEstilo(10); mensajeN = 0 }
    foto("pulso-cumbia") { elegirPista(1); abrirEstilos(); ponerEstilo(10); cerrarEstilos(true); mensajeN = 0; tocar() }
    foto("nombre") { elegirPista(0); mensajeN = 0; cuadrito = Cuadrito.NOMBRE }
    foto("escala") { elegirPista(2); ponerEscala(9, 6); mensajeN = 0; cuadrito = Cuadrito.ESCALA; tocar() }
    foto("escala-teclado") { elegirPista(2); ponerEscala(9, 6); mensajeN = 0; tocar() }
    foto("editor-elegir") { elegirPista(2); ponerEscala(0, 2); eligiendo = true; porTiempo = true; notas { l -> l.map { it.copy(elegida = it.inicio in 4f..10f) } }; mensajeN = 0; tocar(); editar(true) }
    foto("editor-siete") { ponerPulsos(7); mensajeN = 0; tocar(); editar(true) }
    foto("compases") { modoCancion(true); vista = Vista.CANCION; ajustando = true; ponerZona(5, 8); insertarCompases(); mensajeN = 0 }
    foto("exportar-ogg") { vista = Vista.EXPORTAR; formato = 3; porMaquina = true }
    foto("botones") { vista = Vista.MIDI; esperar(TRANSPORTE, 0) }
    foto("presets") { guardarPreset("Mi bajo"); mensajeN = 0; vista = Vista.PRESETS }
    foto("midi") { conexion(listOf("Controlador de prueba"), false); mensajeN = 0; vista = Vista.MIDI }
    foto("menu") { vista = Vista.MENU }
    foto("abrir") { verCanciones() }
    val atardecer = File("../herramientas/atardecer.jpg").readBytes()
    foto("skins") { vista = Vista.SKINS }
    foto("skin-editor") { skins.recibirFoto(atardecer); skins.cambiar(skins.actual.copy(nombre = "Atardecer", fondo = 0x1A1330, panel = 0x2C2148, acento = 0xFFB36B, acento2 = 0xF0708A, texto = 0xFFF4EA, sombra = .5f, desenfoque = .1f)) }
    foto("skin-foto") { skins.recibirFoto(atardecer); skins.cambiar(skins.actual.copy(nombre = "Atardecer", fondo = 0x1A1330, panel = 0x2C2148, acento = 0xFFB36B, acento2 = 0xF0708A, texto = 0xFFF4EA, sombra = .4f, desenfoque = 0f, perillas = 2)); vista = Vista.MAQUINA; elegirPista(2) }
    // Una hoja por idioma, para revisar que los textos quepan. No van al README.
    args.getOrNull(2)?.let { d ->
        for ((c, _) in Idioma.lista) for ((n, f) in listOf<Pair<String, Estudio.() -> Unit>>("diez-mezcla" to { llena() }, "diez-bombeo" to { vista = Vista.MEZCLA; verMezcla = 2 }, "diez-escala" to { elegirPista(2); conAcordes = true; cuadrito = Cuadrito.ESCALA }, "diez-estilos" to { elegirPista(0); abrirEstilos(); ponerEstilo(7); mensajeN = 0 }, "diez-seccion" to { modoCancion(true); vista = Vista.CANCION; secciones.agregar(4) }, "diez-cuadro" to { modoCancion(true); vista = Vista.CANCION; secciones.agregar(4); cuadrito = Cuadrito.SECCION }, "diez-respaldo" to { vista = Vista.MENU; cuadrito = Cuadrito.RESPALDO }, "once-guia" to { verGuia(3) }, "once-ejemplos" to { verCanciones() }, "once-suerte" to { elegirPista(2); editar(true); carril = -1 }, "acida" to {}, "cobre" to { agregar(Tipo.COBRE) }, "giro" to { agregar(Tipo.GIRO) }, "fibra" to { agregar(Tipo.FIBRA) }, "marea" to { agregar(Tipo.MAREA) }, "cinta" to { agregar(Tipo.CINTA) }, "verbo" to { verbo() }, "trama" to { agregar(Tipo.TRAMA) }, "trama-cables" to { agregar(Tipo.TRAMA); cargar(Fabrica.preset(Tipo.TRAMA, "Marioneta")); lugar = 5; editandoTrama = true }, "verbo-letra" to { verbo(); editandoLetra = true }, "cinta-editor" to { agregar(Tipo.CINTA); muestras.editar(true) }, "pixel" to { agregar(Tipo.PIXEL); editandoFormula = true }, "prisma" to { elegirPista(2) }, "velo" to { elegirPista(3) }, "editor" to { editar(true) }, "efectos" to { vista = Vista.EFECTOS }, "mezcla" to { vista = Vista.MEZCLA }, "master" to { vista = Vista.MASTER }, "cancion" to { modoCancion(true); vista = Vista.CANCION }, "rack" to { vista = Vista.AGREGAR }, "menu" to { vista = Vista.MENU }, "exportar" to { vista = Vista.EXPORTAR; porMaquina = true }, "compas" to { cuadrito = Cuadrito.COMPAS }, "escala" to { cuadrito = Cuadrito.ESCALA }, "estilos" to { elegirPista(1); abrirEstilos(); ponerEstilo(10) }, "pulso-cumbia" to { elegirPista(1); abrirEstilos(); ponerEstilo(10); cerrarEstilos(true) }, "compases" to { modoCancion(true); vista = Vista.CANCION; ajustando = true; ponerZona(2, 5) }, "reemplazar" to { vista = Vista.AGREGAR; reemplazando = true }, "editor-elegir" to { eligiendo = true; ponerEscala(9, 6); editar(true) }, "actualizar" to { vista = Vista.ACTUALIZAR; buscarVersion() }, "midi" to { vista = Vista.MIDI }, "presets" to { vista = Vista.PRESETS }, "skins" to { vista = Vista.SKINS }, "skin-editor" to { skins.recibirFoto(atardecer) }, "pulso" to { elegirPista(1) }))
            foto("../$d/$c-$n", 1098, 494) { elegirIdioma(c); f() }
        // Y una por skin, para revisar que todo se lea.
        val pantallas = listOf<Pair<String, Estudio.() -> Unit>>("acida" to { tocar() }, "pulso" to { elegirPista(1); tocar() }, "prisma" to { elegirPista(2) }, "velo" to { elegirPista(3) }, "cinta" to { agregar(Tipo.CINTA); muestras.editar(true) }, "verbo" to { verbo() }, "trama" to { agregar(Tipo.TRAMA); cargar(Fabrica.preset(Tipo.TRAMA, "Marioneta")); lugar = 5; editandoTrama = true },
            "editor" to { editar(true) }, "cancion" to { modoCancion(true); vista = Vista.CANCION }, "mezcla" to { vista = Vista.MEZCLA }, "master" to { vista = Vista.MASTER }, "efectos" to { vista = Vista.EFECTOS }, "rack" to { vista = Vista.AGREGAR }, "menu" to { vista = Vista.MENU }, "midi" to { vista = Vista.MIDI }, "estilos" to { elegirPista(1); abrirEstilos(); ponerEstilo(10) }, "asignar" to { modoAsignar() }, "skins" to { vista = Vista.SKINS })
        for (k in Skin.fabrica) for ((n, f) in pantallas) foto("../$d/skin-${k.id}-$n", 1098, 494) { skins.elegir(k); f() }
        foto("../$d/skin-mala", 1098, 494) { skins.editar(); skins.cual = 4; skins.ponerColor(0x2A2550); skins.cual = 0 }
        foto("../$d/skin-defoto", 1098, 494) { skins.recibirFoto(atardecer) }
        foto("../$d/skin-girada", 1098, 494) { skins.recibirFoto(File("../herramientas/foto-girada.jpg").readBytes()); skins.cambiar(skins.actual.copy(sombra = .3f, desenfoque = 0f)); vista = Vista.MAQUINA }
        for (i in 0..3) foto("../$d/perillas-$i", 1098, 494) { skins.editar(); skins.cambiar(skins.actual.copy(perillas = i)); vista = Vista.MAQUINA }
    }
    // Los sonidos de fábrica, para medirlos con herramientas/laboratorio.
    File(dir, "../herramientas/laboratorio").takeIf { it.isDirectory }?.let { d ->
        File(d, "presets.tsv").writeText(Tipo.entries.flatMap { t -> Fabrica.de(t).map { q -> listOf(t.clave, t.num, q.nombre, q.todos().entries.joinToString(",") { "${it.key}=${it.value}" }, q.formulas?.first ?: "-", q.formulas?.second ?: "-").joinToString("\t") } }.joinToString("\n") + "\n")
    }
}
