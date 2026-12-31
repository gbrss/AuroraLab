package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Una parte de la canción, como la intro o el coro: unos compases seguidos con nombre y color. */
data class Seccion(val id: Int, val inicio: Int, val largo: Int, val nombre: String, val color: Int = 0) { val fin get() = inicio + largo
    /** En los demás idiomas, Coro ya es el nombre de un efecto. */
    val dicho get() = decir(nombre)
    companion object { fun decir(n: String) = if (n == "Coro" && Idioma.actual > 0) tr("Estribillo") else tr(n)
        val NOMBRES = listOf("Intro", "Verso", "Precoro", "Coro", "Puente", "Solo", "Final"); const val COLORES = 8 }
}

/** Lo que suena entre dos compases, contado desde el primero. */
fun Proyecto.trozo(a: Int, b: Int): Map<Int, List<Clip>> = pistas.associate { q -> q.id to q.clips.mapNotNull { c ->
    val i = maxOf(a, c.inicio); val f = minOf(b, c.fin); if (f <= i) null else c.copy(inicio = i - a, largo = f - i, desde = c.desde + i - c.inicio, elegido = false)
} }
/** Pone un [trozo] desde el compás [en], donde no debe haber nada. */
fun Proyecto.pegar(t: Map<Int, List<Clip>>, en: Int, id: () -> Int) = copy(pistas = pistas.map { q -> t[q.id].orEmpty().let { l -> if (l.isEmpty()) q else q.copy(clips = q.clips + l.map { it.copy(id = id(), inicio = it.inicio + en) }) } })
/** Repite la parte justo después de ella misma. */
fun Proyecto.repetirSeccion(s: Seccion, id: () -> Int): Proyecto { val t = trozo(s.inicio, s.fin); val n = s.copy(id = id(), inicio = s.fin); return insertar(s.fin, s.largo, id).pegar(t, s.fin, id).let { it.copy(secciones = (it.secciones + n).sortedBy { x -> x.inicio }) } }
fun Proyecto.copiarAlFinal(s: Seccion, id: () -> Int): Proyecto { val en = maxOf(compases, secciones.maxOf { it.fin }); return pegar(trozo(s.inicio, s.fin), en, id).copy(secciones = secciones + s.copy(id = id(), inicio = en)) }
/** Cambia de lugar lo que hay de [a] a [m] con lo que hay de [m] a [b], con sus secciones. */
fun Proyecto.permutar(a: Int, m: Int, b: Int, id: () -> Int): Proyecto {
    val x = trozo(a, m); val y = trozo(m, b); val corre = b - m
    val libre = copy(pistas = pistas.map { q -> q.copy(clips = q.clips.flatMap { c -> if (c.fin <= a || c.inicio >= b) listOf(c) else buildList {
        if (c.inicio < a) add(c.copy(largo = a - c.inicio)); if (c.fin > b) add(c.copy(id = id(), inicio = b, largo = c.fin - b, desde = c.desde + b - c.inicio))
    } }) })
    return libre.pegar(y, a, id).pegar(x, a + corre, id).copy(secciones = secciones.map { s -> if (s.inicio >= a && s.fin <= m) s.copy(inicio = s.inicio + corre) else if (s.inicio >= m && s.fin <= b) s.copy(inicio = s.inicio - (m - a)) else s }.sortedBy { it.inicio })
}
/** Lo que se cambia de lugar con [s] al moverla: la sección vecina o, si no está pegada, los compases que hay hasta ella. Null si no hay a dónde ir. */
fun Proyecto.vecino(s: Seccion, d: Int): Triple<Int, Int, Int>? {
    if (d < 0) { if (s.inicio == 0) return null; val v = secciones.filter { it.fin <= s.inicio }.maxByOrNull { it.fin }; return Triple(if (v == null) 0 else if (v.fin == s.inicio) v.inicio else v.fin, s.inicio, s.fin) }
    val v = secciones.filter { it.inicio >= s.fin }.minByOrNull { it.inicio }; val f = if (v == null) compases else if (v.inicio == s.fin) v.fin else v.inicio
    return if (f <= s.fin) null else Triple(s.inicio, s.fin, f)
}

