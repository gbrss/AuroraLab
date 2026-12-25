package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Vista { ACIDA, PRESETS, MIDI, MENU }

/** Todo el estado de la app. La interfaz solo lo dibuja. */
class Estudio(val motor: Motor, private val sistema: Sistema) {
    private var ids = 0
    private fun id() = ++ids

    var vista by mutableStateOf(Vista.ACIDA)
    var editando by mutableStateOf(false)
    var eligiendoPatron by mutableStateOf(false)
    var mensaje by mutableStateOf("")
    var mensajeN by mutableIntStateOf(0)
    var pantalla by mutableStateOf<String?>(null)

    var valores by mutableStateOf(emptyMap<P, Float>()); private set
    var nombrePreset by mutableStateOf("Neblina"); private set
    var propios by mutableStateOf(emptyList<Preset>()); private set
    var patrones by mutableStateOf(emptyMap<String, Patron>()); private set
    var actual by mutableStateOf("A1"); private set
    var octava by mutableIntStateOf(36)
    var baseEditor by mutableIntStateOf(36)

    var tempo by mutableIntStateOf(124); private set
    var shuffle by mutableFloatStateOf(0f); private set
    var shuffle16 by mutableStateOf(true); private set
    var metronomo by mutableStateOf(false); private set
    var volMetro by mutableFloatStateOf(.5f); private set
    var sonando by mutableStateOf(false); private set
    var grabando by mutableStateOf(false)
    var posicion by mutableStateOf(-1.0); private set
    var nivel by mutableFloatStateOf(0f); private set

    var controladores by mutableStateOf(emptyList<String>())
    var controles by mutableStateOf(emptyMap<Int, P>()); private set
    var asignando by mutableStateOf(false); private set
    var esperando by mutableStateOf<P?>(null); private set
    var ultimoControl by mutableStateOf<Pair<Int, Float>?>(null); private set
    var teclas by mutableStateOf(emptySet<Int>()); private set

    var api by mutableIntStateOf(0); private set
    var audio by mutableStateOf(""); private set
    var carga by mutableFloatStateOf(0f); private set
    val version get() = sistema.version

    // Editor
    var largoNota by mutableFloatStateOf(1f)
    var iman by mutableStateOf(true); private set
    var eligiendo by mutableStateOf(false)
    var desde by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(1)
    val paso get() = if (!iman) .0625f else if (largoNota < 1) .5f else 1f

    val patron get() = patrones[actual] ?: Patron()

    private data class Foto(val patrones: Map<String, Patron>, val actual: String, val valores: Map<P, Float>, val preset: String)
    private val historia = ArrayDeque<Foto>()
    var hayDeshacer by mutableStateOf(false); private set

    init {
        val s = sistema.leer(SESION)?.let { Archivos.sesion(it, ::id) } ?: Archivos.Sesion(patrones = demo())
        valores = P.entries.associateWith { s.valores[it] ?: it.inicial }
        nombrePreset = s.preset; patrones = s.patrones; actual = s.actual; tempo = s.tempo; shuffle = s.shuffle; shuffle16 = s.shuffle16
        volMetro = s.volMetro; api = s.api; octava = s.octava; baseEditor = s.octava; controles = s.controles; propios = s.propios
        P.entries.forEach { motor.param(it.ordinal, valores.getValue(it)) }
        motor.tempo(tempo.toFloat()); motor.shuffle(shuffle, shuffle16); motor.metronomo(false, volMetro)
        controles.forEach { (cc, p) -> motor.asignar(cc, p.ordinal) }
        enviarPatron()
    }

    private fun demo(): Map<String, Patron> {
        fun p(vararg n: List<Number>) = Patron(1, n.map { Nota(id(), it[0].toFloat(), it[1].toInt(), it[2].toFloat(), it[3].toFloat()) })
        return mapOf(
            "A1" to p(listOf(0, 36, 1, 1), listOf(2, 36, 1, .7), listOf(3, 46, 1, .7), listOf(5, 36, 1.5, .7), listOf(6, 39, 2, 1), listOf(8, 36, 1, .7), listOf(10, 43, 1, .8), listOf(11, 36, 1, 1), listOf(13, 41, 1.5, .7), listOf(14, 46, 1, .8), listOf(15, 39, 1, .7)),
            "A2" to p(listOf(0, 36, 3, 1), listOf(4, 36, 1, .7), listOf(6, 43, 1.5, .8), listOf(7, 46, 1, 1), listOf(8, 39, 2, .8), listOf(11, 36, 1, .7), listOf(12, 41, 2.5, .9), listOf(14, 43, 1, .7), listOf(15, 46, 1, 1))
        )
    }

    fun guardar() = sistema.escribir(SESION, Archivos.sesion(Archivos.Sesion(valores, nombrePreset, patrones, actual, tempo, shuffle, shuffle16, volMetro, api, octava, controles, propios)))

    fun decir(t: String) { mensaje = t; mensajeN++ }

