package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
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
        Foto(e)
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
                        Tipo.PULSO -> if (e.muestras.editando) EditorDeGrabaciones(e) else Pulso(e)
                        Tipo.PRISMA -> Prisma(e) { tiempo }
                        Tipo.VELO -> Velo(e)
                        Tipo.COBRE -> Cobre(e)
                        Tipo.GIRO -> Giro(e)
                        Tipo.FIBRA -> Fibra(e) { tiempo }
                        Tipo.MAREA -> Marea(e)
                        Tipo.PIXEL -> Pixel(e)
                        Tipo.CINTA -> Cinta(e)
                        Tipo.VERBO -> Verbo(e)
                        Tipo.TRAMA -> Trama(e)
                    }
                    Vista.GRABACIONES -> Grabaciones(e)
                    Vista.PRESETS -> Presets(e)
                    Vista.AGREGAR -> Agregar(e)
                    Vista.EFECTOS -> Efectos(e)
                    Vista.EXPORTAR -> Exportar(e)
                    Vista.MEZCLA -> MesaDeMezcla(e)
                    Vista.MASTER -> Master(e) { tiempo }
                    Vista.CANCION -> Cancion(e)
                    Vista.MIDI -> Controlador(e)
                    Vista.MENU -> Menu(e)
                    Vista.ABRIR -> Abrir(e)
                    Vista.ACTUALIZAR -> Actualizar(e)
                    Vista.SKINS -> if (e.skins.editando) EditorDeSkin(e) else ElegirSkin(e)
                }
            }
            Transporte(e)
        }
        e.avance?.let { v ->
            Column(Modifier.align(Alignment.Center).width(360.dp).shadow(16.dp, RoundedCornerShape(18.dp)).background(C.tecla, RoundedCornerShape(18.dp)).padding(22.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                Texto(tr("Creando el audio: {0} %", (v * 100).roundToInt()), 18.sp, C.claro, FontWeight.SemiBold)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.fondo)) { Box(Modifier.fillMaxHeight().fillMaxWidth(v).background(Brush.horizontalGradient(listOf(C.acida, C.violeta)))) }
                Boton("Cancelar", Modifier.width(140.dp).height(46.dp), tam = 15.sp) { e.cancelarExportacion() }
            }
        }
        if (e.avisoDeGestos) Column(Modifier.align(Alignment.Center).width(540.dp).shadow(16.dp, RoundedCornerShape(18.dp)).background(C.tecla, RoundedCornerShape(18.dp)).pointerInput(Unit) {}.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Texto("Tu teléfono cortó el toque", 20.sp, C.claro, FontWeight.Bold, Ancho.ANCHA)
            Texto("Uno de sus gestos usa tres dedos: suele ser el de dividir la pantalla o el de capturarla. Apágalo en Ajustes, en Gestos, para tocar con todos los dedos.", 16.sp, C.lila, lineas = 4)
            Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp)) {
                Boton("Abrir los ajustes", Modifier.weight(1.2f).fillMaxHeight(), true, C.acida, 15.sp) { e.cerrarAvisoDeGestos(ajustes = true) }
                Boton("Ahora no", Modifier.weight(1f).fillMaxHeight(), tam = 15.sp) { e.cerrarAvisoDeGestos() }
                Boton("No avisar más", Modifier.weight(1f).fillMaxHeight(), tam = 15.sp) { e.cerrarAvisoDeGestos(nuncaMas = true) }
            }
        }
        e.cuadrito?.let { Cuadritos(e, it) }
        e.guia?.let { Guia(e, it) }
        if (aviso) Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).shadow(8.dp, RoundedCornerShape(22.dp)).background(C.claro, RoundedCornerShape(22.dp)).padding(20.dp, 9.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Texto(e.mensaje, 15.sp, C.tecla, FontWeight.SemiBold, lineas = 3)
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
    listOf(Triple(5f, 18f to 25f, C.acida), Triple(11f, 10f to 28f, T(0xFF4FB4DE)), Triple(17f, 5f to 26f, C.indigo), Triple(23f, 13f to 28f, T(0xFF9A6BF7)), Triple(29f, 20f to 25f, C.violeta))
        .forEach { (x, y, c) -> drawLine(c, Offset(x * k, y.first * k), Offset(x * k, y.second * k), 3.8f * k, StrokeCap.Round) }
}

/** Mientras se asignan controles, los botones de transporte se tiñen igual que las perillas. */
private fun Estudio.boton(k: Int): Color? = if (!asignando) null else if (esperando == TRANSPORTE * PARAMS + k) C.rojo else C.fucsia

@Composable
private fun Transporte(e: Estudio) = Column(Modifier.width(74.dp).fillMaxHeight().background(C.riel.sobreFoto(.6f)).padding(6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
    val f = RoundedCornerShape(12.dp); val ancho = Modifier.fillMaxWidth()
    // Con el teléfono girado al otro lado, la cámara cae aquí, entre los modos y el compás.
    val ojo = ojo(e, false)?.takeIf { it.y.value in 176f..236f }; val junto = ojo != null
    Box(ancho.height(if (junto) 54.dp else 66.dp).clip(f).background(e.boton(0) ?: if (e.sonando) C.claro else C.acida).tocable(if (e.sonando) "Detener" else "Reproducir") { if (e.asignando) e.esperar(TRANSPORTE, 0) else e.tocar() }, Alignment.Center) {
        Icono(if (e.sonando) "M6 6h12v12H6z" else "M7 4.5v15l12.5-7.5z", C.fondo, Modifier.size(34.dp), relleno = true)
    }
    Box(ancho.height(if (junto) 40.dp else 46.dp).clip(f).background(e.boton(2) ?: if (e.grabando) C.rojo else C.tecla).tocable(if (e.grabando) "Dejar de grabar" else "Grabar lo que tocas") { if (e.asignando) e.esperar(TRANSPORTE, 2) else e.grabar() }, Alignment.Center) {
        Box(Modifier.size(20.dp).background(if (e.grabando) Color.White else if (e.p.cancion) C.apagado else C.rojo, RoundedCornerShape(10.dp)))
    }
    Column(ancho.clip(f)) {
        Boton("Patrón", ancho.height(if (junto) 33.dp else 38.dp), !e.p.cancion, etiqueta = "Sonar el patrón", forma = RoundedCornerShape(0.dp)) { e.modoCancion(false) }
        Boton("Canción", ancho.height(if (junto) 33.dp else 38.dp), e.p.cancion, etiqueta = "Sonar la canción", forma = RoundedCornerShape(0.dp)) { e.modoCancion(true) }
    }
    // Lo de arriba ocupa 181 unidades: el diseño llega hasta pasada la cámara.
    if (ojo != null) Diafragma(e, ojo.copy(x = ojo.x - 6.dp), 181f, ancho.height((ojo.y.value + ojo.radio.value + 5 - 181).coerceIn(34f, 52f).dp))
    Column(ancho.clip(RoundedCornerShape(10.dp)).background(C.fondo).tocable(tr("Compás de {0}, cambiar", "${e.p.pulsos}/4")) { e.cuadrito = Cuadrito.COMPAS }.padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val compas by remember(e) { derivedStateOf { val p = if (e.posicion < 0) (if (e.p.cancion) e.partir * e.p.porCompas.toDouble() else 0.0) else if (e.p.cancion) e.posicion else e.posicion % e.patron.pasos; "${(p / e.p.porCompas).toInt() + 1}.${(p / 4).toInt() % e.p.pulsos + 1}" } }
        Texto(compas, 19.sp, peso = FontWeight.SemiBold); Texto("${e.p.pulsos}/4", 12.sp, C.lila, FontWeight.SemiBold)
    }
    Spacer(Modifier.weight(1f))
    Column(ancho.clip(f).background(C.tecla), horizontalAlignment = Alignment.CenterHorizontally) {
        Repetidor("+", "Subir tempo") { e.ponerTempo(e.p.tempo + 1) }
        Column(ancho.height(48.dp).background(if (e.metronomo) C.calipso else C.fondo).tocable(tr(if (e.metronomo) "{0} BPM. Metrónomo encendido" else "{0} BPM. Metrónomo apagado", e.p.tempo)) { e.cambiarMetronomo() }, Arrangement.Center, Alignment.CenterHorizontally) {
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
    Box(Modifier.fillMaxWidth().height(38.dp).semantics { contentDescription = tr(etiqueta) }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume(); hacer()
            val tarea = ambito.launch { delay(380); while (true) { hacer(); delay(65) } }
            do { val v = awaitPointerEvent() } while (v.changes.any { it.pressed })
            tarea.cancel()
        }
    }, Alignment.Center) { Texto(t, 24.sp) }
}

@Composable
fun Placa(colores: List<Color>, contenido: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Brush.linearGradient(colores.map { it.sobreFoto(.34f) }))) {
    Canvas(Modifier.fillMaxSize()) {
        val u = 1.dp.toPx()
        for (x in listOf(5 * u, size.width - 12 * u)) for (y in listOf(24 * u, size.height - 40 * u)) drawRoundRect(C.fondo, Offset(x, y), Size(7 * u, 16 * u), androidx.compose.ui.geometry.CornerRadius(3.5f * u))
    }
    Column(Modifier.fillMaxSize().padding(17.dp, 6.dp), Arrangement.spacedBy(6.dp), content = contenido)
}

