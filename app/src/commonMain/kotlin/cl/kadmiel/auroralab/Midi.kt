package cl.kadmiel.auroralab

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Convierte un archivo MIDI estándar en una canción: cada instrumento pasa a una
 * máquina, y sus compases, a patrones. Los trozos iguales comparten patrón.
 */
object Midi {
    class Resultado(val proyecto: Proyecto, val avisos: List<String>)

    private class Cruda(val pista: Int, val canal: Int, val altura: Int, val inicio: Long, val fuerza: Int) { var fin = inicio }
    private class Parte(val pista: Int, val canal: Int) {
        val notas = ArrayList<Cruda>(); var programa = 0; var volumen = 100; var lado = 64; var nombre = ""
    }

    fun esMidi(b: ByteArray) = b.size > 14 && ((b[0].toInt().toChar() == 'M' && b[1].toInt().toChar() == 'T' && b[2].toInt().toChar() == 'h' && b[3].toInt().toChar() == 'd') || riff(b) > 0)
    /** Algunos .mid vienen dentro de un contenedor RIFF. */
    private fun riff(b: ByteArray): Int {
        if (b.size < 24 || b[0].toInt().toChar() != 'R' || b[1].toInt().toChar() != 'I') return 0
        return (0 until min(200, b.size - 4)).firstOrNull { b[it].toInt().toChar() == 'M' && b[it + 1].toInt().toChar() == 'T' && b[it + 2].toInt().toChar() == 'h' && b[it + 3].toInt().toChar() == 'd' } ?: 0
    }

    private class Lector(val b: ByteArray, var i: Int, val fin: Int) {
        fun hay() = i < fin
        fun u8(): Int { if (i >= fin) throw IndexOutOfBoundsException(); return b[i++].toInt() and 255 }
        fun u16() = (u8() shl 8) or u8()
        fun u32() = (u16().toLong() shl 16) or u16().toLong()
        fun variable(): Long { var v = 0L; repeat(4) { val x = u8(); v = (v shl 7) or (x and 127).toLong(); if (x < 128) return v }; return v }
    }

