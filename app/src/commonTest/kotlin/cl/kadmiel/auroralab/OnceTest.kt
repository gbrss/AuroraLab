package cl.kadmiel.auroralab

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OnceTest {
    @Test fun lasCancionesDeEjemploSuenan() {
        val (e, m, _) = abierto()
        Ejemplo.lista.indices.forEach { i ->
            e.abrirEjemplo(i)
            assertEquals(3, e.p.pistas.size); assertEquals(24, e.p.compases); assertEquals(4, e.p.secciones.size)
            assertTrue(e.p.pistas.all { q -> m.notas[q.id].isNotEmpty() && q.clips.all { it.patron in q.patrones } })
            val otro = Archivos.cancion(Archivos.cancion(e.p)) { 1 }!!
            assertEquals(e.p.pistas.map { e.p.corrido(it).size }, otro.pistas.map { otro.corrido(it).size })
        }
    }

    private fun abierto(): Triple<Estudio, MotorFalso, SistemaFalso> { val m = MotorFalso(); val s = SistemaFalso(); return Triple(Estudio(m, s), m, s) }

    @Test fun humanizarNoAlejaLasNotas() {
        val (e, _, _) = abierto()
        e.notas { listOf(Nota(1, 0f, 60, 1f, .8f), Nota(2, 0f, 64, 1f, .8f), Nota(3, 4f, 62, 1f, .8f)) }
        repeat(20) { e.humanizar(Random(it)) }
        val n = e.patron.notas
        assertEquals(n[0].inicio, n[1].inicio)
        assertTrue(n[0].inicio in 0f..Estudio.HUMANO && n[2].inicio in 4f..4f + Estudio.HUMANO)
        assertTrue(n.all { it.fuerza in .2f..1f && it.largo > .8f })
    }

    @Test fun laProbabilidadSeGuarda() {
        val (e, _, _) = abierto()
        e.notas { listOf(Nota(1, 0f, 60, 1f, .8f, suerte = .5f), Nota(2, 4f, 62, 1f, .8f)) }
        val otro = Archivos.cancion(Archivos.cancion(e.p)) { 1 }!!
        assertEquals(listOf(.5f, 1f), otro.pistas[otro.sel].patron.notas.map { it.suerte })
    }
}
