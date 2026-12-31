package cl.kadmiel.auroralab

/**
 * Bajos y acordes listos, uno por cada estilo de Pulso, escritos para AuroraLab. No llevan notas fijas sino lugares de la
 * escala, así siguen la tonalidad de la canción.
 *
 * Cada parte es un compás, con una letra por semicorchea. '.' es silencio y '-' alarga lo que venía.
 * Del 1 al 8, un lugar del acorde que toca; 'p' es la nota de paso hacia el que sigue, y 'n' su raíz.
 * En los acordes, X suena fuerte, x normal y o suave: el acorde entero.
 */
class EstiloTonal(val menor: Boolean, private val enMenor: String, private val enMayor: String, val bajo: List<String>, val acordes: List<String>, val septima: Boolean = false) {
    /** Base y variación recorren los cuatro acordes; el remate es un compás que lleva de vuelta al principio. */
    fun patron(parte: Int, conBajo: Boolean, raiz: Int, escala: Int, octava: Int, pulsos: Int, en: Int, id: () -> Int): Patron {
        val e = if (escala > 0) escala else if (menor) 2 else 1; val m = Acordes.madre(e)
        val vuelta = (if (Acordes.esMenor(e)) enMenor else enMayor).split(' ').map { it.toInt() }
        val grados = if (parte == 2) listOf(vuelta.last()) else vuelta
        val t = (if (conBajo) bajo else acordes)[parte]
        // En otro compás se repiten sus negras, igual que en los estilos de Pulso.
        val barra = if (en == pulsos) t else (0 until en).joinToString("") { n -> (if (n % pulsos == 0 && n > 0 && n == en - 1) 1 else n % pulsos).let { t.substring(it * 4, it * 4 + 4) } }
        val hondo = 36 + raiz - if (raiz > 7) 12 else 0; val alto = (if (octava >= 60) 60 else 48)
        val lista = Acordes.de(raiz, e, if (septima) 1 else 0, alto)
        val l = ArrayList<Nota>()
        grados.forEachIndexed { c, g ->
            val que = if (parte == 2) vuelta[0] else grados[(c + 1) % grados.size]
            barra.forEachIndexed { i, x ->
                if (x == '.' || x == '-') return@forEachIndexed
                var largo = 1; while (i + largo < barra.length && barra[i + largo] == '-') largo++
                val inicio = c * en * 4f + i; val fuerza = if (i == 0) 1f else if (i % 4 == 0) .86f else .74f
                val dura = largo - if (largo > 1) .1f else .15f
                fun pone(n: Int, f: Float) { l += Nota(id(), inicio, n.coerceIn(0, 127), dura, f) }
                val fuerte = when (x) { 'X' -> .9f; 'x' -> .74f; 'o' -> .5f; else -> 0f }
                if (fuerte > 0) lista[g].notas.forEach { pone(it, fuerte) }
                else {
                    val base = if (conBajo) hondo else alto + raiz - if (raiz > 5) 12 else 0
                    // Un grado que queda muy arriba baja una octava, para que el bajo no salte.
                    val piso = if (conBajo) (if (raiz + m[g] % 12 + (if (raiz > 7) -12 else 0) > 9) -12 else 0) else 0
                    pone(when (x) {
                        'n' -> hondo + Acordes.nota(m, que, 0) + if (raiz + m[que] + (if (raiz > 7) -12 else 0) > 9) -12 else 0
                        'p' -> hondo + Acordes.nota(m, que, -1) + if (raiz + m[que] + (if (raiz > 7) -12 else 0) > 9) -12 else 0
                        else -> base + piso + Acordes.nota(m, g, x - '1')
                    }, if (conBajo) fuerza else fuerza * .85f)
                }
            }
        }
        return Patron(grados.size, l.sortedBy { it.inicio }, porCompas = en * 4)
    }