    fun leer(b: ByteArray, archivo: String, id: () -> Int): Resultado? {
        if (!esMidi(b)) return null
        val cab = Lector(b, riff(b) + 4, b.size)
        val largo = cab.u32().toInt(); val desde = cab.i
        val formato = cab.u16(); cab.u16(); val division = cab.u16()
        if (largo < 6 || division == 0) return null
        // Pasos (semicorcheas) por tic. Con división SMPTE los tics son tiempo: se cuenta a 120 BPM.
        val porTic = if (division and 0x8000 == 0) 4.0 / division else 8.0 / ((256 - (division shr 8)) * max(1, division and 255))

        val partes = LinkedHashMap<Int, Parte>()
        val tempos = ArrayList<Pair<Long, Int>>()
        val programas = IntArray(16) { -1 }; val volumenes = IntArray(16) { -1 }; val lados = IntArray(16) { -1 }
        val compas = ArrayList<Triple<Long, Int, Int>>()
        var titulo = ""; var base = 0L; var ultimo = 0L; var nPista = 0; var danado = false
        var i = desde + largo
        while (i + 8 <= b.size) {
            val c = Lector(b, i + 4, b.size); val n = c.u32()
            val fin = min(b.size.toLong(), c.i + n).toInt()
            if (c.i + n > b.size) danado = true
            val esPista = b[i].toInt().toChar() == 'M' && b[i + 1].toInt().toChar() == 'T' && b[i + 2].toInt().toChar() == 'r' && b[i + 3].toInt().toChar() == 'k'
            i = fin
            if (!esPista) continue
            val l = Lector(b, c.i, fin)
            var t = if (formato == 2) base else 0L
            var estado = 0; var nombre = ""
            val abiertas = HashMap<Int, ArrayDeque<Cruda>>(); val pedal = BooleanArray(16); val sostenidas = Array(16) { ArrayList<Cruda>() }
            fun parte(canal: Int) = partes.getOrPut(nPista * 16 + canal) { Parte(nPista, canal) }
            try {
                while (l.hay()) {
                    t += l.variable()
                    val x = l.u8()
                    if (x >= 0x80) { if (x < 0xF0) estado = x } else { if (estado == 0) continue; l.i-- }
                    if (x == 0xFF) {
                        val que = l.u8(); val m = l.variable().toInt(); val a = l.i
                        if (que == 0x2F) break
                        if (que == 0x51 && m >= 3) { val us = (l.u8() shl 16) or (l.u8() shl 8) or l.u8(); if (us > 0) tempos += t to us }
                        if (que == 0x58 && m >= 2) { compas += Triple(t, l.u8(), 1 shl min(6, l.u8())) }
                        if (que == 3 && m > 0) {
                            val s = b.copyOfRange(a, min(fin, a + m)); val u = s.decodeToString()
                            nombre = Archivos.limpiar(if ('\uFFFD' in u) s.map { (it.toInt() and 255).toChar() }.joinToString("") else u, 40)
                            if (nPista == 0) titulo = nombre
                        }
                        l.i = a + m; continue
                    }
                    if (x == 0xF0 || x == 0xF7) { l.i += l.variable().toInt(); continue }
                    if (x > 0xF0) continue
                    val canal = estado and 15; val d1 = l.u8() and 127; val tipo = estado and 0xF0
                    val d2 = if (tipo == 0xC0 || tipo == 0xD0) 0 else l.u8() and 127
                    val k = canal * 128 + d1
                    when {
                        tipo == 0x90 && d2 > 0 -> { val n0 = Cruda(nPista, canal, d1, t, d2); abiertas.getOrPut(k) { ArrayDeque() }.addLast(n0); parte(canal).notas += n0 }
                        tipo == 0x80 || tipo == 0x90 -> abiertas[k]?.removeFirstOrNull()?.let { it.fin = t; if (pedal[canal]) sostenidas[canal] += it }
                        tipo == 0xC0 -> { if (programas[canal] < 0) programas[canal] = d1; parte(canal).let { if (it.notas.isEmpty()) it.programa = d1 } }
                        tipo == 0xB0 && d1 == 7 && volumenes[canal] < 0 -> volumenes[canal] = d2
                        tipo == 0xB0 && d1 == 10 && lados[canal] < 0 -> lados[canal] = d2
                        tipo == 0xB0 && d1 == 64 -> { pedal[canal] = d2 >= 64; if (!pedal[canal]) { sostenidas[canal].forEach { it.fin = t }; sostenidas[canal].clear() } }
                    }
                    ultimo = max(ultimo, t)
                }
            } catch (_: IndexOutOfBoundsException) { danado = true }
            abiertas.values.forEach { q -> q.forEach { it.fin = max(t, it.inicio) } }
            sostenidas.forEach { q -> q.forEach { it.fin = max(it.fin, t) } }
            for (c2 in 0..15) partes[nPista * 16 + c2]?.nombre = nombre
            base = max(base, t); nPista++
        }

        var lista = partes.values.filter { it.notas.isNotEmpty() }
        if (lista.isEmpty()) return null
        val avisos = ArrayList<String>()
        lista.forEach { if (it.programa == 0 && programas[it.canal] > 0) it.programa = programas[it.canal]; if (volumenes[it.canal] >= 0) it.volumen = volumenes[it.canal]; if (lados[it.canal] >= 0) it.lado = lados[it.canal] }
        // Si no caben, primero se juntan las que comparten canal y después quedan las que más tocan.
        if (lista.size > PISTAS) lista = lista.groupBy { it.canal }.values.map { g -> g.first().also { p -> g.drop(1).forEach { p.notas += it.notas } } }
        if (lista.size > PISTAS) { avisos += tr("Quedaron fuera {0} pistas", lista.size - PISTAS); val si = lista.sortedByDescending { it.notas.size }.take(PISTAS).toSet(); lista = lista.filter { it in si } }

        // El tempo que rige más tiempo de la canción.
        val finTic = max(ultimo, lista.maxOf { p -> p.notas.maxOf { it.fin } })
        val orden = tempos.sortedBy { it.first }
        val pesos = HashMap<Int, Long>()
        if (orden.isEmpty() || orden[0].first > 0) pesos[500000] = orden.firstOrNull()?.first ?: 1L
        orden.forEachIndexed { k, (t, us) -> pesos[us] = (pesos[us] ?: 0L) + (orden.getOrNull(k + 1)?.first ?: finTic) - t }
        val bpm = if (division and 0x8000 != 0) 120.0 else 6e7 / pesos.maxBy { it.value }.key
        if (pesos.count { it.value > finTic / 50 } > 1) avisos += tr("Cambia de tempo: quedó en {0} BPM", bpm.roundToInt())
        // El compás que rige más tiempo. Los que son la mitad o la tercera parte de uno de los nuestros calzan igual.
        val marcas = compas.filter { it.second > 0 }.sortedBy { it.first }
        val duran = HashMap<Pair<Int, Int>, Long>()
        if (marcas.isEmpty() || marcas[0].first > 0) duran[4 to 4] = marcas.firstOrNull()?.first ?: 1L
        marcas.forEachIndexed { k, (t, n, d) -> duran[n to d] = (duran[n to d] ?: 0L) + max(0L, (marcas.getOrNull(k + 1)?.first ?: finTic) - t) }
        val (arriba, abajo) = duran.maxBy { it.value }.key
        val pulsos = pulsosDe(arriba, abajo); val per = (pulsos ?: 4) * 4
        if (pulsos == null || duran.any { it.value > finTic / 50 && it.key != arriba to abajo && pulsosDe(it.key.first, it.key.second) != pulsos }) avisos += tr("No todo está en {0}: los compases no coinciden con la regla", "${pulsos ?: 4}/4")

        val saltar = floor(lista.minOf { p -> p.notas.minOf { it.inicio } } * porTic / per + 1e-6).toInt()
        var compases = 0
        val convertidas = lista.map { p ->
            p.notas.map { n ->
                val a = redondo(n.inicio * porTic) - saltar * per; val z = redondo(n.fin * porTic) - saltar * per
                Nota(0, a, n.altura, max(.125f, redondo((z - a).toDouble())), n.fuerza / 127f)
            }.sortedWith(compareBy({ it.inicio }, { it.altura })).also { l -> compases = max(compases, floor(l.last().inicio / per).toInt() + 1) }
        }
        if (compases > 512) { avisos += tr("Es muy larga: entran los primeros 512 compases"); compases = 512 }

        // Las baterías y bajos grabados tienen golpes altos: se deja espacio para que el limitador no los aplaste.
        val ganancia = 1 - lista.size * .03f
        val cuentas = HashMap<String, Int>()
        val pistas = lista.mapIndexed { n, p ->
            var notas = convertidas[n].filter { it.inicio < compases * per }
            val ins = instrumento(p, notas)
            if (ins.tipo == Tipo.ACIDA) notas = notas.mapIndexed { k, x -> val s = notas.getOrNull(k + 1); if (s == null || s.inicio <= x.inicio || s.inicio >= x.inicio + x.largo) x else x.copy(largo = s.inicio - x.inicio) }
            val (patrones, clips) = trocear(notas, compases, per, id)
            val nombre = tr(ins.nombre); val v = (cuentas[nombre] ?: 0) + 1; cuentas[nombre] = v
            Pista(n, ins.tipo, if (v > 1) "$nombre $v" else nombre, preset = ins.preset, patrones = patrones, actual = clips.firstOrNull()?.patron ?: "A1",
                octava = if (p.canal == 9) 36 else (notas.map { it.altura }.sorted()[notas.size / 2] - 10).coerceIn(12, 84) / 12 * 12, clips = clips
            ).copy(formulas = Fabrica.preset(ins.tipo, ins.preset).formulas, montaje = Fabrica.preset(ins.tipo, ins.preset).montaje, grabaciones = Fabrica.preset(ins.tipo, ins.preset).grabaciones).con(Fabrica.preset(ins.tipo, ins.preset).todos() + mapOf(
                Ca.VOLUMEN to (.75f * p.volumen / 100f * ganancia).coerceIn(0f, 1f), Ca.LADO to if (p.lado == 64) .5f else p.lado / 127f, Ca.ESPACIO to ins.espacio) + if (ins.efecto > 0) EFECTOS[ins.efecto - 1].perillas.mapIndexed { k, q -> Ca.EFECTO + 1 + k to q.inicial }.toMap() + (Ca.EFECTO to ins.efecto / 100f) else emptyMap())
        }
        if (danado) avisos += tr("El archivo está incompleto: entró lo que se pudo leer")
        val nombre = Archivos.limpiar(archivo.substringBeforeLast('.').replace('_', ' '), 40).ifEmpty { titulo }.ifEmpty { tr("Importada") }
        return Resultado(Proyecto(nombre, pistas, pistas[0].id, tempo = bpm.roundToInt().coerceIn(40, 240), cancion = true, pulsos = pulsos ?: 4).medido(), avisos)
    }

