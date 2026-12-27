package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay

private const val CASETE = "M3 6h18v12H3zM6 11.500a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M14 11.500a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"
internal const val MICROFONO = "M12 3a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5.500 11a6.500 6.500 0 0 0 13 0M12 17.500V21"
private const val BASURERO = "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13"
private val MARCO = Color(0x6B040309)

@Composable
internal fun Cinta(e: Estudio) = if (e.muestras.editando) EditorDeGrabaciones(e) else Cuerpo(e, Tipo.CINTA) {
    val c = Tipo.CINTA.color
    Muestra(e, Modifier.weight(1f).fillMaxHeight())
    Grupo(e, "Tono", c, Ci.AFINAR, Ci.FINO, Ci.INICIO, Ci.DESLIZAR, paso = 52.dp, tam = 44.dp)
    Cuatro("Filtro", { Opcion(e, Ci.FILTRO, FILTROS) }, { K(e, Ci.CORTE) }, { K(e, Ci.RESO, 64.dp) }, { K(e, Ci.ENV, 64.dp) }, 124.dp)
    Grupo(e, "Forma", c, Ci.ATAQUE, Ci.CAIDA, Ci.SOSTEN, Ci.SOLTAR, paso = 52.dp, tam = 44.dp)
    Cuatro("Vaivén", { K(e, Ci.RITMO) }, { K(e, Ci.FONDO) }, { Opcion(e, Ci.DESTINO, DESTINOS) }, { K(e, Ci.TOQUE) })
    Volumen(e, Ci.VOLUMEN, Ci.ANCHURA)
}

@Composable
private fun K(e: Estudio, i: Int, ancho: Dp = 52.dp) = Perilla(e, e.p.sel, Tipo.CINTA.params[i], 44.dp, ancho, Tipo.CINTA.color)

/** Un cuadro de dos por dos en que no todo son perillas. */
@Composable
private fun Cuatro(titulo: String, a: @Composable () -> Unit, b: @Composable () -> Unit, c: @Composable () -> Unit, d: @Composable () -> Unit, ancho: Dp = 112.dp) = Seccion(titulo, Modifier.width(ancho).fillMaxHeight()) {
    Row { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { a(); b() }; Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { c(); d() } }
}

