package com.jeevault.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeevault.app.ui.theme.LocalVaultColors
import com.jeevault.app.ui.theme.M3ESprings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.*

// ============================================================================
// REAL IMPULSE SPRING BOUNCE CLICKABLE (Visible Bounce Even on 30ms Quick Taps!)
// ============================================================================
fun Modifier.m3BounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.90f,
    haptic: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)

    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(pressedScale) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) continue
                    val pressJob = scope.launch {
                        scale.animateTo(
                            targetValue = pressedScale,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 950f)
                        )
                    }
                    val up = waitForUpOrCancellation()
                    pressJob.cancel()
                    if (up != null) {
                        if (haptic) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        scope.launch {
                            // Ensure visible tactile squish even on ultra-fast taps before spring rebound
                            if (scale.value > pressedScale + 0.03f) {
                                scale.animateTo(pressedScale, animationSpec = tween(48))
                            }
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.42f,
                                    stiffness = 560f
                                )
                            )
                        }
                        currentOnClick()
                    } else {
                        scope.launch {
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.50f, stiffness = 560f)
                            )
                        }
                    }
                }
            }
        }
}

// ============================================================================
// FROSTED GLASS + SPRING POP-IN DIALOG SURFACE (Matches styles.css v6.8)
// ============================================================================
@Composable
fun M3ESpringDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val scale = remember { Animatable(0.88f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.60f, stiffness = 540f)
            )
        }
        launch {
            alpha.animateTo(1f, animationSpec = tween(durationMillis = 140))
        }
    }

    val baseGlass = if (ext.isDark) {
        lerp(cs.surfaceContainer, cs.primaryContainer, 0.14f).copy(alpha = 0.76f)
    } else {
        lerp(Color.White, cs.primaryContainer, 0.12f).copy(alpha = 0.86f)
    }
    val rimBrush = Brush.verticalGradient(
        colors = if (ext.isDark) {
            listOf(Color.White.copy(alpha = 0.22f), cs.primary.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.95f), cs.primary.copy(alpha = 0.16f), Color(0x140F172A))
        }
    )

    Surface(
        color = baseGlass,
        shape = shape,
        shadowElevation = 18.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(cs.primary.copy(alpha = if (ext.isDark) 0.13f else 0.08f), Color.Transparent)
                ),
                shape = shape
            )
            .border(1.dp, rimBrush, shape)
    ) {
        content()
    }
}

// ============================================================================
// QUESTION IMAGE DECODER (Disk File + Base64 Fallback + Dark Paper Matrix)
// ============================================================================
private object ImageBitmapCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceAtLeast(32 * 1024)
    private val lru = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4) / 1024
    }

    fun get(key: String): ImageBitmap? = lru.get(key)
    fun put(key: String, bmp: ImageBitmap) { lru.put(key, bmp) }
}

