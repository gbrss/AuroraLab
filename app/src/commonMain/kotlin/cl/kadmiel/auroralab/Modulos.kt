package cl.kadmiel.auroralab

import kotlin.math.roundToInt

const val LUGARES = 12
const val POR_LUGAR = 6
/** Como origen de un cable, el teclado. Como destino, la salida. */
const val BORDE = LUGARES
object Tm { const val SOLTAR = 72; const val VOCES = 73; const val DESLIZAR = 74; const val VOLUMEN = 75 }

/** Una perilla de un módulo. Con [lectura] avanza por pasos; con [centrada], al medio no hace nada. */
class PerillaDe(val nombre: String, val inicial: Float, val lectura: List<String>? = null, val centrada: Boolean = false)
enum class Grupo(val nombre: String) { FUENTES("Fuentes"), FORMA("Forma"), CONTROL("Control"), RITMO("Ritmo"), MEZCLA("Mezcla"), ESPACIO("Espacio") }
/** El número y el orden de entradas, salidas y perillas son los del motor. La clave es la que se guarda. */
class Modulo(val clave: String, val nombre: String, val bajada: String, val grupo: Grupo, val dibujo: String, val entradas: List<String>, val salidas: List<String>, vararg val perillas: PerillaDe)

private infix fun String.a(v: Float) = PerillaDe(this, v)
private infix fun String.medio(v: Float) = PerillaDe(this, v, centrada = true)
private fun l(t: String) = t.split(' ').filter { it.isNotEmpty() }.map { it.replace('_', ' ') }
private fun firmados(n: Int) = (-n..n).map { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
private val COMPAS = listOf("Libre", "1/32", "1/16", "1/8T", "1/8", "1/4T", "1/8.", "1/4", "1/2", "1", "2", "4")
private val OCTAVAS = PerillaDe("Octava", .5f, firmados(3)); private val SEMITONOS = PerillaDe("Semitono", .5f, firmados(12))

/** El lugar en la lista es el número en el motor: solo se agregan al final. */
val MODULOS: List<Modulo?> = listOf(null,
    Modulo("oscilador", "Oscilador", "Cuatro ondas a la vez", Grupo.FUENTES, "M2 12c3-9 6-9 10 0s7 9 10 0", l("Nota FM Ancho"), l("Sierra Cuadrada Triángulo Seno"), OCTAVAS, SEMITONOS, "Fino" medio .5f, "Ancho" a 0f, "FM" a .3f, "Mueve ancho" a .5f),
    Modulo("enjambre", "Enjambre", "Cinco sierras abiertas", Grupo.FUENTES, "M2 9l6-4v8l6-4v8l6-4M2 17l6-3", l("Nota"), l("Izquierda Derecha"), OCTAVAS, SEMITONOS, "Apertura" a .45f, "Mezcla" a .75f),
    Modulo("operador", "Operador", "Un seno para hacer FM", Grupo.FUENTES, "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16M8 12c2-5 6 5 8 0", l("Nota FM"), l("Seno"), PerillaDe("Relación", 2 / 15f, RELACIONES.map { "×$it" }), "Fino" medio .5f, "FM" a .5f, "Retorno" a 0f),
    Modulo("ruido", "Ruido", "Blanco, rosa y chispas", Grupo.FUENTES, "M3 12h2l2-6 2 11 2-14 2 17 2-12 2 7 2-3h2", l(""), l("Blanco Rosa Chispas"), "Color" a 1f, "Chispas" a .3f),
    Modulo("cuerda", "Cuerda", "Se pulsa, o resuena con lo que entre", Grupo.FUENTES, "M3 12c4-6 6-6 9 0s5 6 9 0M3 5v14M21 5v14", l("Nota Entra Puerta"), l("Suena"), OCTAVAS, "Duración" a .65f, "Brillo" a .7f, "Golpe" a .8f),
    Modulo("filtro", "Filtro", "Graves, banda, agudos y muesca", Grupo.FORMA, "M3 7h9c4 0 4 11 9 11", l("Entra Mueve Mueve_2"), l("Graves Banda Agudos Muesca"), "Corte" a .5f, "Resonancia" a .3f, "Mueve" medio .75f, "Mueve 2" medio .5f, "Seguir" a .3f),
    Modulo("escalera", "Escalera", "Filtro grueso, que canta", Grupo.FORMA, "M3 5h5v5h5v5h5v5h3", l("Entra Mueve Mueve_2"), l("24_dB 12_dB"), "Corte" a .42f, "Resonancia" a .35f, "Mueve" medio .75f, "Mueve 2" medio .5f, "Seguir" a .4f, "Empuje" a .2f),
    Modulo("vocal", "Vocal", "Dice a, e, i, o, u", Grupo.FORMA, "M3 11c3-1 5-4 7-4 1 0 1 1 2 1s1-1 2-1c2 0 4 3 7 4-2 4-5 7-9 7s-7-3-9-7z", l("Entra Vocal"), l("Sale"), "Vocal" a 0f, "Fuerza" a .6f, "Mueve" a .5f),
    Modulo("envolvente", "Envolvente", "Sube, baja y se sostiene", Grupo.CONTROL, "M2 20L7 4l4 7h6l5 9", l("Puerta"), l("Sube Baja"), "Ataque" a .02f, "Caída" a .45f, "Sostén" a .6f, "Soltar" a .35f, "Fuerza" a .5f),
    Modulo("golpe", "Golpe", "Sube y baja una vez, o se repite", Grupo.CONTROL, "M3 20L6 4c2 10 6 15 15 16", l("Puerta"), l("Sube Baja"), "Espera" a 0f, "Ataque" a 0f, "Caída" a .4f, "Curva" a .5f, PerillaDe("Repetir", 0f, listOf("No", "Sí"))),
    Modulo("vaiven", "Vaivén", "Va y vuelve, libre o a tempo", Grupo.CONTROL, "M2 12c1.500-7 3-7 5 0s3.500 7 5 0 3-7 5 0 3.500 7 5 0", l("Reinicio Ritmo"), l("Vaivén Positivo"), "Ritmo" a .5f, PerillaDe("Forma", 0f, listOf("Seno", "Triángulo", "Sube", "Baja", "Cuadrada")), "Entrada" a 0f, PerillaDe("Compás", 0f, COMPAS)),
    Modulo("azar", "Azar", "Un valor nuevo cada vez", Grupo.CONTROL, "M4 4h16v16H4zM8.500 8.500v.01M15.500 15.500v.01M15.500 8.500v.01M8.500 15.500v.01M12 12v.01", l("Reloj Entra"), l("Escalón Suave"), "Ritmo" a .5f, "Suavidad" a .4f),
    Modulo("reloj", "Reloj", "Pulsos a tempo", Grupo.RITMO, "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3.500 2", l("Reinicio"), l("Golpe"), PerillaDe("Compás", .1f, COMPAS.drop(1)), "Largo" a .5f, "Suerte" a 1f),
    Modulo("secuencia", "Secuencia", "Seis pasos que se repiten", Grupo.RITMO, "M3 20v-6h3v6M8 20V8h3v12M13 20v-9h3v9M18 20V5h3v15", l("Reloj Reinicio"), l("Nota Valor"), *Array(6) { PerillaDe("Paso ${it + 1}", .5f, firmados(12)) }),
    Modulo("nivel", "Nivel", "Abre y cierra el sonido", Grupo.MEZCLA, "M4 20L20 4v16z", l("Entra Entra_2 Control"), l("Sale Sale_2"), "Nivel" a .75f),
    Modulo("mezcla", "Mezcla", "Junta cuatro cables", Grupo.MEZCLA, "M3 5h6l6 7h6M3 19h6l6-7M3 12h12", l("1 2 3 4"), l("Suma Inversa"), "1" a .75f, "2" a .75f, "3" a .75f, "4" a .75f, "Volumen" a .65f),
    Modulo("anillo", "Anillo", "Multiplica dos sonidos", Grupo.FORMA, "M9 6a6 6 0 1 0 0 12a6 6 0 1 0 0-12M15 6a6 6 0 1 0 0 12a6 6 0 1 0 0-12", l("Entra Por"), l("Sale"), "Mezcla" a 1f),
    Modulo("pliegue", "Pliegue", "Satura o dobla la onda", Grupo.FORMA, "M2 12l4-7 3 9 3-5 3 5 3-9 4 7", l("Entra Mueve"), l("Sale"), PerillaDe("Forma", 0f, listOf("Suave", "Dura", "Pliegue")), "Cantidad" a .4f, "Simetría" medio .5f, "Volumen" a .75f),
    Modulo("eco", "Eco", "Repite, libre o a tempo", Grupo.ESPACIO, "M4 4v16M10 7v10M15 9v6M20 11v2", l("Entra Tiempo"), l("Sale"), "Tiempo" a .5f, PerillaDe("Compás", 6 / 11f, COMPAS), "Repetición" a .4f, "Brillo" a .5f, "Mezcla" a .3f),
    Modulo("coro", "Coro", "Ensancha a los dos lados", Grupo.ESPACIO, "M2 9c4-7 7-7 10 0s6 7 10 0M2 16c4-7 7-7 10 0s6 7 10 0", l("Entra"), l("Izquierda Derecha"), "Ritmo" a .35f, "Fondo" a .4f, "Mezcla" a .7f),
    Modulo("lados", "Lados", "Lleva el sonido a un lado", Grupo.ESPACIO, "M3 12h18M7 8l-4 4 4 4M17 8l4 4-4 4", l("Entra Mueve"), l("Izquierda Derecha"), "Lado" medio .5f, "Mueve" medio .8f),
    Modulo("cruce", "Cruce", "Pasa de un cable a otro", Grupo.MEZCLA, "M3 5c9 0 9 14 18 14M3 19c9 0 9-14 18-14", l("A B Mueve"), l("Sale"), "Mezcla" a .5f, "Mueve" medio .75f),
    Modulo("control", "Control", "Escala, corre y suaviza un cable", Grupo.CONTROL, "M4 6h16M4 12h16M4 18h16M8 4v4M15 10v4M10 16v4", l("Entra"), l("Sale"), "Cantidad" medio .75f, "Suma" medio .5f, "Demora" a 0f),
    Modulo("escala", "Escala", "Lleva cualquier valor a una nota", Grupo.RITMO, "M3 20h4v-4h4v-4h4V8h4V4", l("Entra"), l("Nota"), PerillaDe("Escala", 3 / 6f, listOf("Cromática", "Mayor", "Menor", "Pentatónica", "Blues", "Tonos", "Octavas")), "Fondo" a .25f),
    Modulo("bits", "Bits", "Sonido digital roto", Grupo.FORMA, "M2 16v-4h4V8h5V4h4v5h5v6h2", l("Entra"), l("Sale"), "Bits" a .35f, "Muestreo" a .6f),
    Modulo("logica", "Comparar", "Elige entre dos cables", Grupo.CONTROL, "M5 5l12 7-12 7M19 5v14", l("A B"), l("A_gana Máximo Mínimo"), "Umbral" a .5f),
    Modulo("arpegio", "Arpegio", "Toca tus acordes nota por nota. No necesita cables", Grupo.RITMO, "M3 19h3v-3h4v-4h4V8h4V4h3M4 6l3-3 3 3M7 3v7", l(""), l("Golpe Avance"), PerillaDe("Compás", .1f, COMPAS.drop(1)), PerillaDe("Orden", 0f, listOf("Sube", "Baja", "Ida y vuelta", "Azar", "Como tocas", "Acorde")), PerillaDe("Octavas", 1 / 3f, listOf("1", "2", "3", "4")), "Largo" a .55f, "Acento" a .35f, "Suerte" a 1f))

val TECLADO = l("Nota Puerta Fuerza Azar"); val SALIDA = l("Izquierda Derecha")

/** Qué módulo hay en cada lugar, y de dónde viene cada entrada: lugar * 4 + salida, o -1. */
data class Montaje(val modulos: List<Int> = List(LUGARES) { 0 }, val cables: List<Int> = List((LUGARES + 1) * 4) { -1 }) {
    fun modulo(i: Int) = MODULOS.getOrNull(modulos.getOrElse(i) { 0 })
    fun entradas(i: Int) = if (i == BORDE) SALIDA else modulo(i)?.entradas.orEmpty()
    fun salidas(i: Int) = if (i == BORDE) TECLADO else modulo(i)?.salidas.orEmpty()
    fun de(lugar: Int, entrada: Int) = cables[lugar * 4 + entrada]
    fun unir(lugar: Int, entrada: Int, origen: Int) = copy(cables = cables.toMutableList().also { it[lugar * 4 + entrada] = origen })
    /** Al cambiar o quitar un módulo quedan los cables que todavía tienen dónde ir. */
    fun poner(i: Int, m: Int) = copy(modulos = modulos.toMutableList().also { it[i] = m }).revisado()
    fun revisado() = copy(cables = cables.mapIndexed { k, c -> if (c in 0 until (LUGARES + 1) * 4 && k % 4 < entradas(k / 4).size && c % 4 < salidas(c / 4).size) c else -1 })
    /** Los cambia de lugar sin que cambie el sonido. */
    fun permutar(a: Int, b: Int): Montaje {
        fun va(i: Int) = if (i == a) b else if (i == b) a else i
        return Montaje(List(LUGARES) { modulos[va(it)] }, List(cables.size) { k -> val c = cables[va(k / 4) * 4 + k % 4]; if (c < 0) -1 else va(c / 4) * 4 + c % 4 })
    }
    fun numeros() = IntArray(LUGARES + cables.size) { if (it < LUGARES) modulos[it] else cables[it - LUGARES] }

    /** Se guarda como texto: los módulos por su clave, y cada cable como "2a<1c". La t es el teclado y la s, la salida. */
    fun texto() = modulos.joinToString(" ") { MODULOS.getOrNull(it)?.clave ?: "-" }.replace(Regex("( -)+$"), "") to
        cables.mapIndexedNotNull { k, c -> if (c < 0) null else "${if (k / 4 == BORDE) "s" else "${k / 4 + 1}"}${'a' + k % 4}<${if (c / 4 == BORDE) "t" else "${c / 4 + 1}"}${'a' + c % 4}" }.joinToString(" ")

    companion object {
        private val CABLE = Regex("(\\d{1,2}|s)([a-d])<(\\d{1,2}|t)([a-d])")
        fun leer(modulos: String, cables: String): Montaje {
            val m = modulos.split(' ').filter { it.isNotEmpty() }.take(LUGARES).map { c -> MODULOS.indexOfFirst { it?.clave == c }.coerceAtLeast(0) }
            val r = MutableList((LUGARES + 1) * 4) { -1 }
            for (x in CABLE.findAll(cables)) {
                val (a, e, b, s) = x.destructured; val i = if (a == "s") BORDE else a.toInt() - 1; val j = if (b == "t") BORDE else b.toInt() - 1
                if (i in 0..BORDE && j in 0..BORDE && (a == "s") == (i == BORDE) && (b == "t") == (j == BORDE)) r[i * 4 + (e[0] - 'a')] = j * 4 + (s[0] - 'a')
            }
            return Montaje(m + List(LUGARES - m.size) { 0 }, r).revisado()
        }
    }
}

/** Las perillas de un lugar, por si la canción se automatiza o se controla por MIDI. */
val PARES_TRAMA = List(LUGARES * POR_LUGAR) { Par(it, "m${it / POR_LUGAR + 1}_${'a' + it % POR_LUGAR}", "Perilla", .5f) } +
    listOf(Par(Tm.SOLTAR, "soltar", "Soltar", .6f), Par(Tm.VOCES, "voces", "Voces", 0f), Par(Tm.DESLIZAR, "deslizar", "Deslizar", 0f), Par(Tm.VOLUMEN, "volumen", "Volumen", .75f))

fun Montaje.perilla(i: Int) = if (i < LUGARES * POR_LUGAR) modulo(i / POR_LUGAR)?.perillas?.getOrNull(i % POR_LUGAR) else null
fun PerillaDe.leer(v: Float): String? = lectura?.let { it[(v * (it.size - 1)).roundToInt().coerceIn(0, it.size - 1)] }

/** Los montajes de fábrica. "clave:10,-,30" cambia las perillas que se indiquen; un guion deja la de siempre. */
object Montajes {
    private fun t(n: String, modulos: String, cables: String, soltar: Int = 60, una: Boolean = false, deslizar: Int = 0, volumen: Int = 75): Preset {
        val piezas = modulos.trim().split(Regex("\\s+")); val m = Montaje.leer(piezas.joinToString(" ") { it.substringBefore(':') }, cables); val v = HashMap<Int, Float>()
        piezas.forEachIndexed { i, x -> val pide = x.substringAfter(':', "").split(','); m.modulo(i)?.perillas?.forEachIndexed { k, q -> v[i * POR_LUGAR + k] = pide.getOrNull(k)?.toFloatOrNull()?.let { it / 100 } ?: q.inicial } }
        v[Tm.SOLTAR] = soltar / 100f; v[Tm.VOCES] = if (una) 1f else 0f; v[Tm.DESLIZAR] = deslizar / 100f; v[Tm.VOLUMEN] = volumen / 100f
        return Preset(Tipo.TRAMA, n, v, montaje = m)
    }
    val todos = listOf(
        t("Cobalto", "oscilador oscilador:-,-,58 mezcla:75,70 escalera:40,40,76,-,40,30 envolvente:2,48,25,35 envolvente:2,45,75,35 nivel", "3a<1a 3b<2b 4a<3a 4b<5a 7a<4a 7c<6a sa<7a"),
        t("Raíz", "oscilador:33.4 oscilador:33.4,-,-,-,-,- mezcla:85,70,-,-,75 escalera:34,45,80,-,40,55 envolvente:0,42,15,25,70 envolvente:0,45,88,22,30 nivel:85 pliegue:0,40,50,85", "3a<1a 3b<2d 4a<3a 4b<5a 7a<4a 7c<6a 8a<7a sa<8a", 40, true, 25, 95),
        t("Faro", "enjambre:-,-,50,80 filtro:42,20,68,62,40 filtro:42,20,68,62,40 vaiven:22 envolvente:55,60,80,60,30 nivel:80 coro:25,45,60", "2a<1a 3a<1b 2b<4b 3b<4b 2c<5a 3c<5a 6a<2a 6b<3a 6c<5a sa<6a sb<6b", 80),
        t("Vidrio", "operador:13.3,-,42 operador:80 golpe:0,0,45,60 nivel:55 golpe:0,0,72,40 nivel:95 operador:13.3,55,30 coro:30,35,60 mezcla:80,50", "4a<2a 4c<3a 1b<4a 7b<4a 9a<1a 9b<7a 6a<9a 6c<5a 8a<6a sa<8a sb<8b", 70, false, 0, 85),
        t("Telar", "cuerda:-,72,58,80 cuerda:66.7,64,62,45 mezcla:90,55,-,-,85 eco:-,54.5,45,55,32 lados:50,85 vaiven:35", "3a<1a 3b<2a 4a<3a 5a<4a 5b<6a sa<5a sb<5b", 72, false, 0, 88),
        t("Garganta", "enjambre:-,-,35,60 vocal:10,75,70 vaiven:28,25 envolvente:12,50,85,40,30 nivel:85 coro:30,30,50", "2a<1a 2b<3b 5a<2a 5c<4a 6a<5a sa<6a sb<6b", 65),
        t("Marioneta", "secuencia:50,100,79,50,79,62.5 reloj:10,40 oscilador:33.4 oscilador:33.4,-,56 mezcla:75,60 escalera:46,50,74,-,40,40 golpe:0,0,38,50 nivel:95 eco:-,54.5,42,55,28", "1a<2a 3a<1a 4a<1a 5a<3b 5b<4a 7a<2a 6a<5a 6b<7a 8a<6a 8c<7a 9a<8a sa<9a", 60),
        t("Pulmón", "oscilador:-,-,45,20,-,80 oscilador:-,-,56,20,-,80 vaiven:20,25 mezcla:70,70 filtro:55,15,60,-,40 envolvente:35,60,85,50,30 nivel coro:22,40,60 vaiven:27,25", "1c<3a 2c<9a 4a<1b 4b<2b 5a<4a 5b<6a 7a<5a 7c<6a 8a<7a sa<8a sb<8b", 75),
        t("Hilo", "oscilador:33.4 pliegue:100,20,50,70 envolvente:4,55,55,35,60 filtro:62,10,62,-,40 nivel envolvente:2,50,75,35 vaiven:55,0,60 control:50.6,50", "1a<8a 8a<7a 2a<1d 2b<3a 4a<2a 4b<3a 5a<4a 5c<6a sa<5a", 55, false, 0, 70),
        t("Moneda", "oscilador:66.7,-,-,30 bits:45,70 golpe:0,0,42,40 nivel:70 golpe:22,0,75,0 logica:2 control:58.5,50", "2a<1b 4a<2a 4c<3a sa<4a", 45),
        t("Tormenta", "ruido:90 filtro:42,72,75,-,70 azar:35,75 envolvente:50,60,90,65,20 nivel:100 ruido:60,45 mezcla:100,75,-,-,90 lados:50,95 azar:30,85", "2a<1b 2b<3b 7a<2b 7b<6c 5a<7a 5c<4a 8a<5a 8b<9b sa<8a sb<8b", 80, false, 0, 95),
        t("Engranaje", "reloj:10,30 cuerda:50,38,62,60 reloj:60,20 ruido:70 golpe:0,0,18,70 nivel:60 azar:50 escala:50,20 filtro:80,50,50,-,30 mezcla:95,60,-,-,85 anillo:35 operador:26.7,-,0", "2c<1a 5a<3a 6a<4a 6c<5a 7a<1a 8a<7a 2a<8a 9a<6a 10a<11a 10b<9c 11a<2a 11b<12a sa<10a", 60, false, 0, 62),
        t("Péndulo", "oscilador:33.4,-,-,25 escalera:38,40,78,-,40,25 vaiven:-,25,-,63.6 vaiven:-,0,-,81.8 nivel:80 lados:50,75 envolvente:3,50,90,40 nivel:80", "2a<1b 2b<3b 5a<2a 5c<7a 6a<5a 6b<4a sa<6a sb<6b", 60),
        t("Caracol", "operador:13.3,-,38,10 operador:26.7,-,40 operador:13.3,52,30 envolvente:15,65,45,45 nivel:55 envolvente:8,60,75,45 nivel:85 coro:25,30,45", "5a<3a 5c<4a 1b<5a 2b<1a 3b<2a 7a<1a 7c<6a 8a<7a sa<8a sb<8b", 65, false, 0, 62),
        t("Luciérnaga", "reloj:30,45,75 azar:50 escala:50,30 operador:26.7,-,45 operador:53.3 golpe:0,2,40,55 nivel:75 eco:-,54.5,55,45,45 golpe:0,0,25,60 nivel:50 lados:50,90", "2a<1a 3a<2a 4a<3a 5a<3a 6a<1a 9a<1a 10a<5a 10c<9a 4b<10a 7a<4a 7c<6a 8a<7a 11a<8a 11b<2a sa<11a sb<11b", 78),
        // Arpegios: se toca un acorde y la máquina lo recorre.
        t("Cascada", "arpegio:10,0,66.7,45,40 oscilador oscilador:-,-,57 mezcla:75,65 escalera:38,45,78,-,40,30 envolvente:0,34,0,30,60 envolvente:0,45,30,35 nivel:98 eco:-,54.5,45,50,30", "4a<2a 4b<3b 5a<4a 5b<6a 8a<5a 8c<7a 9a<8a sa<9a", 58, false, 0, 95),
        t("Escalador", "arpegio:10,40,33.3,60,55 oscilador:33.4 escalera:26,72,82,62,30,55 envolvente:0,30,0,25,70 nivel:85 envolvente:0,45,70,20 pliegue:0,35,50,80", "3a<2a 3b<4a 3c<1b 5a<3a 5c<6a 7a<5a sa<7a", 40),
        t("Cristales", "arpegio:10,40,66.7,35,45 operador:13.3,-,36 operador:86.7 golpe:0,0,34,60 nivel:50 golpe:0,0,60,45 nivel:85 eco:-,54.5,50,60,38 coro:25,30,45", "5a<3a 5c<4a 2b<5a 7a<2a 7c<6a 8a<7a 9a<8a sa<9a sb<9b", 72),
        t("Arpista", "arpegio:30,0,66.7,95,35 cuerda:-,75,72,95 eco:-,72.7,35,50,25 lados:50,80 filtro:78,10,50,-,30 nivel:100", "5a<2a 6a<5a 3a<6a 4a<3a 4b<1b sa<4a sb<4b", 80, false, 0, 100),
        t("Autopista", "arpegio:10,60,33.3,30,25 oscilador:16.7,-,-,10 oscilador:33.4,-,54 mezcla:80,65 escalera:30,40,76,-,45,45 envolvente:0,32,5,20,50 nivel:100 envolvente:0,40,60,15", "4a<2a 4b<3a 5a<4a 5b<6a 7a<5a 7c<8a sa<7a", 35, false, 0, 96),
        t("Fichas", "arpegio:0,0,33.3,100,0 oscilador:50,-,-,50 bits:35,75 envolvente:0,30,80,10 nivel:60", "3a<2b 5a<3a 5c<4a sa<5a", 30, true, 0, 88),
        t("Estadio", "arpegio:10,0,33.3,50,30 enjambre:-,-,55,85 filtro:48,25,72,-,40 filtro:48,25,72,-,40 envolvente:0,40,15,35,50 envolvente:0,45,60,35 nivel:85 eco:-,54.5,45,55,32 eco:-,72.7,45,55,32", "3a<2a 4a<2b 3b<5a 4b<5a 7a<3a 7b<4a 7c<6a 8a<7a 9a<7b sa<8a sb<9a", 60, false, 0, 82),
        t("Galaxia", "arpegio:30,60,100,60,30,80 operador:13.3,-,25 enjambre:-,-,40,60 mezcla:95,60,-,-,90 filtro:55,20,60,-,50 envolvente:18,55,40,55,40 nivel:100 eco:-,54.5,60,45,45 lados:50,95", "4a<2a 4b<3a 5a<4a 5b<6a 7a<5a 7c<6a 8a<7a 9a<8a 9b<1b sa<9a sb<9b", 82, false, 0, 78),
        t("Ráfaga", "arpegio:10,100,33.3,28,50 enjambre:-,-,45,80 escalera:44,35,76,-,40,30 envolvente:0,28,0,15,60 nivel:80 envolvente:0,32,35,15 coro:30,25,40", "3a<2a 3b<4a 5a<3a 5c<6a 7a<5a sa<7a sb<7b", 38),
        t("Dados", "arpegio:10,60,66.7,45,45,85 cuerda:66.7,48,66,72 operador:26.7,-,30 envolvente:0,28,0,20,50 nivel:85 mezcla:100,60,-,-,100 eco:-,54.5,50,55,35", "5a<3a 5c<4a 6a<2a 6b<5a 7a<6a sa<7a", 62, false, 0, 82))

}