    companion object {
        /** En el mismo orden que [Estilo.lista]. */
        val lista = listOf(
            // Rock
            EstiloTonal(false, "0 5 2 6", "0 4 5 3", listOf("1-1-1-1-1-1-1-1-", "1-1-1-1-5-5-8-5-", "1-1-1-1-1-3-4-5-"), listOf("X-----X---x-----", "X---x-x---x-x-x-", "X---X---X-X-X-X-")),
            // Metal
            EstiloTonal(true, "0 0 5 6", "0 3 4 3", listOf("1-111-111-111-11", "1.111.111.112.3.", "1111111144445555"), listOf("X--x--x--x--X---", "X-xxX-xxX-xxX-xx", "X---X---X-X-XXXX")),
            // Pop
            EstiloTonal(false, "0 5 2 6", "0 4 5 3", listOf("1--1--1-5---1---", "1-8-1-8-1-8-5-p-", "1---5---8---5-p-"), listOf("X---x---x---x---", "X--x--x---x--x--", "X-------X-X-X---")),
            // Funk
            EstiloTonal(true, "0 0 3 3", "0 0 3 4", listOf("1..1..8.1..5.7.8", "1.1..81..1.5.78.", "1.3.4.5.7.8.7.5."), listOf("..x...x...X..x..", ".x..x.X..x..x.x.", "X.x.X.x.X.X.XXX."), true),
            // R&B
            EstiloTonal(true, "0 3 5 4", "3 2 1 0", listOf("1------1--5-----", "1-----.1--8---5p", "1---3---5---8-p-"), listOf("X-----------x---", "X-----x---x-----", "X-------1-3-5-8-"), true),
            // Hip hop
            EstiloTonal(true, "0 0 5 4", "0 5 1 4", listOf("1-----1-1-5-----", "1--1--.11---8-5-", "1---1-3-5---7-p-"), listOf("X---....x---....", "X-----.x..x-----", "X---X---x-x-x-x-"), true),
            // Trap
            EstiloTonal(true, "0 0 5 4", "0 0 5 3", listOf("1-----1---------", "1--1--1---8---p-", "1-----1-5---1-8-"), listOf("X---------------", "1.3.5.8.5.3.1.3.", "X-------X---X---")),
            // Reggaetón
            EstiloTonal(true, "0 5 2 6", "0 4 5 3", listOf("1--5--1-1--5--1-", "1--1--8-1--1--5-", "1--1--1-3-4-5-p-"), listOf("X--x--x-X--x--x-", "..x...x...x...x.", "X-------X--x--x-")),
            // House
            EstiloTonal(true, "0 5 3 4", "0 5 3 4", listOf("..1...1...1...1.", "1..8..1.1..8..5.", "1.1.3.3.5.5.8.p."), listOf("..X...X..X....X.", "X..x..x...X..x..", "X-------X-X-X-X-"), true),
            // Techno
            EstiloTonal(true, "0 0 0 5", "0 0 0 3", listOf(".111.111.111.111", "1.11.11.11.1.118", "1111111133335555"), listOf("...x..x....x..x.", "x..x..x..x..x.x.", "X-----------X-X-")),
            // Cumbia
            EstiloTonal(true, "0 3 4 0", "0 3 4 0", listOf("1-------3---5---", "1---..5-3---5---", "1---3---5---p---"), listOf("..x...x...x...x.", "..xx..xx..xx..xx", "X---X---X-X-X---")),
            // Salsa: el bajo se adelanta al acorde que viene
            EstiloTonal(true, "0 3 4 3", "0 3 4 3", listOf("1-----5-----n---", "......5---3-n---", "1---3---5---n---"), listOf("X.x..x.xx..x.x.x", "8.53.58.53.5.35.", "X---X---X.X.X...")),
            // Bachata
            EstiloTonal(true, "0 5 2 6", "0 5 3 4", listOf("1-------5---8---", "1---..5-5---8-p-", "1---3---5---p---"), listOf("1.3.5.3.8.3.5.3.", "1.5.8.5.3.5.8.X.", "X---1.3.5.8.X---")),
            // Merengue
            EstiloTonal(false, "0 4 4 0", "0 4 4 0", listOf("1---5---1---5---", "1---3---5---p---", "1-1-5-5-1-3-5-p-"), listOf("x.xx.x.xx.xx.x.x", "8.53.58.53.58.5.", "X...X...X.X.XXX.")),
            // Bossa nova
            EstiloTonal(false, "0 3 4 0", "0 1 4 0", listOf("1-----5-1-----5-", "1-----5-1---5-p-", "1-----3-5-----p-"), listOf("X--x--x---x--x--", "..x--x---x--x--.", "X-------X-------"), true),
            // Samba
            EstiloTonal(false, "0 5 3 4", "0 5 1 4", listOf("1---5--11---5--1", "1--15---1--15-p-", "1---3---5---p---"), listOf("x.x..x.x.x.x..x.", ".x.x.xx..x.x.x..", "X---X---X.X.X..."), true),
            // Balada
            EstiloTonal(false, "0 5 2 6", "0 5 3 4", listOf("1-----------5---", "1-------5---p---", "1---3---5---p---"), listOf("1-3-5-8-5-3-5-3-", "X---x---x---x---", "X-------X-------")),
            // Vals
            EstiloTonal(false, "0 3 4 0", "0 3 4 0", listOf("1-----------", "1-------5---", "1---3---p---"), listOf("....x---x---", "1-3-5-8-5-3-", "X-----------"))
        )
    }
}
