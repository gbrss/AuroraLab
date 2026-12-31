package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Lo que trajo la 0.8.0: compases, escalas, rehacer, cambios de máquina y exportar por partes. */
class CompasesTest {
    private val m = MotorFalso(); private val s = SistemaFalso(); private val e = Estudio(m, s)
    /** Todo lo que suena en la canción, como texto. */
    private fun suena(p: Proyecto = e.p) = p.pistas.map { q -> p.corrido(q).toList().chunked(POR_NOTA).sortedWith(compareBy({ it[0] }, { it[2] })) }

    @Test fun compas() {
        e.ponerPulsos(3); revisar(e, m); assertEquals(12, e.patron.pasos); assertTrue(e.patron.visibles.size < e.patron.notas.size); assertEquals(12, m.porCompas)
        e.elegirPatron("C5"); assertEquals(12, e.patron.pasos); e.alargarPatron(); assertEquals(24, e.patron.pasos); revisar(e, m)
        e.modoCancion(true); revisar(e, m); assertEquals(14 * 12.0, m.zona.second)
        e.saltar(3); e.tocar(); assertEquals(36.0, m.desde); e.parar()
        e.ponerPulsos(7); revisar(e, m); assertEquals(28, e.patron.porCompas); assertEquals(56, e.patron.pasos)
        // Guardar y abrir, con notas al final de un patrón de ocho compases.
        repeat(2) { e.alargarPatron() }; e.notas { it + e.nueva(222f, 60, 1f, .5f) }; e.trazar(0, 220f, .5f, 223f, .6f)
        val q = assertNotNull(Archivos.cancion(Archivos.cancion(e.p), e::id)); assertEquals(7, q.pulsos); assertEquals(222f, q.pista.patron.notas.last().inicio); assertEquals(e.patron.curvas, q.pista.patron.curvas); assertEquals(224, q.pista.patron.pasos); assertEquals(suena(), suena(q))
        repeat(9) { e.deshacer() }; assertEquals(4, e.p.pulsos); revisar(e, m)
    }

    @Test fun insertarYQuitar() {
        e.modoCancion(true); val antes = suena()
        for ((a, n) in listOf(0 to 1, 5 to 1, 5 to 3, 13 to 2, 14 to 1)) {
            e.ajustando = true; e.saltar(a); if (n > 1) e.ponerZona(a, a + n); assertTrue(!e.p.repetir)
            e.insertarCompases(); revisar(e, m)
            // Lo de antes queda igual, lo de después se corre, y en medio no suena nada.
            val x = suena(); antes.forEachIndexed { i, l -> assertEquals(l.map { v -> if (v[0] >= a * 16) listOf(v[0] + n * 16) + v.drop(1) else v }, x[i], "$a $n $i") }
            e.quitarCompases(); revisar(e, m); assertEquals(antes, suena(), "quitar $a $n"); assertEquals(14, e.p.compases)
        }
        e.saltar(4); e.ponerZona(4, 14); e.quitarCompases(); assertEquals(4, e.p.compases); assertEquals(null, e.p.zona); revisar(e, m); e.deshacer(); revisar(e, m)
        e.ponerZona(0, 14); e.quitarCompases(); assertEquals(0, e.p.compases); assertTrue(!e.p.cancion); revisar(e, m)
    }

    /** Un patrón largo cortado en medio sigue donde iba, también su automatización. */
    @Test fun cortado() {
        e.nuevo(); val c = Tipo.ACIDA.params[0].i
        e.cambiar { Patron(4, (0..15).map { e.nueva(it * 4f, 40 + it, 1f, .8f) }, mapOf(c to listOf(Punto(0f, .1f), Punto(20f, .5f), Punto(40f, .9f)))) }
        e.clips { q -> if (q.id == 0) listOf(Clip(e.id(), 0, 8, "A1")) else emptyList() }; e.modoCancion(true)
        val notas = suena()[0]
        fun valor(p: Proyecto, t: Float) = p.corridoPuntos(p.pistas[0]).toList().chunked(3).filter { it[0] <= t }.maxByOrNull { it[0] }?.get(2)
        val v = (0 until 128).map { valor(e.p, it + .5f) }
        e.ajustando = true; e.saltar(2); e.insertarCompases(); revisar(e, m)
        assertEquals(notas.map { x -> if (x[0] >= 32) listOf(x[0] + 16) + x.drop(1) else x }, suena()[0]); assertEquals(v.drop(32), (48 until 144).map { valor(e.p, it + .5f) }); assertEquals(2, e.pista.clips.last().desde)
        val q = assertNotNull(Archivos.cancion(Archivos.cancion(e.p), e::id)); assertEquals(suena(), suena(q))
        // Un trozo que cae encima parte al otro, y lo que queda después no vuelve a empezar.
        e.deshacer(); e.elegirPatron("A2"); e.ponerClip(0, 1); assertEquals(notas.filter { it[0] < 16 || it[0] >= 32 }, suena()[0]); revisar(e, m)
    }

