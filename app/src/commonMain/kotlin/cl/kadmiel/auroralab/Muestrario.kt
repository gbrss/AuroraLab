package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** La onda de un pedazo de grabación, lista para dibujar: el valor más bajo y el más alto de cada columna. */
class Vistazo(val audio: String, val cuadros: Int, val frecuencia: Int, val canales: Int, val desde: Int, val hasta: Int, val onda: FloatArray)

/** Lo que se maneja al trabajar con grabaciones: importar, grabar, y editar las zonas de Cinta y los golpes de Pulso. */
class Muestrario(private val e: Estudio, private val s: Sistema) {
    private val taller = Taller(s)

    // El motor las recibe en otro hilo, porque abrirlas puede tardar
    /** Pistas cuyas grabaciones todavía se están abriendo. */
    var cargando by mutableStateOf(emptySet<Int>()); private set
    private val pedidos = IntArray(PISTAS); private val puestas = BooleanArray(PISTAS)
    fun pedir(motor: Motor, pista: Int, g: Grabaciones?) {
        val n = ++pedidos[pista]
        // Lo que venía en camino para esa pista ya no vale. Si nunca tuvo grabaciones, no hay nada más que hacer.
        if (g == null && !puestas[pista]) return
        puestas[pista] = g != null; cargando = if (g != null) cargando + pista else cargando - pista
        // Si mientras tanto llega otro cambio, vale solo el último.
        s.enFondo({ if (pedidos[pista] == n) taller.mandar(motor, pista, g) }) { if (pedidos[pista] == n) cargando = cargando - pista }
    }
    /** Lo mismo, pero espera a que estén: para escribir un archivo. */
    fun mandar(motor: Motor, pista: Int, g: Grabaciones?) = taller.mandar(motor, pista, g)

    // Editor
    var editando by mutableStateOf(false); private set
    /** En Pulso, el golpe que se está viendo. */
    var golpe by mutableIntStateOf(0); private set
    private var elegida by mutableIntStateOf(0)
    val todas: List<Zona> get() = zonasDe(e.pista.grabaciones)
    fun zonasDe(g: Grabaciones?) = taller.zonas(g)
    /** Los lugares que ocupan en la lista las que se ven: todas en Cinta, y las del golpe elegido en Pulso. */
    val lugares: List<Int> get() = todas.let { l -> if (e.pista.tipo == Tipo.PULSO) l.indices.filter { l[it].desde == golpe } else l.indices.toList() }
    val cual get() = elegida.coerceIn(0, max(0, lugares.lastIndex))
    val zona: Zona? get() = lugares.getOrNull(cual)?.let { todas[it] }
    fun editar(si: Boolean, g: Int = golpe) { editando = si; golpe = g; elegida = 0; ver = null; e.editar(false) }
    fun abrirDeTecla() { val z = deTecla(); editar(true); elegir(max(0, lugares.indexOfFirst { todas[it] == z })) }
    fun olvidar() { editando = false; elegida = 0; ver = null }
    fun elegir(i: Int) {
        elegida = i.coerceIn(0, max(0, lugares.lastIndex)); ver = null
        // El teclado va donde suena: la elegida, si se están editando, o cualquiera.
        val z = zona ?: return; if (e.pista.tipo != Tipo.CINTA) return
        fun lejos(q: Zona) = q.hasta < e.pista.octava || q.desde > e.pista.octava + 24
        if (if (editando) lejos(z) else todas.all(::lejos)) e.poner(e.p.cambiar(e.p.sel) { it.copy(octava = (z.raiz.coerceIn(z.desde, z.hasta) / 12 * 12).coerceIn(12, 84)) })
    }
    /** Al tocar una tecla se ve la grabación que suena. */
    fun seguir(altura: Int) { if (e.pista.tipo == Tipo.PULSO) golpeDe(altura).let { if (it != golpe) editar(true, it) } else lugares.indexOfFirst { todas[it].let { z -> altura in z.desde..z.hasta } }.let { if (it >= 0 && zona?.let { z -> altura in z.desde..z.hasta } != true) elegir(it) } }

