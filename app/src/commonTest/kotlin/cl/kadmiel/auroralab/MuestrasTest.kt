package cl.kadmiel.auroralab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MuestrasTest {
    private fun nuevo(m: MotorFalso = MotorFalso(), s: SistemaFalso = SistemaFalso()) = Triple(Estudio(m, s), m, s)
    private fun Estudio.recibir(vararg a: Pair<String, ByteArray>) = recibir(a.map { Archivo(it.first, it.second) })
    private val Estudio.zonas get() = pista.grabaciones!!.zonas

    @Test fun instrumentosDeLaApp() {
        val (e, m, _) = nuevo(); assertTrue(e.agregar(Tipo.CINTA)); revisar(e, m); assertEquals("Piano", e.pista.preset); assertEquals(2, m.zonas[e.p.sel]!!.first.size)
        val n = e.p.sel; e.cargar(e.presets(Tipo.CINTA).first { it.nombre == "Batería" }); revisar(e, m); assertEquals(36.0, m.zonas[n]!!.second[0][0])
        e.quitarPista(); revisar(e, m); e.deshacer(); revisar(e, m); e.deshacer(); revisar(e, m); e.elegirPista(n); assertEquals("Piano", e.pista.preset)
        // En Pulso las grabaciones son optativas.
        e.elegirPista(1); assertEquals(null, m.zonas[1]); e.cargar(e.presets(Tipo.PULSO).first { it.nombre == "Latina" }); revisar(e, m); assertNotNull(m.zonas[1]); e.cargar(e.presets(Tipo.PULSO)[0]); revisar(e, m); assertEquals(0, m.zonas[1]!!.first.size)
        // El teclado queda en el registro de cada uno, si nadie lo movió.
        val o = nuevo().first; o.agregar(Tipo.CINTA); fun pon(n: String): Int { o.cargar(o.presets(Tipo.CINTA).first { it.nombre == n }); return o.pista.octava }; assertEquals(listOf(36, 60, 72), listOf(pon("Batería"), pon("Violín"), pon("Xilófono"))); o.octava(-1); assertEquals(60, pon("Bajo"))
        assertTrue(e.muestras.cargando.isEmpty())
    }
    @Test fun unSonidoSuena() {
        val (e, m, s) = nuevo(); e.recibir("Mi piano C4.wav", sonido(60)); revisar(e, m)
        assertEquals(Tipo.CINTA, e.pista.tipo); val z = e.zonas.single(); assertEquals(listOf(0, 127, 60), listOf(z.desde, z.hasta, z.raiz)); assertEquals(.25f, z.afinar); assertEquals("Mi piano C4", z.nombre); assertEquals("Mi piano C4", e.pista.preset); assertTrue(e.muestras.editando)
        assertEquals(listOf("Mi piano C4"), e.muestras.guardadas.map { it.nombre })
        // Al volver a abrir la app sigue ahí, con su sonido.
        e.guardar(); val n = MotorFalso(); val f = Estudio(n, s); revisar(f, n); assertEquals(e.zonas, f.zonas); assertEquals(1, f.muestras.guardadas.size)
        // El mismo sonido otra vez no ocupa más lugar.
        e.nuevo(); e.recibir("copia.wav", sonido(60)); assertEquals(1, s.binarios.size); assertEquals(1, e.muestras.guardadas.size); revisar(e, m)
    }
    @Test fun loQueLlegaDeAfueraNoReemplaza() {
        val (e, m, _) = nuevo(); e.agregar(Tipo.CINTA); val n = e.p.sel; e.vista = Vista.MENU; e.recibir("voz.wav", sonido(57)); revisar(e, m); assertTrue(e.p.sel != n); assertEquals("piano", e.p.pistas.first { it.id == n }.grabaciones!!.instrumento)
        // Desde la pantalla de sonidos, sí es para esa máquina.
        e.elegirPista(n); e.vista = Vista.GRABACIONES; e.recibir("otra.wav", sonido(60)); assertEquals(n, e.p.sel); assertEquals("otra", e.zonas.single().nombre); revisar(e, m)
        // En Pulso, tampoco se pierde un golpe sin querer.
        e.elegirPista(1); e.recibir("risa.wav", sonido(0)); assertEquals(Tipo.CINTA, e.pista.tipo); assertNull(e.p.pistas.first { it.id == 1 }.grabaciones); revisar(e, m)
        while (e.p.pistas.size < PISTAS) e.agregar(Tipo.ACIDA); val antes = e.p; e.recibir("nada.wav", sonido(0)); assertEquals(antes, e.p)
    }
    @Test fun variosSeReparten() {
        val (e, m, _) = nuevo(); e.recibir("a_C3.wav" to sonido(48), "a_C4.wav" to sonido(60), "a_G4.wav" to sonido(67)); revisar(e, m)
        assertEquals(listOf(0 to 54, 55 to 63, 64 to 127), e.zonas.map { it.desde to it.hasta }); assertEquals(listOf(48, 60, 67), e.zonas.map { it.raiz })
        // Sin nota reconocible, uno por tecla y completos.
        e.nuevo(); e.recibir("bombo.wav" to sonido(0), "caja.wav" to sonido(0, 200), "roto.wav" to ByteArray(20)); revisar(e, m); assertEquals(listOf(36, 37), e.zonas.map { it.desde }); assertEquals(.5f, e.pista.valores[Ci.MODO])
        // Otro más se suma en la tecla siguiente.
        e.recibir("plato.wav", sonido(0, 300)); assertEquals(listOf(36, 37, 38), e.zonas.map { it.desde }); assertEquals("plato", e.muestras.zona!!.nombre); revisar(e, m)
        // La que se oye manda sobre la octava del nombre, y el nombre manda si se oye otra cosa.
        e.nuevo(); e.recibir("x C3.wav", sonido(60)); assertEquals(60, e.zonas[0].raiz); e.nuevo(); e.recibir("x D#3.wav", sonido(60)); assertEquals(51, e.zonas[0].raiz); e.nuevo(); e.recibir("x.wav", sonido(0)); assertEquals(60, e.zonas[0].raiz)
    }
    @Test fun golpesPropiosEnPulso() {
        val (e, m, s) = nuevo(); e.elegirPista(1); e.param(1, Tipo.PULSO.params[8], .9f); e.muestras.editar(true, 2); assertNull(e.muestras.zona)
        e.recibir("palmas.wav", sonido(0)); revisar(e, m); assertEquals(1, e.p.sel); assertEquals(listOf(2, 2, 2), e.zonas.single().let { listOf(it.desde, it.hasta, it.raiz) }); assertEquals(.5f, e.pista.valores[8]); assertEquals(1f, e.pista.valores[10])
        e.recibir("otras.wav", sonido(0, 200)); assertEquals("otras", e.zonas.single().nombre); e.recibir("x1.wav" to sonido(0, 50), "x2.wav" to sonido(0, 60)); assertEquals(listOf(2, 3), e.zonas.map { it.desde }); revisar(e, m)
        e.guardar(); val n = MotorFalso(); revisar(Estudio(n, s), n)
        e.muestras.editar(true, 3); assertEquals("x2", e.muestras.zona!!.nombre); e.muestras.sintetizar(); assertEquals(listOf(2), e.zonas.map { it.desde }); e.muestras.editar(true, 2); e.muestras.sintetizar(); assertNull(e.pista.grabaciones); revisar(e, m); assertEquals(0, m.zonas[1]!!.first.size)
        // Cambiar un golpe de una batería de la app deja los demás como venían.
        e.cargar(e.presets(Tipo.PULSO).first { it.nombre == "Acústica" }); val antes = e.muestras.todas.size; e.muestras.editar(true, 5); e.recibir("mio.wav", sonido(0)); assertEquals(antes + 1, e.zonas.size); revisar(e, m)
    }
    @Test fun editarUnaGrabacion() {
        val (e, m, s) = nuevo(); e.recibir("voz.wav", sonido(57)); val u = e.muestras; val total = 10400
        u.punto(Muestrario.Punta.INICIO, 500, total); u.punto(Muestrario.Punta.FIN, 9000, total); revisar(e, m); assertEquals(500 to 9000, u.zona!!.inicio to u.zona!!.fin)
        u.punto(Muestrario.Punta.FIN, 100, total); assertEquals(564, u.zona!!.fin); u.punto(Muestrario.Punta.FIN, 99999, total); assertEquals(0, u.zona!!.fin)
        s.audios.vuelta = doubleArrayOf(1000.0, 5000.0, .02, .9); u.buscarBucle(); assertEquals(listOf(1, 1000, 5000), u.zona!!.let { listOf(it.bucle, it.bucleA, it.bucleB) }); revisar(e, m)
        // Los puntos no se cruzan.
        u.punto(Muestrario.Punta.BUCLE_A, 9999, total); assertEquals(4968, u.zona!!.bucleA); u.punto(Muestrario.Punta.BUCLE_B, 0, total); assertEquals(5000, u.zona!!.bucleB); u.punto(Muestrario.Punta.INICIO, 7000, total); assertEquals(4968, u.zona!!.inicio); u.punto(Muestrario.Punta.FIN, 10, total); assertEquals(5000, u.zona!!.fin); u.punto(Muestrario.Punta.BUCLE_B, 9000, total); assertEquals(5000, u.zona!!.bucleB)
        s.audios.vuelta = doubleArrayOf(0.0, 0.0, 0.0, 0.0); val antes = u.zona; u.buscarBucle(); assertEquals(antes, u.zona)
        u.igualarVolumen(); assertEquals(5.02f, u.zona!!.volumen, .01f); u.afinar(); assertEquals(57 to .25f, u.zona!!.raiz to u.zona!!.afinar); u.quitar(); assertEquals(1, e.zonas.size)
        repeat(3) { e.deshacer(); revisar(e, m) }
        // Acercarse, correr y volver.
        assertNull(u.rango()); u.mirar(u.zona!!.audio); assertEquals(0 to total, u.rango()); u.acercar(2f, 0f); assertEquals(0 to 5200, u.rango()); u.correr(.5f); assertEquals(2600 to 7800, u.rango()); u.correr(9f); assertEquals(5200 to 10400, u.rango()); u.acercar(1000f, 1f); assertEquals(10000 to 10400, u.rango()); u.acercar(.001f); assertEquals(0 to total, u.rango()); assertTrue(!u.cerca)
        // En el mapa se corren los bordes o la grabación entera, con su raíz.
        val z = u.zona!!.copy(desde = 40, hasta = 60, raiz = 57); u.cambiar { z }; u.borde(Muestrario.Borde.IZQUIERDA, z, 5, 0); assertEquals(45, u.zona!!.desde); u.borde(Muestrario.Borde.DERECHA, z, -50, 0); assertEquals(40, u.zona!!.hasta); u.borde(Muestrario.Borde.ABAJO, z, 0, 60); assertEquals(61, u.zona!!.suave); u.cambiar { z }; u.borde(Muestrario.Borde.TODA, z, 90, 0); assertEquals(listOf(107, 127, 124), u.zona!!.let { listOf(it.desde, it.hasta, it.raiz) }); revisar(e, m)
        // Un instrumento de la app se vuelve propio al primer cambio, y conserva sus sonidos.
        e.cargar(e.presets(Tipo.CINTA)[0]); u.editar(true); u.elegir(1); u.cambiar { it.copy(volumen = -3f) }; revisar(e, m); assertEquals("", e.pista.grabaciones!!.instrumento); assertEquals(listOf("piano.ogg", "piano.ogg"), e.zonas.map { it.audio }); assertEquals(listOf(0f, -3f), e.zonas.map { it.volumen })
        u.mirar("piano.ogg"); assertEquals(1950 to 1600, u.rango()?.let { (a, b) -> a to minOf(b, 1600) }); u.elegirEn(40, 100); assertEquals(0, u.cual); u.elegirEn(40, 100); assertEquals(0, u.cual); u.seguir(100); u.seguir(40); assertEquals(0, u.cual); u.seguir(100); assertEquals(1, u.cual); u.quitar(); assertEquals(1, e.zonas.size); u.quitar(); assertEquals(1, e.zonas.size); revisar(e, m)
    }
    @Test fun loAtrasadoNoLlegaAOtraMaquina() {
        // Mientras se abre un instrumento, su lugar pasa a otra máquina.
        val s = object : SistemaFalso() { val cola = ArrayDeque<() -> Unit>(); override fun enFondo(trabajo: () -> Unit, luego: () -> Unit) { cola += { trabajo(); luego() } } }
        val m = MotorFalso(); val e = Estudio(m, s); fun atender() { while (s.cola.isNotEmpty()) s.cola.removeFirst()() }
        e.agregar(Tipo.CINTA); val n = e.p.sel; assertEquals(setOf(n), e.muestras.cargando); e.quitarPista(); e.agregar(Tipo.PULSO); assertEquals(n, e.p.sel); atender(); assertEquals(0, m.zonas[n]?.first.orEmpty().size); assertTrue(e.muestras.cargando.isEmpty())
        // Con varios cambios seguidos vale el último.
        e.agregar(Tipo.CINTA); val k = e.p.sel; for (q in listOf("Violín", "Batería", "Arpa")) e.cargar(e.presets(Tipo.CINTA).first { it.nombre == q }); atender(); revisar(e, m); assertEquals(2, m.zonas[k]!!.first.size); e.nuevo(); atender(); revisar(e, m); assertTrue(e.muestras.cargando.isEmpty())
    }
    @Test fun cortarEnGolpes() {
        val (e, m, s) = nuevo(); e.recibir("ritmo.wav", sonido(0)); s.audios.golpes = intArrayOf(0); e.muestras.cortar(); assertEquals(1, e.zonas.size)
        s.audios.golpes = intArrayOf(100, 2100, 4000, 9000); e.muestras.cortar(); revisar(e, m)
        assertEquals(listOf(36, 37, 38, 39), e.zonas.map { it.desde }); assertEquals(listOf(100 to 2100, 2100 to 4000, 4000 to 9000, 9000 to 10400), e.zonas.map { it.inicio to it.fin }); assertEquals(36 to .5f, e.pista.octava to e.pista.valores[Ci.MODO]); assertEquals("ritmo 4", e.zonas[3].nombre)
        e.deshacer(); assertEquals(1, e.zonas.size); revisar(e, m)
    }
    @Test fun instrumentosSfz() {
        val sfz = """
            // Un comentario
            <control> default_path=Sonidos\ note_offset=0
            #define ${'$'}SUELTA 0.8
            <global> ampeg_release=${'$'}SUELTA loop_mode=loop_continuous
            <group> lovel=1 hivel=80 volume=-6
            <region> sample=piano suave c3.wav lokey=c-1 hikey=53 pitch_keycenter=c3 tune=-12 loop_start=10 loop_end=99
            <region> sample=no esta.wav lokey=54 hikey=127
            <group> lovel=81 hivel=127 <region> sample=fuerte.wav key=60 pan=50
            <region> sample=fuerte.wav trigger=release key=60
        """.trimIndent()
        val (e, m, _) = nuevo(); e.recibir("Bueno/Mi piano.sfz" to sfz.encodeToByteArray(), "Bueno/Sonidos/Piano Suave C3.wav" to sonido(48), "Bueno/Sonidos/fuerte.wav" to sonido(60)); revisar(e, m)
        assertEquals("Mi piano", e.pista.preset); assertEquals(2, e.zonas.size); val (a, b) = e.zonas
        assertEquals(listOf(0, 53, 1, 80, 48, 1, 10, 100), listOf(a.desde, a.hasta, a.suave, a.fuerte, a.raiz, a.bucle, a.bucleA, a.bucleB)); assertEquals(-.12f, a.afinar, .001f); assertEquals(-6f, a.volumen)
        assertEquals(listOf(60, 60, 81, 127, 60), listOf(b.desde, b.hasta, b.suave, b.fuerte, b.raiz)); assertEquals(.5f, b.lado); assertTrue(e.pista.valores[Ci.SOLTAR] in 0.2f..0.4f)
        // Sin sus sonidos no se agrega nada.
        val antes = e.p; e.recibir("solo.sfz", sfz.encodeToByteArray()); assertTrue(e.p === antes)
        // El mismo, dentro de un ZIP.
        e.nuevo(); e.recibir("todo.zip", SistemaFalso().empaquetar(listOf(Archivo("Bueno/Mi piano.sfz", sfz.encodeToByteArray()), Archivo("Bueno/Sonidos/Piano Suave C3.wav", sonido(48)), Archivo("Bueno/Sonidos/fuerte.wav", sonido(60))))); assertEquals(2, e.zonas.size); revisar(e, m)
    }
    @Test fun sfzRarosNoSeCaen() {
        val base = "<global> a=1 <group> key=60 <region> sample=a.wav lokey=10 hikey=20 lorand=0 hirand=0.5 seq_length=3 seq_position=9 loop_start=5 loop_end=9 pitch_keytrack=0 off_by=1 <curve> x=1 #include \"b.sfz\" /* sin cerrar"
        for (k in 0..base.length) Sfz.leer(base.take(k)) { base }.let { it.zonas({ "x.ogg" }).forEach { z -> assertTrue(z.vuelta in 0 until z.vueltas && z.desde in 0..127 && z.hasta in 0..127) }; it.perillas() }
        var r = 7; repeat(2000) { val c = base.toCharArray(); repeat(5) { r = r * 1103515245 + 12345; c[(r ushr 8) % c.size] = ' ' + ((r ushr 16) and 63) }; Sfz.leer(c.concatToString()).let { it.zonas({ "x.ogg" }); it.perillas(); it.archivos } }
        assertEquals(11, Sfz.leer(base.substringBefore("<curve>")).zonas({ "x.ogg" }).size)
    }
    @Test fun seVaConSusGrabaciones() {
        val (e, m, s) = nuevo(); e.recibir("Mi voz.wav", sonido(57)); e.recibir("Otra A5.wav", sonido(81)); e.muestras.cambiar { it.copy(volumen = -2.5f, alReves = true) }; e.nombrar("Con voz")
        e.formato = 2; e.entregar(false); assertEquals("PK", s.bytes.decodeToString(0, 2)); val cancion = s.bytes; e.guardarPreset("Voces"); e.entregarPreset(false); val preset = s.bytes
        // En otro equipo suena igual.
        val (f, n, t) = nuevo(); f.recibir("Con voz.auroralab", cancion); revisar(f, n); assertEquals("Con voz", f.p.nombre); assertEquals(e.zonas, f.zonas); assertEquals(2, t.binarios.size); assertEquals(setOf("Mi voz", "Otra A5"), f.muestras.guardadas.map { it.nombre }.toSet())
        val (g, o, w) = nuevo(); g.agregar(Tipo.CINTA); g.recibir("x", preset); revisar(g, o); assertEquals("Voces", g.pista.preset); assertEquals(Tipo.CINTA, g.pista.tipo); assertEquals(2, w.binarios.size); g.guardar(); val q = MotorFalso(); revisar(Estudio(q, w), q)
        // Sin grabaciones propias sigue siendo un texto.
        val (h, _, x) = nuevo(); h.agregar(Tipo.CINTA); h.formato = 2; h.entregar(false); assertEquals('{', x.bytes.decodeToString()[0])
        // Un paquete roto no cambia nada, y uno sin su grabación abre igual.
        val antes = h.p; for (k in listOf(3, 9, 40, cancion.size - 60)) h.recibir("x", cancion.copyOf(k)); assertTrue(h.p === antes)
        val solo = t.desempaquetar(cancion)!!.take(1); h.recibir("x", t.empaquetar(solo)); assertEquals("Con voz", h.p.nombre)
    }
    @Test fun formatosDelSistema() {
        val (e, m, s) = nuevo(); e.recibir("nota.m4a", "M4A".encodeToByteArray() + byteArrayOf(64, 0, 0)); revisar(e, m); assertEquals(64, e.zonas.single().raiz); assertEquals("RIFF", s.binarios.values.single().decodeToString(0, 4))
        val antes = e.p; e.recibir("mala.m4a", ByteArray(30)); assertTrue(e.p === antes)
    }
    @Test fun conElMicrofono() {
        val (e, m, _) = nuevo(); e.muestras.grabar(); assertEquals(1.5f, e.muestras.grabando); assertEquals(.4f, e.muestras.nivel); e.muestras.grabar(); assertNull(e.muestras.grabando); assertEquals("Grabación 1", e.zonas.single().nombre); revisar(e, m)
        e.muestras.grabar(); e.muestras.grabar(); assertEquals(1, e.muestras.guardadas.size)
        val s = SistemaFalso(); val (f, _, _) = nuevo(s = s); f.muestras.grabar(); s.alGrabar!!(null); assertNull(f.muestras.grabando); assertTrue(f.muestras.guardadas.isEmpty())
    }
    @Test fun borrarGuardadas() {
        val (e, m, s) = nuevo(); e.recibir("uno.wav", sonido(57)); e.recibir("dos.wav", sonido(0, 300)); val (dos, uno) = e.muestras.guardadas; assertEquals("uno", uno.nombre)
        e.muestras.borrar(dos); assertEquals(2, e.muestras.guardadas.size); e.nombrar("Tema"); e.guardarCancion(); e.nuevo(); e.muestras.borrar(uno); assertEquals(2, e.muestras.guardadas.size)
        e.borrarCancion("Tema"); e.muestras.borrar(uno); assertEquals(listOf("dos"), e.muestras.guardadas.map { it.nombre })
        e.muestras.usar(e.muestras.guardadas[0]); revisar(e, m); assertEquals("dos", e.zonas.single().nombre); assertEquals(1, s.binarios.size)
    }
    @Test fun notasEnLosNombres() {
        for ((t, n) in listOf("Piano C4" to 60, "violin_F#3" to 54, "x-Bb2.wav" to 46, "a/b C3/Cello A2 pp.wav" to 45, "C-1" to 0, "Gs4" to 68, "Kick" to null, "Pad 12" to null, "ABC4" to null, "take a2b" to null, "E10" to null)) assertEquals(n, Reparto.nota(t), t)
    }
    @Test fun lasQueNoEstanSeAvisan() {
        // Una canción que nombra una grabación borrada abre, y lo demás suena.
        val (e, m, s) = nuevo(); e.recibir("uno.wav", sonido(57)); e.guardar(); s.binarios.clear(); val n = MotorFalso(); val f = Estudio(n, s); assertEquals(0L, n.zonas[f.p.sel]!!.first.single()); assertEquals(1, f.zonas.size)
    }
}
