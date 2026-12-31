package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX = 999
private val NOMBRES = 92.dp

/** La canción: una fila por máquina y un trozo por cada vez que suena un patrón. */
@Composable
fun Cancion(e: Estudio) = Placa(listOf(T(0xFF1B3A63), T(0xFF0A1024))) {
    val total = e.p.compases
    val elegida = e.secciones.elegida
    if (elegida != null) AjustarSeccion(e, elegida) else if (e.ajustando) AjustarCompases(e) else Cabecera(e, "Canción", "Línea de tiempo", if (total == 0) "Toca la línea para poner el patrón elegido" else if (e.p.repetir) e.p.zona?.let { tr("Se repite del {0} al {1}, de {2}", it.first + 1, it.second, total) } ?: tr("Se repite entera, {0} compases", total) else tr("{0} compases, {1}", total, duracion(total * e.p.pulsos, e.p.tempo))) {
        val m = Modifier.fillMaxHeight()
        Boton("Duplicar", m.width(76.dp), tenue = e.clipsElegidos == 0) { e.duplicarClips() }
        Boton("Borrar", m.width(64.dp), tenue = e.clipsElegidos == 0) { e.borrarClips() }
        Boton("Compases", m.width(80.dp), etiqueta = "Insertar o quitar compases") { e.ajustando = true }
        Boton(tr("Ver {0}", e.verCompases), m.width(70.dp), etiqueta = tr("Se ven {0} compases, cambiar", e.verCompases)) { e.verCompases = if (e.verCompases >= 128) 8 else e.verCompases * 2; e.verDesde = e.verDesde / e.verCompases * e.verCompases }
    }
    Row(Modifier.fillMaxWidth().height(30.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Texto("Secciones", 14.sp, C.lila, FontWeight.SemiBold, modifier = Modifier.width(NOMBRES).padding(start = 8.dp)); FranjaDeSecciones(e, Modifier.weight(1f).fillMaxHeight()) }
    val sube = fila(e, "línea de tiempo")
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val alto = max(44f, maxHeight.value / max(4, e.p.pistas.size)).dp
        Row(Modifier.fillMaxSize().verticalScroll(sube, enabled = false), Arrangement.spacedBy(5.dp)) {
            Column(Modifier.width(NOMBRES)) {
                e.p.pistas.forEach { q ->
                    Column(Modifier.fillMaxWidth().height(alto).padding(bottom = 3.dp).clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(listOf(q.tipo.color.copy(alpha = .55f), q.tipo.color.copy(alpha = .22f)))).tocable(tr("Ir a {0}", tr(q.nombre))) { e.elegirPista(q.id) }.padding(horizontal = 8.dp), Arrangement.Center) {
                        Texto(q.nombre, 14.sp, C.claro, FontWeight.SemiBold, Ancho.ANGOSTA); Texto(tr("Pone {0}", q.actual), 12.sp, C.lila)
                    }
                }
            }
            Trozos(e, Modifier.weight(1f).height(alto * e.p.pistas.size)) { sube.dispatchRawDelta(it) }
        }
    }
    Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(5.dp)) {
        Boton("Repetir", Modifier.width(NOMBRES).fillMaxHeight(), e.p.repetir, C.acida, 15.sp) { e.cambiarRepetir() }
        Regla(e, Modifier.weight(1f).fillMaxHeight())
    }
}

/** Mientras está, la regla elige los compases en vez de la zona que se repite. */
@Composable
private fun AjustarCompases(e: Estudio) = Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
    val (a, b) = e.tramo; val m = Modifier.fillMaxHeight(); val n = b - a
    Column(m.weight(1f).clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 12.dp), Arrangement.Center) {
        Texto(if (n == 1) tr("Compás {0}", a + 1) else tr("Compases {0} a {1}", a + 1, b), 16.sp, C.ambar, FontWeight.Bold); Texto("Toca o arrastra en la regla para elegir otros", 12.sp, C.lila)
    }
    Boton(if (n == 1) "Insertar uno" else tr("Insertar {0}", n), m.width(104.dp), true, C.acida, 14.sp, etiqueta = tr("Insertar compases vacíos aquí: {0}", n)) { e.insertarCompases() }
    Boton("Quitar", m.width(82.dp), true, C.rojo, 14.sp, etiqueta = tr("Quitar estos compases: {0}", n)) { e.quitarCompases() }
    Boton("${e.p.pulsos}/4", m.width(56.dp), tam = 16.sp, etiqueta = tr("Compás de {0}, cambiar", "${e.p.pulsos}/4")) { e.cuadrito = Cuadrito.COMPAS }
    Deshacer(e)
    Boton("Listo", m.width(70.dp), true, C.calipso, 15.sp) { e.ajustando = false }
}

