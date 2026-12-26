package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val MARCO = Color(0x6B040309)

/** Verbo: arriba lo que canta y con qué; al lado, cómo es la voz. */
@Composable
internal fun Verbo(e: Estudio) = if (e.editandoLetra) EditorDeLetra(e) else Cuerpo(e, Tipo.VERBO) {
    val c = Tipo.VERBO.color
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(MARCO).padding(6.dp), Arrangement.spacedBy(5.dp)) {
        when (fuente(e)) { 0 -> LoQueDice(e, Modifier.fillMaxWidth().weight(1f)); 1 -> VozGrabada(e, Modifier.fillMaxWidth().weight(1f)); else -> OtraMaquina(e, Modifier.fillMaxWidth().weight(1f)) }
        Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(5.dp)) { Paso(e, Vb.FUENTE, FUENTES, Modifier.weight(1f)); Paso(e, Vb.MODO, MODOS_VERBO, Modifier.weight(1f)); Paso(e, Vb.VOCES, VOCES_VERBO, Modifier.weight(1f)) }
    }
    Grupo(e, "Voz", c, Vb.BOCA, Vb.TIMBRE, Vb.HUMANO, Vb.AIRE, paso = 50.dp, tam = 44.dp)
    Grupo(e, "Habla", c, Vb.CONSONANTES, Vb.RAPIDEZ, Vb.VELOCIDAD, Vb.BANDAS, paso = 67.dp, tam = 44.dp)
    Grupo(e, "Tono", c, Vb.DESLIZAR, Vb.SUB, Vb.RITMO, Vb.FONDO, Vb.CORO, Vb.ANCHURA, paso = 48.dp, tam = 42.dp)
    Grupo(e, "Forma", c, Vb.ATAQUE, Vb.SOLTAR, paso = 52.dp, tam = 44.dp)
    Volumen(e, Vb.VOLUMEN)
}

private fun fuente(e: Estudio) = (e.vivo(e.p.sel, Vb.FUENTE) * 2).roundToInt()

/** Un parámetro de pocas posiciones: tocarlo pasa a la siguiente. */
@Composable
private fun Paso(e: Estudio, i: Int, op: List<String>, modifier: Modifier) {
    val q = Tipo.VERBO.params[i]; val k = (e.vivo(e.p.sel, i) * (op.size - 1)).roundToInt(); val d = e.p.sel * PARAMS + i
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.tecla).tocable(tr("{0}: {1}, cambiar", tr(q.nombre), tr(op[k]))) { if (e.asignando) e.esperar(e.p.sel, i) else { e.marcar(); e.param(e.p.sel, q, (k + 1) % op.size / (op.size - 1f)); e.pantalla = null; if (i == Vb.FUENTE) e.editandoLetra = false } }, Arrangement.Center, Alignment.CenterHorizontally) {
        Texto(q.nombre, 11.sp, C.lila, ancho = Ancho.ANGOSTA); Texto(op[k], 14.sp, if (e.esperando == d) C.rojo else if (e.asignando) C.fucsia else C.claro, FontWeight.SemiBold, Ancho.ANGOSTA)
    }
}

/** La sílaba que suena ahora en el patrón, o -1. */
private fun ahora(e: Estudio, dicen: List<Nota>, turnos: IntArray, n: Int): Int {
    if (e.posicion < 0 || e.p.cancion || n == 0) return -1
    val t = (e.posicion % e.patron.pasos).toFloat(); var r = -1; var en = -1f
    dicen.forEachIndexed { i, q -> if (q.inicio <= t && t < q.inicio + q.largo && q.inicio >= en) { r = turnos[i] % n; en = q.inicio } }
    return r
}

