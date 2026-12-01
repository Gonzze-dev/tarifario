package com.remis.taximetro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Botón que hay que mantener apretado [duracionMs] para que haga algo. Se llena mientras se aprieta
 * y vibra al completar; si se suelta antes, se vacía y no pasa nada.
 */
@Composable
fun BotonMantener(
    texto: String,
    onCompletar: () -> Unit,
    modifier: Modifier = Modifier,
    duracionMs: Int = 1500,
    colorFondo: Color = MaterialTheme.colorScheme.errorContainer,
    colorTexto: Color = MaterialTheme.colorScheme.onErrorContainer,
) {
    val context = LocalContext.current
    val progreso = remember { Animatable(0f) }
    val alCompletar by rememberUpdatedState(onCompletar)
    val scope = rememberCoroutineScope()
    val colorLlenado = colorTexto.copy(alpha = 0.28f)

    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(colorFondo)
            .drawBehind {
                drawRect(colorLlenado, size = size.copy(width = size.width * progreso.value))
            }
            .pointerInput(duracionMs) {
                awaitEachGesture {
                    awaitFirstDown()
                    val llenado = scope.launch {
                        val restante = ((1f - progreso.value) * duracionMs).toInt().coerceAtLeast(1)
                        progreso.animateTo(1f, tween(restante, easing = LinearEasing))
                        Sistema.vibrar(context)
                        alCompletar()
                        progreso.snapTo(0f)
                    }
                    waitForUpOrCancellation()
                    if (!llenado.isCompleted) {
                        llenado.cancel()
                        scope.launch { progreso.animateTo(0f, tween(250)) }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$texto. Mantener apretado."
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = colorTexto, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}
