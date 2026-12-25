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
    LaunchedEffect(e.mensajeN) { if (e.mensajeN > 0) { aviso = true; delay(2200); aviso = false } }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            Riel(e)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (e.vista) {
                    Vista.ACIDA -> Acida(e) { tiempo }
                    Vista.PRESETS -> Presets(e)
                    Vista.MIDI -> Controlador(e)
                    Vista.MENU -> Menu(e)
                }
            }
            Transporte(e)
        }
        if (aviso) Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).shadow(8.dp, RoundedCornerShape(22.dp)).background(C.claro, RoundedCornerShape(22.dp)).padding(20.dp, 9.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Texto(e.mensaje, 15.sp, Color(0xFF1D1940), FontWeight.SemiBold)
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
private fun Riel(e: Estudio) = Column(Modifier.width(64.dp).fillMaxHeight().background(C.riel).padding(5.dp), Arrangement.spacedBy(5.dp)) {
    val forma = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().height(56.dp).clip(forma).background(if (e.vista == Vista.MENU) C.activo else Color.Transparent).tocable("Menú") { e.vista = Vista.MENU }, Arrangement.Center, Alignment.CenterHorizontally) {
        Logo(Modifier.size(28.dp)); Texto("Menú", 12.sp, C.claro, FontWeight.SemiBold)
    }
    @Composable fun Ficha(t: String, v: Vista, fondo: List<Color>, luz: Color, nivel: () -> Float) {
        val on = e.vista == v
        Column(Modifier.fillMaxWidth().height(56.dp).clip(forma).background(Brush.verticalGradient(if (on) listOf(C.activo, Color(0xFF241F52)) else fondo)).then(if (on) Modifier.border(2.dp, C.calipso, forma) else Modifier).tocable(t) { e.vista = v }.padding(7.dp, 0.dp), Arrangement.Center) {
            Texto(t, 13.sp, if (on) C.claro else C.lila, FontWeight.SemiBold, Ancho.ANGOSTA)
            Spacer(Modifier.height(5.dp))
            Canvas(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x73000000))) { drawRect(luz, size = Size(size.width * nivel().coerceIn(.04f, 1f), size.height)) }
        }
    }
    Ficha("Ácida", Vista.ACIDA, listOf(Color(0xFF123C46), Color(0xFF0A1424)), C.acida) { e.nivel }
    Ficha("Presets", Vista.PRESETS, listOf(Color(0xFF2A2466), Color(0xFF0F0C28)), C.indigo) { 0f }
    Ficha("MIDI", Vista.MIDI, listOf(Color(0xFF33206E), Color(0xFF100A2A)), C.fucsia) { if (e.controladores.isEmpty()) 0f else 1f }
}

@Composable
private fun Transporte(e: Estudio) = Column(Modifier.width(74.dp).fillMaxHeight().background(C.riel).padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
    val f = RoundedCornerShape(12.dp); val ancho = Modifier.fillMaxWidth()
    Box(ancho.height(76.dp).clip(f).background(if (e.sonando) C.claro else C.acida).tocable(if (e.sonando) "Detener" else "Reproducir") { e.tocar() }, Alignment.Center) {
        Icono(if (e.sonando) "M6 6h12v12H6z" else "M7 4.5v15l12.5-7.5z", C.fondo, Modifier.size(34.dp), relleno = true)
    }
    Box(ancho.height(58.dp).clip(f).background(if (e.grabando) C.rojo else C.tecla).tocable(if (e.grabando) "Dejar de grabar" else "Grabar lo que tocas") { e.grabando = !e.grabando; if (e.grabando && !e.sonando) e.decir("Reproduce y toca para grabar") }, Alignment.Center) {
        Box(Modifier.size(20.dp).background(if (e.grabando) Color.White else C.rojo, RoundedCornerShape(10.dp)))
    }
    Column(ancho.clip(RoundedCornerShape(10.dp)).background(C.fondo).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val compas by remember(e) { derivedStateOf { val p = if (e.posicion < 0) 0.0 else e.posicion % e.patron.pasos; "${(p / 16).toInt() + 1}.${(p / 4).toInt() % 4 + 1}" } }
        Texto(compas, 20.sp, peso = FontWeight.SemiBold); Texto("Compás", 11.sp, C.apagado)
    }
    Spacer(Modifier.weight(1f))
    Column(ancho.clip(f).background(C.tecla), horizontalAlignment = Alignment.CenterHorizontally) {
        Repetidor("+", "Subir tempo") { e.ponerTempo(e.tempo + 1) }
        Column(ancho.height(52.dp).background(if (e.metronomo) C.calipso else C.fondo).tocable("${e.tempo} BPM. Metrónomo ${if (e.metronomo) "encendido" else "apagado"}") { e.cambiarMetronomo() }, Arrangement.Center, Alignment.CenterHorizontally) {
            val c = if (e.metronomo) C.fondo else C.calipso
            Texto("${e.tempo}", 21.sp, c, FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { Icono("M5 21h14L15 3H9zM12 16l7-10", c, Modifier.size(13.dp), 2.4f); Texto(" BPM", 11.sp, c) }
        }
        Repetidor("−", "Bajar tempo") { e.ponerTempo(e.tempo - 1) }
    }
}

@Composable
private fun Repetidor(t: String, etiqueta: String, accion: () -> Unit) {
    val hacer by rememberUpdatedState(accion); val ambito = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(42.dp).semantics { contentDescription = etiqueta }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume(); hacer()
            val tarea = ambito.launch { delay(380); while (true) { hacer(); delay(65) } }
            do { val v = awaitPointerEvent() } while (v.changes.any { it.pressed })
            tarea.cancel()
        }
    }, Alignment.Center) { Texto(t, 24.sp) }
}

