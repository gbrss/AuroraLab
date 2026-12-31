package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.kadmiel.auroralab.recursos.Res
import cl.kadmiel.auroralab.recursos.saira_ancha_bold
import cl.kadmiel.auroralab.recursos.roboto_400
import cl.kadmiel.auroralab.recursos.roboto_600
import cl.kadmiel.auroralab.recursos.roboto_700
import cl.kadmiel.auroralab.recursos.roboto_800
import cl.kadmiel.auroralab.recursos.saira_angosta_medium
import cl.kadmiel.auroralab.recursos.saira_angosta_semibold
import cl.kadmiel.auroralab.recursos.saira_bold
import cl.kadmiel.auroralab.recursos.saira_regular
import cl.kadmiel.auroralab.recursos.saira_semibold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.Font as FuenteRes

/** Los colores de la interfaz, según la skin. */
object C {
    private val t get() = Pintura.tinte
    val fondo get() = Color(t.fondo); val riel get() = Color(t.riel); val tecla get() = Color(t.tecla); val activo get() = Color(t.activo)
    val calipso get() = Color(t.calipso); val acida get() = Color(t.acida); val violeta get() = Color(t.violeta); val indigo get() = Color(t.indigo); val fucsia get() = Color(t.fucsia)
    val claro get() = Color(t.claro); val lila get() = Color(t.lila); val rotulo get() = Color(t.rotulo); val rojo get() = Color(t.rojo); val apagado get() = Color(t.apagado); val ambar get() = Color(t.ambar)
}
/** Un color de Aurora, 0xAARRGGBB, llevado a la skin. */
fun T(argb: Long) = Color(Pintura.tinte.pinta(argb.toInt()))
/** Con una foto de fondo, las placas la dejan ver. */
fun Color.sobreFoto(parte: Float) = if (Pintura.tinte.skin.imagen.isEmpty()) this else copy(alpha = alpha * parte)
/** Lo mismo para el piano, que en una skin clara no se da vuelta. */
fun Tp(argb: Long) = Color(Pintura.tinte.tecla(argb.toInt()))
private fun Tm(argb: Long) = Color(Pintura.tinte.maquina(argb.toInt()))

class Letras(val normal: FontFamily, val angosta: FontFamily, val ancha: FontFamily)
val LocalLetras = staticCompositionLocalOf<Letras> { error("sin tipografía") }

@Composable
fun ConLetras(contenido: @Composable () -> Unit) {
    val l = Letras(
        FontFamily(FuenteRes(Res.font.saira_regular, FontWeight.Normal), FuenteRes(Res.font.saira_semibold, FontWeight.SemiBold), FuenteRes(Res.font.saira_bold, FontWeight.Bold)),
        FontFamily(FuenteRes(Res.font.saira_angosta_medium, FontWeight.Normal), FuenteRes(Res.font.saira_angosta_semibold, FontWeight.SemiBold)),
        FontFamily(FuenteRes(Res.font.saira_ancha_bold, FontWeight.Bold))
    )
    // Saira no tiene letras cirílicas: el ruso va entero en Roboto Condensed.
    val r = Letras(
        FontFamily(FuenteRes(Res.font.roboto_400, FontWeight.Normal), FuenteRes(Res.font.roboto_600, FontWeight.SemiBold), FuenteRes(Res.font.roboto_700, FontWeight.Bold)),
        FontFamily(FuenteRes(Res.font.roboto_400, FontWeight.Normal), FuenteRes(Res.font.roboto_600, FontWeight.SemiBold)),
        FontFamily(FuenteRes(Res.font.roboto_800, FontWeight.Bold))
    )
    CompositionLocalProvider(LocalLetras provides if (Idioma.codigo == "ru") r else l, content = contenido)
}

enum class Ancho { NORMAL, ANGOSTA, ANCHA }

@Composable
fun Texto(t: String, tam: TextUnit = 13.sp, color: Color = C.calipso, peso: FontWeight = FontWeight.Normal, ancho: Ancho = Ancho.NORMAL, alinear: TextAlign = TextAlign.Start, lineas: Int = 1, modifier: Modifier = Modifier) {
    val l = LocalLetras.current
    val f = when (ancho) { Ancho.NORMAL -> l.normal; Ancho.ANGOSTA -> l.angosta; Ancho.ANCHA -> l.ancha }
    BasicText(tr(t), modifier, TextStyle(color = color, fontSize = tam, lineHeight = tam * 1.2f, fontFamily = f, fontWeight = peso, textAlign = alinear), overflow = TextOverflow.Ellipsis, maxLines = lineas, softWrap = lineas > 1,
        // Lo que no cabe se achica un poco antes de cortarse: los idiomas no miden lo mismo.
        autoSize = TextAutoSize.StepBased(minFontSize = tam * .74f, maxFontSize = tam, stepSize = .5.sp))
}

