package cl.kadmiel.auroralab

import kotlin.math.roundToInt

const val PISTAS = 14
/** La salida final se maneja como una pista más. */
const val MASTER = PISTAS
const val PARAMS = 128
/** Como pista, solo para asignar botones del controlador: 0 reproducir, 1 detener, 2 grabar. */
const val TRANSPORTE = MASTER + 1
/** Desde aquí los parámetros son del canal de mezcla y no de la máquina. */
const val CANAL = 96
/** Tipo, cuatro perillas y encendido. */
const val POR_EFECTO = 6

/** Lo que la interfaz necesita del motor. */
interface Motor {
    /** 0 deja la pista vacía. Los parámetros vuelven a sus valores iniciales. */
    fun tipo(pista: Int, tipo: Int)
    fun param(pista: Int, p: Int, v: Float)
    /** Cuatro números por nota (inicio, largo, altura y fuerza) y tres por punto (inicio, parámetro y valor). En Verbo, además, la sílaba de cada nota. */
    fun patron(pista: Int, pasos: Int, notas: FloatArray, puntos: FloatArray, silabas: IntArray = IntArray(0))
    /** Lo que canta Verbo. */
    fun letra(pista: Int, texto: String)
    /** Cómo se corta una letra. Una sílaba que alarga la anterior es un guion bajo. */
    fun silabas(texto: String): List<String>
    /** Las dos fórmulas de Píxel. Devuelve -1 si se entienden, o el lugar del error (más 1000 en la segunda). */
    fun formulas(pista: Int, una: String, otra: String): Int
    /** Los módulos de Trama, y de dónde viene cada entrada. */
    fun montaje(pista: Int, numeros: IntArray)
    /** Las grabaciones de Cinta o Pulso: la dirección de cada audio y [Zona.DATOS] números por zona. Puede tardar. */
    fun zonas(pista: Int, audios: LongArray, datos: DoubleArray)
    fun tempo(v: Float)
    fun shuffle(v: Float, semicorcheas: Boolean)
    fun metronomo(activo: Boolean, volumen: Float)
    fun cancion(activa: Boolean)
    /** Cuántos pasos dura un compás, para el acento del metrónomo. */
    fun compas(pasos: Int)
    /** Las notas que se pueden tocar en una pista, un bit por semitono desde el do. */
    fun escala(pista: Int, mascara: Int)
    fun zona(desde: Double, hasta: Double, repetir: Boolean)
    fun tocar(desde: Double)
    fun detener()
    fun silencio()
    /** Suelta solo lo que se toca a mano. Lo que toca la canción sigue sonando. */
    fun soltarTeclas()
    /** Si es [libre], suena esa nota aunque la pista tenga una escala. */
    fun notaOn(pista: Int, n: Int, fuerza: Float, libre: Boolean = false)
    fun notaOff(pista: Int, n: Int)
    /** Mientras se mantiene apretado un golpe de Pulso, se repite cada tantos pasos. Cero no repite. */
    fun repeticion(pasos: Float)
    /** Con qué fuerza sigue repitiéndose un golpe apretado. */
    fun presion(pista: Int, n: Int, fuerza: Float)
    fun pistaMidi(pista: Int)
    /** El parámetro -1 cancela o suelta. */
    fun aprender(pista: Int, p: Int)
    fun asignar(cc: Int, pista: Int, p: Int)
    /** Cinco números por evento: tipo, a, b, posición y parámetro (pista * 64 + p). */
    fun eventos(destino: DoubleArray): Int
    fun posicion(): Double
    fun sonando(): Boolean
    fun nivel(): Float
    /** El de cada pista; después, izquierda y derecha de cada una y de la salida, y al final la sonoridad de la salida en LUFS. */
    fun niveles(destino: FloatArray)
    /** Los parámetros de una pista como suenan ahora, con la automatización. */
    fun vivos(pista: Int, destino: FloatArray)
    fun carga(): Float
    fun onda(destino: FloatArray)
}

/** Un motor sin salida de audio, para escribir archivos. */
interface MotorAparte : Motor {
    /** Estéreo intercalado. */
    fun render(destino: FloatArray)
    fun cerrar()
}

/** Convierte audio a otro formato de a trozos. */
interface Codificador {
    /** Estéreo intercalado. Con cero cuadros termina. Devuelve lo que ya se puede guardar. */
    fun escribir(x: FloatArray, cuadros: Int): ByteArray
    fun cerrar()
}

/** Un ZIP que se va escribiendo. */
interface Paquete {
    fun abrir(nombre: String)
    fun escribir(b: ByteArray, n: Int)
    fun cerrar()
}

/** El hueco de la cámara en la pantalla, en píxeles de la ventana y con x contada desde el borde de su barra. */
data class Camara(val x: Float, val y: Float, val radio: Float, val izquierda: Boolean)

/** Lo que cambia entre Android, Windows y Linux. */
interface Sistema {
    fun leer(nombre: String): String?
    fun escribir(nombre: String, texto: String): Boolean
    fun borrar(nombre: String)
    fun listar(carpeta: String): List<String>
    /** Ejecuta [escribir] en otro hilo y, si devuelve true, guarda o comparte lo que escribió. */
    fun entregar(nombre: String, compartir: Boolean, escribir: (salida: (ByteArray, Int) -> Unit) -> Boolean)
    fun motorAparte(frecuencia: Int): MotorAparte
    /** Para escribir Ogg Vorbis. */
    fun ogg(frecuencia: Int): Codificador
    fun paquete(salida: (ByteArray, Int) -> Unit): Paquete
    val audios: Audios
    fun leerBytes(nombre: String): ByteArray?
    fun escribirBytes(nombre: String, b: ByteArray): Boolean
    /** Un archivo que viene dentro de la app. */
    fun recurso(nombre: String): ByteArray?
    /** SHA-256 en hexadecimal. */
    fun huella(b: ByteArray): String
    /** Convierte a WAV lo que solo entiende el sistema, como AAC u Opus. Null si tampoco puede. */
    fun traducir(b: ByteArray): ByteArray?
    fun empaquetar(a: List<Archivo>): ByteArray
    /** Lo que trae un ZIP, o null si no lo es. */
    fun desempaquetar(b: ByteArray): List<Archivo>?
    /** Una foto, derecha y sin sus datos, como JPEG con su lado mayor de hasta [lado] píxeles. Null si no se entiende. */
    fun achicar(b: ByteArray, lado: Int): ByteArray?
    /** De a uno a la vez entre todos los hilos. */
    fun <T> turno(f: () -> T): T
    /** Hace [trabajo] en otro hilo, en el orden en que se pide, y después [luego] en el de la interfaz. */
    fun enFondo(trabajo: () -> Unit, luego: () -> Unit)
    /** Graba con el micrófono hasta [dejarDeGrabar]. [nivel] recibe, varias veces por segundo, el volumen y los segundos que van; [fin], un WAV, o null si no se pudo. Las dos llegan en el hilo de la interfaz. */
    fun grabar(nivel: (Float, Float) -> Unit, fin: (ByteArray?) -> Unit)
    fun dejarDeGrabar()
    fun importar()
    /** Los ajustes del teléfono, donde se apagan sus gestos. */
    fun abrirAjustes() {}
    /** Nombres de las salidas de audio que se pueden elegir; vacío si no hay qué elegir. */
    val salidas: List<String>
    val idioma: String
    /** Si el sistema tiene un menú para compartir. */
    val comparte: Boolean
    fun audio(api: Int)
    fun estadoAudio(): String
    val version: String
    /** Archivo que le corresponde en version.json: android, msi, zip, deb o tar; vacío si no se sabe. */
    val paquete: String
    /** Pregunta por la última versión y entrega el texto de version.json, o null si no hay respuesta. */
    fun consultar(listo: (String?) -> Unit)
    /** Descarga e instala. [sigue] recibe el avance y devuelve false para detener. [fin] recibe el error, o "" si no lo hubo. */
    fun actualizar(n: Publicada, sigue: (Float) -> Boolean, fin: (String) -> Unit)
}

