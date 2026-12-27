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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

private fun ImageBitmap.a(w: Int, h: Int): ImageBitmap {
    val d = ImageBitmap(w, h)
    androidx.compose.ui.graphics.Canvas(d).drawImageRect(this, IntOffset.Zero, IntSize(width, height), IntOffset.Zero, IntSize(w, h), Paint().apply { filterQuality = FilterQuality.Medium })
    return d
}

/** Achica la foto de a mitades y la vuelve a agrandar: se desenfoca igual en cualquier teléfono, y al instante. */
private fun ImageBitmap.desenfocada(cuanto: Float): ImageBitmap {
    if (cuanto < .02f) return this
    val meta = (360 * (1 - cuanto) * (1 - cuanto) + 12).roundToInt(); val alto = height.toFloat() / width
    var x = this
    while (x.width / 2 >= meta) x = x.a(x.width / 2, max(2, (x.width / 2 * alto).roundToInt()))
    while (x.width < 480) x = x.a(x.width * 2, max(2, (x.width * 2 * alto).roundToInt()))
    return x
}

/** La foto de fondo, detrás de todo. */
@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun Foto(e: Estudio) {
    val b = e.skins.foto ?: return; val s = e.skins.actual
    val limpia = remember(b) { runCatching { b.decodeToImageBitmap() }.getOrNull() } ?: return
    LaunchedEffect(limpia, e.skins.editando) { if (e.skins.editando) e.skins.colores = IntArray(48 * 27).also { limpia.a(48, 27).readPixels(it) } }
    val nivel = (s.desenfoque * 25).roundToInt() / 25f
    val x = remember(limpia, nivel) { limpia.desenfocada(nivel) }
    Canvas(Modifier.fillMaxSize()) {
        val k = max(size.width / x.width, size.height / x.height); val w = (size.width / k).roundToInt().coerceIn(1, x.width); val h = (size.height / k).roundToInt().coerceIn(1, x.height)
        drawImage(x, IntOffset((x.width - w) / 2, (x.height - h) / 2), IntSize(w, h), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        drawRect(C.fondo, alpha = s.sombra.coerceIn(.3f, .95f))
    }
}

/** La pantalla de una máquina en chico, pintada con una skin aunque no sea la que se usa. */
@Composable
internal fun Miniatura(s: Skin, modifier: Modifier) { val q = remember(s) { Tinte(s) }; Canvas(modifier) { miniatura(q) } }

private fun DrawScope.miniatura(q: Tinte) {
    val u = size.width / 200; val alto = size.height
    fun c(x: Long) = Color(q.pinta(x.toInt()))
    fun t(x: Long) = Color(q.tecla(x.toInt()))
    fun caja(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float = 3f) = drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
    drawRect(Brush.linearGradient(listOf(c(0xFF123C46), c(0xFF0A1424)))); drawRect(Color(q.riel), Offset.Zero, Size(22 * u, alto)); drawRect(Color(q.riel), Offset(178 * u, 0f), Size(22 * u, alto))
    val a = alto / u
    listOf(0xFF2DD4BF, 0xFFA855F7, 0xFF7C86FF, 0xFFE667DC, 0xFFF2A26B, 0xFF9FE36B).forEachIndexed { i, x -> val y = 3 + i * 15f
        if (y + 13 < a) { caja(if (i == 0) Color(q.activo) else c(listOf(0L, 0xFF3B1C6B, 0xFF27307F, 0xFF5E2260, 0xFF63361F, 0xFF24502B)[i]), 3f, y, 16f, 12f); if (i == 0) drawRoundRect(Color(q.calipso), Offset(3 * u, y * u), Size(16 * u, 12 * u), CornerRadius(3 * u), Stroke(u)); caja(Color(q.maquina(x.toInt())), 5.5f, y + 8, 8f, 1.6f, .8f) } }
    caja(Color(q.acida), 181f, 3f, 16f, 16f, 4f); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(186.5f * u, 7 * u); lineTo(193 * u, 11 * u); lineTo(186.5f * u, 15 * u); close() }, Color(q.fondo))
    caja(Color(q.tecla), 181f, 21f, 16f, 11f); drawCircle(Color(q.rojo), 2.8f * u, Offset(189 * u, 26.5f * u)); caja(Color(q.calipso), 181f, 34f, 16f, 9f)
    // Título, presets y tres perillas.
    caja(Color(q.claro), 27f, 5f, 24f, 4.5f, 1f); caja(Color(q.lila), 27f, 11.5f, 16f, 2f, 1f); caja(Color(q.fondo), 57f, 4f, 84f, 11f); caja(Color(q.calipso), 86f, 8f, 26f, 3f, 1f); caja(Color(q.tecla), 144f, 4f, 13f, 11f); caja(Color(q.tecla), 160f, 4f, 13f, 11f)
    caja(c(0x6B040309), 27f, 19f, 146f, 32f, 4f)
    listOf(.3f to 34f, .62f to 68f, .8f to 102f, .45f to 136f).forEach { (v, x) -> translate(x * u, 20 * u) { val d = drawContext.size; drawContext.size = Size(29 * u, 29 * u); cara(v, Color(q.acida), false, false, q); drawContext.size = d } }
    for (i in 0..7) caja(if (i == 0) Color(q.acida) else Color(q.tecla), 27 + i * 14f, 54f, 12.5f, 10f); caja(Color(q.acida), 142f, 54f, 31f, 10f)
    // El piano.
    val y = 67f; val h = a - y - 3
    caja(t(0xFF040309), 27f, y, 146f, h, 2f)
    for (i in 0..11) drawRoundRect(Brush.verticalGradient(listOf(t(0xFF9B94D2), t(0xFFDAD6F6), t(0xFFB7B1E6)), y * u, (y + h) * u), Offset((27 + i * 12.17f) * u, y * u), Size(11.6f * u, h * u), CornerRadius(2 * u))
    for (i in 0..10) if (i % 7 !in listOf(2, 6)) caja(t(0xFF1A1636), 27 + (i + 1) * 12.17f - 4, y, 7.6f, h * .58f, 1.5f)
}

