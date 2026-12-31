package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val Estudio.esPulso get() = pista.tipo == Tipo.PULSO
private val Estudio.filas get() = if (esPulso) 8 else 12
/** La nota de cada fila, contando desde arriba. */
/** El carril de la probabilidad; no es una perilla. */
private const val SUERTE = -1

private fun Estudio.notaDe(fila: Int) = if (esPulso) NOTAS_PULSO[7 - fila] else baseEditor + 11 - fila
/** Las filas oscuras: las teclas negras o, con una escala puesta, las que quedan fuera de ella. */
private fun Estudio.negra(fila: Int) = if (esPulso) fila % 2 == 1 else if (p.escala > 0 && !pista.esBateria) !Escalas.tiene(p.mascara, notaDe(fila)) else esNegra(notaDe(fila))

private fun Estudio.ver() = p.porCompas * min(zoom, patron.compases)
private fun Estudio.inicioVista() = min(desde, patron.pasos - ver()).coerceAtLeast(0)
private fun Estudio.fila(n: Nota) = if (esPulso) 7 - golpeDe(n.altura) else baseEditor + 11 - n.altura

@Composable
fun ColumnScope.Editor(e: Estudio) {
    val color = e.pista.tipo.color
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(7.dp)) {
        val alto = Modifier.fillMaxHeight()
        if (e.eligiendoPatron) {
            val b = e.pista.actual[0]; val q = e.pista
            for (x in 'A'..'H') Casilla("$x", x == b, (1..8).any { q.lleno("$x$it") }, tr("Banco {0}", x), alto.weight(1f), color) { e.elegirPatron("$x${q.actual[1]}") }
            Spacer(Modifier.width(6.dp))
            for (i in 1..8) Casilla("$i", "$b$i" == q.actual, q.lleno("$b$i"), tr("Patrón {0}", "$b$i"), alto.weight(1f), color) { e.elegirPatron("$b$i"); e.eligiendoPatron = false }
        } else {
            Box(alto.weight(1f), Alignment.CenterStart) { Texto(e.pista.nombre, 18.sp, C.claro, FontWeight.Bold) }
            Boton(e.pista.actual, alto.width(58.dp), true, color, 21.sp, etiqueta = tr("Patrón {0}, elegir otro", e.pista.actual)) { e.eligiendoPatron = true }
            if (e.eligiendo) {
                Boton("Todo", alto.width(58.dp), etiqueta = "Elegir todas las notas") { e.elegirTodo() }
                Boton("Por tiempo", alto.width(92.dp), e.porTiempo, etiqueta = "Elegir todas las notas de un tiempo, aunque no se vean") { e.porTiempo = !e.porTiempo; if (e.porTiempo) e.decir("Arrastra a lo ancho: toma todas las notas de ese tiempo") }
                val hay = e.patron.visibles.any { it.elegida }
                Row(alto.clip(RoundedCornerShape(8.dp))) {
                    (if (e.esPulso) listOf(-1 to "Bajar de golpe", 1 to "Subir de golpe") else listOf(-12 to "Bajar una octava", -1 to "Bajar un semitono", 1 to "Subir un semitono", 12 to "Subir una octava")).forEach { (d, t) -> Boton(if (d > 0) "+$d" else "−${-d}", alto.width(48.dp), tam = 15.sp, tenue = !hay, etiqueta = if (e.p.escala > 0 && (d == 1 || d == -1) && !e.esPulso) (if (d > 0) "Subir a la nota siguiente de la escala" else "Bajar a la nota anterior de la escala") else t, forma = RoundedCornerShape(0.dp)) { e.transponer(d) } }
                }
            } else {
            Row(alto.clip(RoundedCornerShape(8.dp))) {
                listOf(.5f to "1/32", 1f to "1/16", 2f to "1/8", 4f to "1/4").forEach { (v, t) -> Boton(t, alto.width(46.dp), e.largoNota == v, etiqueta = tr("Notas de {0}", t), forma = RoundedCornerShape(0.dp)) { e.largoNota = v } }
            }
            Boton(if (e.patron.compases > 1) tr("{0} compases", e.patron.compases) else "1 compás", alto.width(98.dp), etiqueta = tr("Largo del patrón: {0}, cambiar", e.patron.compases)) { e.alargarPatron() }
            if (!e.esPulso) {
                Boton("Oct−", alto.width(48.dp), etiqueta = "Bajar octava") { e.baseEditor = max(12, e.baseEditor - 12) }
                Boton("Oct+", alto.width(48.dp), etiqueta = "Subir octava") { e.baseEditor = min(97, e.baseEditor + 12) }
            }
            }
            Boton("Humanizar", alto.width(92.dp), tam = 13.sp, etiqueta = "Humanizar: que no suene a máquina") { e.humanizar() }
            Deshacer(e)
            Boton("Listo", alto.width(74.dp), true, C.acida, 15.sp) { e.editar(false) }
        }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(5.dp)) {
        Column(Modifier.width(58.dp).fillMaxHeight(), Arrangement.spacedBy(3.dp)) {
            val hay = e.patron.visibles.any { it.elegida }; val m = Modifier.fillMaxWidth().weight(1f)
            Herramienta("Dibujar", "M4 20l4-1L19 8l-3-3L5 16z", m, !e.eligiendo) { e.eligiendo = false }
            Herramienta("Elegir", "M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4M9 12h6", m, e.eligiendo) { e.eligiendo = true }
            Herramienta("Copiar", "M9 9h11v11H9zM15 9V4H4v11h5", m, tenue = !hay) { e.copiar() }
            Herramienta("Pegar", "M6 5h12v16H6zM9 3h6v4H9z", m, tenue = !e.hayCopia) { e.pegar() }
            Herramienta("Borrar", "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", m, tenue = !hay) { e.borrarElegidas() }
            Herramienta("Imán", "M6 4v8a6 6 0 0 0 12 0V4h-4v8a2 2 0 0 1-4 0V4zM6 8h4M14 8h4", m, e.iman) { e.cambiarIman() }
            if (!e.pista.esBateria) Herramienta("Escala", "M5 19V9M9.500 19V13M14 19V6M18.500 19V10", m, e.p.escala > 0) { e.cuadrito = Cuadrito.ESCALA }
            if (e.patron.compases > 1) Herramienta("Zoom", "M10 4a6 6 0 1 0 0 12 6 6 0 0 0 0-12zM15 15l5 5", m) { val z = min(e.zoom, e.patron.compases); e.zoom = if (z * 2 > min(4, e.patron.compases)) 1 else z * 2; e.desde = 0 }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(5.dp)) {
            if (e.patron.compases > 1) Row(Modifier.fillMaxWidth().height(28.dp)) { Spacer(Modifier.width(63.dp)); Mapa(e, Modifier.weight(1f).fillMaxHeight()) }
            if (e.eligiendoCarril) ElegirCarril(e, Modifier.fillMaxWidth().weight(1f))
            else Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(5.dp)) { Notas(e, Modifier.width(58.dp).fillMaxHeight()); Rejilla(e, Modifier.weight(1f).fillMaxHeight()) }
            val c = e.carril
            Row(Modifier.fillMaxWidth().height(if (c == null) 46.dp else 104.dp), Arrangement.spacedBy(5.dp)) {
                Column(Modifier.width(58.dp).fillMaxHeight(), Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(7.dp)).background(if (e.eligiendoCarril) C.calipso else C.tecla).tocable("Elegir qué se edita aquí: fuerza o una perilla") { e.eligiendoCarril = !e.eligiendoCarril }.padding(horizontal = 3.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        val k = if (e.eligiendoCarril) C.fondo else C.calipso
                        Texto(if (c == null) "Fuerza" else if (c == SUERTE) "Probabilidad" else e.nombreParam(c), if (c == SUERTE) 9.5.sp else 12.sp, k, FontWeight.SemiBold, Ancho.ANGOSTA, androidx.compose.ui.text.style.TextAlign.Center, 2); Icono("M7 10l5 5 5-5", k, Modifier.size(12.dp), 3f)
                    }
                    if (c != null && e.patron.curvas.containsKey(c)) Boton("Quitar", Modifier.fillMaxWidth().height(34.dp), tam = 12.sp, etiqueta = "Quitar la curva") { e.borrarCurva(c) }
                }
                if (c == null || c == SUERTE) Barras(e, c == SUERTE, Modifier.weight(1f).fillMaxHeight()) else Curva(e, c, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun Herramienta(t: String, d: String, modifier: Modifier, encendida: Boolean = false, tenue: Boolean = false, accion: () -> Unit) {
    val c = if (encendida) C.fondo else if (tenue) C.apagado else C.claro
    Column(modifier.clip(RoundedCornerShape(7.dp)).background(if (encendida) C.calipso else C.tecla).tocable(accion = accion), Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icono(d, c, Modifier.size(18.dp)); Texto(t, 11.sp, c, FontWeight.SemiBold)
    }
}

/** Todo el patrón en miniatura; se arrastra para moverse por él. */
@Composable
private fun Mapa(e: Estudio, modifier: Modifier) = Canvas(modifier.clip(RoundedCornerShape(6.dp)).background(C.fondo).semantics { contentDescription = tr("Patrón completo, arrastra para moverte") }.pointerInput(Unit) {
    fun ir(x: Float) { val b = e.patron.compases; val z = min(e.zoom, b); e.desde = floor(x / size.width * b - (z - 1) / 2f).toInt().coerceIn(0, b - z) * e.p.porCompas }
    awaitEachGesture { val d = awaitFirstDown(); d.consume(); ir(d.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; ir(c.position.x); c.consume() } }
}) {
    val p = e.patron; val t = p.pasos.toFloat(); val u = 1.dp.toPx(); val lo = p.visibles.minOfOrNull { it.altura } ?: 0; val hi = max(lo + 1, p.visibles.maxOfOrNull { it.altura } ?: 1)
    for (i in 1 until p.compases) drawLine(T(0x80CFCBF1), Offset(size.width * i / p.compases, 0f), Offset(size.width * i / p.compases, size.height), u)
    p.visibles.forEach { drawRect(e.pista.tipo.color, Offset(it.inicio / t * size.width, size.height * (.1f + .7f * (hi - it.altura) / (hi - lo))), Size(max(2 * u, it.largo / t * size.width), 3 * u)) }
    val x = e.inicioVista() / t * size.width; val w = e.ver() / t * size.width
    drawRoundRect(T(0x1AE9FFFB), Offset(x, 0f), Size(w, size.height), CornerRadius(6 * u)); drawRoundRect(C.claro, Offset(x + u, u), Size(w - 2 * u, size.height - 2 * u), CornerRadius(5 * u), Stroke(2 * u))
    if (e.posicion >= 0 && !e.p.cancion) { val q = (e.posicion % t).toFloat() / t * size.width; drawLine(C.claro, Offset(q, 0f), Offset(q, size.height), 2 * u) }
}

/** Columna de notas: tocar suena, arrastrar sube o baja la vista. */
@Composable
private fun Notas(e: Estudio, modifier: Modifier) = Column(modifier.semantics { contentDescription = tr("Notas: toca para oír, arrastra para subir o bajar") }.pointerInput(e.p.sel) {
    awaitEachGesture {
        val d = awaitFirstDown(); d.consume(); val pista = e.p.sel; val h = size.height / e.filas.toFloat(); val base = e.baseEditor
        val n = e.notaDe((d.position.y / h).toInt().coerceIn(0, e.filas - 1)); var suena = true; e.motor.notaOn(pista, n, .8f, true)
        while (true) {
            val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
            if (!c.pressed) break
            val k = if (e.esPulso) 0 else ((c.position.y - d.position.y) / h).roundToInt()
            if (k != 0 || !suena) { if (suena) { suena = false; e.motor.notaOff(pista, n) }; e.baseEditor = (base + k).coerceIn(12, 97) }
            c.consume()
        }
        if (suena) e.motor.notaOff(pista, n)
    }
}, Arrangement.spacedBy(1.dp)) {
    for (y in 0 until e.filas) {
        val n = e.notaDe(y); val negra = e.negra(y); val on = if (e.esPulso) e.teclas.any { golpeDe(it) == 7 - y } else n in e.teclas
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp)).background(if (on) e.pista.tipo.color else if (negra) Tp(0xFF17133A) else Tp(0xFFCFCBF1)).padding(end = 6.dp), Alignment.CenterEnd) {
            Texto(if (e.esPulso) e.pista.golpes[7 - y] else nombreNota(n), 13.sp, if (on) C.fondo else if (negra) Tp(0xFFE9FFFB) else Tp(0xFF1D1940), FontWeight.SemiBold, if (e.esPulso) Ancho.ANGOSTA else Ancho.NORMAL)
        }
    }
}

