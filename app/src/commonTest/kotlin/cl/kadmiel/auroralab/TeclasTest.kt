package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TeclasTest {
    private val m = MotorFalso(); private val s = SistemaFalso(); private val e = Estudio(m, s); private val t = e.teclado
    private fun van() = m.tocadas.toList().also { m.tocadas.clear() }
    private fun maquina(x: Tipo) = e.elegirPista(e.p.pistas.first { it.tipo == x }.id)

    @Test fun tocaOctavaYFuerza() {
        maquina(Tipo.PRISMA); val p = e.p.sel; val o = e.pista.octava
        assertNull(t.letra(0)); assertTrue(t.baja('a')); assertTrue(t.baja('a')); assertTrue(t.baja('w')); assertTrue(t.baja(';'))
        assertEquals(listOf(Triple(p, o, .8f), Triple(p, o + 1, .8f), Triple(p, o + 16, .8f)), van()); assertEquals("A", t.letra(0)); assertNull(t.letra(18))
        // Cambiar de octava o de máquina con una tecla abajo no deja notas colgadas.
        t.baja('x'); t.baja('x'); assertEquals(o + 12, e.pista.octava); t.sube('x'); t.sube('a'); assertEquals(listOf(Triple(p, o, 0f)), van())
        maquina(Tipo.VELO); t.sube('w'); t.soltarTodo(); assertEquals(listOf(Triple(p, o + 1, 0f), Triple(p, o + 16, 0f)), van())
        t.baja('0'); t.sube('0'); t.baja('d'); assertEquals(1f, van().single().third); t.sube('d'); t.baja('3'); assertEquals(3, t.fuerza); assertTrue(!t.baja('q')); assertTrue(!t.sube('q'))
    }
    @Test fun shiftSostiene() {
        maquina(Tipo.PRISMA); val p = e.p.sel; val o = e.pista.octava
        t.baja(Teclas.PEDAL); t.baja('a'); t.sube('a'); t.baja('d'); t.sube('d'); assertEquals(2, van().size)
        t.baja('a'); assertEquals(listOf(Triple(p, o, 0f), Triple(p, o, .8f)), van()); t.sube(Teclas.PEDAL); assertEquals(listOf(Triple(p, o + 4, 0f)), van()); t.sube('a'); assertEquals(listOf(Triple(p, o, 0f)), van())
    }
    @Test fun escribirNoToca() {
        t.campos += this; assertTrue(!t.baja('a')); assertTrue(!t.baja(' ')); assertTrue(van().isEmpty()); t.campos -= this
        maquina(Tipo.PULSO); "asdfghjk".forEach { t.baja(it) }; assertEquals(NOTAS_PULSO.toList(), van().map { it.second }); t.baja('w'); t.baja('l'); assertTrue(van().isEmpty()); t.soltarTodo()
        t.visibles = true; t.idioma = "es"; assertEquals("Ñ", t.letra(16)); assertEquals("A", t.letraDeGolpe(0)); t.idioma = "fr"; assertEquals("Q", t.letra(0)); t.idioma = "de"; assertEquals("Z", t.letra(8))
    }
    @Test fun menuDeIdaYVuelta() {
        for (v in listOf(Vista.MEZCLA, Vista.PRESETS, Vista.MAQUINA)) { e.vista = v; e.alternarMenu(); assertEquals(Vista.MENU, e.vista); e.alternarMenu(); assertEquals(v, e.vista) }
        e.vista = Vista.EFECTOS; e.alternarMenu(); e.vista = Vista.EXPORTAR; e.alternarMenu(); assertEquals(Vista.MENU, e.vista); e.alternarMenu(); assertEquals(Vista.EFECTOS, e.vista)
    }
    @Test fun elEditorRecuerda() {
        maquina(Tipo.PRISMA); val a = e.p.sel; e.alargarPatron(); e.editar(true); e.desde = 16; val b = e.baseEditor
        maquina(Tipo.VELO); assertEquals(0, e.desde); maquina(Tipo.PRISMA); assertEquals(16 to b, e.desde to e.baseEditor)
        e.elegirPatron("B1"); assertEquals(0, e.desde); e.baseEditor = 72; e.elegirPatron("A1"); assertEquals(16, e.desde); e.elegirPatron("B1"); assertEquals(72, e.baseEditor)
        e.editar(false); e.editar(true); assertEquals(72, e.baseEditor); assertEquals(a, e.p.sel); e.nuevo(); assertEquals(0, e.desde)
    }
    @Test fun avisaUnaVezDelGesto() {
        e.toqueCortado(); assertTrue(e.avisoDeGestos); e.cerrarAvisoDeGestos(); e.toqueCortado(); assertTrue(!e.avisoDeGestos)
        val otra = Estudio(m, s); otra.toqueCortado(); assertTrue(otra.avisoDeGestos); otra.cerrarAvisoDeGestos(nuncaMas = true); Estudio(m, s).let { it.toqueCortado(); assertTrue(!it.avisoDeGestos) }
    }
}
