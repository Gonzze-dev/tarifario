package com.remis.taximetro.gps

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.remis.taximetro.calculo.Punto

/**
 * De dónde salen las lecturas: el GPS real o, en la versión de prueba, el simulador (paso 4).
 * El taxímetro no sabe cuál es.
 */
interface FuenteUbicacion {
    /** Empieza a mandar lecturas. [onDisponible] avisa si la ubicación del teléfono se apagó o se prendió. */
    fun empezar(onPunto: (Punto) -> Unit, onDisponible: (Boolean) -> Unit)
    fun detener()
}

/** GPS del teléfono, una lectura por segundo, sin Google Play Services. */
class GpsReal(context: Context) : FuenteUbicacion {
    private val lm = context.getSystemService(LocationManager::class.java)
    private var escucha: LocationListener? = null

    @SuppressLint("MissingPermission") // el permiso se controla antes de iniciar el viaje
    override fun empezar(onPunto: (Punto) -> Unit, onDisponible: (Boolean) -> Unit) {
        detener()
        val e = object : LocationListener {
            override fun onLocationChanged(l: Location) = onPunto(l.aPunto(System.currentTimeMillis()))
            override fun onProviderEnabled(provider: String) = onDisponible(true)
            override fun onProviderDisabled(provider: String) = onDisponible(false)

            // En Android 9 y anteriores este método es obligatorio.
            @Deprecated("Solo para Android viejos")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        escucha = e
        onDisponible(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, e, Looper.getMainLooper())
    }

    override fun detener() {
        escucha?.let { lm.removeUpdates(it) }
        escucha = null
    }
}

/**
 * La hora del punto es la del teléfono al recibirlo (no la del GPS), así toda la cuenta usa un solo reloj.
 */
fun Location.aPunto(ahoraMs: Long) = Punto(
    tiempoMs = ahoraMs,
    lat = latitude,
    lon = longitude,
    precisionM = if (hasAccuracy()) accuracy else null,
    velocidadMs = if (hasSpeed()) speed else null,
)
