package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MotorFalso : MotorAparte {
    val tipos = IntArray(PISTAS); val params = Array(PISTAS + 1) { FloatArray(PARAMS) }; val pasos = IntArray(PISTAS); val escalas = IntArray(PISTAS); var porCompas = 0; val notas = Array(PISTAS) { FloatArray(0) }; val puntos = Array(PISTAS) { FloatArray(0) }; var pos = 0.0
    var esCancion = false; var zona = Triple(0.0, 0.0, false); var desde = -1.0; var enviados = 0; var tempo = 0f; var midi = -1
    val cola = ArrayDeque<DoubleArray>()
    override fun tipo(pista: Int, tipo: Int) { tipos[pista] = tipo; params[pista].fill(-1f); zonas[pista] = null }
    override fun param(pista: Int, p: Int, v: Float) { params[pista][p] = v; enviados++ }
    val letras = Array(PISTAS) { "" }; val dicen = Array(PISTAS) { IntArray(0) }
    val montajes = arrayOfNulls<List<Int>>(PISTAS)
    override fun montaje(pista: Int, numeros: IntArray) { montajes[pista] = numeros.toList(); enviados++ }
    override fun letra(pista: Int, texto: String) { letras[pista] = texto; enviados++ }
    override fun silabas(texto: String) = texto.split(' ', '-', '\n').filter { it.isNotBlank() }
    override fun patron(pista: Int, pasos: Int, notas: FloatArray, puntos: FloatArray, silabas: IntArray) { dicen[pista] = silabas; this.pasos[pista] = pasos; this.notas[pista] = notas; this.puntos[pista] = puntos; enviados++ }
    val formulas = arrayOfNulls<Pair<String, String>>(PISTAS)
    override fun formulas(pista: Int, una: String, otra: String): Int { if ("!!" in una) return 1; formulas[pista] = una to otra; return -1 }
    val zonas = arrayOfNulls<Pair<List<Long>, List<List<Double>>>>(PISTAS)
    override fun zonas(pista: Int, audios: LongArray, datos: DoubleArray) { assertEquals(audios.size * Zona.DATOS, datos.size); zonas[pista] = audios.toList() to datos.toList().chunked(Zona.DATOS) }
    override fun vivos(pista: Int, destino: FloatArray) {}
    override fun render(destino: FloatArray) { destino.fill(.5f) }
    override fun cerrar() {}
    override fun tempo(v: Float) { tempo = v }
    override fun shuffle(v: Float, semicorcheas: Boolean) {}
    override fun metronomo(activo: Boolean, volumen: Float) {}
    override fun cancion(activa: Boolean) { esCancion = activa }
    override fun zona(desde: Double, hasta: Double, repetir: Boolean) { zona = Triple(desde, hasta, repetir) }
    override fun tocar(desde: Double) { this.desde = desde }
    override fun detener() {}
    var silencios = 0; override fun silencio() { silencios++ }
    override fun soltarTeclas() {}
    val tocadas = ArrayList<Triple<Int, Int, Float>>()
    override fun compas(pasos: Int) { porCompas = pasos }
    override fun escala(pista: Int, mascara: Int) { escalas[pista] = mascara }
    override fun notaOn(pista: Int, n: Int, fuerza: Float, libre: Boolean) { tocadas += Triple(pista, n, fuerza) }
    var repeticion = 0f
    override fun repeticion(pasos: Float) { repeticion = pasos }
    override fun presion(pista: Int, n: Int, fuerza: Float) {}
    override fun notaOff(pista: Int, n: Int) { tocadas += Triple(pista, n, 0f) }
    override fun pistaMidi(pista: Int) { midi = pista }
    override fun aprender(pista: Int, p: Int) {}
    override fun asignar(cc: Int, pista: Int, p: Int) {}
    override fun eventos(destino: DoubleArray): Int { var n = 0; while (cola.isNotEmpty()) cola.removeFirst().copyInto(destino, 5 * n++); return n }
    override fun posicion() = pos
    override fun sonando() = false
    override fun nivel() = 0f
    override fun niveles(destino: FloatArray) {}
    override fun carga() = 0f
    override fun onda(destino: FloatArray) {}
}

/** Aquí un sonido es "RIFF", la nota que se le oye (o 0) y relleno: cada byte vale por cien cuadros. */
class AudiosFalsos : Audios {
    val abiertos = HashSet<Long>(); private var van = 0L; var golpes = intArrayOf(); var vuelta = doubleArrayOf(1000.0, 5000.0, .02, .9)
    override fun abrir(b: ByteArray, maximo: Int): Audio? { if (b.size < 8 || b.decodeToString(0, 4) != "RIFF") return null; abiertos += ++van; notas[van] = b[4].toInt(); return Audio(van, minOf(maximo, b.size * 100), 1, 48000, cortada = b.size * 100 > maximo) }
    override fun soltar(a: Audio) { assertTrue(abiertos.remove(a.h)) }
    private val notas = HashMap<Long, Int>()
    override fun dibujar(a: Audio, desde: Int, hasta: Int, destino: FloatArray) { assertTrue(a.h in abiertos); destino.fill(.5f) }
    override fun nota(a: Audio, desde: Int, hasta: Int): Float { assertTrue(a.h in abiertos); return notas.getValue(a.h).let { if (it == 0) -1f else it - .25f } }
    override fun pico(a: Audio, desde: Int, hasta: Int) = .5f
    override fun golpes(a: Audio, sensibilidad: Float, desde: Int, hasta: Int) = golpes
    override fun bucle(a: Audio, desde: Int, hasta: Int) = vuelta
}
fun sonido(nota: Int, largo: Int = 100) = "RIFF".encodeToByteArray() + ByteArray(largo) { if (it == 0) nota.toByte() else 7 }

