package cl.kadmiel.auroralab

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Lo único que AuroraLab hace por internet: preguntar por versiones nuevas y descargarlas. */
internal object Red {
    private fun <T> abrir(url: String, usar: (HttpURLConnection) -> T): T {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 25_000; c.useCaches = false
        c.setRequestProperty("User-Agent", "AuroraLab")
        try { check(c.responseCode == 200) { "respuesta ${c.responseCode}" }; return usar(c) } finally { c.disconnect() }
    }

    /** Por qué no resultó la última consulta. */
    @Volatile var causa = ""; private set

    /** Pregunta en cada dirección hasta que una responda, y da una segunda vuelta por si la red falló un momento. */
    fun texto(urls: List<String>): String? {
        val causas = ArrayList<String>()
        repeat(2) { k ->
            if (k > 0) Thread.sleep(2500)
            for (u in urls) runCatching { abrir(u) { c -> c.inputStream.use { e -> String(e.readNBytesDe(200_000), Charsets.UTF_8) } } }
                .onFailure { causas += "${URL(u).host}: $it" }.getOrNull()?.let { causa = causas.joinToString("; "); return it }
        }
        causa = causas.joinToString("; ")
        return null
    }

    private fun java.io.InputStream.readNBytesDe(max: Int): ByteArray {
        val s = java.io.ByteArrayOutputStream(); val b = ByteArray(8192)
        while (true) { val k = read(b); if (k < 0) break; s.write(b, 0, k); check(s.size() <= max) }
        return s.toByteArray()
    }

    fun huella(f: File): String {
        val m = MessageDigest.getInstance("SHA-256"); val b = ByteArray(65536)
        f.inputStream().use { e -> while (true) { val k = e.read(b); if (k < 0) break; m.update(b, 0, k) } }
        return m.digest().joinToString("") { "%02x".format(it) }
    }

    /** Descarga y comprueba que el archivo sea el publicado. Devuelve null si [sigue] lo detuvo. */
    fun descargar(n: Publicada, destino: File, sigue: (Float) -> Boolean): Boolean? {
        if (destino.length() == n.bytes && runCatching { huella(destino) }.getOrNull() == n.huella) return true
        destino.parentFile?.mkdirs()
        val t = File(destino.path + ".parte")
        try {
            var detenida = false
            abrir(n.url) { c ->
                c.inputStream.use { e ->
                    t.outputStream().use { s ->
                        val b = ByteArray(65536); var van = 0L
                        while (true) {
                            val k = e.read(b); if (k < 0) break
                            van += k; check(van <= n.bytes)
                            s.write(b, 0, k)
                            if (!sigue(van.toFloat() / n.bytes)) { detenida = true; break }
                        }
                    }
                }
            }
            if (detenida) return null
            if (t.length() != n.bytes || huella(t) != n.huella) return false
            destino.delete()
            return t.renameTo(destino)
        } catch (_: Exception) { return false } finally { t.delete() }
    }
}