/** Título, pantalla de presets y silencio. Lo comparten todas las máquinas. */
@Composable
internal fun Encabezado(e: Estudio) = Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val q = e.pista
    // Dos toques en el título le cambian el nombre. Con un lector de pantalla basta con activarlo.
    val nombrar = tr("Cambiar el nombre")
    Titulo(q.nombre, if (q.nombre == q.tipo.nombre) q.tipo.bajada else q.tipo.nombre, Modifier.width(128.dp).semantics { contentDescription = tr("Nombre de la máquina") + ": " + tr(q.nombre); onClick(nombrar) { e.cuadrito = Cuadrito.NOMBRE; true } }
        .pointerInput(Unit) {
            // Se mira la hora de cada toque y no un reloj propio: en un teléfono ocupado, los dos toques pueden llegar juntos y tarde.
            var antes = -1000L
            awaitEachGesture {
                val d = awaitFirstDown(); val u = waitForUpOrCancellation()
                if (u == null) antes = -1000L else if (d.uptimeMillis - antes <= 400) { antes = -1000L; if (!e.asignando) e.cuadrito = Cuadrito.NOMBRE } else antes = u.uptimeMillis
            }
        })
    Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo), verticalAlignment = Alignment.CenterVertically) {
        if (e.asignando) Box(Modifier.weight(1f), Alignment.Center) { AvisoAsignar(e) } else {
            Flecha("M15 5l-7 7 7 7", "Preset anterior") { e.presetVecino(-1) }
            Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                var x = 0f
                detectHorizontalDragGestures({ x = 0f }, { if (x < -40.dp.toPx()) e.presetVecino(1) else if (x > 40.dp.toPx()) e.presetVecino(-1) }) { c, d -> c.consume(); x += d }
            }.tocable(tr("Presets, {0}", q.preset)) { e.vista = Vista.PRESETS }, Alignment.Center) { Texto(e.pantalla ?: q.preset, 18.sp, C.calipso, FontWeight.SemiBold, Ancho.ANGOSTA) }
            Flecha("M9 5l7 7-7 7", "Preset siguiente") { e.presetVecino(1) }
        }
    }
    if (e.asignando) Boton("Listo", Modifier.width(76.dp).fillMaxHeight(), true, C.fucsia, 15.sp) { e.modoAsignar() } else {
        if (q.tipo == Tipo.PULSO) BotonDeGolpes(e)
        BotonM(e, q, Modifier.width(44.dp).fillMaxHeight()); BotonS(e, q, Modifier.width(44.dp).fillMaxHeight())
        Deshacer(e)
    }
}

@Composable
internal fun Deshacer(e: Estudio) = Row(Modifier.height(44.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla)) {
    Box(Modifier.size(42.dp, 44.dp).tocable("Deshacer") { e.deshacer() }, Alignment.Center) { Icono("M9 6L4 11l5 5M4 11h10a5 5 0 0 1 0 10h-3", if (e.hayDeshacer) C.claro else C.apagado, Modifier.size(21.dp)) }
    Box(Modifier.size(42.dp, 44.dp).tocable("Rehacer") { e.rehacer() }, Alignment.Center) { Icono("M15 6l5 5-5 5M20 11H10a5 5 0 0 0 0 10h3", if (e.hayRehacer) C.claro else C.apagado, Modifier.size(21.dp)) }
}

@Composable
private fun AvisoAsignar(e: Estudio) = Texto(e.esperando?.let { tr("Mueve el control para {0}", e.nombreDestino(it)) } ?: "Toca lo que quieres manejar", 17.sp, C.fucsia, FontWeight.SemiBold, Ancho.ANGOSTA)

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
    Box(Modifier.size(54.dp, 38.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable(tr("Onda {0}, cambiar", tr(o.first))) { e.cambiarOnda(p) }, Alignment.Center) {
        Canvas(Modifier.size(32.dp, 20.dp)) { scale(size.width / 32, size.height / 20, Offset.Zero) { drawPath(trazo(o.second), color, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    }
    Texto(o.first, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
}

@Composable
private fun Pulso(e: Estudio) = Placa(Tipo.PULSO.placa) {
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(5.dp)) {
        e.pista.golpes.forEachIndexed { g, n ->
            // Los que suenan con una grabación llevan el nombre encendido.
            val grabado = e.pista.grabaciones != null && e.muestras.todas.any { it.desde == g }
            Seccion(n, Modifier.weight(1f).fillMaxHeight(), if (grabado) C.claro else C.lila, { e.muestras.editar(true, g) }) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (f in 0..1) Row { for (c in 0..1) Perilla(e, e.p.sel, Tipo.PULSO.params[g * 4 + f * 2 + c], 40.dp, 43.dp, Tipo.PULSO.color, grupo = n) }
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
    @Composable fun K(p: Int, ancho: androidx.compose.ui.unit.Dp = 58.dp) = Perilla(e, i, a[p], ancho = ancho, color = Tipo.PRISMA.color)
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(5.dp)) {
        Seccion("Osciladores", Modifier.width(126.dp).fillMaxHeight()) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Onda(e, Pr.ONDA1, Tipo.PRISMA.color); Onda(e, Pr.ONDA2, C.fucsia) }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Pr.DESAFINAR); K(Pr.MEZCLA) }
            }
        }
        Seccion("Filtro", Modifier.width(176.dp).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Perilla(e, i, a[Pr.CORTE], 90.dp, 98.dp, Tipo.PRISMA.color)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Pr.RESO, 68.dp); K(Pr.ENV, 68.dp) }
            }
        }
        Seccion("Forma", Modifier.width(192.dp).fillMaxHeight()) {
            Row {
                for (k in listOf(Pr.ATAQUE, Pr.CAIDA, Pr.SOSTEN, Pr.SOLTAR)) Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) { Deslizador(e, i, a[k], 104.dp, Tipo.PRISMA.color); Texto(a[k].nombre, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA) }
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
        Box(Modifier.size(18.dp, 3.dp).background(if (llena) (if (elegida) C.fondo else color) else T(0x1FFFFFFF), RoundedCornerShape(2.dp)))
    }