    /** La que suena con la última tecla, o con el centro del teclado. */
    fun deTecla(): Zona? { val n = e.teclas.lastOrNull() ?: (e.pista.octava + 12); return todas.let { l -> l.firstOrNull { n in it.desde..it.hasta } ?: l.minByOrNull { minOf(abs(it.desde - n), abs(it.hasta - n)) } } }

    // Dibujo de la onda. Se pide en otro hilo; mientras llega se muestra la que haya.
    /** Lo que se ve al acercarse, en cuadros. Null es la nota entera. */
    private var ver by mutableStateOf<Pair<Int, Int>?>(null)
    private var vistazos by mutableStateOf(emptyMap<String, Vistazo>())
    private val enCamino = HashSet<String>()
    private fun clave(id: String, a: Int, b: Int) = "$id/$a/$b"
    fun entera(id: String): Vistazo? = vistazos[clave(id, 0, 0)]
    /** La de ese pedazo justo o, mientras no esté, la entera. */
    fun vistazo(id: String, a: Int, b: Int): Vistazo? = vistazos[clave(id, a, b)] ?: entera(id)
    fun mirar(id: String, a: Int = 0, b: Int = 0) {
        val k = clave(id, a, b); if (k in vistazos || !enCamino.add(k)) return
        var v: Vistazo? = null
        s.enFondo({ v = taller.con(id) { x -> FloatArray(COLUMNAS * 2).let { o -> s.audios.dibujar(x, a, b, o); Vistazo(id, x.cuadros, x.frecuencia, x.canales, a, if (b == 0) x.cuadros else b, o) } } }) {
            enCamino -= k; v?.let { n -> vistazos = (if (vistazos.size > 60) vistazos.filterKeys { it.endsWith("/0/0") }.entries.drop(30).associate { it.toPair() } else vistazos) + (k to n) }
        }
    }
    /** De un instrumento de la app se muestra solo la nota: el archivo trae todas. */
    fun nota(z: Zona, cuadros: Int): Pair<Int, Int> = if (z.propia) 0 to cuadros else (z.inicio to (if (z.fin == 0) cuadros else z.fin)).let { (a, b) -> val m = (b - a) / 40; max(0, a - m) to min(cuadros, b + m) }
    /** El pedazo que se ve en el editor, o null si aún no se abre. */
    fun rango(): Pair<Int, Int>? { val z = zona ?: return null; val n = entera(z.audio)?.cuadros ?: return null; return (ver ?: nota(z, n)).let { (a, b) -> a.coerceIn(0, max(0, n - 1)) to b.coerceIn(min(a + 1, n), n) } }
    val cerca get() = ver != null
    /** Con [k] mayor que uno se acerca. [centro] va de 0 a 1 y es el punto que no se mueve. */
    fun acercar(k: Float, centro: Float = .5f) {
        val z = zona ?: return; val n = entera(z.audio)?.cuadros ?: return; val (a, b) = rango() ?: return; val (ta, tb) = nota(z, n)
        val largo = ((b - a) / k).roundToInt().coerceIn(min(MINIMO, n), max(tb - ta, min(MINIMO, n))); if (largo >= tb - ta) { ver = null; return }
        val x = (a + (b - a - largo) * centro).roundToInt().coerceIn(ta, max(ta, tb - largo)); ver = x to x + largo
    }
    /** Mueve lo que se ve, en anchos de pantalla. */
    fun correr(f: Float) { val z = zona ?: return; val (a, b) = ver ?: return; val (ta, tb) = nota(z, entera(z.audio)?.cuadros ?: return); val x = (a + (b - a) * f).roundToInt().coerceIn(ta, max(ta, tb - (b - a))); ver = x to x + (b - a) }
    fun alejarTodo() { ver = null }

