package com.remis.taximetro.datos

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Redondeo
import com.remis.taximetro.calculo.Tarifa
import org.junit.Assert.assertEquals
import org.junit.Test

class TarifaRepoTest {

    @Test fun `sin nada guardado se usa la tarifa por defecto`() =
        assertEquals(Tarifa(), mutablePreferencesOf().aTarifa())

    @Test fun `una tarifa guardada antes de la opcion de cortar la espera la trae activada`() {
        val prefs = mutablePreferencesOf()
        prefs.escribir(Tarifa(metrosPorCuadra = 80))
        prefs.remove(ClavesTarifa.CORTAR_ESPERA_AL_ANDAR)
        val leida = prefs.aTarifa()
        assertEquals(true, leida.cortarEsperaAlAndar)
        assertEquals(80, leida.metrosPorCuadra)
    }

    @Test fun `lo que se guarda se lee igual`() {
        val tarifa = Tarifa(
            bandera = 1850,
            precioCuadra = 160,
            metrosPorCuadra = 120,
            minutosGratis = 3,
            minutosPorBloque = 5,
            precioBloque = 700,
            modoEspera = ModoEspera.AUTOMATICA,
            segundosParado = 45,
            cortarEsperaAlAndar = false,
            redondeo = Redondeo.A_50,
        )
        val prefs = mutablePreferencesOf()
        prefs.escribir(tarifa)
        assertEquals(tarifa, prefs.aTarifa())
    }

    @Test fun `valores rotos o desconocidos vuelven al valor por defecto sin romper la app`() {
        val prefs = mutablePreferencesOf()
        prefs[ClavesTarifa.METROS_POR_CUADRA] = 0
        prefs[ClavesTarifa.MINUTOS_POR_BLOQUE] = -3
        prefs[ClavesTarifa.MODO_ESPERA] = "OTRA_COSA"
        prefs[ClavesTarifa.REDONDEO] = "A_7"
        prefs[ClavesTarifa.BANDERA] = 2000
        val leida = prefs.aTarifa()
        val d = Tarifa()
        assertEquals(d.metrosPorCuadra, leida.metrosPorCuadra)
        assertEquals(d.minutosPorBloque, leida.minutosPorBloque)
        assertEquals(d.modoEspera, leida.modoEspera)
        assertEquals(d.redondeo, leida.redondeo)
        assertEquals(2000, leida.bandera)
    }
}
