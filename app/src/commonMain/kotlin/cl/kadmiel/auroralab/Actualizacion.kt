package cl.kadmiel.auroralab

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Una versión publicada. Sin [url], se descarga desde la página. */
class Publicada(val version: String, val url: String, val huella: String, val bytes: Long, private val resumen: Map<String, List<String>>) {
    fun novedades(idioma: String): List<String> = resumen[idioma] ?: resumen["en"] ?: resumen["es"].orEmpty()
}

/** Lee version.json, que se publica junto a cada versión. */
object Actualizacion {
    /** El mismo archivo en dos lugares, por si uno no responde. */
    val FUENTES = listOf("https://raw.githubusercontent.com/gbrss/AuroraLab/apk/version.json", "https://github.com/gbrss/AuroraLab/releases/latest/download/version.json")
    const val PAGINA = "https://kadmiel.cl/AuroraLab"
    /** Solo se aceptan archivos de las versiones publicadas en el repositorio. */
    private const val ORIGEN = "https://github.com/gbrss/AuroraLab/releases/download/"
    private val HUELLA = Regex("[0-9a-f]{64}")
    private val VERSION = Regex("\\d{1,4}(\\.\\d{1,4}){1,3}")

    fun leer(texto: String, paquete: String): Publicada? {
        val o = runCatching { Json.parseToJsonElement(texto) as? JsonObject }.getOrNull() ?: return null
        val v = (o["version"] as? JsonPrimitive)?.contentOrNull?.takeIf(VERSION::matches) ?: return null
        val a = (o["archivos"] as? JsonObject)?.get(paquete) as? JsonObject
        val url = (a?.get("url") as? JsonPrimitive)?.contentOrNull.orEmpty()
        val h = (a?.get("sha256") as? JsonPrimitive)?.contentOrNull.orEmpty()
        val n = (a?.get("bytes") as? JsonPrimitive)?.intOrNull?.toLong() ?: 0L
        val sirve = url.startsWith(ORIGEN) && ".." !in url && HUELLA.matches(h) && n in 1..400_000_000
        val r = (o["resumen"] as? JsonObject).orEmpty().mapValues { (_, l) -> (l as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.take(5) }
        return if (sirve) Publicada(v, url, h, n, r) else Publicada(v, "", "", 0, r)
    }

    private fun partes(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() }
    fun esMayor(a: String, b: String): Boolean {
        val x = partes(a); val y = partes(b)
        if (null in x || null in y) return false
        for (i in 0 until maxOf(x.size, y.size)) { val p = x.getOrNull(i) ?: 0; val q = y.getOrNull(i) ?: 0; if (p != q) return p > q }
        return false
    }
}
