package com.remis.taximetro.calculo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TarifaTest {

    /** Valores de prueba del plan: bandera 1000, cuadra 100, 5 min gratis, bloque de 1 min a 100. */
    private val prueba = Tarifa(
        bandera = 1000,
        precioCuadra = 100,
        metrosPorCuadra = 100,
        minutosGratis = 5,
        minutosPorBloque = 1,
        precioBloque = 100,
    )

    private fun minSeg(min: Int, seg: Int) = min * 60L + seg

    // --- Cuadras ---

    @Test fun `350 m son 3 cuadras`() = assertEquals(3, prueba.cuadras(350.0))

    @Test fun `la cuarta cuadra se suma recien a los 400 m`() {
        assertEquals(3, prueba.cuadras(399.9))
        assertEquals(4, prueba.cuadras(400.0))
    }

    @Test fun `sin recorrido no hay cuadras`() {
        assertEquals(0, prueba.cuadras(0.0))
        assertEquals(0, prueba.cuadras(99.9))
        assertEquals(0, prueba.cuadras(-5.0))
    }

    @Test fun `respeta los metros por cuadra configurados`() {
        val cuadrasLargas = prueba.copy(metrosPorCuadra = 130)
        assertEquals(2, cuadrasLargas.cuadras(300.0))
        assertEquals(1, cuadrasLargas.cuadras(259.0))
    }

    // --- Espera ---

    @Test fun `espera de 8 20 con 5 gratis y bloque de 1 min son 4 bloques`() =
        assertEquals(4, prueba.bloquesEspera(minSeg(8, 20)))

    @Test fun `dentro de los minutos gratis no se cobra`() {
        assertEquals(0, prueba.bloquesEspera(0))
        assertEquals(0, prueba.bloquesEspera(minSeg(4, 59)))
        assertEquals(0, prueba.bloquesEspera(minSeg(5, 0)))
    }

    @Test fun `un segundo despues de los gratis ya es un bloque`() =
        assertEquals(1, prueba.bloquesEspera(minSeg(5, 1)))

    @Test fun `en bloques de 5 min un bloque empezado se cobra entero`() {
        val bloquesDe5 = prueba.copy(minutosPorBloque = 5)
        assertEquals(1, bloquesDe5.bloquesEspera(minSeg(5, 1)))   // 0:01 cobrable
        assertEquals(1, bloquesDe5.bloquesEspera(minSeg(10, 0)))  // 5:00 justos
        assertEquals(2, bloquesDe5.bloquesEspera(minSeg(10, 1)))  // 5:01
        assertEquals(2, bloquesDe5.bloquesEspera(minSeg(11, 0)))  // 6:00
    }

    @Test fun `sin minutos gratis se cobra desde el primer segundo`() {
        val sinGratis = prueba.copy(minutosGratis = 0)
        assertEquals(1, sinGratis.bloquesEspera(1))
        assertEquals(0, sinGratis.bloquesEspera(0))
    }

    // --- Total ---

    @Test fun `ejemplo del plan da 2600`() {
        val d = prueba.calcular(metros = 1250.0, segundosEspera = minSeg(8, 20))
        assertEquals(1000, d.bandera)
        assertEquals(12, d.cuadras)
        assertEquals(1200, d.importeCuadras)
        assertEquals(4, d.bloquesEspera)
        assertEquals(400, d.importeEspera)
        assertEquals(2600, d.subtotal)
        assertEquals(2600, d.total)
    }

    @Test fun `ejemplo de configuracion 10 cuadras y 8 min da 2300`() {
        val d = prueba.calcular(metros = 1000.0, segundosEspera = minSeg(8, 0))
        assertEquals(2300, d.total)
    }

    @Test fun `viaje recien iniciado cobra solo la bandera`() =
        assertEquals(1000, prueba.calcular(0.0, 0).total)

    @Test fun `el redondeo se aplica al final y guarda el subtotal`() {
        val conRedondeo = prueba.copy(precioCuadra = 115, redondeo = Redondeo.A_100)
        val d = conRedondeo.calcular(metros = 1250.0, segundosEspera = 0) // 1000 + 12 × 115 = 2380
        assertEquals(2380, d.subtotal)
        assertEquals(2400, d.total)
    }

    // --- Redondeo ---

    @Test fun `redondeo a 100 pesos`() {
        assertEquals(2600, Redondeo.A_100.aplicar(2640))
        assertEquals(2700, Redondeo.A_100.aplicar(2650))
        assertEquals(2600, Redondeo.A_100.aplicar(2600))
    }

    @Test fun `redondeo a 50 pesos`() {
        assertEquals(2600, Redondeo.A_50.aplicar(2624))
        assertEquals(2650, Redondeo.A_50.aplicar(2625))
    }

    @Test fun `redondeo a 10 pesos`() {
        assertEquals(2640, Redondeo.A_10.aplicar(2644))
        assertEquals(2650, Redondeo.A_10.aplicar(2645))
    }

    @Test fun `exacto no cambia nada`() = assertEquals(2647, Redondeo.EXACTO.aplicar(2647))

    // --- Validación de campos ---

    @Test fun `validacion de campos de configuracion`() {
        assertNull(LimitesTarifa.error("1000", LimitesTarifa.PESOS))
        assertNull(LimitesTarifa.error("0", LimitesTarifa.PESOS))
        assertEquals("Completá este campo", LimitesTarifa.error("", LimitesTarifa.PESOS))
        assertEquals("Mínimo 1", LimitesTarifa.error("0", LimitesTarifa.METROS_POR_CUADRA))
        assertEquals("Mínimo 1", LimitesTarifa.error("0", LimitesTarifa.MINUTOS_POR_BLOQUE))
        assertNotNull(LimitesTarifa.error("601", LimitesTarifa.MINUTOS_GRATIS))
        assertEquals("Solo números", LimitesTarifa.error("12a", LimitesTarifa.PESOS))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no se puede crear una tarifa con cuadras de 0 metros`() {
        Tarifa(metrosPorCuadra = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no se puede crear una tarifa con bloque de 0 minutos`() {
        Tarifa(minutosPorBloque = 0)
    }
}
