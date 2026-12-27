package cl.kadmiel.auroralab

/** Las escalas a las que se puede fijar el teclado. La clave es la que se guarda en los archivos. */
class Escala(val clave: String, val nombre: String, vararg val notas: Int)

object Escalas {
    const val TODAS = 0xFFF
    val lista = listOf(
        Escala("", "Todas las notas", 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
        Escala("mayor", "Mayor", 0, 2, 4, 5, 7, 9, 11), Escala("menor", "Menor", 0, 2, 3, 5, 7, 8, 10), Escala("menor_armonica", "Menor armónica", 0, 2, 3, 5, 7, 8, 11), Escala("menor_melodica", "Menor melódica", 0, 2, 3, 5, 7, 9, 11),
        Escala("penta_mayor", "Pentatónica mayor", 0, 2, 4, 7, 9), Escala("penta_menor", "Pentatónica menor", 0, 3, 5, 7, 10), Escala("blues", "Blues", 0, 3, 5, 6, 7, 10),
        Escala("dorica", "Dórica", 0, 2, 3, 5, 7, 9, 10), Escala("frigia", "Frigia", 0, 1, 3, 5, 7, 8, 10), Escala("lidia", "Lidia", 0, 2, 4, 6, 7, 9, 11), Escala("mixolidia", "Mixolidia", 0, 2, 4, 5, 7, 9, 10), Escala("espanola", "Española", 0, 1, 4, 5, 7, 8, 10))
    /** Un bit por semitono, desde el do. */
    fun mascara(raiz: Int, escala: Int) = lista[escala].notas.fold(0) { m, n -> m or (1 shl (n + raiz) % 12) }
    fun tiene(mascara: Int, nota: Int) = mascara shr (nota % 12) and 1 == 1
    /** La nota de la escala que sigue hacia arriba o hacia abajo. */
    fun vecina(mascara: Int, nota: Int, d: Int): Int { var n = nota + d; while (n in 0..127 && !tiene(mascara, n)) n += d; return n }
}
