package com.remis.taximetro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.remis.taximetro.ui.AppRemis
import com.remis.taximetro.ui.tema.RemisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RemisApp
        setContent {
            RemisTheme {
                AppRemis(tarifaRepo = app.tarifaRepo, control = app.controlViaje)
            }
        }
    }
}
