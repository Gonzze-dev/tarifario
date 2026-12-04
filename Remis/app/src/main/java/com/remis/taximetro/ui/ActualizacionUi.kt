package com.remis.taximetro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.red.ControlActualizacion
import com.remis.taximetro.red.EstadoActualizacion
import com.remis.taximetro.red.ResultadoBusqueda
import kotlinx.coroutines.launch

/**
 * Popup de versión nueva: pregunta si se quiere actualizar y muestra la descarga.
 * Nunca durante un viaje (al instalar, Android cierra la app).
 */
@Composable
fun DialogoActualizacion(control: ControlActualizacion, viajeEnCurso: Boolean) {
    val estado by control.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (viajeEnCurso) return
    when (val e = estado) {
        is EstadoActualizacion.Disponible -> if (e.preguntar) {
            AlertDialog(
                onDismissRequest = control::posponer,
                title = { Text("Hay una versión nueva") },
                text = {
                    Text(
                        e.aviso ?: ("Está la versión ${e.version.version}. ¿Querés actualizar ahora? " +
                            "La tarifa y el historial no se pierden."),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { control.actualizar { Sistema.pedirPermisoInstalar(context) } }) {
                        Text("Actualizar")
                    }
                },
                dismissButton = { TextButton(onClick = control::posponer) { Text("Más tarde") } },
            )
        }
        is EstadoActualizacion.Descargando -> AlertDialog(
            // Se cierra solo: al terminar abre el instalador de Android (o avisa si falló).
            onDismissRequest = { },
            title = { Text("Bajando la versión ${e.version.version}") },
            text = { ProgresoDescarga(e) },
            confirmButton = { },
        )
        EstadoActualizacion.AlDia -> Unit
    }
}

/** Configuración: la versión instalada y el botón para buscar una nueva y actualizar de una. */
@Composable
fun SeccionActualizacion(control: ControlActualizacion) {
    val estado by control.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var buscando by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<String?>(null) }
    val pedirPermiso = { Sistema.pedirPermisoInstalar(context) }

    Seccion("Actualizaciones") {
        Text("Versión instalada: ${control.versionInstalada}", style = MaterialTheme.typography.bodyLarge)
        if (!control.activa) {
            Text(
                "La versión de prueba no se actualiza desde acá.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else when (val e = estado) {
            is EstadoActualizacion.Descargando -> ProgresoDescarga(e)
            is EstadoActualizacion.Disponible -> Button(
                onClick = { control.actualizar(pedirPermiso) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text("Actualizar a la ${e.version.version}")
            }
            EstadoActualizacion.AlDia -> {
                resultado?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                Button(
                    onClick = {
                        buscando = true
                        resultado = null
                        scope.launch {
                            when (control.buscarAhora()) {
                                // De una: si hay versión nueva, se baja y se instala sin preguntar de nuevo.
                                ResultadoBusqueda.NUEVA -> control.actualizar(pedirPermiso)
                                ResultadoBusqueda.AL_DIA -> resultado = "Ya tenés la última versión."
                                ResultadoBusqueda.SIN_CONEXION ->
                                    resultado = "No se pudo buscar. Revisá la conexión a internet."
                            }
                            buscando = false
                        }
                    },
                    enabled = !buscando,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    Text(if (buscando) "Buscando…" else "Buscar actualización")
                }
            }
        }
    }
}

@Composable
private fun ProgresoDescarga(e: EstadoActualizacion.Descargando) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(e.porcentaje?.let { "Bajando… $it %" } ?: "Bajando…", style = MaterialTheme.typography.bodyLarge)
        val porcentaje = e.porcentaje
        if (porcentaje != null) {
            LinearProgressIndicator(progress = { porcentaje / 100f }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
