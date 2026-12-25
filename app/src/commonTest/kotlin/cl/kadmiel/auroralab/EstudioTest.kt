package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MotorFalso : Motor {
    val params = FloatArray(P.entries.size)
    var compases = 0
    var notas = FloatArray(0)
    val cola = ArrayDeque<DoubleArray>()
    override fun param(p: Int, v: Float) { params[p] = v }
    override fun leerParam(p: Int) = params[p]
    override fun patron(compases: Int, notas: FloatArray) { this.compases = compases; this.notas = notas }
    override fun tempo(v: Float) {}
    override fun shuffle(v: Float, semicorcheas: Boolean) {}
    override fun metronomo(activo: Boolean, volumen: Float) {}
    override fun tocar() {}
    override fun detener() {}
    override fun silencio() {}
    override fun notaOn(n: Int, fuerza: Float) {}
    override fun notaOff(n: Int) {}
    override fun aprender(p: Int) {}
    override fun asignar(cc: Int, p: Int) {}
    override fun eventos(destino: DoubleArray): Int { var n = 0; while (cola.isNotEmpty()) cola.removeFirst().copyInto(destino, 5 * n++); return n }
    override fun posicion() = 0.0
    override fun nivel() = 0f
    override fun carga() = 0f
    override fun onda(destino: FloatArray) {}
}

class SistemaFalso(var importado: String = "") : Sistema {
    val archivos = HashMap<String, String>()
    var exportado: Pair<String, String>? = null
    override fun leer(nombre: String) = archivos[nombre]
    override fun escribir(nombre: String, texto: String) { archivos[nombre] = texto }
    override fun exportar(nombre: String, texto: String) { exportado = nombre to texto }
    override fun compartir(nombre: String, texto: String) { exportado = nombre to texto }
    override fun importar(listo: (String, String) -> Unit) = listo("x", importado)
    override fun audio(api: Int) {}
    override fun estadoAudio() = ""
    override val version = "prueba"
}

class EstudioTest {
    @Test fun presetIdaYVuelta() {
        val s = SistemaFalso(); val e = Estudio(MotorFalso(), s)
        e.param(P.CORTE, .81f); e.guardarPreset("Mi: bajo/1"); e.exportarPreset()
        assertEquals("Mi  bajo 1.aurora", s.exportado!!.first)
        val m = MotorFalso(); val f = Estudio(m, SistemaFalso(s.exportado!!.second)); f.importarPreset()
        assertEquals(.81f, m.params[P.CORTE.ordinal], .0001f); assertEquals("Mi: bajo/1", f.nombrePreset); assertEquals(1, f.propios.size)
        f.importarPreset(); assertEquals("Mi: bajo/1 2", f.nombrePreset)
    }
    @Test fun presetsMalos() {
        listOf("", "hola", "[]", "{}", """{"formato":"auroralab-preset","maquina":"pulso","parametros":{}}""").forEach { assertNull(Archivos.preset(it)) }
        val p = assertNotNull(Archivos.preset("""{"formato":"auroralab-preset","maquina":"acida","nombre":"x","parametros":{"corte":99,"resonancia":"z"}}"""))
        assertEquals(1f, p.valor(P.CORTE)); assertEquals(P.RESO.inicial, p.valor(P.RESO))
    }
    @Test fun sesionSeRecupera() {
        val s = SistemaFalso(); val e = Estudio(MotorFalso(), s)
        e.param(P.RESO, .11f); e.ponerTempo(97); e.elegirPatron("C4"); e.notas { it + e.nueva(3.5f, 50, 2f, .6f) }; e.guardarPreset("Uno"); e.guardar()
        val m = MotorFalso(); val f = Estudio(m, s)
        assertEquals(97, f.tempo); assertEquals("C4", f.actual); assertEquals(listOf(3.5f, 2f, 50f, .6f), m.notas.toList()); assertEquals("Uno", f.propios[0].nombre); assertEquals(.11f, m.params[1], .0001f)
        s.archivos[Estudio.SESION] = "{roto"; assertEquals("A1", Estudio(MotorFalso(), s).actual)
    }
    @Test fun copiarYPegarAlarga() {
        val e = Estudio(MotorFalso(), SistemaFalso()); val n = e.patron.notas.size
        e.elegirTodo(); e.copiar(); e.pegar()
        assertEquals(2, e.patron.compases); assertEquals(n * 2, e.patron.notas.size)
        e.pegar(); assertEquals(4, e.patron.compases); assertEquals(n * 3, e.patron.notas.size)
        e.deshacer(); e.deshacer(); assertEquals(1, e.patron.compases); assertEquals(n, e.patron.notas.size)
    }
    @Test fun grabaCuantizado() {
        val m = MotorFalso(); val e = Estudio(m, SistemaFalso()); e.elegirPatron("B1"); e.tocar(); e.grabando = true
        m.cola += doubleArrayOf(1.0, 40.0, .9, 18.9, -1.0); m.cola += doubleArrayOf(2.0, 40.0, .0, 21.1, -1.0); e.latido()
        val n = e.patron.notas.single(); assertEquals(3f, n.inicio); assertEquals(2f, n.largo); assertEquals(40, n.altura)
    }
    @Test fun alDesconectarNoQuedanTeclas() {
        val m = MotorFalso(); val e = Estudio(m, SistemaFalso()); e.conexion(listOf("X"), false)
        m.cola += doubleArrayOf(1.0, 60.0, .9, -1.0, -1.0); e.latido(); assertEquals(setOf(60), e.teclas)
        e.conexion(emptyList(), true); assertTrue(e.teclas.isEmpty())
    }
    @Test fun aprendeControl() {
        val m = MotorFalso(); val s = SistemaFalso(); val e = Estudio(m, s); e.modoAsignar(); e.esperar(P.CORTE)
        m.cola += doubleArrayOf(4.0, 74.0, .5, -1.0, 0.0); m.cola += doubleArrayOf(3.0, 74.0, .5, -1.0, 0.0); e.latido()
        assertEquals(P.CORTE, e.controles[74]); assertEquals(.5f, e.valores[P.CORTE]); assertTrue(e.esperando == null); assertEquals(P.CORTE, Estudio(MotorFalso(), s).controles[74])
    }
}
