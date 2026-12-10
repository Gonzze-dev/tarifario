package com.remis.taximetro.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.LimitesTarifa
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Redondeo
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.datos.AjustesRepo
import com.remis.taximetro.datos.ModoTema
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.red.ControlActualizacion
import kotlinx.coroutines.launch

/** Cambios en la tarifa que todavía no se guardaron. [nueva] es null si hay campos con error. */
data class CambiosTarifa(val nueva: Tarifa?)

@Composable
fun ConfigScreen(
    repo: TarifaRepo,
    ajustes: AjustesRepo,
    actualizacion: ControlActualizacion,
    onCambiosSinGuardar: (CambiosTarifa?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val guardada by repo.tarifa.collectAsStateWithLifecycle(initialValue = null)
    val tema by ajustes.tema.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val tarifa = guardada
    if (tarifa == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        FormularioTarifa(
            guardada = tarifa,
            onGuardar = { nueva ->
                scope.launch {
                    repo.guardar(nueva)
                    Toast.makeText(context, "Tarifa guardada", Toast.LENGTH_SHORT).show()
                }
            },
            onCambiosSinGuardar = onCambiosSinGuardar,
            modifier = modifier,
        ) {
            tema?.let { actual -> SeccionTema(actual, onElegir = { scope.launch { ajustes.guardarTema(it) } }) }
            SeccionActualizacion(actualizacion)
        }
    }
}

/** Claro u oscuro. Se aplica al elegirlo, sin el botón de guardar (que es de la tarifa). */
@Composable
private fun SeccionTema(actual: ModoTema, onElegir: (ModoTema) -> Unit) {
    Seccion("Tema") {
        OpcionUnica(
            opciones = listOf(
                ModoTema.SISTEMA to "Igual que el celular",
                ModoTema.CLARO to "Claro",
                ModoTema.OSCURO to "Oscuro",
            ),
            seleccion = actual,
            onSeleccion = onElegir,
        )
    }
}

/** Lo que se está escribiendo, todavía sin guardar. */
private class Borrador(t: Tarifa) {
    var bandera by mutableStateOf(t.bandera.toString())
    var precioCuadra by mutableStateOf(t.precioCuadra.toString())
    var metrosPorCuadra by mutableStateOf(t.metrosPorCuadra.toString())
    var minutosGratis by mutableStateOf(t.minutosGratis.toString())
    var minutosPorBloque by mutableStateOf(t.minutosPorBloque.toString())
    var precioBloque by mutableStateOf(t.precioBloque.toString())
    var modoEspera by mutableStateOf(t.modoEspera)
    var segundosParado by mutableStateOf(t.segundosParado.toString())
    var cortarEsperaAlAndar by mutableStateOf(t.cortarEsperaAlAndar)
    var redondeo by mutableStateOf(t.redondeo)
}

@Composable
private fun FormularioTarifa(
    guardada: Tarifa,
    onGuardar: (Tarifa) -> Unit,
    onCambiosSinGuardar: (CambiosTarifa?) -> Unit,
    modifier: Modifier = Modifier,
    otrasSecciones: @Composable () -> Unit,
) {
    var b by remember(guardada) { mutableStateOf(Borrador(guardada)) }
    // Al guardar o descartar se suelta el campo activo: cierra el teclado y evita que la pantalla salte hacia él.
    val foco = LocalFocusManager.current

    val errBandera = LimitesTarifa.error(b.bandera, LimitesTarifa.PESOS)
    val errPrecioCuadra = LimitesTarifa.error(b.precioCuadra, LimitesTarifa.PESOS)
    val errMetros = LimitesTarifa.error(b.metrosPorCuadra, LimitesTarifa.METROS_POR_CUADRA)
    val errGratis = LimitesTarifa.error(b.minutosGratis, LimitesTarifa.MINUTOS_GRATIS)
    val errBloque = LimitesTarifa.error(b.minutosPorBloque, LimitesTarifa.MINUTOS_POR_BLOQUE)
    val errPrecioBloque = LimitesTarifa.error(b.precioBloque, LimitesTarifa.PESOS)
    val automatica = b.modoEspera == ModoEspera.AUTOMATICA
    // Con espera manual el campo de segundos no se usa: si quedó mal escrito, se conserva el valor guardado.
    val errParado = LimitesTarifa.error(b.segundosParado, LimitesTarifa.SEGUNDOS_PARADO).takeIf { automatica }

    val hayErrores = listOf(errBandera, errPrecioCuadra, errMetros, errGratis, errBloque, errPrecioBloque, errParado)
        .any { it != null }
    val nueva: Tarifa? = if (hayErrores) null else Tarifa(
        bandera = b.bandera.toLong(),
        precioCuadra = b.precioCuadra.toLong(),
        metrosPorCuadra = b.metrosPorCuadra.toInt(),
        minutosGratis = b.minutosGratis.toInt(),
        minutosPorBloque = b.minutosPorBloque.toInt(),
        precioBloque = b.precioBloque.toLong(),
        modoEspera = b.modoEspera,
        segundosParado = if (automatica) b.segundosParado.toInt() else
            b.segundosParado.toIntOrNull()?.takeIf { it.toLong() in LimitesTarifa.SEGUNDOS_PARADO } ?: guardada.segundosParado,
        cortarEsperaAlAndar = b.cortarEsperaAlAndar,
        redondeo = b.redondeo,
    )
    val hayCambios = nueva != guardada

    // Se avisa afuera si hay cambios sin guardar, para preguntar antes de cambiar de pestaña.
    val avisar by rememberUpdatedState(onCambiosSinGuardar)
    LaunchedEffect(hayCambios, nueva) { avisar(if (hayCambios) CambiosTarifa(nueva) else null) }
    DisposableEffect(Unit) { onDispose { avisar(null) } }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Configuración", style = MaterialTheme.typography.headlineMedium)

        Seccion("Tarifa") {
            CampoNumero("Bajada de bandera", b.bandera, { b.bandera = it }, errBandera, prefijo = "$ ")
            CampoNumero("Precio por cuadra", b.precioCuadra, { b.precioCuadra = it }, errPrecioCuadra, prefijo = "$ ")
            CampoNumero("Metros por cuadra", b.metrosPorCuadra, { b.metrosPorCuadra = it }, errMetros, sufijo = "m")
        }

        Seccion("Espera") {
            CampoNumero("Minutos de espera gratis", b.minutosGratis, { b.minutosGratis = it }, errGratis, sufijo = "min")
            CampoNumero("Se cobra cada", b.minutosPorBloque, { b.minutosPorBloque = it }, errBloque, sufijo = "min")
            CampoNumero("Precio de cada bloque", b.precioBloque, { b.precioBloque = it }, errPrecioBloque, prefijo = "$ ")
            Text("Cómo se activa la espera", style = MaterialTheme.typography.titleMedium)
            OpcionUnica(
                opciones = listOf(
                    ModoEspera.MANUAL to "Manual, con el botón ESPERA",
                    ModoEspera.AUTOMATICA to "Automática, al quedar parado",
                ),
                seleccion = b.modoEspera,
                onSeleccion = { b.modoEspera = it },
            )
            if (automatica) {
                CampoNumero(
                    "Arranca después de estar parado",
                    b.segundosParado,
                    { b.segundosParado = it },
                    errParado,
                    sufijo = "seg",
                )
            } else {
                OpcionSiNo(
                    texto = "Quitar la espera sola al seguir el viaje",
                    detalle = "Cuando el auto vuelve a andar, la espera se corta sin tocar SEGUIR.",
                    activada = b.cortarEsperaAlAndar,
                    onCambio = { b.cortarEsperaAlAndar = it },
                )
            }
        }

        Seccion("Redondeo del total") {
            OpcionUnica(
                opciones = listOf(
                    Redondeo.EXACTO to "Exacto, sin redondear",
                    Redondeo.A_10 to "A \$10",
                    Redondeo.A_50 to "A \$50",
                    Redondeo.A_100 to "A \$100",
                ),
                seleccion = b.redondeo,
                onSeleccion = { b.redondeo = it },
            )
        }

        Button(
            onClick = {
                foco.clearFocus()
                nueva?.let(onGuardar)
            },
            enabled = nueva != null && hayCambios,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        ) {
            Text(
                when {
                    nueva == null -> "Corregí los campos en rojo"
                    hayCambios -> "Guardar tarifa"
                    else -> "Tarifa guardada"
                },
            )
        }
        if (hayCambios) {
            BotonSecundario(
                onClick = {
                    foco.clearFocus()
                    b = Borrador(guardada)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text("Descartar cambios")
            }
        }

        otrasSecciones()
        TarjetaBateria()
        Spacer(Modifier.height(8.dp))
    }
}

/** Opción que se prende o se apaga; toda la fila es tocable. */
@Composable
private fun OpcionSiNo(texto: String, detalle: String, activada: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = activada, onValueChange = onCambio, role = Role.Switch)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyLarge)
            Text(detalle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = activada, onCheckedChange = null)
    }
}