@Composable
internal fun FilaPatrones(e: Estudio, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(5.dp)) {
    val alto = Modifier.fillMaxHeight(); val q = e.pista; val banco = q.actual[0]; val color = q.tipo.color
    Box(alto.width(54.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable(tr("Banco {0}, elegir otro", banco)) { e.eligiendoPatron = !e.eligiendoPatron; e.eligiendoRepeticion = false }, Alignment.Center) { Texto("$banco", 21.sp, peso = FontWeight.Bold) }
    if (e.eligiendoPatron) for (b in 'A'..'H') Casilla("$b", b == banco, (1..8).any { q.lleno("$b$it") }, tr("Banco {0}", b), alto.weight(1f), color) { e.elegirPatron("$b${q.actual[1]}"); e.eligiendoPatron = false }
    else if (e.eligiendoRepeticion && q.tipo == Tipo.PULSO) for (i in 0..Estudio.REPETICIONES.size) Casilla(if (i == 0) "No" else Estudio.REPETICIONES[i - 1].first, i == e.repeticion, false, if (i == 0) "No repetir los golpes" else tr("Repetir cada {0}", Estudio.REPETICIONES[i - 1].first), alto.weight(1f), C.ambar) { e.ponerRepeticion(i) }
    else for (i in 1..8) Casilla("$i", "$banco$i" == q.actual, q.lleno("$banco$i"), tr("Patrón {0}", "$banco$i"), alto.weight(1f), color) { e.elegirPatron("$banco$i") }
    if (q.tipo != Tipo.PULSO) {
        if (!q.esBateria) { val con = e.p.escala > 0
            Column(alto.width(56.dp).clip(RoundedCornerShape(8.dp)).background(if (con || e.conAcordes) color else C.tecla).tocable(tr("Escala del teclado: {0}, cambiar", tr(e.nombreEscala.ifEmpty { "Todas las notas" }))) { e.cuadrito = Cuadrito.ESCALA }, Arrangement.Center, Alignment.CenterHorizontally) {
                if (con) Texto(nombreNota(e.p.raiz + 60).dropLast(1), 16.sp, C.fondo, FontWeight.Bold)
                Texto("Escala", if (con) 11.sp else 13.sp, if (con || e.conAcordes) C.fondo else C.claro, FontWeight.SemiBold); if (!con) Texto("y acordes", 11.sp, if (e.conAcordes) C.fondo else C.lila)
            }
        }
        if (!q.esBateria) Boton("Estilos", alto.width(56.dp), tam = 13.sp, etiqueta = "Bajos y acordes listos por estilo") { e.abrirEstilos() }
        Boton("Oct−", alto.width(44.dp), etiqueta = "Bajar octava") { e.octava(-1) }
        Boton("Oct+", alto.width(44.dp), etiqueta = "Subir octava") { e.octava(1) }
    }
    if (q.tipo == Tipo.PULSO) Boton(Estudio.REPETICIONES.getOrNull(e.repeticion - 1)?.first ?: "Redoble", alto.width(66.dp), e.repeticion > 0 || e.eligiendoRepeticion, C.ambar, 14.sp, etiqueta = "Repetir un golpe mientras lo mantienes") { e.eligiendoRepeticion = !e.eligiendoRepeticion; e.eligiendoPatron = false }
    if (q.tipo == Tipo.PULSO) Boton("Estilos", alto.width(74.dp), tam = 14.sp, etiqueta = "Ritmos listos por estilo") { e.abrirEstilos() }
    Boton("Editar", alto.width(82.dp), true, C.acida, 15.sp) { e.editar(true) }
}

@Composable
private fun Agregar(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    Cabecera(e, "Rack", "Tus máquinas", tr("Van {0} de {1}. Los cambios son para {2}", e.p.pistas.size, PISTAS, tr(e.pista.nombre)))
    val foco = LocalFocusManager.current
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { e.cerrarNombre() } }
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
        val m = Modifier.fillMaxHeight()
        Row(m.weight(1f).clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            Icono("M4 20l4-1L19 8l-3-3L5 16z", e.pista.tipo.color, Modifier.size(18.dp))
            // Los nombres de fábrica se muestran en el idioma de la app; al escribir, queda lo que se escribe.
            BasicTextField(if (e.pista.nombre == e.pista.tipo.nombre) tr(e.pista.nombre) else e.pista.nombre, e::renombrar, Modifier.fillMaxWidth().escribe(e).onFocusChanged { if (!it.isFocused) e.cerrarNombre() }.semantics { contentDescription = tr("Nombre de la máquina") }, singleLine = true, textStyle = TextStyle(C.claro, 17.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions { foco.clearFocus() })
        }
        Boton("Reemplazar", m.width(88.dp), e.reemplazando, C.ambar) { foco.clearFocus(); e.reemplazando = !e.reemplazando }
        Boton("Duplicar", m.width(76.dp), etiqueta = "Duplicar la máquina") { foco.clearFocus(); e.duplicarPista() }
        Boton("Subir", m.width(58.dp)) { foco.clearFocus(); e.moverPista(-1) }; Boton("Bajar", m.width(58.dp)) { foco.clearFocus(); e.moverPista(1) }; Boton("Quitar", m.width(62.dp)) { foco.clearFocus(); e.quitarPista() }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), rejilla(e, "rack"), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(e.p.pistas, key = { it.id }) { q ->
            val on = q.id == e.p.sel
            Row(Modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).background(Brush.horizontalGradient(q.tipo.placa)).then(if (on) Modifier.border(2.dp, C.calipso, RoundedCornerShape(10.dp)) else Modifier).tocable(tr("Elegir {0}", tr(q.nombre))) { foco.clearFocus(); e.elegirPista(q.id); e.vista = Vista.AGREGAR }.padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icono(q.tipo.dibujo, q.tipo.color, Modifier.size(20.dp), 2.4f); Texto(q.nombre, 16.sp, C.claro, FontWeight.SemiBold)
            }
        }
    }
    if (e.reemplazando) Texto(tr("Elige cuál va en el lugar de {0}. Quedan sus patrones, su canción y su mezcla", tr(e.pista.nombre)), 15.sp, C.ambar, FontWeight.Bold) else Texto("Agregar otra", 15.sp, C.claro, FontWeight.Bold)
    // En tres filas, para que se vean todas de una vez.
    Tipo.entries.chunked((Tipo.entries.size + 2) / 3).forEach { fila ->
        Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(6.dp)) {
            fila.forEach { t ->
                Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(t.placa)).tocable(tr(if (e.reemplazando) "Reemplazar por {0}" else "Agregar {0}", t.nombre)) { foco.clearFocus(); if (e.reemplazando) e.reemplazar(t) else e.agregar(t) }.padding(horizontal = 12.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                    Icono(t.dibujo, t.color, Modifier.size(27.dp), 2f); Column { Texto(t.nombre, 17.sp, C.claro, FontWeight.Bold, Ancho.ANCHA); Texto(t.bajada, 13.sp, C.lila) }
                }
            }
        }
    }
}

