package com.remis.taximetro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
            onSalirSinGuardar = control::salirSinGuardar,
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
            BotonIniciar(habilitado = puedeIniciar, onIniciar = onIniciar, modifier = Modifier.align(Alignment.CenterHorizontally))
            when {
                ui.pendiente != null -> Aviso("Primero elegí qué hacer con el viaje sin terminar.")
                !permisos.ubicacionPrecisa -> Aviso("Para iniciar hace falta el permiso de ubicación precisa.")
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Círculo grande del color del fondo, con el contorno y la letra del color de acento.
 * Hay que mantenerlo apretado [DURACION_INICIAR_MS]: mientras tanto se llena de verde claro desde abajo.
 */
@Composable
private fun BotonIniciar(habilitado: Boolean, onIniciar: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val color = if (habilitado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val relleno = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
    val progreso = remember { Animatable(0f) }
    val alIniciar by rememberUpdatedState(onIniciar)
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .size(260.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.background)
            // El borde va después del relleno en la cadena, así se dibuja encima.
            .border(8.dp, color, CircleShape)
            .drawBehind {
                val alto = size.height * progreso.value
                drawRect(relleno, topLeft = Offset(0f, size.height - alto), size = Size(size.width, alto))
            }
            .then(
                if (habilitado) {
                    Modifier.mantenerApretado(progreso, DURACION_INICIAR_MS, scope) {
                        Sistema.vibrar(context)
                        alIniciar()
                    }
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "INICIAR. Mantener apretado."
                if (!habilitado) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("INICIAR", color = color, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

private const val DURACION_INICIAR_MS = 300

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
    onSalirSinGuardar: () -> Unit,
    modifier: Modifier,
) {
    var confirmarSalida by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("En viaje", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { confirmarSalida = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    ) {
                        Text("Salir sin guardar")
                    }
                }

                AvisoGps(ui, estado)

                // Total
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("TOTAL", style = MaterialTheme.typography.titleMedium)
                        TotalAnimado(estado.desglose.total)
                    }
                }

                // Las tres tarjetas con la misma altura, aunque Cuadras tenga una línea más.
                // Mientras la espera cuenta, su tarjeta se pone verde.
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dato("Cuadras", "${estado.desglose.cuadras}", "${miles(estado.metros.roundToInt().toLong())} m", Modifier.weight(1f))
                    Dato("Espera", minutosSegundos(estado.segundosEspera), null, Modifier.weight(1f), resaltado = estado.esperando)
                    Dato("Tiempo", duracion(estado.segundosTotales), null, Modifier.weight(1f))
                }
            }

            // ESPERA / SEGUIR y TERMINAR uno al lado del otro (con espera automática, TERMINAR solo).
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                if (tarifa.modoEspera == ModoEspera.MANUAL) {
                    Button(
                        onClick = onEspera,
                        shape = RoundedCornerShape(28.dp),
                        colors = if (estado.esperando) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(80.dp),
                    ) {
                        Text(
                            if (estado.esperando) "SEGUIR" else "ESPERA",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                BotonMantener("TERMINAR", onCompletar = onTerminar, modifier = Modifier.weight(1f).height(80.dp))
            }
        }
    }

    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            title = { Text("¿Salir sin guardar?") },
            text = { Text("El viaje se cierra y no queda en el historial.", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmarSalida = false
                        onSalirSinGuardar()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Salir sin guardar")
                }
            },
            dismissButton = { TextButton(onClick = { confirmarSalida = false }) { Text("Volver") } },
        )
    }
}

/** Un carácter del total y el total al que pertenece, para saber si el cambio fue para arriba. */
private data class CeldaTotal(val caracter: Char, val total: Long)

/**
 * El total en grande. Cuando sube, los dígitos que cambian ruedan hacia arriba, como un cuentakilómetros.
 * Los dígitos se ubican desde la derecha: al pasar de 9.950 a 10.000 las unidades siguen siendo unidades.
 */
@Composable
private fun TotalAnimado(total: Long) {
    val texto = pesos(total)
    // Dígitos del mismo ancho, así el número no baila mientras rueda.
    val estilo = LocalTextStyle.current.copy(
        fontSize = 72.sp,
        lineHeight = 80.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val digitos = miles(total)
    Row(Modifier.clearAndSetSemantics { contentDescription = texto }) {
        Text("$ ", style = estilo, maxLines = 1)
        digitos.forEachIndexed { i, caracter ->
            key(digitos.length - 1 - i) {
                AnimatedContent(
                    targetState = CeldaTotal(caracter, total),
                    // El dígito rueda dentro de su renglón: no se sale por arriba (sobre "TOTAL") ni por abajo.
                    modifier = Modifier.clipToBounds(),
                    contentKey = { it.caracter },
                    transitionSpec = {
                        if (targetState.total > initialState.total) {
                            (slideInVertically(tween(DURACION_RUEDA_MS)) { it } + fadeIn(tween(DURACION_RUEDA_MS)))
                                .togetherWith(
                                    slideOutVertically(tween(DURACION_RUEDA_MS)) { -it } + fadeOut(tween(DURACION_RUEDA_MS)),
                                )
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "digito del total",
                ) { celda ->
                    Text(celda.caracter.toString(), style = estilo, maxLines = 1)
                }
            }
        }
    }
}

private const val DURACION_RUEDA_MS = 400

/** Solo aparece si hay un problema con el GPS. */
@Composable
private fun AvisoGps(ui: UiViaje, estado: EstadoViaje) {
    val texto = when {
        ui.errorGps -> "No se pudo usar el GPS. Revisá el permiso de ubicación."
        ui.gpsApagado -> "La ubicación del teléfono está apagada. Prendela para medir."
        estado.sinSenal -> "Sin señal GPS. El viaje sigue; se suma al volver la señal."
        else -> return
    }
    val simulacion = Prueba.simulando?.let { "SIMULACIÓN «$it» · " } ?: ""
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            simulacion + texto,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Dato(titulo: String, valor: String, detalle: String?, modifier: Modifier = Modifier, resaltado: Boolean = false) {
    val colores = if (resaltado) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        CardDefaults.cardColors()
    }
    Card(modifier.fillMaxHeight(), colors = colores) {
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
