package cl.kadmiel.auroralab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Un color separado en luz (0 a 1) y dos ejes de tinte, donde la misma distancia se ve igual de grande (OKLab). */
class Lab(val l: Float, val a: Float, val b: Float) {
    val croma get() = hypot(a, b)
    /** En grados. */
    val tinte get() = (atan2(b, a) * 180f / PI.toFloat() + 360f) % 360f
    fun hacia(o: Lab, t: Float) = Lab(l + (o.l - l) * t, a + (o.a - a) * t, b + (o.b - b) * t)
    fun conLuz(x: Float) = Lab(x.coerceIn(0f, 1f), a, b)
    fun conCroma(x: Float) = croma.let { if (it < 1e-4f) this else Lab(l, a * x / it, b * x / it) }

    /** Como 0xRRGGBB. Si no cabe en la pantalla pierde tinte, no luz. */
    fun rgb(): Int {
        var c = this
        repeat(12) { c.lineal().let { x -> if (x.all { it in -.002f..1.002f }) return junta(x) }; c = Lab(c.l, c.a * .88f, c.b * .88f) }
        return junta(c.lineal())
    }
    private fun lineal(): FloatArray {
        val x = (l + .3963377774f * a + .2158037573f * b).let { it * it * it }; val y = (l - .1055613458f * a - .0638541728f * b).let { it * it * it }; val z = (l - .0894841775f * a - 1.2914855480f * b).let { it * it * it }
        return floatArrayOf(4.0767416621f * x - 3.3077115913f * y + .2309699292f * z, -1.2684380046f * x + 2.6097574011f * y - .3413193965f * z, -.0041960863f * x - .7034186147f * y + 1.7076147010f * z)
    }

