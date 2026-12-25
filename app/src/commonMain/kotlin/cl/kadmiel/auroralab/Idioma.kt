package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Los textos se escriben en español en el código y esa frase es la clave. Una frase sin
 * traducir se muestra en español, así nunca aparece un código raro en pantalla.
 */
object Idioma {
    val lista = listOf("es" to "Español", "en" to "English", "fr" to "Français", "pt" to "Português", "de" to "Deutsch", "ru" to "Русский")
    var actual by mutableIntStateOf(0); private set
    val codigo get() = lista[actual].first
    fun poner(c: String) { actual = lista.indexOfFirst { c.lowercase().startsWith(it.first) }.let { if (it < 0) (if (c.isEmpty()) 0 else 1) else it } }
    fun de(es: String, idioma: Int) = if (idioma == 0) es else TEXTOS[es]?.getOrNull(idioma - 1) ?: es
}

fun tr(es: String, vararg a: Any?): String { var s = Idioma.de(es, Idioma.actual); a.forEachIndexed { i, x -> s = s.replace("{$i}", x.toString()) }; return s }