private val DARK_PAPER_COLOR_MATRIX: ColorMatrix by lazy {
    val invert = ColorMatrix(
        floatArrayOf(
            -0.80f, 0f, 0f, 0f, 229.5f,
            0f, -0.80f, 0f, 0f, 229.5f,
            0f, 0f, -0.80f, 0f, 229.5f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    val hue180 = ColorMatrix(
        floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    val contrast = ColorMatrix(
        floatArrayOf(
            1.04f, 0f, 0f, 0f, -5.1f,
            0f, 1.04f, 0f, 0f, -5.1f,
            0f, 0f, 1.04f, 0f, -5.1f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    val combined = ColorMatrix()
    combined.set(invert)
    combined.timesAssign(hue180)
    combined.timesAssign(contrast)
    combined
}

@Composable
fun Base64QuestionImage(
    dataUrl: String,
    contentDescription: String?,
    darkPaperEnabled: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.FillWidth
) {
    val cacheKey = remember(dataUrl) { "${dataUrl.length}_${dataUrl.hashCode()}" }
    var bitmap by remember(cacheKey) { mutableStateOf(ImageBitmapCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap == null && dataUrl.isNotBlank()) {
            val decoded = withContext(Dispatchers.Default) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                    if (!dataUrl.startsWith("data:") && File(dataUrl).exists()) {
                        BitmapFactory.decodeFile(dataUrl, opts)?.asImageBitmap()
                    } else {
                        val b64 = dataUrl.substringAfter(",", dataUrl)
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                    }
                }.getOrNull()
            }
            if (decoded != null) {
                ImageBitmapCache.put(cacheKey, decoded)
                bitmap = decoded
            }
        }
    }

    val colorFilter = remember(darkPaperEnabled) {
        if (darkPaperEnabled) ColorFilter.colorMatrix(DARK_PAPER_COLOR_MATRIX) else null
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            contentScale = contentScale,
            colorFilter = colorFilter,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(110.dp)
                .background(if (darkPaperEnabled) MaterialTheme.colorScheme.surfaceContainerLowest else Color.White)
        )
    }
}

// ============================================================================
// WAVY CIRCULAR & LINEAR PROGRESS INDICATORS
// ============================================================================
private fun smoothstep(edge: Float, d: Float): Float {
    if (edge <= 0f) return 1f
    val t = (d / edge).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
fun WavyCircularProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
) {
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = M3ESprings.spatialDefault(),
        label = "wavy_circle_prog"
    )
    Canvas(modifier = modifier.size(size)) {
        val frac = animProgress
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val scaleFactor = this.size.width / 56f
        val rBase = 21.5f * scaleFactor
        val strokeW = 4.2f * scaleFactor
        val lobes = 9
        val amp = 1.85f * scaleFactor
        val a0 = -Math.PI / 2.0

        if (frac <= 0.004f) {
            drawCircle(
                color = trackColor,
                radius = rBase,
                center = Offset(cx, cy),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        } else if (frac >= 0.996f) {
            val path = Path()
            val steps = 180
            for (i in 0..steps) {
                val a = (i.toDouble() / steps) * Math.PI * 2.0
                val r = rBase + amp * sin(lobes * a).toFloat()
                val ang = a0 + a
                val x = cx + r * cos(ang).toFloat()
                val y = cy + r * sin(ang).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, primaryColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            val sweep = frac * Math.PI * 2.0
            val gap = 0.24
            val tStart = a0 + sweep + gap
            val tEnd = a0 + Math.PI * 2.0 - gap
            if (tEnd - tStart > 0.08) {
                val startDeg = Math.toDegrees(tStart).toFloat()
                val sweepDeg = Math.toDegrees(tEnd - tStart).toFloat()
                drawArc(
                    color = trackColor,
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = Offset(cx - rBase, cy - rBase),
                    size = androidx.compose.ui.geometry.Size(rBase * 2f, rBase * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }

            val steps = max(24, ceil(sweep * 42).toInt())
            val taper = min(0.34f, (sweep * 0.36).toFloat())
            val path = Path()
            for (i in 0..steps) {
                val a = (i.toDouble() / steps) * sweep
                val env = smoothstep(taper, a.toFloat()) * smoothstep(taper, (sweep - a).toFloat())
                val r = rBase + amp * env * sin(lobes * a).toFloat()
                val ang = a0 + a
                val x = cx + r * cos(ang).toFloat()
                val y = cy + r * sin(ang).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, primaryColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun WavyLinearProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer
) {
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = M3ESprings.spatialDefault(),
        label = "wavy_linear_prog"
    )
    Canvas(modifier = modifier.height(14.dp).fillMaxWidth()) {
        val w = size.width
        val cy = size.height / 2f
        val strokeW = 3.8.dp.toPx()
        val startX = 4.dp.toPx()
        val endX = (w - 4.dp.toPx()).coerceAtLeast(startX + 4f)
        val usable = endX - startX
        val activeEnd = startX + usable * animProgress

        if (animProgress > 0.004f) {
            val wavelength = 24.dp.toPx()
            val k = (Math.PI * 2.0 / wavelength).toFloat()
            val amp = 2.4.dp.toPx()
            val taper = min(12.dp.toPx(), max(1f, (activeEnd - startX) * 0.42f))
            val path = Path()
            var x = startX
            while (x <= activeEnd) {
                val env = smoothstep(taper, x - startX) * smoothstep(taper, activeEnd - x)
                val y = cy + amp * env * sin(k * (x - startX))
                if (x == startX) path.moveTo(x, y) else path.lineTo(x, y)
                x += 2f
            }
            path.lineTo(activeEnd, cy)
            drawPath(path, primaryColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        val trackStart = if (animProgress > 0.004f) activeEnd + 8.dp.toPx() else startX
        if (endX > trackStart + 2f) {
            drawLine(
                color = trackColor,
                start = Offset(trackStart, cy),
                end = Offset(endX, cy),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = primaryColor,
                radius = 2.2.dp.toPx(),
                center = Offset(endX, cy)
            )
        }
    }
}

// ============================================================================
// EXPRESSIVE MORPHING ORB LOADER
// ============================================================================
@Composable
fun MorphingOrbLoader(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "m3_morph")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4320, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "morph_phase"
    )
    Canvas(modifier = modifier) {
        val idxA = floor(phase).toInt() % 6
        val idxB = (idxA + 1) % 6
        val rawFrac = phase - floor(phase)
        val u = min(1f, rawFrac / 0.65f)
        val easeMorph = 1f - (1f - u).pow(3)
        val rotRad = ((phase * 105f) * Math.PI / 180.0).toFloat()

        fun rFn(idx: Int, a: Double): Double = when (idx) {
            0 -> 0.84 + 0.11 * cos(5 * a) - 0.02 * cos(10 * a)
            1 -> 0.87 + 0.068 * cos(9 * a)
            2 -> 0.92 - 0.24 * abs(cos(2 * a)).pow(2.8)
            3 -> 0.83 + 0.13 * cos(12 * a)
            4 -> 0.86 + 0.078 * cos(8 * a)
            else -> 0.89
        }

        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = min(size.width, size.height) * 0.44f
        val steps = 72
        val path = Path()
        for (i in 0..steps) {
            val theta = (i.toDouble() / steps) * Math.PI * 2.0
            val localA = theta - rotRad
            val rNorm = rFn(idxA, localA) * (1f - easeMorph) + rFn(idxB, localA) * easeMorph
            val r = (maxR * rNorm).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color = color)
    }
}

// ============================================================================
// EXPRESSIVE BUTTON GROUP (Bouncy Width Expansion + Corner Morph + Tap Impulse)
// ============================================================================
data class ExpressiveGroupOption<T>(
    val value: T,
    val label: String,
    val count: Int? = null,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun <T> ExpressiveButtonGroup(
    options: List<ExpressiveGroupOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val groupBg = if (ext.isDark) cs.surfaceContainerHighest.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.88f)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(groupBg)
            .border(1.dp, ext.subtleRim, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, opt ->
            val isActive = opt.value == selected
            val bgColor by animateColorAsState(
                targetValue = if (isActive) cs.primary else cs.surfaceContainerHigh.copy(alpha = if (ext.isDark) 0.58f else 0.84f),
                animationSpec = M3ESprings.effectsFast(),
                label = "exp_bg"
            )
            val fgColor by animateColorAsState(
                targetValue = if (isActive) cs.onPrimary else cs.onSurfaceVariant,
                animationSpec = M3ESprings.effectsFast(),
                label = "exp_fg"
            )
            val cornerStart by animateDpAsState(
                targetValue = if (isActive || index == 0) 20.dp else 8.dp,
                animationSpec = M3ESprings.spatialBouncy(),
                label = "exp_cs"
            )
            val cornerEnd by animateDpAsState(
                targetValue = if (isActive || index == options.lastIndex) 20.dp else 8.dp,
                animationSpec = M3ESprings.spatialBouncy(),
                label = "exp_ce"
            )
            val horizPad by animateDpAsState(
                targetValue = if (isActive) 18.dp else 11.dp,
                animationSpec = M3ESprings.spatialBouncy(),
                label = "exp_pad"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (isActive) 1.12f else 0.96f,
                animationSpec = M3ESprings.spatialBouncy(),
                label = "exp_ic_scale"
            )
            val shape = RoundedCornerShape(
                topStart = cornerStart,
                bottomStart = cornerStart,
                topEnd = cornerEnd,
                bottomEnd = cornerEnd
            )

            Surface(
                color = bgColor,
                contentColor = fgColor,
                shape = shape,
                modifier = Modifier
                    .height(33.dp)
                    .m3BounceClickable(pressedScale = 0.91f) { onSelect(opt.value) }
                    .clip(shape)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = horizPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = opt.icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(13.5.dp)
                            .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                    )
                    Text(
                        text = opt.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (opt.count != null) {
                        Text(
                            text = opt.count.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = fgColor.copy(alpha = 0.86f)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// M3E 52x32 SWITCH (Bouncy Spring Thumb + Check / Close Glyph)
// ============================================================================
@Composable
fun M3ESwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    dangerTone: Boolean = false
) {
    val activeTrack = if (dangerTone) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val activeThumb = if (dangerTone) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrack else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = M3ESprings.effectsFast(),
        label = "sw_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) activeThumb else MaterialTheme.colorScheme.outline,
        animationSpec = M3ESprings.effectsFast(),
        label = "sw_thumb"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 24.dp else 16.dp,
        animationSpec = M3ESprings.spatialBouncy(),
        label = "sw_size"
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (checked) 22.dp else 6.dp,
        animationSpec = M3ESprings.spatialBouncy(),
        label = "sw_offset"
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .m3BounceClickable(pressedScale = 0.92f) { onCheckedChange(!checked) }
            .clip(CircleShape)
            .background(trackColor),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffsetX)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                tint = if (checked) activeTrack else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(if (checked) 15.dp else 10.dp)
            )
        }
    }
}
