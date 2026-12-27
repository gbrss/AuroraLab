package cl.kadmiel.auroralab

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkinsTest {
    private val s = SistemaFalso()
    private fun abrir() = Estudio(MotorFalso(), s)
    private val foto = ByteArray(40) { it.toByte() }.also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }

    @Test fun colores() {
        for (c in listOf(0, 0xFFFFFF, 0x2DD4BF, 0xA855F7, 0x123456, 0xFF0000, 0x00FF00, 0x0000FF)) {
            val r = Lab.de(c).rgb(); for (k in listOf(0, 8, 16)) assertTrue(abs((r shr k and 255) - (c shr k and 255)) <= 2, "${Lab.hex(c)} ${Lab.hex(r)}")
            val (h, a, v) = Lab.hsv(c).toList(); assertEquals(c, Lab.deHsv(h, a, v)); assertEquals(c, Lab.deHex(Lab.hex(c)))
        }
        assertTrue(abs(Lab.contraste(0, 0xFFFFFF) - 21) < .01f); assertEquals(null, Lab.deHex("#12")); assertEquals(null, Lab.deHex("#12345g"))
    }
    /** En las nueve, todo lo que se escribe tiene que leerse, y las máquinas distinguirse. */
    @Test fun lasDeFabricaSeLeen() {
        assertEquals(9, Skin.fabrica.size); assertEquals(9, Skin.fabrica.map { it.id }.toSet().size)
        for (k in Skin.fabrica) {
            val t = Tinte(k); assertEquals(emptyList(), k.ilegibles(), k.nombre)
            for ((n, c, f) in listOf(Triple("texto", t.claro, t.tecla), Triple("lila", t.lila, t.tecla), Triple("rotulo", t.rotulo, t.tecla), Triple("calipso", t.calipso, t.fondo), Triple("botón", t.fondo, t.acida), Triple("botón claro", t.fondo, t.calipso), Triple("activo", t.claro, t.activo), Triple("aviso", t.tecla, t.claro)))
                assertTrue(Lab.contraste(c and 0xFFFFFF, f and 0xFFFFFF) >= (if (n == "texto" || n == "lila") 4.5f else 3.6f), "${k.nombre}, $n: ${Lab.contraste(c and 0xFFFFFF, f and 0xFFFFFF)}")
            assertTrue(Lab.contraste(t.apagado and 0xFFFFFF, t.tecla and 0xFFFFFF) >= 3f, "${k.nombre} apagado"); assertTrue(Lab.contraste(t.ambar and 0xFFFFFF, t.fondo and 0xFFFFFF) >= 3f, "${k.nombre} ámbar")
            val m = listOf(0xFF2DD4BF, 0xFFA855F7, 0xFF7C86FF, 0xFFE667DC, 0xFFF2A26B, 0xFFFF7F93, 0xFF9FE36B, 0xFF55BFFA, 0xFFFFD95E, 0xFFF1DDB8, 0xFFFF9BC2, 0xFFBFD6F2).map { t.maquina(it.toInt()) and 0xFFFFFF }
            assertEquals(12, m.toSet().size, k.nombre); m.forEach { assertTrue(Lab.contraste(it, t.fondo and 0xFFFFFF) >= 3f, "${k.nombre} ${Lab.hex(it)}") }
            // El piano nunca se da vuelta, y las letras de sus teclas se leen.
            assertTrue(Lab.de(t.tecla(0xFFDAD6F6.toInt()) and 0xFFFFFF).l > Lab.de(t.tecla(0xFF1D1940.toInt()) and 0xFFFFFF).l + .4f, k.nombre)
        }
    }
    @Test fun auroraNoCambia() { val t = Tinte(Skin.AURORA); for (c in listOf(0xFF2DD4BF, 0x6B040309, 0xFF123C46).map { it.toInt() }) { assertEquals(c, t.pinta(c)); assertEquals(c, t.tecla(c)) }; assertEquals(0xFF7FF0E0.toInt(), t.calipso) }

    @Test fun corregir() {
        val malas = listOf(Skin("x", "x", 0x101010, 0x202020, 0x151515, 0x222222, 0x303030), Skin("x", "x", 0xFFFFFF, 0xEEEEEE, 0xFFFF00, 0xF0F0F0, 0xDDDDDD), Skin("x", "x", 0x000000, 0xFFFFFF, 0x808080, 0x808080, 0x808080),
            Skin("x", "x", 0xFF0000, 0x00FF00, 0x0000FF, 0xFF00FF, 0xFFFF00), Skin("x", "x", 0x7F7F7F, 0x7F7F7F, 0x7F7F7F, 0x7F7F7F, 0x7F7F7F), Skin("x", "x", 0x999999, 0x111111, 0x7F7F7F, 0x7F7F7F, 0x7F7F7F))
        for (m in malas) { assertTrue(m.ilegibles().isNotEmpty()); assertEquals(emptyList(), m.legible().ilegibles(), m.toString() + m.legible()) }
        val azar = kotlin.random.Random(7); repeat(400) { val m = Skin("x", "x", azar.nextInt(0x1000000), azar.nextInt(0x1000000), azar.nextInt(0x1000000), azar.nextInt(0x1000000), azar.nextInt(0x1000000)); assertEquals(emptyList(), m.legible().ilegibles(), "$m ${m.legible()}") }
        for (k in Skin.fabrica) assertEquals(k, k.legible(), k.nombre)
    }
    @Test fun deUnaFoto() {
        val azar = kotlin.random.Random(3)
        for (f in listOf(IntArray(400) { if (it % 9 == 0) 0xFF8844 else 0x102038 }, IntArray(400) { if (it % 5 == 0) 0x207040 else 0xF0ECE0 }, IntArray(50) { 0x808080 }, IntArray(1), IntArray(1296) { azar.nextInt() })) assertEquals(emptyList(), Skin.deFoto(f, Skin.AURORA).ilegibles())
        val mar = Skin.deFoto(IntArray(400) { if (it % 9 == 0) 0xFF8844 else 0x102038 }, Skin.AURORA); assertTrue(!mar.clara); assertTrue(abs(Lab.de(mar.acento).tinte - Lab.de(0xFF8844).tinte) < 12)
        assertTrue(Skin.deFoto(IntArray(400) { if (it % 5 == 0) 0x207040 else 0xF0ECE0 }, Skin.AURORA).clara); assertEquals(Skin.AURORA, Skin.deFoto(IntArray(0), Skin.AURORA))
    }
    @Test fun crearGuardarYVolver() {
        val e = abrir(); assertEquals("aurora", e.skins.actual.id); e.skins.elegir(Skin.fabrica[2]); assertTrue(Pintura.tinte.clara)
        assertEquals("papel", abrir().skins.actual.id)
        e.skins.editar(); assertEquals(Vista.SKINS, e.vista); e.skins.cual = 2; e.skins.ponerColor(0x804020); assertEquals(0x804020, e.skins.actual.acento); assertEquals("papel", e.skins.id)
        e.vista = Vista.MEZCLA; assertTrue(e.skins.editando); e.guardar(); assertEquals("papel", abrir().skins.actual.id)
        assertTrue(!e.skins.guardar("  ")); assertTrue(!e.skins.guardar("aurora")); assertTrue(e.skins.guardar("Tierra")); assertEquals("mia-1", e.skins.actual.id)
        val f = abrir(); assertEquals("Tierra", f.skins.actual.nombre); assertEquals(0x804020, f.skins.actual.acento); assertEquals(10, f.skins.todas.size)
        f.skins.editar(f.skins.actual); f.skins.ponerColor(0x305080); f.skins.cancelar(); assertEquals(0x804020, f.skins.actual.acento)
        f.skins.editar(Skin.AURORA); f.skins.cual = 4; f.skins.ponerColor(0x0A0817); assertTrue(f.skins.guardar("Ilegible")); assertEquals(emptyList(), f.skins.actual.ilegibles()); assertEquals("mia-2", f.skins.actual.id)
        f.skins.borrar(f.skins.actual); assertEquals("aurora", f.skins.actual.id); assertEquals(1, f.skins.propias.size); assertEquals("aurora", abrir().skins.actual.id)
    }
    @Test fun fotos() {
        val e = abrir(); e.recibir("IMG.jpg", foto); assertTrue(e.skins.editando); val n = e.skins.actual.imagen; assertTrue(n.endsWith(".jpg")); assertTrue(s.binarios.containsKey("skins/$n"))
        e.skins.colores = IntArray(90) { 0x334466 + it }; e.skins.coloresDeLaFoto(); assertEquals(emptyList(), e.skins.actual.ilegibles()); assertTrue(e.skins.guardar("Mi foto"))
        assertTrue(abrir().skins.foto!!.contentEquals(foto))
        e.skins.entregar(false); val (nombre, texto) = s.exportado!!; assertEquals("Mi foto.auroraskin", nombre)
        val otro = SistemaFalso(); val f = Estudio(MotorFalso(), otro); f.recibir(nombre, texto.encodeToByteArray()); assertEquals("Mi foto", f.skins.actual.nombre); assertTrue(f.skins.foto!!.contentEquals(foto)); f.recibir(nombre, texto.encodeToByteArray()); assertEquals("Mi foto 2", f.skins.actual.nombre)
        e.skins.editar(e.skins.actual); e.skins.quitarFoto(); assertEquals(null, e.skins.foto); e.skins.cancelar(); assertTrue(e.skins.foto != null)
        e.skins.borrar(e.skins.actual); assertEquals(null, e.skins.foto)
        val antes = e.skins.actual; e.recibir("mala.png", ByteArray(2000).also { it[1] = 'P'.code.toByte(); it[2] = 'N'.code.toByte(); it[3] = 'G'.code.toByte() }); assertEquals(antes, e.skins.actual)
    }
    @Test fun archivosRaros() {
        assertEquals(null, Archivos.skin("{}")); assertEquals(null, Archivos.skin("hola")); assertEquals(null, Archivos.skin("""{"formato":"auroralab-skin","fondo":"#000000"}"""))
        val base = """"fondo":"#000000","paneles":"#111111","acento":"#ff0000","segundo":"#00ff00","texto":"#ffffff""""
        val (k, b) = Archivos.skin("""{"formato":"auroralab-skin",$base,"perillas":99,"sombra":-5,"foto":"%%%"}""")!!; assertEquals(3, k.perillas); assertEquals(0f, k.sombra); assertEquals(null, b); assertEquals("Importada", k.nombre)
        assertEquals(emptyList(), Archivos.skins("[1,{}]")); assertEquals(0, Archivos.skins("""[{"id":"aurora",$base}]""").size); assertEquals("", Archivos.skins("""[{"id":"mia-4",$base,"imagen":"../../x.jpg"}]""")[0].imagen)
        assertTrue(!Skins.esImagen("RIFF....WAVEfmt ....".encodeToByteArray())); assertTrue(!Skins.esImagen("....ftypM4A ....".encodeToByteArray()))
    }
}
