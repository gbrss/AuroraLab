package cl.kadmiel.auroralab

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** La cámara en unidades de la interfaz, con x contada desde el borde de su barra. */
internal data class Ojo(val x: Dp, val y: Dp, val radio: Dp)

@Composable
internal fun ojo(e: Estudio, izquierda: Boolean): Ojo? { val c = e.camara?.takeIf { it.izquierda == izquierda } ?: return null; return with(LocalDensity.current) { Ojo(c.x.toDp(), c.y.toDp(), c.radio.toDp()) } }

private class Ir(val nombre: String, val si: Boolean, val fondo: List<Color>, val luz: Color, val nivel: () -> Float, val accion: () -> Unit)
internal const val ALTO = 44f   // cada botón con su espacio
private const val MENU = 58f   // lo que ocupa el botón de Menú

/** Cómo se reparte la lista cuando hay una cámara: lo que mide cada botón, y el tramo de arriba, el espacio y el tramo de abajo. */
internal class Corte(val alto: Float, val arriba: Float, val hueco: Float, val abajo: Float) {
    companion object {
        private const val AIRE = 9f    // entre el borde de la cámara y el del espacio
        private const val MINIMO = 38f; private const val MAXIMO = 56f

        /** El espacio queda centrado en la cámara, y los botones crecen o se achican un poco para llenar justo lo que hay antes. */
        fun de(total: Float, camara: Float?, radio: Float): Corte {
            if (camara == null) return Corte(ALTO, total, 0f, 0f)
            val medio = max(20f, radio + AIRE); val antes = (camara - medio).coerceAtLeast(0f)
            val caben = floor(antes / MINIMO).toInt()
            val alto = if (caben == 0) ALTO else (antes / caben).coerceAtMost(MAXIMO)
            val arriba = caben * alto
            // Si aún sobra, el espacio crece igual hacia los dos lados.
            val hueco = (2 * (camara - arriba).coerceAtLeast(medio)).coerceAtMost(total - arriba)
            // Con la cámara en la esquina, lo que sobra abajo no alcanza para un botón.
            return Corte(alto, arriba, hueco, (total - arriba - hueco - 4).let { if (it < 24f) 0f else it })
        }
    }
}

/** La barra izquierda: Menú arriba, fijo, y una sola lista que se desliza. Si la cámara está de este lado, la lista pasa por detrás del diseño que la rodea. */
@Composable
internal fun Riel(e: Estudio) {
    val foco = androidx.compose.ui.platform.LocalFocusManager.current; val ojo = ojo(e, true); val esquina = ojo != null && ojo.y.value < MENU
    Column(Modifier.width(66.dp).fillMaxHeight().background(C.riel).padding(5.dp, 5.dp, 5.dp, 0.dp)) {
        if (ojo != null && esquina) Spacer(Modifier.height((ojo.y + ojo.radio).coerceAtMost(60.dp)))
        Column(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).background(if (e.vista == Vista.MENU) C.activo else Color.Transparent).tocable("Menú") { foco.clearFocus(); e.alternarMenu() }, Arrangement.Center, Alignment.CenterHorizontally) {
            Box { Logo(Modifier.size(24.dp)); if (e.nueva != null) Box(Modifier.align(Alignment.TopEnd).offset(5.dp, (-2).dp).size(10.dp).clip(CircleShape).background(C.ambar)) }
            Texto("Menú", 12.sp, C.claro, FontWeight.SemiBold)
        }
        Spacer(Modifier.height(5.dp))
        val enMaquina = e.vista == Vista.MAQUINA || e.vista == Vista.PRESETS || e.vista == Vista.GRABACIONES
        val lista = e.p.pistas.map { q -> Ir(q.nombre, enMaquina && e.p.sel == q.id, q.tipo.placa, q.tipo.color, { e.niveles[q.id] }) { e.elegirPista(q.id) } } + listOf(
            Ir("Rack", e.vista == Vista.AGREGAR, listOf(Color(0xFF1D1940), C.riel), C.lila, { 0f }) { e.vista = Vista.AGREGAR },
            Ir("Efectos", e.vista == Vista.EFECTOS, listOf(Color(0xFF17445E), Color(0xFF0A1424)), C.acida, { 0f }) { e.eligiendoEfecto = null; e.vista = Vista.EFECTOS },
            Ir("Mezcla", e.vista == Vista.MEZCLA, listOf(Color(0xFF231E5C), Color(0xFF0F0C28)), C.calipso, { e.nivel }) { e.vista = Vista.MEZCLA },
            Ir("Máster", e.vista == Vista.MASTER, listOf(Color(0xFF3B1C6B), Color(0xFF120A26)), C.calipso, { e.nivel }) { e.vista = Vista.MASTER },
            Ir("Canción", e.vista == Vista.CANCION, listOf(Color(0xFF1B3A63), Color(0xFF0A1024)), C.calipso, { if (e.p.cancion && e.posicion >= 0) (e.posicion / e.p.porCompas / e.p.compases.coerceAtLeast(1)).toFloat() else 0f }) { e.vista = Vista.CANCION },
            Ir("MIDI", e.vista == Vista.MIDI, listOf(Color(0xFF33206E), Color(0xFF100A2A)), C.fucsia, { if (e.controladores.isEmpty()) 0f else 1f }) { e.vista = Vista.MIDI })
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val total = maxHeight.value
            val c = Corte.de(total, ojo?.takeIf { !esquina }?.let { it.y.value - MENU }, ojo?.radio?.value ?: 0f)
            Lista(e, lista, c, ojo?.let { it.copy(x = it.x - 5.dp) })
        }
    }
}

