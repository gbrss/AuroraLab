package cl.kadmiel.auroralab

import java.io.File
import java.util.zip.ZipInputStream

/** Aparta la versión actual, copia la nueva y, si la copia falla, deja todo como estaba. */
private const val CAMBIAR = """sleep 2
cd "${'$'}AL_RAIZ" || exit 1
rm -rf lib.anterior
if mv lib lib.anterior; then
  if cp -a --remove-destination "${'$'}AL_NUEVO/AuroraLab/." .; then rm -rf lib.anterior
  else rm -rf lib; mv lib.anterior lib; fi
fi
rm -rf "${'$'}AL_NUEVO"
exec "${'$'}AL_EXE"
"""

/**
 * Cambia el programa por una versión nueva y lo vuelve a abrir. Un programa abierto no puede
 * reemplazarse a sí mismo en Windows, así que el último paso queda en un guion que espera el cierre.
 */
internal class Instalador(val carpeta: File) {
    private val windows = System.getProperty("os.name").startsWith("Windows")
    private val exe: File? = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile }
    private val raiz: File? get() = if (windows) exe?.parentFile else exe?.parentFile?.parentFile

    val paquete: String = when {
        exe == null -> ""
        windows -> if (System.getenv("LOCALAPPDATA")?.let { exe.parentFile == File(it, "AuroraLab") } == true) "msi" else "zip"
        else -> if (exe.path.startsWith("/opt/")) "deb" else "tar"
    }

    /** Devuelve true si hay que cerrar el programa para terminar. */
    fun instalar(f: File): Boolean = when (paquete) {
        "msi" -> guionWindows(f, null, """
            start /wait "" msiexec /i "%AL_ARCHIVO%" /passive /norestart
        """)
        "zip" -> guionWindows(f, sacar(f), """
            set VUELTAS=0
            :apartar
            ren "%AL_RAIZ%\app" app.anterior && goto copiar
            set /a VUELTAS+=1
            if %VUELTAS% geq 15 goto abrir
            ping -n 2 127.0.0.1 >nul
            goto apartar
            :copiar
            ren "%AL_RAIZ%\runtime" runtime.anterior || goto volver
            xcopy /e /y /q /i /r /h "%AL_NUEVO%\AuroraLab" "%AL_RAIZ%" && goto limpiar
            :volver
            if exist "%AL_RAIZ%\runtime.anterior" rmdir /s /q "%AL_RAIZ%\runtime"
            rmdir /s /q "%AL_RAIZ%\app"
            ren "%AL_RAIZ%\app.anterior" app
            if exist "%AL_RAIZ%\runtime.anterior" ren "%AL_RAIZ%\runtime.anterior" runtime
            goto abrir
            :limpiar
            rmdir /s /q "%AL_RAIZ%\app.anterior"
            rmdir /s /q "%AL_RAIZ%\runtime.anterior"
            rmdir /s /q "%AL_NUEVO%"
            :abrir
        """)
        "deb" -> conPermiso(f)
        "tar" -> { val n = sacar(f); lanzar(listOf("sh", "-c", CAMBIAR), f, n); true }
        else -> false
    }

    /** Descomprime antes de cerrar: si algo falla, el programa actual queda intacto. */
    private fun sacar(f: File): File {
        val r = raiz ?: error("sin carpeta")
        File.createTempFile("prueba", null, r).delete()
        val d = File(carpeta, "nuevo").apply { deleteRecursively(); mkdirs() }
        if (windows) ZipInputStream(f.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val s = File(d, e.name)
                check(s.canonicalPath.startsWith(d.canonicalPath + File.separator)) { "ruta ajena" }
                if (e.isDirectory) s.mkdirs() else { s.parentFile.mkdirs(); s.outputStream().use { z.copyTo(it) } }
            }
        } else check(ProcessBuilder("tar", "xzf", f.path, "-C", d.path).inheritIO().start().waitFor() == 0)
        check(File(d, if (windows) "AuroraLab/AuroraLab.exe" else "AuroraLab/bin/AuroraLab").isFile)
        return d
    }

    private fun guionWindows(f: File, nuevo: File?, pasos: String): Boolean {
        // Las rutas van en variables: un guion .cmd no entiende tildes en su propio texto.
        val g = File(carpeta, "actualizar.cmd")
        g.writeText(("@echo off\nping -n 4 127.0.0.1 >nul\n" + pasos.trimIndent().trim() + "\nstart \"\" \"%AL_EXE%\"\n").replace("\n", "\r\n"))
        lanzar(listOf("cmd", "/c", g.path), f, nuevo)
        return true
    }

    /** Pide la clave con la ventana del sistema; si no la hay, abre el paquete con el instalador de programas. */
    private fun conPermiso(f: File): Boolean {
        val r = runCatching { ProcessBuilder("pkexec", "apt-get", "install", "-y", f.path).inheritIO().start().waitFor() }.getOrNull()
        if (r == 0) { lanzar(listOf("sh", "-c", "sleep 2; exec \"\$AL_EXE\""), f, null); return true }
        if (r == null || r == 127) runCatching { ProcessBuilder("xdg-open", f.path).start() }
        return false
    }

    private fun lanzar(orden: List<String>, f: File, nuevo: File?) {
        val p = ProcessBuilder(orden).directory(carpeta).redirectErrorStream(true).redirectOutput(File(carpeta, "registro.txt"))
        p.environment().run {
            // El lanzador marca su entorno; heredado, impediría abrir la versión nueva.
            keys.filter { it.startsWith("_JPACKAGE") }.forEach { remove(it) }
            put("AL_ARCHIVO", f.path); put("AL_EXE", exe!!.path); put("AL_RAIZ", raiz!!.path); if (nuevo != null) put("AL_NUEVO", nuevo.path)
        }
        p.start()
    }
}