open class SistemaFalso : Sistema {
    override val audios = AudiosFalsos()
    val binarios = HashMap<String, ByteArray>()
    override fun leerBytes(nombre: String) = binarios[nombre]
    override fun escribirBytes(nombre: String, b: ByteArray): Boolean { binarios[nombre] = b; return true }
    override fun recurso(nombre: String) = when { nombre.endsWith("bateria.sfz") -> "<region> sample=bateria.ogg key=36 offset=5 end=99 <region> sample=bateria.ogg key=38 offset=100 end=199"
        nombre.endsWith(".sfz") -> nombre.substringAfter('/').replace(".sfz", ".ogg").let { "<global> sample=$it <region> hikey=59 pitch_keycenter=48 offset=0 end=1999 <region> lokey=60 pitch_keycenter=72 offset=2000 end=3999" }
        else -> "RIFF $nombre" }.encodeToByteArray()
    override fun huella(b: ByteArray): String { var h = 1125899906842597L; for (x in b) h = 31 * h + x; return h.toULong().toString(16).padStart(16, '0').repeat(4) }
    override fun traducir(b: ByteArray) = if (b.decodeToString().startsWith("M4A")) sonido(b[3].toInt()) else null
    override fun achicar(b: ByteArray, lado: Int) = b.takeIf { it.size < 1000 }
    /** Un paquete de mentira: "PK" y cada archivo con su nombre y su largo. */
    override fun empaquetar(a: List<Archivo>) = "PK".encodeToByteArray() + a.map { "${it.nombre}|${it.bytes.size}|".encodeToByteArray() + it.bytes }.fold(ByteArray(0)) { x, y -> x + y }
    override fun desempaquetar(b: ByteArray): List<Archivo>? {
        val l = ArrayList<Archivo>(); var i = 2
        fun hasta(): String? { val f = (i until b.size).firstOrNull { b[it].toInt() == '|'.code } ?: return null; return b.decodeToString(i, f).also { i = f + 1 } }
        while (i < b.size) { val n = hasta() ?: return null; val t = hasta()?.toIntOrNull() ?: return null; if (i + t > b.size) return null; l += Archivo(n, b.copyOfRange(i, i + t)); i += t }
        return l
    }
    override fun <T> turno(f: () -> T) = f()
    override fun enFondo(trabajo: () -> Unit, luego: () -> Unit) { trabajo(); luego() }
    var alGrabar: ((ByteArray?) -> Unit)? = null
    override fun grabar(nivel: (Float, Float) -> Unit, fin: (ByteArray?) -> Unit) { nivel(.4f, 1.5f); alGrabar = fin }
    override fun dejarDeGrabar() { alGrabar?.invoke(sonido(57)); alGrabar = null }
    val archivos = HashMap<String, String>(); var exportado: Pair<String, String>? = null
    override fun leer(nombre: String) = archivos[nombre]
    override fun escribir(nombre: String, texto: String): Boolean { archivos[nombre] = texto; return true }
    override fun borrar(nombre: String) { archivos.remove(nombre); binarios.remove(nombre) }
    override fun listar(carpeta: String) = archivos.keys.filter { it.startsWith("$carpeta/") }.map { it.substringAfter('/') }
    var bytes = ByteArray(0)
    override fun entregar(nombre: String, compartir: Boolean, escribir: ((ByteArray, Int) -> Unit) -> Boolean) { val l = ArrayList<Byte>(); if (escribir { b, n -> for (i in 0 until n) l += b[i] }) { bytes = l.toByteArray(); exportado = nombre to bytes.decodeToString() } }
    override fun motorAparte(frecuencia: Int): MotorAparte = MotorFalso()
    override fun ogg(frecuencia: Int) = object : Codificador { override fun escribir(x: FloatArray, cuadros: Int) = "o$cuadros,".encodeToByteArray(); override fun cerrar() {} }
    /** Los nombres y cuántos bytes trae cada uno. */
    override fun paquete(salida: (ByteArray, Int) -> Unit) = object : Paquete {
        var van = -1L; fun fin() { if (van >= 0) "=$van\n".encodeToByteArray().let { salida(it, it.size) }; van = 0 }
        override fun abrir(nombre: String) { fin(); nombre.encodeToByteArray().let { salida(it, it.size) } }
        override fun escribir(b: ByteArray, n: Int) { van += n }
        override fun cerrar() = fin()
    }
    override val salidas = emptyList<String>()
    override val comparte = false
    override val idioma = "es"
    override fun importar() {}
    override fun audio(api: Int) {}
    override fun estadoAudio() = ""
    override val version = "0.3.1-prueba"
    override val paquete = "android"
    var respuesta: String? = null; var pedida: Publicada? = null; var error = ""; var consultas = 0
    override fun consultar(listo: (String?) -> Unit) { consultas++; listo(respuesta) }
    override fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit) { pedida = n; sigue(.5f); fin(error) }
}