    @Test fun midiConCompas() {
        for (n in 3..7) { e.ponerPulsos(n); e.formato = 1; e.queExportar = 0; e.entregar(false); val r = assertNotNull(Midi.leer(s.bytes, "x.mid", e::id)); assertEquals(n, r.proyecto.pulsos); assertTrue(r.avisos.none { "/4" in it }, "$n: ${r.avisos}")
            assertEquals(suena(e.p.copy(cancion = true)).flatten().map { it[0] to it[2] }.toSet(), suena(r.proyecto).flatten().map { it[0] to it[2] }.toSet(), "$n") }
    }

    @Test fun escalas() {
        assertEquals(0xAB5, Escalas.mascara(0, 1)); assertEquals(Escalas.mascara(0, 1), Escalas.mascara(9, 2)); Escalas.lista.forEach { assertTrue(it.notas.toSet().size == it.notas.size && it.notas[0] == 0) }
        e.ponerEscala(9, 2); revisar(e, m); assertEquals("La Menor", e.nombreEscala); e.agregar(Tipo.CINTA); revisar(e, m); e.cargar(Fabrica.preset(Tipo.CINTA, "Batería")); revisar(e, m)
        val q = assertNotNull(Archivos.cancion(Archivos.cancion(e.p), e::id)); assertEquals(9 to 2, q.raiz to q.escala)
        e.ponerEscala(9, 0); revisar(e, m); assertEquals("", e.nombreEscala)
    }

    @Test fun transponer() {
        e.agregar(Tipo.PRISMA); e.notas { listOf(e.nueva(0f, 60, 1f, .8f, true), e.nueva(4f, 64, 1f, .8f, true), e.nueva(8f, 67, 1f, .8f)) }
        fun va() = e.patron.notas.map { it.altura }
        e.transponer(1); assertEquals(listOf(61, 65, 67), va()); e.transponer(-1); e.transponer(12); assertEquals(listOf(72, 76, 67), va()); assertEquals(72, e.baseEditor); e.transponer(-12)
        e.ponerEscala(0, 1); e.transponer(1); assertEquals(listOf(62, 65, 67), va()); e.transponer(-1); assertEquals(listOf(60, 64, 67), va()); repeat(9) { e.transponer(12) }; assertEquals(listOf(120, 124, 67), va()); assertTrue("No caben" in e.mensaje); revisar(e, m)
        e.agregar(Tipo.PULSO); e.notas { listOf(e.nueva(0f, 36, 1f, .8f, true)) }; e.transponer(1); assertEquals(listOf(38), va()); e.transponer(-12); assertEquals(listOf(36), va()); e.transponer(-1); assertEquals(listOf(36), va())
    }

    @Test fun rehacer() {
        val a = e.p; e.mudo(0); val b = e.p; e.agregar(Tipo.COBRE); val c = e.p
        e.deshacer(); e.deshacer(); assertEquals(a, e.p); assertTrue(e.hayRehacer); revisar(e, m)
        e.rehacer(); assertEquals(b.pistas, e.p.pistas); revisar(e, m); e.rehacer(); assertEquals(c.pistas, e.p.pistas); assertTrue(!e.hayRehacer); revisar(e, m)
        e.deshacer(); e.solo(1); assertTrue(!e.hayRehacer); val d = e.p; e.rehacer(); assertEquals(d, e.p)
        // Un gesto que no cambió nada no gasta un paso.
        e.marcar(); e.deshacer(); assertEquals(b.pistas, e.p.pistas)
    }