    /** A un cuarenta y ochavo de paso: no cambia lo que se oye y deja iguales los trozos iguales. */
    private fun redondo(pasos: Double) = ((pasos * 48).roundToInt() / 48.0).toFloat()

    /** Cuántas negras tiene el compás nuestro que calza con ese, o null si ninguno. */
    private fun pulsosDe(arriba: Int, abajo: Int): Int? {
        if (arriba * 16 % abajo != 0) return null
        val s = arriba * 16 / abajo
        return listOf(s, 16, 12, 20, 24, 28).firstOrNull { it in 12..28 && it % 4 == 0 && it % s == 0 }?.div(4)
    }

    private fun trocear(notas: List<Nota>, compases: Int, per: Int, id: () -> Int): Pair<Map<String, Patron>, List<Clip>> {
        for (tam in listOf(4, 8)) {
            val claves = LinkedHashMap<List<Nota>, String>(); val patrones = LinkedHashMap<String, Patron>(); val clips = ArrayList<Clip>()
            val grupos = notas.groupBy { floor(it.inicio / (tam * per)).toInt() }
            var cabe = true
            for (g in grupos.keys.sorted()) {
                val l = grupos.getValue(g).map { it.copy(inicio = redondo((it.inicio - g * tam * per).toDouble())) }
                val largo = min(tam, compases - g * tam)
                val k = claves.getOrPut(l) {
                    val n = claves.size
                    if (n >= 64) { cabe = false; "H8" } else "${'A' + n / 8}${n % 8 + 1}".also { c -> patrones[c] = Patron(tam, l.map { it.copy(id = id()) }) }
                }
                if (!cabe) break
                val a = clips.lastOrNull()
                // Dos veces seguidas el mismo patrón es un solo trozo más largo.
                if (a != null && a.patron == k && a.fin == g * tam && a.largo % tam == 0) clips[clips.lastIndex] = a.copy(largo = a.largo + largo) else clips += Clip(id(), g * tam, largo, k)
            }
            if (cabe) return patrones to clips
        }
        return emptyMap<String, Patron>() to emptyList()  // no ocurre: 512 compases son 64 trozos de 8
    }

