package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Vista { MAQUINA, GRABACIONES, PRESETS, AGREGAR, EFECTOS, MEZCLA, MASTER, CANCION, MIDI, MENU, ABRIR, EXPORTAR, ACTUALIZAR, SKINS }
/** Los cuadros que se abren sobre la pantalla. */
enum class Cuadrito { COMPAS, ESCALA, NOMBRE, ESTILOS, SECCION, RESPALDO }

/**
 * Todo el estado de la app. La interfaz solo lo dibuja. El proyecto es inmutable: cada
 * cambio pone uno nuevo y [sincronizar] le manda al motor solo lo que cambió.
 */
class Estudio(val motor: Motor, private val sistema: Sistema) {
    private var ids = 0
    fun id() = ++ids

    var p by mutableStateOf(Proyecto()); private set
    private var enMotor: Proyecto? = null
    val muestras = Muestrario(this, sistema)
    val teclado = Teclas(this)
    val skins = Skins(this, sistema)
    val secciones = Secciones(this)
    val respaldo = Respaldo(this, sistema)
    /** Con qué fuerza sonó por última vez cada golpe de Pulso. */
    val fuerzas = FloatArray(8)

    var vista by mutableStateOf(Vista.MAQUINA)
    var editando by mutableStateOf(false); private set
    var eligiendoPatron by mutableStateOf(false)
    var cuadrito by mutableStateOf<Cuadrito?>(null)
    /** Máquina y lugar para los que se está eligiendo un efecto. */
    var eligiendoEfecto by mutableStateOf<Pair<Int, Int>?>(null)

    /** Hasta dónde se deslizó cada lista. Lo llena la interfaz. */
    val lugares = HashMap<String, Any>()
    private var antesDelMenu = Vista.MAQUINA
    /** El mismo botón abre el menú y vuelve a lo que había. */
    fun alternarMenu() { if (vista == Vista.MENU) return cerrarMenu(); if (vista != Vista.ABRIR && vista != Vista.EXPORTAR && vista != Vista.ACTUALIZAR && vista != Vista.SKINS) antesDelMenu = vista; vista = Vista.MENU }
    fun cerrarMenu() { vista = antesDelMenu }

    // Algunos teléfonos se quedan con los toques de tres dedos, para capturar o dividir la pantalla.
    /** Cuántos dedos tocan notas en la pantalla. */
    var dedos = 0
    var avisoDeGestos by mutableStateOf(false); private set
    private var avisado = false
    fun toqueCortado() { if (!avisado && sistema.leer(GESTOS) == null) { avisado = true; avisoDeGestos = true } }
    fun cerrarAvisoDeGestos(ajustes: Boolean = false, nuncaMas: Boolean = false) { avisoDeGestos = false; if (nuncaMas) sistema.escribir(GESTOS, "no"); if (ajustes) sistema.abrirAjustes() }
    var mensaje by mutableStateOf("")
    var mensajeN by mutableIntStateOf(0)
    var pantalla by mutableStateOf<String?>(null)

    val pista get() = p.pista
    var propios by mutableStateOf(emptyList<Preset>()); private set
    var canciones by mutableStateOf(emptyList<String>()); private set

    var metronomo by mutableStateOf(false); private set
    var volMetro by mutableFloatStateOf(.5f); private set
    var sonando by mutableStateOf(false); private set
    var grabando by mutableStateOf(false)
    var posicion by mutableStateOf(-1.0); private set
    var nivel by mutableFloatStateOf(0f); private set
    val niveles = FloatArray(PISTAS * 3 + 3).also { it[it.size - 1] = -70f }
    /** Cuánto se oye la salida, en LUFS. */
    val sonoridad get() = niveles[niveles.size - 1]
    private val vivos = Array(PISTAS) { FloatArray(PARAMS) }
    private var automatizados by mutableStateOf(emptyMap<Int, Set<Int>>())
    /** Cambia cuando cambian los niveles, para redibujar los medidores. */
    var pulso by mutableIntStateOf(0); private set

    var controladores by mutableStateOf(emptyList<String>()); private set
    /** Número de control a destino (pista * 64 + parámetro). */
    var controles by mutableStateOf(emptyMap<Int, Int>()); private set
    var asignando by mutableStateOf(false); private set
    var esperando by mutableStateOf<Int?>(null); private set
    var ultimoControl by mutableStateOf<Pair<Int, Float>?>(null); private set
    var teclas by mutableStateOf(emptySet<Int>()); private set

    var api by mutableIntStateOf(0); private set
    var audio by mutableStateOf(""); private set
    var carga by mutableFloatStateOf(0f); private set
    val version get() = sistema.version
    val salidas get() = sistema.salidas
    val comparte get() = sistema.comparte

    // Editor de patrones
    var largoNota by mutableFloatStateOf(1f)
    var iman by mutableStateOf(true); private set
    var eligiendo by mutableStateOf(false)
    /** Al elegir arrastrando, si toma todas las notas de ese tiempo, estén o no a la vista. */
    var porTiempo by mutableStateOf(false)
    var desde by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(1)
    var baseEditor by mutableIntStateOf(36)
    val paso get() = if (!iman) .0625f else if (largoNota < 1) .5f else 1f
    val patron get() = pista.patron
    /** Qué se edita bajo la rejilla: null es la fuerza de las notas; si no, un parámetro. */
    var carril by mutableStateOf<Int?>(null)
    var eligiendoCarril by mutableStateOf(false)

    /** Dónde quedó el editor en cada patrón: su comienzo y su nota más baja. */
    private val editor = HashMap<String, Pair<Int, Int>>()

    // Canción
    var verDesde by mutableIntStateOf(0)
    var verCompases by mutableIntStateOf(16)
    var partir by mutableIntStateOf(0)
    /** Si la regla elige los compases que se van a insertar o quitar. */
    var ajustando by mutableStateOf(false)

    var idiomaElegido by mutableStateOf(""); private set
    /** Si se busca una versión nueva al abrir. */
    var avisar by mutableStateOf(true); private set

    private val historia = ArrayDeque<Proyecto>()
    var hayDeshacer by mutableStateOf(false); private set
    private val futuro = ArrayDeque<Proyecto>()
    var hayRehacer by mutableStateOf(false); private set

    /** Si la app no tenía nada guardado al partir. */
    var primeraVez = false; private set

    init {
        val vieja = sistema.leer(VIEJA)
        val a = (sistema.leer(AJUSTES) ?: vieja)?.let(Archivos::ajustes) ?: Archivos.Ajustes()
        teclado.idioma = sistema.idioma; Idioma.poner(a.idioma.ifEmpty { sistema.idioma }); idiomaElegido = a.idioma; avisar = a.avisar; api = a.api; volMetro = a.volMetro; controles = a.controles; propios = a.propios; muestras.leerLista()
        motor.metronomo(false, volMetro)
        controles.forEach { (cc, d) -> motor.asignar(cc, d / PARAMS, d % PARAMS) }
        primeraVez = sistema.leer(SESION) == null && vieja == null
        val n = (sistema.leer(SESION) ?: vieja)?.let { Archivos.cancion(it, ::id) } ?: muestra(::id)
        partir = n.zona?.first?.takeIf { n.cancion && n.repetir } ?: 0
        poner(n)
        ajustarVista(); skins.leer(a.skin)
    }

    fun guardar() {
        sistema.escribir(SESION, Archivos.cancion(p))
        sistema.escribir(AJUSTES, Archivos.ajustes(Archivos.Ajustes(idiomaElegido, api, volMetro, controles, propios, avisar, skins.id)))
    }

    fun decir(t: String, vararg a: Any?) { mensaje = tr(t, *a); mensajeN++ }

    // El motor sigue al proyecto
    internal fun poner(q0: Proyecto) {
        val n = q0.medido()
        val antes = p.pistas; val q = antes.find { it.id == p.sel }
        p = n; sincronizar()
        if (q != null && (pista.id != q.id || pista.tipo != q.tipo)) { editandoFormula = false; editandoLetra = false; editandoTrama = false; lugar = 0; muestras.olvidar() }
        if (q != null && (pista.id != q.id || pista.formulas != q.formulas)) errorFormula = null
        if (antes !== n.pistas) automatizados = n.pistas.mapNotNull { q -> q.automatizados.takeIf { it.isNotEmpty() }?.let { q.id to it } }.toMap()
    }

    private fun sincronizar() { enviar(motor, p, enMotor) { t, g -> muestras.pedir(motor, t, g) }; enMotor = p }

    // Deshacer
    fun marcar() {
        futuro.clear(); hayRehacer = false
        if (historia.lastOrNull() === p) return
        historia.addLast(p)
        if (historia.size > 80) historia.removeFirst()
        hayDeshacer = true
    }
    fun deshacer() {
        // Lo que se marcó pero al final no cambió no cuenta como un paso.
        while (historia.isNotEmpty() && historia.last() == p) historia.removeLast()
        val f = historia.removeLastOrNull(); hayDeshacer = historia.isNotEmpty()
        if (f == null) return decir("No hay nada que deshacer")
        futuro.addLast(p); hayRehacer = true
        volver(f)
    }
    fun rehacer() {
        val f = futuro.removeLastOrNull() ?: return decir("No hay nada que rehacer")
        hayRehacer = futuro.isNotEmpty()
        historia.addLast(p); hayDeshacer = true
        volver(f)
    }
    private fun volver(f: Proyecto) {
        val sel = if (f.pistas.any { it.id == p.sel }) p.sel else f.sel; val antes = p.sel to pista.actual
        poner(f.copy(sel = sel)); if (antes != p.sel to pista.actual) desde = 0; pantalla = null
    }

