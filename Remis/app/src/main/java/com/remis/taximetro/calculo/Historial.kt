package com.remis.taximetro.calculo

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Un viaje terminado, tal como queda en el historial: lo que se cobró y con qué tarifa.
 * Si después se cambia la tarifa, este viaje no se altera.
 */
data class ViajeHistorial(
    val id: Long = 0,
    val inicioMs: Long,
    val finMs: Long,
    val metros: Long,
    val segundosEspera: Long,
    val desglose: Desglose,
    val tarifa: Tarifa,
    /** Viaje de la versión de prueba hecho con el simulador. */
    val simulado: Boolean = false,
) {
    val segundosTotales: Long get() = ((finMs - inicioMs) / 1000).coerceAtLeast(0)

    companion object {
        fun desde(estado: EstadoViaje, tarifa: Tarifa, inicioMs: Long, finMs: Long, simulado: Boolean = false) =
            ViajeHistorial(
                inicioMs = inicioMs,
                finMs = finMs,
                metros = estado.metros.roundToLong(),
                segundosEspera = estado.segundosEspera,
                desglose = estado.desglose,
                tarifa = tarifa,
                simulado = simulado,
            )
    }
}

data class Totales(val viajes: Int, val pesos: Long)

data class ResumenHistorial(val hoy: Totales, val mes: Totales)

/** Cuentas sobre el historial. La zona horaria se pasa para poder probarlo; en la app es la del teléfono. */
class CalendarioHistorial(private val zona: TimeZone = TimeZone.getDefault()) {

    fun resumen(viajes: List<ViajeHistorial>, ahoraMs: Long): ResumenHistorial {
        val hoy = viajes.filter { mismoDia(it.inicioMs, ahoraMs) }
        val mes = viajes.filter { mismoMes(it.inicioMs, ahoraMs) }
        return ResumenHistorial(
            hoy = Totales(hoy.size, hoy.sumOf { it.desglose.total }),
            mes = Totales(mes.size, mes.sumOf { it.desglose.total }),
        )
    }

    fun mismoDia(a: Long, b: Long): Boolean {
        val ca = cal(a)
        val cb = cal(b)
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    fun mismoMes(a: Long, b: Long): Boolean {
        val ca = cal(a)
        val cb = cal(b)
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.MONTH) == cb.get(Calendar.MONTH)
    }

    /** "Hoy", "Ayer" o "Sábado 28/11". */
    fun tituloDia(ms: Long, ahoraMs: Long): String {
        if (mismoDia(ms, ahoraMs)) return "Hoy"
        val ayer = cal(ahoraMs).apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        if (mismoDia(ms, ayer)) return "Ayer"
        val texto = formato("EEEE d/M").format(Date(ms))
        return texto.replaceFirstChar { it.titlecase(ES) }
    }

    /** Nombre del mes de [ahoraMs], "noviembre". */
    fun nombreMes(ahoraMs: Long): String = formato("MMMM").format(Date(ahoraMs))

    fun hora(ms: Long): String = formato("HH:mm").format(Date(ms))

    fun fecha(ms: Long): String = formato("dd/MM/yyyy").format(Date(ms))

    private fun formato(patron: String) = SimpleDateFormat(patron, ES).apply { timeZone = zona }

    private fun cal(ms: Long) = Calendar.getInstance(zona, ES).apply { timeInMillis = ms }

    companion object {
        private val ES = Locale("es", "AR")
    }
}

/** Historial a CSV para abrir en Excel o Google Sheets (separador ";", como usa Excel en español). */
object ExportarCsv {
    private val COLUMNAS = listOf(
        "fecha", "inicio", "fin", "duracion_min", "metros", "cuadras", "espera_min", "bloques_espera",
        "bandera", "importe_cuadras", "importe_espera", "subtotal", "total",
        "precio_cuadra", "metros_por_cuadra", "minutos_gratis", "minutos_por_bloque", "precio_bloque",
        "redondeo", "simulado",
    )

    fun generar(viajes: List<ViajeHistorial>, calendario: CalendarioHistorial): String = buildString {
        append('\uFEFF') // para que Excel reconozca los acentos
        append(COLUMNAS.joinToString(";")).append("\r\n")
        // Del más viejo al más nuevo, como una planilla.
        viajes.sortedBy { it.inicioMs }.forEach { v ->
            val d = v.desglose
            val t = v.tarifa
            append(
                listOf(
                    calendario.fecha(v.inicioMs),
                    calendario.hora(v.inicioMs),
                    calendario.hora(v.finMs),
                    minutos(v.segundosTotales),
                    v.metros,
                    d.cuadras,
                    minutos(v.segundosEspera),
                    d.bloquesEspera,
                    d.bandera,
                    d.importeCuadras,
                    d.importeEspera,
                    d.subtotal,
                    d.total,
                    t.precioCuadra,
                    t.metrosPorCuadra,
                    t.minutosGratis,
                    t.minutosPorBloque,
                    t.precioBloque,
                    t.redondeo.multiplo,
                    if (v.simulado) "si" else "no",
                ).joinToString(";"),
            ).append("\r\n")
        }
    }

    /** Minutos con coma decimal: 500 s → "8,3". */
    private fun minutos(segundos: Long): String = "%.1f".format(Locale.US, segundos / 60.0).replace('.', ',')
}