/** Las secciones de la canción, como las maneja la pantalla. */
class Secciones(private val e: Estudio) {
    private var cual by mutableStateOf<Int?>(null)
    /** La que se está ajustando. */
    val elegida get() = e.p.secciones.find { it.id == cual }
    fun elegir(s: Seccion?) { cual = s?.id; if (s != null) e.ajustando = false }

    /** Una nueva desde ese compás: ocupa la zona marcada, si está ahí, o cuatro compases, sin pasar por encima de otra. */
    fun agregar(compas: Int) {
        val l = e.p.secciones; if (l.any { compas in it.inicio until it.fin }) return
        val z = e.p.zona?.takeIf { compas in it.first until it.second }; val tope = l.filter { it.inicio > compas }.minOfOrNull { it.inicio } ?: 999; val antes = l.filter { it.fin <= compas }.maxOfOrNull { it.fin } ?: 0
        val a = maxOf(antes, z?.first ?: (compas - (compas - antes) % 4)); val b = minOf(tope, z?.second ?: (a + 4)); if (b <= a) return
        val van = l.filter { it.inicio < a }; val ultima = van.lastOrNull { it.nombre == Seccion.NOMBRES[1] || it.nombre == Seccion.NOMBRES[3] }
        val i = if (a == 0) 0 else if (ultima?.nombre == Seccion.NOMBRES[1]) 3 else 1
        e.marcar(); val s = Seccion(e.id(), a, b - a, Seccion.NOMBRES[i], i); e.poner(e.p.copy(secciones = (l + s).sortedBy { it.inicio })); elegir(s)
    }
    private fun cambiar(s: Seccion, f: (Seccion) -> Seccion) = e.poner(e.p.copy(secciones = e.p.secciones.map { if (it.id == s.id) f(it) else it }))
    fun nombrar(n: String) { val s = elegida ?: return; cambiar(s) { it.copy(nombre = n.filter { c -> c >= ' ' }.take(24)) } }
    fun poner(nombre: String, color: Int) { val s = elegida ?: return; e.marcar(); cambiar(s) { it.copy(nombre = nombre, color = color) } }
    /** Al estirarla llega, a lo más, hasta donde empieza la que sigue. */
    fun estirar(s: Seccion, largo: Int) { val tope = e.p.secciones.filter { it.inicio >= s.inicio + 1 && it.id != s.id }.minOfOrNull { it.inicio } ?: 999; cambiar(s) { it.copy(largo = largo.coerceIn(1, tope - s.inicio)) } }
    private fun nombre(s: Seccion) = s.dicho.ifEmpty { tr("Sección") }

    fun repetir() { val s = elegida ?: return; if (maxOf(e.p.compases, s.fin) + s.largo > 999) return e.decir("La canción llega hasta 999 compases"); e.cortar { it.repetirSeccion(s, e::id) }; e.decir("{0} se repite", nombre(s)) }
    fun alFinal() { val s = elegida ?: return; if (maxOf(e.p.compases, s.fin) + s.largo > 999) return e.decir("La canción llega hasta 999 compases"); e.cortar { it.copiarAlFinal(s, e::id) }; e.decir("{0}, también al final", nombre(s)) }
    fun mover(d: Int) { val s = elegida ?: return; val (a, m, b) = e.p.vecino(s, d) ?: return e.decir(if (d < 0) "Ya está al principio" else "Ya está al final"); e.cortar { it.permutar(a, m, b, e::id) } }
    /** Marca la sección como la zona que se repite, y la toca. */
    fun oir() { val s = elegida ?: return; e.poner(e.p.copy(zona = s.inicio to s.fin, repetir = true)); e.partir = s.inicio; if (!e.p.cancion) e.modoCancion(true); if (e.p.cancion) { if (e.sonando) e.parar(); e.tocar() } }
    fun soltar() { val s = elegida ?: return; e.marcar(); e.poner(e.p.copy(secciones = e.p.secciones - s)); cual = null; e.decir("{0} ya no está marcada. Su música sigue", nombre(s)) }
    fun borrar() { val s = elegida ?: return; cual = null; e.cortar { it.recortar(s.inicio, s.fin, e::id).copy(zona = null, repetir = it.repetir && it.zona == null) }; e.decir("{0} salió de la canción. Puedes deshacer", nombre(s)) }
}
