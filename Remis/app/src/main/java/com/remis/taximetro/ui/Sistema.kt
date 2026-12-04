package com.remis.taximetro.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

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
            "package:${context.packageName}".toUri(),
        )
        if (!abrir(context, directo)) abrir(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun abrirAjustesDeLaApp(context: Context) {
        abrir(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }

    /** Permiso para que la app instale su versión nueva ("Instalar apps desconocidas", desde Android 8). */
    fun pedirPermisoInstalar(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val directo = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        if (!abrir(context, directo)) abrirAjustesDeLaApp(context)
    }

    /** Vibración corta para confirmar una acción. */
    fun vibrar(context: Context, ms: Long = 90) {
        val vibrador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrador.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrador.vibrate(ms)
        }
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

    /** Desde una pantalla, el ajuste se abre encima de la app; solo fuera de una pantalla hace falta una tarea nueva. */
    private fun abrir(context: Context, intent: Intent): Boolean = try {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