@Composable
fun Modifier.tocable(etiqueta: String? = null, activo: Boolean = true, accion: () -> Unit): Modifier {
    val e = etiqueta?.let { tr(it) }; val m = if (e != null) semantics { contentDescription = e } else this
    return m.clickable(remember { MutableInteractionSource() }, null, activo, role = Role.Button, onClick = accion)
}

@Composable
fun Boton(t: String, modifier: Modifier = Modifier, encendido: Boolean = false, color: Color = C.calipso, tam: TextUnit = 13.sp, tenue: Boolean = false, etiqueta: String? = null, forma: Shape = RoundedCornerShape(8.dp), accion: () -> Unit) {
    Box(modifier.clip(forma).background(if (encendido) color else C.tecla).tocable(etiqueta, accion = accion), Alignment.Center) {
        Texto(t, tam, if (encendido) C.fondo else if (tenue) C.apagado else C.claro, FontWeight.SemiBold)
    }
}

private val trazos = HashMap<String, Path>()
fun trazo(d: String) = trazos.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Dibuja un ícono hecho sobre una grilla de 24. */
@Composable
fun Icono(d: String, color: Color, modifier: Modifier = Modifier, grosor: Float = 2f, relleno: Boolean = false) = Canvas(modifier) {
    val k = size.minDimension / 24f
    scale(k, k, Offset.Zero) { drawPath(trazo(d), color, style = if (relleno) androidx.compose.ui.graphics.drawscope.Fill else Stroke(grosor, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/** Marco hundido, como los de un equipo de rack. */
@Composable
fun Seccion(titulo: String?, modifier: Modifier = Modifier, color: Color = C.lila, alTocar: (() -> Unit)? = null, contenido: @Composable () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(9.dp)).background(T(0x6B040309)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (titulo != null) Texto(titulo, 12.sp, color, FontWeight.SemiBold, modifier = (if (alTocar == null) Modifier.align(Alignment.Start) else Modifier.fillMaxWidth().tocable(tr("Sonido de {0}", tr(titulo)), accion = alTocar)).then(Modifier.margen(8, 5)))
        Box(Modifier.weight(1f), Alignment.Center) { contenido() }
    }
}

val Tipo.color get() = when (this) { Tipo.ACIDA -> C.acida; Tipo.PULSO -> Tm(0xFFA855F7); Tipo.PRISMA -> Tm(0xFF7C86FF); Tipo.VELO -> Tm(0xFFE667DC); Tipo.COBRE -> Tm(0xFFF2A26B); Tipo.GIRO -> Tm(0xFFFF7F93); Tipo.FIBRA -> Tm(0xFF9FE36B); Tipo.MAREA -> Tm(0xFF55BFFA); Tipo.PIXEL -> Tm(0xFFFFD95E); Tipo.CINTA -> Tm(0xFFF1DDB8); Tipo.VERBO -> Tm(0xFFFF9BC2); Tipo.TRAMA -> Tm(0xFFBFD6F2) }
val Tipo.placa get() = when (this) { Tipo.ACIDA -> listOf(T(0xFF123C46), T(0xFF0A1424)); Tipo.PULSO -> listOf(T(0xFF3B1C6B), T(0xFF120A26)); Tipo.PRISMA -> listOf(T(0xFF27307F), T(0xFF0C0E2C)); Tipo.VELO -> listOf(T(0xFF5E2260), T(0xFF1B0A26)); Tipo.COBRE -> listOf(T(0xFF63361F), T(0xFF1C0D14)); Tipo.GIRO -> listOf(T(0xFF692438), T(0xFF1D0A18)); Tipo.FIBRA -> listOf(T(0xFF24502B), T(0xFF0A1716)); Tipo.MAREA -> listOf(T(0xFF134A78), T(0xFF081227)); Tipo.PIXEL -> listOf(T(0xFF56470F), T(0xFF181207)); Tipo.CINTA -> listOf(T(0xFF51453F), T(0xFF151018)); Tipo.VERBO -> listOf(T(0xFF6A2350), T(0xFF1A0A1E)); Tipo.TRAMA -> listOf(T(0xFF33445F), T(0xFF0A0F1B)) }
val Tipo.dibujo get() = when (this) { Tipo.ACIDA -> "M3 18L12 5v13L21 5"; Tipo.PULSO -> "M5 9v10M10 4v15M15 8v11M20 12v7"; Tipo.PRISMA -> "M12 4L3 19h18zM12 4v15"; Tipo.VELO -> "M3 18c4 0 3-12 7-12s3 9 6 9 2-6 5-6"; Tipo.COBRE -> "M12 3v5M8 8h8l2 9H6zM10 17a2 2 0 0 0 4 0"; Tipo.GIRO -> "M5 4v16M10 4v11M15 4v14M20 4v8"; Tipo.FIBRA -> "M4 5c5 5 11 5 16 0M4 12h16M4 19c5-5 11-5 16 0"; Tipo.MAREA -> "M2 9l6-4v8l6-4v8l6-4M2 17l6-3"; Tipo.PIXEL -> "M4 16v-4h4V8h4v4h4v4h4"; Tipo.CINTA -> "M3 6h18v12H3zM6 11.500a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M14 11.500a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"; Tipo.VERBO -> "M3 11c3-1 5-4 7-4 1 0 1 1 2 1s1-1 2-1c2 0 4 3 7 4-2 4-5 7-9 7s-7-3-9-7zM3 11h18"; Tipo.TRAMA -> "M5 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4M19 16a2 2 0 1 0 0 4a2 2 0 1 0 0-4M19 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4M7 6c7 0 3 12 10 12M5 16v4M5 8c0 6 8 4 12-1" }

/** El color de un control también cuenta en qué va la asignación al controlador. */
private fun Estudio.tinte(d: Int, color: Color) = if (esperando == d) C.rojo else if (asignando) C.fucsia else color

@Composable
fun Perilla(e: Estudio, pista: Int, par: Par, tam: Dp = 46.dp, ancho: Dp = 58.dp, color: Color = C.acida, nombre: String = par.nombre, grupo: String = "") {
    val d = pista * PARAMS + par.i
    PerillaLibre(nombre, e.valor(pista, par.i), tam, ancho, e.tinte(d, color), par.inicial, par.centrado, e.asignando && d in e.controles.values, { e.marcar() }, { e.soltarPerilla() }, if (e.asignando) ({ e.esperar(pista, par.i) }) else null, (tr(grupo) + " " + tr(nombre)).trim(), if (e.automatizado(pista, par.i)) ({ e.vivo(pista, par.i) }) else null) { e.param(pista, par, it) }
}

/** Gesto común de perillas y deslizadores: arrastrar cambia, doble toque vuelve al inicio. */
@Composable
fun Modifier.girar(nombre: String, valor: Float, inicial: Float, recorrido: Dp, empieza: () -> Unit, termina: () -> Unit, alTocar: (() -> Unit)?, cambia: (Float) -> Unit): Modifier {
    val v by rememberUpdatedState(valor); val set by rememberUpdatedState(cambia); val ini by rememberUpdatedState(empieza); val fin by rememberUpdatedState(termina); val toca by rememberUpdatedState(alTocar)
    return semantics { contentDescription = nombre; progressBarRangeInfo = ProgressBarRangeInfo(valor, 0f..1f); setProgress { set(it); true } }
        .pointerInput(nombre) {
            var ultimo = -1000L
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val t = toca
                if (t != null) { t(); return@awaitEachGesture }
                if (d.uptimeMillis - ultimo < 330) { ini(); set(inicial); ultimo = -1000; do { val ev = awaitPointerEvent() } while (ev.changes.any { it.pressed }); fin(); return@awaitEachGesture }
                // Con el dedo corrido hacia un lado se mueve más lento, para afinar.
                val v0 = v; var mueve = false; var y = d.position.y; var va = 0f
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                    if (!c.pressed) break
                    val dy = d.position.y - c.position.y
                    if (!mueve && abs(dy) > 3.dp.toPx()) { mueve = true; ini() }
                    val lejos = (abs(c.position.x - d.position.x) - 44.dp.toPx()).coerceAtLeast(0f) / 36.dp.toPx()
                    va += (y - c.position.y) / (1 + lejos * 2); y = c.position.y
                    if (mueve) set((v0 + va / recorrido.toPx()).coerceIn(0f, 1f))
                    c.consume()
                }
                ultimo = if (mueve) -1000 else d.uptimeMillis
                fin()
            }
        }
}

@Composable
fun PerillaLibre(nombre: String, valor: Float, tam: Dp, ancho: Dp, color: Color, inicial: Float, centrada: Boolean = false, marcada: Boolean = false, empieza: () -> Unit = {}, termina: () -> Unit = {}, alTocar: (() -> Unit)? = null, etiqueta: String = nombre, vivo: (() -> Float)? = null, cambia: (Float) -> Unit) =
    Column(Modifier.width(ancho).girar(etiqueta, valor, inicial, 150.dp, empieza, termina, alTocar, cambia), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(tam, tam * .92f)) { cara(vivo?.invoke() ?: valor, color, centrada, marcada); if (vivo != null) drawCircle(C.ambar, size.width * .05f, Offset(size.width * .5f, size.height * .97f)) }
        Texto(nombre, if (tam > 80.dp) 14.sp else 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
    }

@Composable
fun Deslizador(e: Estudio, pista: Int, par: Par, alto: Dp, color: Color, ancho: Dp = 40.dp, nombre: String = par.nombre, grupo: String = "") {
    val d = pista * PARAMS + par.i; val v = e.valor(pista, par.i); val c = e.tinte(d, color); val marcada = e.asignando && d in e.controles.values
    Canvas(Modifier.size(ancho, alto).girar((tr(grupo) + " " + tr(nombre)).trim(), v, par.inicial, alto - 24.dp, { e.marcar() }, { e.soltarPerilla() }, if (e.asignando) ({ e.esperar(pista, par.i) }) else null) { e.param(pista, par, it) }) {
        val u = 1.dp.toPx(); val x = size.width / 2; val a = 12 * u; val b = size.height - 12 * u; val y = b - (b - a) * (if (e.automatizado(pista, par.i)) e.vivo(pista, par.i) else v)
        drawLine(C.fondo, Offset(x, a), Offset(x, b), 9 * u, StrokeCap.Round)
        drawLine(c.copy(alpha = .75f), Offset(x, y), Offset(x, b), 3 * u, StrokeCap.Round)
        val w = size.width.coerceAtMost(36 * u)
        drawRoundRect(T(0x99040309), Offset(x - w / 2, y - 9 * u), Size(w, 22 * u), CornerRadius(5 * u))
        drawRoundRect(Brush.verticalGradient(listOf(T(0xFF6A62B4), T(0xFF2C2660)), y - 11 * u, y + 11 * u), Offset(x - w / 2, y - 11 * u), Size(w, 21 * u), CornerRadius(5 * u))
        drawLine(if (marcada) C.fucsia else if (e.automatizado(pista, par.i)) C.ambar else c, Offset(x - w * .3f, y - .5f * u), Offset(x + w * .3f, y - .5f * u), 3 * u, StrokeCap.Round)
    }
}

/** Medidor vertical. Se lee dentro del dibujo, así solo se repinta él. */
@Composable
fun Medidor(e: Estudio, pista: Int, color: Color, modifier: Modifier) = Canvas(modifier.clip(RoundedCornerShape(4.dp)).background(C.fondo)) {
    e.pulso
    val v = ((if (pista == MASTER) e.nivel else e.niveles[pista]) * 1.15f).coerceIn(0f, 1f).let { kotlin.math.sqrt(it) }
    drawRect(Brush.verticalGradient(listOf(C.claro, color, color)), Offset(0f, size.height * (1 - v)), Size(size.width, size.height * v))
}

/** Una perilla con el estilo y los colores de la skin: anillo de luces, aguja, anillo entero o plana. */
internal fun DrawScope.cara(v: Float, color: Color, centrada: Boolean, marcada: Boolean, q: Tinte = Pintura.tinte) {
    val k = size.width / 60f; val c = Offset(30 * k, 30 * k); val r = 25 * k; val gira = v * 270 - 135; val claro = Color(q.claro); val activo = Color(q.activo)
    fun arco(color: Color, desde: Float, hasta: Float, radio: Float, grueso: Float) = drawArc(color, 135 + 270 * desde, 270 * (hasta - desde), false, Offset(c.x - radio, c.y - radio), Size(2 * radio, 2 * radio), style = Stroke(grueso, cap = StrokeCap.Round))
    val de = if (centrada) minOf(v, .5f) else 0f; val hasta = if (centrada) max(v, .5f) else v
    fun tapa(radio: Float) {
        drawCircle(Color(q.pinta(0x99040309.toInt())), radio + .5f * k, Offset(c.x, c.y + 2 * k))
        drawCircle(Brush.radialGradient(0f to Color(q.pinta(0xFF6A62B4.toInt())), .5f to Color(q.pinta(0xFF2C2660.toInt())), 1f to Color(q.pinta(0xFF100D28.toInt())), center = Offset(25 * k, 21 * k), radius = 32 * k), radio, c)
    }
    when (q.skin.perillas) {
        1 -> {
            for (i in 0..10) rotate(i * 27f - 135, c) { val si = i / 10f in de - .01f..hasta + .01f; drawLine(if (si) color else activo, Offset(c.x, 3 * k), Offset(c.x, (if (i % 5 == 0) 8.5f else 7f) * k), 2 * k, StrokeCap.Round) }
            drawCircle(Color(q.fondo), 19.5f * k, c); drawCircle(activo, 19.5f * k, c, style = Stroke(1.5f * k))
            rotate(gira, c) { drawLine(color, Offset(c.x, c.y + 5 * k), Offset(c.x, 13 * k), 3 * k, StrokeCap.Round) }
            drawCircle(claro, 3.6f * k, c)
        }
        2 -> {
            arco(activo, 0f, 1f, r - k, 5.5f * k); if (hasta - de > .004f) arco(color, de, hasta, r - k, 5.5f * k)
            tapa(16 * k)
            rotate(gira, c) { drawCircle(claro, 3.4f * k, Offset(c.x, c.y - r + k)) }
        }
        3 -> {
            arco(activo, 0f, 1f, r, 2.2f * k); if (hasta - de > .004f) arco(color, de, hasta, r, 2.2f * k)
            drawCircle(activo, 19.5f * k, c)
            rotate(gira, c) { drawLine(claro, Offset(c.x, 13 * k), Offset(c.x, 21 * k), 3.4f * k, StrokeCap.Round) }
        }
        else -> {
            val a = if (centrada) (if (v >= .5f) 6 else (v * 13).toInt()) else 0
            val b = if (centrada) (if (v >= .5f) max(7, ceil(v * 13).toInt()) else 7) else (v * 13).roundToInt()
            for (i in 0 until 13) drawArc(if (i in a until b) color else activo, 135f + i * 270f / 13 + 1.5f, 270f / 13 - 7f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(3.4f * k))
            tapa(18.5f * k)
            rotate(gira, c) { drawLine(claro, Offset(c.x, 14.5f * k), Offset(c.x, 22.5f * k), 3 * k, StrokeCap.Round) }
        }
    }
    if (marcada) drawCircle(Color(q.fucsia), 4 * k, Offset(30 * k, 51 * k))
}

private fun cortina(c: Color) = Brush.verticalGradient(0f to c.copy(alpha = 0f), .4f to c.copy(alpha = .4f), .84f to c, .92f to C.claro.copy(alpha = .85f), 1f to c.copy(alpha = 0f), startY = 0f, endY = 100f)
private var cortinasDe: Tinte? = null; private var hechas = emptyList<Brush>()
private val cortinas: List<Brush> get() { if (cortinasDe !== Pintura.tinte) { hechas = listOf(C.acida, C.violeta).map(::cortina); cortinasDe = Pintura.tinte }; return hechas }

/** La aurora respira sola y crece con el sonido. */
@Composable
fun Aurora(e: Estudio, tiempo: () -> Float, modifier: Modifier = Modifier) {
    val onda = remember { FloatArray(900) }; val camino = remember { Path() }
    Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = tr("Lo que está sonando") }) {
        val t = tiempo(); val lv = (e.nivel * 1.6f).coerceIn(0f, 1f); val w = size.width; val h = size.height; val u = 1.dp.toPx(); val telas = cortinas; val clara = Pintura.tinte.clara
        for ((capa, fuerza, o) in listOf(Triple(1, .6f, 2.1f), Triple(0, 1f, 0f))) {
            var a = -20f
            while (a < w / u + 20) {
                val n = sin(a * .045f + t * .7f + o) * .5f + sin(a * .11f - t * .9f + o) * .3f + sin(a * .21f + t * 1.6f) * .2f
                val largo = h * (.5f + .4f * lv) * (.75f + .35f * n) * fuerza
                val y = h * (.84f + .07f * sin(a * .03f + t * .4f + o)); val x = (a + 14 * sin(a * .035f + t * .35f + o)) * u
                withTransform({ translate(x, y - largo); scale(1f, largo * 1.12f / 100f, Offset.Zero) }) {
                    drawRect(telas[capa], Offset.Zero, Size(9 * u, 100f), alpha = ((.16f + .14f * n + .3f * lv) * fuerza).coerceIn(.02f, 1f), blendMode = if (clara) BlendMode.SrcOver else BlendMode.Plus)
                }
                a += 5f
            }
        }
        val oye = e.nivel > .003f
        if (oye) e.motor.onda(onda)
        camino.reset()
        val pasos = 300
        for (i in 0..pasos) {
            val f = i / pasos.toFloat()
            val y = h * .5f - if (oye) onda[(f * 899).toInt()] * h * .55f else sin(i * .19f + t * 2) * 7 * u * sin(f * PI.toFloat())
            if (i == 0) camino.moveTo(0f, y) else camino.lineTo(f * w, y)
        }
        drawPath(camino, C.claro, style = Stroke(2 * u, join = StrokeJoin.Round))
    }
}