private fun duracion(negras: Int, tempo: Int): String { val s = negras * 60 / tempo; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

@Composable
private fun Trozos(e: Estudio, modifier: Modifier, subir: (Float) -> Unit) {
    val medidor = rememberTextMeasurer(); val l = LocalLetras.current
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(T(0xFF17133A)).semantics { contentDescription = tr("Línea de tiempo: toca un espacio para poner un patrón, arrastra un trozo para moverlo y tócalo dos veces para abrirlo") }.pointerInput(Unit) {
        var ultimo = -1; var cuando = -1000L
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            val n = e.p.pistas.size; val alto = size.height / n.toFloat(); val px = size.width / e.verCompases.toFloat(); val u = 1.dp.toPx(); val ver0 = e.verDesde
            val q = e.p.pistas[(d.position.y / alto).toInt().coerceIn(0, n - 1)]
            val x0 = ver0 + d.position.x / px
            val c = q.clips.lastOrNull { x0 >= it.inicio && x0 < it.fin }
            if (c != null && c.id == ultimo && d.uptimeMillis - cuando < 340) { ultimo = -1; e.abrirPatron(q.id, c.patron); return@awaitEachGesture }
            val estira = c != null && (c.fin - x0) * px < min(18 * u, c.largo * px * .35f)
            if (c != null && !c.elegido) e.clips { p -> p.clips.map { it.copy(elegido = it.id == c.id) } }
            ultimo = c?.id ?: -1; cuando = d.uptimeMillis
            var mueve = false; var base = e.p; var y = d.position.y; var toque = true
            while (true) {
                val v = awaitPointerEvent()
                if (v.changes.count { it.pressed } > 1) toque = false
                val a = v.changes.firstOrNull { it.id == d.id } ?: break
                if (!a.pressed) break
                a.consume()
                if (!mueve) { if (abs(a.position.x - d.position.x) < 8 * u && abs(a.position.y - d.position.y) < 8 * u) continue; mueve = true; ultimo = -1; if (c != null) { e.marcar(); base = e.p } else e.arrastrandoLinea = true }
                if (c == null) {
                    e.verDesde = (ver0 - ((a.position.x - d.position.x) / px).roundToInt()).coerceIn(0, max(0, max(e.p.compases + 8, e.verCompases) - e.verCompases))
                    // Al subir la lista, el lienzo se mueve bajo el dedo: se corrige con lo ya desplazado.
                    val dy = a.position.y - y; subir(-dy); y = a.position.y - dy
                    continue
                }
                val pasos = ((a.position.x - d.position.x) / px).roundToInt()
                if (estira) e.clips { p -> val b = base.pistas.first { it.id == p.id }; b.clips.map { if (it.id == c.id) it.copy(largo = (c.largo + pasos).coerceIn(1, MAX - c.inicio)) else it } }
                else {
                    val s = base.pistas.flatMap { it.clips }.filter { it.elegido }
                    val k = pasos.coerceIn(-s.minOf { it.inicio }, MAX - s.maxOf { it.fin })
                    e.clips { p -> base.pistas.first { it.id == p.id }.clips.map { if (it.elegido) it.copy(inicio = it.inicio + k) else it } }
                }
            }
            e.arrastrandoLinea = false
            if (c != null && mueve) e.despejar()
            else if (c == null && !mueve && toque) {
                if (e.clipsElegidos > 0) e.clips { p -> p.clips.map { it.copy(elegido = false) } }
                else e.ponerClip(q.id, x0.toInt().coerceIn(0, MAX - 1))?.let { ultimo = it.id }
            }
        }
    }) {
        val n = e.p.pistas.size; val alto = size.height / n; val px = size.width / e.verCompases; val u = 1.dp.toPx(); val desde = e.verDesde
        for (i in 0 until n) { if (i % 2 == 1) drawRect(T(0x40040309), Offset(0f, i * alto), Size(size.width, alto)); drawLine(T(0xB3040309), Offset(0f, (i + 1) * alto), Offset(size.width, (i + 1) * alto), 2 * u) }
        for (b in 0..e.verCompases) if (e.verCompases <= 32 || (desde + b) % 4 == 0) drawLine(if ((desde + b) % 4 == 0) T(0x66CFCBF1) else T(0x24CFCBF1), Offset(b * px, 0f), Offset(b * px, size.height), u)
        for (s in e.p.secciones) for (b in listOf(s.inicio, s.fin)) if (b in desde..desde + e.verCompases) drawLine(colorDeSeccion(s.color).copy(alpha = .75f), Offset((b - desde) * px, 0f), Offset((b - desde) * px, size.height), 1.5f * u)
        e.p.pistas.forEachIndexed { i, q ->
            val color = q.tipo.color
            for (c in q.clips) {
                if (c.fin <= desde || c.inicio >= desde + e.verCompases) continue
                val o = Offset((c.inicio - desde) * px + u, i * alto + 2 * u); val t = Size(c.largo * px - 2 * u, alto - 6 * u); val r = CornerRadius(6 * u)
                drawRoundRect(Brush.verticalGradient(listOf(color, color.copy(alpha = .62f)), o.y, o.y + t.height), o, t, r)
                clipRect(o.x, o.y, o.x + t.width, o.y + t.height) {
                    val p = q.patrones[c.patron]; val vis = p?.visibles.orEmpty()
                    if (vis.isNotEmpty() && e.verCompases <= 64) {
                        val lo = vis.minOf { it.altura }; val hi = max(lo + 1, vis.maxOf { it.altura }); val y0 = o.y + 19 * u; val h = t.height - 24 * u
                        var b = c.inicio - c.desde % p!!.compases
                        while (b < c.fin) {
                            if (b + p.compases > desde && b < desde + e.verCompases) {
                                val x = (b - desde) * px
                                if (b > c.inicio) drawLine(T(0x55040309), Offset(x, o.y), Offset(x, o.y + t.height), u)
                                if (h > 6 * u) for (m in vis) drawRect(T(0xCC040309), Offset(x + m.inicio / p.porCompas * px, y0 + h * (hi - m.altura) / (hi - lo)), Size(max(1.5f * u, min(m.largo, p.pasos - m.inicio) / p.porCompas * px - u), 2.4f * u))
                            }
                            b += p.compases
                        }
                    }
                    if (t.width > 20 * u) drawText(medidor.measure(c.patron, TextStyle(C.fondo, 13.sp, FontWeight.Bold, fontFamily = l.normal)), topLeft = Offset(max(o.x, 0f) + 6 * u, o.y + u))
                }
                if (t.width > 26 * u) drawRoundRect(T(0x66E9FFFB), Offset(o.x + t.width - 6 * u, o.y), Size(6 * u, t.height), CornerRadius(3 * u))
                if (c.elegido) drawRoundRect(T(0xFFFFFFFF), o, t, r, Stroke(2.5f * u))
            }
        }
        if (e.ajustando) { val (a, b) = e.tramo; drawRect(C.ambar.copy(alpha = .2f), Offset((a - desde) * px, 0f), Size((b - a) * px, size.height)); for (x in listOf(a, b)) drawLine(C.ambar, Offset((x - desde) * px, 0f), Offset((x - desde) * px, size.height), 2 * u) }
        val z = e.p.zona
        if (e.p.repetir && z != null) { drawRect(T(0x73040309), Offset.Zero, Size(((z.first - desde) * px).coerceIn(0f, size.width), size.height)); val x = ((z.second - desde) * px).coerceIn(0f, size.width); drawRect(T(0x73040309), Offset(x, 0f), Size(size.width - x, size.height)) }
        val x = ((if (e.p.cancion && e.posicion >= 0) (e.posicion / e.p.porCompas).toFloat() else e.partir.toFloat()) - desde) * px
        if (x >= 0 && x <= size.width) drawLine(if (e.p.cancion && e.posicion >= 0) C.claro else C.ambar, Offset(x + u, 0f), Offset(x + u, size.height), 2 * u)
    }
}

