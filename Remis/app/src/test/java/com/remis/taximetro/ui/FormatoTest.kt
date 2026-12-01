package com.remis.taximetro.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoTest {

    @Test fun `separador de miles con punto`() {
        assertEquals("0", miles(0))
        assertEquals("999", miles(999))
        assertEquals("2.600", miles(2600))
        assertEquals("1.234.567", miles(1_234_567))
        assertEquals("-2.600", miles(-2600))
    }

    @Test fun `pesos lleva el signo adelante`() = assertEquals("$ 2.600", pesos(2600))

    @Test fun `minutos y segundos`() {
        assertEquals("0:00", minutosSegundos(0))
        assertEquals("8:20", minutosSegundos(500))
        assertEquals("65:05", minutosSegundos(3905))
    }
}
