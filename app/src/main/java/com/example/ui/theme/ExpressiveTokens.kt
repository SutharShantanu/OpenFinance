package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive motion tokens:
 * - Spatial springs allow gentle, tactile overshoot for layout, shape morphing, and scale.
 * - Effects springs are critically damped (no overshoot) for color, alpha, and elevation.
 */
object ExpressiveMotion {
    fun <T> spatialFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> spatialDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.75f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> spatialGentle(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessLow
    )

    fun <T> effectsFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    fun <T> effectsDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Material 3 Expressive shape hierarchy pairing bold asymmetrical hero containers,
 * soft squircle icon tiles, and contrasting pill/seam geometries.
 */
object ExpressiveShapes {
    val HeroAsymmetric: Shape = RoundedCornerShape(
        topStart = 32.dp,
        topEnd = 32.dp,
        bottomEnd = 32.dp,
        bottomStart = 12.dp
    )

    val CardLarge: Shape = RoundedCornerShape(24.dp)
    val CardMedium: Shape = RoundedCornerShape(20.dp)
    val CardCompact: Shape = RoundedCornerShape(16.dp)
    val SquircleIcon: Shape = RoundedCornerShape(14.dp)
    val Pill: Shape = CircleShape

    val SplitPrimary: Shape = RoundedCornerShape(
        topStart = 24.dp,
        bottomStart = 24.dp,
        topEnd = 6.dp,
        bottomEnd = 6.dp
    )

    val SplitTrigger: Shape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp,
        topEnd = 24.dp,
        bottomEnd = 24.dp
    )
}

val OpenFinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/**
 * Adds Material 3 Expressive spring scale feedback on press without consuming click events.
 */
fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.spatialFast(),
        label = "expressive_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
