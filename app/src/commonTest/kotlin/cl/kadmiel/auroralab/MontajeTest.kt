package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MontajeTest {
    private fun nuevo(m: MotorFalso = MotorFalso(), s: SistemaFalso = SistemaFalso()) = Triple(Estudio(m, s), m, s)
    @Test fun vaYVuelveComoTexto() {
        for (q in Montajes.todos) {
            val m = assertNotNull(q.montaje); val (a, b) = m.texto(); assertEquals(m, Montaje.leer(a, b), q.nombre); assertEquals(m, m.revisado(), q.nombre)
            assertTrue((0..1).any { m.de(BORDE, it) >= 0 }, q.nombre + " no llega a la salida"); assertTrue(q.valores.values.all { it in 0f..1f }, q.nombre)
        }
        assertEquals(Montajes.todos.size, Montajes.todos.map { it.nombre }.toSet().size)
        // Lo que no se entiende se ignora: módulos que no existen, entradas de más y lugares fuera de rango.
        val m = Montaje.leer("oscilador nada filtro", "3a<1a 3d<1a 2a<1a 13a<1a 0a<1a sa<3a sc<1a sa<99z 3b<tb"); assertEquals(0, m.modulos[1]); assertEquals(listOf(0, BORDE * 4 + 1, -1, -1), m.cables.subList(8, 12)); assertEquals(8, m.de(BORDE, 0)); assertEquals(3, m.cables.count { it >= 0 })
    }
    @Test fun ponerUnirYDeshacer() {
        val (e, m, _) = nuevo(); assertTrue(e.agregar(Tipo.TRAMA)); val k = e.p.sel; val primero = assertNotNull(e.pista.montaje); assertEquals(primero.numeros().toList(), m.montajes[k])
        e.unir(1, 1, 0); assertEquals(0, e.pista.montaje!!.de(1, 1)); assertEquals(e.pista.montaje!!.numeros().toList(), m.montajes[k])
        e.deshacer(); assertEquals(primero, e.pista.montaje); assertEquals(primero.numeros().toList(), m.montajes[k])
        // Cambiar un módulo deja sus perillas en su comienzo y suelta los cables que ya no tienen dónde ir.
        val eco = MODULOS.indexOfFirst { it?.clave == "eco" }; e.ponerModulo(3, eco); assertEquals(MODULOS[eco]!!.perillas[2].inicial, e.pista.valores[3 * POR_LUGAR + 2]); assertTrue(e.pista.montaje!!.cables.none { it == 3 * 4 + 1 })
        e.ponerModulo(3, 0); assertEquals(listOf(-1, -1, -1, -1), e.pista.montaje!!.cables.subList(12, 16)); assertTrue(e.pista.montaje!!.cables.none { it / 4 == 3 && it >= 0 })
        e.deshacer(); e.deshacer(); assertEquals(primero, e.pista.montaje); assertEquals(Montajes.todos[0].valor(PARES_TRAMA[18]), e.pista.valores[18])
        e.permutar(1, 9); assertEquals(Montajes.todos[0].valor(PARES_TRAMA[6]), e.pista.valores[54]); assertEquals(0, e.pista.montaje!!.modulos[1]); e.deshacer(); assertEquals(primero, e.pista.montaje); e.mudar(4, 5); assertEquals(-1, e.pista.montaje!!.cables[4]); assertEquals(primero.cables[4], e.pista.montaje!!.cables[5]); e.deshacer(); val p = primero.permutar(0, 5); assertEquals(primero, p.permutar(0, 5)); assertEquals(p, p.revisado())
    }
    @Test fun seGuardaYSeNombra() {
        val (e, m, _) = nuevo(); e.agregar(Tipo.TRAMA); val k = e.p.sel; e.unir(2, 1, 5); e.cargar(e.pista.let { Preset(Tipo.TRAMA, "Mía", mapOf(3 to .2f), montaje = it.montaje) }); val antes = e.pista
        var id = 0; val q = assertNotNull(Archivos.cancion(Archivos.cancion(e.p)) { id++ }).pistas.first { it.id == k }; assertEquals(antes.montaje, q.montaje); assertEquals(antes.valores, q.valores)
        val r = assertNotNull(Archivos.preset(Archivos.preset(Fabrica.preset(Tipo.TRAMA, "Faro")))); assertEquals(Fabrica.preset(Tipo.TRAMA, "Faro").montaje, r.montaje); assertNull(Archivos.preset(Archivos.preset(Fabrica.de(Tipo.ACIDA)[0]))!!.montaje)
        e.cargar(Montajes.todos[0]); assertEquals("Oscilador 1: Semitono", e.nombreParam(1)); e.param(k, PARES_TRAMA[1], 1f); assertEquals("Semitono  +12", e.pantalla); assertEquals(Montajes.todos[0].montaje!!.numeros().toList(), m.montajes[k])
    }
}