@Composable
internal fun ElegirSkin(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    val s = e.skins
    Cabecera(e, "Skins", "Colores de la app", tr("En uso: {0}", tr(s.actual.nombre))) { Boton("Volver", Modifier.width(76.dp).fillMaxHeight(), tam = 15.sp) { e.vista = Vista.MENU } }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f), rejilla(e, "skins"), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Las propias primero, desde la última.
        items(s.propias.asReversed() + Skin.fabrica, key = { it.id }) { x ->
            val on = x.id == s.actual.id; val f = RoundedCornerShape(12.dp)
            Column(Modifier.clip(f).background(if (on) C.activo else C.tecla).then(if (on) Modifier.border(2.dp, C.calipso, f) else Modifier).tocable(tr("Skin {0}", tr(x.nombre))) { s.elegir(x) }.padding(6.dp)) {
                Miniatura(x, Modifier.fillMaxWidth().aspectRatio(2.12f).clip(RoundedCornerShape(8.dp)))
                Row(Modifier.fillMaxWidth().height(36.dp).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Texto(x.nombre, 16.sp, C.claro, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (x.propia) {
                        Box(Modifier.size(42.dp, 36.dp).tocable(tr("Editar {0}", x.nombre)) { s.editar(x) }, Alignment.Center) { Icono("M4 20h4L19 9l-4-4L4 16zM13 7l4 4", C.lila, Modifier.size(19.dp)) }
                        Box(Modifier.size(42.dp, 36.dp).tocable(tr("Borrar {0}", x.nombre)) { s.borrar(x) }, Alignment.Center) { Icono("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13", C.lila, Modifier.size(19.dp)) }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        Boton("Crear la mía", Modifier.weight(1.3f).fillMaxHeight(), true, C.acida, 16.sp) { s.editar() }
        Boton("Importar", m, tam = 15.sp) { e.importar() }
        Boton("Exportar", m, tam = 15.sp) { s.entregar(false) }
        if (e.comparte) Boton("Compartir", m, tam = 15.sp) { s.entregar(true) }
    }
}

/** Arrastrar por la superficie. Entrega de 0 a 1 en cada eje. */
private fun Modifier.arrastrar(clave: Any, cambia: (Float, Float) -> Unit) = pointerInput(clave) {
    awaitEachGesture {
        fun manda(p: Offset) = cambia((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
        val d = awaitFirstDown(); d.consume(); manda(d.position)
        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; manda(c.position); c.consume() }
    }
}

@Composable
private fun Regla(nombre: String, v: Float, cambia: (Float) -> Unit) = Row(Modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    val set by rememberUpdatedState(cambia); val n = tr(nombre)
    Texto(nombre, 14.sp, C.lila, modifier = Modifier.width(92.dp))
    Canvas(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = n; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); setProgress { set(it); true } }.arrastrar(nombre) { x, _ -> set(x) }) {
        val u = 1.dp.toPx(); val r = 9 * u; val y = size.height / 2; val x = r + (size.width - 2 * r) * v
        drawLine(C.fondo, Offset(r, y), Offset(size.width - r, y), 8 * u, StrokeCap.Round); drawLine(C.acida, Offset(r, y), Offset(x, y), 4 * u, StrokeCap.Round); drawCircle(C.claro, r, Offset(x, y))
    }
}

/** Matiz abajo; saturación y brillo en el cuadro. */
@Composable
private fun Selector(s: Skins, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val c = s.borrador?.colores?.get(s.cual) ?: 0
    // Un gris no tiene matiz: se recuerda el que había, para no perderlo al pasar por ahí.
    var matiz by remember(s.cual) { mutableStateOf(Lab.hsv(c)[0]) }
    val h = Lab.hsv(c); if (h[1] > .02f && h[2] > .02f && Lab.deHsv(matiz, h[1], h[2]) != c) matiz = h[0]
    Canvas(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).semantics { contentDescription = tr("Tono de {0}", tr(Skin.COLORES[s.cual])) }.arrastrar(s.cual) { x, y -> s.ponerColor(Lab.deHsv(matiz, x, 1 - y)) }) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color(-0x1000000 or Lab.deHsv(matiz, 1f, 1f))))); drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val p = Offset(h[1] * size.width, (1 - h[2]) * size.height); val u = 1.dp.toPx(); drawCircle(Color.Black, 11 * u, p, style = Stroke(4 * u)); drawCircle(Color.White, 11 * u, p, style = Stroke(2.4f * u))
    }
    Canvas(Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(9.dp)).semantics { contentDescription = tr("Matiz de {0}", tr(Skin.COLORES[s.cual])) }.arrastrar(s.cual) { x, _ ->
        matiz = x * 359.9f; val g = Lab.hsv(s.borrador?.colores?.get(s.cual) ?: 0); s.ponerColor(Lab.deHsv(matiz, g[1], g[2]))
    }) {
        drawRect(Brush.horizontalGradient((0..6).map { Color(-0x1000000 or Lab.deHsv(it * 60f % 360, 1f, 1f)) })); val u = 1.dp.toPx(); val x = (matiz / 360 * size.width).coerceIn(5 * u, size.width - 5 * u)
        drawRoundRect(Color.Black, Offset(x - 5 * u, 2 * u), Size(10 * u, size.height - 4 * u), CornerRadius(5 * u), Stroke(4 * u)); drawRoundRect(Color.White, Offset(x - 5 * u, 2 * u), Size(10 * u, size.height - 4 * u), CornerRadius(5 * u), Stroke(2.4f * u))
    }
}