@Composable
private fun TarjetaBateria() {
    val context = LocalContext.current
    var sinOptimizacion by remember { mutableStateOf(Sistema.sinOptimizacionBateria(context)) }
    LifecycleResumeEffect(Unit) {
        sinOptimizacion = Sistema.sinOptimizacionBateria(context)
        onPauseOrDispose { }
    }

    Seccion("Batería") {
        Text(
            if (sinOptimizacion) "✓ El ahorro de batería no limita a la app."
            else "✗ El ahorro de batería puede cortar el taxímetro con la pantalla apagada.",
            style = MaterialTheme.typography.bodyLarge,
            color = if (sinOptimizacion) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
        if (!sinOptimizacion) {
            Button(
                onClick = { Sistema.pedirSinOptimizacionBateria(context) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text("Quitar optimización de batería")
            }
        }
        val instrucciones = when (Sistema.fabricante) {
            Fabricante.SAMSUNG ->
                "En Samsung, además: Ajustes > Batería > Límites de uso en segundo plano > " +
                    "Apps que nunca se suspenden, y agregar Remis."
            Fabricante.MOTOROLA ->
                "En Motorola, además: abrí los ajustes de la app > Batería > Sin restricciones."
            Fabricante.OTRO ->
                "Si el teléfono tiene un ahorro de batería propio, permití que Remis funcione en segundo plano."
        }
        Text(instrucciones, style = MaterialTheme.typography.bodyMedium)
        BotonSecundario(
            onClick = { Sistema.abrirAjustesDeLaApp(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text("Abrir ajustes de la app")
        }
    }
}