    /** Escribe la canción como MIDI de formato 1, una pista por máquina. */
    fun escribir(p: Proyecto): ByteArray {
        val div = 480
        val s = ArrayList<Byte>()
        fun MutableList<Byte>.b(vararg x: Int) = x.forEach { add(it.toByte()) }
        fun MutableList<Byte>.v(n: Int) { val l = ArrayList<Int>(); var y = n; l += y and 127; y = y shr 7; while (y > 0) { l += (y and 127) or 128; y = y shr 7 }; l.asReversed().forEach { b(it) } }
        fun trozo(d: List<Byte>) { "MTrk".forEach { s.b(it.code) }; s.b(d.size shr 24, d.size shr 16, d.size shr 8, d.size); s += d }
        "MThd".forEach { s.b(it.code) }; s.b(0, 0, 0, 6, 0, 1, 0, p.pistas.size + 1, div shr 8, div and 255)
        val us = (6e7 / p.tempo).roundToInt()
        trozo(ArrayList<Byte>().apply { nombre(p.nombre)?.let { b(0, 0xFF, 3); v(it.size); addAll(it.toList()) }; b(0, 0xFF, 0x51, 3, us shr 16, us shr 8, us, 0, 0xFF, 0x58, 4, p.pulsos, 2, 24, 8, 0, 0xFF, 0x2F, 0) })
        var libre = 0
        p.pistas.forEach { q ->
            // Los canales se acaban en dieciséis: después se comparten.
            val canal = if (q.tipo == Tipo.PULSO || q.grabaciones?.instrumento == "bateria") 9 else (libre++ % 15).let { if (it >= 9) it + 1 else it }
            val n = p.corrido(q); val ev = ArrayList<Triple<Int, Int, IntArray>>()
            for (k in n.indices step POR_NOTA) {
                val t = (n[k] * div / 4).roundToInt(); val f = max(t + 1, ((n[k] + n[k + 1]) * div / 4).roundToInt()); val a = n[k + 2].toInt()
                ev += Triple(t, 1, intArrayOf(0x90 or canal, a, (n[k + 3] * 127).roundToInt().coerceIn(1, 127))); ev += Triple(f, 0, intArrayOf(0x80 or canal, a, 0))
            }
            trozo(ArrayList<Byte>().apply {
                nombre(q.nombre)?.let { b(0, 0xFF, 3); v(it.size); addAll(it.toList()) }
                b(0, 0xC0 or canal, when (q.tipo) { Tipo.TRAMA -> 81; Tipo.ACIDA -> 38; Tipo.PULSO -> 0; Tipo.PRISMA -> 81; Tipo.VELO -> 89; Tipo.COBRE -> 4; Tipo.GIRO -> 16; Tipo.FIBRA -> 24; Tipo.MAREA -> 90; Tipo.PIXEL -> 80; Tipo.VERBO -> 54; Tipo.CINTA -> PROGRAMAS[q.grabaciones?.instrumento] ?: 0 })
                b(0, 0xB0 or canal, 7, (q.valores[Ca.VOLUMEN] / .75f * 100).roundToInt().coerceIn(0, 127), 0, 0xB0 or canal, 10, (q.valores[Ca.LADO] * 127 + .01f).roundToInt().coerceIn(0, 127))
                var antes = 0
                ev.sortedWith(compareBy({ it.first }, { it.second })).forEach { (t, _, m) -> v(t - antes); b(*m); antes = t }
                b(0, 0xFF, 0x2F, 0)
            })
        }
        return s.toByteArray()
    }
    private fun nombre(t: String) = t.takeIf { it.isNotEmpty() }?.encodeToByteArray()