@Composable
private fun Master(e: Estudio, tiempo: () -> Float) = Placa(listOf(T(0xFF3B1C6B), T(0xFF0E0A24))) {
    val m = Mezcla.master
    Cabecera(e, "Máster", "Salida final", "Eco, espacio, ecualizador y limitador de todo")
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(104.dp), Arrangement.spacedBy(6.dp)) {
                Seccion("Eco", Modifier.weight(1f).fillMaxHeight()) { Row { for (i in 0..3) Perilla(e, MASTER, m[i], 60.dp, 78.dp, C.acida, grupo = "Eco") } }
                Seccion("Espacio", Modifier.weight(1f).fillMaxHeight()) { Row { for (i in 4..7) Perilla(e, MASTER, m[i], 60.dp, 78.dp, C.violeta, grupo = "Espacio") } }
            }
            // Siempre están en la salida, después de los dos efectos.
            Row(Modifier.fillMaxWidth().height(104.dp), Arrangement.spacedBy(6.dp)) {
                Seccion("Ecualizador", Modifier.weight(1f).fillMaxHeight()) { Row { for (i in Ma.GRAVES..Ma.AGUDOS) Perilla(e, MASTER, m[i], 60.dp, 78.dp, C.indigo, grupo = "Ecualizador") } }
                Seccion("Limitador", Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (i in Ma.FUERZA..Ma.SOLTAR) Perilla(e, MASTER, m[i], 60.dp, 78.dp, if (e.limitador) C.ambar else C.apagado, grupo = "Limitador")
                        Boton(if (e.limitador) "Sí" else "No", Modifier.size(62.dp, 56.dp), e.limitador, C.ambar, 18.sp, etiqueta = if (e.limitador) "Apagar el limitador" else "Encender el limitador") { e.cambiarLimitador() }
                    }
                }
            }
            Seccion("Un toque", Modifier.fillMaxWidth().height(76.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 6.dp), Arrangement.spacedBy(5.dp)) {
                    UnToque.lista.forEachIndexed { i, t -> Boton(t.nombre, Modifier.weight(1f).height(44.dp), e.unToque == i, C.calipso, 14.sp, etiqueta = tr("Máster de un toque: {0}", tr(t.nombre))) { e.ponerUnToque(i) } }
                }
            }
            // La aurora de la salida, con su volumen percibido encima.
            Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                Aurora(e, tiempo, Modifier.fillMaxSize())
                Sonoridad(e, Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(8.dp)).background(C.riel.copy(alpha = .84f)).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        Seccion("Volumen", Modifier.width(112.dp).fillMaxHeight()) { Row(Modifier.fillMaxHeight().padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Deslizador(e, MASTER, m[Ma.VOLUMEN], 270.dp, C.calipso, 50.dp); Medidor(e, MASTER, C.calipso, Modifier.size(16.dp, 250.dp)) } }
    }
}

/** Cuánto se oye lo que sale, con la zona donde suelen quedar las canciones que se publican. */
@Composable
private fun Sonoridad(e: Estudio, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    e.pulso
    val l = e.sonoridad; val calla = l <= -60f
    val juicio = if (calla) "Toca la canción para medirla" else if (l < -18f) "Suave" else if (l <= -9f) "Bien" else "Muy fuerte"
    val color = if (calla) C.lila else if (l < -18f) C.lila else if (l <= -9f) C.acida else C.ambar
    Texto("Volumen percibido", 12.sp, C.lila, FontWeight.SemiBold)
    Canvas(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(C.fondo).semantics { contentDescription = tr("Volumen percibido") + ": " + tr(juicio) }) {
        fun x(v: Float) = ((v + 36f) / 36f).coerceIn(0f, 1f) * size.width
        drawRect(C.acida.copy(alpha = .22f), Offset(x(-16f), 0f), Size(x(-10f) - x(-16f), size.height))
        if (!calla) drawRect(color, Offset.Zero, Size(x(l), size.height))
    }
    Texto(if (calla) "—" else "${l.roundToInt()} LUFS", 14.sp, C.claro, FontWeight.Bold, modifier = Modifier.width(72.dp))
    Texto(juicio, 12.sp, color, FontWeight.SemiBold, modifier = Modifier.width(if (calla) 190.dp else 76.dp), lineas = 2)
}

