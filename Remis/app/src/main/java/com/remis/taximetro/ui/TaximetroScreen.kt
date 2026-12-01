package com.remis.taximetro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun TaximetroScreen(
    permisos: EstadoPermisos,
    onPedirPermisos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Taxímetro", style = MaterialTheme.typography.headlineMedium)
        TarjetaPermisos(permisos, onPedirPermisos)
        Text(
            "El botón INICIAR y la medición por GPS se hacen en el paso 3.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TarjetaPermisos(permisos: EstadoPermisos, onPedirPermisos: () -> Unit) {
    val context = LocalContext.current
    Seccion("Permisos") {
        val ubicacion = when {
            permisos.ubicacionPrecisa -> "✓ Ubicación precisa"
            permisos.ubicacionAproximada -> "✗ Ubicación: está en aproximada, tiene que ser precisa"
            else -> "✗ Ubicación: sin permiso"
        }
        Text(ubicacion, style = MaterialTheme.typography.bodyLarge, color = colorEstado(permisos.ubicacionPrecisa))
        Text(
            if (permisos.notificaciones) "✓ Notificaciones" else "✗ Notificaciones: sin permiso",
            style = MaterialTheme.typography.bodyLarge,
            color = colorEstado(permisos.notificaciones),
        )
        if (!permisos.todoOk) {
            Button(onClick = onPedirPermisos, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Dar permisos")
            }
            Text(
                "Si no aparece la pregunta, activalos a mano desde los ajustes de la app.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = { Sistema.abrirAjustesDeLaApp(context) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text("Abrir ajustes de la app")
            }
        }
    }
}

@Composable
private fun colorEstado(ok: Boolean) =
    if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
