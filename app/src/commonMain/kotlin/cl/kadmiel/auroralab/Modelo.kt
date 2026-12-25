package cl.kadmiel.auroralab

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Lo que la interfaz necesita del motor. */
interface Motor {
    fun param(p: Int, v: Float)
    fun leerParam(p: Int): Float
    /** Cuatro números por nota: inicio, largo, altura y fuerza. */
    fun patron(compases: Int, notas: FloatArray)
    fun tempo(v: Float)
    fun shuffle(v: Float, semicorcheas: Boolean)
    fun metronomo(activo: Boolean, volumen: Float)
    fun tocar()
    fun detener()
    fun silencio()
    fun notaOn(n: Int, fuerza: Float)
    fun notaOff(n: Int)
    fun aprender(p: Int)
    fun asignar(cc: Int, p: Int)
    /** Cinco números por evento: tipo, a, b, posición y parámetro. */
    fun eventos(destino: DoubleArray): Int
    fun posicion(): Double
    fun nivel(): Float
    fun carga(): Float
    fun onda(destino: FloatArray)
}

/** Lo que cambia entre Android, Windows y Linux. */
interface Sistema {
    fun leer(nombre: String): String?
    fun escribir(nombre: String, texto: String)
    fun exportar(nombre: String, texto: String)
    fun compartir(nombre: String, texto: String)
    fun importar(listo: (nombre: String, texto: String) -> Unit)
    /** 0 automático, 1 AAudio, 2 OpenSL ES. */
    fun audio(api: Int)
    fun estadoAudio(): String
    val version: String
}

/** El orden coincide con el del motor. La clave es la que se guarda en los archivos. */
enum class P(val clave: String, val nombre: String, val inicial: Float, val centrado: Boolean = false) {
    CORTE("corte", "Corte", .34f), RESO("resonancia", "Resonancia", .68f), ENV("envolvente", "Envolvente", .56f),
    CAIDA("caida", "Caída", .42f), ACENTO("acento", "Acento", .7f), SAT("saturacion", "Saturación", .4f),
    AFINAR("afinar", "Afinar", .5f, true), RITMO("vaiven_ritmo", "Ritmo", .3f), FONDO("vaiven_fondo", "Fondo", 0f),
    DESLIZAR("deslizar", "Deslizar", .35f), ONDA("onda", "Onda", 0f), VOLUMEN("volumen", "Volumen", .75f)
}

data class Nota(val id: Int, val inicio: Float, val altura: Int, val largo: Float, val fuerza: Float, val elegida: Boolean = false)
data class Patron(val compases: Int = 1, val notas: List<Nota> = emptyList()) {
    val pasos get() = compases * 16
    val visibles get() = notas.filter { it.inicio < pasos }
    fun paraMotor(): FloatArray = visibles.flatMap { listOf(it.inicio, it.largo, it.altura.toFloat(), it.fuerza) }.toFloatArray()
}

data class Preset(val nombre: String, val valores: Map<P, Float>) {
    fun valor(p: P) = valores[p] ?: p.inicial
}

object Fabrica {
    private fun de(n: String, vararg v: Pair<P, Float>) = Preset(n, v.toMap())
    val presets = listOf(
        de("Neblina"),
        de("Goma", P.CORTE to .2f, P.RESO to .42f, P.ENV to .72f, P.CAIDA to .28f, P.SAT to .15f),
        de("Filo", P.CORTE to .46f, P.RESO to .88f, P.ENV to .5f, P.CAIDA to .6f, P.SAT to .7f),
        de("Subsuelo", P.CORTE to .22f, P.RESO to .1f, P.ENV to .18f, P.CAIDA to .3f, P.ONDA to 1f, P.SAT to .3f, P.VOLUMEN to .85f),
        de("Garúa", P.CORTE to .4f, P.RESO to .6f, P.ENV to .3f, P.RITMO to .22f, P.FONDO to .45f, P.ONDA to 1 / 3f),
        de("Ceniza", P.CORTE to .3f, P.RESO to .8f, P.ENV to .66f, P.CAIDA to .2f, P.SAT to .95f, P.ACENTO to .9f, P.VOLUMEN to .65f),
        de("Junco", P.CORTE to .55f, P.RESO to .25f, P.ENV to .25f, P.CAIDA to .5f, P.ONDA to 2 / 3f, P.DESLIZAR to .6f, P.SAT to .2f),
        de("Turbina", P.CORTE to .34f, P.RESO to .75f, P.ENV to .4f, P.RITMO to .62f, P.FONDO to .6f, P.SAT to .5f)
    )
}

object Archivos {
    const val EXTENSION = "aurora"
    private const val FORMATO = "auroralab-preset"

