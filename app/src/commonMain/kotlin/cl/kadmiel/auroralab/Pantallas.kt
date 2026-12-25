package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

fun Modifier.margen(x: Int, y: Int) = padding(start = x.dp, top = y.dp)

/** La interfaz está dibujada sobre 412 unidades de alto y se escala a cualquier pantalla. */
@Composable
fun App(e: Estudio, animar: Boolean = true) = ConLetras {
    BoxWithConstraints(Modifier.fillMaxSize().background(C.fondo)) {
        val px = min(constraints.maxHeight / 412f, constraints.maxWidth / 860f)
        CompositionLocalProvider(LocalDensity provides Density(px, 1f)) { Marco(e, animar) }
    }
}

@Composable
private fun Marco(e: Estudio, animar: Boolean) {
    var tiempo by remember { mutableFloatStateOf(4f) }
    var aviso by remember { mutableStateOf(false) }
    LaunchedEffect(animar) {
        if (!animar) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { e.latido(); tiempo = (it - t0) / 1e9f }
    }
    LaunchedEffect(e.mensajeN) { if (e.mensajeN > 0) { aviso = true; delay(2000L + e.mensaje.length * 35); aviso = false } }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            Riel(e)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (e.vista) {
                    Vista.MAQUINA -> if (e.editando) Placa(e.pista.tipo.placa) { Editor(e) } else when (e.pista.tipo) {
                        Tipo.ACIDA -> Acida(e) { tiempo }
                        Tipo.PULSO -> Pulso(e)
                        Tipo.PRISMA -> Prisma(e) { tiempo }
                    }
                    Vista.PRESETS -> Presets(e)
                    Vista.AGREGAR -> Agregar(e)
                    Vista.MEZCLA -> MesaDeMezcla(e)
                    Vista.MASTER -> Master(e) { tiempo }
                    Vista.CANCION -> Cancion(e)
                    Vista.MIDI -> Controlador(e)
                    Vista.MENU -> Menu(e)
                    Vista.ABRIR -> Abrir(e)
                }
            }
            Transporte(e)
        }
        if (aviso) Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).shadow(8.dp, RoundedCornerShape(22.dp)).background(C.claro, RoundedCornerShape(22.dp)).padding(20.dp, 9.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Texto(e.mensaje, 15.sp, Color(0xFF1D1940), FontWeight.SemiBold, lineas = 3)
        }
    }
}

/** Título y bajada en 44 unidades, sin depender del interlineado de la tipografía. */
@Composable
private fun Titulo(t: String, bajada: String, modifier: Modifier) = Box(modifier.height(44.dp)) {
    Texto(t, 24.sp, C.claro, FontWeight.Bold, Ancho.ANCHA, modifier = Modifier.align(Alignment.TopStart).offset(y = (-7).dp))
    Texto(bajada, 12.sp, C.lila, modifier = Modifier.align(Alignment.BottomStart).offset(y = 3.dp))
}

@Composable
fun Logo(modifier: Modifier) = Canvas(modifier) {
    val k = size.minDimension / 34
    listOf(Triple(5f, 18f to 25f, C.acida), Triple(11f, 10f to 28f, Color(0xFF4FB4DE)), Triple(17f, 5f to 26f, C.indigo), Triple(23f, 13f to 28f, Color(0xFF9A6BF7)), Triple(29f, 20f to 25f, C.violeta))
        .forEach { (x, y, c) -> drawLine(c, Offset(x * k, y.first * k), Offset(x * k, y.second * k), 3.8f * k, StrokeCap.Round) }
}

