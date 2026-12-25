package cl.kadmiel.auroralab

const val PISTAS = 14
/** La salida final se maneja como una pista más. */
const val MASTER = PISTAS
const val PARAMS = 64
/** Desde aquí los parámetros son del canal de mezcla y no de la máquina. */
const val CANAL = 48

/** Lo que la interfaz necesita del motor. */
interface Motor {
    /** 0 deja la pista vacía. Los parámetros vuelven a sus valores iniciales. */
    fun tipo(pista: Int, tipo: Int)
    fun param(pista: Int, p: Int, v: Float)
    /** Cuatro números por nota (inicio, largo, altura y fuerza) y tres por punto (inicio, parámetro y valor). */
    fun patron(pista: Int, compases: Int, notas: FloatArray, puntos: FloatArray)
    fun tempo(v: Float)
    fun shuffle(v: Float, semicorcheas: Boolean)
    fun metronomo(activo: Boolean, volumen: Float)
    fun cancion(activa: Boolean)
    fun zona(desde: Double, hasta: Double, repetir: Boolean)
    fun tocar(desde: Double)
    fun detener()
    fun silencio()
    fun notaOn(pista: Int, n: Int, fuerza: Float)
    fun notaOff(pista: Int, n: Int)
    fun pistaMidi(pista: Int)
    /** El parámetro -1 cancela o suelta. */
    fun aprender(pista: Int, p: Int)
    fun asignar(cc: Int, pista: Int, p: Int)
    /** Cinco números por evento: tipo, a, b, posición y parámetro (pista * 64 + p). */
    fun eventos(destino: DoubleArray): Int
    fun posicion(): Double
    fun sonando(): Boolean
    fun nivel(): Float
    fun niveles(destino: FloatArray)
    /** Los parámetros de una pista como suenan ahora, con la automatización. */
    fun vivos(pista: Int, destino: FloatArray)
    fun carga(): Float
    fun onda(destino: FloatArray)
}

/** Un motor sin salida de audio, para escribir archivos. */
interface MotorAparte : Motor {
    /** Estéreo intercalado. */
    fun render(destino: FloatArray)
    fun cerrar()
}

/** Lo que cambia entre Android, Windows y Linux. */
interface Sistema {
    fun leer(nombre: String): String?
    fun escribir(nombre: String, texto: String): Boolean
    fun borrar(nombre: String)
    fun listar(carpeta: String): List<String>
    /** Ejecuta [escribir] en otro hilo y, si devuelve true, guarda o comparte lo que escribió. */
    fun entregar(nombre: String, compartir: Boolean, escribir: (salida: (ByteArray, Int) -> Unit) -> Boolean)
    fun motorAparte(frecuencia: Int): MotorAparte
    fun importar()
    /** Nombres de las salidas de audio que se pueden elegir; vacío si no hay qué elegir. */
    val salidas: List<String>
    val idioma: String
    /** Si el sistema tiene un menú para compartir. */
    val comparte: Boolean
    fun audio(api: Int)
    fun estadoAudio(): String
    val version: String
    /** Archivo que le corresponde en version.json: android, msi, zip, deb o tar; vacío si no se sabe. */
    val paquete: String
    /** Pregunta por la última versión y entrega el texto de version.json, o null si no hay respuesta. */
    fun consultar(listo: (String?) -> Unit)
    /** Descarga e instala. [sigue] recibe el avance y devuelve false para detener. [fin] recibe el error, o "" si no lo hubo. */
    fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit)
}

/** El índice coincide con el del motor. La clave es la que se guarda en los archivos. */
class Par(val i: Int, val clave: String, val nombre: String, val inicial: Float, val centrado: Boolean = false)

private fun pares(vararg p: Triple<String, String, Float>, centrados: Set<String> = emptySet(), desde: Int = 0) =
    p.mapIndexed { i, (c, n, v) -> Par(desde + i, c, n, v, c in centrados) }

val GOLPES = listOf("Bombo", "Caja", "Palma", "Aro", "Plato", "Abierto", "Tom", "Cencerro")
val NOTAS_PULSO = listOf(36, 38, 39, 37, 42, 46, 45, 56)

/** Notas 27 a 87 de la batería General MIDI, llevadas a los ocho golpes. Igual que en el motor. */
private const val TABLA_GM = "3233333700312164646566564544575446666666774477333336645455300"
fun golpeDe(n: Int) = if (n in 27..87) TABLA_GM[n - 27] - '0' else n and 7

