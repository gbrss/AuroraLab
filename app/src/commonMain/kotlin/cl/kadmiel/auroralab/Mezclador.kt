package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sqrt

/** Cuántos canales se ven de una vez. */
private const val A_LA_VISTA = 7
private val AIRE = 5.dp
private val ALTO_FILA = 23.7.dp
private fun par(i: Int) = Mezcla.canal[i - CANAL]

@Composable
internal fun MesaDeMezcla(e: Estudio) = Placa(listOf(T(0xFF231E5C), T(0xFF0B0920))) {
    val m = Modifier.fillMaxHeight()
    Cabecera(e, "Mezcla", tr("Canales: {0}", e.p.pistas.size), when (e.verMezcla) { 2 -> "Elige cuáles bajan con cada bombo"; else -> "Toca un nombre para ir a esa máquina" }) {
        Boton("Bombeo", m.width(76.dp), e.verMezcla == 2, C.ambar, 14.sp) { e.verMezcla = if (e.verMezcla == 2) 0 else 2 }
        Boton("Ver todos", m.width(84.dp), e.verMezcla == 1, tam = 14.sp) { e.verMezcla = if (e.verMezcla == 1) 0 else 1 }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(AIRE)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val alto = maxHeight
            when (e.verMezcla) {
                1 -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(3.dp)) { e.p.pistas.forEachIndexed { i, q -> CanalChico(e, q, i, alto, Modifier.weight(1f, fill = false).fillMaxHeight()) } }
                2 -> Bombeo(e, alto)
                else -> { val ancho = ((maxWidth - AIRE * (A_LA_VISTA - 1)) / A_LA_VISTA).coerceIn(80.dp, 124.dp)
                    Row(Modifier.fillMaxSize().horizontalScroll(fila(e, "mezcla")), Arrangement.spacedBy(AIRE)) { e.p.pistas.forEachIndexed { i, q -> CanalEntero(e, q, i, ancho, alto) } } }
            }
        }
        SalidaFinal(e, Modifier.width(78.dp).fillMaxHeight())
    }
}

private fun Modifier.canal(on: Boolean, c: Color) = clip(RoundedCornerShape(9.dp)).background(if (on) C.activo.copy(alpha = .42f) else T(0x6B040309)).then(if (on) Modifier.border(1.6.dp, c, RoundedCornerShape(9.dp)) else Modifier)

/** M encendida a mano, o más suave si calla porque hay otras en Solo. */
@Composable
internal fun BotonM(e: Estudio, q: Pista, modifier: Modifier, tam: TextUnit = 16.sp) {
    val s = e.silencio(q); val n = tr(q.nombre)
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(when (s) { 2 -> C.rojo; 1 -> C.rojo.copy(alpha = .4f); else -> C.tecla }).tocable(if (s == 1) tr("Sumar {0} a las que se oyen", n) else if (s == 2) tr("Quitar silencio a {0}", n) else tr("Silenciar {0}", n)) { e.mudo(q.id) }, Alignment.Center) { Texto("M", tam, if (s == 2) C.fondo else C.claro, FontWeight.Bold) }
}
@Composable
internal fun BotonS(e: Estudio, q: Pista, modifier: Modifier, tam: TextUnit = 16.sp) = Boton("S", modifier, q.solo, C.ambar, tam, etiqueta = tr(if (q.solo) "Quitar solo a {0}" else "Oír solo {0}", tr(q.nombre))) { e.solo(q.id) }

