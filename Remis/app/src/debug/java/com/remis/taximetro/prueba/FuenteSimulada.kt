package com.remis.taximetro.prueba

import com.remis.taximetro.calculo.Punto
import com.remis.taximetro.gps.FuenteUbicacion
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reemplaza al GPS durante una simulación: manda una lectura por segundo, con la hora real del teléfono,
 * así el taxímetro mide exactamente como en el auto.
 */
class FuenteSimulada(
    private val config: ConfigSimulacion,
    private val alTerminarRuta: () -> Unit,
) : FuenteUbicacion {
    private val scope = MainScope()
    private var trabajo: Job? = null

    override fun empezar(onPunto: (Punto) -> Unit, onDisponible: (Boolean) -> Unit) {
        detener()
        onDisponible(true)
        val sim = Simulacion(config)
        trabajo = scope.launch {
            var termino = false
            while (isActive) {
                val paso = if (termino) sim.quieto() else sim.siguiente()
                when (paso) {
                    is PasoSimulacion.Lectura -> onPunto(paso.aPunto(System.currentTimeMillis()))
                    PasoSimulacion.SinSenal -> Unit
                    PasoSimulacion.Fin -> {
                        termino = true
                        if (config.terminarAlFinal) {
                            alTerminarRuta()
                            return@launch
                        }
                    }
                }
                delay(1000)
            }
        }
    }

    override fun detener() {
        trabajo?.cancel()
        trabajo = null
    }
}