/** Hacer una skin. Todo cambia al instante, en la muestra y en la app entera. */
@Composable
internal fun EditorDeSkin(e: Estudio) = Placa(listOf(T(0xFF211C58), T(0xFF0B0920))) {
    val k = e.skins; val s = k.borrador ?: return@Placa; val foco = LocalFocusManager.current
    var nombre by remember(s.id) { mutableStateOf(s.nombre) }
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(C.fondo).padding(horizontal = 14.dp), Alignment.CenterStart) {
            if (nombre.isEmpty()) Texto("Nombre de tu skin", 16.sp, C.apagado)
            BasicTextField(nombre, { nombre = it.take(24) }, Modifier.fillMaxWidth().escribe(e).semantics { contentDescription = tr("Nombre de la skin") }, singleLine = true, textStyle = TextStyle(C.claro, 18.sp, FontWeight.SemiBold, fontFamily = LocalLetras.current.normal), cursorBrush = SolidColor(C.calipso))
        }
        Boton("Guardar", Modifier.width(104.dp).fillMaxHeight(), true, C.acida, 15.sp) { foco.clearFocus(); k.guardar(nombre) }
        // Con colores que no se leen, este botón y el aviso se tienen que ver igual.
        Box(Modifier.width(96.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Color(0xFF101014)).border(1.dp, Color(0xFF8A8A94), RoundedCornerShape(8.dp)).tocable("Cancelar") { foco.clearFocus(); k.cancelar() }, Alignment.Center) { Texto("Cancelar", 15.sp, Color.White, FontWeight.SemiBold) }
    }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(.92f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
            Miniatura(s, Modifier.fillMaxWidth().aspectRatio(2.12f).clip(RoundedCornerShape(10.dp)).border(1.dp, C.activo, RoundedCornerShape(10.dp)))
            Skin.COLORES.forEachIndexed { i, n ->
                val on = i == k.cual; val f = RoundedCornerShape(9.dp)
                Row(Modifier.fillMaxWidth().weight(1f).clip(f).background(if (on) C.activo else C.tecla).then(if (on) Modifier.border(2.dp, C.calipso, f) else Modifier).tocable(tr("Elegir {0}", tr(n))) { k.cual = i }.padding(horizontal = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(-0x1000000 or s.colores[i])).border(1.5.dp, C.claro, CircleShape))
                    Texto(n, 16.sp, C.claro, FontWeight.SemiBold, Ancho.ANGOSTA, modifier = Modifier.weight(1f)); Texto(Lab.hex(s.colores[i]), 12.sp, C.lila, ancho = Ancho.ANGOSTA)
                }
            }
        }
        Selector(k, Modifier.weight(1.05f).fillMaxHeight())
        Cuadro("Perillas", Modifier.weight(1.1f)) {
            Row(Modifier.fillMaxWidth().height(78.dp), Arrangement.spacedBy(6.dp)) {
                Skin.PERILLAS.forEachIndexed { i, n -> val on = s.perillas == i; val f = RoundedCornerShape(9.dp); val q = remember(s, i) { Tinte(s.copy(perillas = i)) }
                    Column(Modifier.weight(1f).fillMaxHeight().clip(f).background(if (on) C.activo else C.tecla).then(if (on) Modifier.border(2.dp, C.calipso, f) else Modifier).tocable(tr("Perillas: {0}", tr(n))) { k.cambiar(s.copy(perillas = i)) }, Arrangement.Center, Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(46.dp, 43.dp)) { cara(.68f, C.acida, false, false, q) }; Texto(n, 12.sp, C.claro, ancho = Ancho.ANGOSTA)
                    }
                }
            }
            Texto("Foto de fondo", 16.sp, C.claro, FontWeight.Bold)
            Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
                Boton(if (s.imagen.isEmpty()) "Elegir una foto" else "Cambiar", Modifier.weight(1.3f).fillMaxHeight(), tam = 15.sp) { foco.clearFocus(); e.importar() }
                if (s.imagen.isNotEmpty()) Boton("Quitar", Modifier.weight(1f).fillMaxHeight(), tam = 15.sp) { k.quitarFoto() }
            }
            if (s.imagen.isEmpty()) Texto("Se guarda en tu equipo, y viaja con la skin si la compartes.", 13.sp, C.lila, lineas = 3) else {
                Regla("Oscurecer", (s.sombra - .3f) / .65f) { k.cambiar(s.copy(sombra = .3f + it * .65f)) }
                Regla("Desenfocar", s.desenfoque) { k.cambiar(s.copy(desenfoque = it)) }
                Boton("Usar los colores de la foto", Modifier.fillMaxWidth().height(44.dp), true, C.fucsia, 15.sp) { k.coloresDeLaFoto() }
            }
            Spacer(Modifier.weight(1f))
        }
    }
    val mal = s.ilegibles()
    if (mal.isNotEmpty()) Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFFFF1C9)).padding(start = 14.dp, end = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Texto(tr("Cuesta leer: {0}", mal.joinToString(", ") { tr(Skin.COLORES[it]) }), 15.sp, Color(0xFF2A1D00), FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Box(Modifier.width(118.dp).height(34.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF2A1D00)).tocable("Corregir") { k.corregir() }, Alignment.Center) { Texto("Corregir", 15.sp, Color.White, FontWeight.SemiBold) }
    }
}