@Composable
private fun Placa(colores: List<Color>, contenido: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Brush.linearGradient(colores))) {
    Canvas(Modifier.fillMaxSize()) {
        val u = 1.dp.toPx()
        for (x in listOf(5 * u, size.width - 12 * u)) for (y in listOf(24 * u, size.height - 40 * u)) drawRoundRect(C.fondo, Offset(x, y), Size(7 * u, 16 * u), androidx.compose.ui.geometry.CornerRadius(3.5f * u))
    }
    Column(Modifier.fillMaxSize().padding(17.dp, 6.dp), Arrangement.spacedBy(6.dp), content = contenido)
}

@Composable
private fun Acida(e: Estudio, tiempo: () -> Float) = Placa(listOf(Color(0xFF123C46), Color(0xFF0A1424))) {
    if (e.editando) Editor(e) else {
        Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Titulo("Ácida", "Bajo ácido", Modifier.width(112.dp))
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo), verticalAlignment = Alignment.CenterVertically) {
                Flecha("M15 5l-7 7 7 7", "Preset anterior") { e.presetVecino(-1) }
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    var x = 0f
                    detectHorizontalDragGestures({ x = 0f }, { if (x < -40.dp.toPx()) e.presetVecino(1) else if (x > 40.dp.toPx()) e.presetVecino(-1) }) { c, d -> c.consume(); x += d }
                }.tocable("Presets, ${e.nombrePreset}") { e.vista = Vista.PRESETS }, Alignment.Center) {
                    Texto(if (e.asignando) e.esperando?.let { "Mueve el control para ${it.nombre}" } ?: "Toca la perilla que quieres asignar" else e.pantalla ?: e.nombrePreset, 18.sp, if (e.asignando) C.fucsia else C.calipso, FontWeight.SemiBold, Ancho.ANGOSTA)
                }
                Flecha("M9 5l7 7-7 7", "Preset siguiente") { e.presetVecino(1) }
            }
            if (e.asignando) Boton("Listo", Modifier.width(76.dp).fillMaxHeight(), true, C.fucsia, 15.sp) { e.modoAsignar() }
            else Boton("Deshacer", Modifier.width(84.dp).fillMaxHeight(), tenue = !e.hayDeshacer) { e.deshacer() }
        }
        Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(6.dp)) {
            Aurora(e, tiempo, Modifier.weight(1f).fillMaxHeight())
            Seccion("Oscilador", Modifier.width(78.dp).fillMaxHeight()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val o = ONDAS[e.ondaActual]
                    Box(Modifier.size(54.dp, 38.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Onda ${o.first}, cambiar") { e.onda() }, Alignment.Center) {
                        Canvas(Modifier.size(32.dp, 20.dp)) { scale(size.width / 32, size.height / 20, Offset.Zero) { drawPath(trazo(o.second), C.acida, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
                    }
                    Texto(o.first, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
                    Perilla(e, P.AFINAR, 44.dp)
                }
            }
            Seccion("Filtro", Modifier.width(244.dp).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Perilla(e, P.CORTE, 98.dp, 108.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, P.RESO, ancho = 66.dp); Perilla(e, P.ENV, ancho = 66.dp) }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, P.CAIDA); Perilla(e, P.ACENTO) }
                }
            }
            Seccion("Vaivén", Modifier.width(66.dp).fillMaxHeight()) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, P.RITMO); Perilla(e, P.FONDO) } }
            Seccion("Salida", Modifier.width(130.dp).fillMaxHeight()) {
                Row {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, P.SAT, ancho = 64.dp); Perilla(e, P.DESLIZAR, ancho = 64.dp) }
                    Column(Modifier.height(124.dp), Arrangement.Center) { Perilla(e, P.VOLUMEN, 54.dp, 62.dp, C.calipso) }
                }
            }
        }
        FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp))
        Teclado(e, Modifier.fillMaxWidth().weight(1f))
    }
}

