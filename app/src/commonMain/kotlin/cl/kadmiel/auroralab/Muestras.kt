package cl.kadmiel.auroralab

import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Un pedazo de una grabación, y con qué teclas y fuerza suena. Los puntos van en cuadros del original. */
data class Zona(
    /** Un archivo de la app, como "piano.ogg", o "#" y la huella de una grabación propia. */
    val audio: String, val nombre: String = "",
    /** En Pulso, las teclas van de 0 a 7: una por golpe. */
    val desde: Int = 0, val hasta: Int = 127, val suave: Int = 1, val fuerte: Int = 127,
    /** La tecla en que suena como se grabó, y los semitonos que le faltan para estar afinada ahí. */
    val raiz: Int = 60, val afinar: Float = 0f,
    /** Decibeles. */
    val volumen: Float = 0f,
    /** De -1 a 1. */
    val lado: Float = 0f,
    /** Con [fin] en cero, hasta el final. */
    val inicio: Int = 0, val fin: Int = 0,
    /** 0 no, 1 sigue, 2 va y vuelve. */
    val bucle: Int = 0, val bucleA: Int = 0, val bucleB: Int = 0,
    /** Segundos en que se mezclan las puntas del bucle. */
    val cruce: Float = 0f,
    val alReves: Boolean = false,
    /** Al repetir la tecla se turnan: esta es la "vuelta" de "vueltas". */
    val vuelta: Int = 0, val vueltas: Int = 1,
    /** Las del mismo grupo se cortan entre sí; 0 es ninguno. */
    val grupo: Int = 0,
    /** Decibeles por segundo que baja dentro del bucle, como una cuerda. */
    val caida: Float = 0f
) {
    val propia get() = audio.startsWith("#")
    /** En el orden del motor. */
    internal fun datos(d: DoubleArray, i: Int) {
        listOf(desde, hasta, suave, fuerte, raiz, afinar, 10.0.pow(volumen / 20.0), lado, inicio, fin, bucle, bucleA, bucleB, cruce, if (alReves) 1 else 0, vuelta, vueltas, grupo, caida).forEachIndexed { k, v -> d[i * DATOS + k] = v.toDouble() }
    }
    companion object { const val DATOS = 19 }
}

/** De dónde salen los sonidos de una pista: un instrumento que trae la app, o zonas propias. */
data class Grabaciones(val instrumento: String = "", val zonas: List<Zona> = emptyList())

/** Una grabación abierta. [h] es su dirección en el motor. Los puntos sirven si el archivo los traía anotados. */
class Audio(val h: Long, val cuadros: Int, val canales: Int, val frecuencia: Int, val raiz: Int = -1, val afinar: Float = 0f, val bucle: Int = 0, val bucleA: Int = 0, val bucleB: Int = 0,
            val cortada: Boolean = false, /** Dónde empieza y termina el sonido, sin los silencios. */ val desde: Int = 0, val hasta: Int = cuadros) {
    val bytes get() = cuadros.toLong() * canales * 2
}

/** Abre y analiza grabaciones. Lo hace la parte en C++, y puede tardar. */
interface Audios {
    /** Null si no se entiende el archivo. */
    fun abrir(b: ByteArray, maximo: Int): Audio?
    fun soltar(a: Audio)
    /** El valor más bajo y el más alto de cada columna. */
    fun dibujar(a: Audio, desde: Int, hasta: Int, destino: FloatArray)
    /** Con decimales, o -1 si no tiene una nota clara. */
    fun nota(a: Audio, desde: Int, hasta: Int): Float
    fun pico(a: Audio, desde: Int, hasta: Int): Float
    fun golpes(a: Audio, sensibilidad: Float, desde: Int, hasta: Int): IntArray
    /** Comienzo, fin, segundos de cruce y parecido. Sin sonido sostenido, el fin es cero. */
    fun bucle(a: Audio, desde: Int, hasta: Int): DoubleArray
}

class Archivo(val nombre: String, val bytes: ByteArray)

/** Abre las grabaciones que se necesitan, las guarda por su huella y se las entrega al motor. Se usa en otro hilo. */
class Taller(private val s: Sistema) {
    private val abiertos = LinkedHashMap<String, Audio>()
    @Volatile private var fabrica = emptyMap<String, List<Zona>>()