/** Lo que tiene el motor debe ser siempre lo que dice el proyecto. */
fun revisar(e: Estudio, m: MotorFalso) {
    val solo = e.p.pistas.any { it.solo }
    for (s in 0 until PISTAS) {
        val q = e.p.pistas.find { it.id == s }
        assertEquals(q?.tipo?.num ?: 0, m.tipos[s], "tipo $s")
        if (q == null) { assertEquals(0, m.notas[s].size); assertEquals(0, m.zonas[s]?.first.orEmpty().size); continue }
        assertEquals(e.muestras.zonasDe(q.grabaciones).map { listOf(it.desde, it.hasta, it.raiz, it.inicio, it.fin).map(Int::toDouble) }, m.zonas[s]?.second.orEmpty().map { d -> listOf(d[0], d[1], d[4], d[8], d[9]) }, "grabaciones $s"); assertTrue(m.zonas[s]?.first.orEmpty().none { it == 0L })
        for (i in 0 until PARAMS) if (i != Ca.MUDO) assertEquals(q.valores[i], m.params[s][i], "pista $s parámetro $i")
        assertEquals(if (if (solo) !q.solo else q.mudo) 1f else 0f, m.params[s][Ca.MUDO], "mudo $s")
        if (e.p.cancion) { assertEquals(e.p.corrido(q).toList(), m.notas[s].toList()); assertEquals(maxOf(1, e.p.compases) * e.p.porCompas, m.pasos[s]) }
        else { assertEquals(q.patron.pasos, m.pasos[s]); assertEquals(q.patron.visibles.size * POR_NOTA, m.notas[s].size) }
        if (e.p.cancion) assertEquals(e.p.corridoPuntos(q).toList(), m.puntos[s].toList())
    }
    e.p.pistas.forEach { q -> assertEquals(if (q.esBateria) 0xFFF else e.p.mascara, m.escalas[q.id], "escala ${q.id}"); assertEquals(e.p.porCompas, q.porCompas); q.patrones.values.forEach { assertEquals(e.p.porCompas, it.porCompas) } }
    assertEquals(e.p.porCompas, m.porCompas); if (e.p.cancion && e.p.compases > 0) assertEquals((e.p.zona?.takeIf { e.p.repetir }?.second ?: e.p.compases) * e.p.porCompas.toDouble(), m.zona.second)
    e.p.master.forEachIndexed { i, v -> assertEquals(v, m.params[MASTER][i]) }
    assertEquals(e.p.sel, m.midi); assertEquals(e.p.cancion, m.esCancion); assertEquals(e.p.tempo.toFloat(), m.tempo)
}

class EstudioTest {
    private fun nuevo(m: MotorFalso = MotorFalso(), s: SistemaFalso = SistemaFalso()) = Triple(Estudio(m, s), m, s)
    private val corte = Tipo.ACIDA.params[Ac.CORTE]