    private fun poner(z: List<Zona>) = e.poner(e.p.cambiar(e.p.sel) { it.copy(grabaciones = if (z.isEmpty() && it.tipo == Tipo.PULSO) null else Grabaciones(zonas = z)) })
    /** Cambia la que se ve. Un instrumento de la app pasa a ser propio desde el primer cambio. */
    fun cambiar(f: (Zona) -> Zona) { val i = lugares.getOrNull(cual) ?: return; poner(todas.mapIndexed { k, z -> if (k == i) f(z) else z }) }
    /** Un punto de la grabación, sin cruzarse con los demás. */
    fun punto(cual: Punta, x: Int, cuadros: Int) = cambiar { z ->
        val fin = if (z.fin == 0) cuadros else z.fin; val b = if (z.bucleB == 0) fin else z.bucleB
        when (cual) {
            Punta.INICIO -> z.copy(inicio = x.coerceIn(0, (if (z.bucle != 0) z.bucleA else fin - 64).coerceAtLeast(0)))
            Punta.FIN -> x.coerceIn(if (z.bucle != 0) b else z.inicio + 64, max(cuadros, b)).let { z.copy(fin = if (it >= cuadros) 0 else it) }
            Punta.BUCLE_A -> z.copy(bucleA = x.coerceIn(z.inicio, (b - 32).coerceAtLeast(z.inicio)), bucleB = b)
            Punta.BUCLE_B -> z.copy(bucleB = x.coerceIn(z.bucleA + 32, max(fin, z.bucleA + 32)))
        }
    }
    /** Dónde está un punto, para leerlo mientras se mueve. */
    fun donde(cual: Punta): String { val z = zona ?: return ""; val v = entera(z.audio) ?: return ""; val f = if (z.fin == 0) v.cuadros else z.fin
        val (n, x) = when (cual) { Punta.INICIO -> "Comienzo" to z.inicio; Punta.FIN -> "Final" to f; Punta.BUCLE_A -> "Comienzo del bucle" to z.bucleA; Punta.BUCLE_B -> "Final del bucle" to (if (z.bucleB == 0) f else z.bucleB) }
        return tr(n) + ": ${((x - if (z.propia) 0 else z.inicio) * 1000.0 / v.frecuencia).roundToInt() / 1000.0} s"
    }
    enum class Punta { INICIO, FIN, BUCLE_A, BUCLE_B }
    enum class Borde { IZQUIERDA, DERECHA, ARRIBA, ABAJO, TODA }
    /** En el mapa de teclas y fuerza: corre un borde de [z] o la mueve entera, con su raíz. */
    fun borde(cual: Borde, z: Zona, teclas: Int, fuerza: Int) = cambiar {
        when (cual) {
            Borde.IZQUIERDA -> it.copy(desde = (z.desde + teclas).coerceIn(0, z.hasta))
            Borde.DERECHA -> it.copy(hasta = (z.hasta + teclas).coerceIn(z.desde, 127))
            Borde.ARRIBA -> it.copy(fuerte = (z.fuerte + fuerza).coerceIn(z.suave, 127))
            Borde.ABAJO -> it.copy(suave = (z.suave + fuerza).coerceIn(1, z.fuerte))
            Borde.TODA -> teclas.coerceIn(-minOf(z.desde, z.raiz), 127 - maxOf(z.hasta, z.raiz)).let { d -> it.copy(desde = z.desde + d, hasta = z.hasta + d, raiz = z.raiz + d) }
        }
    }
    /** La que está en ese punto del mapa. Tocar otra vez el mismo lugar pasa a la de más abajo. */
    fun elegirEn(tecla: Int, fuerza: Int) { val l = lugares.indices.filter { k -> todas[lugares[k]].let { tecla in it.desde..it.hasta && fuerza in it.suave..it.fuerte } }; if (l.isNotEmpty()) elegir(l.firstOrNull { it > cual && cual in l } ?: l[0]) }