@Composable
private fun CanalEntero(e: Estudio, q: Pista, i: Int, ancho: Dp, alto: Dp) {
    val c = q.tipo.color; val n = q.nombre; val medio = (ancho - 8.dp) / 2; val calla = e.silencio(q) > 0
    Column(Modifier.width(ancho).fillMaxHeight().canal(q.id == e.p.sel, c).padding(4.dp, 3.dp), Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().height(22.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight().tocable(tr("Elegir {0}", tr(n))) { e.elegirCanal(q.id) }.padding(start = 5.dp), Alignment.CenterStart) { Texto("${i + 1}", 15.sp, C.lila, FontWeight.Bold) }
            for (k in 0..1) {
                // Tocarlo enciende o apaga el efecto; si no hay ninguno, va a elegirlo.
                val f = EFECTOS.getOrNull(e.efecto(q.id, k) - 1); val on = f != null && e.encendido(q.id, k)
                Boton("E${k + 1}", Modifier.width(27.dp).fillMaxHeight(), on, c, 12.sp, tenue = f == null, forma = RoundedCornerShape(6.dp), etiqueta = if (f == null) tr("Agregar efecto a {0}", tr(n)) else tr("{0} de {1}, encender o apagar", tr(f.nombre), tr(n))) { if (f == null) { e.eligiendoEfecto = q.id to k; e.vista = Vista.EFECTOS } else e.encenderEfecto(q.id, k) }
            }
        }
        Box(Modifier.fillMaxWidth().height(ALTO_FILA * 6 + 45.dp).alpha(if (calla) .45f else 1f)) {
            listOf(Ca.AGUDOS, Ca.MEDIOS, Ca.GRAVES, Ca.ECO, Ca.ESPACIO, Ca.LADO, Ca.ANCHO).forEachIndexed { j, p ->
                Box(Modifier.offset(if (j % 2 == 0) 0.dp else medio, ALTO_FILA * j)) { Perilla(e, q.id, par(p), 32.dp, medio, if (p == Ca.ECO) C.acida else if (p == Ca.ESPACIO) C.violeta else c, grupo = n) }
            }
        }
        val cabe = alto - 6.dp - 22.dp - (ALTO_FILA * 6 + 45.dp) - 24.dp - 6.dp
        Row(Modifier.fillMaxWidth().height(cabe), Arrangement.spacedBy(3.dp)) {
            Corredera(e, q.id, par(Ca.VOLUMEN), cabe, c, 36.dp, n)
            MedidorDeLados(e, q.id, c, Modifier.width(13.dp).fillMaxHeight().padding(vertical = 3.dp))
            Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp), Arrangement.spacedBy(4.dp)) { BotonM(e, q, Modifier.fillMaxWidth().weight(1f), 17.sp); BotonS(e, q, Modifier.fillMaxWidth().weight(1f), 17.sp) }
        }
        NombreDeCanal(e, q, 15.sp)
    }
}

@Composable
private fun NombreDeCanal(e: Estudio, q: Pista, tam: TextUnit) = Column(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(6.dp)).background(C.fondo).tocable(tr("Ir a {0}", tr(q.nombre))) { e.elegirPista(q.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().height(2.5.dp).background(q.tipo.color)); Box(Modifier.weight(1f).padding(horizontal = 3.dp), Alignment.Center) { Texto(q.nombre, tam, q.tipo.color, FontWeight.SemiBold, Ancho.ANGOSTA) }
}

/** Solo volumen, silencio y solo, para tener las catorce a la vista. */
@Composable
private fun CanalChico(e: Estudio, q: Pista, i: Int, alto: Dp, modifier: Modifier) = Column(modifier.width(104.dp).canal(q.id == e.p.sel, q.tipo.color).padding(3.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().height(20.dp).tocable(tr("Elegir {0}", tr(q.nombre))) { e.elegirCanal(q.id) }, Alignment.Center) { Texto("${i + 1}", 14.sp, C.lila, FontWeight.Bold) }
    val cabe = alto - 6.dp - 20.dp - 24.dp - 88.dp - 16.dp
    Row(Modifier.height(cabe), Arrangement.spacedBy(2.dp)) { Corredera(e, q.id, par(Ca.VOLUMEN), cabe, q.tipo.color, 30.dp, q.nombre); MedidorDeLados(e, q.id, q.tipo.color, Modifier.width(9.dp).fillMaxHeight().padding(vertical = 3.dp)) }
    BotonM(e, q, Modifier.fillMaxWidth().height(42.dp), 17.sp); BotonS(e, q, Modifier.fillMaxWidth().height(42.dp), 17.sp)
    NombreDeCanal(e, q, 13.sp)
}

/** El deslizador de volumen, con su escala atrás. */
@Composable
private fun Corredera(e: Estudio, pista: Int, p: Par, alto: Dp, c: Color, ancho: Dp, grupo: String) = Box(Modifier.size(ancho, alto)) {
    Canvas(Modifier.fillMaxSize()) {
        val u = 1.dp.toPx(); val a = 12 * u; val h = size.height - 24 * u
        for (i in 0..10) { val y = a + h * i / 10; val w = if (i % 5 == 0) .46f else .34f; drawLine(C.apagado, Offset(size.width * (.5f - w), y), Offset(size.width * (.5f + w), y), 1.1f * u) }
    }
    Deslizador(e, pista, p, alto, c, ancho, grupo = grupo)
}

/** Izquierda y derecha por separado, en luces: del color del canal, ámbar al acercarse al tope y rojo al llegar. */
@Composable
internal fun MedidorDeLados(e: Estudio, pista: Int, color: Color, modifier: Modifier) = Canvas(modifier) {
    e.pulso
    val k = PISTAS + pista * 2; val u = 1.dp.toPx(); val n = (size.height / (4.6f * u)).toInt().coerceIn(6, 40); val s = size.height / n; val w = (size.width - 2 * u) / 2
    for (l in 0..1) { val v = sqrt((e.niveles[k + l] * 1.15f).coerceIn(0f, 1f)); for (i in 0 until n) {
        val t = i / n.toFloat(); val c = if (t > .88f) C.rojo else if (t > .72f) C.ambar else color
        drawRoundRect(if (t < v - .001f) c else c.copy(alpha = .16f), Offset(l * (w + 2 * u), size.height - (i + 1) * s + .6f * u), Size(w, s - 1.4f * u), CornerRadius(u))
    } }
}

