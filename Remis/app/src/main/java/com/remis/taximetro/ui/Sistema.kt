package com.remis.taximetro.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

enum class Fabricante { SAMSUNG, MOTOROLA, OTRO }

data class EstadoPermisos(
    val ubicacionPrecisa: Boolean,
    val ubicacionAproximada: Boolean,
    val notificaciones: Boolean,
) {
    val todoOk: Boolean get() = ubicacionPrecisa && notificaciones
}

/** Permisos, batería y pantallas de ajustes del teléfono. */
object Sistema {

    /** Android exige pedir la aproximada junto con la precisa; las notificaciones se piden desde Android 13. */
    fun permisosNecesarios(): Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    fun leerPermisos(context: Context) = EstadoPermisos(
        ubicacionPrecisa = concedido(context, Manifest.permission.ACCESS_FINE_LOCATION),
        ubicacionAproximada = concedido(context, Manifest.permission.ACCESS_COARSE_LOCATION),
        notificaciones = NotificationManagerCompat.from(context).areNotificationsEnabled(),
    )

    fun sinOptimizacionBateria(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Muestra el diálogo del sistema para que la app no quede limitada por el ahorro de batería. */
    @SuppressLint("BatteryLife")
    fun pedirSinOptimizacionBateria(context: Context) {
        val directo = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        if (!abrir(context, directo)) abrir(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun abrirAjustesDeLaApp(context: Context) {
        abrir(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }

    val fabricante: Fabricante
        get() {
            val marca = Build.MANUFACTURER.lowercase()
            return when {
                "samsung" in marca -> Fabricante.SAMSUNG
                "motorola" in marca || "lenovo" in marca -> Fabricante.MOTOROLA
                else -> Fabricante.OTRO
            }
        }

    private fun concedido(context: Context, permiso: String) =
        ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED

    private fun abrir(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