    // Máquinas
    fun elegirPista(i: Int) {
        if (i != p.sel) { recordar(); callar(); if (p.pistas.find { it.id == i }?.tipo != pista.tipo) carril = null; poner(p.copy(sel = i)); desde = 0; pantalla = null; ajustarVista() }
        vista = Vista.MAQUINA; eligiendoPatron = false
    }
    /** Devuelve false si ya no caben más. */
    fun agregar(t: Tipo): Boolean {
        val libre = (0 until PISTAS).firstOrNull { i -> p.pistas.none { it.id == i } } ?: return false.also { decir("Ya hay 14 máquinas, el máximo") }
        marcar(); recordar()
        val n = nombreLibre(t.nombre)
        poner(p.copy(pistas = p.pistas + Pista(libre, t, n), sel = libre)); editando = false; vista = Vista.MAQUINA; ajustarVista(); decir("{0} agregada", n)
        return true
    }
    private fun nombreLibre(base: String): String { var n = base; var k = 2; while (p.pistas.any { it.nombre == n }) n = "$base ${k++}"; return n }
    fun renombrar(n: String) { val x = n.filter { it >= ' ' }.take(24); if (x != pista.nombre) poner(p.cambiar(p.sel) { it.copy(nombre = x) }) }
    /** Al terminar de escribir: una máquina no se queda sin nombre. */
    fun cerrarNombre() { val x = Archivos.limpiar(pista.nombre); if (x != pista.nombre || x.isEmpty()) renombrar(x.ifEmpty { nombreLibre(pista.tipo.nombre) }) }
    /** Si lo que se toque en el Rack reemplaza a la máquina elegida en vez de agregarse. */
    var reemplazando by mutableStateOf(false)
    /** Otra máquina en el mismo lugar: quedan los patrones, la canción y la mezcla. */
    fun reemplazar(t: Tipo) {
        val x = pista; reemplazando = false
        marcar(); callar()
        val suyo = x.nombre != x.tipo.nombre && !Regex(Regex.escape(x.tipo.nombre) + " \\d+").matches(x.nombre)
        val q = Pista(x.id, t, if (suyo) x.nombre else if (t == x.tipo) x.nombre else nombreLibre(t.nombre), actual = x.actual, clips = x.clips, solo = x.solo,
            patrones = x.patrones.mapValues { (_, y) -> y.copy(curvas = y.curvas.filterKeys { it >= CANAL }, letra = null) }).con((CANAL until PARAMS).associateWith { x.valores[it] })
        // Los controles que manejaban sus perillas ya no significan nada.
        controles.filterValues { it / PARAMS == x.id && it % PARAMS < CANAL }.keys.forEach { cc -> controles = controles - cc; motor.asignar(cc, 0, -1) }
        carril = null; editor.keys.removeAll { it.startsWith("${x.id}/") }
        poner(p.cambiar(x.id) { q }); ajustarVista(); decir("{0} quedó en el lugar de {1}", tr(q.nombre), tr(x.nombre))
    }
    /** Una copia con su sonido, su mezcla y sus patrones, al lado de la original. No entra en la canción: sonaría dos veces lo mismo. */
    fun duplicarPista() {
        val libre = (0 until PISTAS).firstOrNull { i -> p.pistas.none { it.id == i } } ?: return decir("Ya hay 14 máquinas, el máximo")
        val x = pista; marcar(); recordar()
        val n = nombreLibre(x.nombre.replace(Regex(" \\d+$"), "").take(21).trim().ifEmpty { x.tipo.nombre })
        val q = x.copy(id = libre, nombre = n, clips = emptyList(), solo = false, patrones = x.patrones.mapValues { (_, y) -> y.copy(notas = y.notas.map { it.copy(id = id()) }) })
        poner(p.copy(pistas = p.pistas.toMutableList().also { it.add(it.indexOf(x) + 1, q) }, sel = libre)); ajustarVista(); decir("{0} es una copia de {1}", tr(n), tr(x.nombre))
    }
    fun quitarPista() {
        if (p.pistas.size < 2) return decir("Debe quedar al menos una máquina")
        marcar(); callar()
        val x = pista; val i = p.pistas.indexOf(x); val l = p.pistas - x; editor.keys.removeAll { it.startsWith("${x.id}/") }
        poner(p.copy(pistas = l, sel = l[min(i, l.lastIndex)].id)); ajustarVista(); decir("{0} salió del rack. Puedes deshacer", tr(x.nombre))
    }
    fun moverPista(d: Int) {
        val i = p.pistas.indexOf(pista); val j = i + d
        if (j !in p.pistas.indices) return
        marcar(); poner(p.copy(pistas = p.pistas.toMutableList().also { val x = it.removeAt(i); it.add(j, x) }))
    }
    /** Con otras en Solo, tocar la M de una que no suena la suma a ellas, y la de una que suena la saca. Lo que se silenció a mano queda guardado para cuando no haya ninguna en Solo. */
    fun mudo(i: Int) {
        marcar(); val unica = p.pistas.count { it.solo } == 1; val hay = p.haySolo
        poner(p.cambiar(i) { if (!hay) it.con(Ca.MUDO, if (it.mudo) 0f else 1f) else if (it.solo && unica) it.copy(solo = false).con(Ca.MUDO, 1f) else it.copy(solo = !it.solo) })
    }
    /** Cómo se ve su M: 0 apagada, 1 callada porque hay otras en Solo, 2 en silencio a mano. */
    fun silencio(q: Pista) = if (p.haySolo) (if (q.solo) 0 else if (q.mudo) 2 else 1) else if (q.mudo) 2 else 0
    fun solo(i: Int) { marcar(); poner(p.cambiar(i) { it.copy(solo = !it.solo) }) }

    // Parámetros
    fun valor(pista: Int, i: Int) = if (pista == MASTER) p.master[i] else p.pistas.find { it.id == pista }?.valores?.get(i) ?: 0f
    fun automatizado(pista: Int, i: Int) = automatizados[pista]?.contains(i) == true
    /** El valor como suena: si una curva lo mueve, sigue a la curva. */
    fun vivo(pista: Int, i: Int): Float { if (sonando && pista != MASTER && automatizado(pista, i)) { pulso; return vivos[pista][i] }; return valor(pista, i) }
    fun param(pista: Int, par: Par, v: Float) {
        val x = v.coerceIn(0f, 1f)
        poner(conMovimiento(conValor(p, pista, par.i, x), pista, par.i, x, motor.posicion()))
        pantalla = (if (vista == Vista.MEZCLA && pista != MASTER) tr(p.pistas.find { it.id == pista }?.nombre ?: "") + " · " else "") + (if (esEfecto(pista, par.i)) nombreDeEfecto(pista, par.i - primerEfecto(pista)) else tr(nombreDe(pista, par))) + "  " + (lectura(pista, par.i, x) ?: if (par.centrado || perillaDe(pista, par.i)?.centrada == true) firmado(x) else "${(x * 100).roundToInt()}")
    }
    fun perillaDe(pista: Int, i: Int) = if (pista == MASTER) null else p.pistas.find { it.id == pista }?.montaje?.perilla(i)
    private fun nombreDe(pista: Int, par: Par) = perillaDe(pista, par.i)?.nombre ?: par.nombre
    // Con Grabar encendido, mover una perilla escribe su curva en el patrón que suena.
    private val movidas = HashMap<Int, Float>()
    fun soltarPerilla() { pantalla = null; movidas.clear() }
    private fun conMovimiento(q: Proyecto, pista: Int, i: Int, v: Float, pos: Double): Proyecto {
        if (!grabando || !sonando || q.cancion || pista == MASTER || pos < 0) return q
        val d = pista * PARAMS + i
        return q.cambiar(pista) { t ->
            val total = t.patron.pasos; val x = (floor(pos * 4) / 4 % total).toFloat(); val a = movidas[d]
            movidas[d] = x
            // Lo que había entre el movimiento anterior y este se reemplaza.
            val seguido = a != null && (if (x >= a) x - a else x + total - a) <= 2
            val l = t.patron.curvas[i].orEmpty().filterNot { c -> c.paso == x || (seguido && (if (x >= a!!) c.paso > a && c.paso <= x else c.paso > a || c.paso <= x)) }
            t.copy(patrones = t.patrones + (t.actual to t.patron.copy(curvas = t.patron.curvas + (i to (l + Punto(x, v)).sortedBy { it.paso }))))
        }
    }
    /** Dibuja a mano un tramo de la curva, con un punto cada medio paso. */
    fun trazar(i: Int, a: Float, va: Float, b: Float, vb: Float) = cambiar { q ->
        val (x0, v0, x1) = if (a <= b) Triple(a, va, b) else Triple(b, vb, a); val v1 = if (a <= b) vb else va
        val k0 = (x0 * 2).roundToInt().coerceIn(0, q.pasos * 2 - 1); val k1 = (x1 * 2).roundToInt().coerceIn(k0, q.pasos * 2 - 1)
        val nuevos = (k0..k1).map { k -> Punto(k / 2f, (if (k1 == k0) vb else v0 + (v1 - v0) * (k - k0) / (k1 - k0)).coerceIn(0f, 1f)) }
        q.copy(curvas = q.curvas + (i to (q.curvas[i].orEmpty().filterNot { it.paso >= k0 / 2f - .24f && it.paso <= k1 / 2f + .24f } + nuevos).sortedBy { it.paso }))
    }
    fun borrarCurva(i: Int) { marcar(); cambiar { it.copy(curvas = it.curvas - i) }; decir("Curva borrada") }
    private fun nombreDeEfecto(pista: Int, j: Int): String { val x = EFECTOS.getOrNull(efecto(pista, j / POR_EFECTO) - 1) ?: return tr("Efecto"); return tr(x.nombre) + (x.perillas.getOrNull(j % POR_EFECTO - 1)?.let { ": " + tr(it.nombre) } ?: "") }
    private fun deMaquina(q: Pista, i: Int): String { val x = q.montaje?.perilla(i) ?: return if (q.tipo == Tipo.PULSO) tr(q.golpes[i / 4]) + ": " + tr(q.tipo.params[i].nombre) else deMaquina(q.tipo, i); return tr(q.montaje.modulo(i / POR_LUGAR)!!.nombre) + " ${i / POR_LUGAR + 1}: " + tr(x.nombre) }
    private fun deMaquina(t: Tipo, i: Int): String = when (t) { Tipo.PULSO -> tr(GOLPES[i / 4]) + ": "; Tipo.COBRE -> if (i < 16) tr("Operador {0}", i / 4 + 1) + ": " else ""; else -> "" } + tr(t.params[i].nombre) + if ((t == Tipo.VELO && i < 16) || (t == Tipo.GIRO && i < 9)) " ${i + 1}" else ""
    fun nombreParam(i: Int): String = if (esEfecto(p.sel, i)) nombreDeEfecto(p.sel, i - Ca.EFECTO) else if (i >= CANAL) tr("Mezcla") + ": " + tr(Mezcla.canal[i - CANAL].nombre) else deMaquina(pista, i)
    /** Lo que se lee al mover una perilla por pasos. */
    private fun lectura(pista: Int, i: Int, v: Float): String? {
        val base = primerEfecto(pista)
        if (if (pista == MASTER) i == Ma.VOLUMEN else i == Ca.VOLUMEN) return decibeles(if (pista == MASTER) v * v * 1.4f else (v / .75f).let { it * it })
        if (pista != MASTER && i == Ca.LADO) return ((v - .5f) * 200).roundToInt().let { if (it == 0) tr("Centro") else if (it < 0) tr("Izquierda {0}", -it) else tr("Derecha {0}", it) }
        if (pista == MASTER && i == Ma.FRECUENCIA) return (200 * 30.0.pow(v.toDouble())).let { if (it < 995) "${(it / 10).roundToInt() * 10} Hz" else "${(it / 100).roundToInt() / 10.0} kHz" }
        if (esEfecto(pista, i)) { val j = i - base; val q = EFECTOS.getOrNull(efecto(pista, j / POR_EFECTO) - 1)?.perillas?.getOrNull(j % POR_EFECTO - 1)?.lectura ?: return null; return tr(q[(v * (q.size - 1)).roundToInt()]) }
        return if (pista == MASTER || i >= CANAL) null else p.pistas.find { it.id == pista }?.let { q -> q.montaje?.perilla(i)?.leer(v)?.let { tr(it) } ?: q.tipo.lectura(i, v) }
    }