/** Varios dedos a la vez y arrastre entre teclas. Cada dedo recuerda en qué pista tocó. */
private fun Modifier.dedos(e: Estudio, clave: Any, fuerza: (Float) -> Float = { .8f + .2f * it.coerceIn(0f, 1f) }, nota: (Float, Float, Float, Float) -> Int): Modifier = pointerInput(clave) {
    val pista = e.p.sel
    awaitPointerEventScope {
        val dedos = HashMap<Long, Int>()
        try {
            while (true) {
                val v = awaitPointerEvent(); if (v.changes.any { it.pressed && it.type == PointerType.Touch }) e.teclado.visibles = false
                for (c in v.changes) {
                    val id = c.id.value; val antes = dedos[id]
                    val n = if (c.pressed) nota(c.position.x, c.position.y, size.width.toFloat(), size.height.toFloat()) else null
                    if (n != antes && (antes != null || !c.previousPressed)) {
                        if (n != null) { e.motor.notaOn(pista, n, fuerza(c.position.y / size.height)); dedos[id] = n }
                        if (antes != null) { if (dedos.none { it.key != id && it.value == antes }) e.motor.notaOff(pista, antes); if (n == null) dedos.remove(id) }
                    }
                    else if (n != null && e.repeticion > 0 && c.position != c.previousPosition) e.motor.presion(pista, n, fuerza(c.position.y / size.height))
                    c.consume()
                }
                e.dedos = dedos.size
            }
        } finally { e.dedos = 0; dedos.values.forEach { e.motor.notaOff(pista, it) } }
    }
}

