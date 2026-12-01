package com.remis.taximetro.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.LimitesTarifa
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Redondeo
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.datos.TarifaRepo
import kotlinx.coroutines.launch

@Composable
fun ConfigScreen(repo: TarifaRepo, modifier: Modifier = Modifier) {
    val guardada by repo.tarifa.collectAsStateWithLifecycle(initialValue = null)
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
            modifier = modifier,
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
    var redondeo by mutableStateOf(t.redondeo)
}

@Composable
private fun FormularioTarifa(guardada: Tarifa, onGuardar: (Tarifa) -> Unit, modifier: Modifier = Modifier) {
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
        redondeo = b.redondeo,
    )
    val hayCambios = nueva != guardada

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

        TarjetaEjemplo(nueva)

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
            OutlinedButton(
                onClick = {
                    foco.clearFocus()
                    b = Borrador(guardada)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text("Descartar cambios")
            }
        }

        TarjetaBateria()
        Spacer(Modifier.height(8.dp))
    }
}

/** "10 cuadras + 8 min de espera = …", calculado con lo que está escrito, antes de guardar. */
@Composable
private fun TarjetaEjemplo(tarifa: Tarifa?) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ejemplo: 10 cuadras + 8 min de espera", style = MaterialTheme.typography.titleMedium)
            if (tarifa == null) {
                Text("Corregí los campos en rojo para ver el ejemplo.", style = MaterialTheme.typography.bodyLarge)
            } else {
                val minutosEjemplo = 8
                val d = tarifa.calcular(
                    metros = 10.0 * tarifa.metrosPorCuadra,
                    segundosEspera = minutosEjemplo * 60L,
                )
                val cobrables = (minutosEjemplo - tarifa.minutosGratis).coerceAtLeast(0)
                val bloques = if (d.bloquesEspera == 1L) "1 bloque" else "${d.bloquesEspera} bloques"
                val deCuanto = if (tarifa.minutosPorBloque == 1) "" else " de ${tarifa.minutosPorBloque} min"

                LineaImporte("Bajada de bandera", d.bandera)
                LineaImporte("${d.cuadras} cuadras × ${pesos(tarifa.precioCuadra)}", d.importeCuadras)
                LineaImporte(
                    "Espera: $minutosEjemplo min − ${tarifa.minutosGratis} gratis = $cobrables min → " +
                        "$bloques$deCuanto × ${pesos(tarifa.precioBloque)}",
                    d.importeEspera,
                )
                if (d.total != d.subtotal) LineaImporte("Sin redondear", d.subtotal)
                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.3f))
                LineaImporte("Total", d.total, destacado = true)
            }
        }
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
        OutlinedButton(
            onClick = { Sistema.abrirAjustesDeLaApp(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text("Abrir ajustes de la app")
        }
    }
}