    // Efectos
    fun primerEfecto(pista: Int) = if (pista == MASTER) Ma.EFECTO else Ca.EFECTO
    private fun esEfecto(pista: Int, i: Int) = i - primerEfecto(pista) in 0 until 2 * POR_EFECTO
    fun efecto(pista: Int, k: Int) = (valor(pista, primerEfecto(pista) + k * POR_EFECTO) * 100).roundToInt()
    fun encendido(pista: Int, k: Int) = valor(pista, primerEfecto(pista) + k * POR_EFECTO + 5) > .5f
    fun ponerEfecto(pista: Int, k: Int, n: Int) {
        marcar(); val i = primerEfecto(pista) + k * POR_EFECTO; var q = conValor(p, pista, i, n / 100f)
        EFECTOS.getOrNull(n - 1)?.perillas?.forEachIndexed { j, x -> q = conValor(q, pista, i + 1 + j, x.inicial) }
        poner(conValor(q, pista, i + 5, 1f))
    }
    fun encenderEfecto(pista: Int, k: Int) { marcar(); poner(conValor(p, pista, primerEfecto(pista) + k * POR_EFECTO + 5, if (encendido(pista, k)) 0f else 1f)) }

    val limitador get() = p.master[Ma.LIMITADOR] > .5f
    /** El sonido de un toque que está puesto, o -1. */
    val unToque get() = UnToque.lista.indexOfFirst { t -> t.valores.all { (i, v) -> kotlin.math.abs(p.master[i] - v) < .001f } }
    fun ponerUnToque(i: Int) {
        val t = UnToque.lista[i]; if (unToque == i) return
        marcar(); poner(t.valores.entries.fold(p) { q, (k, v) -> conValor(q, MASTER, k, v) }); decir(tr("Máster: {0}. Deshacer lo quita", tr(t.nombre)))
    }
    fun cambiarLimitador() { marcar(); poner(conValor(p, MASTER, Ma.LIMITADOR, if (limitador) 0f else 1f)); decir(if (limitador) "Limitador encendido" else "Limitador apagado") }

    /** Una ganancia, como se lee en una mesa. */
    fun decibeles(g: Float): String {
        if (g < .0005f) return "−∞ dB"
        val d = (200 * kotlin.math.log10(g)).roundToInt(); val n = kotlin.math.abs(d)
        return (if (d > 0) "+" else if (d < 0) "−" else "") + "${n / 10}" + (if (Idioma.codigo == "en") "." else ",") + "${n % 10} dB"
    }
    private fun conValor(q: Proyecto, pista: Int, i: Int, v: Float) = if (pista == MASTER) q.copy(master = q.master.toMutableList().also { it[i] = v }) else q.cambiar(pista) { it.con(i, v) }
    private fun firmado(x: Float) = ((x - .5f) * 24).roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
    fun cambiarOnda(i: Int) { marcar(); val o = (onda(i) + 1) % 4; poner(p.cambiar(p.sel) { it.con(i, o / 3f) }) }
    fun onda(i: Int) = (pista.valores[i] * 3).roundToInt()

    // Fórmulas de Píxel
    var editandoFormula by mutableStateOf(false)
    /** Cuál de las dos no se entiende, y desde qué letra. */
    var errorFormula by mutableStateOf<Pair<Int, Int>?>(null); private set
    /** Se guarda solo lo que el motor entiende. Mientras no se entienda, sigue sonando lo anterior. */
    fun ponerFormulas(una: String, otra: String) {
        val r = motor.formulas(p.sel, una, otra)
        errorFormula = if (r < 0) null else r / 1000 to r % 1000
        if (r < 0 && pista.formulas != una to otra) { marcar(); poner(p.cambiar(p.sel) { it.copy(formulas = una to otra) }) }
    }

    // Letra de Verbo
    var editandoLetra by mutableStateOf(false)
    /** Si lo que se escribe es solo para el patrón que está puesto. */
    val letraPropia get() = patron.letra != null
    val letra get() = pista.letraDe(pista.actual)
    fun silabas(t: String) = motor.silabas(t)
    fun ponerLetra(t: String) {
        val l = Canto.limpiar(t); if (l == letra) return
        marcar(); poner(if (letraPropia) p.cambiar(p.sel) { x -> x.copy(patrones = x.patrones + (x.actual to x.patron.copy(letra = l))) } else p.cambiar(p.sel) { it.copy(letra = l) })
    }
    fun apartarLetra(si: Boolean) { if (si == letraPropia) return; marcar(); poner(p.cambiar(p.sel) { x -> x.copy(patrones = x.patrones + (x.actual to x.patron.copy(letra = if (si) x.letra else null))) }) }
    /** Lo que dice cada nota del patrón que se ve, para mostrarlo en ella. */
    fun dichas(): Map<Int, String> {
        if (pista.tipo != Tipo.VERBO || pista.valores[Vb.FUENTE] > .25f || pista.valores[Vb.MODO] > .5f) return emptyMap()
        val l = silabas(letra); if (l.isEmpty()) return emptyMap(); val n = patron.visibles; val t = Canto.turnos(n)
        return n.indices.associate { n[it].id to l[t[it] % l.size] }
    }

    // Trama
    /** Dónde está la cámara frontal, si la pantalla la tiene a un lado. */
    var camara by mutableStateOf<Camara?>(null)
    var editandoTrama by mutableStateOf(false)
    /** El módulo cuyas perillas se ven. */
    var lugar by mutableIntStateOf(0)
    private fun montar(f: (Montaje) -> Montaje, valores: Map<Int, Float> = emptyMap()) {
        val antes = pista.montaje ?: return; val m = f(antes); if (m == antes && valores.isEmpty()) return
        marcar(); poner(p.cambiar(p.sel) { it.con(valores).copy(montaje = m) })
    }
    /** Las curvas y controles de un lugar que cambia de módulo ya no significan nada. */
    fun ponerModulo(i: Int, n: Int) {
        val m = MODULOS.getOrNull(n); val suyas = i * POR_LUGAR until (i + 1) * POR_LUGAR
        montar({ it.poner(i, n) }, suyas.associateWith { m?.perillas?.getOrNull(it % POR_LUGAR)?.inicial ?: .5f })
        poner(p.cambiar(p.sel) { x -> if (x.automatizados.none { it in suyas }) x else x.copy(patrones = x.patrones.mapValues { (_, q) -> q.copy(curvas = q.curvas - suyas.toSet()) }) })
        if (carril in suyas) carril = null
        lugar = i
    }
    /** Une una salida con una entrada, o la deja libre con -1. */
    fun unir(destino: Int, entrada: Int, origen: Int) = montar({ it.unir(destino, entrada, origen) })
    /** Lleva un cable de una entrada a otra, en un solo paso de deshacer. */
    fun mudar(entrada: Int, a: Int) = montar({ val o = it.cables[entrada]; it.unir(entrada / 4, entrada % 4, -1).unir(a / 4, a % 4, o) })
    /** Dos módulos cambian de lugar con sus cables, perillas y curvas: suena igual. */
    fun permutar(a: Int, b: Int) {
        fun va(i: Int) = if (i >= LUGARES * POR_LUGAR) i else (i / POR_LUGAR).let { if (it == a) b else if (it == b) a else it } * POR_LUGAR + i % POR_LUGAR
        val x = pista; marcar()
        poner(p.cambiar(p.sel) { q -> q.con((0 until LUGARES * POR_LUGAR).associateWith { x.valores[va(it)] }).copy(montaje = q.montaje?.permutar(a, b), patrones = q.patrones.mapValues { (_, r) -> r.copy(curvas = r.curvas.mapKeys { va(it.key) }) }) }); lugar = b
    }

