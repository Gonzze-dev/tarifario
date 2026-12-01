package com.remis.taximetro.ui

/** "2600" → "2.600" (separador de miles argentino, sin depender del idioma del teléfono). */
fun miles(valor: Long): String {
    val digitos = kotlin.math.abs(valor).toString()
    val conPuntos = digitos.reversed().chunked(3).joinToString(".").reversed()
    return if (valor < 0) "-$conPuntos" else conPuntos
}

/** "2600" → "$ 2.600" */
fun pesos(valor: Long): String = "$ ${miles(valor)}"

/** 500 segundos → "8:20" */
fun minutosSegundos(segundos: Long): String {
    val s = segundos.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