/** El índice coincide con el del motor. La clave es la que se guarda en los archivos. */
class Par(val i: Int, val clave: String, val nombre: String, val inicial: Float, val centrado: Boolean = false)

private fun pares(vararg p: Triple<String, String, Float>, centrados: Set<String> = emptySet(), desde: Int = 0) =
    p.mapIndexed { i, (c, n, v) -> Par(desde + i, c, n, v, c in centrados) }

val GOLPES = listOf("Bombo", "Caja", "Palma", "Aro", "Plato", "Abierto", "Tom", "Cencerro")
/** Qué hay en cada golpe de las baterías grabadas que no son una batería común. */
val JUEGOS = mapOf(
    "pulso_latina" to listOf("Tumba", "Timbal", "Bongó", "Clave", "Maraca", "Güiro", "Conga", "Cencerro"),
    "pulso_rock" to listOf("Bombo", "Caja", "Crash", "Tom agudo", "Plato", "Abierto", "Tom grave", "Ride"),
    "pulso_metal" to listOf("Bombo", "Caja", "Crash", "Tom agudo", "Plato", "Abierto", "Tom grave", "China"),
    "pulso_cumbia" to listOf("Bombo", "Timbal", "Llamador", "Bongó", "Güiro", "Güiro largo", "Conga", "Cencerro"),
    "pulso_bachata" to listOf("Bombo", "Bongó grave", "Bongó", "Aro", "Güira", "Güira larga", "Timbal", "Cencerro"),
    "pulso_merengue" to listOf("Tambora", "Palo", "Conga seca", "Timbal", "Güira", "Güira larga", "Conga", "Cencerro"),
    "pulso_bossa" to listOf("Bombo", "Caja", "Triángulo", "Aro", "Plato", "Cabasa", "Conga", "Pandereta"),
    "pulso_samba" to listOf("Surdo", "Caja", "Cuica", "Agogó grave", "Pandereta", "Caja china", "Tom", "Agogó"),
    "pulso_perreo" to listOf("Bombo", "Caja", "Caja aguda", "Tic", "Plato", "Abierto", "Timbal", "Bombo largo"),
    "pulso_dembow" to listOf("Bombo", "Caja", "Caja aguda", "Tic", "Plato", "Abierto", "Timbal", "Bombo largo"))
val NOTAS_PULSO = listOf(36, 38, 39, 37, 42, 46, 45, 56)

/** Notas 27 a 87 de la batería General MIDI, llevadas a los ocho golpes. Igual que en el motor. */
private const val TABLA_GM = "3233333700312164646566564544575446666666774477333336645455300"
/** La fuerza de un golpe según dónde se toca el pad: 0 es el borde de arriba y 1 el de abajo. Cerca del borde de abajo ya suena a fondo. */
fun fuerzaDelPad(y: Float) = .2f + .8f * (y / .88f).coerceIn(0f, 1f)
fun golpeDe(n: Int) = if (n in 27..87) TABLA_GM[n - 27] - '0' else n and 7

/** En inglés y alemán las notas se nombran con letras. */
private val NOTAS = mapOf(
    "es" to "Do Do# Re Re# Mi Fa Fa# Sol Sol# La La# Si", "en" to "C C# D D# E F F# G G# A A# B", "fr" to "Do Do# Ré Ré# Mi Fa Fa# Sol Sol# La La# Si",
    "pt" to "Dó Dó# Ré Ré# Mi Fá Fá# Sol Sol# Lá Lá# Si", "de" to "C C# D D# E F F# G G# A A# H", "ru" to "До До# Ре Ре# Ми Фа Фа# Соль Соль# Ля Ля# Си").mapValues { it.value.split(' ') }
fun nombreNota(n: Int) = NOTAS.getValue(Idioma.codigo)[n % 12] + (n / 12 - 1)
fun esNegra(n: Int) = n % 12 in setOf(1, 3, 6, 8, 10)