object Ac { const val CORTE = 0; const val RESO = 1; const val ENV = 2; const val CAIDA = 3; const val ACENTO = 4; const val SAT = 5; const val AFINAR = 6; const val RITMO = 7; const val FONDO = 8; const val DESLIZAR = 9; const val ONDA = 10; const val VOLUMEN = 11 }
object Pr { const val ONDA1 = 0; const val ONDA2 = 1; const val DESAFINAR = 2; const val MEZCLA = 3; const val CORTE = 4; const val RESO = 5; const val ENV = 6; const val ATAQUE = 7; const val CAIDA = 8; const val SOSTEN = 9; const val SOLTAR = 10; const val RITMO = 11; const val FONDO = 12; const val VOLUMEN = 13 }
object Ve { const val ATAQUE = 16; const val SOLTAR = 17; const val VAIVEN = 18; const val ANCHURA = 19; const val BRILLO = 20; const val AIRE = 21; const val VOLUMEN = 22 }
object Ca { const val VOLUMEN = 48; const val LADO = 49; const val GRAVES = 50; const val MEDIOS = 51; const val AGUDOS = 52; const val ECO = 53; const val ESPACIO = 54; const val MUDO = 55; const val EFECTO = 56 }
object Ma { const val VOLUMEN = 8; const val EFECTO = 9 }

enum class Tipo(val num: Int, val clave: String, val nombre: String, val bajada: String, val octava: Int, val params: List<Par>) {
    ACIDA(1, "acida", "Ácida", "Bajo ácido", 36, pares(
        Triple("corte", "Corte", .34f), Triple("resonancia", "Resonancia", .68f), Triple("envolvente", "Envolvente", .56f), Triple("caida", "Caída", .42f),
        Triple("acento", "Acento", .7f), Triple("saturacion", "Saturación", .4f), Triple("afinar", "Afinar", .5f), Triple("vaiven_ritmo", "Ritmo", .3f),
        Triple("vaiven_fondo", "Fondo", 0f), Triple("deslizar", "Deslizar", .35f), Triple("onda", "Onda", 0f), Triple("volumen", "Volumen", .75f), centrados = setOf("afinar"))),
    PULSO(2, "pulso", "Pulso", "Caja de ritmos", 36, listOf("bombo", "caja", "palma", "aro", "plato", "abierto", "tom", "cencerro").flatMapIndexed { g, c ->
        listOf(Triple("tono", "Tono", .5f), Triple("golpe", "Golpe", .5f), Triple("caida", "Caída", .5f), Triple("nivel", "Nivel", .75f)).mapIndexed { i, (k, n, v) -> Par(g * 4 + i, "${c}_$k", n, v, i == 0) } }),
    PRISMA(3, "prisma", "Prisma", "Sintetizador", 60, pares(
        Triple("onda1", "Onda 1", 0f), Triple("onda2", "Onda 2", 1 / 3f), Triple("desafinar", "Desafinar", .35f), Triple("mezcla", "Mezcla", .45f), Triple("corte", "Corte", .52f),
        Triple("resonancia", "Resonancia", .25f), Triple("envolvente", "Envolvente", .4f), Triple("ataque", "Ataque", .02f), Triple("caida", "Caída", .45f), Triple("sosten", "Sostén", .6f),
        Triple("soltar", "Soltar", .35f), Triple("vaiven_ritmo", "Ritmo", .3f), Triple("vaiven_fondo", "Fondo", 0f), Triple("volumen", "Volumen", .75f))),
    VELO(4, "velo", "Velo", "Pad armónico", 60, listOf(.95f, .45f, .32f, .55f, .2f, .38f, .12f, .28f, .1f, .2f, .06f, .14f, .05f, .1f, .05f, .07f).mapIndexed { i, v -> Par(i, "armonico${i + 1}", "Armónico", v) } +
        pares(Triple("ataque", "Ataque", .3f), Triple("soltar", "Soltar", .55f), Triple("vaiven", "Vaivén", .35f), Triple("anchura", "Anchura", .6f), Triple("brillo", "Brillo", .5f), Triple("aire", "Aire", .15f), Triple("volumen", "Volumen", .75f), desde = 16))
}