/** Un parámetro de pocas posiciones: tocarlo pasa a la siguiente. */
@Composable
private fun Opcion(e: Estudio, i: Int, op: List<String>, ancho: Dp = 52.dp) = Column(Modifier.width(ancho), horizontalAlignment = Alignment.CenterHorizontally) {
    val q = Tipo.CINTA.params[i]; val k = (e.vivo(e.p.sel, i) * (op.size - 1)).roundToInt(); val d = e.p.sel * PARAMS + i
    val color = if (e.esperando == d) C.rojo else if (e.asignando) C.fucsia else Tipo.CINTA.color
    Box(Modifier.width(ancho - 6.dp).height(40.5.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable(tr("{0}: {1}, cambiar", tr(q.nombre), tr(op[k]))) { if (e.asignando) e.esperar(e.p.sel, i) else { e.marcar(); e.param(e.p.sel, q, (k + 1) % op.size / (op.size - 1f)); e.pantalla = null } }.padding(horizontal = 3.dp), Alignment.Center) { Texto(op[k], 14.sp, color, FontWeight.SemiBold, Ancho.ANGOSTA) }
    Texto(q.nombre, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA)
}

/** Lo que está sonando, en chico. Tocarlo abre el editor. */
@Composable
private fun Muestra(e: Estudio, modifier: Modifier) = Column(modifier.clip(RoundedCornerShape(9.dp)).background(MARCO).padding(6.dp), Arrangement.spacedBy(5.dp)) {
    val u = e.muestras; val z = u.deTecla()
    LaunchedEffect(z?.audio) { z?.let { u.mirar(it.audio) } }
    val n = z?.let { q -> u.entera(q.audio)?.let { u.nota(q, it.cuadros) } }
    LaunchedEffect(z?.audio, n) { if (z != null && n != null) u.mirar(z.audio, n.first, n.second) }
    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable("Editar las grabaciones") { u.abrirDeTecla() }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 4.dp)) { val v = z?.let { q -> n?.let { u.vistazo(q.audio, it.first, it.second) } }; if (v != null && n != null) onda(v, n.first, n.second, Tipo.CINTA.color) }
        if (e.p.sel in u.cargando) Texto("Cargando…", 13.sp, C.lila, modifier = Modifier.align(Alignment.Center))
        Icono("M4 20l4-1 11-11-3-3L5 16z", C.lila, Modifier.align(Alignment.TopEnd).padding(5.dp).size(15.dp), 2.2f)
    }
    Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(5.dp)) {
        val i = Ci.MODO; val k = (e.vivo(e.p.sel, i) * 2).roundToInt(); val d = e.p.sel * PARAMS + i
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.tecla).tocable(tr("{0}: {1}, cambiar", tr("Modo"), tr(MODOS[k]))) { if (e.asignando) e.esperar(e.p.sel, i) else { e.marcar(); e.param(e.p.sel, Tipo.CINTA.params[i], (k + 1) % 3 / 2f); e.pantalla = null } }, Arrangement.Center, Alignment.CenterHorizontally) {
            Texto("Modo", 11.sp, C.lila, ancho = Ancho.ANGOSTA); Texto(MODOS[k], 14.sp, if (e.esperando == d) C.rojo else if (e.asignando) C.fucsia else C.claro, FontWeight.SemiBold)
        }
        Box(Modifier.width(46.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Tipo.CINTA.color).tocable("Poner un sonido tuyo") { e.vista = Vista.GRABACIONES }, Alignment.Center) { Icono("M12 5v14M5 12h14", C.fondo, Modifier.size(20.dp), 2.6f) }
    }
}

/** Dibuja el pedazo de [a] a [b] a todo el ancho. */
private fun DrawScope.onda(v: Vistazo, a: Int, b: Int, color: Color, apagada: Color = color, desde: Int = a, hasta: Int = b) {
    val col = v.onda.size / 2; val largo = (v.hasta - v.desde).toDouble(); if (largo <= 0 || b <= a) return
    val paso = 1.dp.toPx().coerceAtLeast(1f); val medio = size.height / 2; val alto = medio * .94f
    val dentro = Path(); val fuera = Path(); var x = 0f; var antesA = 0f; var antesB = 0f; var primera = true
    while (x < size.width) {
        val f0 = a + (b - a) * (x / size.width).toDouble(); val f1 = a + (b - a) * ((x + paso) / size.width).toDouble()
        val c0 = ((f0 - v.desde) / largo * col).toInt(); val c1 = max(c0, ((f1 - v.desde) / largo * col).toInt() - 1)
        if (c0 in 0 until col) {
            var lo = 1f; var hi = -1f; for (c in c0..min(c1, col - 1)) { lo = min(lo, v.onda[c * 2]); hi = max(hi, v.onda[c * 2 + 1]) }
            // Cada columna llega hasta la anterior: así una onda acercada se ve continua.
            val l = if (primera) lo else min(lo, antesB); val h = if (primera) hi else max(hi, antesA); antesA = lo; antesB = hi; primera = false
            val y0 = medio - h * alto; val y1 = max(medio - l * alto, y0 + 1.2f * density)
            (if (f0 >= desde && f0 < hasta) dentro else fuera).addRect(androidx.compose.ui.geometry.Rect(x, y0, x + paso * 1.02f, y1))
        }
        x += paso
    }
    drawPath(fuera, apagada.copy(alpha = .3f))
    drawPath(dentro, Brush.verticalGradient(0f to color.copy(alpha = .75f), .5f to C.claro, 1f to color.copy(alpha = .75f)))
}

