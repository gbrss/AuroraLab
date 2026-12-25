package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.kadmiel.auroralab.recursos.Res
import cl.kadmiel.auroralab.recursos.saira_ancha_bold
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

object C {
    val fondo = Color(0xFF040309); val riel = Color(0xFF0A0817); val tecla = Color(0xFF1D1940); val activo = Color(0xFF3A3374)
    val calipso = Color(0xFF7FF0E0); val acida = Color(0xFF2DD4BF); val violeta = Color(0xFFA855F7); val indigo = Color(0xFF7C86FF); val fucsia = Color(0xFFE667DC)
    val claro = Color(0xFFE9FFFB); val lila = Color(0xFFCFCBF1); val rotulo = Color(0xFFA9F5EA); val rojo = Color(0xFFFF5C7A); val apagado = Color(0xFF9A93C7)
}

class Letras(val normal: FontFamily, val angosta: FontFamily, val ancha: FontFamily)
val LocalLetras = staticCompositionLocalOf<Letras> { error("Falta la tipografía") }

@Composable
fun ConLetras(contenido: @Composable () -> Unit) {
    val l = Letras(
        FontFamily(FuenteRes(Res.font.saira_regular, FontWeight.Normal), FuenteRes(Res.font.saira_semibold, FontWeight.SemiBold), FuenteRes(Res.font.saira_bold, FontWeight.Bold)),
        FontFamily(FuenteRes(Res.font.saira_angosta_medium, FontWeight.Normal), FuenteRes(Res.font.saira_angosta_semibold, FontWeight.SemiBold)),
        FontFamily(FuenteRes(Res.font.saira_ancha_bold, FontWeight.Bold))
    )
    CompositionLocalProvider(LocalLetras provides l, content = contenido)
}

enum class Ancho { NORMAL, ANGOSTA, ANCHA }

@Composable
fun Texto(t: String, tam: TextUnit = 13.sp, color: Color = C.calipso, peso: FontWeight = FontWeight.Normal, ancho: Ancho = Ancho.NORMAL, alinear: TextAlign = TextAlign.Start, lineas: Int = 1, modifier: Modifier = Modifier) {
    val l = LocalLetras.current
    val f = when (ancho) { Ancho.NORMAL -> l.normal; Ancho.ANGOSTA -> l.angosta; Ancho.ANCHA -> l.ancha }
    BasicText(t, modifier, TextStyle(color = color, fontSize = tam, lineHeight = tam * 1.2f, fontFamily = f, fontWeight = peso, textAlign = alinear), overflow = TextOverflow.Ellipsis, maxLines = lineas, softWrap = lineas > 1)
}

@Composable
fun Modifier.tocable(etiqueta: String? = null, activo: Boolean = true, accion: () -> Unit): Modifier {
    val m = if (etiqueta != null) semantics { contentDescription = etiqueta } else this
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
fun Seccion(titulo: String?, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(9.dp)).background(Color(0x6B040309)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (titulo != null) Texto(titulo, 12.sp, C.lila, FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start).then(Modifier.margen(8, 5)))
        Box(Modifier.weight(1f), Alignment.Center) { contenido() }
    }
}

@Composable
fun Perilla(e: Estudio, p: P, tam: Dp = 46.dp, ancho: Dp = 58.dp, color: Color = C.acida) {
    val v = e.valores.getValue(p)
    val espera = e.esperando == p
    val marcada = e.asignando && p in e.controles.values
    PerillaLibre(p.nombre, v, tam, ancho, if (espera) C.rojo else if (e.asignando) C.fucsia else color, p.inicial, p.centrado, marcada, { e.marcar() }, { e.pantalla = null }, if (e.asignando) ({ e.esperar(p) }) else null) { e.param(p, it) }
}

