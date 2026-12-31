package cl.kadmiel.auroralab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Con qué se pinta la interfaz ahora. Al cambiar, se redibuja sola. */
object Pintura { var tinte by mutableStateOf(Tinte(Skin.AURORA)) }

/** Las skins de fábrica y las propias, cuál se usa, y el editor. Son de la app: abrir una canción no las cambia. */
class Skins(private val e: Estudio, private val sistema: Sistema) {
    var actual by mutableStateOf(Skin.AURORA); private set
    var propias by mutableStateOf(emptyList<Skin>()); private set
    /** La foto de la skin que se está usando. */
    var foto by mutableStateOf<ByteArray?>(null); private set
    /** La skin que se está haciendo. Mientras tanto toda la app se ve con ella, y se puede recorrer para mirarla. */
    var borrador by mutableStateOf<Skin?>(null); private set
    /** Cuál de los cinco colores se está eligiendo. */
    var cual by mutableIntStateOf(2)
    /** La interfaz, que es quien puede ver los colores de una foto, los deja aquí. */
    var colores: IntArray? = null
    private var antes = Skin.AURORA
    val todas get() = Skin.fabrica + propias
    val editando get() = borrador != null
    /** La que se guarda como elegida: una que se está haciendo todavía no existe. */
    val id get() = if (borrador == null) actual.id else antes.id

    fun leer(id: String) {
        propias = sistema.leer(LISTA)?.let(Archivos::skins).orEmpty()
        usar(todas.find { it.id == id } ?: Skin.AURORA)
    }
    private fun usar(s: Skin) {
        if (s.imagen != actual.imagen || (s.imagen.isNotEmpty() && foto == null)) foto = if (s.imagen.isEmpty()) null else sistema.leerBytes(ruta(s.imagen))
        actual = s; Pintura.tinte = Tinte(s)
    }
    private fun guardarLista() { sistema.escribir(LISTA, Archivos.skins(propias)); e.guardar() }

    fun elegir(s: Skin) { usar(s); e.guardar() }

    /** Empieza una nueva a partir de [de], o sigue con una propia. */
    fun editar(de: Skin = actual) {
        antes = actual; cual = 2; colores = null
        val s = if (de.propia) de else de.copy(id = Skin.PROPIA + ((propias.maxOfOrNull { it.id.removePrefix(Skin.PROPIA).toIntOrNull() ?: 0 } ?: 0) + 1), nombre = "")
        borrador = s; usar(s); e.vista = Vista.SKINS
    }
    fun cambiar(s: Skin) { if (borrador == null) return; borrador = s; usar(s) }
    fun ponerColor(c: Int) { borrador?.let { cambiar(it.con(cual, c and 0xFFFFFF)) } }
    fun corregir() { borrador?.let { cambiar(it.legible()) } }
    fun cancelar() { borrador = null; usar(todas.find { it.id == antes.id } ?: Skin.AURORA); limpiarFotos() }
    fun guardar(nombre: String): Boolean {
        val s = borrador ?: return false; val n = Archivos.limpiar(nombre)
        if (n.isEmpty()) { e.decir("Escribe un nombre para el tema"); return false }
        if (todas.any { it.id != s.id && it.nombre.equals(n, true) }) { e.decir("Ya hay un tema con ese nombre"); return false }
        // Con textos que no se leen no se podría ni volver a elegir otra.
        val lista = s.copy(nombre = n).let { if (4 in it.ilegibles()) it.legible() else it }
        propias = if (propias.any { it.id == s.id }) propias.map { if (it.id == s.id) lista else it } else propias + lista
        borrador = null; usar(lista); guardarLista(); limpiarFotos(); e.decir("{0} guardado", n)
        return true
    }
    fun borrar(s: Skin) { propias = propias - s; if (actual.id == s.id) usar(Skin.AURORA); guardarLista(); limpiarFotos(); e.decir("{0} borrado", s.nombre) }