object Ac { const val CORTE = 0; const val RESO = 1; const val ENV = 2; const val CAIDA = 3; const val ACENTO = 4; const val SAT = 5; const val AFINAR = 6; const val RITMO = 7; const val FONDO = 8; const val DESLIZAR = 9; const val ONDA = 10; const val VOLUMEN = 11 }
object Pr { const val ONDA1 = 0; const val ONDA2 = 1; const val DESAFINAR = 2; const val MEZCLA = 3; const val CORTE = 4; const val RESO = 5; const val ENV = 6; const val ATAQUE = 7; const val CAIDA = 8; const val SOSTEN = 9; const val SOLTAR = 10; const val RITMO = 11; const val FONDO = 12; const val VOLUMEN = 13 }
object Ve { const val ATAQUE = 16; const val SOLTAR = 17; const val VAIVEN = 18; const val ANCHURA = 19; const val BRILLO = 20; const val AIRE = 21; const val VOLUMEN = 22 }
object Co { const val CONEXION = 16; const val RETORNO = 17; const val ATAQUE = 18; const val SOLTAR = 19; const val VAIVEN = 20; const val ANCHURA = 21; const val VOLUMEN = 22 }
object Gi { const val PERCUSION = 9; const val CAIDA = 10; const val CLIC = 11; const val VIBRATO = 12; const val VELOCIDAD = 13; const val FONDO = 14; const val SAT = 15; const val VOLUMEN = 16 }
object Fi { const val PUA = 0; const val POSICION = 1; const val DURACION = 2; const val BRILLO = 3; const val RIGIDEZ = 4; const val CUERPO = 5; const val ARCO = 6; const val DESAFINAR = 7; const val SOLTAR = 8; const val VAIVEN = 9; const val ANCHURA = 10; const val VOLUMEN = 11 }
object Mr { const val DENSIDAD = 0; const val LADOS = 1; const val ANCHURA = 2; const val SUB = 3; const val RUIDO = 4; const val CORTE = 5; const val RESO = 6; const val ENV = 7; const val ATAQUE = 8; const val CAIDA = 9; const val SOSTEN = 10; const val SOLTAR = 11; const val RITMO = 12; const val FONDO = 13; const val DESLIZAR = 14; const val VOLUMEN = 15 }
object Px { const val A = 0; const val B = 1; const val C = 2; const val MEZCLA = 3; const val RESOLUCION = 4; const val MUESTREO = 5; const val BARRIDO = 6; const val BARRIDO_TIEMPO = 7; const val ARPEGIO = 8; const val ARPEGIO_RITMO = 9; const val ATAQUE = 10; const val CAIDA = 11; const val SOSTEN = 12; const val SOLTAR = 13; const val VOLUMEN = 14 }
object Ci { const val AFINAR = 0; const val FINO = 1; const val INICIO = 2; const val DESLIZAR = 3; const val FILTRO = 4; const val CORTE = 5; const val RESO = 6; const val ENV = 7; const val ATAQUE = 8; const val CAIDA = 9; const val SOSTEN = 10; const val SOLTAR = 11; const val RITMO = 12; const val FONDO = 13; const val DESTINO = 14; const val TOQUE = 15; const val ANCHURA = 16; const val MODO = 17; const val VOLUMEN = 18 }
object Vb { const val FUENTE = 0; const val MODO = 1; const val VOCES = 2; const val BOCA = 3; const val TIMBRE = 4; const val HUMANO = 5; const val AIRE = 6; const val CONSONANTES = 7; const val RAPIDEZ = 8; const val CORO = 9; const val SUB = 10; const val DESLIZAR = 11; const val RITMO = 12; const val FONDO = 13; const val ATAQUE = 14; const val SOLTAR = 15; const val VELOCIDAD = 16; const val BANDAS = 17; const val ESCUCHA = 18; const val ANCHURA = 19; const val VOLUMEN = 20 }
val FUENTES = listOf("Letra", "Tu voz", "Máquina"); val MODOS_VERBO = listOf("Sílabas", "Frase"); val VOCES_VERBO = listOf("Varias", "Una")
object Ca { const val VOLUMEN = 96; const val LADO = 97; const val GRAVES = 98; const val MEDIOS = 99; const val AGUDOS = 100; const val ECO = 101; const val ESPACIO = 102; const val MUDO = 103; const val EFECTO = 104; const val ANCHO = 116; const val BOMBEO = 117; const val VUELTA = 118 }
object Ma { const val VOLUMEN = 8; const val EFECTO = 9; const val GRAVES = 21; const val MEDIOS = 22; const val FRECUENCIA = 23; const val AGUDOS = 24; const val FUERZA = 25; const val TECHO = 26; const val SOLTAR = 27; const val LIMITADOR = 28 }

/** Relación de frecuencia de cada operador de Cobre. Igual que en el motor. */
val RELACIONES = listOf("0.25", "0.5", "1", "1.41", "2", "2.5", "3", "3.5", "4", "5", "6", "7", "8", "9", "11", "14")
/** Quién modula a cada operador y quiénes se oyen, para dibujar la conexión. Igual que en el motor. */
class Conexion(val entra: List<Int>, val suena: Int)
val CONEXIONES = listOf(Conexion(listOf(2, 4, 8, 0), 1), Conexion(listOf(2, 12, 0, 0), 1), Conexion(listOf(6, 0, 8, 0), 1), Conexion(listOf(2, 0, 8, 0), 5), Conexion(listOf(8, 8, 8, 0), 7), Conexion(listOf(0, 4, 8, 0), 3), Conexion(listOf(0, 0, 8, 0), 7), Conexion(listOf(0, 0, 0, 0), 15))
val BARRAS = listOf("16", "5.3", "8", "4", "2.7", "2", "1.6", "1.3", "1")
val FILTROS = listOf("Graves", "Banda", "Agudos")
val DESTINOS = listOf("Altura", "Filtro", "Volumen")
val MODOS = listOf("Normal", "Completa", "Una voz")
private val ARPEGIOS = listOf("Apagado", "Octava", "Quinta", "Mayor", "Menor", "Mayor 7", "Menor 7", "Suspendido")

