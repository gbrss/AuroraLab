package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Tocar con el teclado del computador, o con uno conectado al teléfono.
 *
 * Cada tecla se nombra por su lugar, con la letra que tiene ahí un teclado de Estados Unidos: la Ñ,
 * la Ö y la Ç son ';'. Así la fila del medio son siempre las blancas, aunque las letras cambien de país.
 */
class Teclas(private val e: Estudio) {
    /** Desde la primera nota, las letras se ven sobre el piano. Al tocarlo con el dedo se esconden. */
    var visibles by mutableStateOf(false)
    /** De 1 a 10, como los números de la fila de arriba. */
    var fuerza by mutableIntStateOf(8); private set
    /** El idioma del teclado: decide qué letra se dibuja en cada lugar. */
    var idioma by mutableStateOf("")
    /** Los cuadros de texto que se están usando: mientras haya uno, las letras escriben. */
    val campos = HashSet<Any>()

    private val abajo = HashSet<Char>()
    private val sonando = HashMap<Char, Pair<Int, Int>>()
    private val sostenidas = LinkedHashSet<Pair<Int, Int>>()
    private var pedal = false

    /** Devuelve true si la tecla era para tocar. El sistema repite la que sigue abajo: esa no vuelve a sonar. */
    fun baja(c: Char): Boolean {
        if (campos.isNotEmpty() || (c != PEDAL && c != ' ' && c !in NOTAS && c !in "zx1234567890")) return false
        if (!abajo.add(c)) return true
        when (c) {
            PEDAL -> pedal = true
            ' ' -> e.tocar()
            'z', 'x' -> { visibles = true; if (e.pista.tipo != Tipo.PULSO) e.octava(if (c == 'z') -1 else 1) }
            in '0'..'9' -> { fuerza = if (c == '0') 10 else c - '0'; e.decir("Fuerza {0} de 10", fuerza) }
            else -> nota(c)?.let { n ->
                visibles = true; val x = e.p.sel to n
                if (sostenidas.remove(x)) e.motor.notaOff(x.first, n)
                sonando[c] = x; e.motor.notaOn(x.first, n, fuerza / 10f)
            }
        }
        return true
    }

    fun sube(c: Char): Boolean {
        if (!abajo.remove(c)) return false
        if (c == PEDAL) { pedal = false; sostenidas.forEach { (t, n) -> e.motor.notaOff(t, n) }; sostenidas.clear() }
        sonando.remove(c)?.let { x -> if (pedal) sostenidas += x else e.motor.notaOff(x.first, x.second) }
        return true
    }

    /** Al salir de la ventana nadie avisa que las teclas subieron. */
    fun soltarTodo() { pedal = false; (sonando.values + sostenidas).forEach { (t, n) -> e.motor.notaOff(t, n) }; sonando.clear(); sostenidas.clear(); abajo.clear() }

    private fun nota(c: Char): Int? = if (e.pista.tipo == Tipo.PULSO) NOTAS_PULSO.getOrNull(BLANCAS.indexOf(c)) else e.pista.octava + NOTAS.indexOf(c)

    /** La letra de la nota que está [n] semitonos sobre la primera del piano, o de un golpe de Pulso. */
    fun letra(n: Int): String? = if (visibles) NOTAS.getOrNull(n)?.let { rotulo(it, idioma) } else null
    fun letraDeGolpe(i: Int): String? = if (visibles) BLANCAS.getOrNull(i)?.let { rotulo(it, idioma) } else null

    companion object {
        const val PEDAL = '\u000E'
        /** De a un semitono, desde el do. */
        const val NOTAS = "awsedftgyhujkolp;'"
        const val BLANCAS = "asdfghjk"
        fun rotulo(c: Char, idioma: String): String? = when (idioma) {
            "es" -> when (c) { ';' -> "Ñ"; '\'' -> null; else -> c.uppercase() }
            "pt" -> when (c) { ';' -> "Ç"; '\'' -> null; else -> c.uppercase() }
            "fr" -> when (c) { 'a' -> "Q"; 'w' -> "Z"; 'z' -> "W"; ';' -> "M"; '\'' -> "Ù"; else -> c.uppercase() }
            "de" -> when (c) { 'y' -> "Z"; 'z' -> "Y"; ';' -> "Ö"; '\'' -> "Ä"; else -> c.uppercase() }
            else -> c.uppercase()
        }
    }
}
