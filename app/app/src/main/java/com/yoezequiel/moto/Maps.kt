package com.yoezequiel.moto

/** Convierte la notificación de Google Maps en flecha + distancia. */
object Maps {
    // Códigos de flecha del tablero (tabla ManeuverInst de la app oficial)
    const val LEFT = 0; const val SHARP_LEFT = 1; const val SLIGHT_LEFT = 2; const val RIGHT = 3
    const val SHARP_RIGHT = 4; const val SLIGHT_RIGHT = 5; const val UTURN_LEFT = 6; const val STRAIGHT = 7
    const val ARRIVE = 8; const val KEEP_LEFT = 15; const val KEEP_RIGHT = 16; const val UTURN_RIGHT = 41
    const val ROUNDABOUT = 71

    val arrows = linkedMapOf(
        "Recto" to STRAIGHT, "Izquierda" to LEFT, "Derecha" to RIGHT, "Leve izquierda" to SLIGHT_LEFT,
        "Leve derecha" to SLIGHT_RIGHT, "Cerrada izquierda" to SHARP_LEFT, "Cerrada derecha" to SHARP_RIGHT,
        "Carril izquierdo" to KEEP_LEFT, "Carril derecho" to KEEP_RIGHT, "Retorno" to UTURN_LEFT,
        "Rotonda" to ROUNDABOUT, "Llegada" to ARRIVE,
    )

    fun arrowFor(instruction: String): Int {
        val s = instruction.lowercase()
        val left = "izquierda" in s || "left" in s
        val right = "derecha" in s || "right" in s
        val slight = "leve" in s || "ligera" in s || "slight" in s
        val sharp = "cerrad" in s || "sharp" in s
        return when {
            "destino" in s || "llegaste" in s || "arrive" in s || "destination" in s -> ARRIVE
            "rotonda" in s || "glorieta" in s || "roundabout" in s -> ROUNDABOUT
            "media vuelta" in s || "retorno" in s || "u-turn" in s -> if (right) UTURN_RIGHT else UTURN_LEFT
            "mantente" in s || "mantenga" in s || "keep" in s -> if (right) KEEP_RIGHT else if (left) KEEP_LEFT else STRAIGHT
            left -> if (sharp) SHARP_LEFT else if (slight) SLIGHT_LEFT else LEFT
            right -> if (sharp) SHARP_RIGHT else if (slight) SLIGHT_RIGHT else RIGHT
            else -> STRAIGHT
        }
    }

    private val distance = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)\b""", RegexOption.IGNORE_CASE)

    fun meters(text: String): Int? {
        val m = distance.find(text) ?: return null
        val number = m.groupValues[1].replace(',', '.').toDouble()
        return (if (m.groupValues[2].equals("km", true)) number * 1000 else number).toInt()
    }

    /** Distancia total que falta, del resumen "12 min · 3,4 km · llegada 14:30". */
    fun remaining(summary: String): String? = distance.find(summary)?.value

    /** title suele ser "200 m" o "200 m · Gira a la derecha"; text, la calle o la instrucción. */
    fun parse(title: String, text: String): Triple<Int, Int, String> {
        val both = "$title $text"
        val meters = meters(title) ?: meters(text) ?: 0
        val label = listOf(title, text)
            .map { distance.replace(it, "").trim(' ', '·', '-', ',') }
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return Triple(arrowFor(both), meters, label.ifBlank { "Sigue" })
    }
}
