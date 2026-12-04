package com.remis.taximetro.calculo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HistorialTest {

    private val zona = TimeZone.getTimeZone("America/Argentina/Buenos_Aires")
    private val cal = CalendarioHistorial(zona)
    private val tarifa = TARIFA_DE_PRUEBA

    /** Hora local de Argentina. */
    private fun ms(anio: Int, mes: Int, dia: Int, hora: Int, minuto: Int = 0): Long =
        Calendar.getInstance(zona).apply {
            clear()
            set(anio, mes - 1, dia, hora, minuto)
        }.timeInMillis

    private fun viaje(inicio: Long, total: Long, simulado: Boolean = false) = ViajeHistorial(
        inicioMs = inicio,
        finMs = inicio + 15 * 60_000,
        metros = 1250,
        segundosEspera = 500,
        desglose = Desglose(1000, 12, 1200, 500, 4, 400, total, total),
        tarifa = tarifa,
        simulado = simulado,
    )

    private val ahora = ms(2026, 11, 30, 22, 40)

    @Test fun `totales del dia y del mes`() {
        val viajes = listOf(
            viaje(ms(2026, 11, 30, 8, 0), 2600),
            viaje(ms(2026, 11, 30, 21, 15), 1800),
            viaje(ms(2026, 11, 29, 23, 59), 3000), // ayer
            viaje(ms(2026, 11, 1, 0, 1), 1000),    // primer minuto del mes
            viaje(ms(2026, 10, 31, 23, 59), 5000), // mes pasado
            viaje(ms(2025, 11, 30, 10, 0), 7000),  // mismo día, año pasado
        )
        val r = cal.resumen(viajes, ahora)
        assertEquals(Totales(2, 4400), r.hoy)
        assertEquals(Totales(4, 8400), r.mes)
    }

    @Test fun `sin viajes los totales son cero`() {
        val r = cal.resumen(emptyList(), ahora)
        assertEquals(Totales(0, 0), r.hoy)
        assertEquals(Totales(0, 0), r.mes)
    }

    @Test fun `el dia cambia a medianoche hora argentina`() {
        assertTrue(cal.mismoDia(ms(2026, 11, 30, 0, 0), ms(2026, 11, 30, 23, 59)))
        assertFalse(cal.mismoDia(ms(2026, 11, 29, 23, 59), ms(2026, 11, 30, 0, 0)))
    }

    @Test fun `titulos de los dias`() {
        assertEquals("Hoy", cal.tituloDia(ms(2026, 11, 30, 9, 0), ahora))
        assertEquals("Ayer", cal.tituloDia(ms(2026, 11, 29, 23, 0), ahora))
        assertEquals("Sábado 28/11", cal.tituloDia(ms(2026, 11, 28, 12, 0), ahora))
        // Ayer cruzando el mes
        assertEquals("Ayer", cal.tituloDia(ms(2026, 11, 30, 12, 0), ms(2026, 12, 1, 8, 0)))
    }

    @Test fun `el viaje guardado copia la cuenta y la tarifa del momento`() {
        val r = Recorrido().inicio().manejar(1250.0)
        val taxi = Taximetro(tarifa.copy(precioCuadra = 150), T0).also { it.alimentar(r) }
        val e = taxi.estado(r.t)
        val v = ViajeHistorial.desde(e, taxi.tarifa, T0, r.t)
        assertEquals(e.desglose, v.desglose)
        assertEquals(150, v.tarifa.precioCuadra)
        assertEquals(e.metros, v.metros.toDouble(), 1.0)
        assertEquals((r.t - T0) / 1000, v.segundosTotales)
    }

    @Test fun `csv con separador punto y coma, acentos y una fila por viaje`() {
        val csv = ExportarCsv.generar(
            listOf(viaje(ms(2026, 11, 30, 21, 15), 1800), viaje(ms(2026, 11, 30, 8, 0), 2600, simulado = true)),
            cal,
        )
        assertTrue(csv.startsWith("\uFEFF"))
        val filas = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, filas.size)
        assertTrue(filas[0].startsWith("fecha;inicio;fin;duracion_min;metros;cuadras"))
        // Ordenado del más viejo al más nuevo
        assertEquals(
            "30/11/2026;08:00;08:15;15,0;1250;12;8,3;4;1000;1200;400;2600;2600;100;100;5;1;100;1;si",
            filas[1],
        )
        assertTrue(filas[2].startsWith("30/11/2026;21:15;21:30;"))
        assertTrue(filas[2].endsWith(";1800;1800;100;100;5;1;100;1;no"))
    }
}