    fun quitar() {
        val i = lugares.getOrNull(cual) ?: return
        if (e.pista.tipo == Tipo.CINTA && todas.size < 2) return e.decir("Debe quedar al menos una grabación")
        e.marcar(); poner(todas.filterIndexed { k, _ -> k != i }); elegida = max(0, cual - 1); ver = null
    }
    /** El golpe de Pulso vuelve a ser sintetizado. */
    fun sintetizar() { e.marcar(); poner(todas.filter { it.desde != golpe }); ver = null; e.decir("{0} vuelve a ser sintetizado", tr(e.pista.golpes[golpe])) }
    fun repartir() { if (e.pista.tipo != Tipo.CINTA || todas.size < 2) return; e.marcar(); val a = zona; poner(Reparto.porNota(todas)); elegida = max(0, todas.indexOfFirst { it.audio == a?.audio && it.inicio == a.inicio }); e.decir("Repartidas por el teclado según su nota") }

    // Lo que necesita escuchar la grabación
    var pensando by mutableStateOf(false); private set
    private fun <T> analizar(que: (Zona, Audio) -> T, luego: (T) -> Unit) {
        val z = zona ?: return; if (pensando) return
        var r: T? = null; pensando = true
        s.enFondo({ r = taller.con(z.audio) { que(z, it) } }) { pensando = false; val x = r; if (x == null) e.decir("No se pudo abrir la grabación") else if (zona?.audio == z.audio) luego(x) }
    }
    fun buscarBucle() = analizar({ z, a -> s.audios.bucle(a, z.inicio, z.fin) }) { r ->
        if (r[1] <= 0 || r[3] < .3) return@analizar e.decir("Este sonido no se sostiene lo suficiente para repetirlo")
        e.marcar(); cambiar { it.copy(bucle = 1, bucleA = r[0].toInt(), bucleB = r[1].toInt(), cruce = r[2].toFloat(), caida = 0f, alReves = false) }; e.decir("Bucle listo: mantén una tecla para oírlo")
    }
    fun afinar() = analizar({ z, a -> s.audios.nota(a, z.inicio, z.fin) }) { n ->
        if (n < 0) return@analizar e.decir("No se distingue una nota clara")
        val (r, a) = Taller.justa(n); if (e.pista.tipo != Tipo.PULSO) { e.marcar(); cambiar { it.copy(raiz = r, afinar = a) } }; e.decir("Suena un {0}", nombreNota(r))
    }
    fun igualarVolumen() = analizar({ z, a -> s.audios.pico(a, z.inicio, z.fin) }) { v ->
        if (v < .001f) return@analizar e.decir("Aquí no hay sonido")
        e.marcar(); cambiar { it.copy(volumen = (-1 - 20 * log10(v)).coerceIn(-60f, 18f)) }
    }
    /** Parte la grabación en cada golpe y deja uno por tecla. */
    fun cortar() = analizar({ z, a -> s.audios.golpes(a, .5f, z.inicio, z.fin) to (if (z.fin == 0) a.cuadros else z.fin) }) { (g, fin) ->
        val z = zona ?: return@analizar
        if (g.size < 2) return@analizar e.decir("No se encontraron golpes separados")
        e.marcar()
        val trozos = g.take(64).mapIndexed { i, x -> z.copy(nombre = "${z.nombre.take(34)} ${i + 1}", inicio = x, fin = g.getOrNull(i + 1) ?: fin, bucle = 0, bucleA = 0, bucleB = 0, suave = 1, fuerte = 127) }
        poner(Reparto.porTecla(trozos)); e.poner(e.p.cambiar(e.p.sel) { it.con(Ci.MODO, .5f).copy(octava = 36) }); elegida = 0; ver = null
        e.decir("{0} trozos, uno por tecla desde {1}", trozos.size, nombreNota(36))
    }

