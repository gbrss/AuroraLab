package cl.kadmiel.auroralab

/** Lo que canta una pista de Verbo: el texto que recibe el motor, y en qué sílaba parte cada patrón y cuántas tiene. */
data class Canto(val texto: String, val partes: Map<String, Pair<Int, Int>>) {
    /** La sílaba de cada nota. Las que empiezan juntas dicen la misma, y si faltan sílabas se vuelve a la primera. */
    fun silabas(patron: String, notas: List<Nota>): IntArray {
        val (base, n) = partes[patron] ?: return IntArray(notas.size) { -1 }
        if (n == 0) return IntArray(notas.size) { -1 }
        val turno = turnos(notas); return IntArray(notas.size) { base + turno[it] % n }
    }

    companion object {
        const val LARGO = 4000
        /** En qué orden suena cada nota, contando un acorde como una sola. */
        fun turnos(notas: List<Nota>): IntArray {
            val r = IntArray(notas.size); var k = -1; var antes = -1f
            for (i in notas.indices.sortedBy { notas[it].inicio }) { if (k < 0 || notas[i].inicio - antes > .1f) { k++; antes = notas[i].inicio }; r[i] = k }
            return r
        }
        fun limpiar(t: String) = t.filter { it >= ' ' || it == '\n' }.take(LARGO)

        /** En modo patrón, la letra del que está puesto. En una canción, la de cada patrón que se usa, una tras otra. */
        fun de(p: Proyecto, x: Pista, cortar: (String) -> List<String>): Canto {
            val claves = if (p.cancion) x.clips.sortedBy { it.inicio }.map { it.patron }.distinct() else listOf(x.actual)
            val vistos = HashMap<String, Pair<Int, Int>>(); val partes = LinkedHashMap<String, Pair<Int, Int>>(); val t = StringBuilder(); var van = 0
            for (k in claves) {
                val l = x.letraDe(k)
                partes[k] = vistos.getOrPut(l) { val n = cortar(l).size; if (t.isNotEmpty()) t.append('\n'); t.append(l); (van to n).also { van += n } }
            }
            return Canto(if (claves.isEmpty()) x.letra else t.toString(), partes)
        }
    }
}
