package com.remis.taximetro.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.R
import com.remis.taximetro.datos.AjustesRepo
import com.remis.taximetro.datos.HistorialRepo
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.gps.ControlViaje
import com.remis.taximetro.red.ControlActualizacion
import com.remis.taximetro.red.ControlPresupuesto
import kotlinx.coroutines.launch

enum class Pestana(val titulo: String, @DrawableRes val icono: Int, val visible: Boolean = true) {
    TAXIMETRO("Taxímetro", R.drawable.ic_tab_taximetro),
    /** Oculta: con OpenStreetMap casi no hay direcciones con número en Gualeguaychú. Queda para más adelante. */
    PRESUPUESTO("Presupuesto", R.drawable.ic_tab_presupuesto, visible = false),
    HISTORIAL("Historial", R.drawable.ic_tab_historial),
    AJUSTES("Ajustes", R.drawable.ic_tab_ajustes),
}

@Composable
fun AppRemis(
    tarifaRepo: TarifaRepo,
    ajustesRepo: AjustesRepo,
    historialRepo: HistorialRepo,
    control: ControlViaje,
    presupuesto: ControlPresupuesto,
    actualizacion: ControlActualizacion,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pestana by rememberSaveable { mutableStateOf(Pestana.TAXIMETRO) }

    // Si se sale de Configuración con la tarifa cambiada y sin guardar, primero se pregunta.
    var cambiosTarifa by remember { mutableStateOf<CambiosTarifa?>(null) }
    var destinoPendiente by remember { mutableStateOf<Pestana?>(null) }
    fun irA(destino: Pestana) {
        if (pestana == Pestana.AJUSTES && destino != Pestana.AJUSTES && cambiosTarifa != null) {
            destinoPendiente = destino
        } else {
            pestana = destino
        }
    }
    // "Atrás" del celular: desde otra pestaña vuelve a Taxímetro (en Taxímetro, sale de la app como siempre).
    BackHandler(enabled = pestana != Pestana.TAXIMETRO) { irA(Pestana.TAXIMETRO) }
    val tarifa by tarifaRepo.tarifa.collectAsStateWithLifecycle(initialValue = null)

    // Durante el viaje la pantalla no se apaga sola (en cualquier pestaña).
    val ui by control.ui.collectAsStateWithLifecycle()
    val vista = LocalView.current
    DisposableEffect(ui.enCurso) {
        vista.keepScreenOn = ui.enCurso
        onDispose { vista.keepScreenOn = false }
    }

    // Permisos: se vuelven a leer al volver a la app (por si los cambiaron desde Ajustes del teléfono).
    // También se busca si hay una versión nueva (cada tantas horas; sin internet no pasa nada), y si se volvió
    // de dar el permiso para instalarla, sigue sola.
    var permisos by remember { mutableStateOf(Sistema.leerPermisos(context)) }
    LifecycleResumeEffect(Unit) {
        permisos = Sistema.leerPermisos(context)
        actualizacion.buscar()
        actualizacion.alVolverALaApp()
        onPauseOrDispose { }
    }
    // Al abrir la app, una versión nueva que se dejó para más tarde se vuelve a ofrecer.
    var abierta by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!abierta) {
            abierta = true
            actualizacion.alAbrir()
        }
    }
    val pedirPermisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permisos = Sistema.leerPermisos(context)
    }
    var yaPedidos by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!yaPedidos && !permisos.todoOk) {
            yaPedidos = true
            pedirPermisos.launch(Sistema.permisosNecesarios())
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Pestana.entries.filter { it.visible }.forEach { p ->
                    NavigationBarItem(
                        selected = p == pestana,
                        onClick = { irA(p) },
                        icon = { Icon(painterResource(p.icono), contentDescription = null) },
                        label = { Text(p.titulo, maxLines = 1) },
                    )
                }
            }
        },
    ) { margenes ->
        val modifier = Modifier.padding(margenes).fillMaxSize()
        when (pestana) {
            Pestana.TAXIMETRO -> TaximetroScreen(
                control = control,
                permisos = permisos,
                onPedirPermisos = { pedirPermisos.launch(Sistema.permisosNecesarios()) },
                modifier = modifier,
            )
            Pestana.PRESUPUESTO -> PresupuestoScreen(control = presupuesto, tarifa = tarifa, modifier = modifier)
            Pestana.HISTORIAL -> HistorialScreen(repo = historialRepo, modifier = modifier)
            Pestana.AJUSTES -> ConfigScreen(
                repo = tarifaRepo,
                ajustes = ajustesRepo,
                actualizacion = actualizacion,
                onCambiosSinGuardar = { cambiosTarifa = it },
                modifier = modifier,
            )
        }
    }

    DialogoActualizacion(actualizacion, viajeEnCurso = ui.enCurso)

    destinoPendiente?.let { destino ->
        val nueva = cambiosTarifa?.nueva
        DialogoCambiosSinGuardar(
            sePuedeGuardar = nueva != null,
            onGuardar = {
                if (nueva != null) {
                    scope.launch {
                        tarifaRepo.guardar(nueva)
                        Toast.makeText(context, "Tarifa guardada", Toast.LENGTH_SHORT).show()
                    }
                }
                destinoPendiente = null
                pestana = destino
            },
            onNoGuardar = {
                destinoPendiente = null
                pestana = destino
            },
            onSeguirEditando = { destinoPendiente = null },
        )
    }
}

/** Se intentó salir de Configuración con la tarifa cambiada y sin guardar. */
@Composable
private fun DialogoCambiosSinGuardar(
    sePuedeGuardar: Boolean,
    onGuardar: () -> Unit,
    onNoGuardar: () -> Unit,
    onSeguirEditando: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onSeguirEditando,
        title = { Text("¿Guardar los cambios de la tarifa?") },
        text = {
            Text(
                if (sePuedeGuardar) {
                    "Cambiaste la tarifa y todavía no la guardaste."
                } else {
                    "Cambiaste la tarifa, pero hay campos con error y así no se puede guardar. " +
                        "Podés volver a corregirlos o salir sin guardar."
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            if (sePuedeGuardar) {
                TextButton(onClick = onGuardar) { Text("Guardar") }
            } else {
                TextButton(onClick = onSeguirEditando) { Text("Corregir") }
            }
        },
        dismissButton = {
            Row {
                if (sePuedeGuardar) TextButton(onClick = onSeguirEditando) { Text("Volver") }
                TextButton(onClick = onNoGuardar) { Text("No guardar") }
            }
        },
    )
}