@Composable
private fun Lista(e: Estudio, lista: List<Ir>, corte: Corte, ojo: Ojo?) {
    val alto = corte.alto; val arriba = corte.arriba; val hueco = corte.hueco; val abajo = corte.abajo
    val u = LocalDensity.current.density; val paso = alto * u
    // El final también cae en un botón entero.
    val tope by rememberUpdatedState(kotlin.math.ceil((lista.size * alto - 4 - arriba - abajo).coerceAtLeast(0f) / alto - .02f).coerceAtLeast(0f) * paso)
    var va by remember { mutableFloatStateOf(0f) }
    if (va > tope) va = tope
    val estado = rememberScrollableState { d -> val antes = va; va = (va - d).coerceIn(0f, tope); antes - va }
    // Al soltar, sigue con el impulso y se detiene con los botones enteros a la vista.
    val impulso = remember(paso) { object : FlingBehavior {
        override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
            val llega = va - exponentialDecay<Float>(1.4f).calculateTargetValue(0f, initialVelocity); val meta = ((llega / paso).roundToInt() * paso).coerceIn(0f, tope)
            AnimationState(va, -initialVelocity).animateTo(meta, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { scrollBy(va - value) }
            return 0f
        }
    } }
    // La rueda del mouse no tiene impulso: se acomoda al terminar.
    LaunchedEffect(estado.isScrollInProgress, tope, paso) { if (!estado.isScrollInProgress) { val meta = ((va / paso).roundToInt() * paso).coerceIn(0f, tope); if (abs(meta - va) > .5f) { kotlinx.coroutines.delay(120); estado.animateScrollBy(va - meta) } } }
    // La máquina que se elige o se agrega queda a la vista.
    val elegido = lista.indexOfFirst { it.si }
    LaunchedEffect(elegido, lista.size, paso, arriba) {
        if (elegido < 0) return@LaunchedEffect
        val y = elegido * paso; val ve = (arriba + abajo + 4) * u - paso; val meta = if (y < va) y else if (y > va + ve) kotlin.math.ceil((y - ve) / paso - .02f) * paso else va
        if (meta != va) estado.animateScrollBy(va - meta.coerceIn(0f, tope))
    }
    Column(Modifier.fillMaxWidth().fillMaxHeight().scrollable(estado, Orientation.Vertical, flingBehavior = impulso)) {
        Tramo(e, lista, alto, Modifier.fillMaxWidth().height(arriba.dp)) { va }
        if (hueco > 0) {
            Diafragma(e, ojo!!, MENU + arriba, Modifier.fillMaxWidth().height(hueco.dp))
            // Empieza en la línea, con el espacio que separa a los botones: al deslizarlos asoman desde ella, igual que arriba.
            if (abajo > 0) Tramo(e, lista, alto, Modifier.fillMaxWidth().height((abajo + 4).dp)) { va + (arriba - 4) * u }
        }
    }
}

/** Una ventana hacia la lista. Las dos miran la misma, cada una su parte. */
@Composable
private fun Tramo(e: Estudio, lista: List<Ir>, paso: Float, modifier: Modifier, desde: () -> Float) = Layout({ lista.forEach { Ficha(e, it) } }, modifier.clipToBounds()) { l, c ->
    val alto = (paso - 4).dp.roundToPx(); val p = l.map { it.measure(Constraints.fixed(c.maxWidth, alto)) }
    layout(c.maxWidth, c.maxHeight) { val d = desde(); p.forEachIndexed { i, x -> val y = (i * paso * density - d).roundToInt(); if (y > -alto && y < c.maxHeight) x.place(0, y) } }
}

