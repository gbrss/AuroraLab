package cl.kadmiel.auroralab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Los siete acordes de la escala, uno por dedo. Se puede deslizar de uno a otro. */
@Composable
internal fun FilaAcordes(e: Estudio, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(5.dp)) {
    val color = e.pista.tipo.color; val pista = e.p.sel
    Boton(Acordes.CLASES[e.claseDeAcorde], Modifier.width(74.dp).fillMaxHeight(), tam = 14.sp, etiqueta = tr("Acordes: {0}, cambiar", tr(Acordes.CLASES[e.claseDeAcorde]))) { e.claseDeAcorde = (e.claseDeAcorde + 1) % Acordes.CLASES.size }
    Row(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = tr("Acordes con un dedo") }.pointerInput(pista) {
        awaitPointerEventScope {
            val dedos = HashMap<Long, Int>()
            try {
                while (true) {
                    val v = awaitPointerEvent(); if (v.changes.any { it.pressed && it.type == PointerType.Touch }) e.teclado.visibles = false
                    for (c in v.changes) {
                        val id = c.id.value; val antes = dedos[id]; val n = if (c.pressed) (c.position.x / size.width * 7).toInt().coerceIn(0, 6) else null
                        if (n != antes && (antes != null || !c.previousPressed)) {
                            if (antes != null) { dedos.remove(id); if (dedos.values.none { it == antes }) e.soltarAcorde(antes, pista) }
                            if (n != null) { if (dedos.values.none { it == n }) e.apretarAcorde(n, pista); dedos[id] = n }
                        }
                        c.consume()
                    }
                }
            } finally { dedos.values.toSet().forEach { e.soltarAcorde(it, pista) } }
        }
    }, Arrangement.spacedBy(5.dp)) {
        e.acordes.forEachIndexed { i, a -> val on = i in e.acordesAbajo
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(if (on) Brush.verticalGradient(listOf(C.claro, color)) else Brush.verticalGradient(listOf(color.copy(alpha = .34f), color.copy(alpha = .16f)))), Alignment.Center) { Texto(a.nombre, 18.sp, if (on) C.fondo else C.claro, FontWeight.Bold) }
        }
    }
}