    // Deshacer
    fun marcar() {
        historia.addLast(Foto(patrones, actual, valores, nombrePreset))
        if (historia.size > 80) historia.removeFirst()
        hayDeshacer = true
    }
    fun deshacer() {
        val f = historia.removeLastOrNull() ?: return decir("No hay nada que deshacer")
        hayDeshacer = historia.isNotEmpty()
        patrones = f.patrones; actual = f.actual; nombrePreset = f.preset; desde = 0
        f.valores.forEach { (p, v) -> if (valores[p] != v) motor.param(p.ordinal, v) }
        valores = f.valores
        enviarPatron()
    }

    // Sonido
    fun param(p: P, v: Float) {
        val x = v.coerceIn(0f, 1f)
        valores = valores + (p to x)
        motor.param(p.ordinal, x)
        pantalla = p.nombre + "  " + if (p.centrado) firmado(x) else (x * 100).roundToInt()
    }
    private fun firmado(x: Float) = ((x - .5f) * 24).roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
    fun onda() { marcar(); param(P.ONDA, ((ondaActual + 1) % 4) / 3f); pantalla = null }
    val ondaActual get() = (valores.getValue(P.ONDA) * 3).roundToInt()

    // Presets
    val todos get() = Fabrica.presets + propios
    fun cargar(p: Preset, avisa: Boolean = true) {
        if (avisa) marcar()
        valores = P.entries.associateWith { p.valor(it) }
        valores.forEach { (k, v) -> motor.param(k.ordinal, v) }
        nombrePreset = p.nombre; pantalla = null
    }
    fun presetVecino(d: Int) { val l = todos; val i = l.indexOfFirst { it.nombre == nombrePreset }; cargar(l[if (i < 0) 0 else (i + d + l.size) % l.size]) }
    fun guardarPreset(nombre: String) {
        val n = Archivos.limpiar(nombre)
        if (n.isEmpty()) return decir("Escribe un nombre para el preset")
        if (Fabrica.presets.any { it.nombre.equals(n, true) }) return decir("Ese nombre es de un preset de fábrica")
        val existia = propios.any { it.nombre.equals(n, true) }
        propios = propios.filterNot { it.nombre.equals(n, true) } + Preset(n, valores)
        nombrePreset = n; guardar(); decir(if (existia) "$n actualizado" else "$n guardado")
    }
    fun borrarPreset(p: Preset) { propios = propios - p; guardar(); decir("${p.nombre} borrado") }
    fun exportarPreset() = Preset(nombrePreset, valores).let { sistema.exportar(Archivos.nombreDe(it.nombre), Archivos.preset(it)) }
    fun compartirPreset() = Preset(nombrePreset, valores).let { sistema.compartir(Archivos.nombreDe(it.nombre), Archivos.preset(it)) }
    fun importarPreset() = sistema.importar { _, texto ->
        val p = Archivos.preset(texto)
        if (p == null) decir("Ese archivo no es un preset de Ácida") else {
            var n = p.nombre; var i = 2
            while (todos.any { it.nombre.equals(n, true) }) n = "${p.nombre.take(21)} ${i++}"
            val q = p.copy(nombre = n)
            propios = propios + q; cargar(q); guardar(); decir("$n importado")
        }
    }

    // Patrones
    private fun enviarPatron() = patron.let { motor.patron(it.compases, it.paraMotor()) }
    fun elegirPatron(k: String) { actual = k; desde = 0; enviarPatron() }
    fun cambiar(f: (Patron) -> Patron) { patrones = patrones + (actual to f(patron)); enviarPatron() }
    fun notas(f: (List<Nota>) -> List<Nota>) = cambiar { it.copy(notas = f(it.notas)) }
    fun nueva(inicio: Float, altura: Int, largo: Float, fuerza: Float, elegida: Boolean = false) = Nota(id(), inicio, altura, largo, fuerza, elegida)
    fun alargarPatron() { marcar(); cambiar { it.copy(compases = if (it.compases >= 8) 1 else it.compases * 2) }; desde = 0 }
    fun elegirTodo() { eligiendo = true; val t = patron.visibles.all { it.elegida }; notas { l -> l.map { it.copy(elegida = !t) } } }
    fun borrarElegidas() { if (patron.visibles.none { it.elegida }) return decir("Primero elige las notas"); marcar(); notas { l -> l.filterNot { it.elegida } } }

