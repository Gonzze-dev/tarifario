package com.remis.taximetro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.red.ControlPresupuesto
import com.remis.taximetro.red.Extremo
import com.remis.taximetro.red.UiPresupuesto
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun PresupuestoScreen(control: ControlPresupuesto, tarifa: Tarifa?, modifier: Modifier = Modifier) {
    val ui by control.ui.collectAsStateWithLifecycle()
    val foco = LocalFocusManager.current
    val desplazamiento = rememberScrollState()
    val scope = rememberCoroutineScope()

    Column(modifier) {
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(desplazamiento)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Presupuesto", style = MaterialTheme.typography.headlineMedium)

        CampoDireccion("Desde", Extremo.DESDE, ui, control) { foco.clearFocus() }
        CampoDireccion("Hasta", Extremo.HASTA, ui, control) { foco.clearFocus() }

        if (ui.cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
        ui.error?.let { Aviso(it) }

        // Tocar el mapa marca el origen o el destino.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tocar el mapa marca:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Selector("A  Desde", ui.marcaMapa == Extremo.DESDE) { control.marcarCon(Extremo.DESDE) }
            Selector("B  Hasta", ui.marcaMapa == Extremo.HASTA) { control.marcarCon(Extremo.HASTA) }
        }
        MapaOsm(
            desde = ui.desde,
            hasta = ui.hasta,
            ruta = ui.ruta,
            onTocar = { lat, lon ->
                foco.clearFocus()
                control.tocarMapa(lat, lon)
            },
            modifier = Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(16.dp)),
        )
        Text(
            "Mapa © colaboradores de OpenStreetMap",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val ruta = ui.ruta
        if (ruta != null && tarifa != null) {
            OutlinedTextField(
                value = ui.minutosEspera,
                onValueChange = control::cambiarEspera,
                label = { Text("Minutos de espera estimados (opcional)") },
                suffix = { Text("min") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }),
                textStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(),
            )
            val espera = (ui.minutosEspera.toLongOrNull() ?: 0L) * 60
            val d = tarifa.calcular(ruta.metros, espera)
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Por calles: ${miles(ruta.metros.roundToLong())} m · unos ${(ruta.segundos / 60).roundToInt().coerceAtLeast(1)} min",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    DetalleDesglose(d, tarifa)
                }
            }
            Text(
                "Es un precio estimado. En el viaje, el taxímetro cobra lo que se ande de verdad.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = control::invertir,
                enabled = ui.desde != null && ui.hasta != null,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) { Text("Invertir A ⇄ B") }
            OutlinedButton(onClick = control::limpiar, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Text("Limpiar")
            }
        }
    }

    // Franja fija con el precio: se ve siempre, sin tener que bajar más allá del mapa.
    val ruta = ui.ruta
    if (ruta != null && tarifa != null) {
        val espera = (ui.minutosEspera.toLongOrNull() ?: 0L) * 60
        val d = tarifa.calcular(ruta.metros, espera)
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { scope.launch { desplazamiento.animateScrollTo(desplazamiento.maxValue) } },
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Precio estimado", style = MaterialTheme.typography.labelLarge)
                    Text(pesos(d.total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(cuadras(d.cuadras), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${miles(ruta.metros.roundToLong())} m · ver detalle",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun CampoDireccion(
    etiqueta: String,
    extremo: Extremo,
    ui: UiPresupuesto,
    control: ControlPresupuesto,
    alBuscar: () -> Unit,
) {
    val buscar = {
        alBuscar()
        control.buscar(extremo)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = ui.texto(extremo),
            onValueChange = { control.cambiarTexto(extremo, it) },
            label = { Text("$etiqueta (ej. San Martín 650)") },
            prefix = { Text(if (extremo == Extremo.DESDE) "A  " else "B  ") },
            trailingIcon = {
                TextButton(onClick = buscar, enabled = ui.texto(extremo).isNotBlank()) { Text("Buscar") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { buscar() }),
            textStyle = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        // Varios resultados: se elige de una lista.
        val resultados = ui.resultados
        if (resultados != null && ui.resultadosPara == extremo) {
            Card(Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        "¿Cuál de estos?",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                    resultados.forEachIndexed { i, lugar ->
                        if (i > 0) HorizontalDivider()
                        Text(
                            lugar.nombre,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { control.elegirResultado(lugar) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                    TextButton(onClick = control::cerrarResultados, modifier = Modifier.padding(start = 4.dp)) {
                        Text("Ninguno")
                    }
                }
            }
        }
    }
}

@Composable
private fun Selector(texto: String, elegido: Boolean, onClick: () -> Unit) {
    if (elegido) {
        Button(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(texto) }
    } else {
        OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(texto) }
    }
}

@Composable
private fun Aviso(texto: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(12.dp))
    }
}