@Composable
private fun Herramienta(t: String, encendida: Boolean = false, color: Color = C.calipso, accion: () -> Unit) =
    Box(Modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if (encendida) color else C.tecla).tocable(accion = accion).padding(horizontal = 11.dp), Alignment.Center) { Texto(t, 14.sp, if (encendida) C.fondo else C.claro, FontWeight.SemiBold) }

@Composable
private fun Cuadrado(d: String, etiqueta: String, ancho: Dp = 44.dp, color: Color = C.claro, accion: () -> Unit) =
    Box(Modifier.width(ancho).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.tecla).tocable(etiqueta, accion = accion), Alignment.Center) { Icono(d, color, Modifier.size(20.dp), 2.4f) }

/** Las grabaciones de Cinta, o las de los golpes de Pulso: la onda con sus puntos, y dónde suena cada una. */
@Composable
internal fun EditorDeGrabaciones(e: Estudio) = Placa(e.pista.tipo.placa) {
    val u = e.muestras; val z = u.zona; val pulso = e.pista.tipo == Tipo.PULSO; val color = e.pista.tipo.color; val lugares = u.lugares
    LaunchedEffect(z?.audio) { z?.let { u.mirar(it.audio) } }
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo), verticalAlignment = Alignment.CenterVertically) {
            if (lugares.size > 1) Cambiar("M15 5l-7 7 7 7", "Grabación anterior") { u.elegir((u.cual - 1 + lugares.size) % lugares.size) } else Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), horizontalAlignment = if (lugares.size > 1) Alignment.CenterHorizontally else Alignment.Start) {
                val nombre = if (z == null) (if (pulso) tr(e.pista.golpes[u.golpe]) else e.pista.nombre) else if (z.propia) z.nombre else tr(e.pista.preset)
                Texto(e.pantalla ?: if (pulso && z != null) tr(e.pista.golpes[u.golpe]) + ": " + nombre else nombre, 17.sp, C.calipso, FontWeight.SemiBold, Ancho.ANGOSTA)
                val s = z?.let { q -> u.entera(q.audio)?.let { v -> (((if (q.fin == 0) v.cuadros else q.fin) - q.inicio) * 100f / v.frecuencia).roundToInt() / 100f } }
                Texto(if (z == null) (if (pulso) "Sonido sintetizado" else "Sin sonidos") else listOfNotNull(if (lugares.size > 1) tr("{0} de {1}", u.cual + 1, lugares.size) else null, s?.let { "$it s" }, if (pulso) null else tr("raíz {0}", nombreNota(z.raiz))).joinToString("  ·  "), 12.sp, C.lila)
            }
            if (lugares.size > 1) Cambiar("M9 5l7 7-7 7", "Grabación siguiente") { u.elegir((u.cual + 1) % lugares.size) } else Spacer(Modifier.width(14.dp))
        }
        Cuadrado("M12 5v14M5 12h14", if (pulso) "Poner un sonido tuyo" else "Agregar un sonido", color = color) { e.vista = Vista.GRABACIONES }
        if (z != null) Cuadrado(BASURERO, if (pulso) "Volver al sonido sintetizado" else "Quitar esta grabación") { if (pulso) u.sintetizar() else u.quitar() }
        Cuadrado("M9 6L4 11l5 5M4 11h10a5 5 0 0 1 0 10h-3", "Deshacer", color = if (e.hayDeshacer) C.claro else C.apagado) { e.deshacer() }
        Boton("Listo", Modifier.width(76.dp).fillMaxHeight(), true, color, 15.sp) { u.editar(false) }
    }
    if (z == null) {
        Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(MARCO), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Texto(if (pulso) "Este golpe lo crea el motor. También puede sonar con una grabación tuya." else "Agrega un sonido para empezar.", 16.sp, C.lila)
            Row(Modifier.height(52.dp), Arrangement.spacedBy(8.dp)) { Boton("Usar una grabación", Modifier.width(210.dp).fillMaxHeight(), true, color, 16.sp) { e.vista = Vista.GRABACIONES } }
        }
    } else {
        OndaGrande(e, z, color, Modifier.fillMaxWidth().weight(1f))
        if (!pulso) Row(Modifier.fillMaxWidth().height(40.dp).horizontalScroll(fila(e, "herramientas")), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp))) {
                listOf("Sin bucle", "Bucle", "Ida y vuelta").forEachIndexed { k, t -> Box(Modifier.fillMaxHeight().background(if (z.bucle == k) C.ambar else C.tecla).tocable { e.marcar(); u.cambiar { it.conBucle(k, u.entera(it.audio)?.cuadros ?: 0) } }.padding(horizontal = 11.dp), Alignment.Center) { Texto(t, 14.sp, if (z.bucle == k) C.fondo else C.claro, FontWeight.SemiBold) } }
            }
            Herramienta("Buscar bucle") { u.buscarBucle() }
            Herramienta("Afinar") { u.afinar() }
            Herramienta("Al revés", z.alReves) { e.marcar(); u.cambiar { it.copy(alReves = !it.alReves) } }
            Herramienta("Igualar volumen") { u.igualarVolumen() }
            Herramienta("Cortar en golpes") { u.cortar() }
            if (lugares.size > 1) Herramienta("Repartir por nota") { u.repartir() }
        }
        Row(Modifier.fillMaxWidth().height(if (pulso) 62.dp else 70.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (pulso) Row(Modifier.height(48.dp), Arrangement.spacedBy(6.dp)) {
                Herramienta("Al revés", z.alReves, color) { e.marcar(); u.cambiar { it.copy(alReves = !it.alReves) } }
                Herramienta("Igualar volumen") { u.igualarVolumen() }
            }
            @Composable fun P(n: String, v: Float, ini: Float, centrada: Boolean, dice: (Zona) -> String, pon: (Zona, Float) -> Zona) = PerillaLibre(n, v.coerceIn(0f, 1f), 46.dp, 54.dp, color, ini, centrada, empieza = { e.marcar() }, termina = { e.soltarPerilla() }) { x -> u.cambiar { pon(it, x) }; u.zona?.let { e.pantalla = tr(n) + ": " + dice(it) } }
            if (!pulso) {
                P("Raíz", z.raiz / 127f, 60 / 127f, false, { nombreNota(it.raiz) }) { q, x -> q.copy(raiz = (x * 127).roundToInt()) }
                P("Afinar", (z.afinar + 1) / 2, .5f, true, { "${(it.afinar * 100).roundToInt()}" }) { q, x -> q.copy(afinar = (x * 200 - 100).roundToInt() / 100f) }
            }
            P("Volumen", (z.volumen + 24) / 42, 24 / 42f, false, { "${(it.volumen * 10).roundToInt() / 10f} dB" }) { q, x -> q.copy(volumen = (x * 420 - 240).roundToInt() / 10f) }
            P("Lado", (z.lado + 1) / 2, .5f, true, { "${(it.lado * 100).roundToInt()}" }) { q, x -> q.copy(lado = (x * 200 - 100).roundToInt() / 100f) }
            if (z.bucle == 1) P("Cruce", sqrt(z.cruce), .3f, false, { "${(it.cruce * 1000).roundToInt()} ms" }) { q, x -> q.copy(cruce = (x * x * 1000).roundToInt() / 1000f) }
            if (z.bucle != 0) P("Caída", sqrt(z.caida / 60), 0f, false, { "${(it.caida * 10).roundToInt() / 10f} dB/s" }) { q, x -> q.copy(caida = (x * x * 600).roundToInt() / 10f) }
            if (!pulso) Mapa(e, color, Modifier.weight(1f).fillMaxHeight())
            // Las perillas del golpe también valen para una grabación.
            else { Spacer(Modifier.weight(1f)); for (k in 0..3) Perilla(e, e.p.sel, Tipo.PULSO.params[u.golpe * 4 + k], 46.dp, 54.dp, C.calipso, grupo = e.pista.golpes[u.golpe]) }
        }
    }
    if (pulso) Golpes(e, Modifier.fillMaxWidth().height(74.dp), u.golpe) else Teclado(e, Modifier.fillMaxWidth().height(62.dp), z?.let { it.desde..it.hasta })
}