    // Presets
    fun presets(t: Tipo) = Fabrica.de(t) + propios.filter { it.tipo == t }
    fun cargar(q: Preset) {
        marcar()
        // El teclado va al registro del instrumento, salvo que ya se haya corrido a mano.
        val octava = if (pista.tipo == Tipo.CINTA && pista.octava == Fabrica.octava(pista.grabaciones)) Fabrica.octava(q.grabaciones) else pista.octava
        poner(p.cambiar(p.sel) { it.con(q.todos()).copy(preset = q.nombre, formulas = q.formulas, montaje = q.montaje, grabaciones = q.grabaciones ?: it.grabaciones.takeIf { _ -> it.tipo == Tipo.VERBO }, letra = q.letra ?: it.letra, octava = octava) }); pantalla = null; muestras.elegir(0)
    }
    fun presetVecino(d: Int) { val l = presets(pista.tipo); val i = l.indexOfFirst { it.nombre == pista.preset }; cargar(l[if (i < 0) 0 else (i + d + l.size) % l.size]) }
    private fun actual() = Preset(pista.tipo, pista.preset, pista.tipo.params.associate { it.i to pista.valores[it.i] }, pista.formulas, pista.grabaciones, pista.letra.takeIf { pista.tipo == Tipo.VERBO }, pista.montaje)
    fun guardarPreset(nombre: String) {
        val n = Archivos.limpiar(nombre); val t = pista.tipo
        if (n.isEmpty()) return decir("Escribe un nombre para el preset")
        if (Fabrica.de(t).any { it.nombre.equals(n, true) }) return decir("Ese nombre es de un preset de fábrica")
        val mismo = { q: Preset -> q.tipo == t && q.nombre.equals(n, true) }
        val existia = propios.any(mismo)
        propios = propios.filterNot(mismo) + actual().copy(nombre = n)
        poner(p.cambiar(p.sel) { it.copy(preset = n) }); guardar(); decir(if (existia) "{0} actualizado" else "{0} guardado", n)
    }
    /** Agrega los que no estén ya, con otro nombre si se repite. Devuelve cuántos. */
    internal fun sumarPresets(l: List<Preset>): Int {
        var van = 0
        for (q in l) { if (q in propios) continue; var n = q.nombre; var i = 2; while (presets(q.tipo).any { it.nombre.equals(n, true) }) n = "${q.nombre.take(21)} ${i++}"; propios = propios + q.copy(nombre = n); van++ }
        return van
    }
    fun borrarPreset(q: Preset) { propios = propios - q; guardar(); decir("{0} borrado", q.nombre) }
    private fun texto(nombre: String, compartir: Boolean, dentro: String, t: String, g: List<Grabaciones?>) = sistema.entregar(nombre, compartir) { salida -> muestras.conGrabaciones(dentro, t, g).let { salida(it, it.size) }; true }
    fun entregarPreset(compartir: Boolean) = actual().let { texto(Archivos.nombreDe(it.nombre, Archivos.PRESET), compartir, PRESET, Archivos.preset(it), listOf(it.grabaciones)) }

    // Archivos
    fun importar() = sistema.importar()
    /** Uno o varios archivos elegidos juntos. */
    fun recibir(l: List<Archivo>) { if (l.size == 1) recibir(l[0].nombre, l[0].bytes) else if (l.any { it.nombre.endsWith(".sfz", true) || muestras.esSonido(it) }) muestras.recibir(l) else l.firstOrNull()?.let { recibir(it.nombre, it.bytes) } }
    /** Recibe un MIDI, una canción, un preset, un sonido o un ZIP, y decide según el contenido. */
    fun recibir(nombre: String, b: ByteArray) {
        if (Skins.esImagen(b)) return skins.recibirFoto(b)
        if (Midi.esMidi(b)) {
            val r = runCatching { Midi.leer(b, nombre, ::id) }.getOrNull() ?: return decir("Ese archivo MIDI no tiene notas que se puedan leer")
            abrirProyecto(r.proyecto); vista = Vista.CANCION
            val n = r.proyecto.pistas.size
            return decir((listOf(tr("Máquinas: {0}. Compases: {1}", n, r.proyecto.compases)) + r.avisos).joinToString(". "))
        }
        if (b.size > 4 && b[0].toInt() == 'P'.code && b[1].toInt() == 'K'.code) return recibirPaquete(b)
        if (nombre.endsWith(".sfz", true) || muestras.esSonido(Archivo(nombre, b))) return muestras.recibir(listOf(Archivo(nombre, b)))
        if (!recibirTexto(b.decodeToString())) decir("No es un archivo que AuroraLab pueda abrir")
    }
    private fun recibirTexto(t: String): Boolean {
        if (skins.recibir(t)) return true
        Archivos.preset(t)?.let { recibirPreset(it); return true }
        val q = Archivos.cancion(t, ::id) ?: return false
        abrirProyecto(q); vista = if (q.cancion) Vista.CANCION else Vista.MAQUINA; decir("{0} abierta", q.nombre.ifEmpty { tr("Canción") })
        return true
    }
    /** Una canción o un preset con sus grabaciones, un instrumento SFZ con sus sonidos, o varios sonidos juntos. */
    private fun recibirPaquete(b: ByteArray) {
        var l: List<Archivo>? = null; var nuevas = emptyList<Muestrario.Guardada>(); var hecho: Respaldo.Hecho? = null
        sistema.enFondo({
            l = sistema.desempaquetar(b)?.also { x ->
                if (x.any { it.nombre == Respaldo.MARCA && Archivos.esRespaldo(it.bytes.decodeToString()) }) { hecho = respaldo.escribir(x); return@also }
                x.firstOrNull { it.nombre == CANCION || it.nombre == PRESET }?.let { f ->
                    val t = f.bytes.decodeToString(); val g = Archivos.preset(t)?.let { listOf(it.grabaciones) } ?: Archivos.cancion(t) { 0 }?.pistas?.map { it.grabaciones }.orEmpty()
                    nuevas = muestras.guardarPaquete(x, g.flatMap { it?.zonas.orEmpty() }.associate { it.audio to it.nombre })
                }
            }
        }) {
            hecho?.let { return@enFondo respaldo.terminar(it) }
            val x = l ?: return@enFondo decir("No se pudo leer ese archivo")
            val propio = x.firstOrNull { it.nombre == CANCION || it.nombre == PRESET }
            if (propio != null) { muestras.sumar(nuevas); if (!recibirTexto(propio.bytes.decodeToString())) decir("No es un archivo que AuroraLab pueda abrir") }
            else if (x.any { it.nombre.endsWith(".sfz", true) || muestras.esSonido(it) }) muestras.recibir(x)
            else x.firstOrNull { Midi.esMidi(it.bytes) || it.nombre.endsWith("." + Archivos.CANCION) || it.nombre.endsWith("." + Archivos.PRESET) }?.let { recibir(it.nombre, it.bytes) } ?: decir("No es un archivo que AuroraLab pueda abrir")
        }
    }
    /** Si alguna canción guardada usa esa grabación. */
    internal fun nombradaEnCanciones(audio: String) = sistema.listar(CARPETA).any { sistema.leer("$CARPETA/$it")?.contains(audio) == true }
    private fun recibirPreset(q: Preset) {
        var n = q.nombre; var i = 2
        while (presets(q.tipo).any { it.nombre.equals(n, true) }) n = "${q.nombre.take(21)} ${i++}"
        val x = q.copy(nombre = n); propios = propios + x
        val destino = if (pista.tipo == q.tipo) pista else p.pistas.find { it.tipo == q.tipo }
        if (destino != null) { if (destino.id != p.sel) elegirPista(destino.id); cargar(x); vista = Vista.PRESETS }
        guardar(); decir(if (destino != null) "{0} importado" else "{0} quedó en los presets de {1}", n, q.tipo.nombre)
    }

    private fun abrirProyecto(q: Proyecto) {
        parar(); marcar(); callarTodo()
        enMotor?.pistas?.forEach { motor.tipo(it.id, 0) }; enMotor = null  // nada del proyecto anterior sigue sonando
        editando = false; editandoFormula = false; editandoLetra = false; editandoTrama = false; lugar = 0; errorFormula = null; carril = null; muestras.olvidar(); partir = 0; verDesde = 0; desde = 0; pantalla = null; lugares.clear(); editor.clear(); eligiendoEfecto = null; ajustando = false; secciones.elegir(null); eligiendoRepeticion = false; reemplazando = false
        poner(q); verCompases = listOf(16, 32, 64, 128).firstOrNull { it >= q.compases } ?: 128; ajustarVista(); guardar()
    }
    fun nuevo() {
        abrirProyecto(Proyecto(pistas = listOf(Pista(0, Tipo.ACIDA), Pista(1, Tipo.PULSO), Pista(2, Tipo.PRISMA), Pista(3, Tipo.VELO)), master = Mezcla.masterNuevo)); verCompases = 16
        vista = Vista.MAQUINA; decir("Proyecto nuevo. Con Deshacer vuelves al anterior")
    }
    fun nombrar(n: String) = poner(p.copy(nombre = n.filter { it >= ' ' }.take(40)))
    private fun ruta(n: String) = "$CARPETA/" + Archivos.nombreDe(n, Archivos.CANCION)
    fun verCanciones() { canciones = sistema.listar(CARPETA).filter { it.endsWith("." + Archivos.CANCION) }.map { it.removeSuffix("." + Archivos.CANCION) }.sortedBy { it.lowercase() }; vista = Vista.ABRIR }
    fun guardarCancion() {
        val n = Archivos.limpiar(p.nombre, 40)
        if (n.isEmpty()) return decir("Ponle un nombre al proyecto para guardarlo")
        val bien = sistema.escribir(ruta(n), Archivos.cancion(p)); guardar()
        decir(if (bien) "{0} guardada" else "No se pudo guardar", n)
    }
    fun abrirEjemplo(i: Int) {
        val q = Ejemplo.lista[i].proyecto(::id)
        abrirProyecto(q); vista = Vista.CANCION; decir("{0} abierta", q.nombre)
    }