@Composable
private fun Presets(e: Estudio) = Placa(e.pista.tipo.placa) {
    val actual = e.pista.preset; val color = e.pista.tipo.color
    var nombre by remember(actual, e.p.sel) { mutableStateOf(if (Fabrica.de(e.pista.tipo).any { it.nombre == actual }) "" else actual) }
    val foco = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Titulo("Presets", tr("De {0}", e.pista.tipo.nombre), Modifier.width(124.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (nombre.isEmpty()) Texto("Nombre para guardar este sonido", 15.sp, C.apagado)
            BasicTextField(nombre, { nombre = it.take(24) }, Modifier.fillMaxWidth().escribe(e).semantics { contentDescription = tr("Nombre del preset") }, singleLine = true, textStyle = TextStyle(C.claro, 17.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Boton("Guardar", Modifier.width(88.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); e.guardarPreset(nombre) }
        Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { foco.clearFocus(); e.vista = Vista.MAQUINA }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), rejilla(e, "presets ${e.pista.tipo}"), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(e.presets(e.pista.tipo), key = { it.nombre }) { p ->
            val on = p.nombre == actual; val propio = p in e.propios
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(if (on) color else C.tecla).tocable(tr("Preset {0}", tr(p.nombre))) { e.cargar(p) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Texto(p.nombre, 17.sp, if (on) C.fondo else C.claro, FontWeight.SemiBold); Texto(if (propio) "Tuyo" else "De fábrica", 12.sp, if (on) C.fondo else C.lila) }
                if (propio) Box(Modifier.size(48.dp, 60.dp).tocable(tr("Borrar {0}", p.nombre)) { e.borrarPreset(p) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", if (on) C.fondo else C.lila, Modifier.size(20.dp)) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        Boton("Importar archivo", m, tam = 15.sp) { e.importar() }
        Boton("Exportar el actual", m, tam = 15.sp) { e.entregarPreset(false) }
        Boton("Compartir el actual", m, tam = 15.sp) { e.entregarPreset(true) }
    }
}

@Composable
internal fun Cuadro(titulo: String, modifier: Modifier, contenido: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(T(0x73040309)).padding(14.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
    Texto(titulo, 16.sp, C.claro, FontWeight.Bold); contenido()
}

@Composable
private fun Controlador(e: Estudio) = Placa(listOf(T(0xFF33206E), T(0xFF100A2A))) {
    Titulo("Controlador", "MIDI por USB", Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(10.dp)) {
        Cuadro("Conexión", Modifier.weight(1f)) {
            if (e.controladores.isEmpty()) Texto("Conecta tu controlador con un adaptador OTG. Aparecerá aquí solo.", 15.sp, C.lila, lineas = 4)
            Texto("También sirve un teclado de PC: de la A a la Ñ van las teclas blancas, y W, E, T, Y, U, O y P son las negras. Con Z y X cambias de octava, los números dan la fuerza y Shift sostiene.", 14.sp, C.lila, lineas = 6)
            e.controladores.forEach { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(11.dp).background(C.acida, RoundedCornerShape(6.dp))); Spacer(Modifier.width(10.dp)); Texto(it, 17.sp, C.claro, FontWeight.SemiBold) } }
            Spacer(Modifier.weight(1f))
            e.ultimoControl?.let { (cc, v) -> Texto(tr("Último control: {0}, valor {1}", cc, (v * 127).roundToInt()), 14.sp, C.lila) }
            Texto(tr("Tus teclas suenan en {0}", tr(e.pista.nombre)), 14.sp, C.lila)
            Texto(if (e.teclas.isEmpty()) "Toca una tecla para probar" else tr("Suena {0}", e.teclas.sorted().joinToString(", ") { nombreNota(it) }), 16.sp, if (e.teclas.isEmpty()) C.lila else C.calipso, FontWeight.SemiBold)
        }
        Cuadro("Perillas asignadas", Modifier.weight(1.2f)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(fila(e, "controles")), Arrangement.spacedBy(5.dp)) {
                if (e.controles.isEmpty()) Texto("Puedes manejar cualquier perilla o deslizador, también los de Mezcla y Máster, con los de tu controlador.", 15.sp, C.lila, lineas = 4)
                e.controles.toList().sortedBy { it.first }.forEach { (cc, d) ->
                    val n = e.nombreDestino(d)
                    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(C.tecla).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texto(n, 16.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Texto(tr("Control {0}", cc), 14.sp, C.lila)
                        Box(Modifier.size(50.dp, 44.dp).tocable(tr("Soltar {0}", n)) { e.soltar(cc) }, Alignment.Center) { Icono("M6 6l12 12M18 6L6 18", C.lila, Modifier.size(18.dp), 2.4f) }
                    }
                }
            }
            // Los botones de transporte: se toca uno y después el del controlador.
            Texto(e.esperando?.takeIf { it / PARAMS == TRANSPORTE }?.let { tr("Aprieta en tu controlador el botón para {0}", e.nombreDestino(it)) } ?: "Botones de tu controlador", 14.sp, if (e.esperando == null) C.lila else C.fucsia, FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
                Estudio.BOTONES.forEachIndexed { k, n -> val d = TRANSPORTE * PARAMS + k; Boton(n, Modifier.weight(1f).fillMaxHeight(), e.esperando == d || d in e.controles.values, if (e.esperando == d) C.rojo else C.calipso, 14.sp, etiqueta = tr("Asignar un botón a {0}", tr(n))) { e.esperar(TRANSPORTE, k) } }
            }
            Boton("Asignar una perilla", Modifier.fillMaxWidth().height(50.dp), true, C.fucsia, 15.sp) { e.modoAsignar() }
        }
    }
}

@Composable
internal fun Segmentos(op: List<String>, elegido: Int, modifier: Modifier = Modifier, alElegir: (Int) -> Unit) = Row(modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(9.dp))) {
    op.forEachIndexed { i, t -> Boton(t, Modifier.weight(1f).fillMaxHeight(), i == elegido, forma = RoundedCornerShape(0.dp)) { alElegir(i) } }
}

@Composable
private fun Accion(t: String, d: String, modifier: Modifier, encendida: Boolean = false, color: Color = C.acida, accion: () -> Unit) = Row(modifier.clip(RoundedCornerShape(10.dp)).background(if (encendida) color else C.tecla).tocable(accion = accion).padding(horizontal = 13.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
    val c = if (encendida) C.fondo else C.claro
    Icono(d, if (encendida) c else C.calipso, Modifier.size(20.dp)); Texto(t, 15.sp, c, FontWeight.SemiBold)
}

@Composable
private fun Menu(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    val foco = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        Logo(Modifier.size(34.dp))
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (e.p.nombre.isEmpty()) Texto("Nombre del proyecto", 16.sp, C.apagado)
            BasicTextField(e.p.nombre, e::nombrar, Modifier.fillMaxWidth().escribe(e).semantics { contentDescription = tr("Nombre del proyecto") }, singleLine = true, textStyle = TextStyle(C.claro, 18.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Deshacer(e)
        Boton("Cerrar", Modifier.width(84.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); e.cerrarMenu() }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.08f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
            val f = Modifier.fillMaxWidth().weight(1f)
            Accion("Importar un archivo", "M12 3v12M7 10l5 5 5-5M4 19h16", f, true) { foco.clearFocus(); e.importar() }
            Accion("Abrir", "M3 6h6l2 3h10v10H3z", f) { foco.clearFocus(); e.verCanciones() }
            Accion("Guardar", "M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6", f) { foco.clearFocus(); e.guardarCancion() }
            Accion("Proyecto nuevo", "M12 5v14M5 12h14", f) { foco.clearFocus(); e.nuevo() }
            Accion("Exportar o compartir", "M12 15V3M7 8l5-5 5 5M4 14v6h16v-6", f) { foco.clearFocus(); e.vista = Vista.EXPORTAR }
            Accion("Temas", "M12 3a9 9 0 1 0 0 18c1.500 0 2-1 1.500-2-1-2 0-3.500 2-3.500H18a3 3 0 0 0 3-3C21 7 17 3 12 3zM8 10.500v.1M12 7.500v.1M16 10.500v.1", f, e.skins.editando, C.fucsia) { foco.clearFocus(); e.vista = Vista.SKINS }
            Accion("Respaldo", "M12 3a9 9 0 1 0 9 9M21 4v5h-5M12 7.500V12l3 2", f) { foco.clearFocus(); e.cuadrito = Cuadrito.RESPALDO }
            Accion("Primeros pasos", "M12 17v.1M9.500 9.500a2.500 2.500 0 1 1 3.500 2.300c-.700.400-1 .900-1 1.700M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z", f) { foco.clearFocus(); e.verGuia() }
            val n = e.nueva
            Accion(if (n != null) tr("Actualizar a {0}", n.version) else "Buscar actualización", "M20 6v5h-5M4 18v-5h5M5.500 9a7 7 0 0 1 12-2.500L20 11M4 13l2.500 4.500a7 7 0 0 0 12-2.500", f, n != null, C.ambar) { foco.clearFocus(); e.vista = Vista.ACTUALIZAR; if (n == null) e.buscarVersion() }
        }
        Cuadro("Tempo", Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                PerillaLibre("Shuffle ${(e.p.shuffle * 100).roundToInt()}", e.p.shuffle, 78.dp, 104.dp, C.violeta, 0f, empieza = { e.marcar() }, etiqueta = "Shuffle") { e.ponerShuffle(it) }
                PerillaLibre(tr("Metrónomo {0}", (e.volMetro * 100).roundToInt()), e.volMetro, 78.dp, 104.dp, C.acida, .5f, etiqueta = "Volumen del metrónomo") { e.ponerVolMetro(it) }
            }
            Segmentos(listOf("Corcheas", "Semicorcheas"), if (e.p.shuffle16) 1 else 0) { e.ponerShuffle(e.p.shuffle, it == 1) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).semantics { contentDescription = tr("Marcar el tempo") }.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); e.marcarTempo(d.uptimeMillis) } }, Alignment.Center) { Texto(tr("Marca el tempo: {0} BPM", e.p.tempo), 15.sp, peso = FontWeight.SemiBold) }
        }
        Cuadro("Audio", Modifier.weight(1f)) {
            if (e.salidas.isNotEmpty()) Segmentos(e.salidas, e.api) { e.elegirApi(it) }
            val a = e.audio.split("|")
            if (a.size == 5) {
                Dato("En uso", a[0]); Dato(if (a[2] == "1") "Latencia medida" else "Latencia estimada", "${a[1].toDoubleOrNull()?.roundToInt() ?: 0} ms"); Dato("Frecuencia", "${a[3]} Hz")
                if (a[4] != "-1") Dato("Cortes", a[4]); Dato("Uso del motor", "${(e.carga * 100).roundToInt()} %")
            } else Texto("Sin salida de audio", 15.sp, C.lila)
            Spacer(Modifier.weight(1f))
            Texto(tr("Versión {0}", e.version), 13.sp, C.lila)
            Row(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(9.dp))) { Idioma.lista.forEachIndexed { i, (c, n) -> Boton(c.uppercase(), Modifier.weight(1f).fillMaxHeight(), i == Idioma.actual, etiqueta = n, forma = RoundedCornerShape(0.dp)) { e.elegirIdioma(c) } } }
        }
    }
}