@Composable
private fun Riel(e: Estudio) = Column(Modifier.width(66.dp).fillMaxHeight().background(C.riel).padding(5.dp, 5.dp, 5.dp, 0.dp), Arrangement.spacedBy(5.dp)) {
    val forma = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().height(48.dp).clip(forma).background(if (e.vista == Vista.MENU) C.activo else Color.Transparent).tocable("Menú") { e.vista = Vista.MENU }, Arrangement.Center, Alignment.CenterHorizontally) {
        Logo(Modifier.size(24.dp)); Texto("Menú", 12.sp, C.claro, FontWeight.SemiBold)
    }
    @Composable fun Ficha(t: String, on: Boolean, fondo: List<Color>, luz: Color, nivel: () -> Float, accion: () -> Unit) =
        Column(Modifier.fillMaxWidth().height(40.dp).clip(forma).background(Brush.verticalGradient(if (on) listOf(C.activo, Color(0xFF241F52)) else fondo)).then(if (on) Modifier.border(2.dp, C.calipso, forma) else Modifier).tocable(t, accion = accion).padding(horizontal = 6.dp), Arrangement.Center) {
            Texto(t, 13.sp, if (on) C.claro else C.lila, FontWeight.SemiBold, Ancho.ANGOSTA)
            Spacer(Modifier.height(3.dp))
            Canvas(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x73000000))) { e.pulso; drawRect(luz, size = Size(size.width * nivel().coerceIn(.04f, 1f), size.height)) }
        }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 5.dp), Arrangement.spacedBy(4.dp)) {
        e.p.pistas.forEach { q -> Ficha(q.nombre, (e.vista == Vista.MAQUINA || e.vista == Vista.PRESETS) && e.p.sel == q.id, q.tipo.placa, q.tipo.color, { e.niveles[q.id] }) { e.elegirPista(q.id) } }
        Ficha("Rack", e.vista == Vista.AGREGAR, listOf(Color(0xFF1D1940), C.riel), C.lila, { 0f }) { e.vista = Vista.AGREGAR }
        Ficha("Mezcla", e.vista == Vista.MEZCLA, listOf(Color(0xFF231E5C), Color(0xFF0F0C28)), C.calipso, { e.nivel }) { e.vista = Vista.MEZCLA }
        Ficha("Máster", e.vista == Vista.MASTER, listOf(Color(0xFF3B1C6B), Color(0xFF120A26)), C.calipso, { e.nivel }) { e.vista = Vista.MASTER }
        Ficha("Canción", e.vista == Vista.CANCION, listOf(Color(0xFF1B3A63), Color(0xFF0A1024)), C.calipso, { if (e.p.cancion && e.posicion >= 0) (e.posicion / 16 / e.p.compases.coerceAtLeast(1)).toFloat() else 0f }) { e.vista = Vista.CANCION }
        Ficha("MIDI", e.vista == Vista.MIDI, listOf(Color(0xFF33206E), Color(0xFF100A2A)), C.fucsia, { if (e.controladores.isEmpty()) 0f else 1f }) { e.vista = Vista.MIDI }
    }
}

@Composable
private fun Transporte(e: Estudio) = Column(Modifier.width(74.dp).fillMaxHeight().background(C.riel).padding(6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
    val f = RoundedCornerShape(12.dp); val ancho = Modifier.fillMaxWidth()
    Box(ancho.height(66.dp).clip(f).background(if (e.sonando) C.claro else C.acida).tocable(if (e.sonando) "Detener" else "Reproducir") { e.tocar() }, Alignment.Center) {
        Icono(if (e.sonando) "M6 6h12v12H6z" else "M7 4.5v15l12.5-7.5z", C.fondo, Modifier.size(34.dp), relleno = true)
    }
    Box(ancho.height(46.dp).clip(f).background(if (e.grabando) C.rojo else C.tecla).tocable(if (e.grabando) "Dejar de grabar" else "Grabar lo que tocas") { e.grabar() }, Alignment.Center) {
        Box(Modifier.size(20.dp).background(if (e.grabando) Color.White else if (e.p.cancion) C.apagado else C.rojo, RoundedCornerShape(10.dp)))
    }
    Column(ancho.clip(f)) {
        Boton("Patrón", ancho.height(38.dp), !e.p.cancion, etiqueta = "Sonar el patrón", forma = RoundedCornerShape(0.dp)) { e.modoCancion(false) }
        Boton("Canción", ancho.height(38.dp), e.p.cancion, etiqueta = "Sonar la canción", forma = RoundedCornerShape(0.dp)) { e.modoCancion(true) }
    }
    Column(ancho.clip(RoundedCornerShape(10.dp)).background(C.fondo).padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val compas by remember(e) { derivedStateOf { val p = if (e.posicion < 0) (if (e.p.cancion) e.partir * 16.0 else 0.0) else if (e.p.cancion) e.posicion else e.posicion % e.patron.pasos; "${(p / 16).toInt() + 1}.${(p / 4).toInt() % 4 + 1}" } }
        Texto(compas, 19.sp, peso = FontWeight.SemiBold); Texto("Compás", 11.sp, C.apagado)
    }
    Spacer(Modifier.weight(1f))
    Column(ancho.clip(f).background(C.tecla), horizontalAlignment = Alignment.CenterHorizontally) {
        Repetidor("+", "Subir tempo") { e.ponerTempo(e.p.tempo + 1) }
        Column(ancho.height(48.dp).background(if (e.metronomo) C.calipso else C.fondo).tocable("${e.p.tempo} BPM. Metrónomo ${if (e.metronomo) "encendido" else "apagado"}") { e.cambiarMetronomo() }, Arrangement.Center, Alignment.CenterHorizontally) {
            val c = if (e.metronomo) C.fondo else C.calipso
            Texto("${e.p.tempo}", 20.sp, c, FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { Icono("M5 21h14L15 3H9zM12 16l7-10", c, Modifier.size(13.dp), 2.4f); Texto(" BPM", 11.sp, c) }
        }
        Repetidor("−", "Bajar tempo") { e.ponerTempo(e.p.tempo - 1) }
    }
}

@Composable
private fun Repetidor(t: String, etiqueta: String, accion: () -> Unit) {
    val hacer by rememberUpdatedState(accion); val ambito = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(38.dp).semantics { contentDescription = etiqueta }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume(); hacer()
            val tarea = ambito.launch { delay(380); while (true) { hacer(); delay(65) } }
            do { val v = awaitPointerEvent() } while (v.changes.any { it.pressed })
            tarea.cancel()
        }
    }, Alignment.Center) { Texto(t, 24.sp) }
}

