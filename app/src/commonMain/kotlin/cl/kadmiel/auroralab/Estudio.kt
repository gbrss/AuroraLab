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

enum class Vista { MAQUINA, PRESETS, AGREGAR, MEZCLA, MASTER, CANCION, MIDI, MENU, ABRIR }

/**
 * Todo el estado de la app. La interfaz solo lo dibuja. El proyecto es inmutable: cada
 * cambio pone uno nuevo y [sincronizar] le manda al motor solo lo que cambió.
 */
class Estudio(val motor: Motor, private val sistema: Sistema) {
    private var ids = 0
    fun id() = ++ids

    var p by mutableStateOf(Proyecto()); private set
    private var enMotor: Proyecto? = null

    var vista by mutableStateOf(Vista.MAQUINA)
    var editando by mutableStateOf(false); private set
    var eligiendoPatron by mutableStateOf(false)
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
    val niveles = FloatArray(PISTAS)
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

    // Editor de patrones
    var largoNota by mutableFloatStateOf(1f)
    var iman by mutableStateOf(true); private set
    var eligiendo by mutableStateOf(false)
    var desde by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(1)
    var baseEditor by mutableIntStateOf(36)
    val paso get() = if (!iman) .0625f else if (largoNota < 1) .5f else 1f
    val patron get() = pista.patron

    // Canción
    var verDesde by mutableIntStateOf(0)
    var verCompases by mutableIntStateOf(16)
    var partir by mutableIntStateOf(0)

    private val historia = ArrayDeque<Proyecto>()
    var hayDeshacer by mutableStateOf(false); private set

    init {
        val vieja = sistema.leer(VIEJA)
        val a = (sistema.leer(AJUSTES) ?: vieja)?.let(Archivos::ajustes) ?: Archivos.Ajustes()
        api = a.api; volMetro = a.volMetro; controles = a.controles; propios = a.propios
        motor.metronomo(false, volMetro)
        controles.forEach { (cc, d) -> motor.asignar(cc, d / PARAMS, d % PARAMS) }
        val n = (sistema.leer(SESION) ?: vieja)?.let { Archivos.cancion(it, ::id) } ?: muestra(::id)
        partir = n.zona?.first?.takeIf { n.cancion && n.repetir } ?: 0
        poner(n)
        ajustarVista()
    }

    fun guardar() {
        sistema.escribir(SESION, Archivos.cancion(p))
        sistema.escribir(AJUSTES, Archivos.ajustes(Archivos.Ajustes(api, volMetro, controles, propios)))
    }

    fun decir(t: String) { mensaje = t; mensajeN++ }

    // El motor sigue al proyecto
    private fun poner(n: Proyecto) { p = n; sincronizar() }