    /** El paso de la guía que se está mostrando, o ninguno. */
    var guia by mutableStateOf<Int?>(null); private set
    fun verGuia(n: Int = 0) { guia = n; cuadrito = null; editar(false); vista = PasoDeGuia.lista[n].vista }
    fun cerrarGuia() { guia = null; vista = Vista.MAQUINA }

    fun abrirCancion(n: String) {
        val q = sistema.leer(ruta(n))?.let { Archivos.cancion(it, ::id) } ?: return decir("No se pudo abrir {0}", n)
        abrirProyecto(q); vista = if (q.cancion) Vista.CANCION else Vista.MAQUINA; decir("{0} abierta", n)
    }
    fun borrarCancion(n: String) { sistema.borrar(ruta(n)); verCanciones(); decir("{0} borrada", n) }

    // Exportar
    /** 0 canción, 1 zona repetida, 2 patrón. */
    var queExportar by mutableIntStateOf(0)
    /** Un archivo por cada máquina, para mezclarlas en otro programa. */
    var porMaquina by mutableStateOf(false)
    /** 0 WAV, 1 MIDI, 2 proyecto, 3 OGG. */
    var formato by mutableIntStateOf(0)
    var avance by mutableStateOf<Float?>(null); private set
    private var cancelar = false
    fun cancelarExportacion() { cancelar = true }
    fun entregar(compartir: Boolean) {
        if (avance != null) return
        if (formato == 2) return texto(Archivos.nombreDe(p.nombre, Archivos.CANCION), compartir, CANCION, Archivos.cancion(p), p.pistas.map { it.grabaciones })
        if (queExportar != 2 && p.compases == 0) return decir("Aún no hay canción: elige Patrón o arma la línea de tiempo")
        if (queExportar == 1 && p.zona == null) return decir("Marca primero una zona en la regla de Canción")
        val q = p.paraArchivo(queExportar == 2); val zona = if (queExportar == 1) p.zona else null
        if (formato == 1) { val b = Midi.escribir(q); return sistema.entregar(Archivos.nombreDe(p.nombre, "mid"), compartir) { salida -> salida(b, b.size); true } }
        val ogg = formato == 3; val ext = if (ogg) "ogg" else "wav"
        val solas = if (!porMaquina) emptyList() else {
            val a = (zona?.first ?: 0) * q.porCompas; val b = (zona?.second ?: q.compases) * q.porCompas
            q.audibles.filter { t -> q.corrido(t).let { n -> (n.indices step POR_NOTA).any { n[it] < b && n[it] + n[it + 1] > a } } }
        }
        if (porMaquina && solas.isEmpty()) return decir("Ninguna máquina suena ahí")
        parar(); cancelar = false; avance = 0f
        if (porMaquina) return sistema.entregar(Archivos.nombreDe(p.nombre, "zip"), compartir) { salida ->
            val z = sistema.paquete(salida)
            try {
                solas.withIndex().all { (i, t) ->
                    z.abrir("${i + 1}".padStart(2, '0') + " " + Archivos.nombreDe(tr(t.nombre), ext))
                    audio(q.sola(t.id), zona ?: (0 to q.compases), ogg, { b, n -> z.escribir(b, n) }) { avance = (i + it) / solas.size; !cancelar }
                }.also { if (it) z.cerrar() }
            } finally { avance = null }
        }
        sistema.entregar(Archivos.nombreDe(p.nombre, ext), compartir) { salida -> try { audio(q, zona, ogg, salida) { avance = it; !cancelar } } finally { avance = null } }
    }
    private fun audio(q: Proyecto, zona: Pair<Int, Int>?, ogg: Boolean, salida: (ByteArray, Int) -> Unit, avance: (Float) -> Boolean): Boolean {
        val m = sistema.motorAparte(FRECUENCIA); val c = if (ogg) sistema.ogg(FRECUENCIA) else null
        try { return Sonido.wav(m, q, zona, FRECUENCIA, { t, g -> muestras.mandar(m, t, g) }, salida, c, avance) } finally { c?.cerrar(); m.cerrar() }
    }

    // Idioma
    fun elegirIdioma(c: String) { idiomaElegido = c; Idioma.poner(c); guardar() }

    // Actualizar
    enum class Consulta { NINGUNA, BUSCANDO, AL_DIA, HAY, SIN_RESPUESTA }
    var consulta by mutableStateOf(Consulta.NINGUNA); private set
    var nueva by mutableStateOf<Publicada?>(null); private set
    var descarga by mutableStateOf<Float?>(null); private set
    var falla by mutableStateOf(""); private set
    private var dejar = false
    fun ponerAvisar(si: Boolean) { avisar = si; guardar() }
    /** Al abrir la app: solo habla si encuentra algo. */
    fun buscarAlAbrir() { if (avisar && consulta == Consulta.NINGUNA) buscarVersion { decir("Hay una versión nueva: {0}. Está en el menú", it) } }
    fun buscarVersion(hallada: (String) -> Unit = {}) {
        if (consulta == Consulta.BUSCANDO || descarga != null) return
        consulta = Consulta.BUSCANDO; falla = ""
        sistema.consultar { t ->
            val v = t?.let { Actualizacion.leer(it, sistema.paquete) }
            nueva = v?.takeIf { Actualizacion.esMayor(it.version, version) }
            consulta = when { v == null -> Consulta.SIN_RESPUESTA; nueva == null -> Consulta.AL_DIA; else -> Consulta.HAY }
            nueva?.let { hallada(it.version) }
        }
    }
    fun actualizar() {
        val n = nueva ?: return
        if (descarga != null) return
        parar(); guardar(); dejar = false; falla = ""; descarga = 0f
        sistema.actualizar(n, { descarga = it; !dejar }) { descarga = null; falla = it }
    }
    fun dejarDescarga() { dejar = true }

    // Patrones
    fun elegirPatron(k: String) { eligiendoRepeticion = false; recordar(); poner(p.cambiar(p.sel) { it.copy(actual = k) }); desde = 0; if (editando) ajustarVista() }
    fun octava(d: Int) = poner(p.cambiar(p.sel) { it.copy(octava = (it.octava + 12 * d).coerceIn(12, 84)) })
    fun editar(si: Boolean) { recordar(); editando = si; eligiendoPatron = false; if (si) ajustarVista() }
    fun abrirPatron(pistaId: Int, k: String) { elegirPista(pistaId); elegirPatron(k); editar(true) }
    private fun recordar() { if (editando) editor["${p.sel}/${pista.actual}"] = desde to baseEditor }
    /** Lleva el editor a donde quedó o, si ahí no se ve ninguna nota, a donde están. */
    private fun ajustarVista() {
        val n = patron.visibles
        editor["${p.sel}/${pista.actual}"]?.let { (d, b) -> if (n.isEmpty() || pista.tipo == Tipo.PULSO || n.any { it.altura in b until b + 12 }) { desde = d; baseEditor = b; return } }
        baseEditor = if (n.isEmpty()) pista.octava else {
            val lo = n.minOf { it.altura }; val hi = n.maxOf { it.altura }
            if (lo >= pista.octava && hi < pista.octava + 12) pista.octava else ((lo + hi) / 2 - 5).coerceIn(12, 97)
        }
    }
    fun cambiar(f: (Patron) -> Patron) = poner(p.cambiar(p.sel) { it.copy(patrones = it.patrones + (it.actual to f(it.patron))) })
    fun notas(f: (List<Nota>) -> List<Nota>) = cambiar { it.copy(notas = f(it.notas)) }
    fun nueva(inicio: Float, altura: Int, largo: Float, fuerza: Float, elegida: Boolean = false) = Nota(id(), inicio, altura, largo, fuerza, elegida)
    fun alargarPatron() { marcar(); cambiar { it.copy(compases = if (it.compases >= 8) 1 else it.compases * 2) }; desde = 0 }
    fun elegirTodo() { eligiendo = true; val t = patron.visibles.all { it.elegida }; notas { l -> l.map { it.copy(elegida = !t) } } }
    fun borrarElegidas() { if (patron.visibles.none { it.elegida }) return decir("Primero elige las notas"); marcar(); notas { l -> l.filterNot { it.elegida } } }