@Composable
fun Placa(colores: List<Color>, contenido: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Brush.linearGradient(colores))) {
    Canvas(Modifier.fillMaxSize()) {
        val u = 1.dp.toPx()
        for (x in listOf(5 * u, size.width - 12 * u)) for (y in listOf(24 * u, size.height - 40 * u)) drawRoundRect(C.fondo, Offset(x, y), Size(7 * u, 16 * u), androidx.compose.ui.geometry.CornerRadius(3.5f * u))
    }
    Column(Modifier.fillMaxSize().padding(17.dp, 6.dp), Arrangement.spacedBy(6.dp), content = contenido)
}

/** Título, pantalla de presets y silencio. Lo comparten las tres máquinas. */
@Composable
private fun Encabezado(e: Estudio) = Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val q = e.pista
    Titulo(q.nombre, if (q.nombre == q.tipo.nombre) q.tipo.bajada else q.tipo.nombre, Modifier.width(128.dp))
    Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo), verticalAlignment = Alignment.CenterVertically) {
        if (e.asignando) Box(Modifier.weight(1f), Alignment.Center) { AvisoAsignar(e) } else {
            Flecha("M15 5l-7 7 7 7", "Preset anterior") { e.presetVecino(-1) }
            Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                var x = 0f
                detectHorizontalDragGestures({ x = 0f }, { if (x < -40.dp.toPx()) e.presetVecino(1) else if (x > 40.dp.toPx()) e.presetVecino(-1) }) { c, d -> c.consume(); x += d }
            }.tocable("Presets, ${q.preset}") { e.vista = Vista.PRESETS }, Alignment.Center) { Texto(e.pantalla ?: q.preset, 18.sp, C.calipso, FontWeight.SemiBold, Ancho.ANGOSTA) }
            Flecha("M9 5l7 7-7 7", "Preset siguiente") { e.presetVecino(1) }
        }
    }
    if (e.asignando) Boton("Listo", Modifier.width(76.dp).fillMaxHeight(), true, C.fucsia, 15.sp) { e.modoAsignar() } else {
        Boton("M", Modifier.width(44.dp).fillMaxHeight(), q.mudo, C.rojo, 16.sp, etiqueta = if (q.mudo) "Quitar silencio" else "Silenciar") { e.mudo(q.id) }
        Boton("S", Modifier.width(44.dp).fillMaxHeight(), q.solo, C.calipso, 16.sp, etiqueta = if (q.solo) "Quitar solo" else "Oír solo esta") { e.solo(q.id) }
        Deshacer(e)
    }
}

@Composable
private fun Deshacer(e: Estudio) = Box(Modifier.size(46.dp, 44.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla).tocable("Deshacer") { e.deshacer() }, Alignment.Center) { Icono("M9 6L4 11l5 5M4 11h10a5 5 0 0 1 0 10h-3", if (e.hayDeshacer) C.claro else C.apagado, Modifier.size(21.dp)) }

@Composable
private fun AvisoAsignar(e: Estudio) = Texto(e.esperando?.let { "Mueve el control para ${e.nombreDestino(it)}" } ?: "Toca lo que quieres manejar", 17.sp, C.fucsia, FontWeight.SemiBold, Ancho.ANGOSTA)