    @Test fun elMotorSigueAlProyecto() {
        val (e, m, _) = nuevo(); revisar(e, m)
        val antes = m.enviados; e.param(0, corte, .9f); assertEquals(antes + 1, m.enviados); revisar(e, m)
        e.agregar(Tipo.PRISMA); revisar(e, m); assertEquals("Prisma 2", e.pista.nombre); e.ponerEfecto(1, 0, 3); e.encenderEfecto(1, 0); e.ponerEfecto(MASTER, 1, 6); revisar(e, m)
        e.mudo(1); revisar(e, m); e.solo(0); revisar(e, m); e.param(MASTER, Mezcla.master[0], .1f); revisar(e, m)
        e.modoCancion(true); revisar(e, m); assertEquals(Triple(0.0, 14 * 16.0, false), m.zona)
        e.ponerZona(4, 8); assertEquals(Triple(64.0, 128.0, true), m.zona); e.tocar(); assertEquals(64.0, m.desde); e.parar()
        e.ponerClip(4, 20); revisar(e, m); e.notas { it + e.nueva(0f, 60, 1f, 1f) }; revisar(e, m)
        e.elegirPista(0); e.quitarPista(); revisar(e, m); e.modoCancion(false); revisar(e, m)
        repeat(15) { e.deshacer(); revisar(e, m) }
        e.nuevo(); revisar(e, m); e.deshacer(); revisar(e, m)
    }
    @Test fun automatizacion() {
        val (e, m, s) = nuevo(); e.trazar(Ac.CORTE, 0f, 0f, 4f, 1f); revisar(e, m)
        val c = e.patron.curvas.getValue(Ac.CORTE); assertEquals(9, c.size); assertEquals(Punto(2f, .5f), c[4]); assertTrue(m.puntos[0].size >= 3 * 30); assertEquals(1f, m.puntos[0].let { it[it.size - 1] })
        e.trazar(Ac.CORTE, 3f, .2f, 1f, .2f); assertEquals(9, e.patron.curvas.getValue(Ac.CORTE).size); assertEquals(.2f, e.patron.curvas.getValue(Ac.CORTE)[4].valor)
        e.guardar(); assertEquals(e.patron.curvas, Estudio(MotorFalso(), s).patron.curvas)
        // Grabar moviendo una perilla: reemplaza lo que va pasando y nada más.
        e.tocar(); e.grabar(); for (k in 0..8) { m.pos = 16.0 + k * .25; e.param(0, corte, .9f) }; e.soltarPerilla()
        val g = e.patron.curvas.getValue(Ac.CORTE); assertTrue(g.filter { it.paso <= 2f }.all { it.valor == .9f }); assertEquals(1f, g.last().valor); revisar(e, m)
        e.parar(); e.grabar(); e.modoCancion(true); val t = m.puntos[0].toList().chunked(3); assertTrue(t.first()[0] == 64f); assertEquals(listOf(14 * 16f, 0f, .9f), t.last()); assertEquals(t.map { it[0] }.sorted(), t.map { it[0] })
        e.borrarCurva(Ac.CORTE); assertEquals(0, m.puntos[0].size)
    }
    @Test fun exportar() {
        val (e, _, s) = nuevo(); e.formato = 0; e.entregar(false); assertEquals("Viento sur.wav", s.exportado!!.first)
        val total = kotlin.math.ceil(14 * 240.0 / 124 * 48000).toInt() + 3 * 48000; assertEquals(44 + total * 4, s.bytes.size); assertNull(e.avance)
        assertTrue(s.bytes[100_000 + 45].toInt() in 63..64); assertTrue(s.bytes.takeLast(2)[1].toInt() in -1..0)
        e.formato = 1; e.entregar(false); val r = assertNotNull(Midi.leer(s.bytes, "x.mid", e::id)); assertEquals(14, r.proyecto.compases); assertEquals(124, r.proyecto.tempo); assertEquals(4, r.proyecto.pistas.size); assertTrue(r.avisos.isEmpty())
        val a = e.p.corrido(e.p.pistas[3]).toList().chunked(POR_NOTA).sortedWith(compareBy({ it[0] }, { it[2] })); val b = r.proyecto.corrido(r.proyecto.pistas[3]).toList().chunked(POR_NOTA).sortedWith(compareBy({ it[0] }, { it[2] }))
        assertEquals(a.size, b.size); a.zip(b).forEach { (x, y) -> assertEquals(x[0], y[0], .02f); assertEquals(x[1], y[1], .05f); assertEquals(x[2], y[2]); assertEquals(x[3], y[3], .01f) }
        e.queExportar = 1; val antes = s.exportado; e.entregar(false); assertTrue(s.exportado === antes); e.queExportar = 2; e.nuevo(); e.entregar(false); assertEquals("Sin nombre.mid", s.exportado!!.first)
        e.formato = 2; e.entregar(true); assertNotNull(Archivos.cancion(s.exportado!!.second, e::id))
    }
    @Test fun actualizaciones() {
        for ((a, b) in listOf("0.3.2" to "0.3.1-prueba", "0.10.0" to "0.9.9", "1.0" to "0.9.9", "0.3.1.1" to "0.3.1")) { assertTrue(Actualizacion.esMayor(a, b), a); assertTrue(!Actualizacion.esMayor(b, a), b) }
        assertTrue(!Actualizacion.esMayor("0.3.1", "0.3.1-prueba")); assertTrue(!Actualizacion.esMayor("9.9.9", "desarrollo"))
        fun json(v: String, url: String, h: String = "a".repeat(64)) = """{"version":"$v","resumen":{"en":["New"],"es":["Nuevo"]},"archivos":{"android":{"url":"$url","sha256":"$h","bytes":1000}}}"""
        val bueno = "https://github.com/gbrss/AuroraLab/releases/download/v0.4.0/AuroraLab-Android.apk"
        val (e, _, s) = nuevo()
        e.buscarVersion(); assertEquals(Estudio.Consulta.SIN_RESPUESTA, e.consulta)
        s.respuesta = "<html>"; e.buscarVersion(); assertEquals(Estudio.Consulta.SIN_RESPUESTA, e.consulta)
        s.respuesta = json("0.3.1", bueno); e.buscarVersion(); assertEquals(Estudio.Consulta.AL_DIA, e.consulta); e.actualizar(); assertNull(s.pedida)
        s.respuesta = json("0.4.0", bueno); e.buscarVersion(); assertEquals("0.4.0", e.nueva!!.version); assertEquals(listOf("Nuevo"), e.nueva!!.novedades("es")); assertEquals(listOf("New"), e.nueva!!.novedades("de"))
        s.error = "No se instaló la actualización"; e.actualizar(); assertEquals(bueno, s.pedida!!.url); assertNull(e.descarga); assertEquals(s.error, e.falla)
        // Nunca un archivo de otro origen, ni uno sin huella.
        for (malo in listOf(json("0.4.0", "https://ejemplo.cl/a.apk"), json("0.4.0", "http://github.com/gbrss/AuroraLab/releases/download/a"), json("0.4.0", bueno.replace("v0.4.0", "../../../x")), json("0.4.0", bueno, "corta"))) assertEquals("", Actualizacion.leer(malo, "android")!!.url)
        // No avisar se respeta y se recuerda.
        e.ponerAvisar(false); val f = Estudio(MotorFalso(), s); assertTrue(!f.avisar); val c = s.consultas; f.buscarAlAbrir(); assertEquals(c, s.consultas); f.ponerAvisar(true); f.buscarAlAbrir(); assertEquals(c + 1, s.consultas); assertTrue("0.4.0" in f.mensaje)
    }
    @Test fun idiomas() {
        TEXTOS.forEach { (k, v) -> assertEquals(5, v.size, k) }
        Idioma.poner("de-AT"); assertEquals("Abbrechen", tr("Cancelar")); assertEquals("3 Takte", tr("{0} compases", 3)); Idioma.poner("ja"); assertEquals("en", Idioma.codigo); Idioma.poner("es"); assertEquals("Cancelar", tr("Cancelar"))
    }
    @Test fun presetIdaYVuelta() {
        val (e, _, s) = nuevo(); e.param(0, corte, .81f); e.guardarPreset("Mi: bajo/1"); e.entregarPreset(false)
        assertEquals("Mi  bajo 1.aurora", s.exportado!!.first)
        val (f, m, _) = nuevo(); f.elegirPista(1); f.recibir("x", s.exportado!!.second.encodeToByteArray())
        assertEquals(0, f.p.sel); assertEquals(.81f, m.params[0][0], .0001f); assertEquals("Mi: bajo/1", f.pista.preset)
        f.recibir("x", s.exportado!!.second.encodeToByteArray()); assertEquals("Mi: bajo/1 2", f.pista.preset); assertEquals(2, f.propios.size); revisar(f, m)
        Tipo.entries.forEach { t -> Fabrica.de(t).forEach { q -> val r = assertNotNull(Archivos.preset(Archivos.preset(q))); assertEquals(q.todos(), r.todos()); assertEquals(t.params.size, q.todos().size) } }
    }
    @Test fun archivosMalos() {
        val (e, m, _) = nuevo(); val antes = e.p
        listOf("", "hola", "[]", "{}", "MThd", """{"formato":"auroralab-preset","maquina":"otra","parametros":{}}""", """{"formato":"auroralab-cancion","pistas":[]}""").forEach { e.recibir("x", it.encodeToByteArray()); assertTrue(e.p === antes, it) }
        val p = assertNotNull(Archivos.preset("""{"formato":"auroralab-preset","maquina":"acida","nombre":"x","parametros":{"corte":99,"resonancia":"z"}}"""))
        assertEquals(1f, p.valor(corte)); assertEquals(.68f, p.valor(Tipo.ACIDA.params[1]))
        e.recibir("x", """{"formato":"auroralab-cancion","pistas":[{"maquina":"pulso","id":99,"clips":[[0,-1,"A1"],[-3,1,"A1"],[1,2,"Z9"],[2,3,"B2"]],"patrones":{"B2":{"compases":77,"notas":[[1,2],["a",1,1,1],[3,300,1,9]]}}},7]}""".encodeToByteArray())
        assertEquals(1, e.p.pistas.size); assertEquals(1, e.pista.clips.size); assertEquals(listOf(127, 8), listOf(e.pista.patrones.getValue("B2").notas.single().altura, e.pista.patrones.getValue("B2").compases)); revisar(e, m)
    }
    @Test fun sesionSeRecupera() {
        val (e, _, s) = nuevo(); e.param(2, Tipo.PRISMA.params[Pr.CORTE], .11f); e.ponerTempo(97); e.elegirPista(2); e.elegirPatron("C4"); e.notas { it + e.nueva(3.5f, 50, 2f, .6f) }; e.guardarPreset("Uno"); e.modoCancion(true); e.ponerZona(2, 5); e.solo(1); e.guardar()
        val m = MotorFalso(); val f = Estudio(m, s); revisar(f, m)
        fun sin(p: Proyecto) = p.copy(pistas = p.pistas.map { q -> q.copy(patrones = q.patrones.mapValues { (_, x) -> x.copy(notas = x.notas.map { it.copy(id = 0, elegida = false) }) }, clips = q.clips.map { it.copy(id = 0) }) })
        assertEquals(sin(e.p), sin(f.p)); assertEquals("Uno", f.propios[0].nombre)
        s.archivos[Estudio.SESION] = "{roto"; assertEquals("Viento sur", Estudio(MotorFalso(), s).p.nombre)
    }
    @Test fun sesionDeLaVersionAnterior() {
        val s = SistemaFalso()
        s.archivos["sesion.json"] = """{"formato":"auroralab-sesion","version":1,"parametros":{"corte":0.9},"preset":"Mio","actual":"B3","tempo":101,"api":2,"octava":48,"controles":{"74":"resonancia"},"patrones":{"B3":{"compases":2,"notas":[[1,50,2,0.5]]}},"propios":[{"nombre":"Mio","parametros":{"corte":0.9}}]}"""
        val m = MotorFalso(); val e = Estudio(m, s); revisar(e, m)
        assertEquals(101, e.p.tempo); assertEquals("B3", e.pista.actual); assertEquals(50, e.patron.notas.single().altura); assertEquals(.9f, m.params[0][0]); assertEquals(2, e.api); assertEquals(1, e.controles[74]); assertEquals("Mio", e.propios.single().nombre)
    }
    /** Una canción de la 0.3: 64 parámetros por pista y seis efectos de dos perillas. */
    @Test fun cancionDeLaVersion03() {
        val (e, m, s) = nuevo()
        e.recibir("x", """{"formato":"auroralab-cancion","version":1,"nombre":"Vieja","pistas":[{"maquina":"acida","id":0,"canal":{"volumen":0.6,"efecto1_tipo":0.3,"efecto1_a":0.5,"efecto1_b":0.8,"efecto1_encendido":1,"efecto2_tipo":0.6,"efecto2_a":0.2,"efecto2_b":0.9,"efecto2_encendido":0}}],"master":{"volumen":0.7,"efecto1_tipo":0.1,"efecto1_a":0.25,"efecto1_b":0.75,"efecto1_encendido":1}}""".encodeToByteArray())
        assertEquals("Vieja", e.p.nombre); revisar(e, m)
        assertEquals(listOf(3, 6), listOf(e.efecto(0, 0), e.efecto(0, 1))); assertEquals(listOf(true, false), listOf(e.encendido(0, 0), e.encendido(0, 1)))
        // En Bits, la segunda perilla era la mezcla.
        assertEquals(.8f, e.valor(0, Ca.EFECTO + 4)); assertEquals(1f, e.valor(0, Ca.EFECTO + 3))
        assertEquals(listOf(.2f, .9f, 0f, .25f), (1..4).map { e.valor(0, Ca.EFECTO + POR_EFECTO + it) })
        assertEquals(1, e.efecto(MASTER, 0)); assertEquals(listOf(.25f, .75f), (1..2).map { e.valor(MASTER, Ma.EFECTO + it) }); assertEquals(0, e.efecto(MASTER, 1))
        // Un controlador asignado al volumen del canal, a una perilla del efecto y a la máquina.
        val a = assertNotNull(Archivos.ajustes("""{"version":1,"controles":{"20":0,"21":48,"22":${64 + 57},"23":${MASTER * 64 + 14}}}"""))
        assertEquals(mapOf(20 to 0, 21 to CANAL, 22 to PARAMS + Ca.EFECTO + 1, 23 to MASTER * PARAMS + Ma.EFECTO + POR_EFECTO + 1), a.controles)
        s.archivos.clear()
    }
    @Test fun todasLasMaquinasIdaYVuelta() {
        val (e, m, s) = nuevo(); while (e.p.pistas.size > 1) e.quitarPista()
        Tipo.entries.forEach { e.agregar(it); revisar(e, m) }
        e.p.pistas.forEachIndexed { k, q -> e.elegirPista(q.id); e.cargar(e.presets(q.tipo).last()); e.ponerEfecto(q.id, 0, k + 1); e.ponerEfecto(q.id, 1, 24 - k); revisar(e, m) }
        e.elegirPista(e.p.pistas.first { it.tipo == Tipo.PIXEL }.id); e.ponerFormulas("t&a", "t^b"); e.nombrar("Todas"); e.guardarCancion(); val antes = e.p; e.nuevo(); e.abrirCancion("Todas"); revisar(e, m)
        assertEquals(antes.pistas.map { listOf(it.tipo, it.valores, it.preset, it.formulas, it.grabaciones, it.montaje) }, e.p.pistas.map { listOf(it.tipo, it.valores, it.preset, it.formulas, it.grabaciones, it.montaje) })
        val pixel = e.p.pistas.first { it.tipo == Tipo.PIXEL }; assertEquals("t&a" to "t^b", m.formulas[pixel.id])
        s.archivos.clear()
    }
    @Test fun formulasQueNoSeEntienden() {
        val (e, m, _) = nuevo(); e.agregar(Tipo.PIXEL); val buena = e.pista.formulas
        e.ponerFormulas("t!!", "t"); assertEquals(0 to 1, e.errorFormula); assertEquals(buena, e.pista.formulas)
        e.ponerFormulas("t*2", "t"); assertEquals(null, e.errorFormula); assertEquals("t*2" to "t", m.formulas[e.p.sel]); e.deshacer(); assertEquals(buena, e.pista.formulas); assertEquals(buena, m.formulas[e.p.sel])
        e.ponerFormulas("t!!", "t"); e.elegirPista(0); assertEquals(null, e.errorFormula); assertEquals(false, e.editandoFormula)
    }
    @Test fun veinticuatroEfectos() {
        val (e, m, _) = nuevo(); assertEquals(24, EFECTOS.size); assertEquals(24, EFECTOS.map { it.nombre }.toSet().size)
        for (n in 1..24) { e.ponerEfecto(0, 1, n); assertEquals(n, e.efecto(0, 1)); assertTrue(EFECTOS[n - 1].perillas.size in 1..4); EFECTOS[n - 1].perillas.forEachIndexed { j, x -> assertEquals(x.inicial, m.params[0][Ca.EFECTO + POR_EFECTO + 1 + j], x.nombre); assertTrue(x.nombre in e.nombreParam(Ca.EFECTO + POR_EFECTO + 1 + j)) }; revisar(e, m) }
        e.ponerEfecto(0, 1, 0); assertEquals(0, e.efecto(0, 1))
        for (t in Tipo.entries) assertTrue(t.params.map { it.i } == t.params.indices.toList() && t.params.size <= CANAL && t.params.map { it.clave }.toSet().size == t.params.size, t.nombre)
    }
    @Test fun cancionesGuardadas() {
        val (e, m, _) = nuevo(); e.nombrar("Mi tema"); e.guardarCancion(); e.nuevo(); assertEquals(0, e.p.compases); e.verCanciones(); assertEquals(listOf("Mi tema"), e.canciones)
        e.abrirCancion("Mi tema"); assertEquals(14, e.p.compases); revisar(e, m); e.borrarCancion("Mi tema"); assertTrue(e.canciones.isEmpty()); e.nombrar(" "); e.guardarCancion(); e.verCanciones(); assertTrue(e.canciones.isEmpty())
    }
    @Test fun copiarYPegarAlarga() {
        val (e, m, _) = nuevo(); val n = e.patron.notas.size
        e.elegirTodo(); e.copiar(); e.pegar(); assertEquals(2, e.patron.compases); assertEquals(n * 2, e.patron.notas.size)
        e.pegar(); assertEquals(4, e.patron.compases); assertEquals(n * 3, e.patron.notas.size); revisar(e, m)
        e.deshacer(); e.deshacer(); assertEquals(1, e.patron.compases); assertEquals(n, e.patron.notas.size)
    }
    @Test fun grabaCuantizado() {
        val (e, m, _) = nuevo(); e.elegirPatron("B1"); e.tocar(); e.grabar()
        m.cola += doubleArrayOf(1.0, 40.0, .9, 18.9, -1.0); m.cola += doubleArrayOf(2.0, 40.0, .0, 21.1, -1.0); e.latido()
        val n = e.patron.notas.single(); assertEquals(3f, n.inicio); assertEquals(2f, n.largo); assertEquals(40, n.altura)
        // En Pulso cada golpe queda en su fila, venga de la nota que venga.
        e.elegirPista(1); e.elegirPatron("B1"); m.cola += doubleArrayOf(1.0, 35.0, .9, 4.1, -1.0); m.cola += doubleArrayOf(2.0, 35.0, .0, 4.2, -1.0); e.latido()
        assertEquals(36, e.patron.notas.single().altura); assertEquals(1f, e.patron.notas.single().largo)
    }
    @Test fun aprendeControl() {
        val (e, m, s) = nuevo(); val d = 2 * PARAMS + Ca.VOLUMEN; e.modoAsignar(); e.esperar(2, Ca.VOLUMEN)
        m.cola += doubleArrayOf(4.0, 74.0, .5, -1.0, d.toDouble()); m.cola += doubleArrayOf(3.0, 74.0, .5, -1.0, d.toDouble()); val antes = m.enviados; e.latido()
        assertEquals(d, e.controles[74]); assertEquals(.5f, e.valor(2, Ca.VOLUMEN)); assertEquals(antes, m.enviados); assertNull(e.esperando); assertEquals(d, Estudio(MotorFalso(), s).controles[74])
        assertEquals("Prisma, Mezcla: Volumen", e.nombreDestino(d))
    }
    @Test fun alDesconectarNoQuedanTeclas() {
        val (e, m, _) = nuevo(); e.conexion(listOf("X"), false)
        m.cola += doubleArrayOf(1.0, 60.0, .9, -1.0, -1.0); e.latido(); assertEquals(setOf(60), e.teclas)
        e.conexion(emptyList(), true); assertTrue(e.teclas.isEmpty())
    }
    @Test fun cancionTerminaSola() {
        val (e, m, _) = nuevo(); e.modoCancion(true); e.partir = 6; e.tocar(); assertEquals(96.0, m.desde); assertTrue(e.sonando)
        m.cola += doubleArrayOf(6.0, 0.0, 0.0, 0.0, -1.0); e.latido(); assertTrue(!e.sonando)
    }
    @Test fun losTrozosNoSeMontan() {
        val (e, _, _) = nuevo(); e.nuevo(); e.clips { q -> if (q.id == 0) listOf(Clip(1, 0, 8, "A1"), Clip(2, 8, 2, "A2")) else q.clips }; e.ponerClip(0, 3)
        assertEquals(listOf(0 to 3, 3 to 1, 4 to 4, 8 to 2), e.pista.clips.sortedBy { it.inicio }.map { it.inicio to it.largo })
        e.clips { q -> q.clips.map { if (it.elegido) it.copy(inicio = 7, largo = 6) else it } }; e.despejar(); assertEquals(listOf(0 to 3, 4 to 3, 7 to 6), e.pista.clips.sortedBy { it.inicio }.map { it.inicio to it.largo })
    }
    @Test fun duplicarTrozos() {
        val (e, m, _) = nuevo(); e.clips { q -> q.clips.map { it.copy(elegido = q.id == 0 && it.inicio in 4..7) } }; e.duplicarClips()
        assertEquals(2, e.clipsElegidos); assertEquals(listOf(8, 11), e.p.pistas[0].clips.filter { it.elegido }.map { it.inicio }); e.modoCancion(true); revisar(e, m); e.borrarClips(); assertEquals(3, e.p.pistas[0].clips.size); revisar(e, m)
    }
}