    // Recibir archivos
    private class Lista(val zonas: List<Zona>, val conNota: Boolean, val fallas: Int, val perillas: Map<Int, Float> = emptyMap(), val nombre: String = "", val cortada: Boolean = false, val nuevas: List<Guardada> = emptyList())
    private val SONIDO = setOf("wav", "wave", "aif", "aiff", "flac", "mp3", "ogg", "oga", "opus", "m4a", "aac", "mp4", "3gp", "amr", "w64", "webm", "wma", "caf")
    fun esSonido(f: Archivo): Boolean {
        val b = f.bytes; fun en(i: Int, t: String) = b.size >= i + t.length && t.indices.all { b[i + it].toInt() == t[it].code }
        return f.nombre.substringAfterLast('.', "").lowercase() in SONIDO || en(0, "RIFF") || en(0, "fLaC") || en(0, "OggS") || en(0, "ID3") || en(0, "FORM") || en(4, "ftyp") || en(0, "#!AMR") || (b.size > 2 && b[0] == (-1).toByte() && b[1].toInt() and 0xE0 == 0xE0)
    }

    /** Uno o varios sonidos, o un SFZ con los suyos. */
    fun recibir(l: List<Archivo>) {
        if (pensando) return e.decir("Espera a que termine lo anterior")
        val sfz = l.firstOrNull { it.nombre.endsWith(".sfz", true) }; var r: Lista? = null; pensando = true
        s.enFondo({ r = if (sfz != null) leerSfz(sfz, l) else leerSonidos(l.filter(::esSonido)) }) {
            pensando = false; val x = r
            if (x == null || x.zonas.isEmpty()) e.decir(if (x != null && x.fallas > 0 && sfz != null) "Faltan los sonidos de ese SFZ: impórtalos juntos o en un ZIP" else "No se entiende ese sonido") else colocar(x)
        }
    }
    private fun leerSonidos(l: List<Archivo>): Lista {
        var conNota = true; var cortada = false; var fallas = 0; val nuevas = ArrayList<Guardada>()
        val z = l.take(128).mapNotNull { f -> val (q, a) = taller.recibir(f) ?: run { fallas++; return@mapNotNull null }; cortada = cortada || a.cortada; if (q.raiz == 60 && q.afinar == 0f && Reparto.nota(f.nombre) == null && a.raiz < 0) conNota = false; nuevas += guardada(q, a); q }
        return Lista(z, conNota, fallas, cortada = cortada, nuevas = nuevas)
    }
    private fun leerSfz(f: Archivo, l: List<Archivo>): Lista {
        fun corto(t: String) = t.replace('\\', '/').trimStart('.', '/').lowercase()
        val base = corto(f.nombre).substringBeforeLast('/', ""); val hay = l.associateBy { corto(it.nombre) }; val sueltos = l.associateBy { corto(it.nombre).substringAfterLast('/') }
        fun archivo(ruta: String): Archivo? { val partes = ArrayList<String>(); (base + "/" + corto(ruta)).split('/').forEach { if (it == "..") partes.removeLastOrNull() else if (it.isNotEmpty() && it != ".") partes += it }; return hay[partes.joinToString("/")] ?: sueltos[corto(ruta).substringAfterLast('/')] }
        val x = Sfz.leer(f.bytes.decodeToString()) { r -> archivo(r)?.bytes?.decodeToString() }
        val listos = HashMap<String, Pair<Zona, Audio>>(); var fallas = 0
        for (r in x.archivos.take(1024)) archivo(r)?.let(taller::recibir)?.let { listos[r] = it } ?: fallas++
        return Lista(x.zonas({ listos[it]?.first?.audio }) { listos[it]?.second }, true, fallas, x.perillas(), Archivos.limpiar(f.nombre.substringAfterLast('/').substringBeforeLast('.')), nuevas = listos.values.map { guardada(it.first, it.second) })
    }