private enum class Gesto { NUEVA, MOVER, LARGO, LAZO }

@Composable
private fun Rejilla(e: Estudio, modifier: Modifier) {
    var lazo by remember { mutableStateOf<Rect?>(null) }; val medidor = rememberTextMeasurer(); val letra = LocalLetras.current.normal; val dicen = e.dichas()
    Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(T(0xFF231E50)).semantics { contentDescription = tr("Rejilla de notas") }.pointerInput(e.p.sel) {
        var ultima = -1; var cuando = -1000L
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); val pista = e.p.sel
            val ver = e.ver(); val desde = e.inicioVista(); val px = size.width / ver.toFloat(); val alto = size.height / e.filas.toFloat(); val total = e.patron.pasos.toFloat()
            fun x(p: Offset) = desde + p.x / px
            fun y(p: Offset) = floor(p.y / alto).toInt().coerceIn(0, e.filas - 1)
            val x0 = x(d.position); val y0 = y(d.position); val k = e.paso; val u = 1.dp.toPx()
            val toque = e.patron.visibles.lastOrNull { e.fila(it) == y0 && x0 >= it.inicio - 3 * u / px && x0 < it.inicio + max(it.largo, 14 * u / px) }
            if (toque != null && toque.id == ultima && d.uptimeMillis - cuando < 340) {
                ultima = -1; e.marcar(); e.notas { l -> l.filterNot { it.id == toque.id } }
                do { val v = awaitPointerEvent(); v.changes.forEach { it.consume() } } while (v.changes.any { it.pressed })
                return@awaitEachGesture
            }
            val gesto: Gesto; val id: Int; var suena = -1
            if (toque != null) {
                id = toque.id
                gesto = if ((toque.inicio + toque.largo - x0) * px < min(16 * u, toque.largo * px * .4f)) Gesto.LARGO else Gesto.MOVER
                if (!e.eligiendo && !(toque.elegida && e.patron.notas.count { it.elegida } > 1)) e.notas { l -> l.map { it.copy(elegida = it.id == id) } }
            } else if (e.eligiendo) { gesto = Gesto.LAZO; id = -1 } else {
                gesto = Gesto.NUEVA; e.marcar()
                val ini = max(0f, floor(x0 / k + 1e-4f) * k)
                val n = e.nueva(ini, e.notaDe(y0), min(e.largoNota, total - ini), .8f, true); id = n.id
                e.notas { l -> l.map { it.copy(elegida = false) } + n }
                if (!e.sonando) { suena = n.altura; e.motor.notaOn(pista, suena, .8f, true) }
            }
            ultima = id; cuando = d.uptimeMillis
            var mueve = false; var base = emptyList<Nota>(); var dnAntes = 0
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                val xx = x(c.position); val yy = y(c.position); c.consume()
                if (!mueve) {
                    if (abs(c.position.x - d.position.x) < 7 * u && yy == y0) continue
                    mueve = true; ultima = -1
                    if (gesto == Gesto.MOVER || gesto == Gesto.LARGO) { e.marcar(); base = e.patron.notas; if (e.eligiendo && toque?.elegida == false) base = base.map { it.copy(elegida = it.id == id) } }
                }
                when (gesto) {
                    Gesto.LAZO -> {
                        if (e.porTiempo) {
                            // De paso en paso, y sin mirar la altura.
                            val a = floor(min(xx, x0) / k) * k; val b = ceil(max(xx, x0) / k) * k
                            lazo = Rect(a, 0f, b, e.filas.toFloat()); e.notas { l -> l.map { it.copy(elegida = it.inicio >= a && it.inicio < b) } }
                            continue
                        }
                        val a = min(xx, x0); val b = max(xx, x0); val f = min(yy, y0); val g = max(yy, y0)
                        lazo = Rect(a, f.toFloat(), b, g + 1f)
                        e.notas { l -> l.map { it.copy(elegida = it.inicio < b && it.inicio + it.largo > a && e.fila(it) in f..g) } }
                    }
                    Gesto.NUEVA, Gesto.LARGO -> e.notas { l -> l.map { if (it.id == id) it.copy(largo = (ceil((xx - it.inicio) / k) * k).coerceIn(k, max(k, total - it.inicio))) else it } }
                    Gesto.MOVER -> {
                        val s = base.filter { it.elegida && it.inicio < total }
                        if (s.isNotEmpty()) {
                            val dx = ((xx - x0) / k).roundToInt() * k
                            val ds = min(dx, max(0f, total - s.maxOf { it.inicio + it.largo })).coerceAtLeast(-s.minOf { it.inicio })
                            fun grado(n: Nota) = if (e.esPulso) golpeDe(n.altura) else n.altura
                            val dn = (y0 - yy).coerceIn(-s.minOf(::grado), (if (e.esPulso) 7 else 127) - s.maxOf(::grado))
                            fun subir(n: Nota) = if (dn == 0) n.altura else if (e.esPulso) NOTAS_PULSO[grado(n) + dn] else n.altura + dn
                            e.notas { base.map { if (it.elegida && it.inicio < total) it.copy(inicio = it.inicio + ds, altura = subir(it)) else it } }
                            if (dn != dnAntes && !e.sonando && toque != null) { if (suena >= 0) e.motor.notaOff(pista, suena); suena = subir(toque); e.motor.notaOn(pista, suena, .8f, true); dnAntes = dn }
                        }
                    }
                }
            }
            if (suena >= 0) e.motor.notaOff(pista, suena)
            lazo = null
            if (!mueve) {
                if (gesto == Gesto.LAZO) e.notas { l -> l.map { it.copy(elegida = false) } }
                else if (e.eligiendo && toque != null) e.notas { l -> l.map { if (it.id == id) it.copy(elegida = !toque.elegida) else it } }
            }
        }
    }) {
        val per = e.p.porCompas; val ver = e.ver(); val desde = e.inicioVista(); val px = size.width / ver; val alto = size.height / e.filas; val u = 1.dp.toPx()
        for (y in 0 until e.filas) {
            if (e.negra(y)) drawRect(T(0x80040309), Offset(0f, y * alto), Size(size.width, alto))
            if (y > 0) drawLine(T(0xB3040309), Offset(0f, y * alto), Offset(size.width, y * alto), u)
        }
        for (s in 0..ver) {
            val c = if (s % per == 0) T(0xBFCFCBF1) else if (s % 4 == 0) T(0x57CFCBF1) else if (ver <= 2 * per) T(0x21CFCBF1) else continue
            drawLine(c, Offset(s * px, 0f), Offset(s * px, size.height), if (s % per == 0) 2 * u else u)
        }
        for (n in e.patron.visibles) {
            val f = e.fila(n)
            if (f !in 0 until e.filas || n.inicio + n.largo <= desde || n.inicio >= desde + ver) continue
            val o = Offset((n.inicio - desde) * px + u, f * alto + u); val t = Size(max(3 * u, n.largo * px - 2 * u), alto - 2 * u); val r = CornerRadius(5 * u)
            drawRoundRect(e.pista.tipo.color, o, t, r, alpha = if (n.elegida) 1f else .42f + n.fuerza * .5f)
            // Las que no siempre suenan llevan un punto.
            if (n.suerte < 1f) drawCircle(T(0xFF05040F), min(4 * u, t.height / 3), Offset(o.x + min(8 * u, t.width / 2), o.y + t.height / 2))
            if (t.width > 14 * u) drawRoundRect(T(0x8CE9FFFB), Offset(o.x + t.width - 6 * u, o.y), Size(6 * u, t.height), CornerRadius(3 * u))
            if (n.elegida) drawRoundRect(T(0xFFFFFFFF), o, t, r, Stroke(2 * u))
            // En Verbo, cada nota lleva escrita su sílaba.
            dicen[n.id]?.let { s -> if (t.width > 12 * u && t.height > 11 * u) medidor.measure(s, TextStyle(C.fondo, 12.sp, FontWeight.Bold, fontFamily = letra), maxLines = 1, softWrap = false).let { m -> if (m.size.width < t.width - 2 * u) drawText(m, topLeft = Offset(o.x + 4 * u, o.y + (t.height - m.size.height) / 2)) } }
        }
        lazo?.let { drawRect(T(0x1FE9FFFB), Offset((it.left - desde) * px, it.top * alto), Size(it.width * px, it.height * alto)); drawRect(C.claro, Offset((it.left - desde) * px, it.top * alto), Size(it.width * px, it.height * alto), style = Stroke(2 * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * u, 4 * u)))) }
        if (e.posicion >= 0 && !e.p.cancion) { val q = (e.posicion % e.patron.pasos).toFloat() - desde; if (q >= 0 && q < ver) drawLine(C.claro, Offset(q * px, 0f), Offset(q * px, size.height), 2 * u) }
    }
}