    companion object {
        fun tono(l: Float, croma: Float, grados: Float) = (grados * PI.toFloat() / 180f).let { Lab(l, croma * cos(it), croma * sin(it)) }
        private fun canal(rgb: Int, s: Int) = ((rgb shr s) and 255) / 255f
        private fun abre(c: Float) = if (c <= .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)
        private fun cierra(c: Float) = c.coerceIn(0f, 1f).let { if (it <= .0031308f) it * 12.92f else 1.055f * it.pow(1 / 2.4f) - .055f }
        private fun junta(x: FloatArray) = x.fold(0) { n, c -> (n shl 8) or (cierra(c) * 255).roundToInt() }
        fun de(rgb: Int): Lab {
            val r = abre(canal(rgb, 16)); val g = abre(canal(rgb, 8)); val b = abre(canal(rgb, 0))
            val x = cbrt(.4122214708f * r + .5363325363f * g + .0514459929f * b); val y = cbrt(.2119034982f * r + .6806995451f * g + .1073969566f * b); val z = cbrt(.0883024619f * r + .2817188376f * g + .6299787005f * b)
            return Lab(.2104542553f * x + .7936177850f * y - .0040720468f * z, 1.9779984951f * x - 2.4285922050f * y + .4505937099f * z, .0259040371f * x + .7827717662f * y - .8086757660f * z)
        }
        private fun brillo(rgb: Int) = .2126f * abre(canal(rgb, 16)) + .7152f * abre(canal(rgb, 8)) + .0722f * abre(canal(rgb, 0))
        /** Cuánto se distinguen dos colores: 1 es nada y 21 es negro sobre blanco. Un texto cómodo pide 4,5. */
        fun contraste(a: Int, b: Int): Float { val x = brillo(a); val y = brillo(b); return (max(x, y) + .05f) / (min(x, y) + .05f) }

        /** Matiz de 0 a 360, saturación y brillo, como en los selectores de color. */
        fun hsv(rgb: Int): FloatArray {
            val r = canal(rgb, 16); val g = canal(rgb, 8); val b = canal(rgb, 0); val m = max(r, max(g, b)); val d = m - min(r, min(g, b))
            val h = if (d == 0f) 0f else if (m == r) ((g - b) / d + 6) % 6 else if (m == g) (b - r) / d + 2 else (r - g) / d + 4
            return floatArrayOf(h * 60, if (m == 0f) 0f else d / m, m)
        }
        fun deHsv(h: Float, s: Float, v: Float): Int = listOf(5, 3, 1).fold(0) { n, k -> val x = (k + h / 60) % 6; (n shl 8) or ((v - v * s * min(x, 4 - x).coerceIn(0f, 1f)) * 255).roundToInt().coerceIn(0, 255) }
        fun hex(rgb: Int) = "#" + (rgb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
        fun deHex(t: String?): Int? = t?.trim()?.removePrefix("#")?.takeIf { it.length == 6 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }?.toInt(16)
    }
}

/** Los cinco colores que se eligen, como 0xRRGGBB, el estilo de las perillas y, si tiene, la foto de fondo. */
data class Skin(
    val id: String, val nombre: String, val fondo: Int, val panel: Int, val acento: Int, val acento2: Int, val texto: Int,
    /** 0 luces, 1 aguja, 2 anillo, 3 plano. */
    val perillas: Int = 0,
    /** El archivo de la foto, o vacío. */
    val imagen: String = "",
    /** Cuánto la tapa el color de fondo, y cuánto se desenfoca. */
    val sombra: Float = .42f, val desenfoque: Float = .08f
) {
    val propia get() = id.startsWith(PROPIA)
    val clara get() = Lab.de(fondo).l > Lab.de(texto).l
    val colores get() = listOf(fondo, panel, acento, acento2, texto)
    fun con(i: Int, c: Int) = when (i) { 0 -> copy(fondo = c); 1 -> copy(panel = c); 2 -> copy(acento = c); 3 -> copy(acento2 = c); else -> copy(texto = c) }

    /** Los colores que no se alcanzan a leer: 2 acento, 3 segundo acento, 4 texto. */
    fun ilegibles() = listOf(4 to TEXTO, 2 to ACENTO, 3 to ACENTO).filter { (i, k) -> !seLee(colores[i], k) }.map { it.first }
    private fun seLee(c: Int, k: Float) = Lab.contraste(c, fondo) >= k && Lab.contraste(c, panel) >= k
    /** La misma skin, con la luz de esos colores corrida lo justo para que se lean. */
    fun legible(): Skin {
        var s = this
        // Con fondo y paneles muy distintos no hay color que se lea en los dos: los paneles se acercan al fondo.
        // Y sobre un gris medio no se lee ni el blanco: el fondo se aleja un poco de la mitad.
        val oscura = Lab.de(fondo).l < .6f; val f = Lab.de(fondo).let { if (ilegibles().isEmpty()) it else it.conLuz(if (oscura) min(it.l, .46f) else max(it.l, .8f)) }; val p = Lab.de(panel)
        if (f.l != Lab.de(fondo).l) s = s.copy(fondo = f.rgb())
        if (ilegibles().isNotEmpty() && (abs(p.l - f.l) > .22f || if (oscura) p.l > .5f else p.l < .78f)) s = s.copy(panel = p.conLuz(if (oscura) min(f.l + .11f, .5f) else max(f.l - .05f, .8f)).rgb())
        for ((i, k) in listOf(4 to TEXTO, 2 to ACENTO, 3 to ACENTO)) {
            var c = Lab.de(s.colores[i]); var n = 0
            while (!s.seLee(s.colores[i], k) && n++ < 60) { c = c.conLuz(c.l + if (oscura) .02f else -.02f); s = s.con(i, c.rgb()) }
        }
        return s
    }

    companion object {
        const val PROPIA = "mia-"
        const val TEXTO = 4.5f; const val ACENTO = 3f
        val PERILLAS = listOf("Luces", "Aguja", "Anillo", "Plano")
        val COLORES = listOf("Color de fondo", "Paneles", "Acento", "Segundo acento", "Texto")
        val AURORA = Skin("aurora", "Aurora", 0x0A0817, 0x1D1940, 0x2DD4BF, 0xA855F7, 0xE9FFFB)
        val fabrica = listOf(
            AURORA,
            Skin("carbon", "Carbón", 0x121314, 0x232527, 0xFFB338, 0xE9824A, 0xF6F4EF),
            Skin("papel", "Papel", 0xF3EFE6, 0xFFFDF8, 0x0B7F74, 0xB34E16, 0x26231E),
            Skin("brasa", "Brasa", 0x1C0A08, 0x35130F, 0xFF8A4C, 0xFF5E4F, 0xFFF1E6),
            Skin("bosque", "Bosque", 0x0B1A14, 0x16302A, 0xB7E05A, 0x4FBE72, 0xF2FBEF),
            Skin("oceano", "Océano", 0x061A2E, 0x0D2F4C, 0xFF8E72, 0x45A9E8, 0xF0FAFF),
            Skin("neon", "Neón", 0x0B0610, 0x1E0D2A, 0xC6FF3D, 0xFF3DC8, 0xFFFFFF),
            Skin("cerezo", "Cerezo", 0xFBEBEF, 0xFFF8FA, 0xC1306C, 0x8450C0, 0x3A1926),
            Skin("contraste", "Contraste", 0x000000, 0x161616, 0xFFE600, 0xFFFFFF, 0xFFFFFF))

        /** Una skin con los colores de una foto. [pixeles] son 0xAARRGGBB, y basta una versión muy chica. */
        fun deFoto(pixeles: IntArray, base: Skin): Skin {
            val x = pixeles.map { Lab.de(it and 0xFFFFFF) }.ifEmpty { return base }
            // Grupos de colores parecidos: parte de los que más se alejan entre sí y se ajusta unas vueltas.
            val media = Lab(x.map { it.l }.average().toFloat(), x.map { it.a }.average().toFloat(), x.map { it.b }.average().toFloat())
            fun d(p: Lab, q: Lab) = (p.l - q.l).let { it * it * .35f } + (p.a - q.a).let { it * it } + (p.b - q.b).let { it * it }
            val c = arrayListOf(x.maxBy { d(it, media) }); while (c.size < 6) c += x.maxBy { p -> c.minOf { d(p, it) } }
            var peso = IntArray(6)
            repeat(8) {
                val s = Array(6) { FloatArray(3) }; peso = IntArray(6)
                for (p in x) { val i = c.indices.minBy { d(p, c[it]) }; s[i][0] += p.l; s[i][1] += p.a; s[i][2] += p.b; peso[i]++ }
                for (i in 0 until 6) if (peso[i] > 0) c[i] = Lab(s[i][0] / peso[i], s[i][1] / peso[i], s[i][2] / peso[i])
            }
            val oscura = media.l < .68f
            // El tinte de fondo lo pone lo que más se ve. Los acentos, lo más vivo, y que no se parezcan entre sí.
            val f = c.indices.maxBy { peso[it] * (.4f + min(c[it].croma, .1f) * 6) }.let { c[it] }
            val vivos = c.indices.filter { peso[it] > x.size / 200 }.sortedByDescending { c[it].croma * (1 + min(peso[it].toFloat() / x.size, .2f)) }.map { c[it] }
            val a = vivos.firstOrNull() ?: f
            val b = vivos.drop(1).firstOrNull { v -> v.croma > .035f && abs(((v.tinte - a.tinte + 540) % 360) - 180) > 28 }
            fun acento(v: Lab) = v.conCroma(max(v.croma, .12f)).conLuz(if (oscura) v.l.coerceIn(.72f, .86f) else v.l.coerceIn(.45f, .55f)).rgb()
            val t = min(f.croma, .045f)
            return base.copy(fondo = f.conCroma(t).conLuz(if (oscura) .17f else .95f).rgb(), panel = f.conCroma(t * 1.2f).conLuz(if (oscura) .27f else .985f).rgb(), acento = acento(a),
                acento2 = acento(b ?: Lab.tono(a.l, max(a.croma, .1f), a.tinte + 60)), texto = f.conCroma(min(t, .015f)).conLuz(if (oscura) .97f else .24f).rgb()).legible()
        }
    }
}

/**
 * Pasa los colores con que está dibujada la app, que son los de Aurora, a los de una skin.
 * Lo apagado sigue la escala que va del fondo al texto, y lo vivo gira alrededor del acento: así
 * cada máquina conserva un color propio y todas combinan.
 */
class Tinte(val skin: Skin) {
    private val igual = skin.colores == Skin.AURORA.colores
    val clara = skin.clara
    private val f = Lab.de(skin.fondo); private val p = Lab.de(skin.panel); private val x = Lab.de(skin.texto); private val ac = Lab.de(skin.acento)
    private val escala = run {
        val borde = p.hacia(x, .2f).let { it.conCroma(max(it.croma, p.croma * 1.25f)) }; val medio = p.hacia(x, .62f).let { it.conCroma(max(it.croma, p.croma * .9f)) }
        listOf(if (clara) f.conLuz(f.l - .035f) else f.conLuz(f.l * .55f), f, p, borde, medio, x)
    }
    /** El piano no se da vuelta: con una skin clara, las teclas blancas siguen siendo blancas. */
    private val piano = if (!clara) escala else p.conLuz(max(p.l, .97f)).let { b -> listOf(x.conLuz(x.l * .85f), x, x.hacia(b, .08f), x.hacia(b, .22f), x.hacia(b, .86f), b) }
    private val hechos = HashMap<Int, Int>(); private val teclas = HashMap<Int, Int>()

