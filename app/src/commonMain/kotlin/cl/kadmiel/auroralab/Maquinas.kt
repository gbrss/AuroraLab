package cl.kadmiel.auroralab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Lo que comparten todas: encabezado, perillas de 152 unidades de alto, patrones y teclado. */
@Composable
internal fun Cuerpo(e: Estudio, t: Tipo, abajo: (@Composable ColumnScope.() -> Unit)? = null, perillas: @Composable RowScope.() -> Unit) = Placa(t.placa) {
    Encabezado(e)
    Row(Modifier.fillMaxWidth().height(152.dp), Arrangement.spacedBy(5.dp), content = perillas)
    if (abajo != null) abajo() else { FilaPatrones(e, Modifier.fillMaxWidth().height(46.dp)); Teclado(e, Modifier.fillMaxWidth().weight(1f)) }
}

/** Un cuadro con dos filas de perillas; cada par de la lista es una columna. */
@Composable
internal fun Grupo(e: Estudio, titulo: String, color: Color, vararg pares: Int, paso: Dp = 58.dp, tam: Dp = 46.dp, nombre: (Par) -> String = { it.nombre }) {
    val a = e.pista.tipo.params
    Seccion(titulo, Modifier.width(paso * ((pares.size + 1) / 2) + 8.dp).fillMaxHeight()) {
        Row { for (k in pares.indices step 2) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { for (j in k..minOf(k + 1, pares.lastIndex)) Perilla(e, e.p.sel, a[pares[j]], tam, paso, color, nombre(a[pares[j]]), if (e.pista.tipo == Tipo.COBRE && pares[j] < 16) titulo else "") } }
    }
}

@Composable
internal fun Volumen(e: Estudio, i: Int, vararg otras: Int) = Seccion("Salida", Modifier.width(66.dp).fillMaxHeight()) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { otras.forEach { Perilla(e, e.p.sel, e.pista.tipo.params[it], color = e.pista.tipo.color) }; if (otras.isEmpty()) Perilla(e, e.p.sel, e.pista.tipo.params[i], 54.dp, 62.dp, C.calipso) else Perilla(e, e.p.sel, e.pista.tipo.params[i], color = C.calipso) }
}

@Composable
private fun Curvas(e: Estudio, vararg i: Int) = Seccion("Forma", Modifier.width((i.size * 43 + 6).dp).fillMaxHeight()) {
    Row { for (k in i) Column(Modifier.width(43.dp), horizontalAlignment = Alignment.CenterHorizontally) { Deslizador(e, e.p.sel, e.pista.tipo.params[k], 104.dp, e.pista.tipo.color, 38.dp); Texto(e.pista.tipo.params[k].nombre, 12.sp, C.rotulo, ancho = Ancho.ANGOSTA) } }
}

@Composable
internal fun Cobre(e: Estudio) = Cuerpo(e, Tipo.COBRE) {
    val c = Tipo.COBRE.color; val v = e.pista.valores
    for (o in 0..3) Seccion(tr("Operador {0}", o + 1), Modifier.weight(1f).fillMaxHeight()) {
        val grupo = tr("Operador {0}", o + 1); val a = Tipo.COBRE.params
        // Los que se oyen van encendidos; los demás le dan forma al que tienen delante.
        val color = if (CONEXIONES[(v[Co.CONEXION] * 7).roundToInt()].suena shr o and 1 == 1) c else C.indigo
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row { Perilla(e, e.p.sel, a[o * 4], 40.dp, 46.dp, color, "×" + RELACIONES[(e.vivo(e.p.sel, o * 4) * 15).roundToInt()], grupo + " " + tr("Relación")); Perilla(e, e.p.sel, a[o * 4 + 1], 40.dp, 46.dp, color, grupo = grupo) }
            Row { Perilla(e, e.p.sel, a[o * 4 + 2], 40.dp, 46.dp, color, grupo = grupo); Perilla(e, e.p.sel, a[o * 4 + 3], 40.dp, 46.dp, color, grupo = grupo) }
        }
    }
    Seccion("Conexión", Modifier.width(80.dp).fillMaxHeight()) { Conexiones(e) }
    Grupo(e, "Movimiento", c, Co.ATAQUE, Co.SOLTAR, Co.RETORNO, Co.VAIVEN, paso = 50.dp, tam = 42.dp)
    Volumen(e, Co.VOLUMEN, Co.ANCHURA)
}