@Composable
fun PerillaLibre(nombre: String, valor: Float, tam: Dp, ancho: Dp, color: Color, inicial: Float, centrada: Boolean = false, marcada: Boolean = false, empieza: () -> Unit = {}, termina: () -> Unit = {}, alTocar: (() -> Unit)? = null, cambia: (Float) -> Unit) {
    val v by rememberUpdatedState(valor); val set by rememberUpdatedState(cambia); val ini by rememberUpdatedState(empieza); val fin by rememberUpdatedState(termina); val toca by rememberUpdatedState(alTocar)
    Column(
        Modifier.width(ancho)
            .semantics { contentDescription = nombre; progressBarRangeInfo = ProgressBarRangeInfo(valor, 0f..1f); setProgress { set(it); true } }
            .pointerInput(nombre) {
                var ultimo = -1000L
                awaitEachGesture {
                    val d = awaitFirstDown(); d.consume()
                    val t = toca
                    if (t != null) { t(); return@awaitEachGesture }
                    if (d.uptimeMillis - ultimo < 330) { ini(); set(inicial); ultimo = -1000; do { val ev = awaitPointerEvent() } while (ev.changes.any { it.pressed }); fin(); return@awaitEachGesture }
                    val v0 = v; var mueve = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        if (!c.pressed) break
                        val dy = d.position.y - c.position.y
                        if (!mueve && abs(dy) > 3.dp.toPx()) { mueve = true; ini() }
                        if (mueve) set((v0 + dy / 150.dp.toPx()).coerceIn(0f, 1f))
                        c.consume()
                    }
                    ultimo = if (mueve) -1000 else d.uptimeMillis
                    fin()
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(tam, tam * .92f)) { cara(v, color, centrada, marcada) }
        Texto(nombre, if (tam > 80.dp) 14.sp else 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
    }
}

/** Anillo de trece luces y una tapa con brillo arriba a la izquierda. */
private fun DrawScope.cara(v: Float, color: Color, centrada: Boolean, marcada: Boolean) {
    val k = size.width / 60f; val c = Offset(30 * k, 30 * k); val r = 25 * k; val grueso = 3.4f * k
    val a = if (centrada) (if (v >= .5f) 6 else (v * 13).toInt()) else 0
    val b = if (centrada) (if (v >= .5f) max(7, ceil(v * 13).toInt()) else 7) else (v * 13).roundToInt()
    for (i in 0 until 13) drawArc(if (i in a until b) color else C.activo, 135f + i * 270f / 13 + 1.5f, 270f / 13 - 7f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(grueso))
    drawCircle(Color(0x99040309), 19 * k, Offset(c.x, c.y + 2 * k))
    drawCircle(Brush.radialGradient(0f to Color(0xFF6A62B4), .5f to Color(0xFF2C2660), 1f to Color(0xFF100D28), center = Offset(25 * k, 21 * k), radius = 32 * k), 18.5f * k, c)
    rotate(v * 270 - 135, c) { drawLine(C.claro, Offset(c.x, 14.5f * k), Offset(c.x, 22.5f * k), 3 * k, StrokeCap.Round) }
    if (marcada) drawCircle(C.fucsia, 4 * k, Offset(30 * k, 51 * k))
}

private val colores = listOf(C.acida, C.violeta, C.indigo, C.fucsia)
private fun cortina(c: Color) = Brush.verticalGradient(0f to c.copy(alpha = 0f), .4f to c.copy(alpha = .4f), .84f to c, .92f to C.claro.copy(alpha = .85f), 1f to c.copy(alpha = 0f), startY = 0f, endY = 100f)
private val cortinas = colores.map(::cortina)

/** La aurora respira sola y crece con el sonido. */
@Composable
fun Aurora(e: Estudio, tiempo: () -> Float, modifier: Modifier = Modifier) {
    val onda = remember { FloatArray(900) }; val camino = remember { Path() }
    Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = "Lo que está sonando" }) {
        val t = tiempo(); val lv = (e.nivel * 1.6f).coerceIn(0f, 1f); val w = size.width; val h = size.height; val u = 1.dp.toPx()
        for ((capa, fuerza, o) in listOf(Triple(1, .6f, 2.1f), Triple(0, 1f, 0f))) {
            var a = -20f
            while (a < w / u + 20) {
                val n = sin(a * .045f + t * .7f + o) * .5f + sin(a * .11f - t * .9f + o) * .3f + sin(a * .21f + t * 1.6f) * .2f
                val largo = h * (.5f + .4f * lv) * (.75f + .35f * n) * fuerza
                val y = h * (.84f + .07f * sin(a * .03f + t * .4f + o)); val x = (a + 14 * sin(a * .035f + t * .35f + o)) * u
                withTransform({ translate(x, y - largo); scale(1f, largo * 1.12f / 100f, Offset.Zero) }) {
                    drawRect(cortinas[capa], Offset.Zero, Size(9 * u, 100f), alpha = ((.16f + .14f * n + .3f * lv) * fuerza).coerceIn(.02f, 1f), blendMode = BlendMode.Plus)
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

val NOTAS = listOf("Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si")
fun nombreNota(n: Int) = NOTAS[n % 12] + (n / 12 - 1)
fun esNegra(n: Int) = n % 12 in setOf(1, 3, 6, 8, 10)

/** Quince teclas blancas. Un solo detector para todas: varios dedos y arrastre entre teclas. */
@Composable
fun Teclado(e: Estudio, modifier: Modifier = Modifier) {
    val base by rememberUpdatedState(e.octava)
    val blancas = listOf(0, 2, 4, 5, 7, 9, 11)
    fun nota(x: Float, y: Float, w: Float, h: Float): Int {
        val k = w / 15
        if (y < h * .58f) for (i in 0 until 14) { val n = base + i / 7 * 12 + blancas[i % 7]; if (esNegra(n + 1) && abs(x - (i + 1) * k) < k * .34f) return n + 1 }
        val i = (x / k).toInt().coerceIn(0, 14)
        return base + i / 7 * 12 + blancas[i % 7]
    }
    val l = LocalLetras.current
    val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(modifier.clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)).background(C.fondo).semantics { contentDescription = "Teclado" }.pointerInput(Unit) {
        awaitPointerEventScope {
            val dedos = HashMap<Long, Int>()
            try {
                while (true) {
                    for (c in awaitPointerEvent().changes) {
                        val id = c.id.value; val antes = dedos[id]
                        val n = if (c.pressed) nota(c.position.x, c.position.y, size.width.toFloat(), size.height.toFloat()) else null
                        if (n != antes && (antes != null || !c.previousPressed)) {
                            if (n != null) { e.motor.notaOn(n, .8f + .2f * (c.position.y / size.height).coerceIn(0f, 1f)); dedos[id] = n }
                            if (antes != null) { if (dedos.none { it.key != id && it.value == antes }) e.motor.notaOff(antes); if (n == null) dedos.remove(id) }
                        }
                        c.consume()
                    }
                }
            } finally { dedos.values.forEach { e.motor.notaOff(it) } }
        }
    }) {
        val k = size.width / 15; val u = 1.dp.toPx(); val r = CornerRadius(6 * u)
        for (i in 0 until 15) {
            val n = base + i / 7 * 12 + blancas[i % 7]; val on = n in e.teclas
            drawRoundRect(if (on) Brush.verticalGradient(listOf(C.acida, C.calipso)) else Brush.verticalGradient(0f to Color(0xFF9B94D2), .72f to Color(0xFFDAD6F6), 1f to Color(0xFFB7B1E6)), Offset(i * k + u, 4 * u), Size(k - 2 * u, size.height - 4 * u), r)
            if (i % 7 == 0) {
                val m = medidor.measure(nombreNota(n), TextStyle(Color(0xFF2A2550), 11.sp, FontWeight.Bold, fontFamily = l.normal))
                drawText(m, topLeft = Offset(i * k + (k - m.size.width) / 2, size.height - m.size.height - 5 * u))
            }
        }
        for (i in 0 until 14) {
            val n = base + i / 7 * 12 + blancas[i % 7] + 1
            if (!esNegra(n)) continue
            val on = n in e.teclas; val x = (i + 1) * k - k * .32f; val h = size.height * .58f
            drawRoundRect(Color(0xFF3A3374), Offset(x, 4 * u), Size(k * .64f, h), r)
            drawRoundRect(if (on) Brush.verticalGradient(listOf(C.acida, C.calipso)) else Brush.verticalGradient(listOf(Color(0xFF2C2660), Color(0xFF0C0A1C))), Offset(x, 4 * u), Size(k * .64f, h - 7 * u), r)
        }
    }
}