    private class Copia(val notas: List<Nota>, val origen: Int, val tramo: Int, var clave: String, var sigue: Int)
    private var copia: Copia? = null
    var hayCopia by mutableStateOf(false); private set
    private fun clave() = "${p.sel}/${pista.actual}"
    fun copiar() {
        val s = patron.visibles.filter { it.elegida }; val k = p.porCompas
        if (s.isEmpty()) return decir("Primero elige las notas")
        val a = floor(s.minOf { it.inicio } / k).toInt() * k
        val t = max(k, kotlin.math.ceil((s.maxOf { min(it.inicio + it.largo, patron.pasos.toFloat()) } - a) / k).toInt() * k)
        copia = Copia(s.map { it.copy(inicio = it.inicio - a) }, a, t, clave(), a + t); hayCopia = true
        decir("Notas copiadas: {0}", s.size)
    }
    fun pegar() {
        val c = copia ?: return decir("Primero copia unas notas")
        if (c.clave != clave()) { c.clave = clave(); c.sigue = c.origen }
        val antes = patron.compases; val k = p.porCompas
        var b = antes
        while (k * b < c.sigue + c.tramo && b < 8) b *= 2
        if (k * b < c.sigue + c.tramo) return decir("El patrón ya tiene 8 compases")
        marcar()
        val en = c.sigue
        cambiar { q -> q.copy(b, q.visibles.map { it.copy(elegida = false) } + c.notas.map { it.copy(id = id(), inicio = it.inicio + en, elegida = true) }) }
        c.sigue += c.tramo; desde = min(en, k * (b - min(zoom, b)))
        if (b != antes) decir("El patrón ahora tiene {0} compases", b)
    }
    /** Sube o baja las notas elegidas. De a un semitono o, si hay una escala puesta, de a una nota de la escala; en Pulso, de golpe en golpe. */
    fun transponer(d: Int) {
        val s = patron.visibles.filter { it.elegida }; val pulso = pista.tipo == Tipo.PULSO; val m = if (pista.esBateria) Escalas.TODAS else p.mascara
        if (s.isEmpty()) return decir("Primero elige las notas")
        fun va(n: Nota) = if (pulso) golpeDe(n.altura) + (if (d > 0) 1 else -1) else if (d == 1 || d == -1) Escalas.vecina(m, n.altura, d) else n.altura + d
        if (s.any { va(it) !in (if (pulso) 0..7 else 0..127) }) return decir("No caben más en esa dirección")
        val ids = s.mapTo(HashSet()) { it.id }
        marcar(); notas { l -> l.map { if (it.id in ids) it.copy(altura = va(it).let { x -> if (pulso) NOTAS_PULSO[x] else x }) else it } }
        if (!pulso) { val x = patron.visibles.filter { it.elegida }; if (d == 12 || d == -12) baseEditor = (baseEditor + d).coerceIn(12, 97) else if (x.none { it.altura in baseEditor until baseEditor + 12 }) baseEditor = (x.minOf { it.altura } - 2).coerceIn(12, 97) }
    }
    /**
     * Corre un poco cada golpe y le cambia la fuerza, a lo elegido o a todo el patrón. Las notas que empiezan juntas se
     * corren juntas y terminan donde terminaban. Partiendo siempre del paso, repetirlo no las va alejando.
     */
    fun humanizar(azar: kotlin.random.Random = kotlin.random.Random.Default) {
        val vis = patron.visibles; if (vis.isEmpty()) return decir("No hay notas que humanizar")
        val solo = vis.any { it.elegida }
        val corre = HashMap<Float, Float>()
        marcar(); notas { l -> l.map { n ->
            if (n.inicio >= patron.pasos || (solo && !n.elegida)) return@map n
            val base = floor(n.inicio); val cerca = n.inicio - base <= HUMANO
            // Una nota montada en la anterior la liga: esa se queda en su lugar.
            val ligada = l.any { o -> o.inicio < n.inicio && o.inicio + o.largo > n.inicio }
            val t = if (cerca && !ligada) base + corre.getOrPut(base) { azar.nextFloat() * HUMANO } else n.inicio
            n.copy(inicio = t, largo = max(.1f, n.inicio + n.largo - t), fuerza = (n.fuerza + (azar.nextFloat() - .5f) * .16f).coerceIn(.2f, 1f))
        } }
        decir("Humanizado. Deshacer lo quita")
    }
    fun ponerEscala(raiz: Int, escala: Int) { if (raiz == p.raiz && escala == p.escala) return; callar(); poner(p.copy(raiz = raiz, escala = escala)) }
    /** Como "Re Menor", o vacío si se tocan todas las notas. */
    val nombreEscala get() = if (p.escala == 0) "" else nombreNota(p.raiz + 60).dropLast(1) + " " + tr(Escalas.lista[p.escala].nombre)

    fun cambiarIman() {
        iman = !iman
        if (!iman) return decir("Notas libres, sin rejilla")
        val k = paso
        if (patron.notas.any { it.elegida && it.inicio % k != 0f }) { marcar(); notas { l -> l.map { if (it.elegida) it.copy(inicio = (it.inicio / k).roundToInt() * k) else it } }; decir("Notas alineadas a la rejilla") }
    }

    // Canción
    fun clips(f: (Pista) -> List<Clip>) = poner(p.copy(pistas = p.pistas.map { q -> f(q).let { if (it == q.clips) q else q.copy(clips = it) } }))
    fun ponerClip(pistaId: Int, compas: Int): Clip? {
        val q = p.pistas.find { it.id == pistaId } ?: return null
        val c = Clip(id(), compas, q.patron.compases.coerceAtMost(999 - compas), q.actual, true)
        marcar(); clips { x -> x.clips.map { it.copy(elegido = false) } + if (x.id == pistaId) listOf(c) else emptyList() }; despejar()
        if (!q.lleno(q.actual)) decir("El patrón {0} de {1} está vacío", q.actual, tr(q.nombre))
        return c
    }
    /** Donde quedó un trozo elegido no puede haber otro: los demás se acortan, se parten o se quitan. */
    fun despejar() = clips { q ->
        val s = q.clips.filter { it.elegido }
        if (s.isEmpty()) return@clips q.clips
        var resto = q.clips.filterNot { it.elegido }
        for (c in s) resto = resto.flatMap { o ->
            if (o.fin <= c.inicio || o.inicio >= c.fin) listOf(o) else buildList {
                if (o.inicio < c.inicio) add(o.copy(largo = c.inicio - o.inicio))
                if (o.fin > c.fin) add(o.copy(id = id(), inicio = c.fin, largo = o.fin - c.fin, desde = o.desde + c.fin - o.inicio))
            }
        }
        resto + s
    }
    val clipsElegidos get() = p.pistas.sumOf { q -> q.clips.count { it.elegido } }
    fun borrarClips() { if (clipsElegidos == 0) return decir("Primero elige un trozo"); marcar(); clips { q -> q.clips.filterNot { it.elegido } } }
    fun duplicarClips() {
        val s = p.pistas.flatMap { it.clips }.filter { it.elegido }
        if (s.isEmpty()) return decir("Primero elige un trozo")
        val d = s.maxOf { it.fin } - s.minOf { it.inicio }
        if (s.maxOf { it.fin } + d > 999) return decir("La canción llega hasta 999 compases")
        marcar(); clips { q -> q.clips.map { it.copy(elegido = false) } + q.clips.filter { it.elegido }.map { it.copy(id = id(), inicio = it.inicio + d) } }; despejar()
    }
    /** El compás de toda la canción, en negras: de 3/4 a 7/4. Las notas siguen en su lugar, y las que quedan fuera del patrón se guardan por si vuelve. */
    fun ponerPulsos(n: Int) {
        if (n == p.pulsos) return
        val sigue = sonando; if (sigue) parar()
        marcar(); poner(p.copy(pulsos = n.coerceIn(3, 7))); desde = 0; editor.clear(); decir("Compás de {0}", "$n/4")
        if (sigue) tocar()
    }
    /** Los compases en que se inserta o se quita: la zona marcada en la regla, o el que se tocó. */
    val tramo get() = p.zona ?: (partir to partir + 1)
    fun insertarCompases() {
        val (a, b) = tramo; val n = b - a
        if (p.compases == 0) return decir("La canción está vacía")
        if (max(p.compases, a) + n > 999) return decir("La canción llega hasta 999 compases")
        cortar { it.insertar(a, n, ::id) }; decir(if (n == 1) "Un compás nuevo en el {0}" else "{1} compases nuevos desde el {0}", a + 1, n)
    }
    fun quitarCompases() {
        val (a, b) = tramo
        if (a >= p.compases) return decir("Ahí ya no hay canción")
        cortar { it.recortar(a, b, ::id).copy(zona = null, repetir = it.repetir && it.zona == null) }; partir = a; decir(if (b - a == 1) "Compás {0} quitado" else "Compases {0} a {1} quitados", a + 1, b)
    }
    internal fun cortar(f: (Proyecto) -> Proyecto) { val sigue = sonando && p.cancion; if (sigue) parar(); marcar(); poner(f(p)); if (p.compases == 0) modoCancion(false) else if (sigue) tocar() }
    fun saltar(compas: Int) { partir = compas; if (ajustando) { poner(p.copy(zona = null, repetir = p.repetir && p.zona == null)); return }; if (sonando && p.cancion) motor.tocar(compas * p.porCompas.toDouble()) else decir("Empieza en el compás {0}", compas + 1) }
    var arrastrandoLinea = false
    fun ponerZona(a: Int, b: Int) = poner(p.copy(zona = min(a, b) to max(a, b), repetir = p.repetir || !ajustando))
    fun cambiarRepetir() { poner(p.copy(repetir = !p.repetir)); decir(if (!p.repetir) "La canción se detiene al final" else p.zona?.let { tr("Se repite del {0} al {1}", it.first + 1, it.second) } ?: "Se repite entera") }
    // Estilos: cada toque se oye de inmediato en el patrón, y recién al cerrar se decide si queda.
    var estilo by mutableIntStateOf(-1); private set
    var parteDeEstilo by mutableIntStateOf(0); private set
    var conBateria by mutableStateOf(true); private set
    var conTempo by mutableStateOf(false); private set
    private var antesDeEstilo: Proyecto? = null
    private var sonabaAntes = false
    /** Fuera de Pulso, si lo que se escribe es un bajo o son acordes. */
    var estiloDeBajo by mutableStateOf(true); private set
    fun ponerBajoOAcordes(bajo: Boolean) { estiloDeBajo = bajo; ponerEstilo() }
    fun abrirEstilos() { estiloDeBajo = pista.tipo == Tipo.ACIDA || pista.octava <= 36; estilo = -1; parteDeEstilo = 0; antesDeEstilo = null; cuadrito = Cuadrito.ESTILOS }
    fun ponerEstilo(i: Int = estilo, parte: Int = parteDeEstilo, bateria: Boolean = conBateria, tempo: Boolean = conTempo) {
        estilo = i; parteDeEstilo = parte; conBateria = bateria; conTempo = tempo
        val s = Estilo.lista.getOrNull(i) ?: return
        val a = antesDeEstilo ?: p.also { marcar(); antesDeEstilo = it; sonabaAntes = sonando }
        // Se escucha el patrón: si estaba puesta la canción, vuelve al cerrar.
        if (p.cancion && sonando) parar()
        poner(conEstilo(a, s, parte, a.pista.actual).copy(cancion = false))
        if (!sonando) tocar()
    }
    /** El proyecto [a] con ese estilo en el patrón [k] de la máquina elegida. */
    private fun conEstilo(a: Proyecto, s: Estilo, parte: Int, k: String): Proyecto {
        val b = if (conTempo) a.copy(tempo = s.tempo, pulsos = s.pulsos) else a
        if (a.pista.tipo != Tipo.PULSO) return b.cambiar(b.sel) { x -> x.copy(patrones = x.patrones + (k to EstiloTonal.lista[Estilo.lista.indexOf(s)].patron(parte, estiloDeBajo, b.raiz, b.escala, x.octava, s.pulsos, b.pulsos, ::id).copy(letra = x.patrones[k]?.letra))) }
        val q = if (conBateria) Fabrica.preset(Tipo.PULSO, s.bateria) else null
        return b.cambiar(b.sel) { x -> (if (q == null) x else x.con(q.todos()).copy(preset = q.nombre, grabaciones = q.grabaciones)).let { it.copy(patrones = it.patrones + (k to s.patron(parte, b.pulsos, ::id))) } }
    }
    fun cerrarEstilos(queda: Boolean) {
        cuadrito = null; val a = antesDeEstilo ?: return; antesDeEstilo = null
        if (!sonabaAntes || a.cancion) parar()
        poner(if (queda) p.copy(cancion = a.cancion) else a.copy(sel = p.sel)); desde = 0
        if (a.cancion && sonabaAntes) tocar()
    }
    /** La base en el patrón elegido, y la variación y el remate en los dos vacíos que siguen. */
    fun ponerLasTres() {
        val s = Estilo.lista.getOrNull(estilo) ?: return; val a = antesDeEstilo ?: return; val q = a.pista
        val todos = ('A'..'H').flatMap { b -> (1..8).map { "$b$it" } }; val van = todos.dropWhile { it != q.actual }.drop(1).filter { !q.lleno(it) }.take(2)
        if (van.size < 2) return decir("No quedan patrones vacíos después de este")
        poner(listOf(q.actual, van[0], van[1]).foldIndexed(a) { i, r, k -> conEstilo(r, s, i, k) }.copy(cancion = p.cancion)); parteDeEstilo = 0
        cerrarEstilos(true); decir("Base en {0}, variación en {1} y remate en {2}", q.actual, van[0], van[1])
    }

