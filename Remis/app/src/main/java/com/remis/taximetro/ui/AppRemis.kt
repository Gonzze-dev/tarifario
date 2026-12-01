package com.remis.taximetro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.R
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.gps.ControlViaje

enum class Pestana(val titulo: String, @DrawableRes val icono: Int) {
    TAXIMETRO("Taxímetro", R.drawable.ic_tab_taximetro),
    PRESUPUESTO("Presupuesto", R.drawable.ic_tab_presupuesto),
    HISTORIAL("Historial", R.drawable.ic_tab_historial),
    AJUSTES("Ajustes", R.drawable.ic_tab_ajustes),
}

@Composable
fun AppRemis(tarifaRepo: TarifaRepo, control: ControlViaje) {
    val context = LocalContext.current
    var pestana by rememberSaveable { mutableStateOf(Pestana.TAXIMETRO) }
    val tarifa by tarifaRepo.tarifa.collectAsStateWithLifecycle(initialValue = null)

    // Durante el viaje la pantalla no se apaga sola (en cualquier pestaña).
    val ui by control.ui.collectAsStateWithLifecycle()
    val vista = LocalView.current
    DisposableEffect(ui.enCurso) {
        vista.keepScreenOn = ui.enCurso
        onDispose { vista.keepScreenOn = false }
    }

    // Permisos: se vuelven a leer al volver a la app (por si los cambiaron desde Ajustes del teléfono).
    var permisos by remember { mutableStateOf(Sistema.leerPermisos(context)) }
    LifecycleResumeEffect(Unit) {
        permisos = Sistema.leerPermisos(context)
        onPauseOrDispose { }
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
                Pestana.entries.forEach { p ->
                    NavigationBarItem(
                        selected = p == pestana,
                        onClick = { pestana = p },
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
                tarifa = tarifa,
                permisos = permisos,
                onPedirPermisos = { pedirPermisos.launch(Sistema.permisosNecesarios()) },
                modifier = modifier,
            )
            Pestana.PRESUPUESTO -> PantallaPendiente(
                titulo = "Presupuesto",
                texto = "Acá vas a poder calcular un viaje con origen y destino en el mapa. Se hace en el paso 6.",
                modifier = modifier,
            )
            Pestana.HISTORIAL -> PantallaPendiente(
                titulo = "Historial",
                texto = "Acá van a aparecer los viajes terminados, con los totales del día y del mes. Se hace en el paso 5.",
                modifier = modifier,
            )
            Pestana.AJUSTES -> ConfigScreen(repo = tarifaRepo, modifier = modifier)
        }
    }
}