/** Al encender un bucle sin puntos se parte con uno que cubre la segunda mitad. */
private fun Zona.conBucle(k: Int, cuadros: Int): Zona {
    val f = if (fin == 0) cuadros else fin
    return if (k == 0 || bucleB > bucleA) copy(bucle = k) else copy(bucle = k, bucleA = inicio + (f - inicio) / 2, bucleB = f, cruce = .03f)
}

@Composable
private fun Cambiar(d: String, etiqueta: String, accion: () -> Unit) = Box(Modifier.size(44.dp).tocable(etiqueta, accion = accion), Alignment.Center) { Icono(d, C.calipso, Modifier.size(18.dp), 2.6f) }

/** La onda con el comienzo, el final y el bucle. Se arrastran; con dos dedos o la rueda se acerca. */
@Composable
private fun OndaGrande(e: Estudio, z: Zona, color: Color, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(10.dp)).background(C.fondo)) {
    val u = e.muestras; val r = u.rango(); val medidor = rememberTextMeasurer(); val letra = LocalLetras.current.normal
    // Al acercarse se pide el detalle, pero solo cuando el dedo se queda quieto.
    LaunchedEffect(z.audio, r) { if (r != null) { delay(70); u.mirar(z.audio, r.first, r.second) } }
    fun puntos(q: Zona, n: Int): List<Pair<Muestrario.Punta, Int>> { val f = if (q.fin == 0) n else q.fin; return listOf(Muestrario.Punta.INICIO to q.inicio, Muestrario.Punta.FIN to f) + if (q.bucle == 0) emptyList() else listOf(Muestrario.Punta.BUCLE_A to q.bucleA, Muestrario.Punta.BUCLE_B to if (q.bucleB == 0) f else q.bucleB) }
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = tr("Onda de la grabación: arrastra sus puntos") }
        .pointerInput(Unit) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (ev.type == PointerEventType.Scroll) { val c = ev.changes[0]; val d = c.scrollDelta; if (abs(d.x) > abs(d.y)) u.correr(d.x * .06f) else u.acercar(if (d.y < 0) 1.25f else .8f, c.position.x / size.width); c.consume() } } } }
        .pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val n = u.zona?.let { u.entera(it.audio)?.cuadros } ?: return@awaitEachGesture; val (a, b) = u.rango() ?: return@awaitEachGesture
                fun x(f: Int) = (f - a).toFloat() / (b - a) * size.width
                val arriba = d.position.y < size.height / 2
                // El que está más cerca del dedo. Las banderas del bucle están abajo, y las otras arriba.
                val cual = puntos(u.zona!!, n).map { (p, f) -> Triple(p, f, abs(x(f).coerceIn(0f, size.width.toFloat()) - d.position.x) + if (arriba == (p == Muestrario.Punta.INICIO || p == Muestrario.Punta.FIN)) 0f else 14.dp.toPx()) }.filter { it.third < 30.dp.toPx() }.minByOrNull { it.third }
                var mueve = false
                while (true) {
                    val ev = awaitPointerEvent(); val abajo = ev.changes.filter { it.pressed }; if (abajo.isEmpty()) break
                    if (cual != null) {
                        val c = ev.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break
                        val dx = c.position.x - d.position.x; if (!mueve && abs(dx) > 3.dp.toPx()) { mueve = true; e.marcar() }
                        if (mueve) { u.punto(cual.first, cual.second + (dx / size.width * (b - a)).roundToInt(), n); e.pantalla = u.donde(cual.first) }
                    } else {
                        val k = ev.calculateZoom(); val p = ev.calculatePan().x
                        if (k != 1f) u.acercar(k, (ev.calculateCentroid(true).x / size.width).coerceIn(0f, 1f)); if (p != 0f) u.correr(-p / size.width)
                    }
                    ev.changes.forEach { it.consume() }
                }
                e.soltarPerilla()
            }
        }) {
        val (a, b) = r ?: return@Canvas; val n = u.entera(z.audio)?.cuadros ?: return@Canvas; val w = size.width; val h = size.height; val q = 1.dp.toPx()
        fun x(f: Int) = (f - a).toFloat() / (b - a) * w
        val l = puntos(z, n); val ini = l[0].second; val fin = l[1].second
        if (z.bucle != 0) drawRect(C.ambar.copy(alpha = .13f), Offset(x(l[2].second), 0f), Size(x(l[3].second) - x(l[2].second), h))
        u.vistazo(z.audio, a, b)?.let { onda(it, a, b, color, C.lila, ini, fin) }
        drawLine(C.lila.copy(alpha = .25f), Offset(0f, h / 2), Offset(w, h / 2), q)
        l.forEach { (p, f) ->
            val v = x(f); if (v < -1 || v > w + 1) return@forEach
            val izquierda = p == Muestrario.Punta.INICIO || p == Muestrario.Punta.BUCLE_A; val recorte = p == Muestrario.Punta.INICIO || p == Muestrario.Punta.FIN; val c = if (recorte) C.calipso else C.ambar
            val x0 = v.coerceIn(q, w - q); drawLine(c, Offset(x0, 0f), Offset(x0, h), 2 * q)
            // La bandera queda del lado que sí suena.
            val bw = 22 * q; val yy = if (recorte) 0f else h - 26 * q; val xx = if (izquierda) x0 else x0 - bw
            drawRoundRect(c, Offset(xx, yy), Size(bw, 26 * q), CornerRadius(4 * q))
            val m = medidor.measure(if (recorte) (if (izquierda) "[" else "]") else (if (izquierda) "A" else "B"), TextStyle(C.fondo, 14.sp, FontWeight.Bold, fontFamily = letra)); drawText(m, topLeft = Offset(xx + (bw - m.size.width) / 2, yy + (26 * q - m.size.height) / 2))
        }
        if (u.cerca) { val (ta, tb) = u.nota(z, n); val t = (tb - ta).toFloat(); drawRoundRect(C.activo, Offset(0f, h - 3 * q), Size(w, 3 * q)); drawRoundRect(C.calipso, Offset((a - ta) / t * w, h - 3 * q), Size((b - a) / t * w, 3 * q)) }
    }
    if (u.pensando) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).background(C.tecla, RoundedCornerShape(14.dp)).padding(14.dp, 5.dp)) { Texto("Escuchando…", 14.sp, C.ambar, FontWeight.SemiBold) }
    if (r == null) Texto("Cargando…", 15.sp, C.lila, modifier = Modifier.align(Alignment.Center))
    else Row(Modifier.align(Alignment.TopCenter).padding(top = 5.dp).height(36.dp), Arrangement.spacedBy(5.dp)) {
        Cuadrado("M5 12h14", "Alejar", 40.dp) { u.acercar(.5f) }; Cuadrado("M12 5v14M5 12h14", "Acercar", 40.dp) { u.acercar(2f, .5f) }
    }
}

