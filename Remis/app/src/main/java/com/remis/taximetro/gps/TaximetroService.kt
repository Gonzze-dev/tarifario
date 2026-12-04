package com.remis.taximetro.gps

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.remis.taximetro.RemisApp
import com.remis.taximetro.prueba.Prueba
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano: mantiene el GPS y el reloj del viaje andando con la pantalla apagada.
 * Muestra una notificación fija con el total.
 */
class TaximetroService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null
    private var fuente: FuenteUbicacion? = null
    private var textosNotificacion: Pair<String, String>? = null

    private val control get() = (application as RemisApp).controlViaje

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notificacion.crearCanal(this)
        try {
            ServiceCompat.startForeground(
                this,
                Notificacion.ID,
                Notificacion.construir(this, control.ui.value),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        } catch (e: Exception) {
            // Sin permiso de ubicación o arrancado desde segundo plano: no se puede medir.
            Log.e("Remis", "No se pudo iniciar el servicio del taxímetro", e)
            control.falloGps()
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent == null) {
            // El sistema cerró la app en pleno viaje y volvió a arrancar el servicio (START_STICKY):
            // el viaje guardado sigue solo. Si no hay ninguno, no hay nada que medir.
            scope.launch { if (control.seguirTrasReinicio()) medir() else stopSelf() }
        } else {
            medir()
        }
        // Si el sistema cierra la app, vuelve a arrancar el servicio. Si no lo logra, al abrir la app
        // se ofrece "Continuar viaje" como siempre.
        return START_STICKY
    }

    private fun medir() {
        if (fuente == null) {
            // En la versión de prueba puede venir una simulación en lugar del GPS.
            fuente = (Prueba.fuente(this) ?: GpsReal(this)).also { gps ->
                try {
                    gps.empezar(onPunto = control::nuevaLectura, onDisponible = control::ubicacionDisponible)
                } catch (e: SecurityException) {
                    Log.e("Remis", "Sin permiso de ubicación", e)
                    control.falloGps()
                }
            }
        }
        if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    control.tic()
                    actualizarNotificacion()
                    delay(1000)
                }
            }
        }
    }

    private fun actualizarNotificacion() {
        val ui = control.ui.value
        val textos = Notificacion.textos(ui)
        if (textos == textosNotificacion) return
        textosNotificacion = textos
        try {
            NotificationManagerCompat.from(this).notify(Notificacion.ID, Notificacion.construir(this, ui))
        } catch (_: SecurityException) {
            // Sin permiso de notificaciones: el taxímetro sigue midiendo igual.
        }
    }

    override fun onDestroy() {
        fuente?.detener()
        fuente = null
        scope.cancel()
        super.onDestroy()
    }
}
