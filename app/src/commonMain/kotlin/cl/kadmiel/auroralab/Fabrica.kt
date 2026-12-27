package cl.kadmiel.auroralab

/** Los presets que trae la app. */
object Fabrica {
    private fun a(n: String, vararg v: Pair<Int, Float>) = Preset(Tipo.ACIDA, n, v.toMap())
    private fun s(n: String, vararg v: Pair<Int, Float>) = Preset(Tipo.PRISMA, n, v.toMap())
    /** Tono, golpe, caída y nivel de cada golpe, de 0 a 100. */
    private fun p(n: String, vararg g: List<Int>) = Preset(Tipo.PULSO, n, g.flatMapIndexed { i, l -> l.mapIndexed { j, v -> i * 4 + j to v / 100f } }.toMap())

    /** Una batería grabada: suena entera, sin recortar su caída. */
    private fun k(n: String, archivo: String) = Preset(Tipo.PULSO, n, (0..7).associate { it * 4 + 2 to 1f }, grabaciones = Grabaciones(archivo))

    private val acida = listOf(
        a("Neblina"),
        a("Goma", Ac.CORTE to .2f, Ac.RESO to .42f, Ac.ENV to .72f, Ac.CAIDA to .28f, Ac.SAT to .15f),
        a("Filo", Ac.CORTE to .46f, Ac.RESO to .88f, Ac.ENV to .5f, Ac.CAIDA to .6f, Ac.SAT to .7f, Ac.VOLUMEN to .89f),
        a("Subsuelo", Ac.CORTE to .22f, Ac.RESO to .1f, Ac.ENV to .18f, Ac.CAIDA to .3f, Ac.ONDA to 1f, Ac.SAT to .3f, Ac.VOLUMEN to .65f),
        a("Garúa", Ac.CORTE to .4f, Ac.RESO to .6f, Ac.ENV to .3f, Ac.RITMO to .22f, Ac.FONDO to .45f, Ac.ONDA to 1 / 3f, Ac.VOLUMEN to .67f),
        a("Ceniza", Ac.CORTE to .3f, Ac.RESO to .8f, Ac.ENV to .66f, Ac.CAIDA to .2f, Ac.SAT to .95f, Ac.ACENTO to .9f, Ac.VOLUMEN to .99f),
        a("Junco", Ac.CORTE to .55f, Ac.RESO to .25f, Ac.ENV to .25f, Ac.CAIDA to .5f, Ac.ONDA to 2 / 3f, Ac.DESLIZAR to .6f, Ac.SAT to .2f, Ac.VOLUMEN to .69f),
        a("Turbina", Ac.CORTE to .34f, Ac.RESO to .75f, Ac.ENV to .4f, Ac.RITMO to .62f, Ac.FONDO to .6f, Ac.SAT to .5f, Ac.VOLUMEN to .79f),
        a("Cuerda", Ac.CORTE to .38f, Ac.RESO to .12f, Ac.ENV to .34f, Ac.CAIDA to .4f, Ac.ACENTO to .3f, Ac.SAT to .22f, Ac.DESLIZAR to .1f, Ac.VOLUMEN to .68f)
    )
    private val pulso = listOf(
        p("Galpón"),
        p("Cemento", listOf(40, 70, 60, 77), listOf(38, 70, 62, 71), listOf(45, 60, 60, 63), listOf(40, 60, 40, 63), listOf(45, 60, 40, 62), listOf(45, 60, 55, 59), listOf(38, 60, 55, 68), listOf(40, 50, 40, 54)),
        p("Papel", listOf(60, 35, 28, 83), listOf(66, 75, 25, 72), listOf(62, 40, 25, 70), listOf(65, 70, 20, 70), listOf(66, 70, 25, 68), listOf(62, 60, 32, 64), listOf(64, 40, 30, 74), listOf(62, 60, 20, 58)),
        p("Trueno", listOf(30, 55, 92, 76), listOf(30, 60, 85, 68), listOf(32, 60, 88, 62), listOf(30, 60, 80, 62), listOf(34, 40, 55, 59), listOf(32, 40, 85, 55), listOf(30, 70, 88, 69), listOf(28, 50, 80, 52)),
        k("Acústica", "pulso_acustica"),
        k("Latina", "pulso_latina"),
        p("Juguete", listOf(76, 85, 35, 78), listOf(80, 40, 30, 68), listOf(80, 60, 30, 66), listOf(82, 40, 45, 68), listOf(80, 20, 35, 66), listOf(78, 20, 45, 62), listOf(80, 80, 40, 72), listOf(80, 80, 45, 62)),
        p("Perreo", listOf(42, 80, 62, 80), listOf(58, 85, 18, 85), listOf(50, 60, 40, 76), listOf(62, 70, 35, 84), listOf(55, 40, 18, 92), listOf(55, 40, 45, 72), listOf(45, 60, 50, 75), listOf(60, 50, 25, 76)),
        p("Trampa", listOf(26, 60, 97, 87), listOf(60, 85, 28, 80), listOf(46, 80, 48, 74), listOf(70, 80, 18, 92), listOf(70, 35, 14, 97), listOf(66, 35, 58, 72), listOf(28, 40, 80, 75), listOf(72, 30, 30, 71)),
        p("Bodega", listOf(44, 85, 50, 81), listOf(48, 65, 45, 69), listOf(52, 75, 52, 76), listOf(56, 60, 30, 83), listOf(52, 60, 26, 78), listOf(50, 60, 60, 70), listOf(50, 50, 50, 71), listOf(48, 60, 35, 71)),
        p("Fábrica", listOf(36, 95, 58, 87), listOf(38, 90, 30, 70), listOf(40, 85, 60, 70), listOf(30, 90, 45, 79), listOf(42, 75, 16, 75), listOf(38, 75, 55, 62), listOf(30, 80, 65, 75), listOf(26, 85, 50, 69)),
        p("Cartón", listOf(48, 70, 42, 81), listOf(40, 90, 34, 76), listOf(40, 70, 38, 79), listOf(44, 60, 40, 77), listOf(40, 50, 30, 75), listOf(38, 50, 50, 63), listOf(44, 60, 42, 77), listOf(46, 40, 30, 71)),
        p("Terciopelo", listOf(38, 30, 60, 77), listOf(56, 45, 30, 80), listOf(58, 45, 36, 76), listOf(52, 25, 40, 86), listOf(62, 20, 22, 92), listOf(60, 20, 48, 72), listOf(40, 30, 60, 71), listOf(64, 20, 25, 71)),
        p("Ochentas", listOf(46, 75, 45, 81), listOf(44, 80, 72, 68), listOf(50, 70, 62, 72), listOf(60, 60, 40, 76), listOf(46, 55, 22, 81), listOf(44, 55, 62, 68), listOf(56, 85, 72, 77), listOf(50, 60, 40, 73)),
        p("Polvo", listOf(52, 45, 34, 77), listOf(52, 55, 40, 77), listOf(46, 40, 45, 74), listOf(48, 50, 30, 90), listOf(34, 55, 34, 72), listOf(32, 50, 70, 61), listOf(50, 45, 48, 75), listOf(44, 30, 28, 73)),
        k("Rock", "pulso_rock"),
        k("Metal", "pulso_metal"),
        k("Cumbia", "pulso_cumbia"),
        k("Bachata", "pulso_bachata"),
        k("Merengue", "pulso_merengue"),
        k("Bossa", "pulso_bossa"),
        k("Samba", "pulso_samba")
    )
    private val prisma = listOf(
        s("Rocío"),
        s("Cristal", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 1f, Pr.DESAFINAR to .2f, Pr.CORTE to .55f, Pr.RESO to .3f, Pr.ENV to .55f, Pr.ATAQUE to 0f, Pr.CAIDA to .4f, Pr.SOSTEN to .05f, Pr.SOLTAR to .45f, Pr.VOLUMEN to .94f),
        s("Tecla", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 0f, Pr.MEZCLA to .3f, Pr.DESAFINAR to .15f, Pr.CORTE to .46f, Pr.RESO to .1f, Pr.ENV to .5f, Pr.ATAQUE to 0f, Pr.CAIDA to .58f, Pr.SOSTEN to .22f, Pr.SOLTAR to .3f, Pr.VOLUMEN to .79f),
        s("Tubos", Pr.ONDA1 to 1f, Pr.ONDA2 to 2 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .12f, Pr.CORTE to .75f, Pr.RESO to .05f, Pr.ENV to 0f, Pr.ATAQUE to .06f, Pr.SOSTEN to 1f, Pr.SOLTAR to .15f, Pr.VOLUMEN to .62f),
        s("Púa", Pr.ONDA1 to 0f, Pr.ONDA2 to 1 / 3f, Pr.MEZCLA to .35f, Pr.DESAFINAR to .22f, Pr.CORTE to .42f, Pr.RESO to .22f, Pr.ENV to .62f, Pr.ATAQUE to 0f, Pr.CAIDA to .36f, Pr.SOSTEN to .1f, Pr.SOLTAR to .28f, Pr.VOLUMEN to .94f),
        s("Cuerdas", Pr.ONDA1 to 0f, Pr.ONDA2 to 0f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .55f, Pr.CORTE to .56f, Pr.RESO to .08f, Pr.ENV to .12f, Pr.ATAQUE to .32f, Pr.SOSTEN to .9f, Pr.SOLTAR to .5f, Pr.VOLUMEN to .77f),
        s("Nube", Pr.ONDA1 to 2 / 3f, Pr.ONDA2 to 0f, Pr.MEZCLA to .4f, Pr.DESAFINAR to .6f, Pr.CORTE to .4f, Pr.RESO to .15f, Pr.ENV to .15f, Pr.ATAQUE to .5f, Pr.SOSTEN to .9f, Pr.SOLTAR to .7f, Pr.RITMO to .12f, Pr.FONDO to .22f, Pr.VOLUMEN to .73f),
        s("Bronce", Pr.ONDA1 to 0f, Pr.ONDA2 to 0f, Pr.DESAFINAR to .3f, Pr.CORTE to .4f, Pr.RESO to .15f, Pr.ENV to .55f, Pr.ATAQUE to .16f, Pr.CAIDA to .55f, Pr.SOSTEN to .7f, Pr.SOLTAR to .22f, Pr.VOLUMEN to .77f),
        s("Caña", Pr.ONDA1 to 1 / 3f, Pr.ONDA2 to 2 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .08f, Pr.CORTE to .5f, Pr.RESO to .2f, Pr.ENV to .2f, Pr.ATAQUE to .12f, Pr.SOSTEN to .85f, Pr.SOLTAR to .18f, Pr.VOLUMEN to .64f),
        s("Punta", Pr.ONDA1 to 0f, Pr.ONDA2 to 1 / 3f, Pr.MEZCLA to .5f, Pr.DESAFINAR to .4f, Pr.CORTE to .66f, Pr.RESO to .4f, Pr.ENV to .3f, Pr.ATAQUE to .02f, Pr.SOSTEN to .8f, Pr.SOLTAR to .25f, Pr.VOLUMEN to .70f)
    )
    /** Dieciséis armónicos y después ataque, soltar, vaivén, anchura, brillo y aire, de 0 a 100. */
    private fun v(n: String, armonicos: List<Int>, vararg r: Int) = Preset(Tipo.VELO, n, armonicos.mapIndexed { i, x -> i to x / 100f }.toMap() + r.mapIndexed { i, x -> Ve.ATAQUE + i to x / 100f })
    private val velo = listOf(
        Preset(Tipo.VELO, "Austral", emptyMap()),
        v("Glaciar", listOf(90, 10, 60, 5, 45, 4, 34, 3, 26, 2, 20, 2, 15, 1, 11, 1), 55, 75, 45, 80, 62, 25, 77),
        v("Lenga", listOf(95, 70, 25, 40, 10, 12, 5, 14, 3, 4, 2, 3, 1, 1, 1, 1), 22, 45, 20, 45, 38, 6, 71),
        v("Órgano viejo", listOf(85, 80, 60, 70, 8, 45, 5, 55, 4, 6, 3, 30, 2, 2, 2, 36), 4, 18, 55, 35, 60, 4, 81),
        v("Niebla", listOf(70, 30, 12, 8, 4, 3, 2, 1, 1, 1, 0, 0, 0, 0, 0, 0), 62, 85, 60, 90, 30, 62, 78),
        v("Vitral", listOf(80, 35, 50, 30, 42, 26, 36, 22, 30, 18, 25, 15, 21, 12, 17, 10), 30, 60, 30, 70, 72, 10, 87),
        v("Quena", listOf(95, 18, 34, 8, 12, 4, 5, 2, 2, 1, 1, 0, 0, 0, 0, 0), 14, 22, 50, 15, 48, 55, 66)
    )
    /** Conexión (0 a 7); relación (0 a 15), nivel, caída y sostén de cada operador; y retorno, ataque, soltar, vaivén, anchura y volumen. */
    private fun c(n: String, conexion: Int, o: List<List<Int>>, vararg r: Int) = Preset(Tipo.COBRE, n, o.flatMapIndexed { k, l -> l.mapIndexed { j, v -> k * 4 + j to if (j == 0) v / 15f else v / 100f } }.toMap() + (Co.CONEXION to conexion / 7f) + r.mapIndexed { i, x -> Co.RETORNO + i to x / 100f })
    private val cobre = listOf(
        c("Vereda", 3, listOf(listOf(2, 82, 66, 10), listOf(15, 25, 28, 0), listOf(2, 74, 70, 14), listOf(2, 38, 52, 10)), 8, 0, 36, 6, 55, 73),
        c("Campanario", 3, listOf(listOf(2, 76, 84, 0), listOf(7, 40, 80, 0), listOf(5, 60, 74, 0), listOf(14, 34, 72, 0)), 0, 0, 80, 0, 70, 82),
        c("Latón", 1, listOf(listOf(2, 85, 55, 88), listOf(2, 44, 50, 68), listOf(2, 22, 45, 50), listOf(4, 26, 40, 40)), 30, 22, 24, 12, 20, 74),
        c("Durmiente", 0, listOf(listOf(2, 90, 52, 35), listOf(2, 46, 38, 22), listOf(1, 30, 45, 30), listOf(2, 26, 25, 0)), 20, 0, 16, 0, 10, 96),
        c("Alerce", 3, listOf(listOf(2, 92, 40, 0), listOf(8, 30, 14, 0), listOf(8, 34, 22, 0), listOf(14, 26, 10, 0)), 0, 0, 34, 0, 45, 88),
        c("Escarcha", 7, listOf(listOf(2, 82, 74, 20), listOf(6, 57, 66, 0), listOf(11, 48, 58, 0), listOf(15, 38, 48, 0)), 30, 1, 70, 14, 85, 95),
        c("Órbita", 5, listOf(listOf(2, 66, 90, 90), listOf(2, 60, 90, 85), listOf(4, 30, 88, 60), listOf(3, 26, 90, 55)), 25, 55, 72, 25, 90, 90),
        c("Clavija", 2, listOf(listOf(2, 86, 50, 12), listOf(8, 34, 32, 8), listOf(6, 36, 36, 10), listOf(2, 40, 40, 10)), 35, 0, 14, 0, 25, 72),
        c("Taladro", 4, listOf(listOf(2, 74, 80, 80), listOf(1, 70, 80, 80), listOf(4, 50, 80, 70), listOf(3, 52, 85, 75)), 80, 3, 20, 0, 60, 88),
        c("Quilla", 6, listOf(listOf(2, 78, 80, 78), listOf(6, 34, 70, 50), listOf(9, 30, 40, 15), listOf(2, 30, 40, 20)), 10, 10, 26, 30, 35, 98)
    )
    /** Las nueve barras de 0 a 8; y percusión, caída, clic, vibrato, velocidad, fondo, saturación y volumen. */
    private fun g(n: String, barras: String, vararg r: Int) = Preset(Tipo.GIRO, n, barras.mapIndexed { i, x -> i to (x - '0') / 8f }.toMap() + r.mapIndexed { i, x -> Gi.PERCUSION + i to x / 100f })
    private val giro = listOf(
        g("Domingo", "768400003", 45, 35, 35, 10, 15, 65, 35, 68),
        g("Subterráneo", "888000000", 70, 25, 45, 30, 0, 55, 30, 79),
        g("Coro alto", "888888888", 0, 30, 25, 20, 100, 80, 45, 56),
        g("Capilla", "008050300", 0, 30, 8, 18, 0, 30, 5, 77),
        g("Kermés", "080640400", 20, 20, 30, 65, 85, 90, 20, 72),
        g("Válvula", "886000004", 30, 30, 50, 0, 90, 75, 88, 84),
        g("Silbato", "000800008", 60, 45, 60, 0, 10, 60, 10, 61),
        g("Sombra", "604000000", 0, 30, 5, 12, 8, 75, 20, 100)
    )
    private fun f(n: String, vararg v: Int) = Preset(Tipo.FIBRA, n, v.mapIndexed { i, x -> i to x / 100f }.toMap())
    private val fibra = listOf(
        f("Nailon", 55, 60, 70, 72, 10, 40, 0, 20, 25, 0, 50, 80),
        f("Acero", 88, 30, 80, 90, 16, 28, 0, 22, 30, 0, 60, 72),
        f("Arpa", 48, 85, 84, 80, 4, 22, 0, 12, 82, 0, 75, 72),
        f("Clavecín", 96, 14, 72, 94, 12, 45, 0, 34, 12, 0, 45, 77),
        f("Bordón", 40, 75, 78, 62, 14, 35, 0, 8, 18, 0, 15, 81),
        f("Charango", 82, 25, 46, 86, 8, 55, 0, 55, 22, 0, 60, 90),
        f("Violín", 50, 40, 62, 84, 6, 58, 74, 16, 26, 42, 40, 52),
        f("Conjunto", 45, 60, 66, 76, 6, 45, 66, 70, 42, 34, 95, 66),
        f("Apagada", 60, 40, 24, 48, 10, 50, 0, 14, 8, 0, 35, 100),
        f("Hojalata", 90, 20, 74, 88, 78, 30, 0, 30, 45, 0, 70, 72)
    )
    private fun m(n: String, vararg v: Int) = Preset(Tipo.MAREA, n, v.mapIndexed { i, x -> i to x / 100f }.toMap())
    private val marea = listOf(
        m("Amanecer", 45, 70, 75, 25, 0, 62, 15, 25, 3, 50, 75, 35, 30, 0, 0, 71),
        m("Estadio", 58, 85, 95, 30, 4, 78, 10, 12, 1, 60, 85, 42, 30, 0, 0, 66),
        m("Pluma", 42, 65, 85, 20, 0, 34, 22, 60, 0, 32, 8, 34, 30, 0, 0, 100),
        m("Muralla", 70, 95, 100, 45, 8, 70, 8, 15, 38, 60, 90, 62, 20, 12, 0, 65),
        m("Faro", 30, 45, 35, 40, 0, 66, 30, 22, 2, 45, 80, 24, 55, 0, 42, 72),
        m("Bajamar", 34, 55, 20, 75, 0, 28, 18, 45, 0, 42, 45, 18, 30, 0, 12, 96),
        m("Bruma", 62, 80, 95, 10, 20, 40, 12, 10, 58, 70, 90, 76, 14, 34, 0, 69),
        m("Marejada", 55, 80, 90, 20, 5, 48, 45, 10, 10, 60, 90, 40, 42, 62, 0, 67)
    )
    private fun x(n: String, una: String, otra: String, vararg v: Int) = Preset(Tipo.PIXEL, n, v.mapIndexed { i, y -> i to y / 100f }.toMap(), una to otra)
    private val pixel = listOf(
        x("Consola", "t&128?255:0", "t", 50, 25, 50, 0, 100, 100, 50, 30, 0, 60, 0, 40, 70, 15, 67),
        x("Moneda", "t&a?255:0", "t*2&128?255:0", 26, 25, 50, 20, 100, 100, 62, 14, 14, 75, 0, 45, 12, 30, 71),
        x("Caverna", "t&t>>3|t>>8", "sin(t)", 50, 25, 50, 45, 62, 60, 50, 30, 0, 60, 4, 55, 60, 35, 100),
        x("Marciano", "(t^t>>4)&255-b", "t<a?255:0", 38, 50, 50, 35, 80, 78, 30, 45, 0, 60, 0, 60, 90, 22, 100),
        x("Laberinto", "t&128?255:0", "t<a?255:0", 25, 25, 50, 50, 100, 90, 50, 30, 57, 65, 0, 46, 55, 18, 81),
        x("Telegrama", "(t>>13&1?t*2:t)&128?255:0", "t", 50, 25, 50, 12, 70, 72, 50, 30, 29, 85, 0, 30, 30, 12, 79),
        x("Volcán", "rnd(t>>(c>>5))", "t", 50, 25, 45, 15, 80, 85, 20, 60, 0, 60, 0, 52, 0, 40, 94),
        x("Triángulo", "t&128?~t*2:t*2", "t", 50, 25, 50, 0, 55, 100, 50, 30, 0, 60, 0, 48, 80, 12, 87)
    )
    /** Un instrumento de composeResources/files/instrumentos. */
    private fun i(n: String, archivo: String, vararg v: Pair<Int, Float>) = Preset(Tipo.CINTA, n, v.toMap(), grabaciones = Grabaciones(archivo))
    private val cinta = listOf(
        i("Piano", "piano", Ci.SOLTAR to .34f, Ci.TOQUE to .8f, Ci.ANCHURA to .5f, Ci.VOLUMEN to .75f),
        i("Piano eléctrico", "electrico", Ci.SOLTAR to .3f, Ci.TOQUE to .75f, Ci.CORTE to .72f, Ci.ENV to .4f, Ci.VOLUMEN to .75f),
        i("Clavecín", "clavecin", Ci.SOLTAR to .22f, Ci.TOQUE to .25f, Ci.VOLUMEN to .75f),
        i("Órgano de tubos", "organo", Ci.ATAQUE to .1f, Ci.SOLTAR to .42f, Ci.TOQUE to .1f, Ci.VOLUMEN to .75f),
        i("Guitarra", "guitarra", Ci.SOLTAR to .3f, Ci.TOQUE to .75f, Ci.CORTE to .76f, Ci.ENV to .35f, Ci.VOLUMEN to .75f),
        i("Guitarra limpia", "limpia", Ci.SOLTAR to .26f, Ci.TOQUE to .7f, Ci.VOLUMEN to .75f),
        i("Bajo", "bajo", Ci.SOLTAR to .2f, Ci.TOQUE to .65f, Ci.VOLUMEN to .75f),
        i("Contrabajo", "contrabajo", Ci.SOLTAR to .26f, Ci.TOQUE to .7f, Ci.VOLUMEN to .75f),
        i("Arpa", "arpa", Ci.SOLTAR to .7f, Ci.TOQUE to .75f, Ci.CORTE to .78f, Ci.ENV to .35f, Ci.VOLUMEN to .75f),
        i("Cuerdas", "cuerdas", Ci.ATAQUE to .22f, Ci.SOLTAR to .46f, Ci.TOQUE to .6f, Ci.CORTE to .74f, Ci.ENV to .35f, Ci.VOLUMEN to .75f),
        i("Violín", "violin", Ci.ATAQUE to .1f, Ci.SOLTAR to .32f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Violonchelos", "chelos", Ci.ATAQUE to .16f, Ci.SOLTAR to .4f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Pizzicato", "pizzicato", Ci.SOLTAR to .5f, Ci.TOQUE to .75f, Ci.VOLUMEN to .75f),
        i("Trémolo", "tremolo", Ci.ATAQUE to .16f, Ci.SOLTAR to .4f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Flauta", "flauta", Ci.ATAQUE to .06f, Ci.SOLTAR to .24f, Ci.TOQUE to .55f, Ci.VOLUMEN to .75f),
        i("Flauta dulce", "dulce", Ci.ATAQUE to .06f, Ci.SOLTAR to .22f, Ci.TOQUE to .5f, Ci.VOLUMEN to .75f),
        i("Ocarina", "ocarina", Ci.ATAQUE to .06f, Ci.SOLTAR to .24f, Ci.TOQUE to .5f, Ci.VOLUMEN to .75f),
        i("Clarinete", "clarinete", Ci.ATAQUE to .06f, Ci.SOLTAR to .22f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Oboe", "oboe", Ci.ATAQUE to .05f, Ci.SOLTAR to .22f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Fagot", "fagot", Ci.ATAQUE to .05f, Ci.SOLTAR to .22f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Saxofón", "saxo", Ci.ATAQUE to .04f, Ci.SOLTAR to .24f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Armónica", "armonica", Ci.ATAQUE to .05f, Ci.SOLTAR to .22f, Ci.TOQUE to .5f, Ci.VOLUMEN to .75f),
        i("Trompeta", "trompeta", Ci.ATAQUE to .04f, Ci.SOLTAR to .22f, Ci.TOQUE to .65f, Ci.VOLUMEN to .75f),
        i("Trombón", "trombon", Ci.ATAQUE to .05f, Ci.SOLTAR to .24f, Ci.TOQUE to .65f, Ci.VOLUMEN to .75f),
        i("Corno", "corno", Ci.ATAQUE to .08f, Ci.SOLTAR to .3f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Tuba", "tuba", Ci.ATAQUE to .05f, Ci.SOLTAR to .24f, Ci.TOQUE to .6f, Ci.VOLUMEN to .75f),
        i("Bronces", "bronces", Ci.ATAQUE to .05f, Ci.SOLTAR to .28f, Ci.TOQUE to .65f, Ci.CORTE to .76f, Ci.ENV to .4f, Ci.VOLUMEN to .75f),
        i("Marimba", "marimba", Ci.SOLTAR to .62f, Ci.TOQUE to .8f, Ci.VOLUMEN to .75f),
        i("Vibráfono", "vibrafono", Ci.SOLTAR to .6f, Ci.TOQUE to .8f, Ci.RITMO to .55f, Ci.FONDO to .22f, Ci.DESTINO to 1f, Ci.VOLUMEN to .75f),
        i("Glockenspiel", "glock", Ci.SOLTAR to .75f, Ci.TOQUE to .8f, Ci.VOLUMEN to .75f),
        i("Xilófono", "xilofono", Ci.SOLTAR to .6f, Ci.TOQUE to .8f, Ci.VOLUMEN to .75f),
        i("Campanas", "campanas", Ci.SOLTAR to .8f, Ci.TOQUE to .75f, Ci.VOLUMEN to .75f),
        i("Kalimba", "kalimba", Ci.SOLTAR to .6f, Ci.TOQUE to .75f, Ci.VOLUMEN to .75f),
        i("Copas", "copas", Ci.ATAQUE to .35f, Ci.SOLTAR to .6f, Ci.TOQUE to .5f, Ci.VOLUMEN to .75f),
        i("Timbales", "timbales", Ci.SOLTAR to .7f, Ci.TOQUE to .8f, Ci.VOLUMEN to .75f),
        i("Batería", "bateria", Ci.MODO to .5f, Ci.TOQUE to .85f, Ci.VOLUMEN to .75f)
    )
    private fun canta(n: String, vararg v: Pair<Int, Float>) = Preset(Tipo.VERBO, n, mapOf(Vb.RAPIDEZ to .45f, *v))
    private val verbo = listOf(
        canta("Mujer", Vb.BOCA to .6f, Vb.TIMBRE to .4f, Vb.HUMANO to .85f, Vb.AIRE to .2f, Vb.FONDO to .42f),
        canta("Hombre", Vb.BOCA to .46f, Vb.TIMBRE to .4f, Vb.HUMANO to .85f, Vb.AIRE to .13f, Vb.FONDO to .4f),
        canta("Niño", Vb.BOCA to .72f, Vb.TIMBRE to .42f, Vb.HUMANO to 1f, Vb.AIRE to .18f, Vb.FONDO to .2f),
        canta("Robot", Vb.BOCA to .5f, Vb.TIMBRE to .62f, Vb.HUMANO to 0f, Vb.AIRE to .03f, Vb.FONDO to 0f, Vb.DESLIZAR to 0f),
        canta("Coral", Vb.BOCA to .53f, Vb.TIMBRE to .42f, Vb.HUMANO to .8f, Vb.AIRE to .18f, Vb.CORO to .7f, Vb.ANCHURA to 1f, Vb.FONDO to .35f, Vb.ATAQUE to .12f, Vb.SOLTAR to .35f),
        canta("Gigante", Vb.BOCA to .3f, Vb.TIMBRE to .45f, Vb.HUMANO to .7f, Vb.AIRE to .1f, Vb.SUB to .3f, Vb.FONDO to .25f),
        canta("Susurro", Vb.BOCA to .52f, Vb.HUMANO to 1f, Vb.AIRE to 1f),
        canta("Vocoder", Vb.TIMBRE to .55f, Vb.HUMANO to 0f, Vb.AIRE to .04f, Vb.FONDO to 0f, Vb.CORO to .35f, Vb.ANCHURA to .8f, Vb.MODO to 1f)
    )
    /** Desde qué do conviene mostrar el teclado para cada instrumento de Cinta. */
    fun octava(g: Grabaciones?) = when (g?.instrumento) { "bateria", "bajo", "contrabajo", "tuba", "timbales" -> 36; "chelos", "fagot", "trombon" -> 48; "glock", "xilofono" -> 72; else -> 60 }
    fun de(t: Tipo) = when (t) { Tipo.TRAMA -> Montajes.todos; Tipo.ACIDA -> acida; Tipo.PULSO -> pulso; Tipo.PRISMA -> prisma; Tipo.VELO -> velo; Tipo.COBRE -> cobre; Tipo.GIRO -> giro; Tipo.FIBRA -> fibra; Tipo.MAREA -> marea; Tipo.PIXEL -> pixel; Tipo.CINTA -> cinta; Tipo.VERBO -> verbo }
    fun preset(t: Tipo, nombre: String) = de(t).first { it.nombre == nombre }
}