/** Qué teclas y con qué fuerza toca cada grabación. Se eligen tocándolas; la elegida se mueve y se estira. */
@Composable
private fun Mapa(e: Estudio, color: Color, modifier: Modifier) {
    val u = e.muestras; val medidor = rememberTextMeasurer(); val letra = LocalLetras.current.normal
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(C.fondo).semantics { contentDescription = tr("Teclas y fuerza de cada grabación") }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); val z = u.zona ?: return@awaitEachGesture
            val piano = 12.dp.toPx(); val alto = size.height - piano; val k = size.width / (HASTA - DESDE + 1f); val cerca = 12.dp.toPx()
            val xa = (z.desde - DESDE).coerceAtLeast(0) * k; val xb = (min(z.hasta, HASTA) - DESDE + 1) * k; val ya = (1 - z.fuerte / 127f) * alto; val yb = (1 - (z.suave - 1) / 127f) * alto; val x = d.position.x; val y = d.position.y
            val enX = x in xa - cerca..xb + cerca; val enY = y in ya - cerca..yb + cerca
            // Una muy angosta se puede mover igual: los bordes no le quitan más de un tercio.
            val orillaX = min(cerca, (xb - xa) / 3); val orillaY = min(cerca, (yb - ya) / 3)
            val borde = if (!enX || !enY) null else if (x < xa + orillaX) Muestrario.Borde.IZQUIERDA else if (x > xb - orillaX) Muestrario.Borde.DERECHA else if ((y < ya + orillaY && z.fuerte < 127) || y < ya + orillaY * .6f) Muestrario.Borde.ARRIBA else if ((y > yb - orillaY && z.suave > 1) || (y > yb - orillaY * .6f && y < alto)) Muestrario.Borde.ABAJO else Muestrario.Borde.TODA
            var mueve = false
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) { if (!mueve) u.elegirEn((DESDE + x / k).toInt().coerceIn(0, 127), ((1 - y / alto) * 127).roundToInt().coerceIn(1, 127)); break }
                val dx = c.position.x - x; val dy = c.position.y - y
                if (!mueve && (abs(dx) > 5.dp.toPx() || abs(dy) > 5.dp.toPx())) { mueve = true; if (borde != null) e.marcar() }
                if (mueve && borde != null) { u.borde(borde, z, (dx / k).roundToInt(), (-dy / alto * 127).roundToInt()); u.zona?.let { q -> e.pantalla = if (borde == Muestrario.Borde.ARRIBA || borde == Muestrario.Borde.ABAJO) tr("Fuerza de {0} a {1}", q.suave, q.fuerte) else tr("De {0} a {1}", nombreNota(q.desde), nombreNota(q.hasta)) } }
                c.consume()
            }
            e.soltarPerilla()
        }
    }) {
        val q = 1.dp.toPx(); val piano = 12 * q; val alto = size.height - piano; val k = size.width / (HASTA - DESDE + 1f); val todas = u.todas; val elegida = u.lugares.getOrNull(u.cual)
        fun caja(z: Zona) = Offset((z.desde - DESDE).coerceAtLeast(0) * k, (1 - z.fuerte / 127f) * alto).let { o -> o to Size(((min(z.hasta, HASTA) - DESDE + 1) * k - o.x).coerceAtLeast(q), (1 - (z.suave - 1) / 127f) * alto - o.y) }
        todas.forEachIndexed { i, z -> if (i != elegida) { val (o, t) = caja(z); drawRect(color.copy(alpha = .22f), o, t); drawRect(C.fondo, o, t, style = Stroke(q)) } }
        todas.getOrNull(elegida ?: -1)?.let { z ->
            val (o, t) = caja(z); drawRect(color.copy(alpha = .75f), o, t); drawRect(C.claro, o, t, style = Stroke(1.5f * q))
            val m = medidor.measure(nombreNota(z.raiz), TextStyle(C.fondo, 12.sp, FontWeight.Bold, fontFamily = letra)); if (t.width > m.size.width + 6 * q && t.height > m.size.height) drawText(m, topLeft = Offset(o.x + (t.width - m.size.width) / 2, o.y + (t.height - m.size.height) / 2))
        }
        for (n in DESDE..HASTA) {
            val x = (n - DESDE) * k; val suena = n in e.teclas
            drawRect(if (suena) C.calipso else if (n == todas.getOrNull(elegida ?: -1)?.raiz) C.ambar else if (esNegra(n)) Color(0xFF241F52) else Color(0xFFB7B1E6), Offset(x, alto + q), Size(k - .5f * q, piano - q))
        }
    }
}
private const val DESDE = 24; private const val HASTA = 108