/** Quince teclas blancas. Con [zona], las de afuera se ven apagadas. */
@Composable
fun Teclado(e: Estudio, modifier: Modifier = Modifier, zona: IntRange? = null) {
    if (e.conAcordes && zona == null && e.pista.tipo != Tipo.ACIDA && !e.pista.esBateria) androidx.compose.foundation.layout.Column(modifier, androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp)) { FilaAcordes(e, Modifier.fillMaxWidth().weight(.8f)); Piano(e, Modifier.fillMaxWidth().weight(1f), null) }
    else Piano(e, modifier, zona)
}
@Composable
private fun Piano(e: Estudio, modifier: Modifier, zona: IntRange?) {
    val base = e.pista.octava; val color = e.pista.tipo.color
    val blancas = listOf(0, 2, 4, 5, 7, 9, 11)
    fun nota(x: Float, y: Float, w: Float, h: Float): Int {
        val k = w / 15
        if (y < h * .58f) for (i in 0 until 14) { val n = base + i / 7 * 12 + blancas[i % 7]; if (esNegra(n + 1) && abs(x - (i + 1) * k) < k * .34f) return n + 1 }
        val i = (x / k).toInt().coerceIn(0, 14)
        return base + i / 7 * 12 + blancas[i % 7]
    }
    val escala = if (e.pista.esBateria) Escalas.TODAS else e.p.mascara
    val l = LocalLetras.current
    val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(modifier.clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)).background(Tp(0xFF040309)).semantics { contentDescription = tr("Teclado") + if (e.teclas.isEmpty()) "" else ". " + tr("Suena {0}", e.teclas.sorted().joinToString(", ") { nombreNota(it) }) }.dedos(e, e.p.sel to base, nota = ::nota)) {
        fun letra(t: String, o: Offset, c: Color) { val m = medidor.measure(t, TextStyle(c, 17.sp, FontWeight.Bold, fontFamily = l.normal)); drawText(m, topLeft = o - Offset(m.size.width / 2f, m.size.height / 2f)) }
        val k = size.width / 15; val u = 1.dp.toPx(); val r = CornerRadius(6 * u); val luz = Brush.verticalGradient(listOf(color, C.calipso))
        for (i in 0 until 15) {
            val n = base + i / 7 * 12 + blancas[i % 7]
            drawRoundRect(if (n in e.teclas) luz else Brush.verticalGradient(0f to Tp(0xFF9B94D2), .72f to Tp(0xFFDAD6F6), 1f to Tp(0xFFB7B1E6)), Offset(i * k + u, 4 * u), Size(k - 2 * u, size.height - 4 * u), r)
            if ((zona != null && n !in zona) || !Escalas.tiene(escala, n)) drawRoundRect(Tp(0x8C040309), Offset(i * k + u, 4 * u), Size(k - 2 * u, size.height - 4 * u), r)
            if (i % 7 == 0) {
                val m = medidor.measure(nombreNota(n), TextStyle(Tp(0xFF2A2550), 11.sp, FontWeight.Bold, fontFamily = l.normal))
                drawText(m, topLeft = Offset(i * k + (k - m.size.width) / 2, size.height - m.size.height - 5 * u))
            }
            e.teclado.letra(n - base)?.let { letra(it, Offset(i * k + k / 2, size.height - 38 * u), Tp(0xFF2A2550)) }
        }
        for (i in 0 until 14) {
            val n = base + i / 7 * 12 + blancas[i % 7] + 1
            if (!esNegra(n)) continue
            val x = (i + 1) * k - k * .32f; val h = size.height * .58f
            drawRoundRect(Tp(0xFF3A3374), Offset(x, 4 * u), Size(k * .64f, h), r)
            drawRoundRect(if (n in e.teclas) luz else Brush.verticalGradient(listOf(Tp(0xFF2C2660), Tp(0xFF0C0A1C))), Offset(x, 4 * u), Size(k * .64f, h - 7 * u), r)
            if (escala != Escalas.TODAS && Escalas.tiene(escala, n)) drawRoundRect(color, Offset(x + k * .2f, h - 9 * u), Size(k * .24f, 4 * u), CornerRadius(2 * u))
            e.teclado.letra(n - base)?.let { letra(it, Offset(x + k * .32f, h - 17 * u), Tp(0xFFFFFFFF)) }
        }
    }
}