/** El dibujo de quién modula a quién. Tocarlo pasa a la siguiente. */
@Composable
private fun Conexiones(e: Estudio) {
    val k = (e.vivo(e.p.sel, Co.CONEXION) * 7).roundToInt(); val x = CONEXIONES[k]; val medidor = rememberTextMeasurer(); val letra = LocalLetras.current.normal
    Canvas(Modifier.size(70.dp, 118.dp).clip(RoundedCornerShape(8.dp)).background(C.fondo).tocable(tr("Conexión {0}, cambiar", k + 1)) { if (e.asignando) e.esperar(e.p.sel, Co.CONEXION) else { e.marcar(); e.param(e.p.sel, Tipo.COBRE.params[Co.CONEXION], (k + 1) % 8 / 7f); e.pantalla = null } }) {
        val u = 1.dp.toPx()
        // Altura de cada operador: uno más que el más alto de los que modula.
        val alto = IntArray(4); for (o in 0..3) for (m in o + 1..3) if (x.entra[o] shr m and 1 == 1) alto[m] = maxOf(alto[m], alto[o] + 1)
        val lugar = Array(4) { Offset.Zero }; val base = size.height / 2 + alto.max() * 12.5f * u - 4 * u
        for (h in 0..3) { val l = (0..3).filter { alto[it] == h }; l.forEachIndexed { j, o -> lugar[o] = Offset(size.width * (j + 1) / (l.size + 1), base - h * 25 * u) } }
        for (o in 0..3) for (m in o + 1..3) if (x.entra[o] shr m and 1 == 1) drawLine(C.lila, lugar[m], lugar[o], 2 * u, StrokeCap.Round)
        for (o in 0..3) {
            val si = x.suena shr o and 1 == 1; val p = lugar[o]; val w = if (x.suena == 15) 14 * u else 18 * u
            if (si) drawLine(Tipo.COBRE.color, p, Offset(p.x, p.y + 17 * u), 2 * u, StrokeCap.Round)
            drawRoundRect(if (si) Tipo.COBRE.color else C.activo, Offset(p.x - w / 2, p.y - 9 * u), Size(w, 18 * u), CornerRadius(5 * u))
            val t = medidor.measure("${o + 1}", TextStyle(if (si) C.fondo else C.claro, 11.sp, FontWeight.Bold, fontFamily = letra)); drawText(t, topLeft = p - Offset(t.size.width / 2f, t.size.height / 2f))
        }
    }
}

@Composable
internal fun Giro(e: Estudio) = Cuerpo(e, Tipo.GIRO) {
    val c = Tipo.GIRO.color
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(Color(0x6B040309)).padding(8.dp, 5.dp, 8.dp, 5.dp), Arrangement.spacedBy(3.dp)) {
        Texto("Barras", 12.sp, C.lila, FontWeight.SemiBold); Barras(e, 9, Modifier.fillMaxWidth().weight(1f), BARRAS)
    }
    Grupo(e, "Golpe", c, Gi.PERCUSION, Gi.CAIDA, Gi.CLIC, Gi.SAT)
    Grupo(e, "Parlante", c, Gi.VELOCIDAD, Gi.FONDO, Gi.VIBRATO)
    Volumen(e, Gi.VOLUMEN)
}

@Composable
internal fun Fibra(e: Estudio, tiempo: () -> Float) = Cuerpo(e, Tipo.FIBRA) {
    val c = Tipo.FIBRA.color
    Aurora(e, tiempo, Modifier.weight(1f).fillMaxHeight())
    Grupo(e, "Púa", c, Fi.PUA, Fi.POSICION, Fi.ARCO, Fi.VAIVEN)
    Grupo(e, "Timbre", c, Fi.DURACION, Fi.SOLTAR, Fi.BRILLO, Fi.RIGIDEZ, Fi.DESAFINAR, Fi.CUERPO)
    Volumen(e, Fi.VOLUMEN, Fi.ANCHURA)
}

@Composable
internal fun Marea(e: Estudio) = Cuerpo(e, Tipo.MAREA) {
    val c = Tipo.MAREA.color; val a = Tipo.MAREA.params
    Seccion("Sierras", Modifier.weight(1f).fillMaxHeight()) {
        Row { for (k in listOf(Mr.DENSIDAD to Mr.LADOS, Mr.ANCHURA to Mr.DESLIZAR, Mr.SUB to Mr.RUIDO)) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, e.p.sel, a[k.first], ancho = 54.dp, color = c); Perilla(e, e.p.sel, a[k.second], ancho = 54.dp, color = c) } }
    }
    Seccion("Filtro", Modifier.width(166.dp).fillMaxHeight()) {
        Row(verticalAlignment = Alignment.CenterVertically) { Perilla(e, e.p.sel, a[Mr.CORTE], 88.dp, 94.dp, c); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Perilla(e, e.p.sel, a[Mr.RESO], ancho = 64.dp, color = c); Perilla(e, e.p.sel, a[Mr.ENV], ancho = 64.dp, color = c) } }
    }
    Curvas(e, Mr.ATAQUE, Mr.CAIDA, Mr.SOSTEN, Mr.SOLTAR)
    Grupo(e, "Vaivén", c, Mr.RITMO, Mr.FONDO, paso = 54.dp)
    Volumen(e, Mr.VOLUMEN)
}