    private fun sincronizar() {
        val n = p; val a = enMotor
        if (a === n) return
        if (a?.tempo != n.tempo) motor.tempo(n.tempo.toFloat())
        if (a?.shuffle != n.shuffle || a.shuffle16 != n.shuffle16) motor.shuffle(n.shuffle, n.shuffle16)
        if (a?.master != n.master) n.master.forEachIndexed { i, v -> if (a?.master?.get(i) != v) motor.param(MASTER, i, v) }
        val solo = n.pistas.any { it.solo }; val soloA = a?.pistas?.any { it.solo } ?: false
        val compases = n.compases; val modo = a?.cancion != n.cancion
        val todas = modo || (n.cancion && a?.compases != compases)
        for (s in 0 until PISTAS) {
            val x = n.pistas.find { it.id == s }; val y = a?.pistas?.find { it.id == s }
            if (x == null) { if (a == null || y != null) { motor.tipo(s, 0); motor.patron(s, 1, FloatArray(0)) }; continue }
            if (x === y && solo == soloA && !todas) continue
            val nueva = y?.tipo != x.tipo
            if (nueva) motor.tipo(s, x.tipo.num)
            if (nueva || y?.valores !== x.valores) for (i in 0 until PARAMS) if (i != Ca.MUDO && (nueva || y?.valores?.get(i) != x.valores[i])) motor.param(s, i, x.valores[i])
            fun callada(q: Pista, hay: Boolean) = q.mudo || (hay && !q.solo)
            if (nueva || y == null || callada(x, solo) != callada(y, soloA)) motor.param(s, Ca.MUDO, if (callada(x, solo)) 1f else 0f)
            if (n.cancion) { if (nueva || todas || y?.clips !== x.clips || y.patrones !== x.patrones) motor.patron(s, max(1, compases), n.corrido(x)) }
            else if (nueva || todas || y?.patron !== x.patron) x.patron.let { q -> motor.patron(s, q.compases, q.visibles.flatMap { listOf(it.inicio, it.largo, it.altura.toFloat(), it.fuerza) }.toFloatArray()) }
        }
        if (modo) motor.cancion(n.cancion)
        if (todas || a?.zona != n.zona || a?.repetir != n.repetir) {
            val z = n.zona?.takeIf { n.repetir }
            if (!n.cancion || compases == 0) motor.zona(0.0, 0.0, false) else motor.zona((z?.first ?: 0) * 16.0, (z?.second ?: compases) * 16.0, n.repetir)
        }
        if (a?.sel != n.sel) motor.pistaMidi(n.sel)
        enMotor = n
    }

    // Deshacer
    fun marcar() {
        if (historia.lastOrNull() === p) return
        historia.addLast(p)
        if (historia.size > 80) historia.removeFirst()
        hayDeshacer = true
    }
    fun deshacer() {
        val f = historia.removeLastOrNull() ?: return decir("No hay nada que deshacer")
        hayDeshacer = historia.isNotEmpty()
        val sel = if (f.pistas.any { it.id == p.sel }) p.sel else f.sel
        poner(f.copy(sel = sel)); desde = 0; pantalla = null
    }

    // Máquinas
    fun elegirPista(i: Int) {
        if (i != p.sel) { callar(); poner(p.copy(sel = i)); desde = 0; pantalla = null; ajustarVista() }
        vista = Vista.MAQUINA; eligiendoPatron = false
    }
    fun agregar(t: Tipo) {
        val libre = (0 until PISTAS).firstOrNull { i -> p.pistas.none { it.id == i } } ?: return decir("Ya hay 14 máquinas, el máximo")
        marcar()
        var n = t.nombre; var k = 2
        while (p.pistas.any { it.nombre == n }) n = "${t.nombre} ${k++}"
        poner(p.copy(pistas = p.pistas + Pista(libre, t, n), sel = libre)); editando = false; vista = Vista.MAQUINA; ajustarVista(); decir("$n agregada")
    }
    fun quitarPista() {
        if (p.pistas.size < 2) return decir("Debe quedar al menos una máquina")
        marcar(); callar()
        val x = pista; val i = p.pistas.indexOf(x); val l = p.pistas - x
        poner(p.copy(pistas = l, sel = l[min(i, l.lastIndex)].id)); ajustarVista(); decir("${x.nombre} salió del rack. Puedes deshacer")
    }
    fun moverPista(d: Int) {
        val i = p.pistas.indexOf(pista); val j = i + d
        if (j !in p.pistas.indices) return
        marcar(); poner(p.copy(pistas = p.pistas.toMutableList().also { val x = it.removeAt(i); it.add(j, x) }))
    }
    fun mudo(i: Int) { marcar(); poner(p.cambiar(i) { it.con(Ca.MUDO, if (it.mudo) 0f else 1f) }) }
    fun solo(i: Int) { marcar(); poner(p.cambiar(i) { it.copy(solo = !it.solo) }) }