val ONDAS = listOf("Sierra" to "M2 17L15 3v14L28 3v14", "Cuadrada" to "M2 17V3h9v14h9V3h9", "Triángulo" to "M2 17L9 3l9 14 9-14", "Seno" to "M2 10c4-11 9-11 14 0s10 11 14 0")

@Composable
private fun Flecha(d: String, etiqueta: String, accion: () -> Unit) = Box(Modifier.size(46.dp, 44.dp).tocable(etiqueta, accion = accion), Alignment.Center) { Icono(d, C.calipso, Modifier.size(18.dp), 2.6f) }

@Composable
fun Casilla(t: String, elegida: Boolean, llena: Boolean, etiqueta: String, modifier: Modifier, accion: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(if (elegida) C.acida else C.tecla).tocable(etiqueta, accion = accion), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Texto(t, 17.sp, if (elegida) C.fondo else C.lila, FontWeight.SemiBold)
        Box(Modifier.size(18.dp, 3.dp).background(if (llena) (if (elegida) C.fondo else C.acida) else Color(0x1FFFFFFF), RoundedCornerShape(2.dp)))
    }

@Composable
private fun FilaPatrones(e: Estudio, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(5.dp)) {
    val alto = Modifier.fillMaxHeight(); val banco = e.actual[0]
    fun lleno(k: String) = e.patrones[k]?.notas?.isNotEmpty() == true
    Box(alto.width(54.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Banco $banco, elegir otro") { e.eligiendoPatron = !e.eligiendoPatron }, Alignment.Center) { Texto("$banco", 21.sp, peso = FontWeight.Bold) }
    if (e.eligiendoPatron) for (b in 'A'..'H') Casilla("$b", b == banco, (1..8).any { lleno("$b$it") }, "Banco $b", alto.weight(1f)) { e.elegirPatron("$b${e.actual[1]}"); e.eligiendoPatron = false }
    else for (i in 1..8) Casilla("$i", "$banco$i" == e.actual, lleno("$banco$i"), "Patrón $banco$i", alto.weight(1f)) { e.elegirPatron("$banco$i") }
    Boton("Oct−", alto.width(48.dp), etiqueta = "Bajar octava") { e.octava = (e.octava - 12).coerceAtLeast(12); e.baseEditor = e.octava }
    Boton("Oct+", alto.width(48.dp), etiqueta = "Subir octava") { e.octava = (e.octava + 12).coerceAtMost(84); e.baseEditor = e.octava }
    Boton("Editar", alto.width(82.dp), true, C.acida, 15.sp) { e.editando = true; e.eligiendoPatron = false }
}

@Composable
private fun Presets(e: Estudio) = Placa(listOf(Color(0xFF2A2466), Color(0xFF0F0C28))) {
    var nombre by remember(e.nombrePreset) { mutableStateOf(if (Fabrica.presets.any { it.nombre == e.nombrePreset }) "" else e.nombrePreset) }
    val foco = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Titulo("Presets", "De Ácida", Modifier.width(124.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (nombre.isEmpty()) Texto("Nombre para guardar este sonido", 15.sp, C.apagado)
            BasicTextField(nombre, { nombre = it.take(24) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nombre del preset" }, singleLine = true, textStyle = TextStyle(C.claro, 17.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Boton("Guardar", Modifier.width(88.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); e.guardarPreset(nombre) }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(e.todos, key = { it.nombre }) { p ->
            val on = p.nombre == e.nombrePreset; val propio = p in e.propios
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(if (on) C.acida else C.tecla).tocable("Preset ${p.nombre}") { e.cargar(p) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Texto(p.nombre, 17.sp, if (on) C.fondo else C.claro, FontWeight.SemiBold); Texto(if (propio) "Tuyo" else "De fábrica", 12.sp, if (on) C.fondo else C.lila) }
                if (propio) Box(Modifier.size(48.dp, 60.dp).tocable("Borrar ${p.nombre}") { e.borrarPreset(p) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", if (on) C.fondo else C.lila, Modifier.size(20.dp)) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        Boton("Importar archivo", m, tam = 15.sp) { e.importarPreset() }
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
            Texto(if (e.teclas.isEmpty()) "Toca una tecla para probar" else "Suena " + e.teclas.sorted().joinToString(", ") { nombreNota(it) }, 16.sp, if (e.teclas.isEmpty()) C.lila else C.calipso, FontWeight.SemiBold)
        }
        Cuadro("Perillas asignadas", Modifier.weight(1.2f)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp)) {
                if (e.controles.isEmpty()) Texto("Puedes manejar las perillas de Ácida con las de tu controlador.", 15.sp, C.lila, lineas = 4)
                e.controles.toList().sortedBy { it.first }.forEach { (cc, p) ->
                    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texto(p.nombre, 16.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Texto("Control $cc", 14.sp, C.lila)
                        Box(Modifier.size(50.dp, 44.dp).tocable("Soltar ${p.nombre}") { e.soltar(cc) }, Alignment.Center) { Icono("M6 6l12 12M18 6L6 18", C.lila, Modifier.size(18.dp), 2.4f) }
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
private fun Menu(e: Estudio) = Placa(listOf(Color(0xFF211C58), Color(0xFF0B0920))) {
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Logo(Modifier.size(38.dp)); Titulo("AuroraLab", "Versión ${e.version}. Todo se guarda solo.", Modifier.weight(1f))
        Boton("Cerrar", Modifier.width(84.dp).fillMaxHeight(), true, C.acida, 15.sp) { e.vista = Vista.ACIDA }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(10.dp)) {
        Cuadro("Ritmo", Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                PerillaLibre("Shuffle ${(e.shuffle * 100).roundToInt()}", e.shuffle, 78.dp, 104.dp, C.violeta, 0f) { e.ponerShuffle(it) }
                PerillaLibre("Metrónomo ${(e.volMetro * 100).roundToInt()}", e.volMetro, 78.dp, 104.dp, C.acida, .5f) { e.ponerVolMetro(it) }
            }
            Segmentos(listOf("Corcheas", "Semicorcheas"), if (e.shuffle16) 1 else 0) { e.ponerShuffle(e.shuffle, it == 1) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).semantics { contentDescription = "Marcar el tempo" }.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); e.marcarTempo(d.uptimeMillis) } }, Alignment.Center) { Texto("Marca el tempo aquí: ${e.tempo} BPM", 15.sp, peso = FontWeight.SemiBold) }
        }
        Cuadro("Audio", Modifier.weight(1f)) {
            Segmentos(listOf("Automático", "AAudio", "OpenSL ES"), e.api) { e.elegirApi(it) }
            val a = e.audio.split("|")
            if (a.size == 5) {
                Dato("En uso", a[0]); Dato(if (a[2] == "1") "Latencia medida" else "Latencia estimada", "${a[1].toDoubleOrNull()?.roundToInt() ?: 0} ms"); Dato("Frecuencia", "${a[3]} Hz")
                if (a[4] != "-1") Dato("Cortes", a[4]); Dato("Uso del motor", "${(e.carga * 100).roundToInt()} %")
            } else Texto("Sin salida de audio", 15.sp, C.lila)
            Spacer(Modifier.weight(1f))
            Texto("Al grabar, las notas se corrigen según esta latencia.", 13.sp, C.lila, lineas = 2)
        }
        Cuadro("Acerca de", Modifier.weight(.9f)) {
            Texto("Estudio de música libre, con motor propio y hecho en Chile.", 15.sp, C.claro, lineas = 4)
            Texto("Copyright 2026 Kadmiel Software. Licencia GPL-3.0.", 13.sp, C.lila, lineas = 3)
            Texto("Usa Oboe (Apache 2.0), Compose (Apache 2.0) y la tipografía Saira (OFL).", 13.sp, C.lila, lineas = 4)
            Spacer(Modifier.weight(1f)); Texto("github.com/gbrss/AuroraLab", 14.sp, C.calipso, ancho = Ancho.ANGOSTA)
        }
    }
}

@Composable
private fun Dato(n: String, v: String) = Row(Modifier.fillMaxWidth()) { Texto(n, 14.sp, C.lila, modifier = Modifier.weight(1f)); Texto(v, 15.sp, C.calipso, FontWeight.SemiBold) }