    private fun colocar(l: Lista) {
        e.marcar(); sumar(l.nuevas)
        // Lo que llega desde el menú o desde otra app no reemplaza lo que ya suena: va a una máquina nueva.
        val aqui = editando || e.vista == Vista.GRABACIONES || e.vista == Vista.PRESETS
        if (e.pista.tipo == Tipo.VERBO && l.nombre.isEmpty() && aqui) {
            // Verbo canta con una sola grabación, y pasa a usarla de inmediato.
            poner(listOf(l.zonas[0].copy(desde = 0, hasta = 127))); e.poner(e.p.cambiar(e.p.sel) { it.con(Vb.FUENTE, .5f) }); e.vista = Vista.MAQUINA; e.guardar()
            return e.decir("Lista: cada tecla canta la sílaba que sigue")
        }
        if (e.pista.tipo == Tipo.PULSO && l.nombre.isEmpty() && aqui) {
            // Cada sonido va a un golpe, partiendo por el que se está viendo.
            val nuevos = l.zonas.take(8 - golpe).mapIndexed { i, z -> (golpe + i).let { g -> z.copy(desde = g, hasta = g, raiz = g, afinar = 0f, bucle = 0, vuelta = 0, vueltas = 1) } }
            poner(todas.filter { z -> nuevos.none { it.desde == z.desde } } + nuevos)
            e.poner(e.p.cambiar(e.p.sel) { t -> t.con(nuevos.flatMap { listOf(it.desde * 4 to .5f, it.desde * 4 + 1 to .5f, it.desde * 4 + 2 to 1f) }.toMap()) })
            e.vista = Vista.MAQUINA; editando = true; elegir(0)
        } else {
            val habia = if (e.pista.tipo == Tipo.CINTA && l.nombre.isEmpty() && aqui) e.pista.grabaciones?.zonas.orEmpty() else emptyList()
            if (!(e.pista.tipo == Tipo.CINTA && aqui) && !e.agregar(Tipo.CINTA)) return
            var perillas = l.perillas
            val z = when {
                l.nombre.isNotEmpty() -> l.zonas
                habia.isEmpty() && l.zonas.size == 1 -> l.zonas
                habia.isNotEmpty() && habia.all { it.desde == it.hasta } -> habia + Reparto.porTecla(l.zonas, min(120, habia.maxOf { it.hasta } + 1))
                habia.isEmpty() && !l.conNota -> { perillas = mapOf(Ci.MODO to .5f); Reparto.porTecla(l.zonas) }
                else -> Reparto.porNota(habia + l.zonas)
            }
            poner(z)
            if (habia.isEmpty()) e.poner(e.p.cambiar(e.p.sel) { t -> t.con(t.tipo.params.associate { it.i to it.inicial } + (Ci.VOLUMEN to t.valores[Ci.VOLUMEN]) + perillas).copy(preset = l.nombre.ifEmpty { l.zonas[0].nombre.take(24) }) })
            e.vista = Vista.MAQUINA; editando = l.nombre.isEmpty(); elegir(z.indexOfFirst { it.audio == l.zonas[0].audio })
        }
        e.guardar()
        e.decir(when { l.cortada -> "Era muy larga: quedaron los primeros {0} minutos"; l.fallas > 0 -> "No se pudieron abrir {1} de los archivos"; l.zonas.size == 1 -> "Lista: toca el teclado"; else -> "{2} grabaciones listas" }, Taller.MAXIMO / 48000 / 60, l.fallas, l.zonas.size)
    }

