package com.remis.taximetro.ui.tema

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Color de acento de toda la app (INICIAR, botones principales, pestaña elegida), en el tema claro. */
val Acento = Color(0xFF1B7F3B)

/** El mismo verde, más claro, para que se lea sobre el fondo negro del tema oscuro. */
val AcentoOscuro = Color(0xFF6FD68E)

// Claro: fondo blanco, tarjetas gris clarito y un solo acento.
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

// Oscuro: fondo casi negro, tarjetas gris oscuro y el mismo verde.
private val Oscuro = darkColorScheme(
    primary = AcentoOscuro,
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF14512B),
    onPrimaryContainer = Color(0xFFB7F5C6),
    secondary = Color(0xFFB4CCBB),
    onSecondary = Color(0xFF203528),
    secondaryContainer = Color(0xFF1F3A29),
    onSecondaryContainer = Color(0xFFC6EDD0),
    tertiary = Color(0xFFB4CCBB),
    onTertiary = Color(0xFF203528),
    error = Color(0xFFE53935),
    onError = Color.White,
    errorContainer = Color(0xFF5C1A17),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121314),
    onBackground = Color(0xFFE6E8EA),
    surface = Color(0xFF121314),
    onSurface = Color(0xFFE6E8EA),
    // Igual que en el claro: distinto de los colores de las tarjetas.
    surfaceVariant = Color(0xFF3A3F44),
    onSurfaceVariant = Color(0xFFA9AEB4),
    outline = Color(0xFF6B7178),
    outlineVariant = Color(0xFF33373B),
    surfaceBright = Color(0xFF2E3134),
    surfaceDim = Color(0xFF121314),
    surfaceContainerLowest = Color(0xFF0D0E0F),
    surfaceContainerLow = Color(0xFF17181A),
    surfaceContainer = Color(0xFF1B1D20),
    surfaceContainerHigh = Color(0xFF212428),
    surfaceContainerHighest = Color(0xFF25282C),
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

private val LocalOscuro = staticCompositionLocalOf { false }

/** Fondo de TERMINAR (con letra blanca): negro en el tema claro; gris en el oscuro, donde el negro no se vería. */
val colorTerminar: Color
    @Composable @ReadOnlyComposable
    get() = if (LocalOscuro.current) Color(0xFF4A4F55) else Color(0xFF1A1C1E)

@Composable
fun RemisTheme(oscuro: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOscuro provides oscuro) {
        MaterialTheme(colorScheme = if (oscuro) Oscuro else Claro, typography = TipografiaGrande, content = content)
    }
}