    fun modoCancion(si: Boolean) {
        if (si == p.cancion) return
        if (si && p.compases == 0) { vista = Vista.CANCION; return decir("Primero arma la canción: toca la línea de tiempo") }
        val sigue = sonando
        if (sigue) parar()
        if (si) grabando = false
        poner(p.copy(cancion = si))
        if (sigue) tocar()
    }

    // Repetición de golpes
    /** Cuál de las [REPETICIONES], desde 1; 0 es apagada. */
    var repeticion by mutableIntStateOf(0); private set
    var eligiendoRepeticion by mutableStateOf(false)
    val pasosDeRepeticion get() = REPETICIONES.getOrNull(repeticion - 1)?.second ?: 0f
    fun ponerRepeticion(i: Int) { repeticion = i; motor.repeticion(pasosDeRepeticion); eligiendoRepeticion = false }

    // Acordes con un dedo
    var conAcordes by mutableStateOf(false)
    /** 0 tríada, 1 con séptima, 2 abierto. */
    var claseDeAcorde by mutableIntStateOf(0)
    val acordes get() = Acordes.de(p.raiz, p.escala, claseDeAcorde, pista.octava)
    private val tocados = HashMap<Int, List<Int>>()
    /** Los que se mantienen apretados. */
    var acordesAbajo by mutableStateOf(emptySet<Int>()); private set
    fun apretarAcorde(i: Int, enPista: Int = p.sel) {
        val n = acordes.getOrNull(i)?.notas ?: return; soltarAcorde(i, enPista)
        // Las notas ya son de la escala: van tal cual.
        n.forEach { x -> if (tocados.values.none { x in it }) motor.notaOn(enPista, x, .85f, true) }; tocados[i] = n; acordesAbajo = tocados.keys.toSet()
    }
    fun soltarAcorde(i: Int, enPista: Int = p.sel) { val n = tocados.remove(i) ?: return; n.forEach { x -> if (tocados.values.none { x in it }) motor.notaOff(enPista, x) }; acordesAbajo = tocados.keys.toSet() }

    // Mezclador
    /** 0 los canales, 1 todos juntos, 2 el bombeo. */
    var verMezcla by mutableIntStateOf(0)
    /** Elige la máquina sin salir de Mezcla. */
    fun elegirCanal(i: Int) { val v = vista; if (i != p.sel) { elegirPista(i); vista = v } }
    fun bombea(i: Int) = valor(i, Ca.BOMBEO) > 0f
    fun cambiarBombeo(i: Int) { marcar(); poner(p.cambiar(i) { it.con(Ca.BOMBEO, if (it.valores[Ca.BOMBEO] > 0f) 0f else .7f) }) }

    // Transporte
    fun tocar() {
        if (sonando) return parar()
        val z = p.zona?.takeIf { p.repetir }
        motor.tocar(if (!p.cancion) 0.0 else p.porCompas.toDouble() * (if (z != null && (partir < z.first || partir >= z.second)) z.first else if (partir < p.compases) partir else 0))
        sonando = true
    }
    fun parar() { if (sonando) motor.detener(); sonando = false; posicion = -1.0; tomadas.clear() }
    fun grabar() {
        if (p.cancion) return decir("Para grabar, cambia a Patrón")
        grabando = !grabando
        if (grabando && !sonando) decir("Reproduce y toca para grabar")
    }
    /** Los botones del controlador: 0 reproducir, 1 detener, 2 grabar. */
    private fun transporte(k: Int) = when (k) { 0 -> tocar(); 1 -> parar(); else -> grabar() }
    fun ponerTempo(v: Int) = poner(p.copy(tempo = v.coerceIn(40, 240)))
    fun cambiarMetronomo() { metronomo = !metronomo; motor.metronomo(metronomo, volMetro) }
    fun ponerVolMetro(v: Float) { volMetro = v.coerceIn(0f, 1f); motor.metronomo(metronomo, volMetro) }
    fun ponerShuffle(v: Float, s: Boolean = p.shuffle16) = poner(p.copy(shuffle = v.coerceIn(0f, 1f), shuffle16 = s))
    private val toques = ArrayDeque<Long>()
    fun marcarTempo(ms: Long) {
        if (toques.isNotEmpty() && ms - toques.last() > 2000) toques.clear()
        if (toques.size > 7) toques.removeFirst()
        toques.addLast(ms)
        if (toques.size > 1) ponerTempo((60000.0 * (toques.size - 1) / max(1, toques.last() - toques.first())).roundToInt())
    }

    // Controlador
    fun conexion(nombres: List<String>, seFue: Boolean) {
        controladores = nombres
        if (seFue) callar()
        decir(if (seFue) "Controlador desconectado" else "{0} conectado", nombres.lastOrNull())
    }
    /** Suelta las teclas, por ejemplo al cambiar de máquina o si se desconecta el controlador con una abajo. La canción sigue. */
    fun callar() { motor.soltarTeclas(); teclas = emptySet(); tocados.clear(); acordesAbajo = emptySet() }
    /** Apaga también lo que esté tocando la canción. */
    fun callarTodo() { motor.silencio(); teclas = emptySet() }
    fun modoAsignar() { asignando = !asignando; esperando = null; motor.aprender(0, -1); if (asignando) { vista = Vista.MAQUINA; editando = false } }
    fun esperar(pista: Int, i: Int) { esperando = pista * PARAMS + i; motor.aprender(pista, i) }
    fun soltar(cc: Int) { controles = controles - cc; motor.asignar(cc, 0, -1); guardar() }
    fun nombreDestino(d: Int): String {
        val t = d / PARAMS; val i = d % PARAMS
        if (t == TRANSPORTE) return tr(BOTONES[i])
        if (t == MASTER) return tr("Máster") + ", " + (if (i < 4) tr("Eco") + ": " else if (i < 8) tr("Espacio") + ": " else if (i in Ma.FUERZA until Ma.LIMITADOR) tr("Limitador") + ": " else if (i in Ma.GRAVES..Ma.AGUDOS) tr("Ecualizador") + ": " else "") + (if (esEfecto(t, i)) nombreDeEfecto(t, i - Ma.EFECTO) else tr(Mezcla.master[i].nombre))
        val q = p.pistas.find { it.id == t } ?: return tr("Pista {0}", t + 1)
        if (i >= CANAL) return tr(q.nombre) + ", " + if (esEfecto(t, i)) nombreDeEfecto(t, i - Ca.EFECTO) else tr("Mezcla") + ": " + tr(Mezcla.canal[i - CANAL].nombre)
        return tr(q.nombre) + ", " + if (i < q.tipo.params.size) deMaquina(q, i) else "$i"
    }

