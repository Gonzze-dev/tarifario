package com.remis.taximetro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.EstadoViaje
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.calculo.Taximetro
import com.remis.taximetro.datos.ViajeGuardado
import com.remis.taximetro.gps.ControlViaje
import com.remis.taximetro.gps.UiViaje
import com.remis.taximetro.prueba.Prueba
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun TaximetroScreen(
    control: ControlViaje,
    permisos: EstadoPermisos,
    onPedirPermisos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by control.ui.collectAsStateWithLifecycle()
    val estado = ui.estado
    val t = ui.tarifa
    when {
        estado == null || t == null -> PantallaInicio(
            ui = ui,
            permisos = permisos,
            onIniciar = control::iniciar,
            onContinuar = control::continuarPendiente,
            onTerminarPendiente = control::terminarPendiente,
            onDescartar = control::descartarPendiente,
            onPedirPermisos = onPedirPermisos,
            modifier = modifier,
        )
        ui.enCurso -> PantallaEnCurso(
            ui = ui,
            estado = estado,
            tarifa = t,
            onEspera = control::alternarEspera,
            onTerminar = control::terminar,
            modifier = modifier,
        )
        else -> PantallaTerminado(
            ui = ui,
            estado = estado,
            tarifa = t,
            onNuevo = control::nuevoViaje,
            onReanudar = control::reanudar,
            modifier = modifier,
        )
    }
}

// --- Antes de iniciar ---