class MidiTest {
    private var n = 0
    private fun id() = ++n
    private fun v(x: Int): List<Int> { val l = ArrayList<Int>(); var y = x; l += y and 127; y = y shr 7; while (y > 0) { l += (y and 127) or 128; y = y shr 7 }; return l.reversed() }
    private fun trozo(id: String, d: List<Int>) = id.map { it.code } + listOf(d.size shr 24, d.size shr 16, d.size shr 8, d.size).map { it and 255 } + d
    private fun archivo(formato: Int, division: Int, vararg p: List<Int>) = (trozo("MThd", listOf(0, formato, 0, p.size, division shr 8, division and 255)) + p.flatMap { trozo("MTrk", it) }).map { it.toByte() }.toByteArray()
    private val fin = listOf(0, 0xFF, 0x2F, 0)

    @Test fun cancionDeTresCanales() {
        // 480 tics por negra. Tempo 100, bajo monofónico, acordes y batería en una sola pista, con estado implícito.
        val t = listOf(0, 0xFF, 0x51, 3, 0x09, 0x27, 0xC0) + listOf(0, 0xC0, 33, 0, 0xC1, 0, 0, 0xB1, 7, 50, 0, 0xB1, 10, 127)
        val c = ArrayList<Int>()
        repeat(8) { // ocho compases iguales
            c += listOf(0, 0x90, 40, 100, 0, 0x91, 60, 80, 0, 64, 80, 0, 0x99, 35, 127)
            c += v(960) + listOf(0x80, 40, 0, 0, 0x90, 43, 90, 0, 0x99, 38, 100)
            c += v(960) + listOf(0x90, 43, 0, 0, 0x81, 60, 0, 0, 64, 0, 0, 0x89, 35, 0, 0, 38, 0)
        }
        val r = assertNotNull(Midi.leer(archivo(0, 480, t + c + fin), "mi_tema.mid", ::id)); val p = r.proyecto
        assertEquals("mi tema", p.nombre); assertEquals(100, p.tempo); assertEquals(8, p.compases); assertTrue(p.cancion); assertTrue(r.avisos.isEmpty(), r.avisos.toString())
        assertEquals(listOf("Bajo", "Piano", "Batería"), p.pistas.map { it.nombre }); assertTrue(p.pistas.all { it.tipo == Tipo.CINTA }); assertEquals(listOf("bajo", "piano", "bateria"), p.pistas.map { it.grabaciones?.instrumento })
        // Los dos trozos de cuatro compases son iguales: un patrón y un solo clip.
        p.pistas.forEach { assertEquals(1, it.patrones.size); assertEquals(8, it.clips.single().largo) }
        val b = p.corrido(p.pistas[0]); assertEquals(16 * POR_NOTA, b.size); assertEquals(listOf(0f, 8f, 16f, 24f), (0 until 4).map { b[it * POR_NOTA] }); assertEquals(40f, b[2]); assertTrue(b[1] in 7.9f..8f)
        val a = p.corrido(p.pistas[1]); assertEquals(listOf(0f, 16f, 60f), a.take(3)); assertEquals(80 / 127f, a[3], .001f); assertEquals(1f, p.pistas[1].valores[Ca.LADO])
        assertTrue(p.pistas[1].valores[Ca.VOLUMEN] < p.pistas[0].valores[Ca.VOLUMEN])
    }
    @Test fun tresillosIgualesCompartenPatron() {
        val c = ArrayList<Int>(); repeat(40 * 12) { c += v(if (it == 0) 0 else 57) + listOf(0x90, 60 + it % 12, 90) + v(103) + listOf(60 + it % 12, 0) }
        val q = assertNotNull(Midi.leer(archivo(0, 480, c + fin), "x", ::id)).proyecto; assertEquals(40, q.compases); assertEquals(1, q.pistas[0].patrones.size); assertEquals(1, q.pistas[0].clips.size); assertEquals(480 * POR_NOTA, q.corrido(q.pistas[0]).size)
    }
    @Test fun pedalTempoYSilencioInicial() {
        // Formato 1: tempo en la pista 0; en la 1, dos compases vacíos y una nota sostenida por el pedal.
        val t = listOf(0, 0xFF, 0x51, 3, 0x07, 0xA1, 0x20) + v(96 * 4 * 12) + listOf(0xFF, 0x51, 3, 0x0F, 0x42, 0x40) + fin
        val c = listOf(0, 0xFF, 3, 5) + "Piano".map { it.code } + v(96 * 8) + listOf(0xB0, 64, 127, 0, 0x90, 60, 64) + v(24) + listOf(60, 0) + v(96 * 3 - 24) + listOf(0xB0, 64, 0) + v(96 * 40) + listOf(0x90, 62, 64) + v(24) + listOf(62, 0) + fin
        val r = assertNotNull(Midi.leer(archivo(1, 96, t, c), ".mid", ::id)); val p = r.proyecto
        assertEquals("Piano", p.nombre.ifEmpty { "Piano" }.let { if (it == "Importada") "Piano" else it }); assertEquals(120, p.tempo); val x = p.corrido(p.pistas.single()); assertEquals(0f, x[0]); assertEquals(12f, x[1])
    }
    @Test fun rotosYRaros() {
        val bueno = archivo(1, 96, listOf(0, 0x90, 60, 100) + v(96) + listOf(60, 0) + fin)
        for (k in 0 until bueno.size) Midi.leer(bueno.copyOf(k), "x", ::id)  // cortado en cualquier parte no se cae
        assertNull(Midi.leer(archivo(1, 96, fin), "x", ::id)); assertNull(Midi.leer(ByteArray(40), "x", ::id))
        var r = 99; repeat(3000) { val b = bueno.copyOf(); repeat(4) { r = r * 1103515245 + 12345; b[14 + ((r ushr 8) % (b.size - 14))] = (r ushr 16).toByte() }; Midi.leer(b, "x", ::id) }
        val riff = ("RIFF".map { it.code } + listOf(0, 0, 0, 0) + "RMIDdata".map { it.code } + listOf(0, 0, 0, 0)).map { it.toByte() }.toByteArray() + bueno; assertNotNull(Midi.leer(riff, "x", ::id))
        // Nota sin soltar y división SMPTE (25 cuadros, 40 tics: un milisegundo por tic).
        val s = assertNotNull(Midi.leer(archivo(0, 0xE728, listOf(0, 0x90, 60, 100) + v(1000) + listOf(0x90, 62, 100) + v(500) + fin.drop(1)), "x", ::id)).proyecto; val x = s.corrido(s.pistas[0]); assertEquals(8f, x[POR_NOTA]); assertEquals(120, s.tempo)
    }
    @Test fun muchasPistasYMuyLarga() {
        val p = (0 until 20).map { k -> listOf(0, 0x90 + k % 9, 40 + k, 100) + v(96) + listOf(40 + k, 0) + fin }.toTypedArray()
        val r = assertNotNull(Midi.leer(archivo(1, 96, *p), "x", ::id)); assertTrue(r.proyecto.pistas.size in 9..PISTAS); assertEquals(20 * POR_NOTA, r.proyecto.pistas.sumOf { q -> r.proyecto.corrido(q).size })
        val largo = (0 until 600).flatMap { listOf(0, 0x90, 30 + it % 90, 100) + v(96 * 4) + listOf(30 + it % 90, 0) } + fin
        val q = assertNotNull(Midi.leer(archivo(0, 96, largo), "x", ::id)); assertEquals(512, q.proyecto.compases); assertTrue(q.avisos.isNotEmpty()); assertEquals(512 * POR_NOTA, q.proyecto.corrido(q.proyecto.pistas[0]).size)
    }
}