    // Parámetros
    fun valor(pista: Int, i: Int) = if (pista == MASTER) p.master[i] else p.pistas.find { it.id == pista }?.valores?.get(i) ?: 0f
    fun param(pista: Int, par: Par, v: Float) {
        val x = v.coerceIn(0f, 1f)
        poner(conValor(p, pista, par.i, x))
        pantalla = par.nombre + "  " + if (par.centrado) firmado(x) else (x * 100).roundToInt()
    }
    private fun conValor(q: Proyecto, pista: Int, i: Int, v: Float) = if (pista == MASTER) q.copy(master = q.master.toMutableList().also { it[i] = v }) else q.cambiar(pista) { it.con(i, v) }
    private fun firmado(x: Float) = ((x - .5f) * 24).roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
    fun cambiarOnda(i: Int) { marcar(); val o = (onda(i) + 1) % 4; poner(p.cambiar(p.sel) { it.con(i, o / 3f) }) }
    fun onda(i: Int) = (pista.valores[i] * 3).roundToInt()

    // Presets
    fun presets(t: Tipo) = Fabrica.de(t) + propios.filter { it.tipo == t }
    fun cargar(q: Preset) { marcar(); poner(p.cambiar(p.sel) { it.con(q.todos()).copy(preset = q.nombre) }); pantalla = null }
    fun presetVecino(d: Int) { val l = presets(pista.tipo); val i = l.indexOfFirst { it.nombre == pista.preset }; cargar(l[if (i < 0) 0 else (i + d + l.size) % l.size]) }
    private fun actual() = Preset(pista.tipo, pista.preset, pista.tipo.params.associate { it.i to pista.valores[it.i] })
    fun guardarPreset(nombre: String) {
        val n = Archivos.limpiar(nombre); val t = pista.tipo
        if (n.isEmpty()) return decir("Escribe un nombre para el preset")
        if (Fabrica.de(t).any { it.nombre.equals(n, true) }) return decir("Ese nombre es de un preset de fábrica")
        val mismo = { q: Preset -> q.tipo == t && q.nombre.equals(n, true) }
        val existia = propios.any(mismo)
        propios = propios.filterNot(mismo) + actual().copy(nombre = n)
        poner(p.cambiar(p.sel) { it.copy(preset = n) }); guardar(); decir(if (existia) "$n actualizado" else "$n guardado")
    }
    fun borrarPreset(q: Preset) { propios = propios - q; guardar(); decir("${q.nombre} borrado") }
    fun exportarPreset() = actual().let { sistema.exportar(Archivos.nombreDe(it.nombre, Archivos.PRESET), Archivos.preset(it)) }
    fun compartirPreset() = actual().let { sistema.compartir(Archivos.nombreDe(it.nombre, Archivos.PRESET), Archivos.preset(it)) }

    // Archivos
    fun importar() = sistema.importar()
    /** Recibe un MIDI, una canción o un preset y decide según el contenido. */
    fun recibir(nombre: String, b: ByteArray) {
        if (Midi.esMidi(b)) {
            val r = runCatching { Midi.leer(b, nombre, ::id) }.getOrNull() ?: return decir("Ese archivo MIDI no tiene notas que se puedan leer")
            abrirProyecto(r.proyecto); vista = Vista.CANCION
            val n = r.proyecto.pistas.size
            return decir((listOf("$n ${if (n == 1) "máquina" else "máquinas"}, ${r.proyecto.compases} compases") + r.avisos).joinToString(". "))
        }
        val t = b.decodeToString()
        Archivos.preset(t)?.let { return recibirPreset(it) }
        val q = Archivos.cancion(t, ::id) ?: return decir("No es un MIDI, una canción ni un preset de AuroraLab")
        abrirProyecto(q); vista = if (q.cancion) Vista.CANCION else Vista.MAQUINA; decir("${q.nombre.ifEmpty { "Canción" }} abierta")
    }
    private fun recibirPreset(q: Preset) {
        var n = q.nombre; var i = 2
        while (presets(q.tipo).any { it.nombre.equals(n, true) }) n = "${q.nombre.take(21)} ${i++}"
        val x = q.copy(nombre = n); propios = propios + x
        val destino = if (pista.tipo == q.tipo) pista else p.pistas.find { it.tipo == q.tipo }
        if (destino != null) { if (destino.id != p.sel) elegirPista(destino.id); cargar(x); vista = Vista.PRESETS }
        guardar(); decir(if (destino != null) "$n importado" else "$n quedó en los presets de ${q.tipo.nombre}")
    }