enum class Tipo(val num: Int, val clave: String, val nombre: String, val bajada: String, val octava: Int, val params: List<Par>) {
    ACIDA(1, "acida", "Ácida", "Bajo ácido", 36, pares(
        Triple("corte", "Corte", .34f), Triple("resonancia", "Resonancia", .68f), Triple("envolvente", "Envolvente", .56f), Triple("caida", "Caída", .42f),
        Triple("acento", "Acento", .7f), Triple("saturacion", "Saturación", .4f), Triple("afinar", "Afinar", .5f), Triple("vaiven_ritmo", "Ritmo", .3f),
        Triple("vaiven_fondo", "Fondo", 0f), Triple("deslizar", "Deslizar", .35f), Triple("onda", "Onda", 0f), Triple("volumen", "Volumen", .75f), centrados = setOf("afinar"))),
    PULSO(2, "pulso", "Pulso", "Caja de ritmos", 36, listOf("bombo", "caja", "palma", "aro", "plato", "abierto", "tom", "cencerro").flatMapIndexed { g, c ->
        listOf(Triple("tono", "Tono", .5f), Triple("golpe", "Golpe", .5f), Triple("caida", "Caída", .5f), Triple("nivel", "Nivel", .75f)).mapIndexed { i, (k, n, v) -> Par(g * 4 + i, "${c}_$k", n, v, i == 0) } }),
    PRISMA(3, "prisma", "Prisma", "Sintetizador", 60, pares(
        Triple("onda1", "Onda 1", 0f), Triple("onda2", "Onda 2", 1 / 3f), Triple("desafinar", "Desafinar", .35f), Triple("mezcla", "Mezcla", .45f), Triple("corte", "Corte", .52f),
        Triple("resonancia", "Resonancia", .25f), Triple("envolvente", "Envolvente", .4f), Triple("ataque", "Ataque", .02f), Triple("caida", "Caída", .45f), Triple("sosten", "Sostén", .6f),
        Triple("soltar", "Soltar", .35f), Triple("vaiven_ritmo", "Ritmo", .3f), Triple("vaiven_fondo", "Fondo", 0f), Triple("volumen", "Volumen", .75f))),
    VELO(4, "velo", "Velo", "Pad armónico", 60, listOf(.95f, .45f, .32f, .55f, .2f, .38f, .12f, .28f, .1f, .2f, .06f, .14f, .05f, .1f, .05f, .07f).mapIndexed { i, v -> Par(i, "armonico${i + 1}", "Armónico", v) } +
        pares(Triple("ataque", "Ataque", .3f), Triple("soltar", "Soltar", .55f), Triple("vaiven", "Vaivén", .35f), Triple("anchura", "Anchura", .6f), Triple("brillo", "Brillo", .5f), Triple("aire", "Aire", .15f), Triple("volumen", "Volumen", .75f), desde = 16)),
    COBRE(5, "cobre", "Cobre", "Síntesis FM", 60, listOf(listOf(2 / 15f, .8f, .6f, .35f), listOf(4 / 15f, .4f, .45f, .15f), listOf(2 / 15f, .5f, .55f, .25f), listOf(1f, .3f, .25f, 0f)).flatMapIndexed { o, v ->
        listOf("relacion" to "Relación", "nivel" to "Nivel", "caida" to "Caída", "sosten" to "Sostén").mapIndexed { i, (c, n) -> Par(o * 4 + i, "op${o + 1}_$c", n, v[i]) } } +
        pares(Triple("conexion", "Conexión", 3 / 7f), Triple("retorno", "Retorno", .15f), Triple("ataque", "Ataque", .02f), Triple("soltar", "Soltar", .4f), Triple("vaiven", "Vaivén", .1f), Triple("anchura", "Anchura", .5f), Triple("volumen", "Volumen", .75f), desde = 16)),
    GIRO(6, "giro", "Giro", "Órgano de ruedas", 60, listOf(.9f, .7f, 1f, .55f, 0f, 0f, 0f, 0f, .35f).mapIndexed { i, v -> Par(i, "barra${i + 1}", "Barra", v) } +
        pares(Triple("percusion", "Percusión", .45f), Triple("percusion_caida", "Caída", .35f), Triple("clic", "Clic", .35f), Triple("vibrato", "Vibrato", .1f), Triple("velocidad", "Velocidad", .15f), Triple("fondo", "Fondo", .65f), Triple("saturacion", "Saturación", .35f), Triple("volumen", "Volumen", .75f), desde = 9)),
    FIBRA(7, "fibra", "Fibra", "Cuerdas físicas", 48, pares(
        Triple("pua", "Púa", .55f), Triple("posicion", "Posición", .6f), Triple("duracion", "Duración", .7f), Triple("brillo", "Brillo", .72f), Triple("rigidez", "Rigidez", .1f), Triple("cuerpo", "Cuerpo", .4f),
        Triple("arco", "Arco", 0f), Triple("desafinar", "Desafinar", .2f), Triple("soltar", "Soltar", .25f), Triple("vaiven", "Vaivén", 0f), Triple("anchura", "Anchura", .5f), Triple("volumen", "Volumen", .75f))),
    MAREA(8, "marea", "Marea", "Siete sierras", 60, pares(
        Triple("densidad", "Densidad", .45f), Triple("lados", "Lados", .7f), Triple("anchura", "Anchura", .75f), Triple("sub", "Sub", .25f), Triple("ruido", "Ruido", 0f), Triple("corte", "Corte", .62f), Triple("resonancia", "Resonancia", .15f), Triple("envolvente", "Envolvente", .25f),
        Triple("ataque", "Ataque", .03f), Triple("caida", "Caída", .5f), Triple("sosten", "Sostén", .75f), Triple("soltar", "Soltar", .35f), Triple("vaiven_ritmo", "Ritmo", .3f), Triple("vaiven_fondo", "Fondo", 0f), Triple("deslizar", "Deslizar", 0f), Triple("volumen", "Volumen", .75f))),
    PIXEL(9, "pixel", "Píxel", "Fórmulas de 8 bits", 60, pares(
        Triple("a", "a", .5f), Triple("b", "b", .25f), Triple("c", "c", .5f), Triple("mezcla", "Mezcla", 0f), Triple("resolucion", "Resolución", 1f), Triple("muestreo", "Muestreo", 1f), Triple("barrido", "Barrido", .5f), Triple("barrido_tiempo", "Tiempo", .3f),
        Triple("arpegio", "Arpegio", 0f), Triple("arpegio_ritmo", "Ritmo", .6f), Triple("ataque", "Ataque", 0f), Triple("caida", "Caída", .4f), Triple("sosten", "Sostén", .7f), Triple("soltar", "Soltar", .15f), Triple("volumen", "Volumen", .75f), centrados = setOf("barrido"))),
    CINTA(10, "cinta", "Cinta", "Sonidos grabados", 60, pares(
        Triple("afinar", "Afinar", .5f), Triple("fino", "Fino", .5f), Triple("inicio", "Inicio", 0f), Triple("deslizar", "Deslizar", 0f), Triple("filtro", "Tipo", 0f), Triple("corte", "Corte", 1f), Triple("resonancia", "Resonancia", 0f), Triple("envolvente", "Envolvente", 0f),
        Triple("ataque", "Ataque", 0f), Triple("caida", "Caída", .5f), Triple("sosten", "Sostén", 1f), Triple("soltar", "Soltar", .3f), Triple("vaiven_ritmo", "Ritmo", .5f), Triple("vaiven_fondo", "Fondo", 0f), Triple("vaiven_destino", "Destino", 0f),
        Triple("toque", "Toque", .7f), Triple("anchura", "Anchura", .5f), Triple("modo", "Modo", 0f), Triple("volumen", "Volumen", .75f), centrados = setOf("afinar", "fino"))),
    VERBO(11, "verbo", "Verbo", "Voz que canta tu letra", 48, pares(
        Triple("fuente", "Canta", 0f), Triple("modo", "Modo", 0f), Triple("voces", "Voces", 0f), Triple("boca", "Boca", .5f), Triple("timbre", "Timbre", .5f), Triple("humano", "Humano", .5f), Triple("aire", "Aire", .12f), Triple("consonantes", "Consonantes", .5f),
        Triple("rapidez", "Rapidez", .5f), Triple("coro", "Coro", 0f), Triple("sub", "Sub", 0f), Triple("deslizar", "Deslizar", .12f), Triple("vaiven_ritmo", "Ritmo", .45f), Triple("vaiven_fondo", "Fondo", .35f), Triple("ataque", "Ataque", .02f), Triple("soltar", "Soltar", .18f),
        Triple("velocidad", "Velocidad", .5f), Triple("bandas", "Bandas", 1f), Triple("escucha", "Escucha", 0f), Triple("anchura", "Anchura", .5f), Triple("volumen", "Volumen", .75f), centrados = setOf("boca", "timbre", "velocidad"))),
    TRAMA(12, "trama", "Trama", "Módulos y cables", 48, PARES_TRAMA);

    /** Lo que se lee en la pantalla al mover una perilla que avanza por pasos, o null si es continua. */
    fun lectura(i: Int, v: Float): String? = when {
        this == COBRE && i < 16 && i % 4 == 0 -> "×" + RELACIONES[(v * 15).roundToInt()]
        this == COBRE && i == Co.CONEXION -> "${(v * 7).roundToInt() + 1}"
        this == PIXEL && i == Px.ARPEGIO -> tr(ARPEGIOS[(v * 7).roundToInt()])
        this == PIXEL && i < 3 -> "${(v * 255).roundToInt()}"
        this == CINTA && i == Ci.AFINAR -> ((v - .5f) * 48).roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
        this == CINTA && i == Ci.FINO -> ((v - .5f) * 200).roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "0" }
        this == CINTA && i == Ci.FILTRO -> tr(FILTROS[(v * 2).roundToInt()])
        this == CINTA && i == Ci.DESTINO -> tr(DESTINOS[(v * 2).roundToInt()])
        this == VERBO && i == Vb.BANDAS -> listOf("8", "12", "24")[(v * 2).roundToInt()]
        this == CINTA && i == Ci.MODO -> tr(MODOS[(v * 2).roundToInt()])
        else -> null
    }
}

