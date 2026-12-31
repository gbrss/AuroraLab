package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lo que llegó con la 0.10. */
class DiezTest {
    private fun abierto(): Triple<Estudio, MotorFalso, SistemaFalso> { val m = MotorFalso(); val s = SistemaFalso(); return Triple(Estudio(m, s), m, s) }

    @Test fun soloEnGrupo() {
        val (e, m, _) = abierto()
        fun ve() = e.p.pistas.map { e.silencio(it) }
        fun calladas() = (0..3).map { m.params[it][Ca.MUDO].toInt() }
        e.mudo(3); assertEquals(listOf(0, 0, 0, 2), ve())
        e.solo(0); assertEquals(listOf(0, 1, 1, 2), ve()); assertEquals(listOf(0, 1, 1, 1), calladas())
        // Quitarle la M a otra la suma, también a la que estaba en silencio a mano.
        e.mudo(1); assertTrue(e.p.pistas[1].solo); assertEquals(listOf(0, 0, 1, 2), ve()); assertEquals(listOf(0, 0, 1, 1), calladas())
        e.mudo(3); assertEquals(listOf(0, 0, 1, 0), ve()); assertEquals(listOf(0, 0, 1, 0), calladas())
        e.mudo(1); assertEquals(listOf(0, 1, 1, 0), ve()); e.solo(0); assertEquals(listOf(1, 1, 1, 0), ve())
        // Al apagar la última, cada una vuelve a lo suyo.
        e.solo(3); assertEquals(listOf(0, 0, 0, 2), ve()); assertEquals(listOf(0, 0, 0, 1), calladas())
        // La M de la única en Solo la deja en silencio.
        e.solo(0); e.mudo(0); assertEquals(listOf(2, 0, 0, 2), ve()); assertEquals(listOf(1, 0, 0, 1), calladas())
        assertEquals(listOf(1, 2), e.p.audibles.map { it.id })
    }
    @Test fun soloDeAntes() {
        val (e, _, _) = abierto(); e.solo(0); e.solo(1); val t = Archivos.cancion(e.p.cambiar(1) { it.con(Ca.MUDO, 1f) })
        assertEquals(listOf(0, 1), Archivos.cancion(t, e::id)!!.audibles.map { it.id })
        assertEquals(listOf(0), Archivos.cancion(t.replace("\"version\":3", "\"version\":2"), e::id)!!.audibles.map { it.id })
    }
    @Test fun bombeo() {
        val (e, m, _) = abierto(); e.cambiarBombeo(0); assertEquals(.7f, m.params[0][Ca.BOMBEO]); assertEquals(.5f, m.params[0][Ca.VUELTA])
        val q = Archivos.cancion(Archivos.cancion(e.p), e::id)!!; assertEquals(.7f, q.pistas[0].valores[Ca.BOMBEO])
        // Al exportar por máquina, la batería sigue marcando sin oírse; en las que no bajan, no hace falta.
        assertTrue(e.p.sola(0).pistas[1].let { it.patrones.isNotEmpty() && it.valores[Ca.VOLUMEN] == 0f }); assertTrue(e.p.sola(2).pistas[1].patrones.isEmpty())
        e.cambiarBombeo(0); assertEquals(0f, m.params[0][Ca.BOMBEO])
    }
    @Test fun lecturas() {
        val (e, _, _) = abierto(); e.vista = Vista.MEZCLA; fun lee(i: Int, v: Float) = e.param(0, Mezcla.canal[i - CANAL], v).let { e.pantalla }
        assertEquals("Ácida · Volumen  0,0 dB", lee(Ca.VOLUMEN, .75f)); assertEquals("Ácida · Volumen  −∞ dB", lee(Ca.VOLUMEN, 0f)); assertEquals("Ácida · Volumen  +5,0 dB", lee(Ca.VOLUMEN, 1f))
        assertEquals("Ácida · Lado  Izquierda 50", lee(Ca.LADO, .25f)); assertEquals("Ácida · Lado  Centro", lee(Ca.LADO, .5f))
    }
    @Test fun acordes() {
        val c = Acordes.de(0, 0, 0, 60); assertEquals("Do Rem Mim Fa Sol Lam Sidim".split(' '), c.map { it.nombre }); assertEquals(listOf(60, 64, 67), c[0].notas)
        assertEquals("Lam7 Sim7b5 Domaj7 Rem7 Mim7 Famaj7 Sol7".split(' '), Acordes.de(9, 2, 1, 48).map { it.nombre })
        for (raiz in 0..11) for (esc in Escalas.lista.indices) for (clase in 0..2) for (oct in listOf(12, 48, 84)) for (a in Acordes.de(raiz, esc, clase, oct)) {
            assertTrue(a.notas.size in 3..4 && a.notas.all { it in oct - 12..oct + 20 }, "$raiz $esc $clase $oct ${a.notas}")
            val m = Acordes.madre(esc).fold(0) { x, n -> x or (1 shl (n + if (esc == 0) 0 else raiz) % 12) }; assertTrue(a.notas.all { Escalas.tiene(m, it) }, "fuera de escala")
        }
        // Una nota que comparten dos acordes se apaga recién al soltar el último.
        val (e, m, _) = abierto(); e.elegirPista(2); m.tocadas.clear(); e.apretarAcorde(0); e.apretarAcorde(2); e.soltarAcorde(0); assertEquals(listOf(60, 64, 67, 71), m.tocadas.filter { it.third > 0 }.map { it.second }); assertEquals(listOf(60), m.tocadas.filter { it.third == 0f }.map { it.second })
        e.soltarAcorde(2); assertEquals(setOf(60, 64, 67, 71), m.tocadas.filter { it.third == 0f }.map { it.second }.toSet()); assertTrue(e.acordesAbajo.isEmpty())
    }
    @Test fun estilosTonales() {
        assertEquals(Estilo.lista.size, EstiloTonal.lista.size); var n = 0; val id = { ++n }
        EstiloTonal.lista.forEachIndexed { i, t ->
            val s = Estilo.lista[i]
            for (r in t.bajo + t.acordes) { assertEquals(s.pulsos * 4, r.length, "${s.nombre} $r"); assertTrue(r.all { it in "12345678pn.-Xxo" }, "${s.nombre} $r") }
            assertEquals(3, t.bajo.size); assertEquals(3, t.acordes.size)
            for (parte in 0..2) for (bajo in listOf(true, false)) for (raiz in 0..11) for (esc in listOf(0, 1, 2, 5, 12)) for (en in 3..7) {
                val p = t.patron(parte, bajo, raiz, esc, 60, s.pulsos, en, id); val que = "${s.nombre} $parte $bajo $raiz $esc $en"
                assertEquals(if (parte == 2) 1 else 4, p.compases, que); assertTrue(p.notas.isNotEmpty(), que); assertTrue(p.notas.all { it.inicio + it.largo <= p.pasos + .01f }, que)
                assertTrue(p.notas.all { it.altura in (if (bajo) 24..64 else 36..88) }, que + p.notas.map { it.altura })
                val m = Acordes.madre(if (esc > 0) esc else if (t.menor) 2 else 1).fold(0) { x, k -> x or (1 shl (k + raiz) % 12) }; assertTrue(p.notas.all { Escalas.tiene(m, it.altura) }, que)
            }
        }
        // En la app: se oye, se cancela, y las tres partes van a patrones vacíos.
        val (e, _, _) = abierto(); val antes = e.p; e.abrirEstilos(); assertTrue(e.estiloDeBajo); e.ponerEstilo(7); assertTrue(e.patron.notas.isNotEmpty() && e.patron.compases == 4); assertEquals("Neblina", e.pista.preset); e.cerrarEstilos(false); assertEquals(antes.pistas, e.p.pistas)
        e.elegirPista(3); e.abrirEstilos(); assertTrue(!e.estiloDeBajo); e.ponerEstilo(2); e.ponerLasTres(); assertEquals(1, e.pista.patrones.getValue("A4").compases); assertTrue(e.pista.lleno("A3"))
    }
    @Test fun secciones() {
        val (e, m, _) = abierto(); e.vista = Vista.CANCION; fun oye(p: Proyecto) = p.pistas.map { q -> p.corrido(q).toList().chunked(POR_NOTA).sortedWith(compareBy({ it[0] }, { it[2] })) }
        fun quien() = e.p.secciones.map { Triple(it.nombre, it.inicio, it.largo) }
        val s = e.secciones
        s.agregar(0); s.agregar(5); s.agregar(8); s.agregar(2); assertEquals(listOf(Triple("Intro", 0, 4), Triple("Verso", 4, 4), Triple("Coro", 8, 4)), quien())
        val antes = oye(e.p); val total = e.p.compases; s.elegir(e.p.secciones[1]); s.repetir(); assertEquals(total + 4, e.p.compases)
        assertEquals(listOf(Triple("Intro", 0, 4), Triple("Verso", 4, 4), Triple("Verso", 8, 4), Triple("Coro", 12, 4)), quien())
        // El verso suena dos veces igual, y lo que seguía quedó intacto cuatro compases después.
        fun tramo(l: List<List<List<Float>>>, a: Int, b: Int) = l.map { q -> q.filter { it[0] >= a * 16 && it[0] < b * 16 }.map { listOf(it[0] - a * 16, it[2], it[3]) } }
        val d = oye(e.p); assertEquals(tramo(antes, 4, 8), tramo(d, 8, 12)); assertEquals(tramo(antes, 0, 8), tramo(d, 0, 8)); assertEquals(tramo(antes, 8, 14), tramo(d, 12, 18))
        e.deshacer(); assertEquals(antes, oye(e.p)); assertEquals(3, e.p.secciones.size)
        // Mover cambia de lugar con la vecina, y volver deja la canción como estaba.
        s.elegir(e.p.secciones[1]); s.mover(1); assertEquals(listOf("Intro", "Coro", "Verso"), e.p.secciones.map { it.nombre }); val c = oye(e.p); assertEquals(tramo(antes, 4, 8), tramo(c, 8, 12)); assertEquals(tramo(antes, 8, 12), tramo(c, 4, 8)); assertEquals(tramo(antes, 12, 14), tramo(c, 12, 14))
        s.mover(-1); assertEquals(antes, oye(e.p)); s.mover(-1); s.mover(-1); assertEquals("Verso", e.p.secciones[0].nombre); s.mover(1)
        s.alFinal(); assertEquals(total + 4, e.p.compases); assertEquals(tramo(antes, 4, 8), tramo(oye(e.p), 14, 18)); e.deshacer()
        s.estirar(s.elegida!!, 40); assertEquals(4, s.elegida!!.largo); s.estirar(s.elegida!!, 2); assertEquals(2, s.elegida!!.largo)
        s.oir(); assertEquals(4 to 6, e.p.zona); assertEquals(64.0, m.desde); assertTrue(e.p.cancion)
        val q = Archivos.cancion(Archivos.cancion(e.p), e::id)!!; assertEquals(e.p.secciones.map { it.copy(id = 0) }, q.secciones.map { it.copy(id = 0) })
        s.poner("Puente", 4); s.borrar(); assertEquals(total - 2, e.p.compases); assertEquals(listOf(Triple("Intro", 0, 4), Triple("Coro", 6, 4)), quien()); assertEquals(null, s.elegida)
        // Insertar en medio la alarga; quitar compases la acorta.
        e.partir = 7; e.p.zona.let { assertEquals(null, it) }; e.insertarCompases(); assertEquals(Triple("Coro", 6, 5), quien()[1]); e.partir = 2; e.quitarCompases(); assertEquals(listOf(Triple("Intro", 0, 3), Triple("Coro", 5, 5)), quien())
    }
    @Test fun repeticionDeGolpes() {
        val (e, m, _) = abierto(); e.elegirPista(1); e.elegirPatron("C1"); e.ponerRepeticion(3); assertEquals(.5f, m.repeticion); e.tocar(); e.grabar()
        // Los repetidos vienen en su lugar justo, aunque la rejilla del editor sea más gruesa.
        for (p in listOf(4.1, 4.5, 5.0, 5.5)) m.cola.addLast(doubleArrayOf(1.0, 38.0, .8, p, -1.0)); e.latido()
        assertEquals(listOf(4f, 4.5f, 5f, 5.5f), e.patron.notas.map { it.inicio }); assertTrue(e.patron.notas.all { it.largo == .5f })
        e.ponerRepeticion(5); m.cola.addLast(doubleArrayOf(1.0, 36.0, .8, 8.66, -2.0)); e.latido(); assertTrue(kotlin.math.abs(e.patron.notas.last().inicio - 26 / 3f) < .01f)
        e.ponerRepeticion(0); assertEquals(0f, m.repeticion)
    }
    @Test fun respaldo() {
        class Zip : SistemaFalso() { override fun paquete(salida: (ByteArray, Int) -> Unit) = object : Paquete { val l = ArrayList<Archivo>(); var n = ""; override fun abrir(nombre: String) { n = nombre }; override fun escribir(b: ByteArray, n: Int) { l += Archivo(this.n, b.copyOf(n)) }; override fun cerrar() { empaquetar(l).let { salida(it, it.size) } } } }
        val s = Zip(); val e = Estudio(MotorFalso(), s)
        e.nombrar("Uno"); e.guardarCancion(); e.nombrar("Dos"); e.ponerTempo(90); e.guardarCancion(); e.guardarPreset("Mío"); e.agregar(Tipo.CINTA); e.muestras.recibir(listOf(Archivo("voz.wav", sonido(60)))); e.skins.editar(); e.skins.ponerColor(0x22CC88); e.skins.guardar("Verde"); e.nombrar("Sin guardar")
        e.respaldo.crear(false); val z = s.bytes
        // En un equipo nuevo llega todo; de nuevo, no se repite nada.
        val t = Zip(); val f = Estudio(MotorFalso(), t); f.recibir("AuroraLab respaldo.zip", z)
        assertEquals(setOf("Uno.auroralab", "Dos.auroralab", "Sin guardar.auroralab"), t.listar(Estudio.CARPETA).toSet()); assertEquals(listOf("Mío"), f.propios.map { it.nombre }); assertEquals(1, f.muestras.guardadas.size); assertEquals(listOf("Verde"), f.skins.propias.map { it.nombre })
        assertEquals("Restaurado. Canciones: 3. Presets: 1. Grabaciones: 1. Temas: 1", f.mensaje); f.recibir("x.zip", z); assertEquals("Todo lo del respaldo ya estaba aquí", f.mensaje); assertEquals(3, t.listar(Estudio.CARPETA).size)
        // Lo que se llama igual y es distinto queda con otro nombre.
        val u = Zip(); val g = Estudio(MotorFalso(), u); g.nombrar("Uno"); g.ponerTempo(200); g.guardarCancion(); g.param(0, Tipo.ACIDA.params[0], .9f); g.guardarPreset("Mío"); g.recibir("x.zip", z)
        assertTrue("Uno 2.auroralab" in u.listar(Estudio.CARPETA)); assertEquals(200, Archivos.cancion(u.leer("canciones/Uno.auroralab")!!) { 0 }!!.tempo); assertEquals(listOf("Mío", "Mío 2"), g.propios.map { it.nombre })
        g.verCanciones(); g.abrirCancion("Uno 2"); assertEquals("Uno 2", g.p.nombre)
    }
}
