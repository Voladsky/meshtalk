package com.meshtalk.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AeroLightScheme = lightColorScheme(
    primary = AeroBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFE9FF),
    onPrimaryContainer = Color(0xFF06466F),
    secondary = AeroAqua,
    onSecondary = Color(0xFF04312A),
    secondaryContainer = Color(0xFFC9F7EA),
    onSecondaryContainer = Color(0xFF085043),
    tertiary = AeroSky,
    onTertiary = Color(0xFF053A4D),
    tertiaryContainer = Color(0xFFE0F6FF),
    onTertiaryContainer = Color(0xFF0A4A60),
    background = AeroIce,
    onBackground = AeroInk,
    surface = Color(0xFFFFFFFF),
    onSurface = AeroInk,
    surfaceVariant = AeroMist,
    onSurfaceVariant = AeroInkSoft,
    outline = AeroOutline,
    error = AeroCoral,
    onError = Color.White,
    errorContainer = AeroCoralLight,
    onErrorContainer = Color(0xFF5C1210),
)

private val AeroDarkScheme = darkColorScheme(
    primary = AeroSky,
    onPrimary = Color(0xFF052B3F),
    primaryContainer = Color(0xFF115774),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF4FE3BD),
    onSecondary = Color(0xFF032A22),
    secondaryContainer = Color(0xFF0B4B3F),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF7CD8FF),
    onTertiary = Color(0xFF032B3C),
    tertiaryContainer = Color(0xFF0E3F58),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = AeroDeep,
    onBackground = AeroNightInk,
    surface = AeroNightSurface,
    onSurface = AeroNightInk,
    surfaceVariant = AeroNightVariant,
    onSurfaceVariant = AeroNightInkSoft,
    outline = AeroNightOutline,
    error = Color(0xFFFF8A75),
    onError = Color(0xFF3A0A04),
)

/** Скругления «пузыря»: мягкие углы, как у стеклянных элементов Aero. */
private val AeroShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Тема «Frutiger Aero»: небо → аква → бирюза, стекло и блики.
 * Фон — вертикальный градиент как в иконке плюс мягкое световое пятно сверху слева;
 * поверхности экранов полупрозрачные, чтобы читался градиент под ними.
 */
@Composable
fun MeshtalkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AeroDarkScheme else AeroLightScheme
    val gradient = if (darkTheme) {
        listOf(Color(0xFF08243B), Color(0xFF0B3C5C), Color(0xFF0A3345))
    } else {
        listOf(Color(0xFFDDF5FF), Color(0xFFC2EDFF), Color(0xFFD9FBEF))
    }
    val bloom = if (darkTheme) Color(0x26FFFFFF) else Color(0x99FFFFFF)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AeroShapes,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(gradient))
                .drawBehind {
                    val center = Offset(size.width * 0.18f, size.height * 0.05f)
                    val radius = size.minDimension * 0.8f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(bloom, Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
        ) {
            content()
        }
    }
}