    // Las guardadas
    class Guardada(val audio: String, val nombre: String, val segundos: Float, val bytes: Int)
    var guardadas by mutableStateOf(emptyList<Guardada>()); private set
    private fun guardada(z: Zona, a: Audio) = Guardada(z.audio, z.nombre, a.cuadros.toFloat() / a.frecuencia, s.leerBytes("${Taller.MUESTRAS}/${z.audio.drop(1)}")?.size ?: 0)
    /** Las deja primeras en la lista. Una que ya estaba conserva su nombre. */
    fun sumar(l: List<Guardada>) { if (l.isEmpty()) return; val antes = guardadas.associateBy { it.audio }; guardadas = l.distinctBy { it.audio }.map { antes[it.audio] ?: it } + guardadas.filter { g -> l.none { it.audio == g.audio } }; guardarLista() }
    private fun guardarLista() = s.escribir(LISTA, Archivos.guardadas(guardadas))
    fun leerLista() { guardadas = s.leer(LISTA)?.let(Archivos::guardadas).orEmpty() }
    /** Suma una guardada a la máquina o al golpe elegido. */
    fun usar(g: Guardada) {
        var r: Pair<Zona, Audio>? = null; if (pensando) return; pensando = true
        s.enFondo({ r = s.leerBytes("${Taller.MUESTRAS}/${g.audio.drop(1)}")?.let { taller.recibir(Archivo(g.nombre + ".x", it)) } }) { pensando = false; r?.let { colocar(Lista(listOf(it.first.copy(nombre = g.nombre)), true, 0)) } ?: e.decir("No se pudo abrir la grabación") }
    }
    fun borrar(g: Guardada) {
        val enUso = e.p.pistas.any { t -> t.grabaciones?.zonas.orEmpty().any { it.audio == g.audio } } || e.propios.any { q -> q.grabaciones?.zonas.orEmpty().any { it.audio == g.audio } } || e.nombradaEnCanciones(g.audio)
        if (enUso) return e.decir("{0} se usa en una canción o un preset", g.nombre)
        s.borrar("${Taller.MUESTRAS}/${g.audio.drop(1)}"); guardadas = guardadas.filter { it.audio != g.audio }; guardarLista(); e.decir("{0} borrada", g.nombre)
    }

    // Micrófono
    /** Segundos que lleva grabando, o null si no graba. */
    var grabando by mutableStateOf<Float?>(null); private set
    var nivel by mutableFloatStateOf(0f); private set
    fun grabar() {
        if (grabando != null) return s.dejarDeGrabar()
        if (pensando) return
        e.parar(); grabando = 0f; nivel = 0f
        s.grabar({ v, seg -> nivel = v; if (grabando != null) grabando = seg }) { wav ->
            grabando = null; nivel = 0f
            if (wav == null) e.decir("No se pudo grabar: revisa el permiso del micrófono")
            else { var k = 1; while (guardadas.any { it.nombre == tr("Grabación {0}", k) }) k++; recibir(listOf(Archivo(tr("Grabación {0}", k) + ".wav", wav))) }
        }
    }

    // Llevarse una canción o un preset con sus grabaciones
    /** Un ZIP con el texto y las grabaciones propias que nombra, o el texto solo si no usa ninguna. */
    fun conGrabaciones(nombre: String, texto: String, g: List<Grabaciones?>): ByteArray {
        val propias = Archivos.propias(g); if (propias.isEmpty()) return texto.encodeToByteArray()
        return s.empaquetar(listOf(Archivo(nombre, texto.encodeToByteArray())) + propias.mapNotNull { id -> s.leerBytes("${Taller.MUESTRAS}/${id.drop(1)}")?.let { Archivo("${Taller.MUESTRAS}/${id.drop(1)}", it) } })
    }
    /** Guarda las grabaciones que vienen en un paquete y devuelve la lista para [sumar]. Cada una se reconoce por su huella y no por su nombre. */
    fun guardarPaquete(l: List<Archivo>, nombres: Map<String, String>): List<Guardada> = l.filter { it.nombre.startsWith(Taller.MUESTRAS + "/") }.mapNotNull { f ->
        val h = s.huella(f.bytes).take(32); if (s.leerBytes("${Taller.MUESTRAS}/$h") == null) s.escribirBytes("${Taller.MUESTRAS}/$h", f.bytes)
        taller.con("#$h") { a -> guardada(Zona("#$h", nombres["#$h"] ?: tr("Grabación")), a) }
    }

    companion object {
        const val LISTA = "grabaciones.json"
        /** Cuántos pedacitos tiene cada dibujo de la onda. */
        const val COLUMNAS = 900
        /** Lo más que se puede acercar, en cuadros. */
        private const val MINIMO = 400
    }
}