    private fun en(e: List<Lab>, l: Float): Lab { var i = 0; while (i < LUCES.size - 2 && l > LUCES[i + 1]) i++; return e[i].hacia(e[i + 1], ((l - LUCES[i]) / (LUCES[i + 1] - LUCES[i])).coerceIn(0f, 1f)) }
    private val ac2 = Lab.de(skin.acento2)
    private val fuerza = (ac.croma / ACIDA.croma).coerceIn(.45f, 1.1f); private val fuerza2 = (ac2.croma / PULSO.croma).coerceIn(.45f, 1f)
    private fun vuelta(de: Float, a: Float) = (a - de + 540) % 360 - 180
    /** Hacia dónde queda el segundo acento. Si es un gris, se inventa un color opuesto. */
    private val lejos = if (ac.croma < .03f || ac2.croma > .03f) vuelta(ac.tinte, ac2.tinte) else 150f

    /**
     * Las máquinas dan la vuelta entre los dos acentos: Ácida queda en el primero y Pulso en el segundo. Las que van de una a
     * otra pasan por un lado y las que vuelven por el otro, así no se repiten aunque los acentos se parezcan.
     */
    private fun vivo(c: Lab): Lab {
        val d = (c.tinte - ACIDA.tinte + 360) % 360; val pulso = (PULSO.tinte - ACIDA.tinte + 360) % 360
        val ida = d <= pulso; val t = if (ida) d / pulso else (360 - d) / (360 - pulso); val lado = if (ida != (lejos < 0)) 1 else -1
        val h = (ac.tinte + lejos * t + lado * (30 - minOf(abs(lejos), 90f) / 6) * sin(PI.toFloat() * t) + 720) % 360
        // Un amarillo apagado se ve verde oliva: ahí va más claro.
        val l = if (clara) (c.l - .22f).coerceIn(.42f, .56f) else max(c.l.coerceIn(.66f, .9f), .84f - abs(vuelta(105f, h)) / 160)
        return Lab.tono(l, c.croma * (fuerza + (fuerza2 - fuerza) * t), h)
    }
    private fun pasa(argb: Int): Int {
        val c = Lab.de(argb and 0xFFFFFF)
        return (argb and -0x1000000) or (if (c.croma > .09f && c.l > (if (abs(vuelta(NEUTRO, c.tinte)) < 14) .62f else .5f)) vivo(c) else en(escala, c.l).tenida(c)).rgb()
    }
    /** Lo oscuro de otro color lo conserva apenas. El índigo de Aurora es su neutro: pasa a ser el de la skin. */
    private fun Lab.tenida(c: Lab): Lab {
        val otro = ((abs(vuelta(NEUTRO, c.tinte)) - 10) / 14).coerceIn(0f, 1f); if (c.croma < .03f || c.l > .5f || otro == 0f) return this
        val v = vivo(c.conLuz(.7f)); return hacia(Lab.tono(l, max(croma, c.croma * .8f), v.tinte), otro * if (clara) .4f else .5f)
    }
    /** Cualquier color de la interfaz, como 0xAARRGGBB. */
    fun pinta(argb: Int): Int = if (igual) argb else hechos.getOrPut(argb) { pasa(argb) }
    /** El color de una máquina: siempre gira, aunque el suyo sea pálido. */
    fun maquina(argb: Int): Int = if (igual) argb else -0x1000000 or vivo(Lab.de(argb and 0xFFFFFF).let { it.conCroma(max(it.croma, .055f)) }).rgb()
    fun tecla(argb: Int): Int = if (igual) argb else teclas.getOrPut(argb) { (argb and -0x1000000) or en(piano, Lab.de(argb and 0xFFFFFF).l).rgb() }

