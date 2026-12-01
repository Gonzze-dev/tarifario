package com.remis.taximetro.calculo

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

const val T0 = 1_700_000_000_000L
private const val LAT0 = -33.0094 // Gualeguaychú
private const val LON0 = -58.5172
private const val M_POR_GRADO = 6_371_008.8 * PI / 180

/**
 * Arma recorridos de prueba, una lectura por segundo, hacia el norte.
 * Lleva la posición real del auto; cada lectura puede tener ruido como un GPS de verdad.
 */
class Recorrido(semilla: Int = 1) {
    var t = T0
        private set
    /** Metros recorridos de verdad (posición real del auto). */
    var norteM = 0.0
        private set
    private var esteM = 0.0
    private val rnd = Random(semilla)
    val puntos = mutableListOf<Punto>()

    private fun lectura(
        velocidad: Double?,
        precision: Float,
        ruidoM: Double,
        corrimientoEsteM: Double = 0.0,
    ): Punto {
        // Ruido uniforme dentro de un círculo de radio ruidoM.
        val r = ruidoM * sqrt(rnd.nextDouble())
        val ang = rnd.nextDouble() * 2 * PI
        val n = norteM + r * cos(ang)
        val e = esteM + r * sin(ang) + corrimientoEsteM
        val lat = LAT0 + n / M_POR_GRADO
        val lon = LON0 + e / (M_POR_GRADO * cos(Math.toRadians(LAT0)))
        return Punto(t, lat, lon, precision, velocidad?.toFloat()).also { puntos += it }
    }

    /** Lectura en el lugar actual, sin avanzar el reloj (para el punto de salida). */
    fun inicio(precision: Float = 5f, conVelocidad: Boolean = true, ruidoM: Double = 0.0) =
        apply { lectura(if (conVelocidad) 0.0 else null, precision, ruidoM) }

    fun manejar(metros: Double, kmh: Double = 36.0, precision: Float = 5f, conVelocidad: Boolean = true) = apply {
        val ms = kmh / 3.6
        val pasos = ceil(metros / ms).toInt()
        repeat(pasos) {
            t += 1000
            norteM += metros / pasos
            lectura(if (conVelocidad) ms else null, precision, 0.0)
        }
    }

    /** Auto quieto; el GPS tiembla hasta [ruidoM] e informa una velocidad baja (o ninguna). */
    fun parar(segundos: Int, ruidoM: Double = 0.0, precision: Float = 5f, conVelocidad: Boolean = true) = apply {
        repeat(segundos) {
            t += 1000
            lectura(if (conVelocidad) rnd.nextDouble(0.0, 0.5) else null, precision, ruidoM)
        }
    }

    /** Sin lecturas durante [segundos]; mientras tanto el auto avanza [avanzaM]. */
    fun sinSenal(segundos: Int, avanzaM: Double = 0.0) = apply {
        t += segundos * 1000L
        norteM += avanzaM
    }

    /** Una lectura loca, corrida [corrimientoM] hacia el este (rebote de la señal). */
    fun salto(corrimientoM: Double, precision: Float = 10f) = apply {
        t += 1000
        lectura(10.0, precision, 0.0, corrimientoEsteM = corrimientoM)
    }

    /** Lecturas tomadas desde la posición actual pero con radio de error grande. */
    fun lecturasMalas(segundos: Int, precision: Float, avanzaPorSegundoM: Double = 10.0) = apply {
        repeat(segundos) {
            t += 1000
            norteM += avanzaPorSegundoM
            lectura(avanzaPorSegundoM, precision, 0.0)
        }
    }
}

/** Le pasa al taxímetro todas las lecturas hasta [hastaMs] (inclusive) que todavía no recibió. */
fun Taximetro.alimentar(r: Recorrido, desdeIndice: Int = 0, hastaMs: Long = Long.MAX_VALUE): Int {
    var i = desdeIndice
    while (i < r.puntos.size && r.puntos[i].tiempoMs <= hastaMs) {
        nuevoPunto(r.puntos[i])
        i++
    }
    return i
}