    private class Copia(val notas: List<Nota>, val origen: Int, val tramo: Int, var clave: String, var sigue: Int)
    private var copia: Copia? = null
    var hayCopia by mutableStateOf(false); private set
    fun copiar() {
        val s = patron.visibles.filter { it.elegida }
        if (s.isEmpty()) return decir("Primero elige las notas")
        val a = floor(s.minOf { it.inicio } / 16).toInt() * 16
        val t = max(16, kotlin.math.ceil((s.maxOf { it.inicio + it.largo } - a) / 16).toInt() * 16)
        copia = Copia(s.map { it.copy(inicio = it.inicio - a) }, a, t, actual, a + t); hayCopia = true
        decir(if (s.size > 1) "${s.size} notas copiadas" else "Nota copiada")
    }
    fun pegar() {
        val c = copia ?: return decir("Primero copia unas notas")
        if (c.clave != actual) { c.clave = actual; c.sigue = c.origen }
        val antes = patron.compases
        var b = antes
        while (16 * b < c.sigue + c.tramo && b < 8) b *= 2
        if (16 * b < c.sigue + c.tramo) return decir("El patrón ya tiene 8 compases")
        marcar()
        val en = c.sigue
        cambiar { p -> Patron(b, p.visibles.map { it.copy(elegida = false) } + c.notas.map { it.copy(id = id(), inicio = it.inicio + en, elegida = true) }) }
        c.sigue += c.tramo; desde = min(en, 16 * (b - min(zoom, b)))
        if (b != antes) decir("El patrón ahora tiene $b compases")
    }
    fun cambiarIman() {
        iman = !iman
        if (!iman) return decir("Notas libres, sin rejilla")
        val k = paso
        if (patron.notas.any { it.elegida && it.inicio % k != 0f }) { marcar(); notas { l -> l.map { if (it.elegida) it.copy(inicio = (it.inicio / k).roundToInt() * k) else it } }; decir("Notas alineadas a la rejilla") }
    }

    // Transporte
    fun tocar() { if (sonando) parar() else { enviarPatron(); motor.tocar(); sonando = true } }
    fun parar() { if (sonando) motor.detener(); sonando = false; posicion = -1.0; tomadas.clear() }
    fun ponerTempo(v: Int) { tempo = v.coerceIn(60, 200); motor.tempo(tempo.toFloat()) }
    fun cambiarMetronomo() { metronomo = !metronomo; motor.metronomo(metronomo, volMetro) }
    fun ponerVolMetro(v: Float) { volMetro = v.coerceIn(0f, 1f); motor.metronomo(metronomo, volMetro) }
    fun ponerShuffle(v: Float, s: Boolean = shuffle16) { shuffle = v.coerceIn(0f, 1f); shuffle16 = s; motor.shuffle(shuffle, s) }
    private val toques = ArrayDeque<Long>()
    fun marcarTempo(ms: Long) {
        while (toques.isNotEmpty() && (ms - toques.last() > 2000 || toques.size > 7)) if (ms - toques.last() > 2000) toques.clear() else toques.removeFirst()
        toques.addLast(ms)
        if (toques.size > 1) ponerTempo((60000.0 * (toques.size - 1) / max(1, toques.last() - toques.first())).roundToInt())
    }

    // Controlador
    fun conexion(nombres: List<String>, seFue: Boolean) {
        controladores = nombres
        if (seFue) callar()
        decir(if (seFue) "Controlador desconectado" else "${nombres.last()} conectado")
    }
    /** Apaga todas las notas, por ejemplo si se desconecta el controlador con una tecla abajo. */
    fun callar() { motor.silencio(); teclas = emptySet() }
    fun modoAsignar() { asignando = !asignando; esperando = null; motor.aprender(-1); if (asignando) { vista = Vista.ACIDA; editando = false } }
    fun esperar(p: P) { esperando = p; motor.aprender(p.ordinal) }
    fun soltar(cc: Int) { controles = controles - cc; motor.asignar(cc, -1); guardar() }

    fun elegirApi(v: Int) { api = v; sistema.audio(v); guardar() }

    private val lector = DoubleArray(5 * 64)
    private val tomadas = HashMap<Int, Pair<Double, Float>>()
    private var cuadro = 0

    /** Una vez por cuadro de pantalla: trae del motor lo que cambió. */
    fun latido() {
        val n = motor.eventos(lector)
        for (i in 0 until n) {
            val a = lector[i * 5 + 1].toInt(); val b = lector[i * 5 + 2].toFloat(); val pos = lector[i * 5 + 3]; val p = P.entries.getOrNull(lector[i * 5 + 4].toInt())
            when (lector[i * 5].toInt()) {
                1 -> { teclas = teclas + a; if (grabando && pos >= 0) tomadas[a] = pos to b }
                2 -> { teclas = teclas - a; tomadas.remove(a)?.let { (en, f) -> if (pos >= 0) grabar(a, en, pos, f) } }
                3 -> { ultimoControl = a to b; if (p != null) { valores = valores + (p to b); pantalla = p.nombre + "  " + (b * 100).roundToInt() } }
                4 -> if (p != null) { controles = controles.filterValues { it != p } + (a to p); esperando = null; guardar(); decir("${p.nombre} quedó en el control $a") }
                5 -> tomadas.clear()
            }
        }
        posicion = if (sonando) motor.posicion() else -1.0
        nivel = motor.nivel()
        if (cuadro++ % 45 == 0) { audio = sistema.estadoAudio(); carga = motor.carga() }
        if (cuadro % 1800 == 0) guardar()
    }

    private fun grabar(altura: Int, en: Double, fin: Double, fuerza: Float) {
        val total = patron.pasos; val k = paso.toDouble()
        val ini = ((en / k).roundToInt() * k % total).toFloat()
        val largo = max(k, ((fin - en) / k).roundToInt() * k).toFloat()
        marcar(); notas { it + nueva(ini, altura, min(largo, total - ini), fuerza) }
    }

    companion object { const val SESION = "sesion.json" }
}
