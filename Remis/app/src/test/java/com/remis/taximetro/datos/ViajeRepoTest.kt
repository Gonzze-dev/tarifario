package com.remis.taximetro.datos

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Recorrido
import com.remis.taximetro.calculo.T0
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.calculo.Taximetro
import com.remis.taximetro.calculo.alimentar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViajeRepoTest {

    private val tarifa = Tarifa(bandera = 1500, modoEspera = ModoEspera.AUTOMATICA, segundosParado = 20)

    @Test fun `sin nada guardado no hay viaje`() = assertNull(mutablePreferencesOf().aViajeGuardado())

    @Test fun `un viaje recien iniciado se guarda y se lee igual`() {
        val i = Taximetro(tarifa, T0).aInstantanea() // ancla, previo y casi todo en null
        val prefs = mutablePreferencesOf().apply { escribir(i, T0 + 5000) }
        val leido = prefs.aViajeGuardado()!!
        assertEquals(i, leido.instantanea)
        assertEquals(T0 + 5000, leido.guardadoMs)
    }

    @Test fun `un viaje a mitad de espera se guarda y continua igual`() {
        val r = Recorrido(semilla = 4).inicio().manejar(400.0).parar(40, ruidoM = 6.0)
        val taxi = Taximetro(tarifa, T0).also { it.alimentar(r) }
        val i = taxi.aInstantanea()
        val prefs = mutablePreferencesOf().apply { escribir(i, r.t) }
        assertEquals(i, prefs.aViajeGuardado()!!.instantanea)

        // Al guardar de nuevo con menos datos, no quedan restos del anterior.
        val nuevo = Taximetro(tarifa, T0).aInstantanea()
        prefs.escribir(nuevo, r.t)
        assertEquals(nuevo, prefs.aViajeGuardado()!!.instantanea)
    }

    @Test fun `datos incompletos no rompen la app`() {
        val prefs = mutablePreferencesOf()
        prefs[ClavesViaje.INICIO] = T0
        prefs[ClavesViaje.FASE] = "CUALQUIERA"
        assertNull(prefs.aViajeGuardado())
    }
}