@Composable
private fun PantallaInicio(
    ui: UiViaje,
    permisos: EstadoPermisos,
    onIniciar: () -> Unit,
    onContinuar: () -> Unit,
    onTerminarPendiente: () -> Unit,
    onDescartar: () -> Unit,
    onPedirPermisos: () -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Taxímetro", style = MaterialTheme.typography.headlineMedium)

            ui.pendiente?.let { TarjetaPendiente(it, onContinuar, onTerminarPendiente, onDescartar) }

            if (!permisos.todoOk) TarjetaPermisos(permisos, onPedirPermisos)

            // El círculo queda en el medio del espacio libre (con la pantalla vacía, en el medio de la pantalla).
            Spacer(Modifier.weight(1f))
            val puedeIniciar = permisos.ubicacionPrecisa && ui.pendiente == null
            BotonIniciar(habilitado = puedeIniciar, onClick = onIniciar, modifier = Modifier.align(Alignment.CenterHorizontally))
            when {
                ui.pendiente != null -> Aviso("Primero elegí qué hacer con el viaje sin terminar.")
                !permisos.ubicacionPrecisa -> Aviso("Para iniciar hace falta el permiso de ubicación precisa.")
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** Círculo grande del color del fondo, con el contorno y la letra del color de acento. */
@Composable
private fun BotonIniciar(habilitado: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (habilitado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick,
        enabled = habilitado,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background,
        contentColor = color,
        border = BorderStroke(8.dp, color),
        modifier = modifier.size(260.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text("INICIAR", fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun TarjetaPendiente(
    guardado: ViajeGuardado,
    onContinuar: () -> Unit,
    onTerminar: () -> Unit,
    onDescartar: () -> Unit,
) {
    // Cómo estaba el viaje la última vez que se guardó.
    val e = remember(guardado) { Taximetro.restaurar(guardado.instantanea).estado(guardado.guardadoMs) }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Quedó un viaje sin terminar", style = MaterialTheme.typography.titleLarge)
            Text(
                "Empezó a las ${hora(guardado.instantanea.inicioMs)}. Hasta las ${hora(guardado.guardadoMs)} " +
                    "llevaba ${pesos(e.desglose.total)} (${cuadras(e.desglose.cuadras)}" +
                    (if (e.segundosEspera > 0) ", espera ${minutosSegundos(e.segundosEspera)}" else "") + ").",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = onContinuar, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                Text("Continuar viaje")
            }
            BotonSecundario(onClick = onTerminar, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Terminar y guardar")
            }
            BotonSecundario(onClick = onDescartar, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Descartar")
            }
        }
    }
}

// --- En viaje ---

@Composable
private fun PantallaEnCurso(
    ui: UiViaje,
    estado: EstadoViaje,
    tarifa: Tarifa,
    onEspera: () -> Unit,
    onTerminar: () -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AvisoGps(ui, estado)

                // Total
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("TOTAL", style = MaterialTheme.typography.titleMedium)
                        Text(
                            pesos(estado.desglose.total),
                            fontSize = 72.sp,
                            lineHeight = 80.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Las tres tarjetas con la misma altura, aunque Cuadras tenga una línea más.
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dato("Cuadras", "${estado.desglose.cuadras}", "${miles(estado.metros.roundToInt().toLong())} m", Modifier.weight(1f))
                    Dato("Espera", minutosSegundos(estado.segundosEspera), null, Modifier.weight(1f))
                    Dato("Tiempo", duracion(estado.segundosTotales), null, Modifier.weight(1f))
                }

                if (estado.esperando) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "ESPERA CONTANDO",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 16.dp),
            ) {
                if (tarifa.modoEspera == ModoEspera.MANUAL) {
                    Button(
                        onClick = onEspera,
                        shape = RoundedCornerShape(28.dp),
                        colors = if (estado.esperando) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                    ) {
                        Text(
                            if (estado.esperando) "SEGUIR" else "ESPERA",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                BotonMantener("TERMINAR", onCompletar = onTerminar, modifier = Modifier.fillMaxWidth().height(80.dp))
                Text(
                    "Mantené apretado TERMINAR para cerrar el viaje",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AvisoGps(ui: UiViaje, estado: EstadoViaje) {
    val (texto, malo) = when {
        ui.errorGps -> "No se pudo usar el GPS. Revisá el permiso de ubicación." to true
        ui.gpsApagado -> "La ubicación del teléfono está apagada. Prendela para medir." to true
        estado.sinSenal -> "Sin señal GPS. El viaje sigue; se suma al volver la señal." to true
        estado.velocidadKmh == null -> "Buscando GPS…" to false
        else -> {
            val precision = estado.precisionM?.let { "±${it.roundToInt()} m" } ?: "sin dato"
            "GPS $precision · ${estado.velocidadKmh.roundToInt()} km/h" to false
        }
    }
    val simulacion = Prueba.simulando?.let { "SIMULACIÓN «$it» · " } ?: ""
    Surface(
        color = if (malo) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (malo) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            simulacion + texto,
            style = if (malo) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Dato(titulo: String, valor: String, detalle: String?, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxHeight()) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(titulo, style = MaterialTheme.typography.labelLarge)
            Text(valor, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            if (detalle != null) Text(detalle, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

// --- Terminado ---

@Composable
private fun PantallaTerminado(
    ui: UiViaje,
    estado: EstadoViaje,
    tarifa: Tarifa,
    onNuevo: () -> Unit,
    onReanudar: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Viaje terminado", style = MaterialTheme.typography.headlineMedium)
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetalleDesglose(estado.desglose, tarifa)
            }
        }
        Text(
            "${miles(estado.metros.roundToInt().toLong())} m recorridos · ${duracion(estado.segundosTotales)} de viaje",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onNuevo,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().height(80.dp),
        ) {
            Text("NUEVO VIAJE", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        val hasta = ui.reanudarHastaMs
        if (hasta != null) {
            var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(hasta) {
                while (ahora < hasta) {
                    delay(250)
                    ahora = System.currentTimeMillis()
                }
            }
            val quedan = ((hasta - ahora + 999) / 1000).coerceAtLeast(0)
            if (quedan > 0) {
                BotonSecundario(onClick = onReanudar, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                    Text("Reanudar el viaje ($quedan s)")
                }
            }
        }
    }
}

// --- Comunes ---

@Composable
private fun Aviso(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Button(onClick = onPedirPermisos, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Dar permisos")
        }
        Text(
            "Si no aparece la pregunta, activalos a mano desde los ajustes de la app.",
            style = MaterialTheme.typography.bodyMedium,
        )
        BotonSecundario(
            onClick = { Sistema.abrirAjustesDeLaApp(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text("Abrir ajustes de la app")
        }
    }
}

@Composable
private fun colorEstado(ok: Boolean) =
    if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