    private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.floatOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.ent(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.tex(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.sino(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull

    private fun valores(v: Map<P, Float>) = buildJsonObject { P.entries.forEach { put(it.clave, v[it] ?: it.inicial) } }
    private fun valores(o: JsonObject?) = P.entries.mapNotNull { p -> o?.num(p.clave)?.let { p to it.coerceIn(0f, 1f) } }.toMap()

    fun nombreDe(preset: String) = preset.map { if (it.isLetterOrDigit() || it in " _-") it else ' ' }.joinToString("").trim().ifEmpty { "Preset" } + "." + EXTENSION
    fun limpiar(nombre: String) = nombre.filter { it >= ' ' }.trim().take(24)

    fun preset(p: Preset): String = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("formato", FORMATO); put("version", 1); put("maquina", "acida"); put("nombre", p.nombre); put("parametros", valores(p.valores))
    })

    /** Devuelve null si el archivo no es un preset de Ácida. */
    fun preset(texto: String): Preset? = runCatching {
        val o = Json.parseToJsonElement(texto.trimStart('\uFEFF')).jsonObject
        if (o.tex("formato") != FORMATO || o.tex("maquina") != "acida") return null
        val v = o["parametros"] as? JsonObject ?: return null
        Preset(limpiar(o.tex("nombre") ?: "").ifEmpty { "Importado" }, valores(v))
    }.getOrNull()

    data class Sesion(
        val valores: Map<P, Float> = Fabrica.presets[0].valores, val preset: String = "Neblina", val patrones: Map<String, Patron> = emptyMap(), val actual: String = "A1",
        val tempo: Int = 124, val shuffle: Float = 0f, val shuffle16: Boolean = true, val volMetro: Float = .5f, val api: Int = 0, val octava: Int = 36,
        val controles: Map<Int, P> = emptyMap(), val propios: List<Preset> = emptyList()
    )

    fun sesion(s: Sesion): String = buildJsonObject {
        put("formato", "auroralab-sesion"); put("version", 1); put("parametros", valores(s.valores)); put("preset", s.preset); put("actual", s.actual)
        put("tempo", s.tempo); put("shuffle", s.shuffle); put("shuffle16", s.shuffle16); put("volMetro", s.volMetro); put("api", s.api); put("octava", s.octava)
        put("controles", buildJsonObject { s.controles.forEach { (cc, p) -> put(cc.toString(), p.clave) } })
        put("patrones", buildJsonObject {
            s.patrones.forEach { (k, p) ->
                put(k, buildJsonObject {
                    put("compases", p.compases)
                    put("notas", buildJsonArray { p.notas.forEach { n -> add(buildJsonArray { add(JsonPrimitive(n.inicio)); add(JsonPrimitive(n.altura)); add(JsonPrimitive(n.largo)); add(JsonPrimitive(n.fuerza)) }) } })
                })
            }
        })
        put("propios", buildJsonArray { s.propios.forEach { p -> add(buildJsonObject { put("nombre", p.nombre); put("parametros", valores(p.valores)) }) } })
    }.toString()

    fun sesion(texto: String, id: () -> Int): Sesion? = runCatching {
        val o = Json.parseToJsonElement(texto).jsonObject
        val d = Sesion()
        Sesion(
            valores = valores(o["parametros"] as? JsonObject), preset = o.tex("preset") ?: d.preset,
            patrones = (o["patrones"] as? JsonObject).orEmpty().mapNotNull { (k, v) ->
                if (!Regex("[A-H][1-8]").matches(k)) return@mapNotNull null
                val p = v.jsonObject
                k to Patron((p.ent("compases") ?: 1).coerceIn(1, 8), (p["notas"] as? JsonArray).orEmpty().mapNotNull { n ->
                    val a = (n as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.floatOrNull } ?: return@mapNotNull null
                    if (a.size < 4) null else Nota(id(), a[0].coerceIn(0f, 127.9f), a[1].toInt().coerceIn(0, 127), a[2].coerceIn(.0625f, 128f), a[3].coerceIn(0f, 1f))
                })
            }.toMap(),
            actual = o.tex("actual")?.takeIf { Regex("[A-H][1-8]").matches(it) } ?: "A1", tempo = (o.ent("tempo") ?: d.tempo).coerceIn(60, 200),
            shuffle = (o.num("shuffle") ?: 0f).coerceIn(0f, 1f), shuffle16 = o.sino("shuffle16") ?: true, volMetro = (o.num("volMetro") ?: .5f).coerceIn(0f, 1f),
            api = (o.ent("api") ?: 0).coerceIn(0, 2), octava = (o.ent("octava") ?: 36).coerceIn(12, 84) / 12 * 12,
            controles = (o["controles"] as? JsonObject).orEmpty().mapNotNull { (cc, p) -> val c = cc.toIntOrNull()?.takeIf { it in 0..119 }; val q = P.entries.find { it.clave == (p as? JsonPrimitive)?.contentOrNull }; if (c != null && q != null) c to q else null }.toMap(),
            propios = (o["propios"] as? JsonArray).orEmpty().mapNotNull { v -> val p = v as? JsonObject ?: return@mapNotNull null; Preset(p.tex("nombre") ?: return@mapNotNull null, valores(p["parametros"] as? JsonObject)) }
        )
    }.getOrNull()
}
