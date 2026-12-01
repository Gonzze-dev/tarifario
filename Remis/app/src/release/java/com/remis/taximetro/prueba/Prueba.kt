package com.remis.taximetro.prueba

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import com.remis.taximetro.calculo.Lectura
import com.remis.taximetro.calculo.Punto
import com.remis.taximetro.gps.ControlViaje
import com.remis.taximetro.gps.FuenteUbicacion

/** Versión para usar en el auto: sin simulador, sin órdenes por adb y sin registro GPS. */
object Prueba {
    val simulando: String? = null

    fun fuente(context: Context): FuenteUbicacion? = null
    fun viajeIniciado(context: Context, inicioMs: Long) = Unit
    fun lectura(p: Punto, l: Lectura, metrosTotal: Double) = Unit
    fun viajeTerminado() = Unit
    fun procesarIntent(activity: Activity, intent: Intent?, control: ControlViaje) = Unit

    @Composable
    @Suppress("UNUSED_PARAMETER")
    fun BotonesInicio(control: ControlViaje, habilitado: Boolean) = Unit
}
