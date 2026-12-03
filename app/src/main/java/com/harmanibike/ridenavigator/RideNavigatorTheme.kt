package com.harmanibike.ridenavigator

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RideOrange = Color(0xFFFF5A1F)
private val RideInk = Color(0xFF17191C)
private val RideMuted = Color(0xFF69717A)
private val RideCanvas = Color(0xFFF5F6F7)
private val RideGreen = Color(0xFF16865B)

private val RideColorScheme = lightColorScheme(
    primary = RideOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7DD),
    onPrimaryContainer = RideInk,
    secondary = RideGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF5E9),
    onSecondaryContainer = Color(0xFF104D37),
    background = RideCanvas,
    onBackground = RideInk,
    surface = Color.White,
    onSurface = RideInk,
    surfaceVariant = Color(0xFFECEFF1),
    onSurfaceVariant = RideMuted,
    outline = Color(0xFFDDE1E4),
    error = Color(0xFFBA1A1A)
)

private val RideShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RideNavigatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RideColorScheme, shapes = RideShapes, content = content)
}