    /** Las zonas de un instrumento de la app. Se puede llamar desde cualquier hilo. */
    fun instrumento(n: String): List<Zona> = fabrica[n] ?: (s.recurso("$INSTRUMENTOS/$n.sfz")?.let { b -> Sfz.leer(b.decodeToString()).zonas({ it }) } ?: emptyList()).also { fabrica = fabrica + (n to it) }
    fun zonas(g: Grabaciones?): List<Zona> = if (g == null) emptyList() else if (g.instrumento.isNotEmpty()) instrumento(g.instrumento) else g.zonas

    private fun bytes(id: String) = if (id.startsWith("#")) s.leerBytes("$MUESTRAS/${id.drop(1)}") else s.recurso("$INSTRUMENTOS/$id")

    /** Deja lo usado hace poco en memoria y suelta lo más antiguo. */
    private fun abrir(id: String, enUso: Set<String> = setOf(id)): Audio? {
        val a = abiertos.remove(id) ?: bytes(id)?.let { s.audios.abrir(it, MAXIMO) } ?: return null
        abiertos[id] = a
        var total = abiertos.values.sumOf { it.bytes }
        val i = abiertos.entries.iterator()
        while (total > CUPO && i.hasNext()) { val e = i.next(); if (e.key !in enUso) { total -= e.value.bytes; s.audios.soltar(e.value); i.remove() } }
        return a
    }
    fun <T> con(id: String, usar: (Audio) -> T): T? = s.turno { abrir(id)?.let(usar) }

    /** Le pasa al motor las grabaciones de una pista. Null las quita. */
    fun mandar(m: Motor, pista: Int, g: Grabaciones?) = s.turno {
        val z = zonas(g); val d = DoubleArray(z.size * Zona.DATOS); z.forEachIndexed { i, q -> q.datos(d, i) }
        val enUso = z.mapTo(HashSet()) { it.audio }; val abiertas = enUso.associateWith { abrir(it, enUso)?.h ?: 0L }
        m.zonas(pista, LongArray(z.size) { abiertas.getValue(z[it].audio) }, d)
    }

    /** Guarda una grabación y devuelve su zona, ya afinada si se le reconoce la nota. Null si no se entiende. */
    fun recibir(f: Archivo): Pair<Zona, Audio>? = s.turno {
        val b = if (s.audios.abrir(f.bytes, 1)?.also(s.audios::soltar) != null) f.bytes else s.traducir(f.bytes) ?: return@turno null
        val id = "#" + s.huella(b).take(32)
        if (!s.escribirBytes("$MUESTRAS/${id.drop(1)}", b)) return@turno null
        val a = abrir(id) ?: return@turno null
        val oida = s.audios.nota(a, 0, 0); val escrita = Reparto.nota(f.nombre)
        // Si el nombre y el oído dicen la misma nota, vale la octava que se oye: no todos las cuentan igual.
        val (raiz, afinar) = when {
            a.raiz >= 0 -> a.raiz to a.afinar
            oida >= 0 && (escrita == null || abs((oida - escrita + 606) % 12 - 6) < 1.2f) -> justa(oida)
            escrita != null -> escrita to 0f
            oida >= 0 -> justa(oida)
            else -> 60 to 0f
        }
        val nombre = Archivos.limpiar(f.nombre.substringAfterLast('/').substringBeforeLast('.'), 40).ifEmpty { tr("Grabación") }
        // Se salta el silencio del principio: si no, cada nota sonaría tarde.
        Zona(id, nombre, raiz = raiz.coerceIn(0, 127), afinar = afinar, inicio = if (a.desde > a.frecuencia / 200) a.desde else 0, fin = if (a.hasta < a.cuadros) a.hasta else 0,
            bucle = a.bucle, bucleA = a.bucleA, bucleB = a.bucleB) to a
    }

    companion object {
        /** La tecla más cercana y lo que le falta a esa altura para llegar, en centésimas justas. */
        fun justa(oida: Float): Pair<Int, Float> = oida.roundToInt().coerceIn(0, 127).let { it to ((it - oida) * 100).roundToInt() / 100f }
        const val MUESTRAS = "muestras"; const val INSTRUMENTOS = "instrumentos"
        /** Doce minutos a 48 mil cuadros por segundo. */
        const val MAXIMO = 48000 * 720
        const val CUPO = 96_000_000L
    }
}

