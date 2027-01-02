package tv.medusa.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.LocalIsAquaTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Medusa TV — Living Deep-Sea Atmosphere ("El hogar de la medusa")
 *
 * Strictly active when the independent **Aqua** theme is selected
 * (`LocalIsAquaTheme.current == true`). All other themes (Cian Medusa,
 * Ámbar Cine, Monocromático) render clean classic OLED surfaces with zero
 * rays, bubbles, or ocean tint.
 */
object MedusaWaterPalette {
    val DeepestAbyss = Color(0xFF020913)
    val PelagicMid = Color(0xFF051829)
    val PelagicUpper = Color(0xFF072238)
    val AquaRim = Color(0xFF8BFFFF)
    val AquaGlow = Color(0xFF00D2FF)
    val JellyViolet = Color(0xFF7B9CFF)

    val oceanBackgroundBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xFF051D30),
            0.30f to Color(0xFF041322),
            0.68f to Color(0xFF030C17),
            1.00f to Color(0xFF02070F)
        )
    )

    val classicBackgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF06080D), AbyssVoid)
    )

    val heroWaterScrimBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xB8041726),
            0.42f to Color(0xCC031220),
            0.78f to Color(0xEB020C16),
            1.00f to Color(0xFF020810)
        )
    )

    val classicHeroScrimBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xD007070B),
            Color(0xE007070B),
            Color(0xFF07070B)
        )
    )

    val topBarWaterScrim = Brush.verticalGradient(
        colors = listOf(
            Color(0xB0041828),
            Color(0x48041626),
            Color.Transparent
        )
    )

    val classicTopBarScrim = Brush.verticalGradient(
        colors = listOf(
            Color(0xD906080D),
            Color(0x6006080D),
            Color.Transparent
        )
    )

    val panelBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xE8082236),
            Color(0xEE051626),
            Color(0xF2030F1B)
        )
    )

    val panelBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color(0x788BFFFF),
            Color(0x2800D2FF),
            Color(0x367B9CFF)
        )
    )

    val innerWellBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0x480E3650),
            Color(0x38071E30)
        )
    )
}

@Composable
fun medusaScreenBackgroundBrush(): Brush =
    if (LocalIsAquaTheme.current) MedusaWaterPalette.oceanBackgroundBrush
    else MedusaWaterPalette.classicBackgroundBrush

@Composable
fun medusaHeroScrimBrush(): Brush =
    if (LocalIsAquaTheme.current) MedusaWaterPalette.heroWaterScrimBrush
    else MedusaWaterPalette.classicHeroScrimBrush

@Composable
fun medusaTopBarScrimBrush(): Brush =
    if (LocalIsAquaTheme.current) MedusaWaterPalette.topBarWaterScrim
    else MedusaWaterPalette.classicTopBarScrim

fun Modifier.medusaWaterPanel(
    shape: Shape = RoundedCornerShape(20.dp)
): Modifier = composed {
    if (LocalIsAquaTheme.current) {
        this
            .clip(shape)
            .background(MedusaWaterPalette.panelBrush, shape)
            .border(BorderStroke(1.dp, MedusaWaterPalette.panelBorderBrush), shape)
    } else {
        this
            .clip(shape)
            .background(AbyssVoid.copy(alpha = 0.96f), shape)
            .border(BorderStroke(0.75.dp, BorderSubtle), shape)
    }
}

private const val UNDERWATER_RAYS_AGSL = """
uniform float2 uSize;
uniform float uTime;
uniform float uIntensity;

float caustics(float2 p, float t) {
    float2 uv = p * 3.8;
    float w1 = sin(uv.x * 2.1 + t * 0.65 + sin(uv.y * 1.9 - t * 0.55));
    float w2 = cos(uv.y * 2.4 - t * 0.50 + sin(uv.x * 1.7 + t * 0.45));
    float w3 = sin((uv.x - uv.y) * 1.8 + t * 0.35);
    float v = (w1 + w2 + w3) * 0.3333;
    return pow(clamp(v * 0.5 + 0.5, 0.0, 1.0), 4.0);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));

    // Left-biased horizontal envelope: illuminates the Medusa logo & text side
    // while leaving right-side hero artwork clean, rich, and unwashed.
    float leftBias = smoothstep(0.86, 0.10, uv.x);
    float topFade = pow(clamp(1.0 - uv.y, 0.0, 1.0), 1.55);

    // Subtle slanted underwater god rays drifting from top-left toward lower-center
    float slant = uv.x + uv.y * 0.36;
    float ray1 = pow(clamp(sin(slant * 10.5 + uTime * 0.35) * 0.5 + 0.5, 0.0, 1.0), 5.0);
    float ray2 = pow(clamp(sin(slant * 16.0 - uTime * 0.25 + 1.4) * 0.5 + 0.5, 0.0, 1.0), 7.0);
    float ray3 = pow(clamp(cos(slant * 6.8 + uTime * 0.18 + 2.6) * 0.5 + 0.5, 0.0, 1.0), 4.0);
    float rays = (ray1 * 0.50 + ray2 * 0.28 + ray3 * 0.22) * topFade * (0.28 + 0.72 * leftBias);

    // Gentle shimmering caustic webbing focused toward the upper-left ocean zone
    float c = caustics(uv * float2(1.75, 1.0), uTime) * smoothstep(0.68, 0.0, uv.y) * (0.30 + 0.70 * leftBias);

    // Soft pelagic bioluminescent pool anchored behind the left-side Medusa header
    float2 leftCenter = float2(0.18 + sin(uTime * 0.15) * 0.04, 0.08);
    float poolLeft = exp(-dot(uv - leftCenter, uv - leftCenter) * 4.2);
    float2 midLow = float2(0.38 + cos(uTime * 0.12) * 0.05, 0.26);
    float poolMid = exp(-dot(uv - midLow, uv - midLow) * 5.6) * leftBias;

    float3 aqua = float3(0.18, 0.80, 0.96);
    float3 glacial = float3(0.55, 0.97, 1.00);
    float3 indigo = float3(0.24, 0.44, 0.95);

    float3 col = aqua * (rays * 0.24 + poolLeft * 0.18)
               + glacial * (c * 0.20)
               + indigo * (poolMid * 0.085);

    float alpha = clamp((rays * 0.25 + c * 0.21 + poolLeft * 0.20 + poolMid * 0.10) * uIntensity, 0.0, 0.50);
    return half4(col * uIntensity, alpha);
}
"""

