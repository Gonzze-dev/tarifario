package com.remis.taximetro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.red.ControlPresupuesto
import com.remis.taximetro.red.Extremo
import com.remis.taximetro.red.Lugar
import com.remis.taximetro.red.TipoLugar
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
    var guardandoEn by remember { mutableStateOf<Extremo?>(null) }

    Column(modifier) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(desplazamiento)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Presupuesto", style = MaterialTheme.typography.headlineMedium)

            CampoDireccion(Extremo.DESDE, ui, control, onGuardar = { guardandoEn = Extremo.DESDE })
            CampoDireccion(Extremo.HASTA, ui, control, onGuardar = { guardandoEn = Extremo.HASTA })

            ui.esperandoToque?.let { e ->
                Cartel(
                    "Tocá en el mapa la cuadra exacta de «${ui.texto(e).trim()}».",
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (ui.calculandoRuta) LinearProgressIndicator(Modifier.fillMaxWidth())
            ui.error?.let {
                Cartel(it, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            }

            // Tocar el mapa marca el origen o el destino.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tocar el mapa marca:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Selector("A  Desde", (ui.esperandoToque ?: ui.marcaMapa) == Extremo.DESDE) { control.marcarCon(Extremo.DESDE) }
                Selector("B  Hasta", (ui.esperandoToque ?: ui.marcaMapa) == Extremo.HASTA) { control.marcarCon(Extremo.HASTA) }
            }
            MapaOsm(
                desde = ui.desde,
                hasta = ui.hasta,
                ruta = ui.ruta,
                enfoque = ui.enfoque,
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
                val d = tarifa.calcular(ruta.metros, (ui.minutosEspera.toLongOrNull() ?: 0L) * 60)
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

            if (ui.guardados.isNotEmpty()) MisLugares(ui.guardados, control::borrarGuardado)
        }

        // Franja fija con el precio: se ve siempre, sin tener que bajar más allá del mapa.
        val ruta = ui.ruta
        if (ruta != null && tarifa != null) {
            val d = tarifa.calcular(ruta.metros, (ui.minutosEspera.toLongOrNull() ?: 0L) * 60)
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { scope.launch { desplazamiento.animateScrollTo(desplazamiento.maxValue) } },
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Precio estimado", style = MaterialTheme.typography.labelLarge)
                        Text(pesos(d.total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(cuadras(d.cuadras), style = MaterialTheme.typography.titleMedium)
                        Text("${miles(ruta.metros.roundToLong())} m · ver detalle", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    guardandoEn?.let { e ->
        DialogoGuardar(
            sugerido = ui.texto(e).trim(),
            onGuardar = { nombre ->
                control.guardarLugar(e, nombre)
                guardandoEn = null
            },
            onCancelar = { guardandoEn = null },
        )
    }
}

/** Campo de dirección: mientras se escribe aparecen sugerencias debajo (primero los lugares guardados). */
@Composable
private fun CampoDireccion(e: Extremo, ui: UiPresupuesto, control: ControlPresupuesto, onGuardar: () -> Unit) {
    val foco = LocalFocusManager.current
    val texto = ui.texto(e)
    val lugar = ui.lugar(e)
    val letra = if (e == Extremo.DESDE) "A" else "B"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = texto,
            onValueChange = { control.cambiarTexto(e, it) },
            label = { Text(if (e == Extremo.DESDE) "Desde" else "Hasta") },
            placeholder = { Text("Calle y número, lugar o barrio") },
            prefix = { Text("$letra  ") },
            trailingIcon = {
                if (texto.isNotEmpty()) TextButton(onClick = { control.cambiarTexto(e, "") }) { Text("✕") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }),
            textStyle = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (!it.isFocused && ui.sugerenciasPara == e) control.cerrarSugerencias() },
        )

        if (ui.sugerenciasPara == e) {
            Sugerencias(
                lugares = ui.sugerencias,
                buscando = ui.buscando,
                textoCorto = texto.trim().length < 3,
                onElegir = {
                    // Primero se elige y después se cierra el teclado (al perder el foco se cierran las sugerencias).
                    control.elegirSugerencia(e, it)
                    foco.clearFocus()
                },
            )
        }

        // Un punto puesto que no está guardado: se puede guardar en "Mis lugares".
        if (lugar != null && lugar.tipo != TipoLugar.GUARDADO && lugar.nombre != "Buscando dirección…") {
            TextButton(onClick = onGuardar) { Text("★ Guardar en Mis lugares") }
        }
    }
}

@Composable
private fun Sugerencias(lugares: List<Lugar>, buscando: Boolean, textoCorto: Boolean, onElegir: (Lugar) -> Unit) {
    if (lugares.isEmpty() && !buscando && textoCorto) return
    Card(Modifier.fillMaxWidth()) {
        Column {
            lugares.forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onElegir(l) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text((if (l.tipo == TipoLugar.GUARDADO) "★ " else "") + l.nombre, style = MaterialTheme.typography.bodyLarge)
                    val detalle = l.detalle ?: when (l.tipo) {
                        TipoLugar.GUARDADO -> "Mis lugares"
                        TipoLugar.CALLE -> "Calle: elegila y tocá la cuadra en el mapa"
                        else -> null
                    }
                    if (detalle != null) {
                        Text(detalle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (buscando) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("  Buscando…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (lugares.isEmpty()) {
                Text(
                    "No encontré coincidencias. Podés tocar el punto en el mapa.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MisLugares(lugares: List<Lugar>, onBorrar: (String) -> Unit) {
    var aBorrar by remember { mutableStateOf<String?>(null) }
    Seccion("Mis lugares") {
        Text(
            "Aparecen primero al escribir. Para agregar uno, marcalo en el mapa y tocá «Guardar en Mis lugares».",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        lugares.forEach { l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("★ ${l.nombre}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { aBorrar = l.nombre }) { Text("Borrar") }
            }
        }
    }
    aBorrar?.let { nombre ->
        AlertDialog(
            onDismissRequest = { aBorrar = null },
            title = { Text("¿Borrar «$nombre»?") },
            text = { Text("Se saca de Mis lugares.") },
            confirmButton = {
                TextButton(onClick = {
                    onBorrar(nombre)
                    aBorrar = null
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { aBorrar = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun DialogoGuardar(sugerido: String, onGuardar: (String) -> Unit, onCancelar: () -> Unit) {
    var nombre by remember { mutableStateOf(sugerido) }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Guardar en Mis lugares") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nombre con el que va a aparecer al escribir (por ejemplo «Casa» o la dirección).")
                OutlinedTextField(value = nombre, onValueChange = { nombre = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(nombre) }, enabled = nombre.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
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
private fun Cartel(texto: String, fondo: androidx.compose.ui.graphics.Color, letra: androidx.compose.ui.graphics.Color) {
    Surface(color = fondo, contentColor = letra, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(12.dp))
    }
}
