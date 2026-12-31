package cl.kadmiel.auroralab

/** Todo lo de la persona en un solo archivo: canciones, presets, grabaciones y temas. Al restaurar se suma a lo que haya, sin reemplazar nada. */
class Respaldo(private val e: Estudio, private val s: Sistema) {
    fun crear(compartir: Boolean) {
        e.guardar(); e.decir("Armando el respaldo…")
        val canciones = s.listar(Estudio.CARPETA).filter { it.endsWith("." + Archivos.CANCION) }; val sonidos = e.muestras.guardadas.map { it.audio.drop(1) }; val temas = e.skins.propias.mapNotNull { it.imagen.takeIf(String::isNotEmpty) }.distinct()
        s.entregar("AuroraLab respaldo.zip", compartir) { salida ->
            val z = s.paquete(salida)
            fun pone(n: String, b: ByteArray?) { if (b != null) { z.abrir(n); z.escribir(b, b.size) } }
            pone(MARCA, Archivos.respaldo().encodeToByteArray())
            for (n in listOf(Estudio.AJUSTES, Estudio.SESION, Muestrario.LISTA, Skins.LISTA)) pone(n, s.leer(n)?.encodeToByteArray())
            canciones.forEach { pone("${Estudio.CARPETA}/$it", s.leer("${Estudio.CARPETA}/$it")?.encodeToByteArray()) }
            temas.forEach { pone("${Skins.CARPETA}/$it", s.leerBytes("${Skins.CARPETA}/$it")) }
            sonidos.forEach { pone("${Taller.MUESTRAS}/$it", s.leerBytes("${Taller.MUESTRAS}/$it")) }
            z.cerrar(); true
        }
    }

    /** Lo que se escribe en el equipo, en otro hilo. Devuelve cuántas canciones y las grabaciones que hay que sumar. */
    internal class Hecho(val canciones: Int, val sonidos: List<Muestrario.Guardada>, val presets: List<Preset>, val temas: List<Skin>)
    internal fun escribir(l: List<Archivo>): Hecho {
        fun texto(n: String) = l.firstOrNull { it.nombre == n }?.bytes?.decodeToString()
        val nombres = texto(Muestrario.LISTA)?.let(Archivos::guardadas).orEmpty().associate { it.audio to it.nombre }
        val sonidos = e.muestras.guardarPaquete(l, nombres)
        var van = 0
        val hay = s.listar(Estudio.CARPETA).filter { it.endsWith("." + Archivos.CANCION) }.associate { it.removeSuffix("." + Archivos.CANCION) to s.leer("${Estudio.CARPETA}/$it") }.toMutableMap()
        fun sumar(nombre: String, t: String) {
            if (Archivos.cancion(t) { 0 } == null || t in hay.values) return
            val base = Archivos.nombreDe(nombre, Archivos.CANCION).removeSuffix("." + Archivos.CANCION)
            var n = base; var k = 2; while (hay.keys.any { it.equals(n, true) }) n = "$base ${k++}"
            // Con otro nombre afuera, también lo lleva adentro.
            val x = if (n == base) t else Archivos.cancion(Archivos.cancion(t) { 0 }!!.copy(nombre = n))
            if (s.escribir("${Estudio.CARPETA}/$n.${Archivos.CANCION}", x)) { hay[n] = t; van++ }
        }
        l.filter { it.nombre.startsWith(Estudio.CARPETA + "/") }.forEach { sumar(it.nombre.substringAfterLast('/').removeSuffix("." + Archivos.CANCION), it.bytes.decodeToString()) }
        // Lo que estaba abierto y quizás no se había guardado.
        texto(Estudio.SESION)?.takeIf { it != s.leer(Estudio.SESION) }?.let { t -> Archivos.cancion(t) { 0 }?.let { sumar(it.nombre.ifEmpty { tr("Del respaldo") }, t) } }
        val fotos = l.filter { it.nombre.startsWith(Skins.CARPETA + "/") && Skins.esImagen(it.bytes) }.associate { it.nombre.substringAfterLast('/') to it.bytes }
        val temas = texto(Skins.LISTA)?.let(Archivos::skins).orEmpty().map { x -> if (x.imagen.isEmpty()) x else { val b = fotos[x.imagen]; if (b != null && s.escribirBytes("${Skins.CARPETA}/${x.imagen}", b)) x else x.copy(imagen = "") } }
        return Hecho(van, sonidos, texto(Estudio.AJUSTES)?.let(Archivos::ajustes)?.propios.orEmpty(), temas)
    }
    internal fun terminar(h: Hecho) {
        val nuevos = h.sonidos.count { g -> e.muestras.guardadas.none { it.audio == g.audio } }; e.muestras.sumar(h.sonidos)
        val presets = e.sumarPresets(h.presets); val temas = e.skins.sumar(h.temas)
        e.guardar(); e.cuadrito = null
        e.decir(if (h.canciones + presets + nuevos + temas == 0) "Todo lo del respaldo ya estaba aquí" else "Restaurado. Canciones: {0}. Presets: {1}. Grabaciones: {2}. Temas: {3}", h.canciones, presets, nuevos, temas)
    }
    companion object { const val MARCA = "respaldo.json" }
}