    @Test fun maquinas() {
        e.elegirPista(0); val x = e.pista; val c = Tipo.ACIDA.params[0].i
        e.param(0, Mezcla.canal[0], .3f); e.trazar(c, 0f, .5f, 4f, .6f); e.trazar(Ca.VOLUMEN, 0f, .5f, 4f, .6f)
        m.cola += doubleArrayOf(4.0, 20.0, 0.0, -1.0, c.toDouble()); m.cola += doubleArrayOf(4.0, 21.0, 0.0, -1.0, Ca.LADO.toDouble()); e.latido(); assertEquals(2, e.controles.size)
        e.reemplazar(Tipo.MAREA); revisar(e, m); val y = e.pista
        assertEquals(Tipo.MAREA, y.tipo); assertEquals("Marea", y.nombre); assertEquals(0, e.p.pistas.indexOf(y)); assertEquals(x.clips, y.clips); assertEquals(x.patron.notas, y.patron.notas); assertEquals(.3f, y.valores[Ca.VOLUMEN]); assertEquals(setOf(Ca.VOLUMEN), y.patron.curvas.keys); assertEquals(setOf(21), e.controles.keys)
        e.renombrar("  Mi bajo\n"); e.cerrarNombre(); assertEquals("Mi bajo", e.pista.nombre); Tipo.entries.forEach { e.reemplazar(it); revisar(e, m); assertEquals("Mi bajo", e.pista.nombre) }
        e.renombrar(""); e.cerrarNombre(); assertEquals("Trama", e.pista.nombre)
        e.duplicarPista(); revisar(e, m); assertEquals("Trama 2", e.pista.nombre); assertEquals(1, e.p.pistas.indexOf(e.pista)); assertEquals(e.p.pistas[0].valores, e.pista.valores); assertTrue(e.pista.clips.isEmpty())
        assertEquals(x.patron.notas.map { it.altura }, e.pista.patron.notas.map { it.altura }); assertTrue(e.pista.patron.notas.none { n -> e.p.pistas[0].patron.notas.any { it.id == n.id } })
        repeat(12) { e.duplicarPista() }; assertEquals(PISTAS, e.p.pistas.size); assertEquals(PISTAS, e.p.pistas.map { it.nombre }.toSet().size); revisar(e, m); repeat(4) { e.deshacer() }; revisar(e, m)
    }

    @Test fun exportarPorMaquina() {
        e.porMaquina = true; e.entregar(false); val l = s.exportado!!; assertEquals("Viento sur.zip", l.first)
        val v = l.second.trim().split('\n').map { it.split('=') }; assertEquals(listOf("01 Ácida.wav", "02 Pulso.wav", "03 Prisma.wav", "04 Velo.wav"), v.map { it[0] }); assertEquals(1, v.map { it[1] }.toSet().size)
        e.mudo(0); e.queExportar = 1; e.ponerZona(0, 2); e.formato = 3; e.entregar(false); assertEquals(listOf("01 Velo.ogg"), s.exportado!!.second.trim().split('\n').map { it.substringBefore('=') })
        e.porMaquina = false; e.entregar(false); assertEquals("Viento sur.ogg", s.exportado!!.first); assertTrue(s.exportado!!.second.startsWith("o2048,") && s.exportado!!.second.endsWith("o0,"))
        val q = e.p.sola(2); assertEquals(e.p.compases, q.compases); assertEquals(listOf(true, true, false, true), q.pistas.map { e.p.corrido(q.pistas[it.id]).isEmpty() })
    }

    @Test fun transporte() {
        fun llega(tipo: Int, a: Int, b: Double = 1.0, d: Int = -1) { m.cola += doubleArrayOf(tipo.toDouble(), a.toDouble(), b, -1.0, d.toDouble()); e.latido() }
        llega(7, 0); assertTrue(e.sonando); llega(7, 0); assertTrue(e.sonando); llega(7, 1); assertTrue(!e.sonando); llega(7, 2); assertTrue(e.grabando); llega(7, 2)
        val d = TRANSPORTE * PARAMS; llega(4, 41, d = d); llega(4, 42, d = d + 1); assertEquals("Reproducir", e.nombreDestino(d))
        val f = Estudio(MotorFalso(), s); assertEquals(mapOf(41 to d, 42 to d + 1), f.controles)
        llega(3, 41, 1.0, d); assertTrue(e.sonando); llega(3, 41, 0.0, d); assertTrue(e.sonando); llega(3, 41, 1.0, d); assertTrue(!e.sonando); llega(3, 42, 1.0, d + 1); assertTrue(!e.sonando)
    }

    @Test fun master() {
        assertEquals(Ma.LIMITADOR + 1, Mezcla.master.size); Mezcla.master.forEachIndexed { i, x -> assertEquals(i, x.i) }; Mezcla.canal.forEachIndexed { i, x -> assertEquals(i + CANAL, x.i) }
        // Una canción de antes queda plana y sin limitador; una nueva lo trae.
        val vieja = assertNotNull(Archivos.cancion("""{"formato":"auroralab-cancion","pistas":[{"maquina":"acida","id":0}],"master":{"volumen":0.5}}""", e::id)); assertEquals(0f, vieja.master[Ma.LIMITADOR]); assertEquals(.5f, vieja.master[Ma.GRAVES]); assertEquals(.5f, vieja.pistas[0].valores[Ca.ANCHO])
        e.nuevo(); assertTrue(e.limitador); revisar(e, m); e.cambiarLimitador(); assertTrue(!e.limitador); revisar(e, m)
        e.param(MASTER, Mezcla.master[Ma.FRECUENCIA], .5f); assertTrue("1.1 kHz" in e.pantalla!!, e.pantalla); e.param(MASTER, Mezcla.master[Ma.GRAVES], 1f); assertTrue("+12" in e.pantalla!!); e.param(0, Mezcla.canal[Ca.ANCHO - CANAL], 1f); revisar(e, m)
        assertTrue("Ecualizador" in e.nombreDestino(MASTER * PARAMS + Ma.GRAVES)); assertTrue("Limitador" in e.nombreDestino(MASTER * PARAMS + Ma.TECHO)); assertTrue("Anchura" in e.nombreDestino(Ca.ANCHO))
    }