@Composable
private fun Actualizar(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    val n = e.nueva; val v = e.descarga
    Cabecera(e, "Actualizar", tr("Versión {0}", e.version), when (e.consulta) {
        Estudio.Consulta.NINGUNA -> ""
        Estudio.Consulta.BUSCANDO -> "Buscando una versión nueva…"
        Estudio.Consulta.AL_DIA -> "Tienes la última versión"
        Estudio.Consulta.HAY -> tr("Versión {0} disponible", n?.version)
        Estudio.Consulta.SIN_RESPUESTA -> "Sin respuesta. Revisa tu conexión"
    }) { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.vista = Vista.MENU } }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
        Cuadro(if (n != null) "Qué trae" else "AuroraLab", Modifier.weight(1.35f)) {
            if (n != null) {
                n.novedades(Idioma.codigo).forEach { t -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.padding(top = 8.dp).size(7.dp).clip(CircleShape).background(C.acida)); Texto(t, 16.sp, C.claro, lineas = 3) } }
                Spacer(Modifier.weight(1f))
                Texto("Tus canciones y presets se conservan.", 14.sp, C.lila, lineas = 2)
            } else {
                Texto("Software libre bajo licencia GPL-3.0.", 16.sp, C.claro, lineas = 2)
                Texto("kadmiel.cl/AuroraLab", 16.sp, C.calipso)
                Texto("Instrumentos grabados por Versilian Studios, Ivy Audio, Karoryfer y Jeff Learman, de dominio público.", 14.sp, C.lila, lineas = 3)
                Spacer(Modifier.weight(1f))
                Texto("Solo se consulta el número de la última versión. No se envía nada tuyo.", 14.sp, C.lila, lineas = 3)
            }
        }
        Cuadro("Avisar al abrir", Modifier.weight(1f)) {
            Segmentos(listOf("Sí", "No"), if (e.avisar) 0 else 1) { e.ponerAvisar(it == 0) }
            Spacer(Modifier.weight(1f))
            if (e.falla.isNotEmpty()) Texto(e.falla, 14.sp, C.ambar, FontWeight.SemiBold, lineas = 3)
            if (v != null) {
                Texto(tr("Descargando: {0} %", (v * 100).roundToInt()), 16.sp, C.claro, FontWeight.SemiBold)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.fondo)) { Box(Modifier.fillMaxHeight().fillMaxWidth(v.coerceIn(0f, 1f)).background(Brush.horizontalGradient(listOf(C.acida, C.violeta)))) }
                Boton("Cancelar", Modifier.fillMaxWidth().height(50.dp), tam = 16.sp) { e.dejarDescarga() }
            } else if (n != null) {
                if (n.bytes > 0) Texto("${(n.bytes / 1048576f).roundToInt()} MB", 14.sp, C.lila)
                Boton(if (n.url.isEmpty()) "Abrir la página de descarga" else "Descargar e instalar", Modifier.fillMaxWidth().height(58.dp), true, C.acida, 17.sp) { e.actualizar() }
            } else Boton("Buscar ahora", Modifier.fillMaxWidth().height(58.dp), e.consulta != Estudio.Consulta.BUSCANDO, C.acida, 17.sp) { e.buscarVersion() }
        }
    }
}

@Composable
private fun Exportar(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    Cabecera(e, "Exportar", "Guardar y compartir", e.p.nombre.ifEmpty { "Sin nombre" }) { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.vista = Vista.MENU } }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
        val f = listOf(Triple("WAV", "Audio sin pérdida, para seguir trabajándolo", "M4 10v4M8 7v10M12 4v16M16 8v8M20 11v2"), Triple("OGG", "Audio liviano, para enviar y escuchar", "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0a3 3 0 1 1 6 0M20 16a3 3 0 1 1-6 0a3 3 0 1 1 6 0"), Triple("MIDI", "Las notas, para otros programas", "M3 5h18v14H3zM8 5v8M12 5v8M16 5v8"), Triple("Proyecto", "Todo, para seguir en otro AuroraLab", "M3 6h6l2 3h10v10H3z"))
        f.forEachIndexed { k, (n, d, ico) ->
            val i = listOf(0, 3, 1, 2)[k]; val on = e.formato == i
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(if (on) C.activo else T(0x73040309)).then(if (on) Modifier.border(2.dp, C.calipso, RoundedCornerShape(14.dp)) else Modifier).tocable(n) { e.formato = i }.padding(14.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Icono(ico, if (on) C.calipso else C.lila, Modifier.size(46.dp), 1.8f); Texto(n, 22.sp, C.claro, FontWeight.Bold, Ancho.ANCHA); Texto(d, 15.sp, C.lila, alinear = TextAlign.Center, lineas = 3)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (e.formato == 0 || e.formato == 3) {
            Segmentos(listOf("Canción", "Zona repetida", "Patrón"), e.queExportar, Modifier.weight(1.3f)) { e.queExportar = it }
            Segmentos(listOf("Todo junto", "Por máquina"), if (e.porMaquina) 1 else 0, Modifier.weight(1f)) { e.porMaquina = it == 1 }
        }
        else if (e.formato == 1) Segmentos(listOf("Canción", "Patrón"), if (e.queExportar == 2) 1 else 0) { e.queExportar = it * 2 }
        else Texto("Incluye máquinas, patrones, canción y mezcla.", 15.sp, C.lila)
    }
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(8.dp)) {
        Boton("Guardar", Modifier.weight(1f).fillMaxHeight(), true, C.acida, 17.sp, etiqueta = "Guardar archivo") { e.entregar(false) }
        if (e.comparte) Boton("Compartir", Modifier.weight(1f).fillMaxHeight(), tam = 17.sp) { e.entregar(true) }
    }
}

@Composable
private fun Velo(e: Estudio) = Placa(Tipo.VELO.placa) {
    val a = Tipo.VELO.params; val i = e.p.sel
    @Composable fun K(p: Int) = Perilla(e, i, a[p], color = Tipo.VELO.color)
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(T(0x6B040309)).padding(8.dp, 5.dp, 8.dp, 8.dp), Arrangement.spacedBy(4.dp)) { Texto("Armónicos", 12.sp, C.lila, FontWeight.SemiBold); Barras(e, 16, Modifier.fillMaxWidth().weight(1f)) }
        Seccion("Movimiento", Modifier.width(128.dp).fillMaxHeight()) { Row { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ve.ATAQUE); K(Ve.SOLTAR) }; Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ve.VAIVEN); K(Ve.ANCHURA) } } }
        Seccion("Color", Modifier.width(66.dp).fillMaxHeight()) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { K(Ve.BRILLO); K(Ve.AIRE) } }
        Seccion("Salida", Modifier.width(66.dp).fillMaxHeight()) { Perilla(e, i, a[Ve.VOLUMEN], 54.dp, 62.dp, C.calipso) }
    }
    FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp))
    Teclado(e, Modifier.fillMaxWidth().weight(1f))
}

