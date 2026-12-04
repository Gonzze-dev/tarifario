package com.remis.taximetro.ui.tema

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Color de acento de toda la app (INICIAR, botones principales, pestaña elegida). */
val Acento = Color(0xFF1B7F3B)

// Siempre claro, aunque el celular esté en modo oscuro: fondo blanco, tarjetas gris clarito y un solo acento.
// Colores fijos (sin los del fondo de pantalla) para que se vea igual en todos los celulares.
private val Claro = lightColorScheme(
    primary = Acento,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2F3E7),
    onPrimaryContainer = Color(0xFF0B3A1B),
    secondary = Color(0xFF52615A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2F3E7),
    onSecondaryContainer = Color(0xFF0B3A1B),
    tertiary = Color(0xFF52615A),
    onTertiary = Color.White,
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFDE8E7),
    onErrorContainer = Color(0xFF8C1D18),
    background = Color.White,
    onBackground = Color(0xFF1A1C1E),
    surface = Color.White,
    onSurface = Color(0xFF1A1C1E),
    // Distinto de los colores de las tarjetas: si coincide, el texto de las tarjetas sale gris en lugar de negro.
    surfaceVariant = Color(0xFFE6E9ED),
    onSurfaceVariant = Color(0xFF5F6368),
    outline = Color(0xFFB9BEC5),
    outlineVariant = Color(0xFFE3E6EA),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE3E6EA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainer = Color(0xFFF6F7F9),
    surfaceContainerHigh = Color(0xFFF1F3F5),
    surfaceContainerHighest = Color(0xFFF1F3F5),
)

// Letra más grande que la estándar: se usa en el auto, de un vistazo.
private val base = Typography()
private val TipografiaGrande = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Bold),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontSize = 19.sp, lineHeight = 26.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 17.sp, lineHeight = 23.sp),
    labelLarge = base.labelLarge.copy(fontSize = 18.sp, lineHeight = 24.sp),
    labelMedium = base.labelMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
)

@Composable
fun RemisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Claro, typography = TipografiaGrande, content = content)
}