/** La letra con la sílaba que suena encendida, y una boca que se mueve con ella. */
@Composable
private fun LoQueDice(e: Estudio, modifier: Modifier) = Row(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).then(if (e.editandoLetra) Modifier.border(1.5.dp, Tipo.VERBO.color, RoundedCornerShape(8.dp)) else Modifier).tocable("Escribir la letra") { e.editandoLetra = !e.editandoLetra }.padding(horizontal = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    val letra = e.letra; val sil = remember(letra) { e.silabas(letra) }; val notas = e.patron.visibles; val turnos = remember(notas) { Canto.turnos(notas) }
    val va = if ((e.vivo(e.p.sel, Vb.MODO)) > .5f) -1 else ahora(e, notas, turnos, sil.size)
    Boca(e, sil.getOrNull(va), Modifier.size(58.dp, 44.dp))
    if (sil.isEmpty()) Texto("Toca aquí y escribe lo que va a cantar", 14.sp, C.lila, modifier = Modifier.weight(1f), lineas = 2)
    else {
        // Se ven unas pocas alrededor de la que suena.
        val desde = max(0, va - 3); val texto = sil.drop(desde).take(14)
        androidx.compose.foundation.text.BasicText(androidx.compose.ui.text.buildAnnotatedString {
            texto.forEachIndexed { i, s -> if (i > 0) append(" · "); if (desde + i == va) { pushStyle(androidx.compose.ui.text.SpanStyle(C.claro, fontWeight = FontWeight.Bold)); append(s); pop() } else append(s) }
        }, Modifier.weight(1f), TextStyle(Tipo.VERBO.color, 16.sp, lineHeight = 20.sp, fontFamily = LocalLetras.current.angosta), overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, maxLines = 3)
    }
}

/** Qué tan abierta y qué tan ancha va la boca en cada vocal. */
private fun forma(s: String?): Pair<Float, Float> = when (s?.lowercase()?.lastOrNull { it in "aeiouáéíóúü" }) { 'a', 'á' -> 1f to .8f; 'e', 'é' -> .6f to .95f; 'i', 'í' -> .32f to 1f; 'o', 'ó' -> .8f to .5f; 'u', 'ú', 'ü' -> .42f to .36f; else -> .7f to .75f }

@Composable
private fun Boca(e: Estudio, dice: String?, modifier: Modifier) = Canvas(modifier) {
    e.pulso  // se vuelve a dibujar en cada cuadro
    val n = sqrt(e.niveles[e.p.sel]).coerceIn(0f, 1f); val (alta, ancha) = forma(dice)
    val w = size.width * (.62f + (.36f * ancha - .1f) * n); val h = size.height * (.1f + .84f * alta * n); val c = Offset(size.width / 2, size.height / 2); val color = Tipo.VERBO.color
    fun labios(kw: Float, kh: Float) = Path().apply { val a = w * kw / 2; val b = h * kh / 2; moveTo(c.x - a, c.y); cubicTo(c.x - a * .55f, c.y - b * 1.25f, c.x - a * .12f, c.y - b * 1.05f, c.x, c.y - b * .86f); cubicTo(c.x + a * .12f, c.y - b * 1.05f, c.x + a * .55f, c.y - b * 1.25f, c.x + a, c.y); cubicTo(c.x + a * .5f, c.y + b * 1.35f, c.x - a * .5f, c.y + b * 1.35f, c.x - a, c.y); close() }
    val fuera = labios(1f, 1f); drawPath(fuera, Brush.verticalGradient(listOf(Color(0xFF3A0F28), Color(0xFF120410)), c.y - h / 2, c.y + h / 2))
    if (n > .12f) clipPath(fuera) {
        drawRoundRect(Color(0xE6FFF4FA), Offset(c.x - w * .3f, c.y - h * .62f), Size(w * .6f, h * .3f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        drawOval(Color(0xFFE0527F), Offset(c.x - w * .26f, c.y + h * .16f), Size(w * .52f, h * .5f))
    }
    drawPath(fuera, color.copy(alpha = .25f + .3f * n), style = Stroke(7.dp.toPx())); drawPath(fuera, color, style = Stroke(2.6.dp.toPx()))
}

/** La grabación con que canta. */
@Composable
private fun VozGrabada(e: Estudio, modifier: Modifier) {
    val u = e.muestras; val z = u.todas.firstOrNull(); LaunchedEffect(z?.audio) { z?.let { u.mirar(it.audio) } }
    Row(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Elegir o grabar la voz") { e.vista = Vista.GRABACIONES }.padding(horizontal = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        if (z == null) { Icono(MICROFONO, Tipo.VERBO.color, Modifier.size(30.dp), 2f); Texto("Toca aquí para grabar tu voz o importar una", 14.sp, C.lila, modifier = Modifier.weight(1f), lineas = 2) }
        else Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp)) {
            Texto(if (e.p.sel in u.cargando) "Cargando…" else z.nombre, 13.sp, C.claro, FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                val o = u.entera(z.audio)?.onda ?: return@Canvas; val n = o.size / 2; val m = size.height / 2; val paso = 3.dp.toPx(); var x = 0f
                while (x < size.width) { val a = (x / size.width * n).toInt(); val b = max(a + 1, ((x + paso) / size.width * n).toInt()).coerceAtMost(n); var hi = 0f; for (i in a until b) hi = max(hi, max(-o[i * 2], o[i * 2 + 1])); val h = max(1f, hi * m); drawRoundRect(Tipo.VERBO.color, Offset(x, m - h), Size(paso * .62f, h * 2), androidx.compose.ui.geometry.CornerRadius(paso)); x += paso }
            }
        }
        if (z != null) Icono(MICROFONO, C.lila, Modifier.size(20.dp), 2.2f)
    }
}