class Perilla4(val nombre: String, val inicial: Float, val lectura: List<String>? = null)
class Efecto(val nombre: String, val bajada: String, val dibujo: String, vararg val perillas: Perilla4)
private infix fun String.a(v: Float) = Perilla4(this, v)
private val TIEMPOS = listOf("1/32", "1/16", "1/8T", "1/8", "1/8.", "1/4", "1/4.", "1/2")
/** El orden es el del motor, desde 1. Solo se agregan al final. */
val EFECTOS = listOf(
    Efecto("Compresor", "Más golpe y cuerpo", "M3 17L12 8l9-3", "Umbral" a .5f, "Cantidad" a .5f, "Ataque" a .5f, "Soltar" a .5f),
    Efecto("Distorsión", "Sonido sucio", "M2 15h4V5h5v10h5V5h6", "Cantidad" a .5f, "Tono" a .5f, Perilla4("Curva", 0f, listOf("Tubo", "Dura", "Fuzz", "Octava")), "Mezcla" a 1f),
    Efecto("Bits", "Sonido digital roto", "M2 16v-4h4V8h5V4h4v5h5v6h2", "Pérdida" a .45f, "Bits" a .5f, "Tono" a 1f, "Mezcla" a 1f),
    Efecto("Autofiltro", "Filtro que se mueve", "M2 8h9c5 0 4 10 9 10M17 4l4 2-4 3", "Ritmo" a .4f, "Barrido" a .5f, "Resonancia" a .72f, "Corte" a .82f),
    Efecto("Coro", "Ensancha el sonido", "M2 9c4-7 7-7 10 0s6 7 10 0M2 16c4-7 7-7 10 0s6 7 10 0", "Ritmo" a .4f, "Fondo" a .5f, "Anchura" a .5f, "Mezcla" a .5f),
    Efecto("Trémolo", "Sube y baja el volumen", "M3 11v2M7 8v8M12 4v16M17 8v8M21 11v2", "Ritmo" a .5f, "Fondo" a .6f, "Forma" a 0f, "Anchura" a .25f),
    Efecto("Flanger", "Avión que pasa", "M2 18C8 18 8 6 14 6s6 12 8 12M2 12c5 0 6-6 10-6", "Ritmo" a .25f, "Fondo" a .55f, "Repetición" a .8f, "Mezcla" a .6f),
    Efecto("Fases", "Ondas que se cruzan", "M2 12c3-8 7-8 10 0s7 8 10 0M2 12c3 8 7 8 10 0s7-8 10 0", "Ritmo" a .3f, "Fondo" a .6f, "Repetición" a .45f, "Mezcla" a .7f),
    Efecto("Retardo", "Eco a tiempo, de lado a lado", "M4 4v16M10 7v10M15 9v6M20 11v2", Perilla4("Tiempo", 4 / 7f, TIEMPOS), "Repetición" a .45f, "Tono" a .6f, "Mezcla" a .4f),
    Efecto("Sala", "Reverberación de una pieza", "M3 20V9l9-6 9 6v11zM9 20v-6h6v6", "Tamaño" a .45f, "Cola" a .5f, "Apagado" a .4f, "Mezcla" a .4f),
    Efecto("Limitador", "Fuerte sin pasarse", "M3 7h18M3 17l4-7h10l4 7", "Ganancia" a .4f, "Techo" a .8f, "Soltar" a .4f),
    Efecto("Ecualizador", "Realza o quita una zona", "M2 16c6 0 6-10 10-10s4 10 10 10", "Frecuencia" a .55f, "Ganancia" a .7f, "Ancho" a .5f, "Agudos" a .5f),
    Efecto("Octavador", "Suma octavas", "M8 4v12a3 3 0 1 1-2-2.800M17 8v12a3 3 0 1 1-2-2.800", "Abajo" a .6f, "Dos abajo" a 0f, "Arriba" a 0f, "Directo" a .8f),
    Efecto("Vibrato", "Tiembla la afinación", "M2 12c1.500-5 3-5 4.500 0s3 5 4.500 0 3-5 4.500 0 3 5 4.500 0", "Ritmo" a .65f, "Fondo" a .4f, "Anchura" a 0f),
    Efecto("Paneo", "Va de un lado al otro", "M3 12h18M7 8l-4 4 4 4M17 8l4 4-4 4", "Ritmo" a .35f, "Fondo" a .8f, "Forma" a 0f, "Centro" a .5f),
    Efecto("Filtro", "Cuatro filtros en uno", "M3 7h9c4 0 4 11 9 11", "Corte" a .6f, "Resonancia" a .4f, Perilla4("Tipo", 0f, listOf("Pasabajos", "Pasabanda", "Pasaaltos", "Muesca")), "Saturación" a 0f),
    Efecto("Cabina", "Amplificador de guitarra", "M4 3h16v18H4zM12 13m-4.500 0a4.500 4.500 0 1 0 9 0a4.500 4.500 0 1 0-9 0", "Tamaño" a .5f, "Brillo" a .5f, "Empuje" a .5f, "Mezcla" a 1f),
    Efecto("Vinilo", "Disco viejo", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4", "Polvo" a .5f, "Soplo" a .35f, "Vaivén" a .4f, "Edad" a .5f),
    Efecto("Peine", "Resuena en una nota", "M3 6h18M5 6v12M9 6v12M13 6v12M17 6v12M21 6v12", "Nota" a .4f, "Repetición" a .8f, "Apagado" a .25f, "Mezcla" a .5f),
    Efecto("Anillo", "Metálico y robótico", "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16M8 12c2-5 6 5 8 0", "Frecuencia" a .5f, "Barrido" a 0f, "Ritmo" a .4f, "Mezcla" a .6f),
    Efecto("Anchura", "Abre o cierra el estéreo", "M12 5v14M8 8l-5 4 5 4M16 8l5 4-5 4", "Ancho" a .65f, "Espejo" a .3f, "Graves al centro" a .4f),
    Efecto("Puerta", "Corta al ritmo", "M3 18V6h4v12h4V6h2v12h4V6h4v12", Perilla4("Dibujo", 0f, List(8) { "${it + 1}" }), Perilla4("Ritmo", 2 / 3f, listOf("1/8", "1/16", "1/32", "1/64")), "Suavidad" a .25f, "Fondo" a 1f),
    Efecto("Transitorios", "Golpe y cuerpo por separado", "M3 19L7 4l3 11 4-4 7 6", "Golpe" a .75f, "Cuerpo" a .5f, "Nivel" a .5f),
    Efecto("Pliegue", "Dobla la onda", "M2 12l4-7 3 9 3-5 3 5 3-9 4 7", "Cantidad" a .45f, "Simetría" a .5f, "Tono" a .75f, "Mezcla" a .8f))

private fun espacios(desde: Int) = (0..1).flatMap { k -> listOf("clase" to 0f, "a" to .5f, "b" to .5f, "c" to .5f, "d" to .5f, "encendido" to 1f).mapIndexed { i, (c, v) -> Par(desde + k * POR_EFECTO + i, "efecto${k + 1}_$c", "Efecto", v) } }

object Mezcla {
    val canal = pares(Triple("volumen", "Volumen", .75f), Triple("lado", "Lado", .5f), Triple("graves", "Graves", .5f), Triple("medios", "Medios", .5f), Triple("agudos", "Agudos", .5f),
        Triple("eco", "Eco", 0f), Triple("espacio", "Espacio", 0f), Triple("mudo", "Mudo", 0f), centrados = setOf("lado", "graves", "medios", "agudos"), desde = CANAL) + espacios(Ca.EFECTO) + Par(Ca.ANCHO, "anchura", "Anchura", .5f, true) +
        Par(Ca.BOMBEO, "bombeo", "Bombeo", 0f) + Par(Ca.VUELTA, "bombeo_vuelta", "Vuelta", .5f)
    val master = pares(Triple("eco_tiempo", "Tiempo", 4 / 7f), Triple("eco_repeticion", "Repetición", .4f), Triple("eco_apagado", "Apagado", .4f), Triple("eco_mezcla", "Mezcla", .7f),
        Triple("espacio_tamano", "Tamaño", .45f), Triple("espacio_distancia", "Distancia", .15f), Triple("espacio_apagado", "Apagado", .4f), Triple("espacio_mezcla", "Mezcla", .7f), Triple("volumen", "Volumen", .8f)) + espacios(Ma.EFECTO) +
        // De fábrica no hacen nada: las canciones de antes suenan igual.
        pares(Triple("eq_graves", "Graves", .5f), Triple("eq_medios", "Medios", .5f), Triple("eq_frecuencia", "Centro", .5f), Triple("eq_agudos", "Agudos", .5f),
            Triple("limitador_fuerza", "Empuje", 0f), Triple("limitador_techo", "Techo", 1f), Triple("limitador_soltar", "Soltar", .4f), Triple("limitador", "Limitador", 0f), centrados = setOf("eq_graves", "eq_medios", "eq_agudos"), desde = Ma.GRAVES)
    /** Con lo que parte un proyecto nuevo: el limitador encendido, suave. */
    val masterNuevo = master.map { when (it.i) { Ma.LIMITADOR -> 1f; Ma.FUERZA -> .2f; Ma.TECHO -> .97f; else -> it.inicial } }
}

/** El final de la canción resuelto con un botón: pone el ecualizador y el limitador del máster. */
class UnToque(val nombre: String, graves: Float, medios: Float, agudos: Float, empuje: Float, soltar: Float = .4f) {
    val valores = mapOf(Ma.GRAVES to graves, Ma.MEDIOS to medios, Ma.FRECUENCIA to .5f, Ma.AGUDOS to agudos, Ma.FUERZA to empuje, Ma.TECHO to .97f, Ma.SOLTAR to soltar, Ma.LIMITADOR to 1f)
    companion object {
        val lista = listOf(UnToque("Limpio", .5f, .5f, .5f, .2f), UnToque("Cálido", .57f, .5f, .44f, .28f), UnToque("Brillante", .5f, .47f, .59f, .28f),
            UnToque("Más graves", .62f, .47f, .52f, .3f), UnToque("Fuerte", .54f, .5f, .54f, .5f, .3f))
    }
}

/** La letra con que parte Verbo. */
const val LETRA = "Aurora, luz de la mañana"

data class Nota(val id: Int, val inicio: Float, val altura: Int, val largo: Float, val fuerza: Float, val elegida: Boolean = false,
    /** Probabilidad de que suene en cada vuelta: 1 es siempre. */
    val suerte: Float = 1f)

/** Cuántos números lleva cada nota al motor: inicio, largo, altura, fuerza y probabilidad. */
const val POR_NOTA = 5

/** Un punto de automatización: desde ese paso, ese valor. */
data class Punto(val paso: Float, val valor: Float)

data class Patron(val compases: Int = 1, val notas: List<Nota> = emptyList(), val curvas: Map<Int, List<Punto>> = emptyMap(),
    /** En Verbo, la letra propia de este patrón. Sin ella canta la de la máquina. */
    val letra: String? = null,
    /** Lo pone el proyecto, según su compás. */
    val porCompas: Int = 16) {
    val pasos get() = compases * porCompas
    val vacio get() = notas.isEmpty() && curvas.isEmpty()
    /** Une con rectas los puntos cercanos y sostiene el valor entre los lejanos. */
    fun puntos(emitir: (paso: Float, p: Int, v: Float) -> Unit) = curvas.forEach { (i, l0) ->
        val l = l0.filter { it.paso < pasos }
        if (l.isEmpty()) return@forEach
        var antes = -1f
        fun va(t: Float, v: Float) { if (v != antes) { emitir(t, i, v); antes = v } }
        va(0f, l[0].valor)
        l.forEachIndexed { k, a ->
            va(a.paso, a.valor)
            val b = l.getOrNull(k + 1) ?: return@forEachIndexed
            val d = b.paso - a.paso
            if (d <= 2.01f) { var t = .125f; while (t < d) { va(a.paso + t, a.valor + (b.valor - a.valor) * t / d); t += .125f } }
        }
    }
    val visibles get() = notas.filter { it.inicio < pasos }
}

/** Un trozo de la canción. Si es más largo que su patrón, el patrón se repite. [desde] es en qué compás del patrón parte, cuando es lo que quedó de un trozo cortado. */
data class Clip(val id: Int, val inicio: Int, val largo: Int, val patron: String, val elegido: Boolean = false, val desde: Int = 0) { val fin get() = inicio + largo }

data class Pista(
    val id: Int, val tipo: Tipo, val nombre: String = tipo.nombre, val valores: List<Float> = iniciales(tipo), val preset: String = Fabrica.de(tipo)[0].nombre,
    val patrones: Map<String, Patron> = emptyMap(), val actual: String = "A1", val octava: Int = tipo.octava, val clips: List<Clip> = emptyList(), val solo: Boolean = false,
    /** Solo en Píxel: lo que suena. */
    val formulas: Pair<String, String>? = Fabrica.de(tipo)[0].formulas,
    /** En Cinta, siempre. En Pulso, si algún golpe usa una grabación. */
    val grabaciones: Grabaciones? = Fabrica.de(tipo)[0].grabaciones,
    /** Solo en Verbo: lo que cantan los patrones que no tienen su propia letra. */
    val letra: String = if (tipo == Tipo.VERBO) tr(LETRA) else "",
    /** Solo en Trama. */
    val montaje: Montaje? = Fabrica.de(tipo)[0].montaje,
    val porCompas: Int = 16
) {
    fun letraDe(k: String) = patrones[k]?.letra ?: letra
    val mudo get() = valores[Ca.MUDO] > .5f
    val patron get() = patrones[actual] ?: Patron(porCompas = porCompas)
    /** Las baterías no siguen la escala: cada tecla es un golpe. */
    /** Los nombres de sus ocho golpes, si es Pulso. */
    val golpes get() = JUEGOS[grabaciones?.instrumento] ?: GOLPES
    val esBateria get() = tipo == Tipo.PULSO || grabaciones?.instrumento == "bateria"
    fun lleno(k: String) = patrones[k]?.vacio == false
    val automatizados get() = patrones.values.flatMapTo(HashSet()) { it.curvas.keys }
    fun con(p: Int, v: Float) = copy(valores = valores.toMutableList().also { it[p] = v })
    fun con(m: Map<Int, Float>) = copy(valores = valores.toMutableList().also { l -> m.forEach { (p, v) -> l[p] = v } })

    companion object {
        fun iniciales(t: Tipo) = MutableList(PARAMS) { 0f }.also { l -> t.params.forEach { l[it.i] = if (t == Tipo.TRAMA) Montajes.todos[0].valor(it) else it.inicial }; Mezcla.canal.forEach { l[it.i] = it.inicial } }.toList()
    }
}

data class Proyecto(
    val nombre: String = "", val pistas: List<Pista> = emptyList(), val sel: Int = 0, val master: List<Float> = Mezcla.master.map { it.inicial },
    val tempo: Int = 124, val shuffle: Float = 0f, val shuffle16: Boolean = true,
    val cancion: Boolean = false, val repetir: Boolean = false, val zona: Pair<Int, Int>? = null,
    /** Cuántas negras tiene cada compás. Vale para toda la canción. */
    val pulsos: Int = 4,
    /** Las partes de la canción, en orden y sin montarse. */
    val secciones: List<Seccion> = emptyList(),
    /** La escala en que se toca, desde 0 por Do. Sin escala, se tocan todas las notas. */
    val raiz: Int = 0, val escala: Int = 0
) {
    val porCompas get() = pulsos * 4
    val mascara get() = Escalas.mascara(raiz, escala)
    /** Cada patrón sabe cuánto dura un compás: aquí quedan todos de acuerdo con el proyecto. */
    fun medido(): Proyecto {
        val n = porCompas
        if (pistas.all { q -> q.porCompas == n && q.patrones.values.all { it.porCompas == n } }) return this
        return copy(pistas = pistas.map { q -> if (q.porCompas == n && q.patrones.values.all { it.porCompas == n }) q else q.copy(porCompas = n, patrones = q.patrones.mapValues { if (it.value.porCompas == n) it.value else it.value.copy(porCompas = n) }) })
    }
    val pista get() = pistas.find { it.id == sel } ?: pistas.first()
    val compases get() = pistas.maxOfOrNull { p -> p.clips.maxOfOrNull { it.fin } ?: 0 } ?: 0
    fun cambiar(id: Int, f: (Pista) -> Pista) = copy(pistas = pistas.map { if (it.id == id) f(it) else it })

    /** Todas las notas de una pista a lo largo de la canción, para el motor. */
    fun corrido(p: Pista, canto: Canto? = null, silabas: ArrayList<Int>? = null): FloatArray {
        val k = porCompas; val total = compases * k.toFloat()
        val l = ArrayList<Float>()
        for (c in p.clips) {
            val pt = p.patrones[c.patron] ?: continue
            var d = c.inicio - c.desde % pt.compases; val dicen = canto?.silabas(c.patron, pt.visibles)
            while (d < c.fin) {
                pt.visibles.forEachIndexed { i, n ->
                    val t = d * k + n.inicio
                    if (t >= c.inicio * k && t < c.fin * k) { l += t; l += minOf(n.largo, total - t); l += n.altura.toFloat(); l += n.fuerza; l += n.suerte; if (dicen != null) silabas?.add(dicen[i]) }
                }
                d += pt.compases
            }
        }
        return l.toFloatArray()
    }

    /** La automatización de toda la canción. Al terminar un trozo, cada perilla vuelve a lo elegido. */
    fun corridoPuntos(p: Pista): FloatArray {
        if (p.patrones.values.all { it.curvas.isEmpty() }) return FloatArray(0)
        val l = ArrayList<Float>(); val k = porCompas
        for (c in p.clips.sortedBy { it.inicio }) {
            val pt = p.patrones[c.patron]?.takeIf { it.curvas.isNotEmpty() } ?: continue
            var d = c.inicio - c.desde % pt.compases; val a = c.inicio * k.toFloat(); val z = c.fin * k
            // Lo último que dijo cada curva antes de donde parte el trozo es con lo que empieza.
            val antes = LinkedHashMap<Int, Float>()
            if (d < c.inicio) { pt.puntos { t, i, v -> if (d * k + t <= a) antes[i] = v }; antes.forEach { (i, v) -> l += a; l += i.toFloat(); l += v } }
            while (d < c.fin) { pt.puntos { t, i, v -> val x = d * k + t; if (x < z && (x > a || (x == a && i !in antes))) { l += x; l += i.toFloat(); l += v } }; d += pt.compases }
            pt.curvas.keys.forEach { l += z.toFloat(); l += it.toFloat(); l += p.valores[it] }
        }
        return l.toFloatArray()
    }

    /** Agrega [n] compases vacíos antes de [a]. Los trozos que pasaban por ahí se parten y siguen después, donde iban. */
    fun insertar(a: Int, n: Int, id: () -> Int) = copy(secciones = secciones.map { if (it.inicio >= a) it.copy(inicio = it.inicio + n) else if (it.fin > a) it.copy(largo = it.largo + n) else it }, pistas = pistas.map { q -> if (q.clips.none { it.fin > a }) q else q.copy(clips = q.clips.flatMap { c ->
        if (c.fin <= a) listOf(c) else if (c.inicio >= a) listOf(c.copy(inicio = c.inicio + n)) else listOf(c.copy(largo = a - c.inicio), c.copy(id = id(), inicio = a + n, largo = c.fin - a, desde = c.desde + a - c.inicio))
    }) })
    /** Quita los compases de [a] a [b] y acerca lo que sigue. Las dos partes de un mismo trozo se vuelven a unir si calzan. */
    fun recortar(a: Int, b: Int, id: () -> Int) = copy(secciones = secciones.mapNotNull { s -> (s.largo - (minOf(b, s.fin) - maxOf(a, s.inicio)).coerceAtLeast(0)).takeIf { it > 0 }?.let { s.copy(inicio = if (s.inicio >= b) s.inicio - (b - a) else minOf(s.inicio, a), largo = it) } }, pistas = pistas.map { q -> if (q.clips.none { it.fin > a }) q else {
        val l = q.clips.flatMap { c ->
            if (c.fin <= a) listOf(c) else if (c.inicio >= b) listOf(c.copy(inicio = c.inicio - (b - a))) else buildList {
                if (c.inicio < a) add(c.copy(largo = a - c.inicio))
                if (c.fin > b) add(c.copy(id = if (c.inicio < a) id() else c.id, inicio = a, largo = c.fin - b, desde = c.desde + maxOf(0, b - c.inicio)))
            }
        }
        val x = l.find { it.fin == a }; val y = l.find { it.inicio == a }; val m = x?.let { q.patrones[it.patron]?.compases } ?: 1
        q.copy(clips = if (x != null && y != null && x.patron == y.patron && (x.desde + x.largo - y.desde) % m == 0) l - y - x + x.copy(largo = x.largo + y.largo) else l)
    } })

    /** Solo una máquina, sin lo que Máster le hace a la mezcla. Las demás quedan calladas para que la canción dure lo mismo. */
    fun sola(id: Int) = copy(repetir = false, pistas = pistas.map { q ->
        if (q.id == id) q.copy(solo = false).con(Ca.MUDO, 0f)
        // Si baja con el bombo, la batería sigue marcándolo, pero sin oírse.
        else if (q.tipo == Tipo.PULSO && suena(q) && (pistas.find { it.id == id }?.valores?.get(Ca.BOMBEO) ?: 0f) > 0f) q.copy(solo = false, grabaciones = null, patrones = q.patrones.mapValues { it.value.copy(curvas = emptyMap()) }).con(mapOf(Ca.VOLUMEN to 0f, Ca.MUDO to 0f))
        else q.copy(solo = false, patrones = emptyMap(), grabaciones = null) },
        master = master.mapIndexed { i, v -> when (i) { Ma.EFECTO + 5, Ma.EFECTO + POR_EFECTO + 5, Ma.LIMITADOR -> 0f; Ma.GRAVES, Ma.MEDIOS, Ma.AGUDOS -> .5f; else -> v } })
    /** Las que se oyen. */
    val audibles get() = pistas.filter(::suena)
    val haySolo get() = pistas.any { it.solo }
    /** Con alguna en Solo suenan todas esas, aunque estuvieran en silencio, y ninguna más. */
    fun suena(q: Pista) = if (haySolo) q.solo else !q.mudo

    /** Lo que se escribe en un archivo: la canción o, si se pide, el patrón que está puesto. */
    fun paraArchivo(patron: Boolean): Proyecto {
        if (!patron && compases > 0) return copy(cancion = true)
        val n = pistas.maxOf { it.patron.compases }.let { if (it < 4) 4 else it }
        return copy(cancion = true, zona = null, repetir = false, pistas = pistas.map { it.copy(clips = listOf(Clip(0, 0, n, it.actual))) })
    }
}

data class Preset(val tipo: Tipo, val nombre: String, val valores: Map<Int, Float>, val formulas: Pair<String, String>? = null, val grabaciones: Grabaciones? = null, val letra: String? = null, val montaje: Montaje? = null) {
    fun valor(p: Par) = valores[p.i] ?: p.inicial
    fun todos() = tipo.params.associate { it.i to valor(it) }
}

/** La canción de muestra con la que se abre la app por primera vez. */
fun muestra(id: () -> Int): Proyecto {
    fun p(t: String, golpes: Boolean = false) = Patron(1, t.split(' ').map { n -> val (i, a, l, f) = n.split(','); Nota(id(), i.toFloat(), if (golpes) NOTAS_PULSO[a.toInt()] else a.toInt(), l.toFloat(), f.toFloat()) })
    fun c(vararg t: Pair<IntRange, String>) = t.map { (r, k) -> Clip(id(), r.first, r.last - r.first + 1, k) }
    return Proyecto("Viento sur", listOf(
        Pista(0, Tipo.ACIDA, patrones = mapOf(
            "A1" to p("0,36,1,1 2,36,1,.7 3,46,1,.7 5,36,1.5,.7 6,39,2,1 8,36,1,.7 10,43,1,.8 11,36,1,1 13,41,1.5,.7 14,46,1,.8 15,39,1,.7"),
            "A2" to p("0,36,3,1 4,36,1,.7 6,43,1.5,.8 7,46,1,1 8,39,2,.8 11,36,1,.7 12,41,2.5,.9 14,43,1,.7 15,46,1,1")),
            clips = c(4..6 to "A1", 7..7 to "A2", 8..10 to "A1", 11..11 to "A2", 12..13 to "A1")).con(Ca.ECO, .3f),
        Pista(1, Tipo.PULSO, patrones = mapOf(
            "A1" to p("0,0,1,1 4,0,1,.9 8,0,1,1 12,0,1,.9 4,2,1,.8 12,2,1,.9 3,4,1,.5 7,4,1,.5 11,4,1,.5 15,4,1,.6 2,5,1,.7 6,5,1,.7 10,5,1,.7 14,5,1,.7 7,3,1,.6 10,3,1,.6", true),
            "A2" to p("0,0,1,1 4,0,1,.9 8,0,1,1 12,0,1,.9 4,1,1,.9 12,1,1,1 15,1,1,.5 2,5,1,.7 6,5,1,.7 10,5,1,.7 14,5,1,.7 13,6,1,.7 14,6,1,.8 3,7,1,.5", true)),
            clips = c(2..6 to "A1", 7..7 to "A2", 8..11 to "A1", 12..13 to "A2")).con(Ca.ESPACIO, .22f),
        Pista(2, Tipo.PRISMA, patrones = mapOf(
            "A1" to p("3,67,1,.8 6,70,1,.8 9,63,1,.7 12,65,1,.8 14,67,1,.9"),
            "A2" to p("0,60,1,.8 2,63,1,.7 4,67,1,.8 6,70,1,.9 8,67,1,.7 10,63,1,.7 12,65,1,.8 14,63,1,.7")),
            clips = c(6..7 to "A1", 8..9 to "A2", 12..13 to "A1")).con(mapOf(Ca.ECO to .45f, Ca.ESPACIO to .4f, Ca.EFECTO to .05f)),
        Pista(3, Tipo.VELO, patrones = mapOf(
            "A1" to p("0,60,8,.8 0,63,8,.8 0,67,8,.8 8,63,8,.8 8,67,8,.8 8,70,8,.8"),
            "A2" to p("0,60,8,.8 0,63,8,.8 0,68,8,.8 8,62,8,.8 8,65,8,.8 8,70,8,.8")),
            clips = c(0..3 to "A1", 8..9 to "A1", 10..11 to "A2", 12..13 to "A1")).con(mapOf(Ca.ESPACIO to .5f, Ca.VOLUMEN to .62f))
    ))
}