class Efecto(val nombre: String, val a: String, val b: String, val bajada: String, val dibujo: String)
/** El orden es el del motor, desde 1. */
val EFECTOS = listOf(
    Efecto("Compresor", "Umbral", "Cantidad", "Más golpe y cuerpo", "M3 17L12 8l9-3"), Efecto("Distorsión", "Cantidad", "Tono", "Sonido sucio", "M2 15h4V5h5v10h5V5h6"),
    Efecto("Bits", "Pérdida", "Mezcla", "Sonido digital roto", "M2 16v-4h4V8h5V4h4v5h5v6h2"), Efecto("Autofiltro", "Ritmo", "Barrido", "Filtro que se mueve", "M2 8h9c5 0 4 10 9 10M17 4l4 2-4 3"),
    Efecto("Coro", "Ritmo", "Fondo", "Ensancha el sonido", "M2 9c4-7 7-7 10 0s6 7 10 0M2 16c4-7 7-7 10 0s6 7 10 0"), Efecto("Trémolo", "Ritmo", "Fondo", "Sube y baja el volumen", "M3 11v2M7 8v8M12 4v16M17 8v8M21 11v2"))

private fun espacios(desde: Int) = (0..1).flatMap { k -> listOf(Triple("tipo", "Efecto", 0f), Triple("a", "Efecto", .5f), Triple("b", "Efecto", .5f), Triple("encendido", "Efecto", 1f)).mapIndexed { i, (c, n, v) -> Par(desde + k * 4 + i, "efecto${k + 1}_$c", n, v) } }

object Mezcla {
    val canal = pares(Triple("volumen", "Volumen", .75f), Triple("lado", "Lado", .5f), Triple("graves", "Graves", .5f), Triple("medios", "Medios", .5f), Triple("agudos", "Agudos", .5f),
        Triple("eco", "Eco", 0f), Triple("espacio", "Espacio", 0f), Triple("mudo", "Mudo", 0f), centrados = setOf("lado", "graves", "medios", "agudos"), desde = CANAL) + espacios(Ca.EFECTO)
    val master = pares(Triple("eco_tiempo", "Tiempo", 4 / 7f), Triple("eco_repeticion", "Repetición", .4f), Triple("eco_apagado", "Apagado", .4f), Triple("eco_mezcla", "Mezcla", .7f),
        Triple("espacio_tamano", "Tamaño", .45f), Triple("espacio_distancia", "Distancia", .15f), Triple("espacio_apagado", "Apagado", .4f), Triple("espacio_mezcla", "Mezcla", .7f), Triple("volumen", "Volumen", .8f)) + espacios(Ma.EFECTO)
}

data class Nota(val id: Int, val inicio: Float, val altura: Int, val largo: Float, val fuerza: Float, val elegida: Boolean = false)

/** Un punto de automatización: desde ese paso, ese valor. */
data class Punto(val paso: Float, val valor: Float)

data class Patron(val compases: Int = 1, val notas: List<Nota> = emptyList(), val curvas: Map<Int, List<Punto>> = emptyMap()) {
    val pasos get() = compases * 16
    val vacio get() = notas.isEmpty() && curvas.isEmpty()
    /** Une con rectas los puntos cercanos y sostiene el valor entre los lejanos. */
    fun puntos(emitir: (paso: Float, p: Int, v: Float) -> Unit) = curvas.forEach { (i, l0) ->
        val l = l0.filter { it.paso < pasos }
        if (l.isEmpty()) return@forEach
        var antes = -1f
        fun va(t: Float, v: Float) { if (v != antes) { emitir(t, i, v); antes = v } }
        va(0f, l[0].valor)
        l.forEachIndexed { k, a ->
            va(a.paso, a.valor)
            val b = l.getOrNull(k + 1) ?: return@forEachIndexed
            val d = b.paso - a.paso
            if (d <= 2.01f) { var t = .125f; while (t < d) { va(a.paso + t, a.valor + (b.valor - a.valor) * t / d); t += .125f } }
        }
    }
    val visibles get() = notas.filter { it.inicio < pasos }
}

/** Un trozo de la canción. Si es más largo que su patrón, el patrón se repite. */
data class Clip(val id: Int, val inicio: Int, val largo: Int, val patron: String, val elegido: Boolean = false) { val fin get() = inicio + largo }