/** Tocar elige dónde empieza; arrastrar marca la zona que se repite. */
@Composable
private fun Regla(e: Estudio, modifier: Modifier) {
    val medidor = rememberTextMeasurer(); val l = LocalLetras.current
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).semantics { contentDescription = tr("Regla: toca para elegir dónde empieza, arrastra para marcar la zona que se repite") }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); val px = size.width / e.verCompases.toFloat(); val ver = e.verDesde
            fun en(x: Float) = (ver + x / px).coerceIn(0f, MAX.toFloat())
            val a = en(d.position.x); var mueve = false
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                c.consume()
                if (!mueve && abs(c.position.x - d.position.x) > 9.dp.toPx()) mueve = true
                if (mueve) { val b = en(c.position.x); val i = min(a, b).toInt(); e.ponerZona(i, max(i + 1, ceil(max(a, b)).toInt())) }
            }
            if (!mueve) e.saltar(a.toInt().coerceAtMost(MAX - 1))
        }
    }) {
        val px = size.width / e.verCompases; val u = 1.dp.toPx(); val desde = e.verDesde
        (if (e.ajustando) e.tramo else e.p.zona)?.let { (a, b) -> val c = if (e.ajustando) C.ambar else if (e.p.repetir) C.acida else C.apagado; drawRoundRect(c.copy(alpha = .35f), Offset((a - desde) * px, 0f), Size((b - a) * px, size.height), CornerRadius(7 * u)); drawRoundRect(c, Offset((a - desde) * px + u, u), Size((b - a) * px - 2 * u, size.height - 2 * u), CornerRadius(6 * u), Stroke(2 * u)) }
        val cada = when { e.verCompases <= 16 -> 1; e.verCompases <= 32 -> 2; e.verCompases <= 64 -> 4; else -> 8 }
        for (b in 0 until e.verCompases) if ((desde + b) % cada == 0) { val m = medidor.measure("${desde + b + 1}", TextStyle(C.calipso, 13.sp, FontWeight.SemiBold, fontFamily = l.normal)); val x = b * px + if (cada == 1) (px - m.size.width) / 2 else 3 * u; drawText(m, topLeft = Offset(x, (size.height - m.size.height) / 2)) }
        val x = (e.partir - desde) * px
        if (x >= 0 && x <= size.width) drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x, 0f); lineTo(x + 13 * u, 0f); lineTo(x, 13 * u); close() }, C.ambar)
    }
}
