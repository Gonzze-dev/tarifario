package com.remis.taximetro.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.runtime.withFrameMillis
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
import com.remis.taximetro.ui.tema.colorTerminar
import kotlinx.coroutines.CoroutineScope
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
    duracionMs: Int = 700,
    colorFondo: Color = colorTerminar,
    colorTexto: Color = Color.White,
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
            .mantenerApretado(progreso, duracionMs, scope) {
                Sistema.vibrar(context)
                alCompletar()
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

/**
 * Mientras se mantiene apretado, [progreso] va de 0 a 1 en [duracionMs] y al llegar llama a [alCompletar].
 * Si se suelta antes, [progreso] vuelve a 0 y no pasa nada.
 */
fun Modifier.mantenerApretado(
    progreso: Animatable<Float, AnimationVector1D>,
    duracionMs: Int,
    scope: CoroutineScope,
    alCompletar: () -> Unit,
): Modifier = pointerInput(duracionMs) {
    awaitEachGesture {
        awaitFirstDown()
        val llenado = scope.launch {
            // El llenado sigue el reloj, no una animación: con las animaciones del teléfono apagadas
            // (accesibilidad, ahorro de batería) una animación termina al instante y el botón
            // se completaría con una apretada corta.
            val desde = progreso.value
            val inicioMs = SystemClock.uptimeMillis()
            while (progreso.value < 1f) {
                withFrameMillis { }
                val avance = desde + (SystemClock.uptimeMillis() - inicioMs).toFloat() / duracionMs
                progreso.snapTo(avance.coerceAtMost(1f))
            }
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
