package com.remis.taximetro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.remis.taximetro.calculo.Desglose
import com.remis.taximetro.calculo.Tarifa

/** Tarjeta con título, para agrupar campos. */
@Composable
fun Seccion(titulo: String, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleLarge)
            contenido()
        }
    }
}

/** Campo numérico grande: solo acepta dígitos y muestra el error debajo. */
@Composable
fun CampoNumero(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
    prefijo: String? = null,
    sufijo: String? = null,
    habilitado: Boolean = true,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> onCambio(nuevo.filter(Char::isDigit).take(9)) },
        label = { Text(etiqueta) },
        prefix = prefijo?.let { { Text(it) } },
        suffix = sufijo?.let { { Text(it) } },
        isError = error != null && habilitado,
        supportingText = if (error != null && habilitado) ({ Text(error) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        singleLine = true,
        enabled = habilitado,
        textStyle = MaterialTheme.typography.titleLarge,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Lista de opciones con botones redondos; toda la fila es tocable. */
@Composable
fun <T> OpcionUnica(
    opciones: List<Pair<T, String>>,
    seleccion: T,
    onSeleccion: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.selectableGroup()) {
        opciones.forEach { (valor, texto) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(selected = valor == seleccion, onClick = { onSeleccion(valor) }, role = Role.RadioButton)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = valor == seleccion, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(texto, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Fila "concepto ........ importe". */
@Composable
fun LineaImporte(concepto: String, importe: Long, destacado: Boolean = false) {
    val estilo = if (destacado) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(concepto, style = estilo, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(pesos(importe), style = estilo, fontWeight = if (destacado) FontWeight.Bold else FontWeight.Medium)
    }
}

/** Cuenta completa: bandera, cuadras, espera, redondeo y total. La espera se omite si no hubo. */
@Composable
fun DetalleDesglose(d: Desglose, t: Tarifa) {
    LineaImporte("Bajada de bandera", d.bandera)
    LineaImporte("${cuadras(d.cuadras)} × ${pesos(t.precioCuadra)}", d.importeCuadras)
    if (d.segundosEspera > 0) {
        val bloques = if (d.bloquesEspera == 1L) "1 bloque" else "${d.bloquesEspera} bloques"
        val deCuanto = if (t.minutosPorBloque == 1) "" else " de ${t.minutosPorBloque} min"
        LineaImporte(
            "Espera ${minutosSegundos(d.segundosEspera)} − ${t.minutosGratis} min gratis → " +
                "$bloques$deCuanto × ${pesos(t.precioBloque)}",
            d.importeEspera,
        )
    }
    if (d.total != d.subtotal) LineaImporte("Sin redondear", d.subtotal)
    HorizontalDivider(color = LocalContentColor.current.copy(alpha = 0.3f))
    LineaImporte("Total", d.total, destacado = true)
}

/** Pantalla de una pestaña que todavía no está hecha. */
@Composable
fun PantallaPendiente(titulo: String, texto: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(titulo, style = MaterialTheme.typography.headlineMedium)
        Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Botón secundario: fondo transparente, letra y borde del color del texto de alrededor
 * (oscuro sobre blanco, verde oscuro dentro de una tarjeta verde), para que no se vea apagado.
 */
@Composable
fun BotonSecundario(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val color = LocalContentColor.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(1.5.dp, color.copy(alpha = if (enabled) 0.45f else 0.15f)),
        modifier = modifier,
        content = content,
    )
}