@Composable
private fun Ficha(e: Estudio, b: Ir) { val forma = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxSize().clip(forma).background(Brush.verticalGradient(if (b.si) listOf(C.activo, Color(0xFF241F52)) else b.fondo)).then(if (b.si) Modifier.border(2.dp, C.calipso, forma) else Modifier).tocable(b.nombre, accion = b.accion).padding(horizontal = 6.dp), Arrangement.Center) {
        Texto(b.nombre, 13.sp, if (b.si) C.claro else C.lila, FontWeight.SemiBold, Ancho.ANGOSTA)
        Spacer(Modifier.height(3.dp))
        Canvas(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x73000000))) { e.pulso; drawRect(b.luz, size = Size(size.width * b.nivel().coerceIn(.04f, 1f), size.height)) }
    }
}

private val AURORA = listOf(Color(0xFF2DD4BF), Color(0xFF4FB4DE), Color(0xFF7C86FF), Color(0xFF9A6BF7), Color(0xFFE765DB))
private fun aurora(t: Float): Color { val x = t.coerceIn(0f, 1f) * (AURORA.size - 1); val i = x.toInt().coerceAtMost(AURORA.size - 2); return lerp(AURORA[i], AURORA[i + 1], x - i) }

/** El diseño que rodea la cámara: un aro de luz con las barras de AuroraLab, que se mueven con la música. [desde] es dónde empieza en la pantalla. */
@Composable
internal fun Diafragma(e: Estudio, ojo: Ojo, desde: Float, modifier: Modifier) = Canvas(modifier) {
    val u = density; val t = e.pulso / 60f; val n = sqrt(e.nivel.coerceIn(0f, 1f)); val c = Offset(ojo.x.toPx().coerceIn(12 * u, size.width - 12 * u), (ojo.y.toPx() - desde * u).coerceIn(10 * u, size.height - 10 * u)); val r = ojo.radio.toPx()
    // Un riel de luz arriba y otro abajo: los botones pasan por detrás.
    for (y in listOf(1.2f * u, size.height - 1.2f * u)) drawLine(Brush.horizontalGradient(listOf(Color.Transparent, AURORA[0], AURORA[2], AURORA[4], Color.Transparent)), Offset(0f, y), Offset(size.width, y), 1.4f * u, StrokeCap.Round, alpha = .55f + .45f * n)
    drawCircle(Brush.radialGradient(listOf(AURORA[2].copy(alpha = .28f + .4f * n), Color.Transparent), c, r + (16 + 10 * n) * u), r + (16 + 10 * n) * u, c)
    // Las barras llenan lo que queda a cada lado de la cámara.
    val paso = 5 * u; val libre = r + 8 * u; var k = 0; var x = c.x + libre
    fun barra(x: Float, k: Int) { val f = .5f + .5f * sin(k * 1.9f + t * 5.2f); val h = (size.height - 12 * u) * (.16f + (.12f + .72f * n) * f) * (1 - k * .06f).coerceAtLeast(.4f); drawLine(aurora(x / size.width), Offset(x, c.y.coerceIn(h / 2 + 5 * u, max(h / 2 + 5 * u, size.height - h / 2 - 5 * u)) - h / 2), Offset(x, c.y.coerceIn(h / 2 + 5 * u, max(h / 2 + 5 * u, size.height - h / 2 - 5 * u)) + h / 2), 2.6f * u, StrokeCap.Round) }
    while (x <= size.width - 2 * u) { barra(x, k++); x += paso }
    k = 0; x = c.x - libre; while (x >= 2 * u) { barra(x, k++); x -= paso }
    // El aro, con un brillo que da la vuelta.
    drawCircle(Color(0xFF030208), r + 1.5f * u, c)
    drawCircle(Brush.sweepGradient(AURORA + AURORA[0], c), r + 3 * u, c, style = Stroke(2 * u))
    val g = t * 1.4f; for (j in 0..7) { val a = g - j * .11f; drawCircle(Color.White.copy(alpha = (.85f - j * .1f) * (.35f + .65f * n)), (1.5f - j * .12f) * u, Offset(c.x + cos(a) * (r + 3 * u), c.y + sin(a) * (r + 3 * u))) }
}