data class Pista(
    val id: Int, val tipo: Tipo, val nombre: String = tipo.nombre, val valores: List<Float> = iniciales(tipo), val preset: String = Fabrica.de(tipo)[0].nombre,
    val patrones: Map<String, Patron> = emptyMap(), val actual: String = "A1", val octava: Int = tipo.octava, val clips: List<Clip> = emptyList(), val solo: Boolean = false
) {
    val mudo get() = valores[Ca.MUDO] > .5f
    val patron get() = patrones[actual] ?: Patron()
    fun lleno(k: String) = patrones[k]?.vacio == false
    val automatizados get() = patrones.values.flatMapTo(HashSet()) { it.curvas.keys }
    fun con(p: Int, v: Float) = copy(valores = valores.toMutableList().also { it[p] = v })
    fun con(m: Map<Int, Float>) = copy(valores = valores.toMutableList().also { l -> m.forEach { (p, v) -> l[p] = v } })

    companion object {
        fun iniciales(t: Tipo) = MutableList(PARAMS) { 0f }.also { l -> t.params.forEach { l[it.i] = it.inicial }; Mezcla.canal.forEach { l[it.i] = it.inicial } }.toList()
    }
}

data class Proyecto(
    val nombre: String = "", val pistas: List<Pista> = emptyList(), val sel: Int = 0, val master: List<Float> = Mezcla.master.map { it.inicial },
    val tempo: Int = 124, val shuffle: Float = 0f, val shuffle16: Boolean = true,
    val cancion: Boolean = false, val repetir: Boolean = false, val zona: Pair<Int, Int>? = null
) {
    val pista get() = pistas.find { it.id == sel } ?: pistas.first()
    val compases get() = pistas.maxOfOrNull { p -> p.clips.maxOfOrNull { it.fin } ?: 0 } ?: 0
    fun cambiar(id: Int, f: (Pista) -> Pista) = copy(pistas = pistas.map { if (it.id == id) f(it) else it })

    /** Todas las notas de una pista a lo largo de la canción, para el motor. */
    fun corrido(p: Pista): FloatArray {
        val total = compases * 16f
        val l = ArrayList<Float>()
        for (c in p.clips) {
            val pt = p.patrones[c.patron] ?: continue
            var d = c.inicio
            while (d < c.fin) {
                for (n in pt.visibles) {
                    val t = d * 16 + n.inicio
                    if (t < c.fin * 16) { l += t; l += minOf(n.largo, total - t); l += n.altura.toFloat(); l += n.fuerza }
                }
                d += pt.compases
            }
        }
        return l.toFloatArray()
    }

    /** La automatización de toda la canción. Al terminar un trozo, cada perilla vuelve a lo elegido. */
    fun corridoPuntos(p: Pista): FloatArray {
        if (p.patrones.values.all { it.curvas.isEmpty() }) return FloatArray(0)
        val l = ArrayList<Float>()
        for (c in p.clips.sortedBy { it.inicio }) {
            val pt = p.patrones[c.patron]?.takeIf { it.curvas.isNotEmpty() } ?: continue
            var d = c.inicio
            while (d < c.fin) { pt.puntos { t, i, v -> if (d * 16 + t < c.fin * 16) { l += d * 16 + t; l += i.toFloat(); l += v } }; d += pt.compases }
            pt.curvas.keys.forEach { l += c.fin * 16f; l += it.toFloat(); l += p.valores[it] }
        }
        return l.toFloatArray()
    }

    /** Lo que se escribe en un archivo: la canción o, si se pide, el patrón que está puesto. */
    fun paraArchivo(patron: Boolean): Proyecto {
        if (!patron && compases > 0) return copy(cancion = true)
        val n = pistas.maxOf { it.patron.compases }.let { if (it < 4) 4 else it }
        return copy(cancion = true, zona = null, repetir = false, pistas = pistas.map { it.copy(clips = listOf(Clip(0, 0, n, it.actual))) })
    }
}

data class Preset(val tipo: Tipo, val nombre: String, val valores: Map<Int, Float>) {
    fun valor(p: Par) = valores[p.i] ?: p.inicial
    fun todos() = tipo.params.associate { it.i to valor(it) }
}