/** Los ocho golpes de Pulso. Mientras más abajo se tocan, más fuerte suenan. Se encienden según su fuerza, con el dedo o con el patrón. */
@Composable
fun Golpes(e: Estudio, modifier: Modifier = Modifier, elegido: Int = -1) {
    val l = LocalLetras.current; val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = tr("Golpes") }.dedos(e, e.p.sel, ::fuerzaDelPad) { x, _, w, _ -> NOTAS_PULSO[(x / w * 8).toInt().coerceIn(0, 7)] }) {
        val g = 5.dp.toPx(); val k = (size.width + g) / 8; val u = 1.dp.toPx(); val r = CornerRadius(12 * u)
        val pos = if (e.posicion >= 0 && !e.p.cancion) (e.posicion % e.patron.pasos).toFloat() else -9f
        for (i in 0 until 8) {
            var luz = if (e.teclas.any { golpeDe(it) == i }) .25f + .75f * e.fuerzas[i] else 0f
            if (pos >= 0) for (n in e.patron.visibles) { val d = pos - n.inicio; if (d in 0f..1.6f && golpeDe(n.altura) == i) luz = max(luz, (1 - d / 1.6f) * (.4f + .6f * n.fuerza)) }
            val o = Offset(i * k, 0f); val t = Size(k - g, size.height)
            drawRoundRect(Brush.verticalGradient(listOf(T(0xFF1C0D3A), T(0xFF5B2BA6))), o, t, r)
            if (luz > 0) drawRoundRect(Brush.radialGradient(listOf((if (Pintura.tinte.clara) Tipo.PULSO.color else C.claro).copy(alpha = luz * .9f), Tipo.PULSO.color.copy(alpha = luz * .85f), Tipo.PULSO.color.copy(alpha = 0f)), Offset(o.x + t.width / 2, size.height * .5f), size.height * .85f), o, t, r)
            if (i == elegido) drawRoundRect(C.calipso, o + Offset(u, u), Size(t.width - 2 * u, t.height - 2 * u), r, Stroke(2 * u)) else drawRoundRect(T(0x33E9FFFB), o, t, r, Stroke(u))
            val m = medidor.measure(tr(e.pista.golpes[i]), TextStyle(C.claro, 15.sp, FontWeight.SemiBold, fontFamily = l.normal))
            drawText(m, topLeft = Offset(o.x + (t.width - m.size.width) / 2, size.height - m.size.height - 8 * u))
            e.teclado.letraDeGolpe(i)?.let { x -> val q = medidor.measure(x, TextStyle(C.calipso, 17.sp, FontWeight.Bold, fontFamily = l.normal)); drawText(q, topLeft = Offset(o.x + (t.width - q.size.width) / 2, 7 * u)) }
        }
    }
}

