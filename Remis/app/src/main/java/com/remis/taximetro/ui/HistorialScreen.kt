package com.remis.taximetro.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remis.taximetro.calculo.CalendarioHistorial
import com.remis.taximetro.calculo.ExportarCsv
import com.remis.taximetro.calculo.Totales
import com.remis.taximetro.calculo.ViajeHistorial
import com.remis.taximetro.datos.HistorialRepo
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun HistorialScreen(repo: HistorialRepo, modifier: Modifier = Modifier) {
    val viajes by repo.viajes.collectAsStateWithLifecycle()
    val lista = viajes
    if (lista == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val calendario = remember { CalendarioHistorial() }
    val ahora = System.currentTimeMillis()
    val resumen = calendario.resumen(lista, ahora)

    var abierto by rememberSaveable { mutableStateOf<Long?>(null) }
    var aBorrar by remember { mutableStateOf<ViajeHistorial?>(null) }
    var borrarTodos by remember { mutableStateOf(false) }

    LazyColumn(
        modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Historial", style = MaterialTheme.typography.headlineMedium) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TarjetaTotal("Hoy", resumen.hoy, Modifier.weight(1f))
                TarjetaTotal(calendario.nombreMes(ahora).replaceFirstChar { it.titlecase() }, resumen.mes, Modifier.weight(1f))
            }
        }
        if (lista.isEmpty()) {
            item {
                Text(
                    "Todavía no hay viajes. Cuando termines uno, aparece acá.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Agrupados por día, el más nuevo arriba.
        var diaAnterior: String? = null
        lista.forEach { v ->
            val dia = calendario.tituloDia(v.inicioMs, ahora)
            if (dia != diaAnterior) {
                diaAnterior = dia
                item(key = "dia-$dia-${v.id}") {
                    Text(dia, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item(key = v.id) {
                FilaViaje(
                    v = v,
                    calendario = calendario,
                    abierto = abierto == v.id,
                    onTocar = { abierto = if (abierto == v.id) null else v.id },
                    onBorrar = { aBorrar = v },
                )
            }
        }

        if (lista.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(
                        onClick = { compartirCsv(context, lista, calendario) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    ) { Text("Exportar a CSV (WhatsApp, Drive…)") }
                    OutlinedButton(
                        onClick = { borrarTodos = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text("Borrar todos los viajes") }
                    Text(
                        "Los viajes quedan en el teléfono y entran en la copia de seguridad de Google.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    aBorrar?.let { v ->
        Confirmar(
            titulo = "¿Borrar este viaje?",
            texto = "${calendario.tituloDia(v.inicioMs, ahora)} ${calendario.hora(v.inicioMs)} · ${pesos(v.desglose.total)}. No se puede deshacer.",
            onSi = {
                aBorrar = null
                scope.launch { repo.borrar(v.id) }
            },
            onNo = { aBorrar = null },
        )
    }
    if (borrarTodos) {
        Confirmar(
            titulo = "¿Borrar TODOS los viajes?",
            texto = "Se borran los ${lista.size} viajes del historial. No se puede deshacer. Si querés guardarlos, exportalos antes.",
            onSi = {
                borrarTodos = false
                scope.launch { repo.borrarTodos() }
            },
            onNo = { borrarTodos = false },
        )
    }
}

@Composable
private fun TarjetaTotal(titulo: String, t: Totales, modifier: Modifier = Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(titulo, style = MaterialTheme.typography.labelLarge)
            Text(pesos(t.pesos), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (t.viajes == 1) "1 viaje" else "${t.viajes} viajes", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun FilaViaje(
    v: ViajeHistorial,
    calendario: CalendarioHistorial,
    abierto: Boolean,
    onTocar: () -> Unit,
    onBorrar: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onTocar)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${calendario.hora(v.inicioMs)} a ${calendario.hora(v.finMs)}" + if (v.simulado) " · simulado" else "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val espera = if (v.segundosEspera > 0) " · espera ${minutosSegundos(v.segundosEspera)}" else ""
                    Text(
                        "${cuadras(v.desglose.cuadras)}$espera",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(pesos(v.desglose.total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            if (abierto) {
                DetalleDesglose(v.desglose, v.tarifa)
                Text(
                    "${miles(v.metros)} m · ${duracion(v.segundosTotales)} de viaje",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onBorrar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Borrar este viaje") }
            }
        }
    }
}

@Composable
private fun Confirmar(titulo: String, texto: String, onSi: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(titulo) },
        text = { Text(texto, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(
                onClick = onSi,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Borrar") }
        },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancelar") } },
    )
}

/** Arma el CSV y abre el menú de compartir del teléfono (WhatsApp, Drive, correo…). */
private fun compartirCsv(context: Context, viajes: List<ViajeHistorial>, calendario: CalendarioHistorial) {
    runCatching {
        val carpeta = File(context.cacheDir, "exportes").apply { mkdirs() }
        val nombre = "remis-viajes-${calendario.fecha(System.currentTimeMillis()).replace('/', '-')}.csv"
        val archivo = File(carpeta, nombre).apply { writeText(ExportarCsv.generar(viajes, calendario)) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.archivos", archivo)
        val enviar = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Viajes de remis")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(enviar, "Exportar viajes"))
    }.onFailure {
        Toast.makeText(context, "No se pudo exportar: ${it.message}", Toast.LENGTH_LONG).show()
    }
}
