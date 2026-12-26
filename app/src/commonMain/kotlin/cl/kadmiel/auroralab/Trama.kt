package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private val Grupo.color get() = when (this) { Grupo.FUENTES -> Color(0xFF5CE8D3); Grupo.FORMA -> Color(0xFFC58BFA); Grupo.CONTROL -> Color(0xFFFFC46B); Grupo.RITMO -> Color(0xFFFF8FA8); Grupo.MEZCLA -> Color(0xFF8FA2FF); Grupo.ESPACIO -> Color(0xFF9FE36B) }
private const val CONECTOR = "M5 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4M19 16a2 2 0 1 0 0 4a2 2 0 1 0 0-4M7 6c8 0 2 12 10 12"

/** Dónde queda cada cosa en el dibujo: el teclado a la izquierda, la salida a la derecha y doce lugares al medio. */
private class Plano(val w: Float, val h: Float, val u: Float, private val mini: Boolean) {
    val borde = if (mini) 13 * u else 68 * u; private val dx = if (mini) 8 * u else 17 * u; private val dy = if (mini) 7 * u else 7 * u
    private val cw = (w - 2 * borde - 5 * dx) / 4; private val ch = (h - 2 * dy) / 3
    fun lugar(i: Int): Rect = if (i == BORDE) Rect(0f, 0f, borde, h) else Offset(borde + dx + (i % 4) * (cw + dx), (i / 4) * (ch + dy)).let { Rect(it, Size(cw, ch)) }
    val salida = Rect(w - borde, 0f, w, h)
    private fun alto(r: Rect, k: Int, n: Int) = r.top + r.height * (k + 1) / (n + 1).toFloat()
    // En grande, el nombre va arriba y los enchufes, debajo.
    private fun enModulo(r: Rect, k: Int, n: Int) = if (mini) alto(r, k, n) else r.top + 19 * u + (r.height - 21 * u) * (k + .5f) / n
    fun entrada(m: Montaje, i: Int, k: Int): Offset { val r = if (i == BORDE) salida else lugar(i); return Offset(r.left, if (i == BORDE) alto(r, k, 2) else enModulo(r, k, max(1, m.entradas(i).size))) }
    fun sale(m: Montaje, i: Int, k: Int): Offset { val r = lugar(i); return Offset(r.right, if (i == BORDE) alto(r, k, 4) else enModulo(r, k, max(1, m.salidas(i).size))) }
    fun en(p: Offset) = (0 until LUGARES).firstOrNull { lugar(it).inflate(3 * u).contains(p) }
}

private fun cable(a: Offset, b: Offset, u: Float) = Path().apply {
    val d = max(26 * u, abs(b.x - a.x) * .45f); val cae = 7 * u + abs(b.x - a.x) * .05f
    moveTo(a.x, a.y); cubicTo(a.x + d, a.y + cae, b.x - d, b.y + cae, b.x, b.y)
}
private fun punto(a: Offset, b: Offset, u: Float, t: Float): Offset {
    val d = max(26 * u, abs(b.x - a.x) * .45f); val cae = 7 * u + abs(b.x - a.x) * .05f; val q = 1 - t
    fun f(p0: Float, p1: Float, p2: Float, p3: Float) = q * q * q * p0 + 3 * q * q * t * p1 + 3 * q * t * t * p2 + t * t * t * p3
    return Offset(f(a.x, a.x + d, b.x - d, b.x), f(a.y, a.y + cae, b.y + cae, b.y))
}
private fun Montaje.colorDe(origen: Int) = if (origen / 4 == BORDE) C.claro else modulo(origen / 4)?.grupo?.color ?: C.lila

