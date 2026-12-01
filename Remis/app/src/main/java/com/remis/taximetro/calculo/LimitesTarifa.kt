package com.remis.taximetro.calculo

/** Rangos válidos para cada campo de la configuración. */
object LimitesTarifa {
    val PESOS = 0L..99_999_999L
    val METROS_POR_CUADRA = 1L..10_000L
    val MINUTOS_GRATIS = 0L..600L
    val MINUTOS_POR_BLOQUE = 1L..600L
    val SEGUNDOS_PARADO = 5L..600L

    /** Devuelve el mensaje de error del campo, o null si el texto es un número válido dentro del rango. */
    fun error(texto: String, rango: LongRange): String? {
        if (texto.isBlank()) return "Completá este campo"
        val valor = texto.trim().toLongOrNull() ?: return "Solo números"
        return when {
            valor < rango.first -> "Mínimo ${rango.first}"
            valor > rango.last -> "Máximo ${rango.last}"
            else -> null
        }
    }
}