object Fabrica {
    private fun a(n: String, vararg v: Pair<Int, Float>) = Preset(Tipo.ACIDA, n, v.toMap())
    private fun s(n: String, vararg v: Pair<Int, Float>) = Preset(Tipo.PRISMA, n, v.toMap())
    /** Tono, golpe, caída y nivel de cada golpe, de 0 a 100. */
    private fun p(n: String, vararg g: List<Int>) = Preset(Tipo.PULSO, n, g.flatMapIndexed { i, l -> l.mapIndexed { j, v -> i * 4 + j to v / 100f } }.toMap())

    private val acida = listOf(
        a("Neblina"),
        a("Goma", Ac.CORTE to .2f, Ac.RESO to .42f, Ac.ENV to .72f, Ac.CAIDA to .28f, Ac.SAT to .15f),
        a("Filo", Ac.CORTE to .46f, Ac.RESO to .88f, Ac.ENV to .5f, Ac.CAIDA to .6f, Ac.SAT to .7f),
        a("Subsuelo", Ac.CORTE to .22f, Ac.RESO to .1f, Ac.ENV to .18f, Ac.CAIDA to .3f, Ac.ONDA to 1f, Ac.SAT to .3f, Ac.VOLUMEN to .85f),
        a("Garúa", Ac.CORTE to .4f, Ac.RESO to .6f, Ac.ENV to .3f, Ac.RITMO to .22f, Ac.FONDO to .45f, Ac.ONDA to 1 / 3f),
        a("Ceniza", Ac.CORTE to .3f, Ac.RESO to .8f, Ac.ENV to .66f, Ac.CAIDA to .2f, Ac.SAT to .95f, Ac.ACENTO to .9f, Ac.VOLUMEN to .65f),
        a("Junco", Ac.CORTE to .55f, Ac.RESO to .25f, Ac.ENV to .25f, Ac.CAIDA to .5f, Ac.ONDA to 2 / 3f, Ac.DESLIZAR to .6f, Ac.SAT to .2f),
        a("Turbina", Ac.CORTE to .34f, Ac.RESO to .75f, Ac.ENV to .4f, Ac.RITMO to .62f, Ac.FONDO to .6f, Ac.SAT to .5f),
        a("Cuerda", Ac.CORTE to .38f, Ac.RESO to .12f, Ac.ENV to .34f, Ac.CAIDA to .4f, Ac.ACENTO to .3f, Ac.SAT to .22f, Ac.DESLIZAR to .1f, Ac.VOLUMEN to .8f)
    )
    private val pulso = listOf(
        p("Galpón"),
        p("Cemento", listOf(40, 70, 60, 85), listOf(38, 70, 62, 78), listOf(45, 60, 60, 70), listOf(40, 60, 40, 70), listOf(45, 60, 40, 68), listOf(45, 60, 55, 65), listOf(38, 60, 55, 75), listOf(40, 50, 40, 60)),
        p("Papel", listOf(60, 35, 28, 78), listOf(66, 75, 25, 68), listOf(62, 40, 25, 66), listOf(65, 70, 20, 66), listOf(66, 70, 25, 64), listOf(62, 60, 32, 60), listOf(64, 40, 30, 70), listOf(62, 60, 20, 55)),
        p("Trueno", listOf(30, 55, 92, 85), listOf(30, 60, 85, 76), listOf(32, 60, 88, 70), listOf(30, 60, 80, 70), listOf(34, 40, 55, 66), listOf(32, 40, 85, 62), listOf(30, 70, 88, 78), listOf(28, 50, 80, 58)),
        p("Juguete", listOf(76, 85, 35, 78), listOf(80, 40, 30, 68), listOf(80, 60, 30, 66), listOf(82, 40, 45, 68), listOf(80, 20, 35, 66), listOf(78, 20, 45, 62), listOf(80, 80, 40, 72), listOf(80, 80, 45, 62))
    )
    private val prisma = listOf(
        s("Rocío"),
        s("Cristal", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 1f, Pr.DESAFINAR to .2f, Pr.CORTE to .55f, Pr.RESO to .3f, Pr.ENV to .55f, Pr.ATAQUE to 0f, Pr.CAIDA to .4f, Pr.SOSTEN to .05f, Pr.SOLTAR to .45f, Pr.VOLUMEN to .85f),
        s("Tecla", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 0f, Pr.MEZCLA to .3f, Pr.DESAFINAR to .15f, Pr.CORTE to .46f, Pr.RESO to .1f, Pr.ENV to .5f, Pr.ATAQUE to 0f, Pr.CAIDA to .58f, Pr.SOSTEN to .22f, Pr.SOLTAR to .3f, Pr.VOLUMEN to .82f),
        s("Tubos", Pr.ONDA1 to 1f, Pr.ONDA2 to 2 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .12f, Pr.CORTE to .75f, Pr.RESO to .05f, Pr.ENV to 0f, Pr.ATAQUE to .06f, Pr.SOSTEN to 1f, Pr.SOLTAR to .15f, Pr.VOLUMEN to .7f),
        s("Púa", Pr.ONDA1 to 0f, Pr.ONDA2 to 1 / 3f, Pr.MEZCLA to .35f, Pr.DESAFINAR to .22f, Pr.CORTE to .42f, Pr.RESO to .22f, Pr.ENV to .62f, Pr.ATAQUE to 0f, Pr.CAIDA to .36f, Pr.SOSTEN to .1f, Pr.SOLTAR to .28f, Pr.VOLUMEN to .82f),
        s("Cuerdas", Pr.ONDA1 to 0f, Pr.ONDA2 to 0f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .55f, Pr.CORTE to .56f, Pr.RESO to .08f, Pr.ENV to .12f, Pr.ATAQUE to .32f, Pr.SOSTEN to .9f, Pr.SOLTAR to .5f, Pr.VOLUMEN to .7f),
        s("Nube", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 0f, Pr.MEZCLA to .4f, Pr.DESAFINAR to .6f, Pr.CORTE to .4f, Pr.RESO to .15f, Pr.ENV to .15f, Pr.ATAQUE to .5f, Pr.SOSTEN to .9f, Pr.SOLTAR to .7f, Pr.RITMO to .12f, Pr.FONDO to .22f, Pr.VOLUMEN to .8f),
        s("Bronce", Pr.ONDA1 to 0f, Pr.ONDA2 to 0f, Pr.DESAFINAR to .3f, Pr.CORTE to .4f, Pr.RESO to .15f, Pr.ENV to .55f, Pr.ATAQUE to .16f, Pr.CAIDA to .55f, Pr.SOSTEN to .7f, Pr.SOLTAR to .22f, Pr.VOLUMEN to .75f),
        s("Caña", Pr.ONDA1 to 1 / 3f, Pr.ONDA2 to 2 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .08f, Pr.CORTE to .5f, Pr.RESO to .2f, Pr.ENV to .2f, Pr.ATAQUE to .12f, Pr.SOSTEN to .85f, Pr.SOLTAR to .18f, Pr.VOLUMEN to .72f),
        s("Punta", Pr.ONDA1 to 0f, Pr.ONDA2 to 1 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .4f, Pr.CORTE to .66f, Pr.RESO to .4f, Pr.ENV to .3f, Pr.ATAQUE to .02f, Pr.SOSTEN to .8f, Pr.SOLTAR to .25f, Pr.VOLUMEN to .72f)
    )
    /** Dieciséis armónicos y después ataque, soltar, vaivén, anchura, brillo y aire, de 0 a 100. */
    private fun v(n: String, armonicos: List<Int>, vararg r: Int) = Preset(Tipo.VELO, n, armonicos.mapIndexed { i, x -> i to x / 100f }.toMap() + r.mapIndexed { i, x -> Ve.ATAQUE + i to x / 100f })
    private val velo = listOf(
        Preset(Tipo.VELO, "Austral", emptyMap()),
        v("Glaciar", listOf(90, 10, 60, 5, 45, 4, 34, 3, 26, 2, 20, 2, 15, 1, 11, 1), 55, 75, 45, 80, 62, 25),
        v("Lenga", listOf(95, 70, 25, 40, 10, 12, 5, 14, 3, 4, 2, 3, 1, 1, 1, 1), 22, 45, 20, 45, 38, 6),
        v("Órgano viejo", listOf(85, 80, 60, 70, 8, 45, 5, 55, 4, 6, 3, 30, 2, 2, 2, 36), 4, 18, 55, 35, 60, 4),
        v("Niebla", listOf(70, 30, 12, 8, 4, 3, 2, 1, 1, 1, 0, 0, 0, 0, 0, 0), 62, 85, 60, 90, 30, 62),
        v("Vitral", listOf(80, 35, 50, 30, 42, 26, 36, 22, 30, 18, 25, 15, 21, 12, 17, 10), 30, 60, 30, 70, 72, 10),
        v("Quena", listOf(95, 18, 34, 8, 12, 4, 5, 2, 2, 1, 1, 0, 0, 0, 0, 0), 14, 22, 50, 15, 48, 55)
    )
    fun de(t: Tipo) = when (t) { Tipo.ACIDA -> acida; Tipo.PULSO -> pulso; Tipo.PRISMA -> prisma; Tipo.VELO -> velo }
    fun preset(t: Tipo, nombre: String) = de(t).first { it.nombre == nombre }
}