@Composable
private fun Efectos(e: Estudio) {
    Placa(listOf(T(0xFF17445E), T(0xFF0A1424))) {
        val x = e.eligiendoEfecto?.takeIf { (t, _) -> t == MASTER || e.p.pistas.any { it.id == t } }
        Cabecera(e, "Efectos", "Dos por máquina", if (x == null) "Toca la luz para apagar o encender" else tr("Elige un efecto para {0}", if (x.first == MASTER) tr("Máster") else tr(e.p.pistas.find { it.id == x.first }?.nombre ?: ""))) { if (x != null) Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.eligiendoEfecto = null } }
        if (x != null) {
            LazyVerticalGrid(GridCells.Fixed(5), Modifier.fillMaxWidth().weight(1f), rejilla(e, "elegir efecto"), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(EFECTOS.size + 1) { k ->
                    val f = EFECTOS.getOrNull(k); val on = e.efecto(x.first, x.second) == (if (f == null) 0 else k + 1)
                    Column(Modifier.height(108.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.activo else T(0x73040309)).tocable(f?.nombre ?: "Ninguno") { e.ponerEfecto(x.first, x.second, if (f == null) 0 else k + 1); e.eligiendoEfecto = null }.padding(8.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        Icono(f?.dibujo ?: "M6 6l12 12M18 6L6 18", if (f == null) C.lila else C.calipso, Modifier.size(28.dp), 2f); Texto(f?.nombre ?: "Ninguno", 15.sp, C.claro, FontWeight.Bold); Texto(f?.bajada ?: "Dejar el espacio libre", 12.sp, C.lila, alinear = TextAlign.Center, lineas = 2)
                    }
                }
            }
        } else Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(fila(e, "efectos")), Arrangement.spacedBy(6.dp)) {
            (e.p.pistas.map { it.id } + MASTER).forEach { t ->
                val q = e.p.pistas.find { it.id == t }; val color = q?.tipo?.color ?: C.calipso; val nombre = q?.nombre ?: "Máster"
                Column(Modifier.width(222.dp).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
                    for (k in 0..1) {
                        val f = EFECTOS.getOrNull(e.efecto(t, k) - 1); val on = f != null && e.encendido(t, k); val pares = if (t == MASTER) Mezcla.master else Mezcla.canal; val base = if (t == MASTER) Ma.EFECTO else Ca.EFECTO - CANAL
                        Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(T(0x6B040309)).padding(8.dp, 3.dp, 8.dp, 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.fillMaxWidth().height(34.dp).tocable(if (f == null) tr("Agregar efecto a {0}", tr(nombre)) else tr("{0} de {1}, encender o apagar", tr(f.nombre), tr(nombre))) { if (f == null) e.eligiendoEfecto = t to k else e.encenderEfecto(t, k) }, verticalAlignment = Alignment.CenterVertically) { Texto(nombre, 14.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Box(Modifier.size(12.dp).background(if (on) color else C.activo, RoundedCornerShape(6.dp))) }
                            Boton(f?.nombre ?: "Agregar", Modifier.fillMaxWidth().height(42.dp), on, color, 15.sp, etiqueta = tr("Elegir efecto para {0}", tr(nombre))) { e.eligiendoEfecto = t to k }
                            if (f != null) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { f.perillas.forEachIndexed { j, x -> Perilla(e, t, pares[base + k * POR_EFECTO + 1 + j], 46.dp, 51.dp, if (on) color else C.apagado, x.nombre, nombre) } }
                        }
                    }
                }
            }
        }
    }
}

/** Arriba, para que el teclado del teléfono no lo tape. */
@Composable
private fun CambiarNombre(e: Estudio) {
    val q = e.pista; val foco = remember { FocusRequester() }
    var t by remember { mutableStateOf(tr(q.nombre).let { TextFieldValue(it, TextRange(0, it.length)) }) }
    LaunchedEffect(Unit) { foco.requestFocus() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { e.cerrarNombre() } }
    Row(Modifier.padding(top = 14.dp).width(560.dp).height(76.dp).shadow(16.dp, RoundedCornerShape(18.dp)).background(C.riel, RoundedCornerShape(18.dp)).border(1.dp, q.tipo.color, RoundedCornerShape(18.dp)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(C.fondo).padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icono(q.tipo.dibujo, q.tipo.color, Modifier.size(22.dp), 2.4f)
            BasicTextField(t, { t = it; e.renombrar(it.text) }, Modifier.fillMaxWidth().focusRequester(foco).escribe(e).semantics { contentDescription = tr("Nombre de la máquina") }, singleLine = true, textStyle = TextStyle(C.claro, 20.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = androidx.compose.foundation.text.KeyboardActions { e.cuadrito = null })
        }
        Boton("Listo", Modifier.width(92.dp).fillMaxHeight(), true, C.acida, 15.sp) { e.cuadrito = null }
    }
}

@Composable
private fun Estilos(e: Estudio) = Column(Modifier.width(760.dp).shadow(16.dp, RoundedCornerShape(18.dp)).background(C.riel, RoundedCornerShape(18.dp)).border(1.dp, C.activo, RoundedCornerShape(18.dp)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(16.dp), Arrangement.spacedBy(9.dp)) {
    val s = Estilo.lista.getOrNull(e.estilo); val pulso = e.pista.tipo == Tipo.PULSO; val color = e.pista.tipo.color
    val tono = if (e.p.escala > 0) e.nombreEscala else s?.let { nombreNota(e.p.raiz + 60).dropLast(1) + " " + tr(if (EstiloTonal.lista[e.estilo].menor) "Menor" else "Mayor") } ?: ""
    Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Texto("Estilos", 20.sp, C.claro, FontWeight.Bold, Ancho.ANCHA)
        Box(Modifier.weight(1f).padding(start = 6.dp)) {
            Texto(if (s == null) tr("Toca uno para oírlo en el patrón {0}", e.pista.actual) else if (pulso) tr("Suena en el patrón {0}, en lugar de lo que había", e.pista.actual) else tr("Suena en el patrón {0}, en {1}", e.pista.actual, tono), 13.sp, C.lila)
        }
        Boton("Cancelar", Modifier.width(96.dp).fillMaxHeight(), tam = 15.sp, etiqueta = "Dejar el patrón como estaba") { e.cerrarEstilos(false) }
        Boton("Listo", Modifier.width(92.dp).fillMaxHeight(), true, C.acida, 15.sp) { e.cerrarEstilos(true) }
    }
    Estilo.lista.chunked(6).forEachIndexed { f, fila -> Row(Modifier.fillMaxWidth().height(52.dp), Arrangement.spacedBy(6.dp)) { fila.forEachIndexed { c, x ->
        val i = f * 6 + c; val on = i == e.estilo
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(if (on) color else C.tecla).tocable(tr("Oír {0}", tr(x.nombre))) { e.ponerEstilo(i) }, Arrangement.Center, Alignment.CenterHorizontally) {
            Texto(x.nombre, 15.sp, if (on) C.fondo else C.claro, FontWeight.Bold); Texto("${x.tempo} BPM" + if (x.pulsos != 4) " · ${x.pulsos}/4" else "", 11.sp, if (on) C.fondo else C.lila)
        }
    } } }
    Row(Modifier.fillMaxWidth().height(46.dp), Arrangement.spacedBy(8.dp)) {
        Segmentos(Estilo.PARTES, e.parteDeEstilo, Modifier.weight(1.5f)) { e.ponerEstilo(parte = it) }
        Boton("Poner las tres", Modifier.weight(.8f).fillMaxHeight(), tam = 14.sp, tenue = s == null, etiqueta = "Base aquí, y variación y remate en los patrones vacíos que siguen") { e.ponerLasTres() }
    }
    Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(8.dp)) {
        if (!pulso) Segmentos(listOf("Bajo", "Acordes"), if (e.estiloDeBajo) 0 else 1, Modifier.weight(1f)) { e.ponerBajoOAcordes(it == 0) }
        else Boton("Con su batería", Modifier.weight(1f).fillMaxHeight(), e.conBateria, C.calipso, 14.sp) { e.ponerEstilo(bateria = !e.conBateria) }
        Boton(if (s != null && s.pulsos != e.p.pulsos || s?.pulsos == 3) "Con su tempo y compás" else "Con su tempo", Modifier.weight(1f).fillMaxHeight(), e.conTempo, C.calipso, 14.sp, etiqueta = "Cambiar el tempo de la canción al del estilo") { e.ponerEstilo(tempo = !e.conTempo) }
    }
}