    fun elegirApi(v: Int) { api = v; sistema.audio(v); guardar() }

    private val lector = DoubleArray(5 * 64)
    private val tomadas = HashMap<Int, Pair<Double, Float>>()
    private val apretados = HashMap<Int, Float>()
    private var cuadro = 0

    /** Una vez por cuadro de pantalla: trae del motor lo que cambió. */
    fun latido() {
        val n = motor.eventos(lector)
        for (i in 0 until n) {
            val a = lector[i * 5 + 1].toInt(); val b = lector[i * 5 + 2].toFloat(); val pos = lector[i * 5 + 3]; val d = lector[i * 5 + 4].toInt()
            when (lector[i * 5].toInt()) {
                1 -> { teclas = teclas + a; val cada = if (pista.tipo == Tipo.PULSO) pasosDeRepeticion else 0f; if (pista.tipo == Tipo.PULSO) fuerzas[golpeDe(a)] = b; if (muestras.editando) muestras.seguir(a); if (grabando && pos >= 0) { if (pista.tipo == Tipo.PULSO) grabar(NOTAS_PULSO[golpeDe(a)], pos, pos + if (cada > 0) min(1f, cada) else 1f, b, if (cada > 0) cada.toDouble() else paso.toDouble()) else tomadas[a] = pos to b } }
                2 -> { teclas = teclas - a; tomadas.remove(a)?.let { (en, f) -> if (pos >= 0) grabar(a, en, pos, f) } }
                3 -> {
                    ultimoControl = a to b
                    if (d / PARAMS == TRANSPORTE) { if (b > .5f && (apretados[a] ?: 0f) <= .5f) transporte(d % PARAMS); apretados[a] = b }
                    else if (d >= 0) {
                        // El motor ya lo aplicó: solo se anota.
                        val t = d / PARAMS; val k = d % PARAMS
                        p = conValor(p, t, k, b); enMotor = enMotor?.let { conValor(it, t, k, b) }
                        if (grabando && sonando && !p.cancion && t != MASTER) { if (t * PARAMS + k !in movidas) marcar(); poner(conMovimiento(p, t, k, b, pos)) }
                        if (k == Ca.MUDO && t != MASTER) { sincronizar(); if (p.haySolo) p.pistas.find { it.id == t }?.let { motor.param(t, Ca.MUDO, if (it.solo) 0f else 1f) } }
                        val par = if (t == MASTER) Mezcla.master.getOrNull(k) else if (k >= CANAL) Mezcla.canal.getOrNull(k - CANAL) else p.pistas.find { it.id == t }?.tipo?.params?.getOrNull(k)
                        if (par != null) pantalla = tr(par.nombre) + "  " + (b * 100).roundToInt()
                    }
                }
                4 -> if (d >= 0) { controles = controles.filterValues { it != d } + (a to d); esperando = null; guardar(); decir("{0} quedó en el control {1}", nombreDestino(d), a) }
                5 -> { tomadas.clear(); movidas.clear() }
                6 -> if (sonando) { sonando = false; posicion = -1.0 }
                // Los mensajes de transporte que mandan solos muchos controladores.
                7 -> if (a != 0 || !sonando) transporte(a)
            }
        }
        posicion = if (sonando) motor.posicion() else -1.0
        if (p.cancion && posicion >= 0 && vista == Vista.CANCION && !arrastrandoLinea) { val c = (posicion / p.porCompas).toInt(); if (c < verDesde || c >= verDesde + verCompases) verDesde = c / verCompases * verCompases }
        nivel = motor.nivel()
        motor.niveles(niveles)
        if (sonando) automatizados.keys.forEach { motor.vivos(it, vivos[it]) }
        pulso++
        if (cuadro++ % 45 == 0) { audio = sistema.estadoAudio(); carga = motor.carga() }
        if (cuadro % 1800 == 0) guardar()
    }

    private fun grabar(altura: Int, en: Double, fin: Double, fuerza: Float, k: Double = paso.toDouble()) {
        val total = patron.pasos
        val ini = ((en / k).roundToInt() * k % total).toFloat()
        val largo = max(k, ((fin - en) / k).roundToInt() * k).toFloat()
        marcar(); notas { l -> l.filterNot { it.altura == altura && kotlin.math.abs(it.inicio - ini) < .02f } + nueva(ini, altura, min(largo, total - ini), fuerza) }
    }

    companion object {
        /** Hasta cuánto de un paso se atrasa un golpe al humanizar. */
        const val HUMANO = .18f
        /** Cómo se llama y cuántos pasos dura cada una. */
        val REPETICIONES = listOf("1/8" to 2f, "1/16" to 1f, "1/32" to .5f, "1/8T" to 4 / 3f, "1/16T" to 2 / 3f)
        const val SESION = "proyecto.json"; const val AJUSTES = "ajustes.json"; const val VIEJA = "sesion.json"; const val GESTOS = "gestos.txt"; val BOTONES = listOf("Reproducir", "Detener", "Grabar"); const val CARPETA = "canciones"; const val FRECUENCIA = 48000
        /** Cómo se llama el texto dentro de un paquete con grabaciones. */
        const val CANCION = "cancion.json"; const val PRESET = "preset.json" }
}

/** Le manda al motor lo que cambió entre dos proyectos, o todo si no había uno antes. Las grabaciones van aparte, porque abrirlas puede tardar. */
fun enviar(motor: Motor, n: Proyecto, a: Proyecto?, grabaciones: (Int, Grabaciones?) -> Unit) {
    if (a === n) return
    if (a?.tempo != n.tempo) motor.tempo(n.tempo.toFloat())
    if (a?.pulsos != n.pulsos) motor.compas(n.porCompas)
    if (a?.shuffle != n.shuffle || a.shuffle16 != n.shuffle16) motor.shuffle(n.shuffle, n.shuffle16)
    if (a?.master != n.master) n.master.forEachIndexed { i, v -> if (a?.master?.get(i) != v) motor.param(MASTER, i, v) }
    val solo = n.pistas.any { it.solo }; val soloA = a?.pistas?.any { it.solo } ?: false
    val compases = n.compases; val modo = a?.cancion != n.cancion
    val todas = modo || (n.cancion && (a?.compases != compases || a.pulsos != n.pulsos))
    val otraEscala = a?.mascara != n.mascara
    for (s in 0 until PISTAS) {
        val x = n.pistas.find { it.id == s }; val y = a?.pistas?.find { it.id == s }
        if (x == null) { if (a == null || y != null) { motor.tipo(s, 0); motor.patron(s, n.porCompas, FloatArray(0), FloatArray(0)); grabaciones(s, null) }; continue }
        if (x === y && solo == soloA && !todas && !otraEscala) continue
        val nueva = y?.tipo != x.tipo
        if (nueva) motor.tipo(s, x.tipo.num)
        if (nueva || otraEscala || y?.esBateria != x.esBateria) motor.escala(s, if (x.esBateria) Escalas.TODAS else n.mascara)
        if (nueva || y?.valores !== x.valores) for (i in 0 until PARAMS) if (i != Ca.MUDO && (nueva || y?.valores?.get(i) != x.valores[i])) motor.param(s, i, x.valores[i])
        fun callada(q: Pista, hay: Boolean) = if (hay) !q.solo else q.mudo
        // En Verbo cada nota sabe su sílaba: si cambia la letra, cambian también las notas.
        val canto = if (x.tipo == Tipo.VERBO) Canto.de(n, x, motor::silabas) else null
        val otraLetra = canto != null && (nueva || a == null || y == null || canto != Canto.de(a, y, motor::silabas))
        if (canto != null && otraLetra) motor.letra(s, canto.texto)
        if (x.montaje != null && (nueva || y?.montaje != x.montaje)) motor.montaje(s, x.montaje.numeros())
        if (x.formulas != null && (nueva || y?.formulas != x.formulas)) motor.formulas(s, x.formulas.first, x.formulas.second)
        if (nueva || y?.grabaciones != x.grabaciones) grabaciones(s, x.grabaciones)
        if (nueva || y == null || callada(x, solo) != callada(y, soloA)) motor.param(s, Ca.MUDO, if (callada(x, solo)) 1f else 0f)
        if (n.cancion) { if (nueva || todas || otraLetra || y?.clips !== x.clips || y.patrones !== x.patrones || (y.valores !== x.valores && x.automatizados.isNotEmpty())) { val dicen = ArrayList<Int>(); motor.patron(s, max(1, compases) * n.porCompas, n.corrido(x, canto, dicen), n.corridoPuntos(x), dicen.toIntArray()) } }
        else if (nueva || todas || otraLetra || y?.patron !== x.patron) x.patron.let { q -> motor.patron(s, q.pasos, q.visibles.flatMap { listOf(it.inicio, it.largo, it.altura.toFloat(), it.fuerza, it.suerte) }.toFloatArray(), buildList { q.puntos { t, p, v -> add(t); add(p.toFloat()); add(v) } }.toFloatArray(), canto?.silabas(x.actual, q.visibles) ?: IntArray(0)) }
    }
    if (modo) motor.cancion(n.cancion)
    if (todas || a?.pulsos != n.pulsos || a.zona != n.zona || a.repetir != n.repetir) {
        val z = n.zona?.takeIf { n.repetir }
        if (!n.cancion || compases == 0) motor.zona(0.0, 0.0, false) else motor.zona((z?.first ?: 0) * n.porCompas.toDouble(), (z?.second ?: compases) * n.porCompas.toDouble(), n.repetir)
    }
    if (a?.sel != n.sel) motor.pistaMidi(n.sel)
}