/** Cómo se reparten las grabaciones por el teclado. */
object Reparto {
    private val NOMBRE = Regex("(?:^|[^A-Za-z])([A-Ga-g])(#|b|s(?=-?\\d))?(-?\\d)(?![0-9A-Za-z])")
    /** La nota escrita en el nombre de un archivo, como "Piano C#3.wav". */
    fun nota(nombre: String): Int? = NOMBRE.findAll(nombre.substringAfterLast('/').substringBeforeLast('.')).lastOrNull()?.let { m ->
        val (n, a, o) = m.destructured
        (mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11).getValue(n[0].uppercaseChar()) + (if (a == "b") -1 else if (a.isEmpty()) 0 else 1) + 12 * (o.toInt() + 1)).takeIf { it in 0..127 }
    }

    /** Cada una llega hasta la mitad del camino a la siguiente. Las que tienen la misma nota se turnan. */
    fun porNota(z: List<Zona>): List<Zona> {
        val raices = z.map { it.raiz }.distinct().sorted()
        val van = HashMap<Int, Int>()
        return z.sortedBy { it.raiz }.map { q ->
            val i = raices.indexOf(q.raiz); val k = van[q.raiz] ?: 0; van[q.raiz] = k + 1
            q.copy(desde = if (i == 0) 0 else (raices[i - 1] + q.raiz) / 2 + 1, hasta = if (i == raices.lastIndex) 127 else (q.raiz + raices[i + 1]) / 2, vuelta = k, vueltas = z.count { it.raiz == q.raiz })
        }
    }
    /** Una por tecla desde un do grave, cada una en su altura original. */
    fun porTecla(z: List<Zona>, desde: Int = 36) = z.take(128 - desde).mapIndexed { i, q -> (desde + i).let { q.copy(desde = it, hasta = it, raiz = it, afinar = 0f, vuelta = 0, vueltas = 1) } }
}

/** Lee instrumentos en formato SFZ. Toma lo que tiene equivalente aquí y pasa por alto lo demás. */
class Sfz private constructor(private val regiones: List<Map<String, String>>, private val controles: Map<Int, Int>) {
    private fun Map<String, String>.n(vararg k: String): Double? = k.firstNotNullOfOrNull { this[it] }?.trim()?.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    private fun Map<String, String>.i(vararg k: String): Int? = n(*k)?.coerceIn(-2e9, 2e9)?.toInt()
    private fun Map<String, String>.tecla(k: String): Int? = this[k]?.trim()?.let { t -> t.toIntOrNull() ?: Reparto.nota(t) }?.takeIf { it in 0..127 }

    /** Las que suenan al tocar una tecla, sin pedales ni palancas. */
    private fun sirve(o: Map<String, String>): Boolean {
        if (o["trigger"].let { it != null && it != "attack" } || o["sample"].let { it == null || it.startsWith("*") } || o.i("end") == -1) return false
        for ((k, v) in o) for (p in listOf("locc", "hicc")) if (k.startsWith(p)) {
            val cc = k.drop(4).toIntOrNull() ?: continue; val x = v.trim().toDoubleOrNull() ?: continue; val hay = controles[cc] ?: when (cc) { 7 -> 100; 10 -> 64; 11 -> 127; else -> 0 }
            if (if (p == "locc") hay < x else hay > x) return false
        }
        return true
    }

