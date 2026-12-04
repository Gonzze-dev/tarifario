package com.remis.taximetro.prueba

import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.TARIFA_DE_PRUEBA
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.calculo.Taximetro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * El simulador alimenta al taxímetro igual que el GPS. Estos tests corren una ruta entera, segundo a segundo,
 * y comparan lo que mide el taxímetro con lo que el auto anduvo de verdad.
 */
class SimulacionTest {

    private val t0 = 1_700_000_000_000L

    /** Ruta recta hacia el norte desde el centro de Gualeguaychú. */
    private fun recta(metros: Double): List<Coordenada> {
        val grado = 6_371_008.8 * Math.PI / 180
        return listOf(Coordenada(-33.0094, -58.5172), Coordenada(-33.0094 + metros / grado, -58.5172))
    }

    private data class Resultado(val taxi: Taximetro, val sim: Simulacion, val fin: Long, val lecturas: Int, val sinSenal: Int)

    /** Corre la simulación entera contra un taxímetro, como lo hace la app (con un tic por segundo). */
    private fun correr(config: ConfigSimulacion, tarifa: Tarifa = TARIFA_DE_PRUEBA): Resultado {
        val sim = Simulacion(config)
        val taxi = Taximetro(tarifa, t0)
        var t = t0
        var lecturas = 0
        var sinSenal = 0
        while (true) {
            when (val paso = sim.siguiente()) {
                is PasoSimulacion.Lectura -> { taxi.nuevoPunto(paso.aPunto(t)); lecturas++ }
                PasoSimulacion.SinSenal -> { taxi.tic(t); sinSenal++ }
                PasoSimulacion.Fin -> break
            }
            t += 1000
        }
        return Resultado(taxi, sim, t, lecturas, sinSenal)
    }

    @Test fun `1 km derecho sin ruido son 10 cuadras`() {
        val r = correr(ConfigSimulacion(puntos = recta(1000.0), kmh = 36.0))
        assertEquals(1000.0, r.sim.largoM, 0.5)
        assertEquals(1000.0, r.taxi.estado(r.fin).metros, 10.0)
        assertEquals(10, r.taxi.estado(r.fin).desglose.cuadras)
    }

    @Test fun `2 km con GPS temblando 8 o 12 m mide con menos de 3 por ciento de error`() {
        // Con el umbral anterior (×1 la precisión) esto medía +18 % y +55 %.
        for (ruido in listOf(8.0, 12.0)) for (semilla in 1..3) {
            val config = ConfigSimulacion(
                puntos = recta(2000.0), kmh = 20.0, ruidoM = ruido, precisionM = ruido.toFloat(), semilla = semilla,
            )
            val r = correr(config)
            assertEquals("ruido $ruido, semilla $semilla", 2000.0, r.taxi.estado(r.fin).metros, 60.0)
        }
    }

    @Test fun `una parada de 60 s en automatico cobra 30 s de espera`() {
        val config = ConfigSimulacion(
            puntos = recta(800.0),
            kmh = 30.0,
            paradas = listOf(Pausa(400.0, 60)),
            ruidoM = 4.0,
        )
        val r = correr(config, TARIFA_DE_PRUEBA.copy(modoEspera = ModoEspera.AUTOMATICA, segundosParado = 30))
        val e = r.taxi.estado(r.fin)
        assertEquals(30L, e.segundosEspera)
        assertEquals(800.0, e.metros, 15.0)
    }

    @Test fun `un corte de senal de 40 s no pierde los metros andados`() {
        val r = correr(ConfigSimulacion(puntos = recta(1000.0), kmh = 36.0, cortes = listOf(Pausa(300.0, 40))))
        assertEquals(40, r.sinSenal)
        assertEquals(1000.0, r.taxi.estado(r.fin).metros, 10.0)
    }

    @Test fun `si la ruta termina durante un corte la senal vuelve en el destino`() {
        // Corte de 30 s a 900 m andando a 36 km/h: la ruta termina a los 10 s del corte.
        val r = correr(ConfigSimulacion(puntos = recta(1000.0), kmh = 36.0, cortes = listOf(Pausa(900.0, 30))))
        assertEquals(1000.0, r.taxi.estado(r.fin).metros, 10.0)
    }

    @Test fun `ruta con esquinas mide el largo de los tramos`() {
        val ruta = ConfigSimulacion.desdeJson(File("src/debug/assets/rutas/centro.json").readText())
        assertEquals(2600.0, ruta.let { Simulacion(it).largoM }, 2.0)
        val r = correr(ruta.copy(paradas = emptyList()))
        // Con 4 m de temblor: el zigzag suma un poco y las esquinas restan un poco. Margen: ±2 %.
        val medido = r.taxi.estado(r.fin).metros
        assertTrue("midió $medido", medido in 2548.0..2652.0)
    }

    @Test fun `lee el json con paradas cortes y valores por defecto`() {
        val c = ConfigSimulacion.desdeJson(
            """{"puntos": [[-33.0, -58.5], [-33.01, -58.5]], "paradas": [{"enMetros": 500, "segundos": 30}],
               "cortes": [{"enMetros": 700, "segundos": 20}], "terminarAlFinal": true}""",
        )
        assertEquals(2, c.puntos.size)
        assertEquals(30.0, c.kmh, 0.0)
        assertEquals(listOf(Pausa(500.0, 30)), c.paradas)
        assertEquals(listOf(Pausa(700.0, 20)), c.cortes)
        assertTrue(c.terminarAlFinal)
    }
}