/** De cuál de las otras máquinas toma la voz. */
@Composable
private fun OtraMaquina(e: Estudio, modifier: Modifier) {
    val otras = e.p.pistas.filter { it.id != e.p.sel }; val oye = (e.pista.valores[Vb.ESCUCHA] * (PISTAS - 1)).roundToInt()
    // Al abrir, la elegida queda a la vista.
    val u = LocalDensity.current.density; val donde = rememberScrollState((max(0, otras.indexOfFirst { it.id == oye }) * 72 * u - 30 * u).toInt().coerceAtLeast(0))
    Row(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).horizontalScroll(donde).padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (otras.isEmpty()) Texto("Agrega otra máquina desde el Rack para cantar con ella", 14.sp, C.lila, lineas = 2)
        otras.forEach { t ->
            val si = t.id == oye
            Column(Modifier.width(66.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if (si) t.tipo.color else C.tecla).tocable(tr("Cantar con {0}", tr(t.nombre))) { e.marcar(); e.param(e.p.sel, Tipo.VERBO.params[Vb.ESCUCHA], t.id / (PISTAS - 1f)); e.pantalla = null }.padding(4.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Icono(t.tipo.dibujo, if (si) C.fondo else t.tipo.color, Modifier.size(22.dp), 2.2f); Texto(t.nombre, 12.sp, if (si) C.fondo else C.claro, FontWeight.SemiBold, Ancho.ANGOSTA)
            }
        }
    }
}

/** Dónde se escribe la letra. Va arriba, donde el teclado del teléfono no la tapa, y abajo queda el piano para probarla. */
@Composable
private fun EditorDeLetra(e: Estudio) = Placa(Tipo.VERBO.placa) {
    val foco = LocalFocusManager.current; val c = Tipo.VERBO.color; val propia = e.letraPropia
    var texto by remember(e.p.sel, e.pista.actual, propia) { mutableStateOf(e.letra) }
    val suena = e.letra; LaunchedEffect(suena) { if (e.letra != texto) texto = e.letra }   // la de ahora: escribiendo rápido, `suena` ya quedó atrás
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Texto("Letra", 20.sp, C.claro, FontWeight.Bold, Ancho.ANCHA, modifier = Modifier.width(92.dp).padding(start = 4.dp))
        Boton("Para todos los patrones", Modifier.weight(1f).fillMaxHeight(), !propia, c, 14.sp) { e.apartarLetra(false) }
        Boton(tr("Solo para {0}", e.pista.actual), Modifier.weight(1f).fillMaxHeight(), propia, c, 14.sp) { e.apartarLetra(true) }
        Boton("Listo", Modifier.width(92.dp).fillMaxHeight(), true, c, 15.sp) { foco.clearFocus(); e.editandoLetra = false }
    }
    BasicTextField(texto, { texto = Canto.limpiar(it); e.ponerLetra(texto) }, Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(9.dp)).background(C.fondo).border(1.5.dp, c, RoundedCornerShape(9.dp)).padding(12.dp, 9.dp).semantics { contentDescription = tr("Letra") }, textStyle = TextStyle(C.claro, 19.sp, lineHeight = 25.sp, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(c))
    Texto("Cada nota canta una sílaba. Un guion bajo la alarga una nota más (lu_na) y un apóstrofo une dos palabras (te'amo).", 13.sp, C.lila, lineas = 2, modifier = Modifier.fillMaxWidth().height(34.dp))
    FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp)); Teclado(e, Modifier.fillMaxWidth().weight(1f))
}