    private fun fijo(aurora: Int, otro: () -> Lab) = -0x1000000 or if (igual) aurora else otro().rgb()
    val fondo = fijo(0x040309) { escala[0] }
    val riel = pinta(0xFF0A0817.toInt())
    val tecla = fijo(0x1D1940) { f.hacia(p, .85f) }
    val activo = fijo(0x3A3374) { escala[3] }
    val claro = fijo(0xE9FFFB) { x }
    val lila = fijo(0xCFCBF1) { x.hacia(escala[4], .4f) }
    val apagado = fijo(0x9A93C7) { escala[4] }
    val acida = fijo(0x2DD4BF) { ac }
    val calipso = fijo(0x7FF0E0) { if (clara) ac else ac.conLuz(min(ac.l + .06f, max(ac.l, .93f))).let { it.conCroma(it.croma * .88f) } }
    val rotulo = fijo(0xA9F5EA) { ac.hacia(x, if (clara) .4f else .5f) }
    val violeta = fijo(0xA855F7) { Lab.de(skin.acento2) }
    val fucsia = fijo(0xE667DC) { Lab.de(skin.acento2) }
    val indigo = fijo(0x7C86FF) { ac.hacia(Lab.de(skin.acento2), .5f) }
    val rojo = fijo(0xFF5C7A) { if (clara) Lab.de(0xD6284B) else Lab.de(0xFF5C7A) }
    /** Lo que se mueve solo y el cabezal: ámbar, o celeste si el acento ya es de ese color. */
    val ambar = fijo(0xFFB45C) { val cerca = ac.croma > .05f && abs(((ac.tinte - 68 + 540) % 360) - 180) < 38; if (cerca) Lab.de(if (clara) 0x1C74B8 else 0x7CCBFF) else Lab.de(if (clara) 0xB36200 else 0xFFB45C) }

    private companion object {
        /** La luz que tienen, en Aurora, los seis escalones de la escala. */
        val LUCES = floatArrayOf(.1f, .155f, .245f, .37f, .68f, .98f)
        val ACIDA = Lab.de(0x2DD4BF); val PULSO = Lab.de(0xA855F7); val NEUTRO = Lab.de(0x2C2660).tinte
    }
}
