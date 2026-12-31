package cl.kadmiel.auroralab

import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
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
    const val SKIN = "auroraskin"
    /** Ocho compases de 7/4. */
    private const val ULTIMO = 223.9f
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
    private fun formulas(f: Pair<String, String>?) = f?.let { (a, b) -> buildJsonArray { add(JsonPrimitive(a)); add(JsonPrimitive(b)) } }
    /** Dos textos cortos, o los de fábrica si faltan. */
    private fun formulas(o: JsonObject?, t: Tipo): Pair<String, String>? = if (t != Tipo.PIXEL) null else o?.lista("formulas")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.filter { c -> c in ' '..'~' }?.take(200) }?.takeIf { it.size == 2 }?.let { it[0] to it[1] } ?: Fabrica.de(t)[0].formulas

    private fun grabaciones(g: Grabaciones?) = g?.let { x -> if (x.instrumento.isNotEmpty()) buildJsonObject { put("instrumento", x.instrumento) } else buildJsonObject { put("zonas", buildJsonArray { x.zonas.forEach { add(zona(it)) } }) } }
    private fun JsonObjectBuilder.lista(k: String, vararg v: Number) = put(k, buildJsonArray { v.forEach { add(JsonPrimitive(it)) } })
    private fun zona(z: Zona) = buildJsonObject {
        put("audio", z.audio); put("nombre", z.nombre); lista("teclas", z.desde, z.hasta); put("raiz", z.raiz)
        if (z.suave != 1 || z.fuerte != 127) lista("fuerza", z.suave, z.fuerte)
        if (z.afinar != 0f) put("afinar", z.afinar); if (z.volumen != 0f) put("volumen", z.volumen); if (z.lado != 0f) put("lado", z.lado)
        if (z.inicio != 0 || z.fin != 0) lista("tramo", z.inicio, z.fin)
        if (z.bucleB != 0) lista("bucle", z.bucle, z.bucleA, z.bucleB, z.cruce, z.caida)
        if (z.alReves) put("al_reves", true); if (z.vueltas > 1) lista("vuelta", z.vuelta, z.vueltas); if (z.grupo != 0) put("grupo", z.grupo)
    }
    private val AUDIO = Regex("#[0-9a-f]{32}|[a-z_0-9]{1,30}\\.ogg"); private val INSTRUMENTO = Regex("[a-z_0-9]{1,30}")
    private fun zona(o: JsonObject): Zona? {
        // Los puntos de una grabación larga no caben justos en un decimal corto: se leen como enteros.
        fun par(k: String) = o.lista(k).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { v -> !v.isNaN() && !v.isInfinite() } }
        fun List<Double>.e(i: Int, min: Int, max: Int, sino: Int) = getOrNull(i)?.coerceIn(min.toDouble(), max.toDouble())?.toInt() ?: sino
        val a = o.tex("audio")?.takeIf(AUDIO::matches) ?: return null; val t = par("teclas"); val f = par("fuerza"); val r = par("tramo"); val b = par("bucle"); val v = par("vuelta"); val m = Int.MAX_VALUE
        val vueltas = v.e(1, 1, 64, 1)
        return Zona(a, limpiar(o.tex("nombre") ?: "", 40), t.e(0, 0, 127, 0), t.e(1, 0, 127, 127), f.e(0, 0, 127, 1), f.e(1, 0, 127, 127), (o.ent("raiz") ?: 60).coerceIn(0, 127), (o.num("afinar") ?: 0f).coerceIn(-24f, 24f), (o.num("volumen") ?: 0f).coerceIn(-60f, 18f), (o.num("lado") ?: 0f).coerceIn(-1f, 1f),
            r.e(0, 0, m, 0), r.e(1, 0, m, 0), b.e(0, 0, 2, 0), b.e(1, 0, m, 0), b.e(2, 0, m, 0), (b.getOrNull(3) ?: 0.0).coerceIn(0.0, 10.0).toFloat(), o.sino("al_reves") ?: false, v.e(0, 0, vueltas - 1, 0), vueltas, (o.ent("grupo") ?: 0).coerceIn(0, 999), (b.getOrNull(4) ?: 0.0).coerceIn(0.0, 400.0).toFloat())
    }
    private fun JsonObjectBuilder.montaje(m: Montaje?) { m?.texto()?.let { (a, b) -> put("modulos", a); put("cables", b) } }
    private fun montaje(o: JsonObject?, t: Tipo) = if (t != Tipo.TRAMA) null else o?.tex("modulos")?.let { Montaje.leer(it, o.tex("cables") ?: "") } ?: Montajes.todos[0].montaje
    private fun letra(o: JsonObject?, t: Tipo) = if (t != Tipo.VERBO) null else o?.tex("letra")?.let(Canto::limpiar)
    private fun grabaciones(o: JsonObject?, t: Tipo): Grabaciones? {
        if (t != Tipo.CINTA && t != Tipo.PULSO && t != Tipo.VERBO) return null
        val g = o?.obj("grabaciones") ?: return if (t == Tipo.CINTA) Fabrica.de(t)[0].grabaciones else null
        g.tex("instrumento")?.takeIf(INSTRUMENTO::matches)?.let { return Grabaciones(it) }
        return Grabaciones(zonas = g.lista("zonas").take(1024).mapNotNull { (it as? JsonObject)?.let(::zona) })
    }
    /** Las grabaciones propias que nombra una canción o un preset. */
    fun propias(g: Collection<Grabaciones?>) = g.flatMap { it?.zonas.orEmpty() }.filter { it.propia }.mapTo(LinkedHashSet()) { it.audio }

    /** Antes de la 0.4.0 había seis efectos de dos perillas. Se pasan a los de ahora con el mismo sonido. */
    private fun efectosViejos(o: JsonObject?, desde: Int): Map<Int, Float> {
        val m = HashMap<Int, Float>()
        for (k in 0..1) {
            val n = "efecto${k + 1}_"; val i = desde + k * POR_EFECTO
            if (o == null || n + "clase" in o || n + "tipo" !in o) continue
            val t = ((o.num(n + "tipo") ?: 0f) * 10).roundToInt().coerceIn(0, 6); val a = (o.num(n + "a") ?: .5f).coerceIn(0f, 1f); val b = (o.num(n + "b") ?: .5f).coerceIn(0f, 1f)
            m[i] = t / 100f; m[i + 1] = a; m[i + 2] = b; EFECTOS.getOrNull(t - 1)?.perillas?.drop(2)?.forEachIndexed { j, p -> m[i + 3 + j] = p.inicial }
            if (t == 3) { m[i + 2] = 1 - a * 9 / 11; m[i + 4] = b }
            m[i + 5] = if ((o.num(n + "encendido") ?: 1f) > .5f) 1f else 0f
        }
        return m
    }
    private fun tipo(clave: String?) = Tipo.entries.find { it.clave == clave }

    fun limpiar(nombre: String, max: Int = 24) = nombre.filter { it >= ' ' }.trim().take(max).trim()
    fun nombreDe(t: String, ext: String) = t.map { if (it.isLetterOrDigit() || it in " _-") it else ' ' }.joinToString("").trim().ifEmpty { "Sin nombre" } + "." + ext

    fun preset(p: Preset): String = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("formato", "auroralab-preset"); put("version", 1); put("maquina", p.tipo.clave); put("nombre", p.nombre); put("parametros", valores(p.tipo.params) { p.valor(it) }); formulas(p.formulas)?.let { put("formulas", it) }; montaje(p.montaje); grabaciones(p.grabaciones)?.let { put("grabaciones", it) }; p.letra?.let { put("letra", it) }
    })
    /** Devuelve null si el texto no es un preset. */
    fun preset(texto: String): Preset? {
        val o = raiz(texto) ?: return null
        val t = tipo(o.tex("maquina")) ?: return null
        val v = o.obj("parametros") ?: return null
        if (o.tex("formato") != "auroralab-preset") return null
        return Preset(t, limpiar(o.tex("nombre") ?: "").ifEmpty { "Importado" }, valores(t.params, v), formulas(o, t), grabaciones(o, t), letra(o, t), montaje(o, t))
    }

    /** Los nombres de los parámetros del canal llevan prefijo: "volumen" existe también en las máquinas. */
    private fun claves(t: Tipo) = t.params.associate { it.clave to it.i } + Mezcla.canal.associate { "canal." + it.clave to it.i }

    private fun patrones(t: Tipo, m: Map<String, Patron>) = buildJsonObject {
        val nombres = claves(t).entries.associate { (k, v) -> v to k }
        m.filterValues { !it.vacio || it.compases > 1 || it.letra != null }.forEach { (k, p) ->
            put(k, buildJsonObject {
                put("compases", p.compases); p.letra?.let { put("letra", it) }
                put("notas", buildJsonArray { p.notas.forEach { n -> add(buildJsonArray { add(JsonPrimitive(n.inicio)); add(JsonPrimitive(n.altura)); add(JsonPrimitive(n.largo)); add(JsonPrimitive(n.fuerza)); if (n.suerte < 1f) add(JsonPrimitive(n.suerte)) }) } })
                if (p.curvas.isNotEmpty()) put("curvas", buildJsonObject { p.curvas.forEach { (i, l) -> nombres[i]?.let { n -> put(n, buildJsonArray { l.forEach { q -> add(buildJsonArray { add(JsonPrimitive(q.paso)); add(JsonPrimitive(q.valor)) }) } }) } } })
            })
        }
    }
    private fun patrones(t: Tipo, o: JsonObject?, id: () -> Int): Map<String, Patron> = o.orEmpty().mapNotNull { (k, v) ->
        if (!CLAVE.matches(k)) return@mapNotNull null
        val p = v as? JsonObject ?: return@mapNotNull null
        k to Patron((p.ent("compases") ?: 1).coerceIn(1, 8), p.lista("notas").mapNotNull { n ->
            val a = n.numeros()?.takeIf { it.size >= 4 } ?: return@mapNotNull null
            Nota(id(), a[0].coerceIn(0f, ULTIMO), a[1].toInt().coerceIn(0, 127), a[2].coerceIn(.02f, 4096f), a[3].coerceIn(0f, 1f), suerte = a.getOrNull(4)?.coerceIn(0f, 1f) ?: 1f)
        }, p.obj("curvas").orEmpty().mapNotNull { (n, l) ->
            val i = claves(t)[n] ?: return@mapNotNull null
            val q = (l as? JsonArray).orEmpty().mapNotNull { x -> x.numeros()?.takeIf { it.size >= 2 }?.let { Punto(it[0].coerceIn(0f, ULTIMO), it[1].coerceIn(0f, 1f)) } }.sortedBy { it.paso }
            if (q.isEmpty()) null else i to q
        }.toMap(), letra(p, t))
    }.toMap()

    /** Lo que reconoce a un respaldo. */
    fun respaldo() = buildJsonObject { put("formato", "auroralab-respaldo"); put("version", 1) }.toString()
    fun esRespaldo(texto: String) = raiz(texto)?.tex("formato") == "auroralab-respaldo"

    fun cancion(p: Proyecto): String = buildJsonObject {
        put("formato", "auroralab-cancion"); put("version", 3); put("nombre", p.nombre); put("tempo", p.tempo); put("shuffle", p.shuffle); put("shuffle16", p.shuffle16)
        put("cancion", p.cancion); put("repetir", p.repetir); put("elegida", p.sel)
        if (p.pulsos != 4) put("pulsos", p.pulsos)
        if (p.escala > 0) { put("escala", Escalas.lista[p.escala].clave); put("raiz", p.raiz) }
        p.zona?.let { (a, b) -> put("zona", buildJsonArray { add(JsonPrimitive(a)); add(JsonPrimitive(b)) }) }
        if (p.secciones.isNotEmpty()) put("secciones", buildJsonArray { p.secciones.forEach { s -> add(buildJsonObject { put("inicio", s.inicio); put("largo", s.largo); put("nombre", s.nombre); put("color", s.color) }) } })
        put("master", valores(Mezcla.master) { p.master[it.i] })
        put("pistas", buildJsonArray { p.pistas.forEach { t -> add(buildJsonObject {
            put("id", t.id); put("maquina", t.tipo.clave); put("nombre", t.nombre); put("preset", t.preset); put("actual", t.actual); put("octava", t.octava); put("solo", t.solo)
            put("parametros", valores(t.tipo.params) { t.valores[it.i] }); put("canal", valores(Mezcla.canal) { t.valores[it.i] }); formulas(t.formulas)?.let { put("formulas", it) }; montaje(t.montaje); grabaciones(t.grabaciones)?.let { put("grabaciones", it) }; if (t.tipo == Tipo.VERBO) put("letra", t.letra)
            put("patrones", patrones(t.tipo, t.patrones))
            put("clips", buildJsonArray { t.clips.forEach { c -> add(buildJsonArray { add(JsonPrimitive(c.inicio)); add(JsonPrimitive(c.largo)); add(JsonPrimitive(c.patron)); if (c.desde > 0) add(JsonPrimitive(c.desde)) }) } })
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
                    val a = (c as? JsonArray)?.takeIf { it.size in 3..4 } ?: return@mapNotNull null
                    val i = (a[0] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null; val l = (a[1] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    val k = (a[2] as? JsonPrimitive)?.contentOrNull?.takeIf(CLAVE::matches) ?: return@mapNotNull null
                    if (i !in 0..998 || l < 1) null else Clip(id(), i, l.coerceAtMost(999 - i), k, desde = ((a.getOrNull(3) as? JsonPrimitive)?.intOrNull ?: 0).coerceIn(0, 999))
                }, solo = t.sino("solo") ?: false
            ).con(valores(tipo.params, t.obj("parametros")) + valores(Mezcla.canal, t.obj("canal")) + efectosViejos(t.obj("canal"), Ca.EFECTO)).copy(formulas = formulas(t, tipo), grabaciones = grabaciones(t, tipo), letra = letra(t, tipo) ?: if (tipo == Tipo.VERBO) tr(LETRA) else "", montaje = montaje(t, tipo))
        }
        if (pistas.isEmpty()) return null
        // Hasta la versión 2, una en Solo y también en silencio no se oía. Ahora Solo manda: se le quita para que suene igual.
        val antigua = (o.ent("version") ?: 1) < 3 && pistas.any { it.solo && !it.mudo }
        val iguales = if (antigua) pistas.map { if (it.solo && it.mudo) it.copy(solo = false) else it } else pistas
        var hasta = 0
        val secciones = o.lista("secciones").mapNotNull { x ->
            val s = x as? JsonObject ?: return@mapNotNull null; val i = s.ent("inicio") ?: return@mapNotNull null; val l = s.ent("largo") ?: return@mapNotNull null
            if (i !in 0..998 || l < 1) null else Seccion(id(), i, l.coerceAtMost(999 - i), limpiar(s.tex("nombre") ?: ""), (s.ent("color") ?: 0).coerceIn(0, Seccion.COLORES - 1))
        }.sortedBy { it.inicio }.filter { s -> (s.inicio >= hasta).also { if (it) hasta = s.fin } }
        val z = o["zona"]?.numeros()?.takeIf { it.size == 2 }?.let { it[0].toInt().coerceIn(0, 998) to it[1].toInt().coerceIn(1, 999) }?.takeIf { it.first < it.second }
        val m = valores(Mezcla.master, o.obj("master")) + efectosViejos(o.obj("master"), Ma.EFECTO)
        return Proyecto(limpiar(o.tex("nombre") ?: "", 40), iguales, o.ent("elegida")?.takeIf { it in usados } ?: pistas[0].id, Mezcla.master.map { m[it.i] ?: it.inicial },
            (o.ent("tempo") ?: 124).coerceIn(40, 240), (o.num("shuffle") ?: 0f).coerceIn(0f, 1f), o.sino("shuffle16") ?: true, o.sino("cancion") ?: false, o.sino("repetir") ?: false, z,
            (o.ent("pulsos") ?: 4).coerceIn(3, 7), secciones, (o.ent("raiz") ?: 0).coerceIn(0, 11), Escalas.lista.indexOfFirst { it.clave == o.tex("escala") }.coerceAtLeast(0)).medido()
    }

    /** La versión 0.1.0 guardaba solo Ácida. */
    private fun sesionVieja(o: JsonObject, id: () -> Int): Proyecto {
        val m = muestra(id)
        return m.copy(tempo = (o.ent("tempo") ?: 124).coerceIn(40, 240), shuffle = (o.num("shuffle") ?: 0f).coerceIn(0f, 1f), shuffle16 = o.sino("shuffle16") ?: true).cambiar(0) { p ->
            p.copy(preset = limpiar(o.tex("preset") ?: p.preset), actual = o.tex("actual")?.takeIf(CLAVE::matches) ?: "A1", octava = (o.ent("octava") ?: 36).coerceIn(12, 84) / 12 * 12,
                patrones = patrones(Tipo.ACIDA, o.obj("patrones"), id)).con(valores(Tipo.ACIDA.params, o.obj("parametros")))
        }
    }

    /** La lista de grabaciones propias, con sus nombres. */
    fun guardadas(l: List<Muestrario.Guardada>): String = buildJsonArray { l.forEach { g -> add(buildJsonObject { put("audio", g.audio); put("nombre", g.nombre); put("segundos", g.segundos); put("bytes", g.bytes) }) } }.toString()
    fun guardadas(texto: String): List<Muestrario.Guardada> = (runCatching { Json.parseToJsonElement(texto) }.getOrNull() as? JsonArray).orEmpty().mapNotNull { x ->
        val o = x as? JsonObject ?: return@mapNotNull null
        Muestrario.Guardada(o.tex("audio")?.takeIf { it.startsWith("#") && AUDIO.matches(it) } ?: return@mapNotNull null, limpiar(o.tex("nombre") ?: "", 40).ifEmpty { "?" }, (o.num("segundos") ?: 0f).coerceAtLeast(0f), (o.ent("bytes") ?: 0).coerceAtLeast(0))
    }

    private fun JsonObjectBuilder.colores(s: Skin) {
        put("nombre", s.nombre); Skin.COLORES.indices.forEach { put(CLAVES[it], Lab.hex(s.colores[it])) }
        put("perillas", s.perillas); put("sombra", s.sombra); put("desenfoque", s.desenfoque)
    }
    private val CLAVES = listOf("fondo", "paneles", "acento", "segundo", "texto")
    private fun skin(o: JsonObject, id: String): Skin? {
        val c = CLAVES.map { Lab.deHex(o.tex(it)) ?: return null }
        return Skin(id, limpiar(o.tex("nombre") ?: "").ifEmpty { "Importado" }, c[0], c[1], c[2], c[3], c[4], (o.ent("perillas") ?: 0).coerceIn(0, 3), "", (o.num("sombra") ?: .42f).coerceIn(0f, 1f), (o.num("desenfoque") ?: .08f).coerceIn(0f, 1f))
    }
    private val FOTO = Regex("[0-9a-f]{32}\\.jpg")
    /** Las propias, como quedan en el equipo: la foto va aparte. */
    fun skins(l: List<Skin>): String = buildJsonArray { l.forEach { s -> add(buildJsonObject { put("id", s.id); colores(s); if (s.imagen.isNotEmpty()) put("imagen", s.imagen) }) } }.toString()
    fun skins(texto: String): List<Skin> = (runCatching { Json.parseToJsonElement(texto) }.getOrNull() as? JsonArray).orEmpty().mapNotNull { x ->
        val o = x as? JsonObject ?: return@mapNotNull null; val id = o.tex("id")?.takeIf { it.startsWith(Skin.PROPIA) } ?: return@mapNotNull null
        skin(o, id)?.copy(imagen = o.tex("imagen")?.takeIf(FOTO::matches) ?: "")
    }.distinctBy { it.id }
    /** Una skin para compartir, con su foto adentro. */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    fun skin(s: Skin, foto: ByteArray?): String = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("formato", "auroralab-skin"); put("version", 1); colores(s); if (foto != null) put("foto", kotlin.io.encoding.Base64.encode(foto))
    })
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    fun skin(texto: String): Pair<Skin, ByteArray?>? {
        val o = raiz(texto)?.takeIf { it.tex("formato") == "auroralab-skin" } ?: return null
        return (skin(o, "") ?: return null) to o.tex("foto")?.takeIf { it.length < 12_000_000 }?.let { runCatching { kotlin.io.encoding.Base64.decode(it) }.getOrNull() }?.takeIf(Skins::esImagen)
    }

    data class Ajustes(val idioma: String = "", val api: Int = 0, val volMetro: Float = .5f, val controles: Map<Int, Int> = emptyMap(), val propios: List<Preset> = emptyList(), val avisar: Boolean = true, val skin: String = "")

    fun ajustes(a: Ajustes): String = buildJsonObject {
        put("version", 2); put("idioma", a.idioma); put("api", a.api); put("volMetro", a.volMetro); put("avisar", a.avisar); put("skin", a.skin)
        put("controles", buildJsonObject { a.controles.forEach { (cc, d) -> put(cc.toString(), d) } })
        put("propios", buildJsonArray { a.propios.forEach { p -> add(buildJsonObject { put("maquina", p.tipo.clave); put("nombre", p.nombre); put("parametros", valores(p.tipo.params) { p.valor(it) }); formulas(p.formulas)?.let { put("formulas", it) }; montaje(p.montaje); grabaciones(p.grabaciones)?.let { put("grabaciones", it) }; p.letra?.let { put("letra", it) } }) } })
    }.toString()

    /** Los controladores guardados cuando cada pista tenía 64 parámetros. */
    private fun destinoViejo(d: Int): Int {
        val t = d / 64; val i = d % 64; val e = if (t == MASTER) 9 else 56
        fun fx(desde: Int) = (i - e).let { desde + it / 4 * POR_EFECTO + listOf(0, 1, 2, 5)[it % 4] }
        return t * PARAMS + if (i >= e) fx(if (t == MASTER) Ma.EFECTO else Ca.EFECTO) else if (t != MASTER && i >= 48) i - 48 + CANAL else i
    }

    fun ajustes(texto: String): Ajustes? {
        val o = raiz(texto) ?: return null
        return Ajustes(o.tex("idioma") ?: "", (o.ent("api") ?: 0).coerceIn(0, 2), (o.num("volMetro") ?: .5f).coerceIn(0f, 1f),
            o.obj("controles").orEmpty().mapNotNull { (cc, d) ->
                val c = cc.toIntOrNull()?.takeIf { it in 0..119 } ?: return@mapNotNull null
                val v = d as? JsonPrimitive
                // Antes se guardaba la clave del parámetro de Ácida.
                val n = v?.intOrNull?.let { if ((o.ent("version") ?: 1) < 2) destinoViejo(it) else it } ?: Tipo.ACIDA.params.find { it.clave == v?.contentOrNull }?.i ?: return@mapNotNull null
                if (n in 0 until PISTAS * PARAMS || n - MASTER * PARAMS in Mezcla.master.indices || n - TRANSPORTE * PARAMS in 0..2) c to n else null
            }.toMap(),
            o.lista("propios").mapNotNull { e ->
                val p = e as? JsonObject ?: return@mapNotNull null
                val t = tipo(p.tex("maquina") ?: "acida") ?: return@mapNotNull null
                Preset(t, limpiar(p.tex("nombre") ?: "").ifEmpty { return@mapNotNull null }, valores(t.params, p.obj("parametros")), formulas(p, t), grabaciones(p, t), letra(p, t), montaje(p, t))
            }, o.sino("avisar") ?: true, o.tex("skin") ?: "")
    }
}