/** El montaje entero. En chico van solo los dibujos y los cables; en grande, también los nombres. */
private fun DrawScope.montaje(e: Estudio, m: Montaje, mini: Boolean, medidor: TextMeasurer, letra: FontFamily, angosta: FontFamily, elegido: Int, luces: Set<Int> = emptySet(), oculto: Int = -1) {
    val u = 1.dp.toPx(); val pl = Plano(size.width, size.height, u, mini)
    fun rotulo(t: String, tam: Float, color: Color, x: Float, y: Float, ancho: Float, lado: Int, f: FontFamily = angosta) {
        var k = tam; var r = medidor.measure(tr(t), TextStyle(color, k.sp, FontWeight.SemiBold, fontFamily = f), TextOverflow.Clip, false, 1)
        while (r.size.width > ancho && k > tam * .7f) { k -= .7f; r = medidor.measure(tr(t), TextStyle(color, k.sp, FontWeight.SemiBold, fontFamily = f), TextOverflow.Clip, false, 1) }
        if (r.size.width > ancho) r = medidor.measure(tr(t), TextStyle(color, k.sp, FontWeight.SemiBold, fontFamily = f), TextOverflow.Ellipsis, false, 1, Constraints(maxWidth = ancho.roundToInt().coerceAtLeast(1)))
        drawText(r, topLeft = Offset(if (lado < 0) x else if (lado > 0) x - r.size.width else x - r.size.width / 2f, y - r.size.height / 2f))
    }
    fun dibujo(d: String, color: Color, c: Offset, tam: Float) = translate(c.x - tam / 2, c.y - tam / 2) { scale(tam / 24, tam / 24, Offset.Zero) { drawPath(trazo(d), color, style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    fun enchufe(p: Offset, color: Color, lleno: Boolean) { if (mini) return; drawCircle(Color(0xFF05040C), 6 * u, p); drawCircle(color, 4.6f * u, p, style = Stroke(1.8f * u)); if (lleno) drawCircle(color, 2.6f * u, p) }
    val usadas = m.cables.toSet(); val r = CornerRadius(if (mini) 6 * u else 11 * u)
    // Los dos bordes.
    for ((caja, d, n) in listOf(Triple(pl.lugar(BORDE), "M3 6h18v12H3zM8 6v7M12 6v7M16 6v7", "Teclado"), Triple(pl.salida, "M4 9v6h4l5 4V5L8 9zM16.500 9a4.500 4.500 0 0 1 0 6", "Salida"))) {
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF27324A), Color(0xFF10141F)), caja.top, caja.bottom), caja.topLeft, caja.size, r)
        if (!mini) { dibujo(d, C.claro, Offset(caja.center.x, caja.top + 17 * u), 19 * u); rotulo(n, 12f, C.claro, caja.center.x, caja.top + 35 * u, caja.width - 8 * u, 0) }
    }
    for (i in 0 until LUGARES) {
        if (i == oculto) continue
        val caja = pl.lugar(i); val q = m.modulo(i); val si = i == elegido
        if (q == null) {
            drawRoundRect(Color(0x40040309), caja.topLeft, caja.size, r); drawRoundRect(if (si) C.claro else Color(0x33CFDDF5), caja.topLeft, caja.size, r, style = Stroke((if (si) 2f else 1f) * u))
            if (!mini) { val c = caja.center; val k = 7 * u; drawLine(Color(0x99CFDDF5), Offset(c.x - k, c.y), Offset(c.x + k, c.y), 2 * u, StrokeCap.Round); drawLine(Color(0x99CFDDF5), Offset(c.x, c.y - k), Offset(c.x, c.y + k), 2 * u, StrokeCap.Round) }
            continue
        }
        val color = q.grupo.color
        drawRoundRect(Brush.linearGradient(listOf(color.copy(alpha = .32f), Color(0xFF111726)), caja.topLeft, caja.bottomRight), caja.topLeft, caja.size, r)
        if (si) drawRoundRect(C.claro, caja.topLeft, caja.size, r, style = Stroke(2 * u))
        if (mini) dibujo(q.dibujo, color, caja.center, 17 * u) else {
            dibujo(q.dibujo, color.copy(alpha = .5f), Offset(caja.center.x, caja.center.y + 9 * u), 26 * u); rotulo(q.nombre, 14f, C.claro, caja.center.x, caja.top + 11 * u, caja.width - 16 * u, 0)
            q.entradas.forEachIndexed { k, n -> val p = pl.entrada(m, i, k); rotulo(n, 11.5f, C.lila, p.x + 8 * u, p.y, 44 * u, -1) }
            q.salidas.forEachIndexed { k, n -> val p = pl.sale(m, i, k); rotulo(n, 11.5f, color, p.x - 8 * u, p.y, 44 * u, 1) }
        }
    }
    if (!mini) { TECLADO.forEachIndexed { k, n -> val p = pl.sale(m, BORDE, k); rotulo(n, 12f, C.lila, p.x - 9 * u, p.y + if (k == 0) 8 * u else 0f, 48 * u, 1) }; SALIDA.forEachIndexed { k, n -> val p = pl.entrada(m, BORDE, k); rotulo(n, 12f, C.lila, p.x + 9 * u, p.y, 50 * u, -1) } }
    // Los cables, con una luz que corre mientras suena.
    val luz = if (e.niveles[e.p.sel] > .003f) (e.pulso % 90) / 90f else -1f
    m.cables.forEachIndexed { k, c ->
        if (c < 0) return@forEachIndexed
        val suyo = elegido < 0 || k / 4 == elegido || c / 4 == elegido; val color = m.colorDe(c); val a = pl.sale(m, c / 4, c % 4).let { if (c / 4 == BORDE && c % 4 == 0 && !mini) it.copy(y = it.y + 8 * u) else it }; val b = pl.entrada(m, k / 4, k % 4); val p = cable(a, b, u); val g = if (mini) 1.7f * u else 3f * u
        drawPath(p, Color(0x99040309), style = Stroke(g + 2.4f * u, cap = StrokeCap.Round)); drawPath(p, color.copy(alpha = if (suyo) .95f else .42f), style = Stroke(g, cap = StrokeCap.Round))
        if (luz >= 0) for (j in 0..1) { val q = punto(a, b, u, (luz + j * .5f + k * .13f) % 1f); drawCircle(color.copy(alpha = .3f), g * 1.9f, q); drawCircle(Color.White, g * .7f, q) }
    }
    if (!mini) {
        for (i in 0..BORDE) {
            m.salidas(i).indices.forEach { k -> val p = pl.sale(m, i, k).let { if (i == BORDE && k == 0) it.copy(y = it.y + 8 * u) else it }; if (i * 4 + k in luces) drawCircle(C.claro.copy(alpha = .3f), 12 * u, p); enchufe(p, m.colorDe(i * 4 + k), i * 4 + k in usadas) }
            m.entradas(i).indices.forEach { k -> val p = pl.entrada(m, i, k); val c = m.de(i, k); if (1000 + i * 4 + k in luces) drawCircle(C.claro.copy(alpha = .3f), 12 * u, p); enchufe(p, if (c < 0) C.lila else m.colorDe(c), c >= 0) }
        }
    }
}

