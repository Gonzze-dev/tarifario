package com.remis.taximetro.prueba

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.remis.taximetro.RemisApp
import com.remis.taximetro.calculo.Lectura
import com.remis.taximetro.calculo.Punto
import com.remis.taximetro.gps.ControlViaje
import com.remis.taximetro.gps.FuenteUbicacion
import java.io.File

/**
 * Herramientas de la versión de prueba: simulador de viajes, órdenes por adb y registro GPS.
 * La versión para usar en el auto tiene un `Prueba` vacío (src/release).
 *
 * Órdenes por adb (las usa tools/simular_viaje.py):
 *   am start -n com.remis.taximetro.debug/com.remis.taximetro.MainActivity -a com.remis.taximetro.SIMULAR [--es ruta64 <JSON en base64>]
 *   am start -n com.remis.taximetro.debug/com.remis.taximetro.MainActivity -a com.remis.taximetro.TERMINAR
 * La ruta viaja dentro de la orden: un archivo copiado por adb a la carpeta de la app no se puede leer desde la app.
 */
object Prueba {
    const val ACCION_SIMULAR = "com.remis.taximetro.SIMULAR"
    const val ACCION_TERMINAR = "com.remis.taximetro.TERMINAR"
    private const val TAG = "RemisPrueba"

    private var pendiente: ConfigSimulacion? = null
    private var registro: RegistroGps? = null

    /** Nombre de la simulación en curso, o null si se está usando el GPS real. */
    var simulando: String? = null
        private set

    // --- Enganches que llama la app ---

    /** El servicio pregunta de dónde sacar las lecturas: si hay una simulación pedida, la usa. */
    fun fuente(context: Context): FuenteUbicacion? {
        val config = pendiente
        pendiente = null
        simulando = config?.nombre
        if (config == null) return null
        val control = (context.applicationContext as RemisApp).controlViaje
        return FuenteSimulada(config) { control.terminar() }
    }

    fun viajeIniciado(context: Context, inicioMs: Long) {
        val r = registro ?: RegistroGps(carpeta(context, "registros")).also { registro = it }
        runCatching { r.abrir(inicioMs) }.onFailure { Log.e(TAG, "No se pudo abrir el registro GPS", it) }
    }

    fun lectura(p: Punto, l: Lectura, metrosTotal: Double) {
        runCatching { registro?.escribir(p, l, metrosTotal, simulando ?: "gps") }
    }

    fun viajeTerminado() {
        registro?.cerrar()
    }

    /** Órdenes que llegan por adb al abrir la pantalla. */
    fun procesarIntent(activity: Activity, intent: Intent?, control: ControlViaje) {
        when (intent?.action) {
            ACCION_SIMULAR -> {
                val base64 = intent.getStringExtra("ruta64")
                val config = runCatching {
                    if (base64.isNullOrBlank()) leerRutaPorDefecto(activity)
                    else ConfigSimulacion.desdeJson(String(Base64.decode(base64, Base64.DEFAULT), Charsets.UTF_8))
                }.getOrElse {
                    aviso(activity, "No se pudo leer la ruta: ${it.message}")
                    return
                }
                simular(activity, config, control)
            }
            ACCION_TERMINAR -> control.terminar()
            else -> return
        }
        intent.action = null // que no se repita al girar la pantalla
    }

    fun simular(context: Context, config: ConfigSimulacion, control: ControlViaje) {
        val ui = control.ui.value
        if (ui.estado != null || ui.pendiente != null || pendiente != null) {
            aviso(context, "Ya hay un viaje: terminalo antes de simular otro.")
            return
        }
        pendiente = config
        Log.i(TAG, "Simulando '${config.nombre}' a ${config.kmh} km/h")
        control.iniciar()
    }

    // --- Botón en la pantalla de inicio ---

    @Composable
    fun BotonesInicio(control: ControlViaje, habilitado: Boolean) {
        val context = LocalContext.current
        OutlinedButton(
            onClick = { simular(context, leerRutaPorDefecto(context), control) },
            enabled = habilitado,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text("Simular viaje (versión de prueba)")
        }
    }

    // --- Auxiliares ---

    private fun leerRutaPorDefecto(context: Context): ConfigSimulacion =
        ConfigSimulacion.desdeJson(context.assets.open("rutas/centro.json").bufferedReader().use { it.readText() })

    private fun carpeta(context: Context, nombre: String): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, nombre)

    private fun aviso(context: Context, texto: String) {
        Log.w(TAG, texto)
        Toast.makeText(context, texto, Toast.LENGTH_LONG).show()
    }
}