    private fun abrirProyecto(q: Proyecto) {
        parar(); marcar(); callar()
        enMotor?.pistas?.forEach { motor.tipo(it.id, 0) }; enMotor = null  // nada del proyecto anterior sigue sonando
        editando = false; partir = 0; verDesde = 0; desde = 0; pantalla = null
        poner(q); verCompases = listOf(16, 32, 64, 128).firstOrNull { it >= q.compases } ?: 128; ajustarVista(); guardar()
    }
    fun nuevo() {
        abrirProyecto(Proyecto(pistas = listOf(Pista(0, Tipo.ACIDA), Pista(1, Tipo.PULSO), Pista(2, Tipo.PRISMA)))); verCompases = 16
        vista = Vista.MAQUINA; decir("Proyecto nuevo. Con Deshacer vuelves al anterior")
    }
    fun nombrar(n: String) = poner(p.copy(nombre = n.filter { it >= ' ' }.take(40)))
    private fun ruta(n: String) = "$CARPETA/" + Archivos.nombreDe(n, Archivos.CANCION)
    fun verCanciones() { canciones = sistema.listar(CARPETA).filter { it.endsWith("." + Archivos.CANCION) }.map { it.removeSuffix("." + Archivos.CANCION) }.sortedBy { it.lowercase() }; vista = Vista.ABRIR }
    fun guardarCancion() {
        val n = Archivos.limpiar(p.nombre, 40)
        if (n.isEmpty()) return decir("Ponle un nombre al proyecto para guardarlo")
        val bien = sistema.escribir(ruta(n), Archivos.cancion(p)); guardar()
        decir(if (bien) "$n guardada" else "No se pudo guardar")
    }
    fun abrirCancion(n: String) {
        val q = sistema.leer(ruta(n))?.let { Archivos.cancion(it, ::id) } ?: return decir("No se pudo abrir $n")
        abrirProyecto(q); vista = if (q.cancion) Vista.CANCION else Vista.MAQUINA; decir("$n abierta")
    }
    fun borrarCancion(n: String) { sistema.borrar(ruta(n)); verCanciones(); decir("$n borrada") }
    fun exportarCancion() = sistema.exportar(Archivos.nombreDe(p.nombre, Archivos.CANCION), Archivos.cancion(p))
    fun compartirCancion() = sistema.compartir(Archivos.nombreDe(p.nombre, Archivos.CANCION), Archivos.cancion(p))

