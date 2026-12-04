@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.IconToggleButtonShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.graphics.shapes.RoundedPolygon
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

/**
 * M3 Expressive motion constants, transitions, and helpers.
 * Honors [LocalReduceMotion] / system ANIMATOR_DURATION_SCALE == 0f automatically.
 */
object ExpressiveMotion {
    @Volatile var reduced: Boolean = false

    val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.2f, 0.85f, 0.7f, 1f)
    val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val DurationMs = 380

    fun <T> spatialFast() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = 0.72f,
        stiffness = 700f
    )

    fun <T> spatialDefault() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> spatialSlow() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = 0.82f,
        stiffness = 220f
    )

    fun <T> effectsFast() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 900f
    )

    fun <T> effectsDefault() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> effectsSlow() = if (reduced) snap<T>() else spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    private val noneTransition: ContentTransform
        get() = EnterTransition.None togetherWith ExitTransition.None

    // Spring specs matching MotionScheme.expressive(): interruptible, no hand-authored durations.
    private fun <T> spatial() = spring<T>(dampingRatio = 0.8f, stiffness = 380f)
    private fun <T> effects() = spring<T>(dampingRatio = 1f, stiffness = 1600f)
    private fun <T> slowEffects() = spring<T>(dampingRatio = 1f, stiffness = 800f)

    /** Peer destination / bottom-bar fade-through pattern. */
    fun fadeThrough(reduced: Boolean = this.reduced): ContentTransform = if (reduced) {
        noneTransition
    } else {
        (fadeIn(slowEffects()) + scaleIn(spatial(), initialScale = 0.94f)) togetherWith fadeOut(effects())
    }

    /** Hierarchical forward/backward shared-axis-X pattern. */
    fun sharedAxisX(forward: Boolean = true, reduced: Boolean = this.reduced): ContentTransform {
        if (reduced) return noneTransition
        val enterOffset = if (forward) 0.35f else -0.18f
        val exitOffset = if (forward) -0.18f else 0.35f
        return (
            slideInHorizontally(spatial()) { (it * enterOffset).toInt() } +
                scaleIn(spatial(), initialScale = if (forward) 0.94f else 0.97f, transformOrigin = TransformOrigin.Center) +
                fadeIn(effects())
            ) togetherWith (
            slideOutHorizontally(spatial()) { (it * exitOffset).toInt() } +
                scaleOut(spatial(), targetScale = if (forward) 0.97f else 0.94f, transformOrigin = TransformOrigin.Center) +
                fadeOut(effects())
            )
    }
}

@Composable
fun rememberReducedMotion(): Boolean = LocalReduceMotion.current

// ── Semantic Haptics ──────────────────────────────────────────────────────────
enum class ExpressiveHaptic {
    Tick,
    Tap,
    Confirm,
    Reject,
    LongPress,
    Start,
    Stop
}

fun View.expressiveHaptic(kind: ExpressiveHaptic) {
    val api30 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val constant = when (kind) {
        ExpressiveHaptic.Tick -> HapticFeedbackConstants.CLOCK_TICK
        ExpressiveHaptic.Tap -> HapticFeedbackConstants.KEYBOARD_TAP
        ExpressiveHaptic.LongPress -> HapticFeedbackConstants.LONG_PRESS
        ExpressiveHaptic.Confirm -> if (api30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        ExpressiveHaptic.Reject -> if (api30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        ExpressiveHaptic.Start -> if (api30) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.KEYBOARD_TAP
        ExpressiveHaptic.Stop -> if (api30) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.KEYBOARD_TAP
    }
    performHapticFeedback(constant)
}

@Composable
fun rememberHaptics(): (ExpressiveHaptic) -> Unit {
    val view = LocalView.current
    return remember(view) { { kind -> view.expressiveHaptic(kind) } }
}

// ── Motion Modifiers ──────────────────────────────────────────────────────────
@Composable
fun Modifier.statePulse(key: Any?, squash: Float = 0.96f): Modifier {
    val scale = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val reduced = rememberReducedMotion()
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first.value) {
            first.value = false
            return@LaunchedEffect
        }
        if (reduced) return@LaunchedEffect
        scale.snapTo(squash)
        scale.animateTo(1f, spec)
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

enum class IconMotion { Wiggle, Flip, Spin }

@Composable
fun Modifier.iconMotion(trigger: Int, motion: IconMotion): Modifier {
    val rotation = remember { Animatable(0f) }
    val fast = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val default = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val reduced = rememberReducedMotion()
    LaunchedEffect(trigger) {
        if (trigger == 0 || reduced) return@LaunchedEffect
        rotation.snapTo(0f)
        when (motion) {
            IconMotion.Wiggle -> for (angle in listOf(-8f, 8f, -4f, 0f)) {
                rotation.animateTo(angle, tween(65, easing = LinearEasing))
            }
            IconMotion.Flip -> rotation.animateTo(180f, fast)
            IconMotion.Spin -> rotation.animateTo(360f, default)
        }
        rotation.snapTo(0f)
    }
    return graphicsLayer { rotationZ = rotation.value }
}

@Composable
fun rememberBreathing(periodMillis: Int = 2400): Float {
    if (rememberReducedMotion()) return 0f
    val transition = rememberInfiniteTransition(label = "breathing")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMillis / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathing"
    )
    return value
}

@Composable
fun rememberPredictiveBackProgress(enabled: Boolean, onBack: () -> Unit): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(0f) }
    val springSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(enabled) { if (enabled) progress.snapTo(0f) }
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event -> progress.snapTo(event.progress) }
            currentOnBack()
        } catch (_: CancellationException) {
            progress.animateTo(0f, springSpec)
        }
    }
    return progress
}