@Composable
private fun Barras(e: Estudio, suerte: Boolean, modifier: Modifier) = Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = tr(if (suerte) "Probabilidad de cada nota" else "Fuerza de cada nota") }.pointerInput(suerte) {
    fun poner(p: Offset) {
        val x = e.inicioVista() + p.x / size.width * e.ver(); val v = (1 - p.y / size.height).coerceIn(.05f, 1f); val vis = e.patron.visibles
        val cerca = vis.minOfOrNull { abs(it.inicio + .25f - x) } ?: return
        if (cerca > 1.2f * min(e.zoom, e.patron.compases)) return
        fun esta(n: Nota) = abs(n.inicio + .25f - x) <= cerca + .01f
        val varias = vis.count { it.elegida } > 1 && vis.any { it.elegida && esta(it) }
        e.notas { l -> l.map { if (it.inicio < e.patron.pasos && (if (varias) it.elegida else esta(it))) if (suerte) it.copy(suerte = if (v > .96f) 1f else v) else it.copy(fuerza = v) else it } }
    }
    awaitEachGesture { val d = awaitFirstDown(); d.consume(); e.marcar(); poner(d.position); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; poner(c.position); c.consume() } }
}) {
    val px = size.width / e.ver(); val desde = e.inicioVista(); val u = 1.dp.toPx()
    drawLine(T(0x66FFFFFF), Offset(0f, size.height * .12f), Offset(size.width, size.height * .12f), u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 5 * u)))
    for (n in e.patron.visibles) if (n.inicio >= desde && n.inicio < desde + e.ver()) drawRoundRect(if (n.elegida) T(0xFFFFFFFF) else e.pista.tipo.color, Offset((n.inicio - desde) * px + 3 * u, size.height * (1 - if (suerte) n.suerte else n.fuerza)), Size(9 * u, size.height * if (suerte) n.suerte else n.fuerza), CornerRadius(4 * u))
}

