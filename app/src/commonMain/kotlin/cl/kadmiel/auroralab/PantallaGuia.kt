package cl.kadmiel.auroralab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Guia(e: Estudio, n: Int) = Box(Modifier.fillMaxSize().background(T(0x7A040309)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }, Alignment.BottomCenter) {
    val paso = PasoDeGuia.lista[n]; val ultimo = n == PasoDeGuia.lista.lastIndex
    Row(Modifier.padding(bottom = 18.dp).width(640.dp).shadow(18.dp, RoundedCornerShape(20.dp)).background(C.riel, RoundedCornerShape(20.dp)).border(1.dp, C.calipso, RoundedCornerShape(20.dp)).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(Brush.linearGradient(listOf(C.calipso, C.violeta, C.fucsia))), Alignment.Center) { Icono(paso.icono, C.fondo, Modifier.size(38.dp)) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Texto(paso.titulo, 21.sp, C.claro, FontWeight.Bold, Ancho.ANCHA)
            Texto(paso.texto, 15.sp, C.lila, lineas = 3)
            Row(Modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                PasoDeGuia.lista.indices.forEach { Box(Modifier.size(if (it == n) 10.dp else 7.dp).clip(CircleShape).background(if (it == n) C.calipso else C.activo)) }
                Spacer(Modifier.weight(1f))
                if (!ultimo) Boton("Saltar", Modifier.width(96.dp).height(42.dp), tam = 15.sp, etiqueta = "Saltar la guía") { e.cerrarGuia() }
                if (n > 0) Boton("Atrás", Modifier.width(88.dp).height(42.dp), tam = 15.sp) { e.verGuia(n - 1) }
                Boton(if (ultimo) "A crear" else "Siguiente", Modifier.width(116.dp).height(42.dp), true, C.acida, 15.sp) { if (ultimo) e.cerrarGuia() else e.verGuia(n + 1) }
            }
        }
    }
}