@Composable
private fun PerillaDeModulo(e: Estudio, m: Montaje, i: Int, k: Int, ancho: Int, tam: Int) {
    val q = m.modulo(i) ?: return; val x = q.perillas[k]; val n = i * POR_LUGAR + k
    Perilla(e, e.p.sel, Par(n, PARES_TRAMA[n].clave, x.nombre, x.inicial, x.centrada), tam.dp, ancho.dp, q.grupo.color, grupo = q.nombre)
}

/** Trama: a la izquierda el montaje, que se abre para mover los cables; al lado, las perillas del módulo elegido. */
@Composable
internal fun Trama(e: Estudio) = if (e.editandoTrama) EditorDeMontaje(e) else Cuerpo(e, Tipo.TRAMA) {
    val m = e.pista.montaje ?: Montaje(); val medidor = rememberTextMeasurer(200); val l = LocalLetras.current; val q = m.modulo(e.lugar); val c = Tipo.TRAMA.color
    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(Color(0x6B040309)).tocable("Abrir los módulos y cables") { e.editandoTrama = true }.padding(8.dp)) {
        Canvas(Modifier.fillMaxSize()) { montaje(e, m, true, medidor, l.normal, l.angosta, e.lugar) }
        Row(Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(8.dp)).background(c).padding(9.dp, 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Icono(CONECTOR, C.fondo, Modifier.size(17.dp), 2.4f); Texto("Cables", 14.sp, C.fondo, FontWeight.SemiBold) }
    }
    Seccion(null, Modifier.width(214.dp).fillMaxHeight()) {
        Column {
            Row(Modifier.fillMaxWidth().height(30.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
                Vecino(e, m, -1); Texto(if (q == null) "Lugar vacío" else tr(q.nombre) + " ${e.lugar + 1}", 15.sp, q?.grupo?.color ?: C.lila, FontWeight.SemiBold, alinear = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)); Vecino(e, m, 1)
            }
            for (f in 0..1) Row(Modifier.fillMaxWidth(), Arrangement.Center) { for (k in f * 3 until minOf(f * 3 + 3, q?.perillas?.size ?: 0)) PerillaDeModulo(e, m, e.lugar, k, 68, 43) }
        }
    }
    Seccion("Salida", Modifier.width(118.dp).fillMaxHeight()) {
        Row { for (col in listOf(listOf(Tm.SOLTAR, Tm.DESLIZAR), listOf(-1, Tm.VOLUMEN))) Column(Modifier.width(57.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            for (i in col) if (i >= 0) Perilla(e, e.p.sel, PARES_TRAMA[i], 43.dp, 56.dp, if (i == Tm.VOLUMEN) C.calipso else c) else {
                val una = e.vivo(e.p.sel, Tm.VOCES) > .5f
                Column(Modifier.size(52.dp, 56.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla).tocable(tr("{0}: {1}, cambiar", tr("Voces"), tr(if (una) "Una" else "Varias"))) { if (e.asignando) e.esperar(e.p.sel, Tm.VOCES) else { e.marcar(); e.param(e.p.sel, PARES_TRAMA[Tm.VOCES], if (una) 0f else 1f); e.pantalla = null } }, Arrangement.Center, Alignment.CenterHorizontally) { Texto("Voces", 11.sp, C.lila, ancho = Ancho.ANGOSTA); Texto(if (una) "Una" else "Varias", 14.sp, C.claro, FontWeight.SemiBold, Ancho.ANGOSTA) }
            }
        } }
    }
}