/** Tus grabaciones: elegir una, importar otras o grabar con el micrófono. */
@Composable
internal fun Grabaciones(e: Estudio) = Placa(e.pista.tipo.placa) {
    val u = e.muestras; val color = e.pista.tipo.color; val van = u.grabando
    Cabecera(e, "Sonidos", "Tus grabaciones", if (e.pista.tipo == Tipo.PULSO) tr("Toca una para usarla en {0}", tr(e.pista.golpes[u.golpe])) else if (e.pista.tipo == Tipo.CINTA) "Toca una para agregarla a Cinta" else if (e.pista.tipo == Tipo.VERBO) "Toca una para que Verbo cante con ella" else "Toca una para hacer un instrumento") { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { if (van != null) u.grabar() else e.vista = Vista.MAQUINA } }
    if (van != null) Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(MARCO), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Texto("${(van / 60).toInt()}:${((van % 60).toInt()).toString().padStart(2, '0')}", 40.sp, C.claro, FontWeight.Bold, Ancho.ANCHA)
        Box(Modifier.width(420.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo)) { Box(Modifier.fillMaxHeight().fillMaxWidth(sqrt(u.nivel).coerceIn(0f, 1f)).background(Brush.horizontalGradient(listOf(C.acida, if (u.nivel > .95f) C.rojo else C.claro)))) }
        Texto(if (u.nivel > .95f) "Muy fuerte: aléjate un poco" else "Grabando con el micrófono", 16.sp, if (u.nivel > .95f) C.rojo else C.lila)
    }
    else if (u.guardadas.isEmpty()) Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icono(CASETE, color, Modifier.size(52.dp), 1.6f)
        Texto("Importa un sonido o graba tu voz, y tócalo con el teclado.", 18.sp, C.claro, FontWeight.SemiBold)
        Texto("Sirven WAV, FLAC, MP3, OGG y AIFF, e instrumentos SFZ con sus sonidos o en un ZIP.", 14.sp, C.lila, alinear = TextAlign.Center, lineas = 2)
    }
    else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().weight(1f), rejilla(e, "sonidos"), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(u.guardadas, key = { it.audio }) { g ->
            Row(Modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(C.tecla).tocable(tr("Usar {0}", g.nombre)) { u.usar(g) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Texto(g.nombre, 16.sp, C.claro, FontWeight.SemiBold); Texto("${(g.segundos * 10).roundToInt() / 10f} s  ·  ${if (g.bytes >= 1_000_000) "${g.bytes / 100_000 / 10f} MB" else "${max(1, g.bytes / 1000)} KB"}", 12.sp, C.lila) }
                Box(Modifier.size(48.dp, 60.dp).tocable(tr("Borrar {0}", g.nombre)) { u.borrar(g) }, Alignment.Center) { Icono(BASURERO, C.lila, Modifier.size(20.dp)) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(54.dp), Arrangement.spacedBy(8.dp)) {
        if (van == null) BotonConDibujo("Importar sonidos", "M12 3v12M7 10l5 5 5-5M4 19h16", color, true) { e.importar() }
        BotonConDibujo(if (van == null) "Grabar con el micrófono" else "Terminar", if (van == null) MICROFONO else "M7 7h10v10H7z", if (van == null) color else C.rojo, van != null) { u.grabar() }
    }
}

@Composable
private fun RowScope.BotonConDibujo(t: String, d: String, color: Color, encendido: Boolean, accion: () -> Unit) = Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(if (encendido) color else C.tecla).tocable(accion = accion), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    val c = if (encendido) C.fondo else C.claro; Icono(d, c, Modifier.size(22.dp), 2.2f); Texto(t, 16.sp, c, FontWeight.SemiBold)
}

/** El botón de Pulso que abre los sonidos de sus golpes. */
@Composable
internal fun BotonDeGolpes(e: Estudio) = Box(Modifier.width(46.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if (e.pista.grabaciones != null) Tipo.PULSO.color else C.tecla).tocable("Sonidos de los golpes") { e.muestras.editar(true, 0) }, Alignment.Center) { Icono(CASETE, if (e.pista.grabaciones != null) C.fondo else C.claro, Modifier.size(24.dp)) }
