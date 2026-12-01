package com.remis.taximetro.calculo

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Una lectura de ubicación, venga del GPS real o del simulador.
 * @param tiempoMs hora UTC en milisegundos (la del GPS).
 * @param precisionM radio de error que informa el GPS, en metros; null si no lo informa.
 * @param velocidadMs velocidad que informa el GPS, en m/s; null si no la informa.
 */
data class Punto(
    val tiempoMs: Long,
    val lat: Double,
    val lon: Double,
    val precisionM: Float? = null,
    val velocidadMs: Float? = null,
)

private const val RADIO_TIERRA_M = 6_371_008.8

/** Distancia en línea recta sobre la Tierra (fórmula de haversine), en metros. */
fun distanciaMetros(a: Punto, b: Punto): Double {
    val f1 = Math.toRadians(a.lat)
    val f2 = Math.toRadians(b.lat)
    val df = f2 - f1
    val dl = Math.toRadians(b.lon - a.lon)
    val h = sin(df / 2) * sin(df / 2) + cos(f1) * cos(f2) * sin(dl / 2) * sin(dl / 2)
    return 2 * RADIO_TIERRA_M * asin(min(1.0, sqrt(h)))
}