    /** El programa General MIDI de cada instrumento de Cinta. */
    private val PROGRAMAS = mapOf("piano" to 0, "electrico" to 4, "clavecin" to 6, "glock" to 9, "vibrafono" to 11, "marimba" to 12, "xilofono" to 13, "campanas" to 14, "organo" to 19, "armonica" to 22, "guitarra" to 25, "limpia" to 27, "contrabajo" to 32, "bajo" to 33, "violin" to 40, "chelos" to 42,
        "tremolo" to 44, "pizzicato" to 45, "arpa" to 46, "timbales" to 47, "cuerdas" to 48, "trompeta" to 56, "trombon" to 57, "tuba" to 58, "corno" to 60, "bronces" to 61, "saxo" to 66, "oboe" to 68, "fagot" to 70, "clarinete" to 71, "flauta" to 73, "dulce" to 74, "ocarina" to 79, "copas" to 92, "kalimba" to 108)

    private class Instrumento(val tipo: Tipo, val nombre: String, val preset: String, val espacio: Float = .3f, val efecto: Int = 0)
    private fun instrumento(p: Parte, notas: List<Nota>): Instrumento {
        fun c(preset: String, espacio: Float = .3f, efecto: Int = 0) = Instrumento(Tipo.CINTA, preset, preset, espacio, efecto)
        if (p.canal == 9) return c("Batería", .15f)
        return when (val g = p.programa) {
            in 0..3 -> c("Piano"); 4, 5 -> c("Piano eléctrico"); 6 -> c("Clavecín"); 7 -> Instrumento(Tipo.COBRE, "Teclas", "Clavija")
            8, 9, 10, 112 -> c("Glockenspiel", .4f); 11, 114 -> c("Vibráfono", .4f); 12 -> c("Marimba"); 13, 115 -> c("Xilófono"); 14 -> c("Campanas", .45f); 15 -> c("Arpa", .4f)
            in 16..18, 20, 21 -> Instrumento(Tipo.GIRO, "Órgano", if (g == 18) "Válvula" else "Domingo"); 19 -> c("Órgano de tubos", .5f); 22, 23 -> c("Armónica")
            24, 25 -> c("Guitarra"); 26, 27, 28 -> c("Guitarra limpia"); in 29..31 -> c("Guitarra limpia", .25f, 17)
            32 -> c("Contrabajo", .1f); in 33..37 -> c("Bajo", 0f)
            38, 39 -> notas.zipWithNext().count { (a, b) -> b.inicio - a.inicio < .1f }.let { acordes -> if (acordes * 20 < notas.size) Instrumento(Tipo.ACIDA, "Bajo", "Cuerda", 0f) else Instrumento(Tipo.PRISMA, "Bajo", "Púa", 0f) }
            40, 110 -> c("Violín", .45f); in 41..43 -> c("Violonchelos", .45f); 44 -> c("Trémolo", .45f); 45 -> c("Pizzicato", .45f); 46 -> c("Arpa", .45f); 47 -> c("Timbales", .45f)
            48, 49 -> c("Cuerdas", .45f); 50, 51 -> Instrumento(Tipo.PRISMA, "Cuerdas", "Cuerdas", .45f)
            in 52..54 -> Instrumento(Tipo.VELO, "Voces", "Quena", .5f)
            56, 59 -> c("Trompeta"); 57 -> c("Trombón"); 58 -> c("Tuba"); 60 -> c("Corno", .4f); 55, 61 -> c("Bronces"); 62, 63 -> Instrumento(Tipo.PRISMA, "Bronces", "Bronce")
            in 64..67 -> c("Saxofón"); 68, 69, 111 -> c("Oboe", .4f); 70 -> c("Fagot", .4f); 71 -> c("Clarinete", .4f); 72, 73 -> c("Flauta", .4f); in 74..78 -> c("Flauta dulce", .4f); 79 -> c("Ocarina", .4f)
            80 -> Instrumento(Tipo.PIXEL, "Solista", "Consola")
            in 81..87 -> Instrumento(Tipo.MAREA, "Solista", "Faro")
            90, 95 -> Instrumento(Tipo.MAREA, "Colchón", "Bruma", .4f)
            92 -> c("Copas", .5f)
            in 88..103 -> Instrumento(Tipo.VELO, "Colchón", "Austral", .5f)
            104 -> Instrumento(Tipo.FIBRA, "Púas", "Hojalata")
            108 -> c("Kalimba", .4f)
            in 105..111 -> Instrumento(Tipo.FIBRA, "Púas", "Charango")
            116, 117, 118 -> c("Timbales", .3f)
            else -> Instrumento(Tipo.COBRE, "Efecto", "Escarcha", .4f)
        }
    }
}
