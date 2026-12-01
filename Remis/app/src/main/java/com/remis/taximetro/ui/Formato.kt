package com.remis.taximetro.ui

/** "2600" → "2.600" (separador de miles argentino, sin depender del idioma del teléfono). */
fun miles(valor: Long): String {
    val digitos = kotlin.math.abs(valor).toString()
    val conPuntos = digitos.reversed().chunked(3).joinToString(".").reversed()
    return if (valor < 0) "-$conPuntos" else conPuntos
}

/** "2600" → "$ 2.600" */
fun pesos(valor: Long): String = "$ ${miles(valor)}"

/** 930 segundos → "15:30"; 3723 segundos → "1:02:03". */
fun duracion(segundos: Long): String {
    val s = segundos.coerceAtLeast(0)
    return if (s < 3600) minutosSegundos(s) else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

/** "1 cuadra", "12 cuadras". */
fun cuadras(n: Long): String = if (n == 1L) "1 cuadra" else "$n cuadras"

/** Hora del día, "14:32". */
fun hora(ms: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))

/** 500 segundos → "8:20" */
fun minutosSegundos(segundos: Long): String {
    val s = segundos.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
