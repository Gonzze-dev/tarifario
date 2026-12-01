package com.remis.taximetro.prueba

import com.remis.taximetro.calculo.Punto
import com.remis.taximetro.calculo.distanciaMetros
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Coordenada(val lat: Double, val lon: Double)

/** Algo que pasa a cierta altura del recorrido y dura unos segundos (una parada o un corte de señal). */
data class Pausa(val enMetros: Double, val segundos: Int)

/** Un recorrido de prueba y cómo recorrerlo. Se lee de un JSON (ver `tools/simular_viaje.py`). */
data class ConfigSimulacion(
    val nombre: String = "simulado",
    val puntos: List<Coordenada>,
    val kmh: Double = 30.0,
    /** El auto se queda quieto (la lectura sigue llegando). */
    val paradas: List<Pausa> = emptyList(),
    /** No llegan lecturas, pero el auto sigue andando. */
    val cortes: List<Pausa> = emptyList(),
    /** Temblor del GPS: cada lectura se corre hasta esta distancia. */
    val ruidoM: Double = 0.0,
    val precisionM: Float = 5f,
    /** Al llegar al final, termina el viaje solo (para pruebas automáticas). */
    val terminarAlFinal: Boolean = false,
    val semilla: Int = 1,
) {
    init {
        require(puntos.size >= 2) { "La ruta necesita al menos 2 puntos" }
        require(kmh > 0) { "La velocidad tiene que ser mayor a 0" }
    }

    companion object {
        fun desdeJson(texto: String): ConfigSimulacion {
            val o = JSONObject(texto)
            val arr = o.getJSONArray("puntos")
            val puntos = (0 until arr.length()).map {
                val p = arr.getJSONArray(it)
                Coordenada(p.getDouble(0), p.getDouble(1))
            }
            fun pausas(clave: String): List<Pausa> {
                val a = o.optJSONArray(clave) ?: return emptyList()
                return (0 until a.length()).map {
                    val p = a.getJSONObject(it)
                    Pausa(p.getDouble("enMetros"), p.getInt("segundos"))
                }
            }
            return ConfigSimulacion(
                nombre = o.optString("nombre", "simulado"),
                puntos = puntos,
                kmh = o.optDouble("kmh", 30.0),
                paradas = pausas("paradas"),
                cortes = pausas("cortes"),
                ruidoM = o.optDouble("ruidoM", 0.0),
                precisionM = o.optDouble("precisionM", 5.0).toFloat(),
                terminarAlFinal = o.optBoolean("terminarAlFinal", false),
                semilla = o.optInt("semilla", 1),
            )
        }
    }
}

sealed interface PasoSimulacion {
    /** Lectura sin hora: la hora la pone quien la manda (el reloj real del teléfono o el test). */
    data class Lectura(val lat: Double, val lon: Double, val precisionM: Float, val velocidadMs: Float) : PasoSimulacion {
        fun aPunto(tiempoMs: Long) = Punto(tiempoMs, lat, lon, precisionM, velocidadMs)
    }
    data object SinSenal : PasoSimulacion
    data object Fin : PasoSimulacion
}

private const val M_POR_GRADO = 6_371_008.8 * PI / 180

/** Recorre la ruta segundo a segundo, como lo vería el GPS. No usa reloj: cada [siguiente] es un segundo. */
class Simulacion(private val c: ConfigSimulacion) {
    /** Distancia acumulada hasta cada punto de la ruta. */
    private val acumulado: List<Double> = buildList {
        add(0.0)
        c.puntos.zipWithNext().forEach { (a, b) -> add(last() + distancia(a, b)) }
    }
    val largoM: Double = acumulado.last()

    private val velocidad = c.kmh / 3.6
    private val paradas = ArrayDeque(c.paradas.sortedBy { it.enMetros })
    private val cortes = ArrayDeque(c.cortes.sortedBy { it.enMetros })
    private val rnd = Random(c.semilla)
    private var recorrido = 0.0
    private var paradaRestante = 0
    private var corteRestante = 0
    private var primera = true

    /** Metros recorridos de verdad hasta ahora (sin ruido). */
    val metrosRecorridos: Double get() = recorrido

    fun siguiente(): PasoSimulacion {
        if (primera) {
            primera = false
            return lectura(0.0)
        }
        val v: Double
        if (paradaRestante > 0) {
            paradaRestante--
            v = 0.0
        } else {
            if (recorrido >= largoM) {
                // Si la ruta terminó durante un corte, la señal vuelve al llegar: última lectura en el destino.
                if (corteRestante > 0) {
                    corteRestante = 0
                    return lectura(0.0)
                }
                return PasoSimulacion.Fin
            }
            var nuevo = recorrido + velocidad
            paradas.firstOrNull()?.let { p ->
                if (nuevo >= p.enMetros) {
                    nuevo = p.enMetros
                    paradas.removeFirst()
                    paradaRestante = p.segundos
                }
            }
            cortes.firstOrNull()?.let { k ->
                if (nuevo >= k.enMetros) {
                    cortes.removeFirst()
                    corteRestante = k.segundos
                }
            }
            recorrido = min(nuevo, largoM)
            v = velocidad
        }
        if (corteRestante > 0) {
            corteRestante--
            return PasoSimulacion.SinSenal
        }
        return lectura(v)
    }

    /** Lectura con el auto quieto donde está (para cuando la ruta terminó y el viaje sigue abierto). */
    fun quieto(): PasoSimulacion.Lectura = lectura(0.0)

    private fun lectura(v: Double): PasoSimulacion.Lectura {
        val (lat, lon) = posicion(recorrido)
        val r = c.ruidoM * sqrt(rnd.nextDouble())
        val ang = rnd.nextDouble() * 2 * PI
        val dLat = r * cos(ang) / M_POR_GRADO
        val dLon = r * sin(ang) / (M_POR_GRADO * cos(Math.toRadians(lat)))
        // Parado, el GPS informa una velocidad baja pero no cero; andando, varía un poco.
        val informada = if (v == 0.0) rnd.nextDouble(0.0, 0.4) else v * rnd.nextDouble(0.95, 1.05)
        return PasoSimulacion.Lectura(lat + dLat, lon + dLon, c.precisionM, informada.toFloat())
    }

    private fun posicion(s: Double): Pair<Double, Double> {
        val i = (acumulado.indexOfLast { it <= s }).coerceIn(0, c.puntos.size - 2)
        val largoTramo = acumulado[i + 1] - acumulado[i]
        val f = if (largoTramo <= 0) 0.0 else ((s - acumulado[i]) / largoTramo).coerceIn(0.0, 1.0)
        val a = c.puntos[i]
        val b = c.puntos[i + 1]
        return (a.lat + f * (b.lat - a.lat)) to (a.lon + f * (b.lon - a.lon))
    }

    private fun distancia(a: Coordenada, b: Coordenada) =
        distanciaMetros(Punto(0, a.lat, a.lon), Punto(0, b.lat, b.lon))
}
