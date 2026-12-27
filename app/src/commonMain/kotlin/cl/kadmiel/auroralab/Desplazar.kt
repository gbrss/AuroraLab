package cl.kadmiel.auroralab

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

// Lo que se desliza guarda su lugar en el estudio y no en la pantalla: al volver, todo sigue donde quedó.

@Composable
internal fun fila(e: Estudio, clave: String, inicial: Int = 0): ScrollState = remember(e, clave) { e.lugares.getOrPut(clave) { ScrollState(inicial) } as ScrollState }

@Composable
internal fun rejilla(e: Estudio, clave: String): LazyGridState = remember(e, clave) { e.lugares.getOrPut("rejilla $clave") { LazyGridState() } as LazyGridState }

/** Un cuadro de texto: mientras se usa, el teclado del computador escribe en vez de tocar. */
@Composable
internal fun Modifier.escribe(e: Estudio): Modifier {
    val yo = remember { Any() }
    DisposableEffect(e) { onDispose { e.teclado.campos -= yo } }
    return onFocusChanged { if (it.isFocused) e.teclado.campos += yo else e.teclado.campos -= yo }
}