/** Barras que se dibujan pasando el dedo: los armónicos de Velo y las barras de Giro. Son los primeros parámetros de la máquina. */
@Composable
fun Barras(e: Estudio, cuantas: Int, modifier: Modifier = Modifier, rotulos: List<String>? = null) {
    val medidor = rememberTextMeasurer(); val letra = LocalLetras.current.angosta; val tipo = e.pista.tipo
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).semantics { contentDescription = tr(if (rotulos == null) "Armónicos: desliza el dedo para dibujarlos" else "Barras: desliza el dedo para moverlas") }.pointerInput(e.p.sel, cuantas) {
        val pista = e.p.sel; val pares = tipo.params; val pie = if (rotulos == null) 14.dp.toPx() else 26.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            fun cual(x: Float) = (x / size.width * cuantas).toInt().coerceIn(0, cuantas - 1)
            fun alto(y: Float) = (1 - (y - 8.dp.toPx()) / (size.height - pie)).coerceIn(0f, 1f)
            if (e.asignando) { e.esperar(pista, cual(d.position.x)); return@awaitEachGesture }
            e.marcar(); var ax = d.position.x; var ay = d.position.y
            e.param(pista, pares[cual(ax)], alto(ay))
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                val a = cual(ax); val b = cual(c.position.x)
                // Si el dedo salta barras, las de en medio quedan en línea recta.
                for (k in minOf(a, b)..max(a, b)) { val f = if (a == b) 1f else (k - a).toFloat() / (b - a); e.param(pista, pares[k], alto(ay + (c.position.y - ay) * f)) }
                ax = c.position.x; ay = c.position.y; c.consume()
            }
            e.soltarPerilla()
        }
    }) {
        val u = 1.dp.toPx(); val w = size.width / cuantas; val pista = e.p.sel; val a = 8 * u; val pie = if (rotulos == null) 14 * u else 26 * u; val h = size.height - pie; val base = if (rotulos == null) size.height - 3 * u else size.height - 17 * u
        for (i in 0 until cuantas) {
            val v = if (e.automatizado(pista, i)) e.vivo(pista, i) else e.valor(pista, i); val y = a + h * (1 - v); val f = i / (cuantas - 1f)
            // En el órgano, las barras llevan los tres colores de siempre.
            val c = if (rotulos != null) (if (i < 2) T(0xFFB0673E) else if (i in listOf(2, 3, 5, 8)) C.claro else T(0xFF8A83C9)) else if (f < .5f) androidx.compose.ui.graphics.lerp(C.fucsia, C.indigo, f * 2) else androidx.compose.ui.graphics.lerp(C.indigo, C.acida, f * 2 - 1)
            val d = pista * PARAMS + i; val luz = if (e.esperando == d) C.rojo else if (e.asignando && d in e.controles.values) C.fucsia else c
            drawRect(Brush.verticalGradient(listOf(luz.copy(alpha = .95f), luz.copy(alpha = .3f)), y, base + 1), Offset(i * w + 2 * u, y), Size(w - 4 * u, base - y))
            drawRoundRect(if (rotulos != null) tipo.color else C.claro, Offset(i * w + 2 * u, y - 1.5f * u), Size(w - 4 * u, 3 * u), CornerRadius(1.5f * u))
            if (rotulos != null) { val m = medidor.measure(rotulos[i], TextStyle(C.rotulo, 12.sp, fontFamily = letra)); drawText(m, topLeft = Offset(i * w + (w - m.size.width) / 2, size.height - m.size.height)) }
        }
    }
}