fun Modifier.predictiveBack(progress: Float, cornerRadius: Dp = 28.dp): Modifier = graphicsLayer {
    val scale = 1f - 0.1f * progress
    scaleX = scale
    scaleY = scale
    translationX = 8.dp.toPx() * progress
    shape = RoundedCornerShape(lerp(0.dp, cornerRadius, progress))
    clip = progress > 0f
}

// ── M3 Expressive Shapes ──────────────────────────────────────────────────────
object ExpressiveShapes {
    val Pill: RoundedCornerShape = CircleShape
    val HeroAsymmetric = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 12.dp)
    val HeaderBottom = GenericShape { size, _ ->
        val curveDepth = size.height * 0.18f
        val edgeY = size.height - curveDepth
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, edgeY)
        cubicTo(size.width * 0.75f, edgeY, size.width * 0.75f, size.height, size.width * 0.5f, size.height)
        cubicTo(size.width * 0.25f, size.height, size.width * 0.25f, edgeY, 0f, edgeY)
        close()
    }
    val CardLarge = RoundedCornerShape(28.dp)
    val CardMedium = RoundedCornerShape(20.dp)
    val CardCompact = RoundedCornerShape(16.dp)
    val SquircleIcon = RoundedCornerShape(16.dp)
    val Badge = RoundedCornerShape(8.dp)
    val SheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Dialog = RoundedCornerShape(28.dp)
    val SplitPrimary = RoundedCornerShape(topStartPercent = 50, topEndPercent = 6, bottomEndPercent = 6, bottomStartPercent = 50)
    val SplitTrigger = RoundedCornerShape(topStartPercent = 6, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 6)
}

/** M3 corner scale (4/8/12/16/28) plus the M3 Expressive increased steps (20/32/48). */
val OpenFinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp)
)

/** Standard M3 Expressive button shape morph: pill at rest -> softer rounded square on press. */
fun appButtonShapes(): ButtonShapes = ButtonShapes(
    shape = CircleShape,
    pressedShape = RoundedCornerShape(12.dp)
)

/** Standard M3 Expressive icon button shape morph: circle at rest -> soft square on press. */
fun appIconButtonShapes(): IconButtonShapes = IconButtonShapes(
    shape = CircleShape,
    pressedShape = RoundedCornerShape(12.dp)
)

/** Standard M3 Expressive icon toggle button shape morph. */
fun appIconToggleShapes(): IconToggleButtonShapes = IconToggleButtonShapes(
    shape = CircleShape,
    pressedShape = RoundedCornerShape(12.dp),
    checkedShape = RoundedCornerShape(16.dp)
)

fun segmentShape(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 6.dp): Shape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

data class ListStyle(val outer: Dp, val inner: Dp, val gap: Dp) {
    fun shapeFor(index: Int, count: Int): RoundedCornerShape {
        if (count <= 1) return RoundedCornerShape(outer)
        val top = if (index == 0) outer else inner
        val bottom = if (index == count - 1) outer else inner
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }

    companion object {
        val Segmented = ListStyle(outer = 24.dp, inner = 6.dp, gap = 2.dp)
        val Separated = ListStyle(outer = 24.dp, inner = 24.dp, gap = 8.dp)
    }
}

/** Expressive library shape seat (only for avatars, badges, icon containers — never text cards). */
fun expressiveSeatPolygon(seed: String): RoundedPolygon {
    val pool = listOf(
        MaterialShapes.Cookie4Sided,
        MaterialShapes.Cookie6Sided,
        MaterialShapes.Cookie7Sided,
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Clover4Leaf,
        MaterialShapes.Sunny,
        MaterialShapes.SoftBurst,
        MaterialShapes.Flower,
        MaterialShapes.Gem
    )
    return pool[abs(seed.hashCode()) % pool.size]
}

@Composable
fun expressiveSeatShape(seed: String): Shape =
    remember(seed) { expressiveSeatPolygon(seed) }.toShape()

fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !LocalReduceMotion.current) pressedScale else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressive_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