/** Se abren sobre lo que haya, y se cierran al tocar afuera. */
@Composable
private fun Cuadritos(e: Estudio, cual: Cuadrito) = Box(Modifier.fillMaxSize().background(T(0x99040309)).tocable("Cerrar") { if (cual == Cuadrito.ESTILOS) e.cerrarEstilos(true) else e.cuadrito = null }, if (cual == Cuadrito.NOMBRE) Alignment.TopCenter else Alignment.Center) {
    if (cual == Cuadrito.NOMBRE) CambiarNombre(e) else if (cual == Cuadrito.ESTILOS) Estilos(e) else Column(Modifier.width(if (cual == Cuadrito.ESCALA) 740.dp else 640.dp).shadow(16.dp, RoundedCornerShape(18.dp)).background(C.riel, RoundedCornerShape(18.dp)).border(1.dp, C.activo, RoundedCornerShape(18.dp)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(18.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Texto(when (cual) { Cuadrito.COMPAS -> "Compás de la canción"; Cuadrito.SECCION -> "Sección"; Cuadrito.RESPALDO -> "Respaldo"; else -> "Escala del teclado" }, 20.sp, C.claro, FontWeight.Bold, Ancho.ANCHA, modifier = Modifier.weight(1f))
            Boton("Listo", Modifier.width(92.dp).fillMaxHeight(), true, C.acida, 15.sp) { e.cuadrito = null }
        }
        if (cual == Cuadrito.SECCION) CuadroDeSeccion(e) else if (cual == Cuadrito.RESPALDO) CuadroDeRespaldo(e)
        else if (cual == Cuadrito.COMPAS) {
            Row(Modifier.fillMaxWidth().height(74.dp), Arrangement.spacedBy(8.dp)) { for (n in 3..7) Boton("$n/4", Modifier.weight(1f).fillMaxHeight(), n == e.p.pulsos, C.calipso, 26.sp, etiqueta = tr("Compás de {0}", "$n/4")) { e.ponerPulsos(n) } }
            Texto("Vale para toda la canción: los patrones, la línea de tiempo y el metrónomo. Las notas que queden fuera de un patrón se guardan, y vuelven con un compás más largo.", 15.sp, C.lila, lineas = 3)
        } else {
            Row(Modifier.fillMaxWidth().height(46.dp), Arrangement.spacedBy(5.dp)) { for (i in 0..11) { val n = nombreNota(60 + i).dropLast(1); Boton(n, Modifier.weight(1f).fillMaxHeight(), i == e.p.raiz && e.p.escala > 0, e.pista.tipo.color, 15.sp, tenue = esNegra(i), etiqueta = tr("Escala desde {0}", n)) { e.ponerEscala(i, e.p.escala.coerceAtLeast(1)) } } }
            Escalas.lista.indices.chunked(5).forEach { f -> Row(Modifier.fillMaxWidth().height(40.dp), Arrangement.spacedBy(6.dp)) { f.forEach { i -> Boton(Escalas.lista[i].nombre, Modifier.weight(1f).fillMaxHeight(), i == e.p.escala, e.pista.tipo.color, 14.sp) { e.ponerEscala(e.p.raiz, i) } }; repeat(5 - f.size) { Spacer(Modifier.weight(1f)) } } }
            Row(Modifier.fillMaxWidth().height(46.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Texto("Acordes con un dedo", 16.sp, C.claro, FontWeight.SemiBold); Texto(if (e.pista.tipo == Tipo.ACIDA) "Ácida toca una nota a la vez: úsalos en otra máquina" else "Una fila sobre el teclado con los que calzan en la escala", 13.sp, C.lila) }
                Segmentos(listOf("No", "Sí"), if (e.conAcordes) 1 else 0, Modifier.width(180.dp)) { e.conAcordes = it == 1 }
            }
            Texto("El teclado, tu controlador y el teclado de PC tocan solo esas notas. Las baterías no cambian.", 14.sp, C.lila, lineas = 2)
        }
    }
}

@Composable
private fun Abrir(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    Cabecera(e, "Abrir", "Tus canciones", if (e.canciones.isEmpty()) "Aún no guardas canciones" else tr("Guardadas: {0}", e.canciones.size)) { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.vista = Vista.MENU } }
    Texto("Canciones de ejemplo", 13.sp, C.lila, FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth().height(70.dp), Arrangement.spacedBy(7.dp)) {
        Ejemplo.lista.forEachIndexed { i, x ->
            val color = listOf(C.calipso, C.fucsia, C.ambar)[i]
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(color.copy(alpha = .55f), C.tecla))).tocable(tr("Abrir {0}", tr(x.nombre))) { e.abrirEjemplo(i) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icono("M9 18V6l11-2v12M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z", C.claro, Modifier.size(28.dp))
                Column(Modifier.padding(start = 10.dp)) { Texto(x.nombre, 16.sp, C.claro, FontWeight.Bold); Texto(x.estilo, 12.sp, C.claro) }
            }
        }
    }
    if (e.canciones.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { Texto("Guarda tu proyecto desde el menú y aparecerá aquí.", 17.sp, C.lila) }
    else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().weight(1f), rejilla(e, "canciones"), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(e.canciones, key = { it }) { n ->
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).tocable(tr("Abrir {0}", n)) { e.abrirCancion(n) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Texto(n, 17.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Box(Modifier.size(50.dp, 60.dp).tocable(tr("Borrar {0}", n)) { e.borrarCancion(n) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", C.lila, Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun Dato(n: String, v: String) = Row(Modifier.fillMaxWidth()) { Texto(n, 14.sp, C.lila, modifier = Modifier.weight(1f)); Texto(v, 15.sp, C.calipso, FontWeight.SemiBold) }
