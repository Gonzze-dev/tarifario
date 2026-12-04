package com.remis.taximetro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.remis.taximetro.prueba.Prueba
import com.remis.taximetro.ui.AppRemis
import com.remis.taximetro.ui.tema.RemisTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as RemisApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La app es siempre clara: íconos oscuros en las barras del sistema aunque el celular esté en modo oscuro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            RemisTheme {
                AppRemis(
                    tarifaRepo = app.tarifaRepo,
                    historialRepo = app.historialRepo,
                    control = app.controlViaje,
                    presupuesto = app.controlPresupuesto,
                )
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