@Composable
internal fun Pixel(e: Estudio) = Cuerpo(e, Tipo.PIXEL, if (e.editandoFormula) ({ EditorFormulas(e) }) else null) {
    val c = Tipo.PIXEL.color; val f = e.pista.formulas ?: ("" to "")
    Seccion("Fórmulas", Modifier.weight(1f).fillMaxHeight()) {
        Column(Modifier.fillMaxHeight().padding(8.dp, 4.dp, 8.dp, 8.dp), Arrangement.spacedBy(6.dp)) {
            listOf(f.first, f.second).forEachIndexed { k, t ->
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(C.fondo).then(if (e.editandoFormula) Modifier.border(1.5.dp, c, RoundedCornerShape(8.dp)) else Modifier).tocable(tr("Fórmula {0}, editar", k + 1)) { e.editandoFormula = !e.editandoFormula }.padding(horizontal = 9.dp), Alignment.CenterStart) {
                    androidx.compose.foundation.text.BasicText(t, style = TextStyle(c, 13.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp), maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
    Grupo(e, "Variables", c, Px.A, Px.B, Px.C, Px.MEZCLA, paso = 50.dp, tam = 42.dp)
    Grupo(e, "Grano", c, Px.RESOLUCION, Px.MUESTREO)
    Grupo(e, "Tono", c, Px.BARRIDO, Px.BARRIDO_TIEMPO, Px.ARPEGIO, Px.ARPEGIO_RITMO, paso = 52.dp, tam = 44.dp)
    Curvas(e, Px.ATAQUE, Px.CAIDA, Px.SOSTEN, Px.SOLTAR)
    Volumen(e, Px.VOLUMEN)
}

private val IDEAS = listOf("t", "t&128?255:0", "t<a?255:0", "sin(t)", "t&t>>3", "t*(1+(t>>12&3))", "(t^t>>4)&255-b", "rnd(t>>(c>>5))", "sin(t)+sin(t*3)>>1", "(t>>13&1?t*2:t)&128?255:0")

/** Dos líneas para escribir y varias ideas para partir. Lo que se entiende suena de inmediato. */
@Composable
private fun ColumnScope.EditorFormulas(e: Estudio) {
    val foco = LocalFocusManager.current; var cual by remember { mutableIntStateOf(0) }
    var textos by remember(e.p.sel, e.pista.preset) { mutableStateOf(e.pista.formulas?.toList() ?: listOf("t", "t")) }
    fun pon(k: Int, t: String) { textos = textos.toMutableList().also { it[k] = t.filter { c -> c in ' '..'~' }.take(200) }; e.ponerFormulas(textos[0], textos[1]) }
    // Al deshacer o cambiar de preset, el texto vuelve a ser el que suena.
    val suena = e.pista.formulas
    LaunchedEffect(suena) { val f = e.pista.formulas; if (f != null && e.errorFormula == null) textos = f.toList() }   // la de ahora, no la de este cuadro
    for (k in 0..1) Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(9.dp)).background(C.fondo).then(if (cual == k) Modifier.border(1.5.dp, if (e.errorFormula?.first == k) C.rojo else Tipo.PIXEL.color, RoundedCornerShape(9.dp)) else Modifier).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Texto("${k + 1}", 16.sp, C.lila, FontWeight.Bold, modifier = Modifier.width(24.dp))
        BasicTextField(textos[k], { pon(k, it) }, Modifier.weight(1f).onFocusChanged { if (it.isFocused) cual = k }.semantics { contentDescription = tr("Fórmula {0}", k + 1) }, singleLine = true, textStyle = TextStyle(C.claro, 17.sp, fontFamily = FontFamily.Monospace), cursorBrush = SolidColor(Tipo.PIXEL.color))
        if (e.errorFormula?.first == k) Texto(tr("Revisa desde la letra {0}", e.errorFormula!!.second + 1), 14.sp, C.rojo, FontWeight.SemiBold)
    }
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            IDEAS.forEach { t -> Box(Modifier.fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(C.tecla).tocable(tr("Usar {0}", t)) { pon(cual, t) }.padding(horizontal = 13.dp), Alignment.Center) { androidx.compose.foundation.text.BasicText(t, style = TextStyle(C.claro, 14.sp, fontFamily = FontFamily.Monospace), maxLines = 1) } }
        }
        Boton("Listo", Modifier.width(84.dp).fillMaxHeight(), true, Tipo.PIXEL.color, 15.sp) { foco.clearFocus(); e.editandoFormula = false }
    }
    Texto("t avanza 256 pasos por cada vuelta de la nota. a, b y c son las perillas, n es la nota. Sirven + - * / % & | ^ << >> < > == ? : ! ~ sin( ) rnd( )", 13.sp, C.lila, lineas = 2)
}