@Composable
private fun Vecino(e: Estudio, m: Montaje, d: Int) = Box(Modifier.size(40.dp, 30.dp).tocable(if (d < 0) "Módulo anterior" else "Módulo siguiente") {
    var i = e.lugar; for (k in 0 until LUGARES) { i = (i + d + LUGARES) % LUGARES; if (m.modulo(i) != null) break }; e.lugar = i
}, Alignment.Center) { Icono(if (d < 0) "M15 5l-7 7 7 7" else "M9 5l7 7-7 7", C.lila, Modifier.size(18.dp), 2.4f) }

private fun nombreDe(m: Montaje, i: Int, sale: Boolean) = if (i == BORDE) tr(if (sale) "Teclado" else "Salida") else tr(m.modulo(i)?.nombre ?: "Lugar vacío") + " ${i + 1}"

/** Los módulos en grande. Un cable se tira de una salida a una entrada, o se elige tocando primero uno y después el otro. */
@Composable
private fun EditorDeMontaje(e: Estudio) = Placa(Tipo.TRAMA.placa) {
    val m = e.pista.montaje ?: Montaje(); val medidor = rememberTextMeasurer(200); val l = LocalLetras.current; val c = Tipo.TRAMA.color
    var desde by remember(e.p.sel) { mutableStateOf(-1) }      // salida que espera una entrada
    var hacia by remember(e.p.sel) { mutableStateOf(-1) }      // entrada que espera una salida
    var otro by remember(e.p.sel) { mutableStateOf(-1) }       // el módulo tocado, si tiene varias
    var poniendo by remember(e.p.sel) { mutableStateOf(false) }
    var dedo by remember { mutableStateOf<Offset?>(null) }; var arrastra by remember { mutableStateOf(-1) }; var cerca by remember { mutableStateOf(-1) }
    fun nada() { desde = -1; hacia = -1; otro = -1 }
    fun une(entrada: Int, origen: Int) { e.unir(entrada / 4, entrada % 4, origen); nada() }
    val espera = desde >= 0 || hacia >= 0
    val aviso = when {
        poniendo -> tr("Elige qué poner en el lugar {0}", e.lugar + 1)
        e.pantalla != null -> e.pantalla!!
        cerca >= 0 -> (if (desde >= 0) nombreDe(m, desde / 4, true) + ": " + tr(m.salidas(desde / 4)[desde % 4]) + "  →  " else "") + nombreDe(m, cerca / 4, false) + ": " + tr(m.entradas(cerca / 4)[cerca % 4])
        desde >= 0 -> tr("{0}: toca a dónde va", nombreDe(m, desde / 4, true) + ", " + tr(m.salidas(desde / 4)[desde % 4]))
        hacia >= 0 -> tr("{0}: toca de dónde viene", nombreDe(m, hacia / 4, false) + ", " + tr(m.entradas(hacia / 4)[hacia % 4]))
        else -> tr(m.modulo(e.lugar)?.bajada ?: "Toca un lugar vacío para poner un módulo")
    }
    Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Texto(e.pista.nombre, 19.sp, C.claro, FontWeight.Bold, Ancho.ANCHA, modifier = Modifier.width(92.dp).padding(start = 4.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 12.dp), Alignment.CenterStart) { Texto(aviso, 15.sp, if (espera) C.ambar else C.calipso, FontWeight.SemiBold) }
        if (espera || poniendo) Boton("Cancelar", Modifier.width(88.dp).fillMaxHeight(), tam = 14.sp) { nada(); poniendo = false } else Boton("Deshacer", Modifier.width(88.dp).fillMaxHeight(), tam = 14.sp) { e.deshacer() }
        Boton("Listo", Modifier.width(80.dp).fillMaxHeight(), true, c, 15.sp) { nada(); e.editandoTrama = false }
    }
    if (poniendo) Elegir(e, m, Modifier.fillMaxWidth().weight(1f)) { e.ponerModulo(e.lugar, it); poniendo = false }
    else {
        val luces = if (desde >= 0) setOf(desde) + (if (cerca >= 0) setOf(1000 + cerca) else emptySet()) else if (hacia >= 0) setOf(1000 + hacia) else emptySet()
        val mm by rememberUpdatedState(m); val vuelve by rememberUpdatedState { x: Int, sale: Boolean -> // se tocó un módulo mientras un cable esperaba
            val ops = if (sale) mm.salidas(x) else mm.entradas(x)
            if (ops.isEmpty()) nada() else if (ops.size == 1) { if (sale) une(hacia, x * 4) else une(x * 4, desde) } else otro = x
        }
        Canvas(Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = tr("Montaje de módulos") }.pointerInput(e.p.sel) {
            val u = 1.dp.toPx()
            fun plano() = Plano(size.width.toFloat(), size.height.toFloat(), u, false)
            // El enchufe más cercano al dedo. Se busca lejos, porque el dedo es más grande que él.
            fun entradaEn(p: Offset, radio: Float): Int { val pl = plano(); return (0..BORDE).flatMap { i -> mm.entradas(i).indices.map { i * 4 + it } }.minByOrNull { val q = pl.entrada(mm, it / 4, it % 4); hypot((q.x - p.x) * .6f, q.y - p.y) }?.takeIf { val q = pl.entrada(mm, it / 4, it % 4); hypot((q.x - p.x) * .6f, q.y - p.y) < radio } ?: -1 }
            fun salidaEn(p: Offset, radio: Float): Int { val pl = plano(); return (0..BORDE).flatMap { i -> mm.salidas(i).indices.map { i * 4 + it } }.minByOrNull { val q = pl.sale(mm, it / 4, it % 4); hypot((q.x - p.x) * .6f, q.y - p.y) }?.takeIf { val q = pl.sale(mm, it / 4, it % 4); hypot((q.x - p.x) * .6f, q.y - p.y) < radio } ?: -1 }
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); val p0 = d.position; val pl = plano(); val x = pl.en(p0); val caja = x?.let(pl::lugar)
                // En un módulo, el tercio izquierdo son sus entradas, el derecho sus salidas y el centro lo mueve.
                val enBorde = p0.x < pl.borde + 6 * u; val enSalida = p0.x > pl.w - pl.borde - 6 * u
                val sale = if (enBorde || (caja != null && p0.x > caja.right - caja.width * .3f)) salidaEn(p0, 26 * u) else -1
                val entra = if (enSalida || (caja != null && p0.x < caja.left + caja.width * .3f)) entradaEn(p0, 26 * u) else -1
                val yaDesde = desde; val yaHacia = hacia; var mueve = false; var ultima = p0; var suelta = -1
                while (true) {
                    val v = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; ultima = v.position; if (!v.pressed) break
                    if (!mueve && (ultima - p0).getDistance() > 7 * u) {
                        mueve = true; hacia = -1; otro = -1
                        // Tirar de una entrada ocupada saca su cable, para llevarlo a otra parte.
                        if (sale >= 0) desde = sale else if (entra >= 0 && mm.cables[entra] >= 0) { desde = mm.cables[entra]; suelta = entra } else { desde = -1; if (x != null && mm.modulo(x) != null) arrastra = x }
                    }
                    if (mueve) { dedo = ultima; cerca = if (desde >= 0) entradaEn(ultima, 30 * u) else -1 }
                    v.consume()
                }
                if (mueve) {
                    val a = arrastra; val b = pl.en(ultima); val o = desde; val fin = cerca
                    dedo = null; arrastra = -1; cerca = -1
                    if (a >= 0) { if (b != null && b != a) e.permutar(a, b) }
                    else if (o >= 0) {
                        if (suelta >= 0 && fin != suelta) { if (fin >= 0) e.mudar(suelta, fin) else { e.unir(suelta / 4, suelta % 4, -1) }; nada() }
                        else if (suelta >= 0) nada()
                        else if (fin >= 0) une(fin, o)
                        else if (b != null && b != o / 4 && mm.entradas(b).isNotEmpty()) { desde = o; vuelve(b, false) } else nada()
                    }
                } else if (yaDesde >= 0) { if (entra >= 0) une(entra, yaDesde) else if (x != null || enSalida) vuelve(x ?: BORDE, false) else if (sale >= 0) { nada(); desde = sale } }
                else if (yaHacia >= 0) { if (sale >= 0) une(yaHacia, sale) else if (x != null || enBorde) vuelve(x ?: BORDE, true) else nada() }
                else { if (x != null) e.lugar = x; if (sale >= 0) desde = sale else if (entra >= 0) hacia = entra else if (x != null && mm.modulo(x) == null) poniendo = true }
            }
        }) {
            montaje(e, m, false, medidor, l.normal, l.angosta, e.lugar, luces, arrastra); val u = 1.dp.toPx(); val p = dedo ?: return@Canvas; val pl = Plano(size.width, size.height, u, false)
            if (arrastra >= 0) { val q = m.modulo(arrastra)!!; val t = pl.lugar(0).size; drawRoundRect(q.grupo.color.copy(alpha = .75f), p - Offset(t.width / 2, t.height / 2), t, CornerRadius(11 * u)); pl.en(p)?.let { val r = pl.lugar(it); drawRoundRect(C.claro, r.topLeft, r.size, CornerRadius(11 * u), style = Stroke(2.5f * u)) } }
            else if (desde >= 0) { val a = pl.sale(m, desde / 4, desde % 4); val b = if (cerca >= 0) pl.entrada(m, cerca / 4, cerca % 4) else p; drawPath(cable(a, b, u), m.colorDe(desde).copy(alpha = .35f), style = Stroke(9 * u, cap = StrokeCap.Round)); drawPath(cable(a, b, u), Color.White, style = Stroke(3 * u, cap = StrokeCap.Round)); drawCircle(Color.White, 6 * u, b) }
        }
    }
    Row(Modifier.fillMaxWidth().height(94.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x8C040309)).padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        val q = m.modulo(e.lugar)
        if (otro >= 0 && espera) { // el módulo tiene varias: se elige con un botón grande
            val sale = hacia >= 0; val ops = if (sale) m.salidas(otro) else m.entradas(otro)
            Texto(nombreDe(m, otro, sale), 15.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.width(110.dp), lineas = 2)
            ops.forEachIndexed { k, n -> Boton(n, Modifier.weight(1f).fillMaxHeight(), true, if (sale) m.colorDe(otro * 4 + k) else if (m.de(otro, k) < 0) c else m.colorDe(m.de(otro, k)), 17.sp) { if (sale) une(hacia, otro * 4 + k) else une(otro * 4 + k, desde) } }
        } else if (hacia >= 0 && m.cables[hacia] >= 0) {
            val o = m.cables[hacia]; Texto(tr("Ahora viene de {0}", nombreDe(m, o / 4, true) + ", " + tr(m.salidas(o / 4)[o % 4])), 15.sp, C.lila, lineas = 2, modifier = Modifier.weight(1f).padding(start = 8.dp)); Boton("Sacar el cable", Modifier.width(170.dp).fillMaxHeight(), true, C.rojo, 16.sp) { une(hacia, -1) }
        } else if (q == null) {
            Texto("Arrastra de una salida a una entrada para unirlas. Arrastra un módulo desde su centro para cambiarlo de lugar.", 14.sp, C.lila, lineas = 3, modifier = Modifier.weight(1f).padding(start = 8.dp)); Boton("Poner un módulo", Modifier.width(150.dp).fillMaxHeight(), true, c, 15.sp) { nada(); poniendo = true }
        } else {
            Column(Modifier.width(104.dp).fillMaxHeight(), Arrangement.spacedBy(5.dp)) { Boton("Cambiar", Modifier.fillMaxWidth().weight(1f), poniendo, q.grupo.color, 14.sp) { nada(); poniendo = !poniendo }; Boton("Quitar", Modifier.fillMaxWidth().weight(1f), tam = 14.sp) { nada(); poniendo = false; e.ponerModulo(e.lugar, 0) } }
            Row(Modifier.weight(1f), Arrangement.Start) { q.perillas.indices.forEach { PerillaDeModulo(e, m, e.lugar, it, 64, 54) } }
            if (q.entradas.isNotEmpty()) Entradas(m, e.lugar, q, hacia) { poniendo = false; nada(); hacia = it }
        }
    }
}

