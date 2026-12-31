package cl.kadmiel.auroralab

/** Un acorde de la escala: cómo se llama y qué notas tiene. */
class Acorde(val nombre: String, val notas: List<Int>)

/** Los siete acordes que calzan con una escala, uno por cada una de sus notas. */
object Acordes {
    val CLASES = listOf("Simple", "Séptima", "Abierto")
    private val MAYOR = listOf(0, 2, 4, 5, 7, 9, 11); private val MENOR = listOf(0, 2, 3, 5, 7, 8, 10)
    /** Las siete notas de donde salen. Una pentatónica o el blues usan la escala completa de la que vienen; sin escala, Do mayor. */
    fun madre(escala: Int): List<Int> { val e = Escalas.lista[escala]; return if (escala == 0) MAYOR else if (e.notas.size == 7) e.notas.toList() else if (e.clave == "penta_mayor") MAYOR else MENOR }
    fun esMenor(escala: Int) = madre(escala)[2] == 3
    /** La nota que está a [paso] lugares de la raíz del grado [grado], en semitonos desde la raíz de la escala. */
    fun nota(m: List<Int>, grado: Int, paso: Int): Int { val i = grado + paso; return m[i.mod(7)] + 12 * i.floorDiv(7) }

    private fun clase(a: List<Int>): String {
        val (t, q) = a; val s = a.getOrNull(2)
        return when {
            t == 4 && q == 7 -> when (s) { null -> ""; 11 -> "maj7"; else -> "7" }
            t == 3 && q == 7 -> when (s) { null -> "m"; 11 -> "m maj7"; else -> "m7" }
            t == 3 && q == 6 -> when (s) { null -> "dim"; 9 -> "dim7"; else -> "m7b5" }
            t == 4 && q == 8 -> when (s) { null -> "aug"; else -> "aug7" }
            else -> if (s == null) "" else "7"
        }
    }
    /** Cada uno en la posición que lo deja cerca de los demás, desde [octava]. */
    fun de(raiz: Int, escala: Int, clase: Int, octava: Int): List<Acorde> {
        val m = madre(escala); val r0 = if (escala == 0) 0 else raiz
        return (0..6).map { g ->
            val r = nota(m, g, 0); val partes = (if (clase == 1) listOf(2, 4, 6) else listOf(2, 4)).map { nota(m, g, it) - r }
            val base = octava + (r0 + r) % 12
            val notas = if (clase == 2) listOf(base - 12, base - 12 + partes[1], base, base + partes[0])
            else ArrayList(listOf(base) + partes.map { base + it }).also { l -> while (l.max() > octava + 16) { val x = l.max(); l.remove(x); l.add(0, x - 12) } }
            Acorde(nombreNota(60 + (r0 + r) % 12).dropLast(1) + clase(partes), notas.map { it.coerceIn(0, 127) }.distinct().sorted())
        }
    }
}
