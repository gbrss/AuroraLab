package cl.kadmiel.auroralab

/**
 * Ritmos listos para Pulso: base, variación y remate de cada estilo, escritos para AuroraLab.
 *
 * Cada parte es una lista de golpes: el número del golpe, qué tan fina es su rejilla y una letra por casilla.
 * Con ':' cada casilla es una semicorchea, con ';' una fusa y con '~' un tercio de negra. X es fuerte, x normal, o suave.
 * Lo que dura menos que la parte se repite.
 */
class Estilo(val nombre: String, val tempo: Int, val bateria: String, val partes: List<String>, val pulsos: Int = 4) {
    /** La parte [k] en un compás de [en] negras. */
    fun patron(k: Int, en: Int, id: () -> Int): Patron {
        val golpes = partes[k].split(' ').map { t -> val paso = when (t[1]) { ';' -> .5f; '~' -> 4 / 3f; else -> 1f }; Triple(t[0] - '0', paso, t.substring(2)) }
        val barra = pulsos * 4; val largo = golpes.maxOf { (_, p, s) -> s.length * p }.let { kotlin.math.round(it).toInt() }
        val compases = largo / barra
        val notas = golpes.flatMap { (g, paso, s) ->
            (0 until kotlin.math.round(largo / paso).toInt()).mapNotNull { i -> FUERZAS[s[i % s.length]]?.let { f -> Nota(0, i * paso, NOTAS_PULSO[g], minOf(1f, paso), f) } }
        }
        if (en == pulsos) return Patron(compases, notas.sortedBy { it.inicio }.map { it.copy(id = id()) }, porCompas = en * 4)
        // En otro compás se repiten sus negras desde el principio. Si sobra una sola, no vuelve a caer el golpe fuerte.
        val r = (0 until compases).flatMap { c -> (0 until en).flatMap { n ->
            val de = if (n % pulsos == 0 && n > 0 && n == en - 1) 1 else n % pulsos
            val a = (c * pulsos + de) * 4f; val b = (c * en + n) * 4f
            notas.filter { it.inicio >= a - .01f && it.inicio < a + 3.99f }.map { it.copy(id = id(), inicio = it.inicio - a + b) }
        } }
        return Patron(compases, r.sortedBy { it.inicio }, porCompas = en * 4)
    }