    /** [audio] da el nombre con que quedó guardado cada archivo, o null si no está. [abierto] sirve para usar el bucle que traiga anotado. */
    fun zonas(audio: (String) -> String?, abierto: (String) -> Audio? = { null }): List<Zona> {
        // Con varias articulaciones elegibles por tecla, se usa la que viene puesta.
        val puesta = regiones.firstNotNullOfOrNull { it.tecla("sw_default") } ?: regiones.firstNotNullOfOrNull { it.tecla("sw_last") }
        return regiones.filter { o -> sirve(o) && o.tecla("sw_last").let { it == null || it == puesta } }.flatMap { o ->
            val a = audio(o.getValue("sample")) ?: return@flatMap emptyList()
            val k = o.tecla("key"); val desde = o.tecla("lokey") ?: k ?: 0; val hasta = o.tecla("hikey") ?: k ?: 127; if (hasta < desde) return@flatMap emptyList()
            val modo = o["loop_mode"] ?: o["loopmode"]; val la = o.i("loop_start", "loopstart"); val lb = o.i("loop_end", "loopend")
            val al = o.n("lorand") ?: 0.0; val azar = (o.n("hirand") ?: 1.0) - al
            val vueltas = o.i("seq_length") ?: if (azar in .02.. .99) (1 / azar).roundToInt() else 1
            val z = Zona(a, o.getValue("sample").substringAfterLast('/').substringBeforeLast('.').take(40), desde, hasta, (o.i("lovel") ?: 1).coerceIn(0, 127), (o.i("hivel") ?: 127).coerceIn(0, 127),
                o.tecla("pitch_keycenter") ?: k ?: 60, (((o.n("tune", "pitch") ?: 0.0) + 100 * (o.n("transpose") ?: 0.0)) / 100).coerceIn(-24.0, 24.0).toFloat(),
                ((o.n("volume", "gain") ?: 0.0) + (o.n("group_volume") ?: 0.0) + (o.n("global_volume") ?: 0.0) + (o.n("amplitude")?.let { 8.685889638 * kotlin.math.ln((it / 100).coerceAtLeast(.001)) } ?: 0.0)).coerceIn(-60.0, 18.0).toFloat(),
                ((o.n("pan") ?: 0.0) / 100).coerceIn(-1.0, 1.0).toFloat(), (o.i("offset") ?: 0).coerceAtLeast(0), o.i("end")?.let { it + 1 }?.coerceAtLeast(0) ?: 0,
                if (la != null && lb != null && lb > la && modo != "no_loop" && modo != "one_shot") (if (o["loop_type"] == "alternate") 2 else 1) else 0, la ?: 0, lb?.let { it + 1 } ?: 0, (o.n("loop_crossfade") ?: 0.0).coerceIn(0.0, 10.0).toFloat(),
                o["direction"] == "reverse", ((o.i("seq_position")?.minus(1)) ?: (al * vueltas).roundToInt()).coerceIn(0, vueltas.coerceIn(1, 64) - 1), vueltas.coerceIn(1, 64), if ("off_by" in o || "offby" in o) (o.i("off_by", "offby") ?: 0) else 0, (o.n("aurora_caida") ?: 0.0).coerceIn(0.0, 400.0).toFloat())
                .let { q -> val x = if (la == null && modo != "no_loop" && modo != "one_shot") abierto(o.getValue("sample")) else null; if (x != null && x.bucle != 0) q.copy(bucle = x.bucle, bucleA = x.bucleA, bucleB = x.bucleB) else q }
                .let { q -> q.afinar.roundToInt().let { k -> if (k == 0 || q.raiz - k !in 0..127) q else q.copy(raiz = q.raiz - k, afinar = q.afinar - k) } }
            // Sin seguimiento del teclado, todas las teclas suenan igual.
            if (o.n("pitch_keytrack") == 0.0 && hasta > desde) (desde..minOf(hasta, desde + 47)).map { z.copy(desde = it, hasta = it, raiz = it) } else listOf(z)
        }.take(1024)
    }

    /** Lo que se puede llevar a las perillas de Cinta. */
    fun perillas(): Map<Int, Float> {
        val o = regiones.firstOrNull(::sirve) ?: return emptyMap()
        fun raiz(seg: Double, a: Double, b: Double) = sqrt(((seg - a) / b).coerceIn(0.0, 1.0)).toFloat()
        val m = HashMap<Int, Float>()
        o.n("ampeg_attack")?.let { m[Ci.ATAQUE] = raiz(it / 3, .0005, 1.4) }; o.n("ampeg_release")?.let { m[Ci.SOLTAR] = raiz(it / 4, .006, 2.2) }
        if (o.n("ampeg_sustain")?.let { it < 100 } == true && "ampeg_hold" !in o) { m[Ci.SOSTEN] = (o.n("ampeg_sustain")!! / 100).coerceIn(0.0, 1.0).toFloat(); m[Ci.CAIDA] = raiz((o.n("ampeg_decay") ?: 0.0) / 4, .015, 2.5) }
        if (regiones.filter(::sirve).all { it["loop_mode"] == "one_shot" }) m[Ci.MODO] = .5f
        return m
    }