    /** La foto se guarda achicada, y sin los datos de dónde o cuándo se tomó. */
    fun recibirFoto(b: ByteArray) {
        var x: ByteArray? = null; var n = ""
        sistema.enFondo({ x = sistema.achicar(b, LADO)?.also { n = sistema.huella(it).take(32) + ".jpg"; if (!sistema.escribirBytes(ruta(n), it)) n = "" } }) {
            if (x == null || n.isEmpty()) return@enFondo e.decir("No se pudo leer esa imagen")
            if (borrador == null) editar()
            colores = null; borrador?.let { cambiar(it.copy(imagen = n)) }; e.vista = Vista.SKINS
        }
    }
    fun quitarFoto() { colores = null; borrador?.let { cambiar(it.copy(imagen = "")) } }
    fun coloresDeLaFoto() { val s = borrador ?: return; colores?.let { cambiar(Skin.deFoto(it, s)) } }
    /** Agrega las que no estén ya, con otro nombre si se repite. Devuelve cuántas. */
    fun sumar(l: List<Skin>): Int {
        var van = 0
        for (s in l) {
            if (propias.any { it.copy(id = "") == s.copy(id = "") }) continue
            var n = s.nombre; var i = 2; while (todas.any { it.nombre.equals(n, true) }) n = "${s.nombre.take(21)} ${i++}"
            propias = propias + s.copy(id = Skin.PROPIA + ((propias.maxOfOrNull { it.id.removePrefix(Skin.PROPIA).toIntOrNull() ?: 0 } ?: 0) + 1), nombre = n).legible(); van++
        }
        if (van > 0) guardarLista(); limpiarFotos(); return van
    }
    /** Borra las fotos que ya no usa ninguna. */
    private fun limpiarFotos() { val usadas = propias.map { it.imagen }.toSet(); sistema.listar(CARPETA).filter { it.endsWith(".jpg") && it !in usadas }.forEach { sistema.borrar(ruta(it)) } }

    fun entregar(compartir: Boolean) {
        val s = actual.let { it.copy(nombre = tr(it.nombre)) }; val b = Archivos.skin(s, if (s.imagen.isEmpty()) null else foto).encodeToByteArray()
        sistema.entregar(Archivos.nombreDe(s.nombre, Archivos.SKIN), compartir) { salida -> salida(b, b.size); true }
    }
    /** Devuelve false si el texto no es una skin. */
    fun recibir(t: String): Boolean {
        val (s, b) = Archivos.skin(t) ?: return false
        if (borrador != null) cancelar()
        var n = s.nombre; var i = 2; while (todas.any { it.nombre.equals(n, true) }) n = "${s.nombre.take(21)} ${i++}"
        val nueva = s.copy(id = Skin.PROPIA + ((propias.maxOfOrNull { it.id.removePrefix(Skin.PROPIA).toIntOrNull() ?: 0 } ?: 0) + 1), nombre = n, imagen = "").legible()
        var foto = ""
        sistema.enFondo({ if (b != null) sistema.achicar(b, LADO)?.let { x -> foto = sistema.huella(x).take(32) + ".jpg"; if (!sistema.escribirBytes(ruta(foto), x)) foto = "" } }) {
            val lista = nueva.copy(imagen = foto); propias = propias + lista; usar(lista); guardarLista(); e.vista = Vista.SKINS; e.decir("{0} importado", n)
        }
        return true
    }

    companion object {
        const val LISTA = "skins.json"; const val CARPETA = "skins"; const val LADO = 1600
        private fun ruta(n: String) = "$CARPETA/$n"
        /** JPEG, PNG, WebP o HEIC, por sus primeros bytes. */
        fun esImagen(b: ByteArray): Boolean {
            if (b.size < 16) return false
            fun t(i: Int, s: String) = s.indices.all { b[i + it].toInt() == s[it].code }
            return (b[0].toInt() and 255 == 0xFF && b[1].toInt() and 255 == 0xD8) || t(1, "PNG") || (t(0, "RIFF") && t(8, "WEBP")) || (t(4, "ftyp") && listOf("heic", "heix", "mif1", "msf1", "avif").any { t(8, it) })
        }
    }
}