/** Todo lo que se puede automatizar en esta máquina. Lo que ya tiene curva va marcado. */
@Composable
private fun ElegirCarril(e: Estudio, modifier: Modifier) {
    val q = e.pista
    val lista = listOf<Int?>(null, SUERTE) + q.tipo.params.filter { !it.clave.startsWith("onda") }.map { it.i }.filter { i -> q.montaje == null || i >= Tm.SOLTAR || q.montaje.perilla(i) != null } + (CANAL until Ca.MUDO) + Ca.ANCHO + (0..1).filter { e.efecto(q.id, it) > 0 }.flatMap { k -> EFECTOS[e.efecto(q.id, k) - 1].perillas.indices.map { j -> Ca.EFECTO + k * POR_EFECTO + 1 + j } }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(5), modifier, rejilla(e, "carril ${e.p.sel}"), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items(lista.size) { k ->
            val i = lista[k]; val con = if (i == SUERTE) e.patron.visibles.any { it.suerte < 1f } else i != null && e.patron.curvas.containsKey(i)
            Boton(if (i == null) "Fuerza" else if (i == SUERTE) "Probabilidad" else e.nombreParam(i), Modifier.fillMaxWidth().height(44.dp), i == e.carril, if (con) C.ambar else C.calipso, tenue = false, etiqueta = (if (i == null) tr("Fuerza") else if (i == SUERTE) tr("Probabilidad") else e.nombreParam(i)) + if (con && i != SUERTE) ", " + tr("con curva") else "") { e.carril = i; e.eligiendoCarril = false }
        }
    }
}