private data class WaterBubble(
    val xBase: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phase: Float,
    val isPlankton: Boolean,
    val alpha: Float
)

@Composable
fun MedusaWaterAtmosphere(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    showBubbles: Boolean = true,
    showBaseGradient: Boolean = false
) {
    if (!LocalIsAquaTheme.current) return

    val infinite = rememberInfiniteTransition(label = "medusaWaterAtmosphere")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI * 4.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 56000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "oceanPhase"
    )

    val bubbles = remember {
        val rng = Random(7741)
        List(20) { idx ->
            val isPlankton = idx % 3 == 0
            // Bias slightly more bubbles toward left/mid while keeping a few airy across the scene
            val xRaw = rng.nextFloat()
            val xBiased = xRaw * xRaw * 0.55f + xRaw * 0.45f
            WaterBubble(
                xBase = xBiased,
                yOffset = rng.nextFloat(),
                speed = if (isPlankton) rng.nextFloat() * 0.45f + 0.25f else rng.nextFloat() * 0.65f + 0.45f,
                radiusDp = if (isPlankton) rng.nextFloat() * 1.4f + 1.0f else rng.nextFloat() * 3.0f + 1.5f,
                swayAmp = rng.nextFloat() * 0.020f + 0.006f,
                swayFreq = rng.nextFloat() * 1.5f + 0.8f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                isPlankton = isPlankton,
                alpha = if (isPlankton) rng.nextFloat() * 0.26f + 0.14f else rng.nextFloat() * 0.20f + 0.08f
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (showBaseGradient) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MedusaWaterPalette.oceanBackgroundBrush)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            UnderwaterRaysCanvas(phase = phase, intensity = intensity)
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sway = sin(phase * 0.35f) * size.width * 0.04f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00D2FF).copy(alpha = 0.14f * intensity),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.18f + sway, size.height * 0.08f),
                        radius = size.width * 0.46f
                    ),
                    center = Offset(size.width * 0.18f + sway, size.height * 0.08f),
                    radius = size.width * 0.46f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6B8CFF).copy(alpha = 0.075f * intensity),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.36f - sway * 0.5f, size.height * 0.24f),
                        radius = size.width * 0.36f
                    ),
                    center = Offset(size.width * 0.36f - sway * 0.5f, size.height * 0.24f),
                    radius = size.width * 0.36f
                )
            }
        }

        if (showBubbles) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val travel = phase / (2f * PI.toFloat() * 4f)

                bubbles.forEach { b ->
                    val yNorm = ((b.yOffset - travel * b.speed) % 1f + 1f) % 1f
                    val xNorm = b.xBase + sin(phase * b.swayFreq + b.phase) * b.swayAmp
                    val cx = xNorm * w
                    val cy = yNorm * h
                    val r = b.radiusDp.dp.toPx()

                    val edgeFade = when {
                        yNorm < 0.10f -> yNorm / 0.10f
                        yNorm > 0.90f -> (1f - yNorm) / 0.10f
                        else -> 1f
                    }.coerceIn(0f, 1f)

                    if (b.isPlankton) {
                        val pulse = 0.6f + 0.4f * cos(phase * 2.2f + b.phase)
                        val a = b.alpha * edgeFade * pulse * intensity
                        drawCircle(
                            color = Color(0xFF8BFFFF).copy(alpha = a * 0.34f),
                            radius = r * 2.6f,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color(0xFFC8FFFF).copy(alpha = a),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    } else {
                        val a = b.alpha * edgeFade * intensity
                        drawCircle(
                            color = Color(0xFF00D2FF).copy(alpha = a * 0.10f),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color(0xFF9DFBFF).copy(alpha = a * 0.68f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 0.85.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = a * 0.82f),
                            radius = (r * 0.28f).coerceAtLeast(1f),
                            center = Offset(cx - r * 0.34f, cy - r * 0.34f)
                        )
                    }
                }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun UnderwaterRaysCanvas(
    phase: Float,
    intensity: Float
) {
    val shader = remember { RuntimeShader(UNDERWATER_RAYS_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uTime", phase)
        shader.setFloatUniform("uIntensity", intensity)
        drawRect(brush = brush)
    }
}