    @Test fun estilos() {
        assertEquals(Estilo.lista.size, Estilo.lista.map { it.nombre }.toSet().size)
        for (x in Estilo.lista) { assertEquals(3, x.partes.size); assertEquals(x.bateria, Fabrica.preset(Tipo.PULSO, x.bateria).nombre)
            for (k in 0..2) for (c in 3..7) { val t = x.patron(k, c, e::id); val n = "${x.nombre} $k en $c/4"
                x.partes[k].split(' ').forEach { g -> assertTrue(Regex("[0-7][:;~][Xxo.]+").matches(g), "$n: $g"); val dura = (g.length - 2) * if (g[1] == ';') .5f else 1f; assertTrue(dura % (x.pulsos * 4) == 0f, "$n: $g dura $dura") }
                assertTrue(t.compases in listOf(1, 2, 4), n); assertEquals(c * 4, t.porCompas); assertEquals(t.notas.size, t.visibles.size, n); assertTrue(t.notas.any { it.inicio == 0f }, n)
                assertEquals(t.notas.size, t.notas.map { it.inicio to it.altura }.toSet().size, n); assertEquals(t.notas.size, t.notas.map { it.id }.toSet().size) }
            assertEquals(3, (0..2).map { x.patron(it, x.pulsos, e::id).notas.map { n -> n.inicio to n.altura } }.toSet().size, x.nombre) }
        assertTrue(JUEGOS.values.all { it.size == 8 }); assertTrue(JUEGOS.keys.all { k -> Fabrica.de(Tipo.PULSO).any { it.grabaciones?.instrumento == k } })
    }

    @Test fun ponerEstilos() {
        val pulso = e.p.pistas.first { it.tipo == Tipo.PULSO }; e.elegirPista(pulso.id); e.modoCancion(true); e.tocar(); val a = e.p
        e.abrirEstilos(); val i = Estilo.lista.indexOfFirst { it.nombre == "Cumbia" }; e.ponerEstilo(i); revisar(e, m)
        assertTrue(e.sonando && !e.p.cancion); assertEquals("Cumbia", e.pista.preset); assertEquals("Llamador", e.pista.golpes[2]); assertEquals(a.tempo, e.p.tempo)
        e.ponerEstilo(tempo = true); assertEquals(94, e.p.tempo); e.ponerEstilo(tempo = false); assertEquals(a.tempo, e.p.tempo); e.ponerEstilo(bateria = false); assertEquals(pulso.preset, e.pista.preset); e.ponerEstilo(bateria = true)
        e.cerrarEstilos(false); assertEquals(a, e.p); assertTrue(e.sonando); revisar(e, m)
        e.abrirEstilos(); e.ponerEstilo(i); e.ponerLasTres(); revisar(e, m); assertEquals(true, e.p.cancion); val q = e.pista
        assertTrue(listOf("A1", "A3", "A4").all { q.lleno(it) }); assertEquals(pulso.patrones["A2"], q.patrones["A2"]); assertEquals(null, e.cuadrito)
        e.deshacer(); assertEquals(a.pistas, e.p.pistas); revisar(e, m)
        // El vals pide otro compás, y lo cambia solo si se elige su tempo.
        e.parar(); e.abrirEstilos(); val v = Estilo.lista.indexOfFirst { it.nombre == "Vals" }; e.ponerEstilo(v); assertEquals(4, e.p.pulsos); e.ponerEstilo(tempo = true); assertEquals(3, e.p.pulsos); e.cerrarEstilos(true); assertTrue(!e.sonando); assertEquals(3, e.p.pulsos); revisar(e, m)
    }

    /** Cambiar de máquina o de escala mientras suena no puede mandar callar todo. */
    @Test fun nadaSeCalla() { e.tocar(); val n = m.silencios; e.p.pistas.forEach { e.elegirPista(it.id) }; e.ponerEscala(2, 1); e.reemplazar(Tipo.MAREA); e.duplicarPista(); e.quitarPista(); assertEquals(n, m.silencios) }
}