/** Encabezado de las pantallas que no son máquinas. */
@Composable
fun Cabecera(e: Estudio, titulo: String, bajada: String, texto: String, botones: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
    Titulo(titulo, bajada, Modifier.width(128.dp))
    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) { if (e.asignando) AvisoAsignar(e) else Texto(e.pantalla ?: texto, 16.sp, C.calipso, FontWeight.SemiBold, Ancho.ANGOSTA) }
    if (e.asignando) Boton("Listo", Modifier.width(76.dp).fillMaxHeight(), true, C.fucsia, 15.sp) { e.modoAsignar() } else { botones(); Deshacer(e) }
}

@Composable
private fun Acida(e: Estudio, tiempo: () -> Float) = Placa(Tipo.ACIDA.placa) {
    val a = Tipo.ACIDA.params; val i = e.p.sel
    @Composable fun K(p: Int, ancho: androidx.compose.ui.unit.Dp = 58.dp) = Perilla(e, i, a[p], ancho = ancho)
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(6.dp)) {
        Aurora(e, tiempo, Modifier.weight(1f).fillMaxHeight())
        Seccion("Oscilador", Modifier.width(78.dp).fillMaxHeight()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) { Onda(e, Ac.ONDA, C.acida); Perilla(e, i, a[Ac.AFINAR], 44.dp) }
        }
        Seccion("Filtro", Modifier.width(244.dp).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Perilla(e, i, a[Ac.CORTE], 98.dp, 108.dp)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ac.RESO, 66.dp); K(Ac.ENV, 66.dp) }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ac.CAIDA); K(Ac.ACENTO) }
            }
        }
        Seccion("Vaivén", Modifier.width(66.dp).fillMaxHeight()) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ac.RITMO); K(Ac.FONDO) } }
        Seccion("Salida", Modifier.width(130.dp).fillMaxHeight()) {
            Row {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ac.SAT, 64.dp); K(Ac.DESLIZAR, 64.dp) }
                Column(Modifier.height(124.dp), Arrangement.Center) { Perilla(e, i, a[Ac.VOLUMEN], 54.dp, 62.dp, C.calipso) }
            }
        }
    }
    FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp))
    Teclado(e, Modifier.fillMaxWidth().weight(1f))
}

@Composable
private fun Onda(e: Estudio, p: Int, color: Color) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val o = ONDAS[e.onda(p)]
    Box(Modifier.size(54.dp, 38.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Onda ${o.first}, cambiar") { e.cambiarOnda(p) }, Alignment.Center) {
        Canvas(Modifier.size(32.dp, 20.dp)) { scale(size.width / 32, size.height / 20, Offset.Zero) { drawPath(trazo(o.second), color, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    }
    Texto(o.first, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
}

@Composable
private fun Pulso(e: Estudio) = Placa(Tipo.PULSO.placa) {
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(5.dp)) {
        GOLPES.forEachIndexed { g, n ->
            Seccion(n, Modifier.weight(1f).fillMaxHeight()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (f in 0..1) Row { for (c in 0..1) Perilla(e, e.p.sel, Tipo.PULSO.params[g * 4 + f * 2 + c], 40.dp, 43.dp, C.violeta, grupo = n) }
                }
            }
        }
    }
    FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp))
    Golpes(e, Modifier.fillMaxWidth().weight(1f))
}

@Composable
private fun Prisma(e: Estudio, tiempo: () -> Float) = Placa(Tipo.PRISMA.placa) {
    val a = Tipo.PRISMA.params; val i = e.p.sel
    @Composable fun K(p: Int, ancho: androidx.compose.ui.unit.Dp = 58.dp) = Perilla(e, i, a[p], ancho = ancho, color = C.indigo)
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(5.dp)) {
        Seccion("Osciladores", Modifier.width(126.dp).fillMaxHeight()) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Onda(e, Pr.ONDA1, C.indigo); Onda(e, Pr.ONDA2, C.fucsia) }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Pr.DESAFINAR); K(Pr.MEZCLA) }
            }
        }
        Seccion("Filtro", Modifier.width(176.dp).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Perilla(e, i, a[Pr.CORTE], 90.dp, 98.dp, C.indigo)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Pr.RESO, 68.dp); K(Pr.ENV, 68.dp) }
            }
        }
        Seccion("Forma", Modifier.width(192.dp).fillMaxHeight()) {
            Row {
                for (k in listOf(Pr.ATAQUE, Pr.CAIDA, Pr.SOSTEN, Pr.SOLTAR)) Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) { Deslizador(e, i, a[k], 104.dp, C.indigo); Texto(a[k].nombre, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA) }
            }
        }
        Seccion("Vaivén", Modifier.width(62.dp).fillMaxHeight()) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Pr.RITMO); K(Pr.FONDO) } }
        Seccion("Salida", Modifier.width(66.dp).fillMaxHeight()) { Perilla(e, i, a[Pr.VOLUMEN], 54.dp, 62.dp, C.calipso) }
        Aurora(e, tiempo, Modifier.weight(1f).fillMaxHeight())
    }
    FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp))
    Teclado(e, Modifier.fillMaxWidth().weight(1f))
}

