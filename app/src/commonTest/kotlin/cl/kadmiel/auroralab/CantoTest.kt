package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CantoTest {
    private fun nuevo(m: MotorFalso = MotorFalso(), s: SistemaFalso = SistemaFalso()) = Triple(Estudio(m, s), m, s)
    private fun nota(id: Int, t: Float, n: Int = 60) = Nota(id, t, n, 1f, .8f)
    @Test fun cadaNotaDiceSuSilaba() {
        val (e, m, _) = nuevo(); assertTrue(e.agregar(Tipo.VERBO)); val k = e.p.sel; e.ponerLetra("uno dos tres")
        // Un acorde dice una sola sílaba, y al acabarse la letra se vuelve al comienzo.
        e.notas { listOf(nota(1, 4f), nota(2, 0f), nota(3, 0f, 64), nota(4, 8f), nota(5, 12f)) }
        assertEquals("uno dos tres", m.letras[k]); assertEquals(listOf(1, 0, 0, 2, 0), m.dicen[k].toList())
        assertEquals(mapOf(1 to "dos", 2 to "uno", 3 to "uno", 4 to "tres", 5 to "uno"), e.dichas())
        e.deshacer(); e.ponerLetra(""); assertEquals("", m.letras[k]); assertTrue(m.dicen[k].all { it == -1 }); assertTrue(e.dichas().isEmpty())
    }
    @Test fun cadaPatronConSuLetra() {
        val (e, m, _) = nuevo(); e.agregar(Tipo.VERBO); val k = e.p.sel; e.ponerLetra("la le"); e.notas { listOf(nota(1, 0f), nota(2, 4f)) }
        e.elegirPatron("A2"); assertEquals("la le", e.letra); e.apartarLetra(true); e.ponerLetra("sol mar luz"); e.notas { listOf(nota(3, 0f), nota(4, 4f), nota(5, 8f)) }
        assertEquals("sol mar luz", m.letras[k]); assertEquals(listOf(0, 1, 2), m.dicen[k].toList())
        e.elegirPatron("A1"); assertEquals("la le", e.letra); assertEquals("la le", m.letras[k]); assertEquals(listOf(0, 1), m.dicen[k].toList())
        // En una canción van todas juntas, y cada patrón parte en la suya.
        val p = e.p.copy(cancion = true).cambiar(k) { it.copy(clips = listOf(Clip(90, 0, 2, "A1"), Clip(91, 2, 1, "A2"))) }
        val c = Canto.de(p, p.cambiar(k) { it }.pistas.first { it.id == k }, m::silabas); assertEquals("la le\nsol mar luz", c.texto); assertEquals(mapOf("A1" to (0 to 2), "A2" to (2 to 3)), c.partes)
        val dicen = ArrayList<Int>(); val l = p.corrido(p.pistas.first { it.id == k }, c, dicen); assertEquals(l.size / POR_NOTA, dicen.size); assertEquals(listOf(0, 1, 0, 1, 2, 3, 4), dicen)
        e.elegirPatron("A2"); e.apartarLetra(false); assertEquals("la le", e.letra); assertNull(e.patron.letra)
    }
    @Test fun seGuardaConLaCancionYConElPreset() {
        val (e, _, _) = nuevo(); e.agregar(Tipo.VERBO); val k = e.p.sel; e.ponerLetra("ñandú\nque \"canta\""); e.elegirPatron("A2"); e.apartarLetra(true); e.ponerLetra("otra")
        var id = 0; val q = assertNotNull(Archivos.cancion(Archivos.cancion(e.p)) { id++ }).pistas.first { it.id == k }; assertEquals("ñandú\nque \"canta\"", q.letra); assertEquals("otra", q.patrones["A2"]?.letra); assertNull(q.patrones["A1"]?.letra)
        // Cambiar de voz no borra lo escrito; un preset propio trae la suya.
        e.cargar(Fabrica.preset(Tipo.VERBO, "Robot")); assertEquals("ñandú\nque \"canta\"", e.pista.letra); assertEquals(0f, e.pista.valores[Vb.HUMANO])
        e.cargar(assertNotNull(Archivos.preset(Archivos.preset(Preset(Tipo.VERBO, "Mía", emptyMap(), letra = "hola"))))); assertEquals("hola", e.pista.letra)
        assertNull(Archivos.preset(Archivos.preset(Fabrica.de(Tipo.ACIDA)[0]))!!.letra); assertEquals("a\nb", Canto.limpiar("a\n\u0000b\t")); assertEquals(Canto.LARGO, Canto.limpiar("x".repeat(9999)).length)
    }
}
