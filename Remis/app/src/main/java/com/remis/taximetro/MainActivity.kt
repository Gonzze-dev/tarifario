package com.remis.taximetro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.datos.ModoTema
import com.remis.taximetro.prueba.Prueba
import com.remis.taximetro.ui.AppRemis
import com.remis.taximetro.ui.tema.RemisTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as RemisApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Hasta leer el tema elegido no se dibuja nada (se ve el fondo de la ventana, un instante).
            val modo by app.ajustesRepo.tema.collectAsStateWithLifecycle(initialValue = null)
            val celularOscuro = isSystemInDarkTheme()
            modo?.let { elegido ->
                val oscuro = when (elegido) {
                    ModoTema.SISTEMA -> celularOscuro
                    ModoTema.CLARO -> false
                    ModoTema.OSCURO -> true
                }
                // Íconos de las barras del sistema (hora, batería, navegación) que se vean sobre el fondo de la app.
                DisposableEffect(oscuro) {
                    val barras = if (oscuro) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
                    onDispose { }
                }
                RemisTheme(oscuro = oscuro) {
                    AppRemis(
                        tarifaRepo = app.tarifaRepo,
                        ajustesRepo = app.ajustesRepo,
                        historialRepo = app.historialRepo,
                        control = app.controlViaje,
                        presupuesto = app.controlPresupuesto,
                        actualizacion = app.controlActualizacion,
                    )
                }
            }
        }
        // Órdenes por adb de la versión de prueba (en la versión normal no hace nada).
        if (savedInstanceState == null) Prueba.procesarIntent(this, intent, app.controlViaje)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Prueba.procesarIntent(this, intent, app.controlViaje)
    }
}
