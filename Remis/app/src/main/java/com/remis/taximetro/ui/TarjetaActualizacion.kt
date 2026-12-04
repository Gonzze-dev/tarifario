package com.remis.taximetro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.red.ControlActualizacion
import com.remis.taximetro.red.EstadoActualizacion

/** Aviso de versión nueva, con el botón para bajarla e instalarla. Si está al día no se muestra nada. */
@Composable
fun TarjetaActualizacion(control: ControlActualizacion, modifier: Modifier = Modifier) {
    val estado by control.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // La primera vez se va a los ajustes de Android a dar el permiso; al volver, sigue sola.
    var esperandoPermiso by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(esperandoPermiso) {
        if (esperandoPermiso && control.puedeInstalar()) {
            esperandoPermiso = false
            control.bajarEInstalar()
        }
        onPauseOrDispose { }
    }

    val version = when (val e = estado) {
        is EstadoActualizacion.Disponible -> e.version
        is EstadoActualizacion.Descargando -> e.version
        EstadoActualizacion.AlDia -> return
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Hay una versión nueva (${version.version})", style = MaterialTheme.typography.titleLarge)
            when (val e = estado) {
                is EstadoActualizacion.Descargando -> {
                    Text(
                        e.porcentaje?.let { "Bajando… $it %" } ?: "Bajando…",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    val porcentaje = e.porcentaje
                    if (porcentaje != null) {
                        LinearProgressIndicator(progress = { porcentaje / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                is EstadoActualizacion.Disponible -> {
                    Text(
                        when {
                            esperandoPermiso ->
                                "Android pide permiso una sola vez: activá «Permitir desde esta fuente» y volvé a la app."
                            e.aviso != null -> e.aviso
                            else -> "Se baja y Android pregunta si querés instalarla: tocá Instalar. " +
                                "La tarifa y el historial no se pierden."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = {
                            if (control.puedeInstalar()) {
                                control.bajarEInstalar()
                            } else {
                                esperandoPermiso = true
                                Sistema.pedirPermisoInstalar(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    ) {
                        Text("Actualizar")
                    }
                }
                EstadoActualizacion.AlDia -> Unit
            }
        }
    }
}