    /** Los archivos de sonido que nombra. */
    val archivos get() = regiones.filter(::sirve).mapNotNull { it["sample"] }.distinct()

    companion object {
        private val CLAVE = Regex("(?<=^|\\s)([A-Za-z_][A-Za-z0-9_]*)=")
        /** [otro] entrega los archivos que pida con #include. */
        fun leer(texto: String, otro: (String) -> String? = { null }): Sfz {
            val definidos = ArrayList<Pair<String, String>>(); val niveles = Array(4) { HashMap<String, String>() }; val regiones = ArrayList<Map<String, String>>(); val controles = HashMap<Int, Int>()
            var nivel = 0; var ruta = ""; var octava = 0; var region: HashMap<String, String>? = null; var control = false
            fun cerrar() { region?.let { regiones += it }; region = null }
            fun lineas(t: String, hondo: Int) {
                for (l0 in t.trimStart('\uFEFF').replace(Regex("/\\*[\\s\\S]*?\\*/"), " ").lineSequence()) {
                    if (regiones.size > 4096) return
                    var l = l0.substringBefore("//").trim()
                    if (l.startsWith("#define")) { l.split(Regex("\\s+"), 3).takeIf { it.size == 3 && it[1].startsWith("$") }?.let { definidos.add(it[1] to it[2]); definidos.sortByDescending { d -> d.first.length } }; continue }
                    if (l.startsWith("#include")) { if (hondo < 8) l.substringAfter('"', "").substringBefore('"').takeIf { it.isNotEmpty() }?.let { otro(it.replace('\\', '/')) }?.let { lineas(it, hondo + 1) }; continue }
                    for ((k, v) in definidos) if ('$' in l) l = l.replace(k, v)
                    var i = 0
                    while (i < l.length) {
                        if (l[i] == '<') {
                            val f = l.indexOf('>', i); if (f < 0) break
                            cerrar(); control = false
                            when (l.substring(i + 1, f).trim().lowercase()) {
                                "control" -> control = true
                                "global" -> { nivel = 0; niveles.forEach { it.clear() } }
                                "master" -> { nivel = 1; for (k in 1..3) niveles[k].clear() }
                                "group" -> { nivel = 2; for (k in 2..3) niveles[k].clear() }
                                "region" -> { nivel = 3; region = HashMap<String, String>().also { r -> for (k in 0..2) r.putAll(niveles[k]) } }
                                else -> { nivel = 3; region = null }
                            }
                            i = f + 1; continue
                        }
                        val f = l.indexOf('<', i).let { if (it < 0) l.length else it }; val trozo = l.substring(i, f); i = f
                        val claves = CLAVE.findAll(trozo).toList()
                        claves.forEachIndexed { j, m ->
                            val k = m.groupValues[1].lowercase(); var v = trozo.substring(m.range.last + 1, claves.getOrNull(j + 1)?.range?.first ?: trozo.length).trim()
                            if (control) { if (k == "default_path") ruta = v.replace('\\', '/') else if (k == "octave_offset") octava = 12 * (v.toIntOrNull() ?: 0) else if (k.startsWith("set_cc")) k.drop(6).toIntOrNull()?.let { controles[it] = v.toDoubleOrNull()?.toInt() ?: 0 }; return@forEachIndexed }
                            if (k == "sample") v = ruta + v.replace('\\', '/')
                            if (octava != 0 && k in listOf("key", "lokey", "hikey", "pitch_keycenter")) (v.toIntOrNull() ?: Reparto.nota(v))?.let { v = (it + octava).toString() }
                            (region ?: if (nivel < 3) niveles[nivel] else null)?.put(k, v)
                        }
                    }
                }
            }
            lineas(texto, 0); cerrar()
            return Sfz(regiones, controles)
        }
    }
}