/** La canción de muestra con la que se abre la app por primera vez. */
fun muestra(id: () -> Int): Proyecto {
    fun p(t: String, golpes: Boolean = false) = Patron(1, t.split(' ').map { n -> val (i, a, l, f) = n.split(','); Nota(id(), i.toFloat(), if (golpes) NOTAS_PULSO[a.toInt()] else a.toInt(), l.toFloat(), f.toFloat()) })
    fun c(vararg t: Pair<IntRange, String>) = t.map { (r, k) -> Clip(id(), r.first, r.last - r.first + 1, k) }
    return Proyecto("Viento sur", listOf(
        Pista(0, Tipo.ACIDA, patrones = mapOf(
            "A1" to p("0,36,1,1 2,36,1,.7 3,46,1,.7 5,36,1.5,.7 6,39,2,1 8,36,1,.7 10,43,1,.8 11,36,1,1 13,41,1.5,.7 14,46,1,.8 15,39,1,.7"),
            "A2" to p("0,36,3,1 4,36,1,.7 6,43,1.5,.8 7,46,1,1 8,39,2,.8 11,36,1,.7 12,41,2.5,.9 14,43,1,.7 15,46,1,1")),
            clips = c(4..6 to "A1", 7..7 to "A2", 8..10 to "A1", 11..11 to "A2", 12..13 to "A1")).con(Ca.ECO, .3f),
        Pista(1, Tipo.PULSO, patrones = mapOf(
            "A1" to p("0,0,1,1 4,0,1,.9 8,0,1,1 12,0,1,.9 4,2,1,.8 12,2,1,.9 3,4,1,.5 7,4,1,.5 11,4,1,.5 15,4,1,.6 2,5,1,.7 6,5,1,.7 10,5,1,.7 14,5,1,.7 7,3,1,.6 10,3,1,.6", true),
            "A2" to p("0,0,1,1 4,0,1,.9 8,0,1,1 12,0,1,.9 4,1,1,.9 12,1,1,1 15,1,1,.5 2,5,1,.7 6,5,1,.7 10,5,1,.7 14,5,1,.7 13,6,1,.7 14,6,1,.8 3,7,1,.5", true)),
            clips = c(2..6 to "A1", 7..7 to "A2", 8..11 to "A1", 12..13 to "A2")).con(Ca.ESPACIO, .22f),
        Pista(2, Tipo.PRISMA, patrones = mapOf(
            "A1" to p("3,67,1,.8 6,70,1,.8 9,63,1,.7 12,65,1,.8 14,67,1,.9"),
            "A2" to p("0,60,1,.8 2,63,1,.7 4,67,1,.8 6,70,1,.9 8,67,1,.7 10,63,1,.7 12,65,1,.8 14,63,1,.7")),
            clips = c(6..7 to "A1", 8..9 to "A2", 12..13 to "A1")).con(mapOf(Ca.ECO to .45f, Ca.ESPACIO to .4f, Ca.EFECTO to .5f)),
        Pista(3, Tipo.VELO, patrones = mapOf(
            "A1" to p("0,60,8,.8 0,63,8,.8 0,67,8,.8 8,63,8,.8 8,67,8,.8 8,70,8,.8"),
            "A2" to p("0,60,8,.8 0,63,8,.8 0,68,8,.8 8,62,8,.8 8,65,8,.8 8,70,8,.8")),
            clips = c(0..3 to "A1", 8..9 to "A1", 10..11 to "A2", 12..13 to "A1")).con(mapOf(Ca.ESPACIO to .5f, Ca.VOLUMEN to .62f))
    ))
}
