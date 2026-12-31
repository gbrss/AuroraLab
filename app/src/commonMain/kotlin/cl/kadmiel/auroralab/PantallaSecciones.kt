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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun colorDeSeccion(i: Int) = Tipo.entries[i.coerceIn(0, Seccion.COLORES - 1)].color

/** Sobre la línea de tiempo: tocar un espacio crea una sección, tocar una la elige, y su borde derecho la estira. */
@Composable
internal fun FranjaDeSecciones(e: Estudio, modifier: Modifier) {
    val medidor = rememberTextMeasurer(); val l = LocalLetras.current
    Canvas(modifier.clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = tr("Secciones: toca un espacio para crear una, tócala para copiarla o moverla") + e.p.secciones.joinToString("") { ". " + it.dicho + " ${it.inicio + 1}–${it.fin}" } }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); val px = size.width / e.verCompases.toFloat(); val x = e.verDesde + d.position.x / px
            val s = e.p.secciones.find { x >= it.inicio && x < it.fin }; val estira = s != null && (s.fin - x) * px < min(20.dp.toPx(), s.largo * px * .35f); var mueve = false
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                c.consume()
                if (!mueve && abs(c.position.x - d.position.x) > 8.dp.toPx()) { mueve = true; if (estira) e.marcar() }
                if (mueve && estira && s != null) e.secciones.estirar(s, s.largo + ((c.position.x - d.position.x) / px).roundToInt())
            }
            if (!mueve) { if (s == null) e.secciones.agregar(x.toInt()) else e.secciones.elegir(if (e.secciones.elegida?.id == s.id) null else s) }
        }
    }) {
        val px = size.width / e.verCompases; val u = 1.dp.toPx(); val desde = e.verDesde; val r = CornerRadius(5 * u)
        if (e.p.secciones.isEmpty()) { val m = medidor.measure(tr("Toca aquí para marcar la intro, el verso o el coro"), TextStyle(C.apagado, 13.sp, FontWeight.SemiBold, fontFamily = l.normal)); drawText(m, topLeft = Offset(10 * u, (size.height - m.size.height) / 2)) }
        for (s in e.p.secciones) {
            if (s.fin <= desde || s.inicio >= desde + e.verCompases) continue
            val c = colorDeSeccion(s.color); val o = Offset((s.inicio - desde) * px + u, 2 * u); val t = Size(s.largo * px - 2 * u, size.height - 4 * u); val on = s.id == e.secciones.elegida?.id
            drawRoundRect(if (on) c else c.copy(alpha = .62f), o, t, r); if (on) drawRoundRect(C.claro, o, t, r, Stroke(2 * u))
            clipRect(max(0f, o.x), 0f, o.x + t.width - 4 * u, size.height) { val m = medidor.measure(s.dicho, TextStyle(C.fondo, 14.sp, FontWeight.Bold, fontFamily = l.normal), softWrap = false); drawText(m, topLeft = Offset(max(o.x, 0f) + 7 * u, (size.height - m.size.height) / 2)) }
        }
    }
}

/** Lo que se puede hacer con la sección elegida, en lugar del encabezado. */
@Composable
internal fun AjustarSeccion(e: Estudio, s: Seccion) = Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
    val m = Modifier.fillMaxHeight(); val k = e.secciones; val c = colorDeSeccion(s.color)
    Column(m.weight(1f).clip(RoundedCornerShape(8.dp)).background(C.fondo).border(1.5.dp, c, RoundedCornerShape(8.dp)).tocable(tr("Nombre y color de {0}", s.dicho)) { e.cuadrito = Cuadrito.SECCION }.padding(horizontal = 12.dp), Arrangement.Center) {
        Texto(s.dicho, 16.sp, c, FontWeight.Bold); Texto(tr("Compases {0} a {1}", s.inicio + 1, s.fin), 12.sp, C.lila)
    }
    Boton("←", m.width(44.dp), tam = 20.sp, etiqueta = "Mover antes") { k.mover(-1) }
    Boton("→", m.width(44.dp), tam = 20.sp, etiqueta = "Mover después") { k.mover(1) }
    Boton("Duplicar", m.width(76.dp), true, C.acida, 14.sp, etiqueta = "Repetir la sección justo después") { k.repetir() }
    Boton("Al final", m.width(72.dp), tam = 14.sp, etiqueta = "Copiar la sección al final") { k.alFinal() }
    Boton("Oír", m.width(54.dp), tam = 14.sp, etiqueta = "Oír solo esta sección") { k.oir() }
    Deshacer(e)
    Boton("Listo", m.width(66.dp), true, C.calipso, 15.sp) { k.elegir(null) }
}

/** Nombre, color y cómo quitarla. */
@Composable
internal fun CuadroDeSeccion(e: Estudio) {
    val s = e.secciones.elegida ?: return; val k = e.secciones
    Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(9.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
        // Los nombres de la lista se muestran en el idioma de la app; al escribir, queda lo que se escribe.
        BasicTextField(s.dicho, k::nombrar, Modifier.fillMaxWidth().escribe(e).semantics { contentDescription = tr("Nombre de la sección") }, singleLine = true, textStyle = TextStyle(C.claro, 19.sp, FontWeight.SemiBold, fontFamily = l()), cursorBrush = SolidColor(C.calipso))
    }
    Row(Modifier.fillMaxWidth().height(46.dp), Arrangement.spacedBy(6.dp)) { Seccion.NOMBRES.forEachIndexed { i, n -> Boton(Seccion.decir(n), Modifier.weight(1f).fillMaxHeight(), s.nombre == n, colorDeSeccion(s.color), 15.sp) { k.poner(n, i) } } }
    Row(Modifier.fillMaxWidth().height(40.dp), Arrangement.spacedBy(6.dp)) { for (i in 0 until Seccion.COLORES) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(colorDeSeccion(i)).then(if (i == s.color) Modifier.border(3.dp, C.claro, RoundedCornerShape(9.dp)) else Modifier).tocable(tr("Color {0}", i + 1)) { k.poner(s.nombre, i) }) }
    Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(8.dp)) {
        Boton("Quitar la marca, dejar la música", Modifier.weight(1f).fillMaxHeight(), tam = 14.sp) { e.cuadrito = null; k.soltar() }
        Boton("Borrar la sección con su música", Modifier.weight(1f).fillMaxHeight(), true, C.rojo, 14.sp) { e.cuadrito = null; k.borrar() }
    }
}
@Composable private fun l() = LocalLetras.current.normal

@Composable
internal fun CuadroDeRespaldo(e: Estudio) {
    Texto("Guarda en un solo archivo tus canciones, presets, grabaciones y temas. Sirve para cambiar de teléfono o para tener una copia.", 16.sp, C.lila, lineas = 3)
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(8.dp)) {
        Boton("Crear el respaldo", Modifier.weight(1f).fillMaxHeight(), true, C.acida, 16.sp) { e.cuadrito = null; e.respaldo.crear(false) }
        if (e.comparte) Boton("Compartir", Modifier.weight(.7f).fillMaxHeight(), tam = 16.sp, etiqueta = "Compartir el respaldo") { e.cuadrito = null; e.respaldo.crear(true) }
        Boton("Restaurar uno", Modifier.weight(1f).fillMaxHeight(), tam = 16.sp) { e.importar() }
    }
    Texto("Al restaurar, todo se suma a lo que ya tienes: no se borra ni se reemplaza nada.", 14.sp, C.lila, lineas = 2)
}