/** Las entradas del módulo como botones grandes: las que tienen cable van con el color de donde viene. */
@Composable
private fun RowScope.Entradas(m: Montaje, i: Int, q: Modulo, hacia: Int, elegir: (Int) -> Unit) = Column(Modifier.width(if (q.entradas.size > 2) 176.dp else 90.dp).fillMaxHeight(), Arrangement.spacedBy(5.dp)) {
    for (f in q.entradas.indices.chunked(if (q.entradas.size > 2) 2 else 1)) Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(5.dp)) {
        for (k in f) { val c = m.de(i, k); Boton(q.entradas[k], Modifier.weight(1f).fillMaxHeight().then(if (hacia == i * 4 + k) Modifier.border(2.dp, C.claro, RoundedCornerShape(8.dp)) else Modifier), c >= 0, if (c >= 0) m.colorDe(c) else C.tecla, 13.sp, etiqueta = tr("Entrada {0}", tr(q.entradas[k]))) { elegir(i * 4 + k) } }
        if (f.size == 1 && q.entradas.size > 2) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Elegir(e: Estudio, m: Montaje, modifier: Modifier, poner: (Int) -> Unit) = Column(modifier, Arrangement.spacedBy(5.dp)) {
    // Por grupos, para encontrarlos por color.
    val lista = MODULOS.indices.drop(1).sortedBy { MODULOS[it]!!.grupo.ordinal }
    for (f in lista.chunked(6)) Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(5.dp)) {
        for (n in f) { val q = MODULOS[n]!!; val si = m.modulos[e.lugar] == n
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(listOf(q.grupo.color.copy(alpha = if (si) .7f else .3f), Color(0xFF111726)))).tocable(tr("Poner {0}", tr(q.nombre))) { poner(n) }.padding(horizontal = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Icono(q.dibujo, q.grupo.color, Modifier.size(21.dp), 2.2f); Column { Texto(q.nombre, 14.sp, C.claro, FontWeight.SemiBold); Texto(q.bajada, 11.sp, C.lila, ancho = Ancho.ANGOSTA) }
            }
        }
        repeat(6 - f.size) { Spacer(Modifier.weight(1f)) }
    }
}