/** La curva de una perilla en el patrón: se dibuja con el dedo. */
@Composable
private fun Curva(e: Estudio, i: Int, modifier: Modifier) = Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = tr("Curva de automatización, dibújala con el dedo") }.pointerInput(i, e.p.sel) {
    fun x(p: Offset) = e.inicioVista() + p.x / size.width * e.ver()
    fun v(p: Offset) = (1 - (p.y - 5.dp.toPx()) / (size.height - 10.dp.toPx())).coerceIn(0f, 1f)
    awaitEachGesture {
        val d = awaitFirstDown(); d.consume(); e.marcar(); var a = d.position; e.trazar(i, x(a), v(a), x(a), v(a))
        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; e.trazar(i, x(a), v(a), x(c.position), v(c.position)); a = c.position; c.consume() }
    }
}) {
    val px = size.width / e.ver(); val desde = e.inicioVista(); val u = 1.dp.toPx(); val color = e.pista.tipo.color; val h = size.height - 10 * u
    for (s in 0..e.ver()) if (s % 4 == 0) drawLine(if (s % e.p.porCompas == 0) T(0x59CFCBF1) else T(0x24CFCBF1), Offset(s * px, 0f), Offset(s * px, size.height), u)
    val base = 5 * u + h * (1 - e.valor(e.p.sel, i))
    drawLine(T(0x99CFCBF1), Offset(0f, base), Offset(size.width, base), u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 5 * u)))
    if (e.patron.curvas.containsKey(i)) {
        val l = ArrayList<Offset>(); e.patron.puntos { t, p, v -> if (p == i) l += Offset((t - desde) * px, 5 * u + h * (1 - v)) }
        val linea = androidx.compose.ui.graphics.Path(); l.forEachIndexed { k, o -> if (k == 0) linea.moveTo(o.x, o.y) else { if (o.x - l[k - 1].x > px * .26f) linea.lineTo(o.x, l[k - 1].y); linea.lineTo(o.x, o.y) } }
        if (l.isNotEmpty()) linea.lineTo((e.patron.pasos - desde) * px, l.last().y)
        val area = androidx.compose.ui.graphics.Path().apply { addPath(linea); lineTo((e.patron.pasos - desde) * px, size.height); lineTo(l.firstOrNull()?.x ?: 0f, size.height); close() }
        drawPath(area, color.copy(alpha = .28f)); drawPath(linea, color, style = Stroke(2.5f * u, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
    if (e.posicion >= 0 && !e.p.cancion) { val q = ((e.posicion % e.patron.pasos).toFloat() - desde) * px; if (q in 0f..size.width) { drawLine(C.claro, Offset(q, 0f), Offset(q, size.height), 2 * u); if (e.automatizado(e.p.sel, i)) drawCircle(C.claro, 5 * u, Offset(q, 5 * u + h * (1 - e.vivo(e.p.sel, i)))) } }
}
