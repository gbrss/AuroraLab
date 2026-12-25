package cl.kadmiel.auroralab

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Presets, canciones y ajustes, como texto JSON. Todo lo que se lee se revisa y se acota. */
object Archivos {
    const val PRESET = "aurora"
    const val CANCION = "auroralab"
    private val CLAVE = Regex("[A-H][1-8]")

    private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.floatOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.ent(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.tex(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.sino(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.lista(k: String) = (this[k] as? JsonArray).orEmpty()
    private fun JsonElement.numeros() = (this as? JsonArray)?.map { (it as? JsonPrimitive)?.floatOrNull?.takeIf { v -> v.isFinite() } ?: return null }

    private fun raiz(texto: String) = runCatching { Json.parseToJsonElement(texto.trimStart('\uFEFF')) as? JsonObject }.getOrNull()
    private fun valores(l: List<Par>, v: (Par) -> Float) = buildJsonObject { l.forEach { put(it.clave, v(it)) } }
    private fun valores(l: List<Par>, o: JsonObject?) = l.mapNotNull { p -> o?.num(p.clave)?.let { p.i to it.coerceIn(0f, 1f) } }.toMap()
    private fun tipo(clave: String?) = Tipo.entries.find { it.clave == clave }

    fun limpiar(nombre: String, max: Int = 24) = nombre.filter { it >= ' ' }.trim().take(max).trim()
    fun nombreDe(t: String, ext: String) = t.map { if (it.isLetterOrDigit() || it in " _-") it else ' ' }.joinToString("").trim().ifEmpty { "Sin nombre" } + "." + ext

    fun preset(p: Preset): String = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("formato", "auroralab-preset"); put("version", 1); put("maquina", p.tipo.clave); put("nombre", p.nombre); put("parametros", valores(p.tipo.params) { p.valor(it) })
    })
    /** Devuelve null si el texto no es un preset. */
    fun preset(texto: String): Preset? {
        val o = raiz(texto) ?: return null
        val t = tipo(o.tex("maquina")) ?: return null
        val v = o.obj("parametros") ?: return null
        if (o.tex("formato") != "auroralab-preset") return null
        return Preset(t, limpiar(o.tex("nombre") ?: "").ifEmpty { "Importado" }, valores(t.params, v))
    }

    /** Los nombres de los parámetros del canal llevan prefijo: "volumen" existe también en las máquinas. */
    private fun claves(t: Tipo) = t.params.associate { it.clave to it.i } + Mezcla.canal.associate { "canal." + it.clave to it.i }

    private fun patrones(t: Tipo, m: Map<String, Patron>) = buildJsonObject {
        val nombres = claves(t).entries.associate { (k, v) -> v to k }
        m.filterValues { !it.vacio || it.compases > 1 }.forEach { (k, p) ->
            put(k, buildJsonObject {
                put("compases", p.compases)
                put("notas", buildJsonArray { p.notas.forEach { n -> add(buildJsonArray { add(JsonPrimitive(n.inicio)); add(JsonPrimitive(n.altura)); add(JsonPrimitive(n.largo)); add(JsonPrimitive(n.fuerza)) }) } })
                if (p.curvas.isNotEmpty()) put("curvas", buildJsonObject { p.curvas.forEach { (i, l) -> nombres[i]?.let { n -> put(n, buildJsonArray { l.forEach { q -> add(buildJsonArray { add(JsonPrimitive(q.paso)); add(JsonPrimitive(q.valor)) }) } }) } } })
            })
        }
    }
    private fun patrones(t: Tipo, o: JsonObject?, id: () -> Int): Map<String, Patron> = o.orEmpty().mapNotNull { (k, v) ->
        if (!CLAVE.matches(k)) return@mapNotNull null
        val p = v as? JsonObject ?: return@mapNotNull null
        k to Patron((p.ent("compases") ?: 1).coerceIn(1, 8), p.lista("notas").mapNotNull { n ->
            val a = n.numeros()?.takeIf { it.size >= 4 } ?: return@mapNotNull null
            Nota(id(), a[0].coerceIn(0f, 127.9f), a[1].toInt().coerceIn(0, 127), a[2].coerceIn(.02f, 4096f), a[3].coerceIn(0f, 1f))
        }, p.obj("curvas").orEmpty().mapNotNull { (n, l) ->
            val i = claves(t)[n] ?: return@mapNotNull null
            val q = (l as? JsonArray).orEmpty().mapNotNull { x -> x.numeros()?.takeIf { it.size >= 2 }?.let { Punto(it[0].coerceIn(0f, 127.9f), it[1].coerceIn(0f, 1f)) } }.sortedBy { it.paso }
            if (q.isEmpty()) null else i to q
        }.toMap())
    }.toMap()

    fun cancion(p: Proyecto): String = buildJsonObject {
        put("formato", "auroralab-cancion"); put("version", 1); put("nombre", p.nombre); put("tempo", p.tempo); put("shuffle", p.shuffle); put("shuffle16", p.shuffle16)
        put("cancion", p.cancion); put("repetir", p.repetir); put("elegida", p.sel)
        p.zona?.let { (a, b) -> put("zona", buildJsonArray { add(JsonPrimitive(a)); add(JsonPrimitive(b)) }) }
        put("master", valores(Mezcla.master) { p.master[it.i] })
        put("pistas", buildJsonArray { p.pistas.forEach { t -> add(buildJsonObject {
            put("id", t.id); put("maquina", t.tipo.clave); put("nombre", t.nombre); put("preset", t.preset); put("actual", t.actual); put("octava", t.octava); put("solo", t.solo)
            put("parametros", valores(t.tipo.params) { t.valores[it.i] }); put("canal", valores(Mezcla.canal) { t.valores[it.i] })
            put("patrones", patrones(t.tipo, t.patrones))
            put("clips", buildJsonArray { t.clips.forEach { c -> add(buildJsonArray { add(JsonPrimitive(c.inicio)); add(JsonPrimitive(c.largo)); add(JsonPrimitive(c.patron)) }) } })
        }) } })
    }.toString()

    fun cancion(texto: String, id: () -> Int): Proyecto? {
        val o = raiz(texto) ?: return null
        if (o.tex("formato") == "auroralab-sesion") return sesionVieja(o, id)
        if (o.tex("formato") != "auroralab-cancion") return null
        val usados = HashSet<Int>()
        val pistas = o.lista("pistas").mapNotNull { e ->
            val t = e as? JsonObject ?: return@mapNotNull null
            val tipo = tipo(t.tex("maquina")) ?: return@mapNotNull null
            val n = (t.ent("id") ?: -1).takeIf { it in 0 until PISTAS && usados.add(it) } ?: (0 until PISTAS).firstOrNull { usados.add(it) } ?: return@mapNotNull null
            Pista(n, tipo, limpiar(t.tex("nombre") ?: "").ifEmpty { tipo.nombre }, preset = limpiar(t.tex("preset") ?: "Neblina"),
                patrones = patrones(tipo, t.obj("patrones"), id), actual = t.tex("actual")?.takeIf(CLAVE::matches) ?: "A1", octava = (t.ent("octava") ?: tipo.octava).coerceIn(12, 84) / 12 * 12,
                clips = t.lista("clips").mapNotNull { c ->
                    val a = (c as? JsonArray)?.takeIf { it.size == 3 } ?: return@mapNotNull null
                    val i = (a[0] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null; val l = (a[1] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    val k = (a[2] as? JsonPrimitive)?.contentOrNull?.takeIf(CLAVE::matches) ?: return@mapNotNull null
                    if (i !in 0..998 || l < 1) null else Clip(id(), i, l.coerceAtMost(999 - i), k)
                }, solo = t.sino("solo") ?: false
            ).con(valores(tipo.params, t.obj("parametros")) + valores(Mezcla.canal, t.obj("canal")))
        }
        if (pistas.isEmpty()) return null
        val z = o["zona"]?.numeros()?.takeIf { it.size == 2 }?.let { it[0].toInt().coerceIn(0, 998) to it[1].toInt().coerceIn(1, 999) }?.takeIf { it.first < it.second }
        val m = valores(Mezcla.master, o.obj("master"))
        return Proyecto(limpiar(o.tex("nombre") ?: "", 40), pistas, o.ent("elegida")?.takeIf { it in usados } ?: pistas[0].id, Mezcla.master.map { m[it.i] ?: it.inicial },
            (o.ent("tempo") ?: 124).coerceIn(40, 240), (o.num("shuffle") ?: 0f).coerceIn(0f, 1f), o.sino("shuffle16") ?: true, o.sino("cancion") ?: false, o.sino("repetir") ?: false, z)
    }

    /** La versión 0.1.0 guardaba solo Ácida. */
    private fun sesionVieja(o: JsonObject, id: () -> Int): Proyecto {
        val m = muestra(id)
        return m.copy(tempo = (o.ent("tempo") ?: 124).coerceIn(40, 240), shuffle = (o.num("shuffle") ?: 0f).coerceIn(0f, 1f), shuffle16 = o.sino("shuffle16") ?: true).cambiar(0) { p ->
            p.copy(preset = limpiar(o.tex("preset") ?: p.preset), actual = o.tex("actual")?.takeIf(CLAVE::matches) ?: "A1", octava = (o.ent("octava") ?: 36).coerceIn(12, 84) / 12 * 12,
                patrones = patrones(Tipo.ACIDA, o.obj("patrones"), id)).con(valores(Tipo.ACIDA.params, o.obj("parametros")))
        }
    }

    data class Ajustes(val idioma: String = "", val api: Int = 0, val volMetro: Float = .5f, val controles: Map<Int, Int> = emptyMap(), val propios: List<Preset> = emptyList(), val avisar: Boolean = true)

    fun ajustes(a: Ajustes): String = buildJsonObject {
        put("version", 1); put("idioma", a.idioma); put("api", a.api); put("volMetro", a.volMetro); put("avisar", a.avisar)
        put("controles", buildJsonObject { a.controles.forEach { (cc, d) -> put(cc.toString(), d) } })
        put("propios", buildJsonArray { a.propios.forEach { p -> add(buildJsonObject { put("maquina", p.tipo.clave); put("nombre", p.nombre); put("parametros", valores(p.tipo.params) { p.valor(it) }) }) } })
    }.toString()

    fun ajustes(texto: String): Ajustes? {
        val o = raiz(texto) ?: return null
        return Ajustes(o.tex("idioma") ?: "", (o.ent("api") ?: 0).coerceIn(0, 2), (o.num("volMetro") ?: .5f).coerceIn(0f, 1f),
            o.obj("controles").orEmpty().mapNotNull { (cc, d) ->
                val c = cc.toIntOrNull()?.takeIf { it in 0..119 } ?: return@mapNotNull null
                val v = d as? JsonPrimitive
                // Antes se guardaba la clave del parámetro de Ácida.
                val n = v?.intOrNull ?: Tipo.ACIDA.params.find { it.clave == v?.contentOrNull }?.i ?: return@mapNotNull null
                if (n in 0 until PISTAS * PARAMS || n - MASTER * PARAMS in Mezcla.master.indices) c to n else null
            }.toMap(),
            o.lista("propios").mapNotNull { e ->
                val p = e as? JsonObject ?: return@mapNotNull null
                val t = tipo(p.tex("maquina") ?: "acida") ?: return@mapNotNull null
                Preset(t, limpiar(p.tex("nombre") ?: "").ifEmpty { return@mapNotNull null }, valores(t.params, p.obj("parametros")))
            }, o.sino("avisar") ?: true)
    }
}