@Composable
private fun SalidaFinal(e: Estudio, modifier: Modifier) = Column(modifier.clip(RoundedCornerShape(9.dp)).background(T(0x6B040309)).border(1.dp, C.calipso.copy(alpha = .6f), RoundedCornerShape(9.dp)).padding(5.dp, 3.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
    val m = Mezcla.master
    Box(Modifier.fillMaxWidth().height(22.dp).tocable(tr("Ir a {0}", tr("Máster"))) { e.vista = Vista.MASTER }, Alignment.Center) { Texto("Máster", 15.sp, C.claro, FontWeight.Bold) }
    for (i in listOf(Ma.AGUDOS, Ma.MEDIOS, Ma.GRAVES)) Perilla(e, MASTER, m[i], 32.dp, 66.dp, C.calipso, grupo = "Máster")
    Boton("Límite", Modifier.fillMaxWidth().height(28.dp), e.limitador, C.ambar, 13.sp, etiqueta = if (e.limitador) "Apagar el limitador" else "Encender el limitador") { e.cambiarLimitador() }
    Spacer(Modifier.height(2.dp))
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { val h = maxHeight
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { Corredera(e, MASTER, m[Ma.VOLUMEN], h, C.calipso, 40.dp, "Máster"); MedidorDeLados(e, MASTER, C.calipso, Modifier.width(17.dp).fillMaxHeight().padding(vertical = 3.dp)) }
    }
    Box(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(6.dp)).background(C.fondo), Alignment.Center) { val v = e.valor(MASTER, Ma.VOLUMEN); Texto(e.decibeles(v * v * 1.4f), 14.sp, C.calipso, FontWeight.SemiBold) }
}

/** Qué máquinas bajan con el bombo, cuánto y qué tan rápido vuelven. */
@Composable
private fun Bombeo(e: Estudio, alto: Dp) {
    if (e.p.pistas.none { it.tipo == Tipo.PULSO }) return Box(Modifier.fillMaxSize(), Alignment.Center) { Texto("El bombeo sigue al bombo de Pulso. Agrega una Pulso en el Rack.", 17.sp, C.lila, alinear = TextAlign.Center, lineas = 3) }
    val filas = if (e.p.pistas.size > A_LA_VISTA) 2 else 1; val h = ((alto - AIRE) / 2).coerceAtMost(172.dp)
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(AIRE)) {
        e.p.pistas.chunked(A_LA_VISTA).forEach { f -> Row(Modifier.fillMaxWidth().height(h), Arrangement.spacedBy(AIRE)) {
            f.forEach { q ->
                val on = e.bombea(q.id); val c = if (on) C.ambar else C.apagado; val bateria = q.tipo == Tipo.PULSO
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().canal(on, C.ambar).padding(5.dp)) { val medio = maxWidth / 2
                    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        Texto(q.nombre, 15.sp, q.tipo.color, FontWeight.Bold, Ancho.ANGOSTA)
                        if (bateria) Box(Modifier.weight(1f), Alignment.Center) { Texto("Su bombo marca cuándo bajan las demás", 13.sp, C.lila, alinear = TextAlign.Center, lineas = 5) }
                        else {
                            Boton(if (on) "Baja" else "No baja", Modifier.fillMaxWidth().height(44.dp), on, C.ambar, 14.sp, etiqueta = tr(if (on) "Que {0} no baje con el bombo" else "Que {0} baje con el bombo", tr(q.nombre))) { e.cambiarBombeo(q.id) }
                            Row(Modifier.weight(1f).alpha(if (on) 1f else .5f), verticalAlignment = Alignment.CenterVertically) { Perilla(e, q.id, par(Ca.BOMBEO), 42.dp, medio, c, "Cuánto", q.nombre); Perilla(e, q.id, par(Ca.VUELTA), 42.dp, medio, c, "Vuelta", q.nombre) }
                        }
                    }
                }
            }
            repeat(A_LA_VISTA - f.size) { Spacer(Modifier.weight(1f)) }
        } }
        if (filas == 1) Texto("Con cada bombo, estas máquinas le hacen espacio: es el sonido del house y el reggaetón. Cuánto es lo que bajan, y Vuelta, lo que tardan en volver. Si le bajas todo el volumen al bombo, sigue marcando sin oírse.", 15.sp, C.lila, lineas = 5)
    }
}