    // Patrones
    fun elegirPatron(k: String) { poner(p.cambiar(p.sel) { it.copy(actual = k) }); desde = 0; if (editando) ajustarVista() }
    fun octava(d: Int) = poner(p.cambiar(p.sel) { it.copy(octava = (it.octava + 12 * d).coerceIn(12, 84)) })
    fun editar(si: Boolean) { editando = si; eligiendoPatron = false; if (si) ajustarVista() }
    fun abrirPatron(pistaId: Int, k: String) { elegirPista(pistaId); elegirPatron(k); editar(true) }
    /** Lleva el editor a donde están las notas. */
    private fun ajustarVista() {
        val n = patron.visibles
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
        val s = patron.visibles.filter { it.elegida }
        if (s.isEmpty()) return decir("Primero elige las notas")
        val a = floor(s.minOf { it.inicio } / 16).toInt() * 16
        val t = max(16, kotlin.math.ceil((s.maxOf { min(it.inicio + it.largo, patron.pasos.toFloat()) } - a) / 16).toInt() * 16)
        copia = Copia(s.map { it.copy(inicio = it.inicio - a) }, a, t, clave(), a + t); hayCopia = true
        decir(if (s.size > 1) "${s.size} notas copiadas" else "Nota copiada")
    }
    fun pegar() {
        val c = copia ?: return decir("Primero copia unas notas")
        if (c.clave != clave()) { c.clave = clave(); c.sigue = c.origen }
        val antes = patron.compases
        var b = antes
        while (16 * b < c.sigue + c.tramo && b < 8) b *= 2
        if (16 * b < c.sigue + c.tramo) return decir("El patrón ya tiene 8 compases")
        marcar()
        val en = c.sigue
        cambiar { q -> Patron(b, q.visibles.map { it.copy(elegida = false) } + c.notas.map { it.copy(id = id(), inicio = it.inicio + en, elegida = true) }) }
        c.sigue += c.tramo; desde = min(en, 16 * (b - min(zoom, b)))
        if (b != antes) decir("El patrón ahora tiene $b compases")
    }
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
        if (!q.lleno(q.actual)) decir("El patrón ${q.actual} de ${q.nombre} está vacío")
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
                if (o.fin > c.fin) add(o.copy(id = id(), inicio = c.fin, largo = o.fin - c.fin))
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
    fun saltar(compas: Int) { partir = compas; if (sonando && p.cancion) motor.tocar(compas * 16.0) else decir("Empieza en el compás ${compas + 1}") }
    var arrastrandoLinea = false
    fun ponerZona(a: Int, b: Int) = poner(p.copy(zona = min(a, b) to max(a, b), repetir = true))
    fun cambiarRepetir() { poner(p.copy(repetir = !p.repetir)); decir(if (!p.repetir) "La canción se detiene al final" else p.zona?.let { "Se repite del ${it.first + 1} al ${it.second}" } ?: "Se repite entera") }
    fun modoCancion(si: Boolean) {
        if (si == p.cancion) return
        if (si && p.compases == 0) { vista = Vista.CANCION; return decir("Primero arma la canción: toca la línea de tiempo") }
        val sigue = sonando
        if (sigue) parar()
        if (si) grabando = false
        poner(p.copy(cancion = si))
        if (sigue) tocar()
    }

