package cl.kadmiel.auroralab

/**
 * Canciones de ejemplo, escritas para AuroraLab con sus propios estilos y sonidos: una introducción, un verso, un
 * estribillo y un final, para abrirlas y ver cómo se arma una.
 */
class Ejemplo(val nombre: String, val estilo: String, private val bateria: Pair<Tipo, String>, private val bajo: String, private val acordes: Pair<Tipo, String>,
    private val raiz: Int, private val escala: Int) {
    fun proyecto(id: () -> Int): Proyecto {
        val i = Estilo.lista.indexOfFirst { it.nombre == estilo }; val s = Estilo.lista[i]; val t = EstiloTonal.lista[i]
        fun maquina(n: Int, tipo: Tipo, preset: String, patrones: Map<String, Patron>, clips: List<Triple<Int, Int, String>>) = Fabrica.preset(tipo, preset).let { q ->
            Pista(n, tipo).con(q.todos()).copy(preset = q.nombre, formulas = q.formulas, grabaciones = q.grabaciones, patrones = patrones, clips = clips.map { (a, b, k) -> Clip(id(), a, b, k) })
        }
        fun tonal(parte: Int, conBajo: Boolean, octava: Int) = t.patron(parte, conBajo, raiz, escala, octava, s.pulsos, s.pulsos, id)
        val partes = listOf("A1", "A2", "A3")
        val suena = listOf(Triple(4, 8, "A1"), Triple(12, 7, "A2"), Triple(19, 1, "A3"), Triple(20, 4, "A1"))
        val pistas = listOf(
            maquina(0, bateria.first, bateria.second, partes.mapIndexed { k, c -> c to s.patron(k, s.pulsos, id) }.toMap(), suena),
            maquina(1, Tipo.ACIDA, bajo, partes.mapIndexed { k, c -> c to tonal(k, true, 36) }.toMap(), suena),
            maquina(2, acordes.first, acordes.second, partes.mapIndexed { k, c -> c to tonal(k, false, 60) }.toMap(), listOf(Triple(0, 4, "A1")) + suena).let { it.con(Ca.VOLUMEN, .62f).con(Ca.ESPACIO, .25f) })
        val secciones = listOf(Triple(0, 4, 0), Triple(4, 8, 1), Triple(12, 8, 3), Triple(20, 4, 6)).map { (a, l, n) -> Seccion(id(), a, l, Seccion.NOMBRES[n], n) }
        return Proyecto(nombre = tr(nombre), pistas = pistas, sel = 0, master = Mezcla.masterNuevo, tempo = s.tempo, pulsos = s.pulsos, cancion = true, secciones = secciones)
    }

    companion object {
        val lista = listOf(
            Ejemplo("Luz de bodega", "House", Tipo.PULSO to "Bodega", "Subsuelo", Tipo.PRISMA to "Tecla", 9, 2),
            Ejemplo("Noche de perreo", "Reggaetón", Tipo.PULSO to "Perreo", "Subsuelo", Tipo.PRISMA to "Púa", 2, 2),
            Ejemplo("Cumbia del puerto", "Cumbia", Tipo.PULSO to "Cumbia", "Cuerda", Tipo.PRISMA to "Caña", 9, 2),
        )
    }
}

/** Cada paso de la guía muestra detrás la pantalla de la que habla. */
class PasoDeGuia(val titulo: String, val texto: String, val vista: Vista, val icono: String) {
    companion object {
        val lista = listOf(
            PasoDeGuia("Tu estudio cabe aquí", "A la izquierda están tus máquinas. Toca una para verla y tocar su teclado o sus golpes.", Vista.MAQUINA, "M4 4h16v16H4zM9 4v10M15 4v10"),
            PasoDeGuia("Escribe tus notas", "Con Editar dibujas un patrón, y con el botón de reproducir lo escuchas.", Vista.MAQUINA, "M4 20l4-1L19 8l-3-3L5 16z"),
            PasoDeGuia("Parte de un estilo", "El botón Estilos pone batería, bajo o acordes listos, para cambiarlos a tu gusto.", Vista.MAQUINA, "M9 18V6l11-2v12M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"),
            PasoDeGuia("Arma la canción", "Toca la línea de tiempo para poner tus patrones, y la franja de arriba para nombrar las partes.", Vista.CANCION, "M3 6h8v4H3zM13 6h8v4h-8zM7 14h10v4H7z"),
            PasoDeGuia("Dale el último toque", "En Máster elige un sonido de un toque y mira el volumen percibido.", Vista.MASTER, "M6 3v18M12 3v18M18 3v18M4 9h4M10 15h4M16 7h4"),
            PasoDeGuia("Guarda y comparte", "Desde el Menú guardas y exportas. En Abrir te esperan canciones de ejemplo.", Vista.MENU, "M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6"),
        )
    }
}