    companion object {
        private val FUERZAS = mapOf('X' to 1f, 'x' to .78f, 'o' to .5f)
        val PARTES = listOf("Base", "Variación", "Remate")
        val lista = listOf(
            // Rock: 0 bombo, 1 caja, 2 crash, 3 tom agudo, 4 plato, 5 abierto, 6 tom grave, 7 ride
            Estilo("Rock", 118, "Rock", listOf(
                "0:X.......X.X..... 1:....X.......X... 4:X.o.x.o.X.o.x.o.",
                "0:X..x....X.Xx.... 1:....X..o....X..o 7:X.x.X.x.X.x.X.x.",
                "0:X.......X...X... 1:....X...xxX..... 4:X.o.x.o......... 3:...........Xx... 6:.............XXX")),
            Estilo("Metal", 168, "Metal", listOf(
                "0:XxxxX.xxXxxxX.xx 1:....X.......X... 7:X...X...X...X...",
                "0:X.xxX.xxX.xxX.xx 1:........X....... 4:X.x.X.x.X.x.X.x. 5:..............x.",
                "0:XxxxXxxxXxxxXxxx 1:X.X.X.xx........ 3:........XxXx.... 6:............XXXX")),
            Estilo("Pop", 112, "Ochentas", listOf(
                "0:X.....x.X....... 1:....X.......X... 4:x.o.x.o.x.o.x.o.",
                "0:X.....x.X.x..... 1:....X.......X... 2:....x.......x... 4:x.o.x.o.x.o.x... 5:..............x.",
                "0:X...X...X...X... 1:....X...X.x.XxXx 4:x.o.x.o......... 6:..........xx....")),
            Estilo("Funk", 104, "Acústica", listOf(
                "0:X.x.......x..x.. 1:....X..o.o..X..o 4:x.o.x.o.x.o.x.o.",
                "0:X..x..x...x..x.. 1:....X..o.oo.X.o. 4:xoxoxoxoxoxoxo.. 5:..............x.",
                "0:X.x....x..x..... 1:....X.o.X.oxXoxX 4:x.o.x.o......... 6:.........x....x.")),
            Estilo("R&B", 74, "Terciopelo", listOf(
                "0:X......x..x..... 2:....X.......X... 4:x.o.x.oox.o.x.oo 3:.......o......o.",
                "0:X..x...x..x..x.. 2:....X.......X... 1:.........o.....o 4;x...o...x...o.oox...o...xooox...",
                "0:X......x..x..... 2:....X.......X... 1:........o.xo..xx 4:x.o.x.oo........ 6:.............x.x")),
            Estilo("Hip hop", 90, "Cartón", listOf(
                "0:X.....x.x.X..... 1:....X.......X... 4:x.o.x.o.x.o.x.o.",
                "0:X..x......Xx.... 1:....X..o....X... 4:x.o.x.o.x.o.x... 5:..............x.",
                "0:X.....x.x....... 1:....X.....x.X.xX 4:x.o.x.o.x....... 7:........x.x.....")),
            Estilo("Trap", 140, "Trampa", listOf(
                "0:X.....x.......x. 1:........X....... 4:x.x.x.x.x.x.x.x.",
                "0:X..x......x..x.. 1:........X....... 4;x...x...x.x.x.x.x...x...xxxxxxxx 5:......x.........",
                "0:X.....x...x..... 1;................X.......x.x.xxxX 4;x...x...xxxxx...x...x........... 6:.........x..x...")),
            // Reggaetón: 0 bombo, 1 caja, 2 caja aguda, 3 tic, 4 plato, 5 abierto, 6 timbal, 7 bombo largo
            Estilo("Reggaetón", 94, "Perreo", listOf(
                "0:X...X...X...X... 1:...X..X....X..X. 3:..x.............",
                "0:X...X...X...X... 1:...X..X......... 2:...........X..X. 3:..x.......x..... 4:o.o.o.o.o.o.o.o.",
                "0:X...X...X....... 1:...X..X.....X.XX 2:...........X..X. 3:..x............. 6:.........X.X....")),
            Estilo("House", 124, "Bodega", listOf(
                "0:X...X...X...X... 2:....X.......X... 5:..x...x...x...x. 4:x..ox..ox..ox..o",
                "0:X...X...X...X..x 2:....X.......X... 5:..x...x...x...x. 4:xoooxoooxoooxooo 3:...x..x....x..x.",
                "0:X...X...X....... 2:....X...X.x.XxXX 5:..x...x......... 6:.........x..x...")),
            Estilo("Techno", 132, "Fábrica", listOf(
                "0:X...X...X...X... 5:..x...x...x...x. 3:...o......o..... 4:oooooooooooooooo",
                "0:X...X...X...X... 2:....x.......x... 5:..x...x...x...x. 7:...x..x..x..x... 4:oooooooooooooooo",
                "0:X...X...X.X.XXXX 1:........x.x.xxxx 5:..x...x......... 6:...x..x..x......")),
            // Cumbia: 0 bombo, 1 timbal, 2 conga tapada, 3 bongó, 4 güiro corto, 5 güiro largo, 6 conga, 7 cencerro
            Estilo("Cumbia", 94, "Cumbia", listOf(
                "0:X.......X....... 2:....x.......x... 5:X...X...X...X... 4:..xx..xx..xx..xx 6:......x.......xx",
                "0:X.....x.X.....x. 2:....x.......x... 5:X...X...X...X... 4:..xx..xx..xx..xx 6:......xx......xx 7:X...x...X...x...",
                "0:X.......X...X... 5:X...X........... 4:..xx..xx........ 1:........X.xxX.X. 3:..........x..x.X 7:X...x...........")),
            // Latina: 0 tumba, 1 timbal, 2 bongó, 3 clave, 4 maraca, 5 güiro, 6 conga, 7 cencerro
            Estilo("Salsa", 98, "Latina", listOf(
                "3:X..X..X...X.X... 2:x.o.x.oox.o.x.oo 6:......xx......xx 0:..........xx.... 4:x.o.x.o.x.o.x.o.",
                "3:X..X..X...X.X... 7:X...x.x.X...x.x. 6:....X.xx....X.xx 0:..........xx.... 1:..x..x....x..x.. 5:X...X...X...X...",
                "3:X..X..X......... 7:X...x........... 6:......xx........ 1:........X.xxX.XX 2:.........x...x..")),
            // Bachata: 0 bombo, 1 bongó grave, 2 bongó agudo, 3 aro, 4 güiro corto, 5 güiro largo, 6 timbal, 7 cencerro
            Estilo("Bachata", 126, "Bachata", listOf(
                "0:X.......X....... 2:X.o.x.o.X.o..... 1:............X.x. 4:x.oox.oox.oox.oo",
                "0:X.......X...x... 7:X...x...X...x... 2:x...o.x.x...o... 1:............X.x. 4:x.oox.oox.oox.oo",
                "0:X.......X....... 2:X.xxX.xx........ 1:........X.xxX.XX 6:............x.x. 4:x.oox.oo........")),
            // Merengue: 0 tambora, 1 palo, 2 conga tapada, 3 timbal, 4 güira, 5 güira larga, 6 conga, 7 cencerro
            Estilo("Merengue", 140, "Merengue", listOf(
                "0:X...X...X...X... 1:..x...x...x.xxxx 4:X.oox.ooX.oox.oo 6:......xx......xx",
                "0:X...X.x.X...X.xx 1:..x...x...x...x. 4:X.oox.ooX.oox.oo 6:..x...xx..x...xx 7:X...x...X...x...",
                "0:X...X...X....... 1:..x...x.X.X.XXXX 4:X.oox.oo........ 3:.........x.x....")),
            // Bossa: 0 bombo, 1 caja, 2 triángulo, 3 aro, 4 plato, 5 cabasa, 6 conga, 7 pandereta
            Estilo("Bossa nova", 132, "Bossa", listOf(
                "0:X.....x.X.....x. 3:X.....X.....X.......X.....X..... 4:x.o.x.o.x.o.x.o.",
                "0:X.....x.X.....x. 3:X.....X.....X.......X.....X..... 5:x.oox.oox.oox.oo 6:....x.......x.x. 2:x...............",
                "0:X.....x.X....... 3:X.....X......... 4:x.o.x.o......... 1:........o.o.xxX. 6:..........x....x")),
            // Samba: 0 surdo, 1 caja, 2 cuica, 3 agogó grave, 4 pandereta, 5 caja china, 6 tom, 7 agogó agudo
            Estilo("Samba", 104, "Samba", listOf(
                "0:o.......X....... 1:xooxxooxxooxxoox 4:x.oox.oox.oox.oo 7:x.x....x.x...... 3:....x.x.....x...",
                "0:o.....x.X.....xx 1:xooxxooxxooxxoox 4:x.oox.oox.oox.oo 7:x.x....x.x...... 3:....x.x.....x... 2:x..x....x..x....",
                "0:o.......X...X... 1:xoox....X.xxX.XX 4:x.oo............ 5:....x.x......... 6:.........x..x...")),
            Estilo("Balada", 72, "Acústica", listOf(
                "0:X.......X.x..... 3:....X.......X... 4:x.o.x.o.x.o.x.o.",
                "0:X......xX.x..... 1:....X.......X... 4:x.o.x.o.x.o.x... 5:..............o.",
                "0:X.......X....... 1:....X.......xxxX 4:x.o.x.o......... 6:........x.xx....")),
            Estilo("Vals", 104, "Acústica", listOf(
                "0:X........... 3:....x...x... 4:x...o...o...",
                "0:X.........x. 1:....o...x... 4:x.o.o.o.o.o.",
                "0:X........... 1:....x...xxX. 4:x........... 6:......x....."), 3)
        )
    }
}