    // Transporte
    fun tocar() {
        if (sonando) return parar()
        val z = p.zona?.takeIf { p.repetir }
        motor.tocar(if (!p.cancion) 0.0 else 16.0 * (if (z != null && (partir < z.first || partir >= z.second)) z.first else if (partir < p.compases) partir else 0))
        sonando = true
    }
    fun parar() { if (sonando) motor.detener(); sonando = false; posicion = -1.0; tomadas.clear() }
    fun grabar() {
        if (p.cancion) return decir("Para grabar, cambia a Patrón")
        grabando = !grabando
        if (grabando && !sonando) decir("Reproduce y toca para grabar")
    }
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
        decir(if (seFue) "Controlador desconectado" else "${nombres.last()} conectado")
    }
    /** Apaga todas las notas, por ejemplo si se desconecta el controlador con una tecla abajo. */
    fun callar() { motor.silencio(); teclas = emptySet() }
    fun modoAsignar() { asignando = !asignando; esperando = null; motor.aprender(0, -1); if (asignando) { vista = Vista.MAQUINA; editando = false } }
    fun esperar(pista: Int, i: Int) { esperando = pista * PARAMS + i; motor.aprender(pista, i) }
    fun soltar(cc: Int) { controles = controles - cc; motor.asignar(cc, 0, -1); guardar() }
    fun nombreDestino(d: Int): String {
        val t = d / PARAMS; val i = d % PARAMS
        if (t == MASTER) return "Máster, " + (if (i < 4) "eco: " else if (i < 8) "espacio: " else "") + Mezcla.master[i].nombre
        val q = p.pistas.find { it.id == t } ?: return "Pista ${t + 1}"
        if (i >= CANAL) return "${q.nombre}, mezcla: ${Mezcla.canal.getOrNull(i - CANAL)?.nombre ?: i}"
        val golpe = if (q.tipo == Tipo.PULSO && i < 32) GOLPES[i / 4] + ": " else ""
        return "${q.nombre}, $golpe${q.tipo.params.getOrNull(i)?.nombre ?: i}"
    }

    fun elegirApi(v: Int) { api = v; sistema.audio(v); guardar() }

    private val lector = DoubleArray(5 * 64)
    private val tomadas = HashMap<Int, Pair<Double, Float>>()
    private var cuadro = 0

    /** Una vez por cuadro de pantalla: trae del motor lo que cambió. */
    fun latido() {
        val n = motor.eventos(lector)
        for (i in 0 until n) {
            val a = lector[i * 5 + 1].toInt(); val b = lector[i * 5 + 2].toFloat(); val pos = lector[i * 5 + 3]; val d = lector[i * 5 + 4].toInt()
            when (lector[i * 5].toInt()) {
                1 -> { teclas = teclas + a; if (grabando && pos >= 0) { if (pista.tipo == Tipo.PULSO) grabar(NOTAS_PULSO[golpeDe(a)], pos, pos + 1, b) else tomadas[a] = pos to b } }
                2 -> { teclas = teclas - a; tomadas.remove(a)?.let { (en, f) -> if (pos >= 0) grabar(a, en, pos, f) } }
                3 -> {
                    ultimoControl = a to b
                    if (d >= 0) {
                        // El motor ya lo aplicó: solo se anota.
                        val t = d / PARAMS; val k = d % PARAMS
                        p = conValor(p, t, k, b); enMotor = enMotor?.let { conValor(it, t, k, b) }
                        if (k == Ca.MUDO && t != MASTER) sincronizar()
                        val par = if (t == MASTER) Mezcla.master.getOrNull(k) else if (k >= CANAL) Mezcla.canal.getOrNull(k - CANAL) else p.pistas.find { it.id == t }?.tipo?.params?.getOrNull(k)
                        if (par != null) pantalla = par.nombre + "  " + (b * 100).roundToInt()
                    }
                }
                4 -> if (d >= 0) { controles = controles.filterValues { it != d } + (a to d); esperando = null; guardar(); decir("${nombreDestino(d)} quedó en el control $a") }
                5 -> tomadas.clear()
                6 -> if (sonando) { sonando = false; posicion = -1.0 }
            }
        }
        posicion = if (sonando) motor.posicion() else -1.0
        if (p.cancion && posicion >= 0 && vista == Vista.CANCION && !arrastrandoLinea) { val c = (posicion / 16).toInt(); if (c < verDesde || c >= verDesde + verCompases) verDesde = c / verCompases * verCompases }
        nivel = motor.nivel()
        motor.niveles(niveles); pulso++
        if (cuadro++ % 45 == 0) { audio = sistema.estadoAudio(); carga = motor.carga() }
        if (cuadro % 1800 == 0) guardar()
    }

    private fun grabar(altura: Int, en: Double, fin: Double, fuerza: Float) {
        val total = patron.pasos; val k = paso.toDouble()
        val ini = ((en / k).roundToInt() * k % total).toFloat()
        val largo = max(k, ((fin - en) / k).roundToInt() * k).toFloat()
        marcar(); notas { l -> l.filterNot { it.altura == altura && it.inicio == ini } + nueva(ini, altura, min(largo, total - ini), fuerza) }
    }

    companion object { const val SESION = "proyecto.json"; const val AJUSTES = "ajustes.json"; const val VIEJA = "sesion.json"; const val CARPETA = "canciones" }
}