val ONDAS = listOf("Sierra" to "M2 17L15 3v14L28 3v14", "Cuadrada" to "M2 17V3h9v14h9V3h9", "Triángulo" to "M2 17L9 3l9 14 9-14", "Seno" to "M2 10c4-11 9-11 14 0s10 11 14 0")

@Composable
private fun Flecha(d: String, etiqueta: String, accion: () -> Unit) = Box(Modifier.size(46.dp, 44.dp).tocable(etiqueta, accion = accion), Alignment.Center) { Icono(d, C.calipso, Modifier.size(18.dp), 2.6f) }

@Composable
fun Casilla(t: String, elegida: Boolean, llena: Boolean, etiqueta: String, modifier: Modifier, color: Color = C.acida, accion: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(if (elegida) color else C.tecla).tocable(etiqueta, accion = accion), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Texto(t, 17.sp, if (elegida) C.fondo else C.lila, FontWeight.SemiBold)
        Box(Modifier.size(18.dp, 3.dp).background(if (llena) (if (elegida) C.fondo else color) else Color(0x1FFFFFFF), RoundedCornerShape(2.dp)))
    }

@Composable
private fun FilaPatrones(e: Estudio, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(5.dp)) {
    val alto = Modifier.fillMaxHeight(); val q = e.pista; val banco = q.actual[0]; val color = q.tipo.color
    Box(alto.width(54.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Banco $banco, elegir otro") { e.eligiendoPatron = !e.eligiendoPatron }, Alignment.Center) { Texto("$banco", 21.sp, peso = FontWeight.Bold) }
    if (e.eligiendoPatron) for (b in 'A'..'H') Casilla("$b", b == banco, (1..8).any { q.lleno("$b$it") }, "Banco $b", alto.weight(1f), color) { e.elegirPatron("$b${q.actual[1]}"); e.eligiendoPatron = false }
    else for (i in 1..8) Casilla("$i", "$banco$i" == q.actual, q.lleno("$banco$i"), "Patrón $banco$i", alto.weight(1f), color) { e.elegirPatron("$banco$i") }
    if (q.tipo != Tipo.PULSO) {
        Boton("Oct−", alto.width(48.dp), etiqueta = "Bajar octava") { e.octava(-1) }
        Boton("Oct+", alto.width(48.dp), etiqueta = "Subir octava") { e.octava(1) }
    }
    Boton("Editar", alto.width(82.dp), true, C.acida, 15.sp) { e.editar(true) }
}

@Composable
private fun Agregar(e: Estudio) = Placa(listOf(Color(0xFF211C58), Color(0xFF0B0920))) {
    Cabecera(e, "Rack", "Tus máquinas", "Elegida: ${e.pista.nombre}. Van ${e.p.pistas.size} de $PISTAS") {
        val m = Modifier.fillMaxHeight()
        Boton("Subir", m.width(64.dp)) { e.moverPista(-1) }; Boton("Bajar", m.width(64.dp)) { e.moverPista(1) }; Boton("Quitar", m.width(68.dp)) { e.quitarPista() }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(e.p.pistas, key = { it.id }) { q ->
            val on = q.id == e.p.sel
            Row(Modifier.height(48.dp).clip(RoundedCornerShape(10.dp)).background(Brush.horizontalGradient(q.tipo.placa)).then(if (on) Modifier.border(2.dp, C.calipso, RoundedCornerShape(10.dp)) else Modifier).tocable("Elegir ${q.nombre}") { e.elegirPista(q.id); e.vista = Vista.AGREGAR }.padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icono(q.tipo.dibujo, q.tipo.color, Modifier.size(20.dp), 2.4f); Texto(q.nombre, 16.sp, C.claro, FontWeight.SemiBold)
            }
        }
    }
    Texto("Agregar otra", 15.sp, C.claro, FontWeight.Bold)
    Row(Modifier.fillMaxWidth().height(92.dp), Arrangement.spacedBy(8.dp)) {
        Tipo.entries.forEach { t ->
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(t.placa)).tocable("Agregar ${t.nombre}") { e.agregar(t) }.padding(horizontal = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Icono(t.dibujo, t.color, Modifier.size(40.dp), 1.9f); Column { Texto(t.nombre, 21.sp, C.claro, FontWeight.Bold, Ancho.ANCHA); Texto(t.bajada, 14.sp, C.lila) }
            }
        }
    }
}

@Composable
private fun MesaDeMezcla(e: Estudio) = Placa(listOf(Color(0xFF231E5C), Color(0xFF0B0920))) {
    Cabecera(e, "Mezcla", "Un canal por máquina", "Toca un nombre para ir a esa máquina")
    Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        e.p.pistas.forEach { q ->
            val c = q.tipo.color; val n = q.nombre
            fun par(i: Int) = Mezcla.canal[i - CANAL]
            Column(Modifier.width(180.dp).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Color(0x6B040309)).padding(8.dp, 4.dp), Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth().height(28.dp).tocable("Ir a $n") { e.elegirPista(q.id) }, verticalAlignment = Alignment.CenterVertically) { Texto(n, 16.sp, c, FontWeight.Bold, modifier = Modifier.weight(1f)); Box(Modifier.size(9.dp).background(c, RoundedCornerShape(5.dp))) }
                listOf(listOf(Ca.AGUDOS, Ca.MEDIOS, Ca.GRAVES), listOf(Ca.ECO, Ca.ESPACIO, Ca.LADO)).forEach { f -> Row { f.forEach { Perilla(e, q.id, par(it), 42.dp, 54.dp, if (it == Ca.ECO) C.acida else if (it == Ca.ESPACIO) C.violeta else c, grupo = n) } } }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Deslizador(e, q.id, par(Ca.VOLUMEN), 172.dp, c, 56.dp, grupo = n)
                    Medidor(e, q.id, c, Modifier.size(14.dp, 156.dp))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                        Boton("M", Modifier.fillMaxWidth().height(56.dp), q.mudo, C.rojo, 18.sp, etiqueta = "Silenciar $n") { e.mudo(q.id) }
                        Boton("S", Modifier.fillMaxWidth().height(56.dp), q.solo, C.calipso, 18.sp, etiqueta = "Oír solo $n") { e.solo(q.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Master(e: Estudio, tiempo: () -> Float) = Placa(listOf(Color(0xFF3B1C6B), Color(0xFF0E0A24))) {
    val m = Mezcla.master
    Cabecera(e, "Máster", "Salida final", "Eco, espacio y volumen de todo")
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(126.dp), Arrangement.spacedBy(6.dp)) {
                Seccion("Eco", Modifier.weight(1f).fillMaxHeight()) { Row { for (i in 0..3) Perilla(e, MASTER, m[i], 60.dp, 78.dp, C.acida, grupo = "Eco") } }
                Seccion("Espacio", Modifier.weight(1f).fillMaxHeight()) { Row { for (i in 4..7) Perilla(e, MASTER, m[i], 60.dp, 78.dp, C.violeta, grupo = "Espacio") } }
            }
            Aurora(e, tiempo, Modifier.fillMaxWidth().weight(1f))
            Texto("El eco sigue el tempo. Cada máquina decide en Mezcla cuánto manda a cada efecto.", 14.sp, C.lila)
        }
        Seccion("Volumen", Modifier.width(112.dp).fillMaxHeight()) { Row(Modifier.fillMaxHeight().padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Deslizador(e, MASTER, m[Ma.VOLUMEN], 270.dp, C.calipso, 50.dp); Medidor(e, MASTER, C.calipso, Modifier.size(16.dp, 250.dp)) } }
    }
}

@Composable
private fun Presets(e: Estudio) = Placa(e.pista.tipo.placa) {
    val actual = e.pista.preset; val color = e.pista.tipo.color
    var nombre by remember(actual, e.p.sel) { mutableStateOf(if (Fabrica.de(e.pista.tipo).any { it.nombre == actual }) "" else actual) }
    val foco = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Titulo("Presets", "De ${e.pista.tipo.nombre}", Modifier.width(124.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (nombre.isEmpty()) Texto("Nombre para guardar este sonido", 15.sp, C.apagado)
            BasicTextField(nombre, { nombre = it.take(24) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nombre del preset" }, singleLine = true, textStyle = TextStyle(C.claro, 17.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Boton("Guardar", Modifier.width(88.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); e.guardarPreset(nombre) }
        Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { foco.clearFocus(); e.vista = Vista.MAQUINA }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(e.presets(e.pista.tipo), key = { it.nombre }) { p ->
            val on = p.nombre == actual; val propio = p in e.propios
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(if (on) color else C.tecla).tocable("Preset ${p.nombre}") { e.cargar(p) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Texto(p.nombre, 17.sp, if (on) C.fondo else C.claro, FontWeight.SemiBold); Texto(if (propio) "Tuyo" else "De fábrica", 12.sp, if (on) C.fondo else C.lila) }
                if (propio) Box(Modifier.size(48.dp, 60.dp).tocable("Borrar ${p.nombre}") { e.borrarPreset(p) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", if (on) C.fondo else C.lila, Modifier.size(20.dp)) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        Boton("Importar archivo", m, tam = 15.sp) { e.importar() }
        Boton("Exportar el actual", m, tam = 15.sp) { e.exportarPreset() }
        Boton("Compartir el actual", m, tam = 15.sp) { e.compartirPreset() }
    }
}

@Composable
private fun Cuadro(titulo: String, modifier: Modifier, contenido: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Color(0x73040309)).padding(14.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
    Texto(titulo, 16.sp, C.claro, FontWeight.Bold); contenido()
}

@Composable
private fun Controlador(e: Estudio) = Placa(listOf(Color(0xFF33206E), Color(0xFF100A2A))) {
    Titulo("Controlador", "MIDI por USB", Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(10.dp)) {
        Cuadro("Conexión", Modifier.weight(1f)) {
            if (e.controladores.isEmpty()) Texto("Conecta tu controlador con un adaptador OTG. Aparecerá aquí solo.", 15.sp, C.lila, lineas = 4)
            e.controladores.forEach { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(11.dp).background(C.acida, RoundedCornerShape(6.dp))); Spacer(Modifier.width(10.dp)); Texto(it, 17.sp, C.claro, FontWeight.SemiBold) } }
            Spacer(Modifier.weight(1f))
            e.ultimoControl?.let { (cc, v) -> Texto("Último control: $cc, valor ${(v * 127).roundToInt()}", 14.sp, C.lila) }
            Texto("Tus teclas suenan en ${e.pista.nombre}", 14.sp, C.lila)
            Texto(if (e.teclas.isEmpty()) "Toca una tecla para probar" else "Suena " + e.teclas.sorted().joinToString(", ") { nombreNota(it) }, 16.sp, if (e.teclas.isEmpty()) C.lila else C.calipso, FontWeight.SemiBold)
        }
        Cuadro("Perillas asignadas", Modifier.weight(1.2f)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp)) {
                if (e.controles.isEmpty()) Texto("Puedes manejar cualquier perilla o deslizador, también los de Mezcla y Máster, con los de tu controlador.", 15.sp, C.lila, lineas = 4)
                e.controles.toList().sortedBy { it.first }.forEach { (cc, d) ->
                    val n = e.nombreDestino(d)
                    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texto(n, 16.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Texto("Control $cc", 14.sp, C.lila)
                        Box(Modifier.size(50.dp, 44.dp).tocable("Soltar $n") { e.soltar(cc) }, Alignment.Center) { Icono("M6 6l12 12M18 6L6 18", C.lila, Modifier.size(18.dp), 2.4f) }
                    }
                }
            }
            Boton("Asignar una perilla", Modifier.fillMaxWidth().height(50.dp), true, C.fucsia, 15.sp) { e.modoAsignar() }
        }
    }
}

@Composable
private fun Segmentos(op: List<String>, elegido: Int, modifier: Modifier = Modifier, alElegir: (Int) -> Unit) = Row(modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(9.dp))) {
    op.forEachIndexed { i, t -> Boton(t, Modifier.weight(1f).fillMaxHeight(), i == elegido, forma = RoundedCornerShape(0.dp)) { alElegir(i) } }
}

@Composable
private fun Accion(t: String, d: String, modifier: Modifier, encendida: Boolean = false, accion: () -> Unit) = Row(modifier.clip(RoundedCornerShape(10.dp)).background(if (encendida) C.acida else C.tecla).tocable(accion = accion).padding(horizontal = 13.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
    val c = if (encendida) C.fondo else C.claro
    Icono(d, if (encendida) c else C.calipso, Modifier.size(20.dp)); Texto(t, 15.sp, c, FontWeight.SemiBold)
}

@Composable
private fun Menu(e: Estudio) = Placa(listOf(Color(0xFF211C58), Color(0xFF0B0920))) {
    val foco = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        Logo(Modifier.size(34.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (e.p.nombre.isEmpty()) Texto("Nombre del proyecto", 16.sp, C.apagado)
            BasicTextField(e.p.nombre, e::nombrar, Modifier.fillMaxWidth().semantics { contentDescription = "Nombre del proyecto" }, singleLine = true, textStyle = TextStyle(C.claro, 18.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Deshacer(e)
        Boton("Cerrar", Modifier.width(84.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); e.vista = Vista.MAQUINA }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.08f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
            val f = Modifier.fillMaxWidth().weight(1f)
            Accion("Importar MIDI o canción", "M12 3v12M7 10l5 5 5-5M4 19h16", f, true) { foco.clearFocus(); e.importar() }
            Accion("Abrir", "M3 6h6l2 3h10v10H3z", f) { foco.clearFocus(); e.verCanciones() }
            Accion("Guardar", "M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6", f) { foco.clearFocus(); e.guardarCancion() }
            Accion("Proyecto nuevo", "M12 5v14M5 12h14", f) { foco.clearFocus(); e.nuevo() }
            Row(f, Arrangement.spacedBy(6.dp)) {
                Boton("Exportar", Modifier.weight(1f).fillMaxHeight(), tam = 15.sp, etiqueta = "Exportar canción") { e.exportarCancion() }
                Boton("Compartir", Modifier.weight(1f).fillMaxHeight(), tam = 15.sp, etiqueta = "Compartir canción") { e.compartirCancion() }
            }
        }
        Cuadro("Ritmo", Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                PerillaLibre("Shuffle ${(e.p.shuffle * 100).roundToInt()}", e.p.shuffle, 78.dp, 104.dp, C.violeta, 0f, empieza = { e.marcar() }, etiqueta = "Shuffle") { e.ponerShuffle(it) }
                PerillaLibre("Metrónomo ${(e.volMetro * 100).roundToInt()}", e.volMetro, 78.dp, 104.dp, C.acida, .5f, etiqueta = "Volumen del metrónomo") { e.ponerVolMetro(it) }
            }
            Segmentos(listOf("Corcheas", "Semicorcheas"), if (e.p.shuffle16) 1 else 0) { e.ponerShuffle(e.p.shuffle, it == 1) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).semantics { contentDescription = "Marcar el tempo" }.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); e.marcarTempo(d.uptimeMillis) } }, Alignment.Center) { Texto("Marca el tempo: ${e.p.tempo} BPM", 15.sp, peso = FontWeight.SemiBold) }
        }
        Cuadro("Audio", Modifier.weight(1f)) {
            Segmentos(listOf("Automático", "AAudio", "OpenSL"), e.api) { e.elegirApi(it) }
            val a = e.audio.split("|")
            if (a.size == 5) {
                Dato("En uso", a[0]); Dato(if (a[2] == "1") "Latencia medida" else "Latencia estimada", "${a[1].toDoubleOrNull()?.roundToInt() ?: 0} ms"); Dato("Frecuencia", "${a[3]} Hz")
                if (a[4] != "-1") Dato("Cortes", a[4]); Dato("Uso del motor", "${(e.carga * 100).roundToInt()} %")
            } else Texto("Sin salida de audio", 15.sp, C.lila)
            Spacer(Modifier.weight(1f))
            Texto("AuroraLab ${e.version}. Software libre (GPL-3.0) de Kadmiel, hecho en Chile. kadmiel.cl/AuroraLab", 13.sp, C.lila, lineas = 3)
        }
    }
}

@Composable
private fun Abrir(e: Estudio) = Placa(listOf(Color(0xFF211C58), Color(0xFF0B0920))) {
    Cabecera(e, "Abrir", "Tus canciones", if (e.canciones.isEmpty()) "Aún no guardas canciones" else "${e.canciones.size} guardadas") { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.vista = Vista.MENU } }
    if (e.canciones.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { Texto("Guarda tu proyecto desde el menú y aparecerá aquí.", 17.sp, C.lila) }
    else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(e.canciones, key = { it }) { n ->
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).tocable("Abrir $n") { e.abrirCancion(n) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Texto(n, 17.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Box(Modifier.size(50.dp, 60.dp).tocable("Borrar $n") { e.borrarCancion(n) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", C.lila, Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun Dato(n: String, v: String) = Row(Modifier.fillMaxWidth()) { Texto(n, 14.sp, C.lila, modifier = Modifier.weight(1f)); Texto(v, 15.sp, C.calipso, FontWeight.SemiBold) }
