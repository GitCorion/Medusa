package tv.medusa.app.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIsAquaTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Medusa TV — Living Water Optics ("El hogar de la medusa"):
 * 2-pass animated AGSL shader system that turns every navigation bar, filter bar,
 * and button into submerged bioluminescent water glass:
 *  - Track pass: pelagic teal tint, gentle animated underwater caustic ripples,
 *    curved rim refraction, and aquamarine specular meniscus edges.
 *  - Droplet lens pass: convex magnifying water drop (1.16x) with subtle organic
 *    surface-tension wobble, 7-tap 15°-rotated spectral underwater dispersion,
 *    bioluminescent rim glow, and adaptive brightness damping for sharp legibility.
 */

// ---------------------------------------------------------------------------
// Live GPU Backdrop Provider
// ---------------------------------------------------------------------------

@Stable
class LiquidLensBackdrop(
    val layer: GraphicsLayer
) {
    var rootOffset by mutableStateOf(Offset.Zero)
    var hasContent by mutableStateOf(false)
}

val LocalLiquidLensBackdrop = compositionLocalOf<LiquidLensBackdrop?> { null }

@Composable
fun LiquidLensBackdropHost(
    modifier: Modifier = Modifier,
    backdrop: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    if (!LocalIsAquaTheme.current) {
        Box(modifier = modifier) {
            Box(modifier = Modifier.matchParentSize(), content = backdrop)
            content()
        }
        return
    }

    val graphicsLayer = rememberGraphicsLayer()
    val state = remember(graphicsLayer) { LiquidLensBackdrop(graphicsLayer) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { state.rootOffset = it.positionInRoot() }
                .drawWithContent {
                    graphicsLayer.record { this@drawWithContent.drawContent() }
                    state.hasContent = true
                    drawLayer(graphicsLayer)
                },
            content = backdrop
        )
        CompositionLocalProvider(LocalLiquidLensBackdrop provides state) {
            content()
        }
    }
}

@Composable
private fun rememberWaterTime(): Float {
    // Fixed for RenderEffect shader passes so nested bars inside LazyColumn
    // never trigger a full-screen 1080p backdrop re-record loop. Living water
    // motion runs smoothly via MedusaWaterAtmosphere (zero RenderEffect overhead)
    // and spring droplet physics on D-pad navigation.
    return 1.8f
}

// ---------------------------------------------------------------------------
// AGSL Shaders — Underwater Caustics + Pelagic Refraction + Water Droplet
// ---------------------------------------------------------------------------

private const val LENS_TRACK_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uRadius;
uniform float uTime;
uniform float uTintAlpha;
uniform float3 uTintColor;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);
const float3 AQUA_SPEC = float3(0.55, 0.96, 1.0);
const float3 DEEP_SEA = float3(0.03, 0.16, 0.25);

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 sdNormal(float2 p, float2 b, float r) {
    float e = 0.75;
    float dx = sdRoundedBox(p + float2(e, 0.0), b, r) - sdRoundedBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, e), b, r) - sdRoundedBox(p - float2(0.0, e), b, r);
    float2 g = float2(dx, dy);
    float len2 = dot(g, g);
    return len2 > 1e-6 ? g * inversesqrt(len2) : float2(0.0, -1.0);
}

float lensProfile(float within, float band) {
    float t = clamp(within / max(band, 1e-4), 0.0, 1.0);
    return 1.0 - sqrt(max(0.0, t * (2.0 - t)));
}

// Soft underwater caustic light interference (subtle, never noisy)
float caustics(float2 p, float t) {
    float2 uv = p * 0.022;
    float w1 = sin(uv.x * 2.1 + t * 0.9 + sin(uv.y * 1.7 - t * 0.7));
    float w2 = sin(uv.y * 2.5 - t * 0.8 + cos(uv.x * 1.9 + t * 0.6));
    float w3 = sin((uv.x + uv.y) * 1.6 + t * 0.5);
    float net = (w1 + w2 + w3) * 0.3333;
    return pow(clamp(net * 0.5 + 0.5, 0.0, 1.0), 3.6);
}

float3 samplePx(float2 pos) {
    return content.eval(clamp(pos, float2(0.0), max(uSize - float2(1.0), float2(0.0)))).rgb;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float r = min(uRadius, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    // Gentle living water contour breathing
    float wave = sin(fragCoord.x * 0.045 + uTime * 1.1) * 0.45
               + cos(fragCoord.y * 0.06 - uTime * 0.85) * 0.35;
    float d = sdRoundedBox(p, halfSize, r) + wave * 0.25;
    float alpha = 1.0 - smoothstep(-0.65, 0.65, d);
    if (alpha <= 0.001) return half4(0.0);

    float2 n = sdNormal(p, halfSize, r);
    float within = max(-d, 0.0);

    // Subtle organic liquid ripple bending sampled background
    float2 ripple = float2(
        sin(fragCoord.y * 0.055 + uTime * 1.2),
        cos(fragCoord.x * 0.042 - uTime * 0.95)
    ) * 1.65;

    float band = min(22.0, r * 0.48);
    float pull = within < band ? r * 0.34 * lensProfile(within, band) : 0.0;
    float3 seen = samplePx(fragCoord - n * pull + ripple);

    // Pelagic depth tone + subtle cool saturation lift
    float l = dot(seen, LUMA);
    float tl = 0.08 + l * (0.82 - 0.32 * l);
    float chroma = max(max(seen.r, seen.g), seen.b) - min(min(seen.r, seen.g), seen.b);
    float sat = 1.44 * (1.0 - 0.32 * smoothstep(0.15, 0.78, chroma));
    seen = clamp(float3(tl) + (seen - float3(l)) * sat, 0.0, 1.0);
    seen = mix(seen, DEEP_SEA * (0.78 + 0.70 * l), 0.28);
    if (uTintAlpha > 0.001) {
        seen = mix(seen, uTintColor * (0.72 + 0.52 * l), uTintAlpha);
    }

    // Soft underwater caustic light interference (gentle directional feel)
    float c = caustics(fragCoord, uTime);
    seen += AQUA_SPEC * (c * 0.085);

    // Aspect awareness: single-element circles get Apple-style diagonal glass optics
    // instead of symmetric top/bottom "vinyl record" arcs and concentric dark grooves.
    float aspect = max(uSize.x, uSize.y) / max(min(uSize.x, uSize.y), 1.0);
    float isCircular = 1.0 - smoothstep(1.05, 1.85, aspect);

    // Diagonal overhead-left light source (Apple Liquid Glass signature)
    float2 lightDir = float2(-0.5145, -0.8575);
    float keyLight = max(dot(n, lightDir), 0.0);
    float bounceLight = max(dot(n, -lightDir), 0.0);
    float specKey = pow(keyLight, mix(2.2, 1.9, isCircular));
    float specBounce = pow(bounceLight, 3.0) * 0.28;

    float bevel = 1.0 - smoothstep(0.0, mix(2.2, 1.5, isCircular), within);
    float sheenWidth = mix(10.0, 6.0, isCircular);
    float sheen = within < sheenWidth
        ? (1.0 - within / sheenWidth) * (0.14 * specKey + 0.04 * specBounce)
        : 0.0;
    float3 specTint = mix(float3(1.0), AQUA_SPEC, 0.36);
    seen += specTint * ((1.0 - seen) * sheen);
    seen = min(seen + bevel * (specTint * (0.42 * specKey + 0.13 * specBounce + 0.07)), float3(1.0));

    // Gentle airy crystal thickness on wide tracks only — ZERO dark groove on circles!
    float flank = 1.0 - abs(dot(n, float2(0.0, -1.0)));
    float rim = 1.0 - smoothstep(0.0, 1.25, within);
    seen *= 1.0 - rim * flank * mix(0.14, 0.0, isCircular);

    // Subtle upper-left Fresnel lift so circular glass feels crisp, luminous & convex
    float domeLift = (1.0 - smoothstep(0.0, min(halfSize.x, halfSize.y) * 1.15, within)) * 0.055 * isCircular;
    seen += specTint * (domeLift * (0.45 + 0.55 * keyLight));

    return half4(clamp(seen, 0.0, 1.0) * alpha, alpha);
}
"""

private const val LENS_DROPLET_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uRadius;
uniform float uTime;
uniform float uLift;
uniform float uMagnify;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);
const float3 AQUA_GLOW = float3(0.32, 0.90, 1.0);
const float3 JELLY_VIOLET = float3(0.55, 0.65, 1.0);

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 sdNormal(float2 p, float2 b, float r) {
    float e = 0.75;
    float dx = sdRoundedBox(p + float2(e, 0.0), b, r) - sdRoundedBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, e), b, r) - sdRoundedBox(p - float2(0.0, e), b, r);
    float2 g = float2(dx, dy);
    float len2 = dot(g, g);
    return len2 > 1e-6 ? g * inversesqrt(len2) : float2(0.0, -1.0);
}

float lensProfile(float within, float band) {
    float t = clamp(within / max(band, 1e-4), 0.0, 1.0);
    return 1.0 - sqrt(max(0.0, t * (2.0 - t)));
}

float caustics(float2 p, float t) {
    float2 uv = p * 0.036;
    float w1 = sin(uv.x * 2.3 + t * 1.4 + sin(uv.y * 2.0 - t * 1.1));
    float w2 = cos(uv.y * 2.4 - t * 1.2 + sin(uv.x * 1.8 + t * 0.9));
    return pow(clamp((w1 + w2) * 0.25 + 0.5, 0.0, 1.0), 3.0);
}

float3 samplePx(float2 pos) {
    return content.eval(clamp(pos, float2(0.0), max(uSize - float2(1.0), float2(0.0)))).rgb;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float r = min(uRadius, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    // Living water-drop surface tension wobble
    float angle = atan(p.y, p.x);
    float wobble = (sin(angle * 3.0 + uTime * 2.2) * 0.55 + cos(angle * 2.0 - uTime * 1.7) * 0.45) * uLift;
    float d = sdRoundedBox(p, halfSize, r) + wobble * 0.40;
    float alpha = 1.0 - smoothstep(-0.65, 0.65, d);
    if (alpha <= 0.001) return half4(0.0);

    float2 n = sdNormal(p, halfSize, r);
    float depth = max(-d, 0.0);

    // Aspect awareness so standalone circles stay airy Apple glass rather than vinyl discs
    float aspect = max(uSize.x, uSize.y) / max(min(uSize.x, uSize.y), 1.0);
    float isCircular = 1.0 - smoothstep(1.05, 1.85, aspect);

    // Liquid convex refraction + magnification (softer radial bend on circles)
    float band = min(mix(16.0, 11.0, isCircular), r * mix(0.72, 0.48, isCircular));
    float lp = lensProfile(depth, band);
    float2 dropRipple = float2(
        sin(fragCoord.y * 0.08 + uTime * 1.9),
        cos(fragCoord.x * 0.07 - uTime * 1.5)
    ) * (mix(2.0, 0.9, isCircular) * uLift);
    float2 magCoord = halfSize + p / max(mix(uMagnify, min(uMagnify, 1.08), isCircular), 0.5);
    float2 refracted = magCoord - n * (r * mix(0.42, 0.16, isCircular) * uLift * lp) + dropRipple;
    float3 base = samplePx(refracted);

    // 7-tap triangular spectral underwater dispersion rotated 15°
    if (depth < 14.0 && uLift > 0.01) {
        float2 axis = float2(-0.258819 * n.x + 0.965926 * n.y, 0.965926 * n.x + 0.258819 * n.y);
        float2 stepPx = axis * (2.0 * r * uLift * (1.0 / mix(46.0, 68.0, isCircular)));
        float3 w1 = samplePx(refracted + stepPx);
        float3 c1 = samplePx(refracted - stepPx);
        float3 w2 = samplePx(refracted + 2.0 * stepPx);
        float3 c2 = samplePx(refracted - 2.0 * stepPx);
        float3 w3 = samplePx(refracted + 3.0 * stepPx);
        float3 c3 = samplePx(refracted - 3.0 * stepPx);
        float3 dispersed = float3(
            w1.r + 2.0 * w2.r + 3.0 * w3.r,
            3.0 * base.g + 2.0 * (w1.g + c1.g) + (w2.g + c2.g),
            c1.b + 2.0 * c2.b + 3.0 * c3.b
        ) * float3(1.0 / 6.0, 1.0 / 9.0, 1.0 / 6.0);
        float weight = (1.0 - depth / 14.0) * smoothstep(0.0, 1.2, depth);
        base = mix(base, dispersed, weight * uLift * mix(1.0, 0.55, isCircular));
    }

    // Adaptive luminance damping so white icons/labels stay razor-sharp over bright water
    float luma = dot(base, LUMA);
    float brightDamp = smoothstep(0.38, 0.88, luma);
    base *= 1.0 - 0.34 * brightDamp;
    base = mix(base, float3(0.04, 0.14, 0.22), 0.22);

    // Subtle internal caustic shimmer + clean upper-left directional crystal sheen
    float c = caustics(fragCoord, uTime);
    base += mix(AQUA_GLOW, JELLY_VIOLET, 0.22) * (c * 0.15 * uLift);

    float2 lightDir = float2(-0.5145, -0.8575);
    float keyLight = max(dot(n, lightDir), 0.0);
    float bounceLight = max(dot(n, -lightDir), 0.0);
    float specKey = pow(keyLight, 2.0);
    float specBounce = pow(bounceLight, 3.0) * 0.30;

    float innerGlow = (1.0 - smoothstep(0.0, min(halfSize.x, halfSize.y) * 1.15, depth)) * 0.13 * uLift;
    base += AQUA_GLOW * (innerGlow * (0.55 + 0.45 * keyLight));

    // Apple-style asymmetric glass rim: crisp top-left crescent + soft lower-right bounce
    float bevel = 1.0 - smoothstep(0.0, mix(2.2, 1.5, isCircular), depth);
    float rim = 1.0 - smoothstep(0.0, 1.3, depth);
    float3 rimTint = mix(float3(1.0), AQUA_GLOW, 0.36);
    base = min(base + bevel * (rimTint * (0.52 * specKey + 0.16 * specBounce + 0.08)), float3(1.0));
    base = mix(base, rimTint, rim * (0.18 + 0.44 * specKey + 0.14 * specBounce) * (0.76 + 0.24 * uLift));

    return half4(clamp(base, 0.0, 1.0) * alpha, alpha);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLensTrackEffect(
    shader: RuntimeShader,
    blurEffect: AndroidRenderEffect,
    size: Size,
    radiusPx: Float,
    time: Float,
    tint: Color
): androidx.compose.ui.graphics.RenderEffect {
    shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uRadius", radiusPx)
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uTintAlpha", tint.alpha)
    shader.setFloatUniform("uTintColor", tint.red, tint.green, tint.blue)
    val refract = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
    return AndroidRenderEffect.createChainEffect(refract, blurEffect).asComposeRenderEffect()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLensDropletEffect(
    shader: RuntimeShader,
    size: Size,
    radiusPx: Float,
    time: Float,
    lift: Float,
    magnify: Float
): androidx.compose.ui.graphics.RenderEffect {
    shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uRadius", radiusPx)
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uLift", lift)
    shader.setFloatUniform("uMagnify", magnify)
    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}

// ---------------------------------------------------------------------------
// State & Container
// ---------------------------------------------------------------------------

@Stable
class LiquidLensBarState(
    val isAqua: Boolean = true
) {
    internal val bounds = mutableStateMapOf<Any, Rect>()
    internal var focusedKey by mutableStateOf<Any?>(null)
    internal var activeKey by mutableStateOf<Any?>(null)
    internal var originInWindow by mutableStateOf(Offset.Zero)

    fun register(key: Any, rectInWindow: Rect) {
        bounds[key] = rectInWindow
    }

    fun setFocused(key: Any, focused: Boolean) {
        if (focused) focusedKey = key else if (focusedKey == key) focusedKey = null
    }

    fun setActive(key: Any, active: Boolean) {
        if (active) activeKey = key else if (activeKey == key) activeKey = null
    }

    val targetKey: Any?
        get() = focusedKey ?: activeKey
}

val LocalLiquidLensBar = compositionLocalOf<LiquidLensBarState?> { null }

@Composable
fun LiquidLensBar(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    contentPadding: PaddingValues = PaddingValues(5.dp),
    horizontalSpacing: Dp = 4.dp,
    blurRadius: Dp = 14.dp,
    tint: Color = Color(0x180C4A6E),
    lensFollowsActive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val isAqua = LocalIsAquaTheme.current
    val state = remember(isAqua) { LiquidLensBarState(isAqua = isAqua) }
    val isMonochrome = LocalIsMonochromeTheme.current
    val accentKey = LocalAccentColor.current
    val classicFocusColor = if (isMonochrome) Color.White else TvAccent.getColor(accentKey)
    val backdrop = LocalLiquidLensBackdrop.current
    val density = LocalDensity.current
    val waterTime = rememberWaterTime()

    var barOriginRoot by remember { mutableStateOf(Offset.Zero) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }

    val targetKey = if (lensFollowsActive) state.targetKey else state.focusedKey
    val targetRect = targetKey?.let { key ->
        state.bounds[key]?.let { r ->
            Rect(
                left = r.left - state.originInWindow.x,
                top = r.top - state.originInWindow.y,
                right = r.right - state.originInWindow.x,
                bottom = r.bottom - state.originInWindow.y
            )
        }
    }

    val hasLens = targetRect != null && targetRect.width > 1f && targetRect.height > 1f
    val isFocused = state.focusedKey != null

    val animX = remember { Animatable(0f) }
    val animY = remember { Animatable(0f) }
    val animW = remember { Animatable(0f) }
    val animH = remember { Animatable(0f) }
    val stretch = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(targetRect?.left, targetRect?.top, targetRect?.width, targetRect?.height) {
        if (targetRect != null && targetRect.width > 1f && targetRect.height > 1f) {
            if (!initialized || (!isFocused && !lensFollowsActive)) {
                animX.snapTo(targetRect.left)
                animY.snapTo(targetRect.top)
                animW.snapTo(targetRect.width)
                animH.snapTo(targetRect.height)
                initialized = true
            } else {
                val dx = abs(targetRect.left - animX.value)
                if (dx > 12f) stretch.snapTo(1f + (dx / 460f).coerceAtMost(0.18f))
                animX.animateTo(targetRect.left, spring(dampingRatio = 0.74f, stiffness = 290f))
            }
        }
    }
    LaunchedEffect(targetRect?.top) {
        if (targetRect != null && initialized) animY.animateTo(targetRect.top, spring(dampingRatio = 0.74f, stiffness = 290f))
    }
    LaunchedEffect(targetRect?.width) {
        if (targetRect != null && initialized) animW.animateTo(targetRect.width, spring(dampingRatio = 0.74f, stiffness = 290f))
    }
    LaunchedEffect(targetRect?.height) {
        if (targetRect != null && initialized) animH.animateTo(targetRect.height, spring(dampingRatio = 0.74f, stiffness = 290f))
    }
    LaunchedEffect(stretch.value) {
        if (stretch.value > 1.001f) stretch.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f))
    }

    val blurPx = with(density) { blurRadius.toPx() }
    if (!isAqua) {
        // Classic installed-app layout: individual separated buttons, NO joined outer ribbon!
        CompositionLocalProvider(LocalLiquidLensBar provides state) {
            Row(
                modifier = modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(maxOf(horizontalSpacing, 8.dp)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
        return
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        backdrop != null && backdrop.hasContent && barSize.width > 0 && barSize.height > 0

    CompositionLocalProvider(LocalLiquidLensBar provides state) {
        Box(
            modifier = modifier
                .shadow(
                    elevation = 16.dp,
                    shape = shape,
                    ambientColor = Color(0x6600B4D8),
                    spotColor = Color(0x5504101C)
                )
                .onGloballyPositioned {
                    state.originInWindow = it.boundsInWindow().topLeft
                    barOriginRoot = it.positionInRoot()
                    barSize = it.size
                }
                .clip(shape)
        ) {
            if (useAgsl) {
                val w = barSize.width.toFloat().coerceAtLeast(1f)
                val h = barSize.height.toFloat().coerceAtLeast(1f)
                val trackShader = remember { RuntimeShader(LENS_TRACK_AGSL) }
                val cachedBlur = remember(blurPx) {
                    AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                }
                val trackEffect = remember(w, h, cachedBlur, tint, waterTime) {
                    buildLensTrackEffect(trackShader, cachedBlur, Size(w, h), h * 0.5f, waterTime, tint)
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            renderEffect = trackEffect
                            clip = true
                            this.shape = shape
                        }
                        .drawBehind {
                            clipRect {
                                translate(backdrop.rootOffset.x - barOriginRoot.x, backdrop.rootOffset.y - barOriginRoot.y) {
                                    drawLayer(backdrop.layer)
                                }
                            }
                        }
                )
            } else {
                // Deep pelagic water fallback
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xC00A283D), Color(0xB8061826), Color(0xC8092338))
                            ),
                            shape
                        )
                        .border(
                            BorderStroke(
                                0.95.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color(0x70E0FFFF),
                                        Color(0x1800D2FF),
                                        Color(0x288BFFFF)
                                    )
                                )
                            ),
                            shape
                        )
                )
            }

            // Living convex water droplet lens
            if (hasLens && initialized && animW.value > 2f && animH.value > 2f) {
                val lw = animW.value
                val lh = animH.value
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animX.value.roundToInt(), animY.value.roundToInt()) }
                        .size(width = with(density) { lw.toDp() }, height = with(density) { lh.toDp() })
                        .graphicsLayer {
                            scaleX = stretch.value * (if (isFocused) 1.08f else 1f)
                            scaleY = if (isFocused) 1.08f else 1f
                        }
                        .shadow(
                            elevation = if (isAqua && isFocused) 14.dp else 0.dp,
                            shape = RoundedCornerShape(50),
                            ambientColor = if (isAqua) Color(0xAA00D2FF) else Color.Transparent,
                            spotColor = if (isAqua) Color(0x8800D2FF) else Color.Transparent
                        )
                        .clip(RoundedCornerShape(50))
                ) {
                    if (!isAqua) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    color = if (isFocused) classicFocusColor else Color(0x24FFFFFF),
                                    shape = RoundedCornerShape(50)
                                )
                        )
                    } else if (useAgsl) {
                        val dropletShader = remember { RuntimeShader(LENS_DROPLET_AGSL) }
                        val lensEffect = remember(lw, lh, isFocused, waterTime) {
                            buildLensDropletEffect(
                                shader = dropletShader,
                                size = Size(lw, lh),
                                radiusPx = minOf(lw, lh) * 0.5f,
                                time = waterTime,
                                lift = if (isFocused) 1f else 0.72f,
                                magnify = if (isFocused) 1.18f else 1.08f
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    renderEffect = lensEffect
                                    clip = true
                                    this.shape = RoundedCornerShape(50)
                                }
                                .drawBehind {
                                    clipRect {
                                        translate(
                                            backdrop.rootOffset.x - (barOriginRoot.x + animX.value),
                                            backdrop.rootOffset.y - (barOriginRoot.y + animY.value)
                                        ) {
                                            drawLayer(backdrop.layer)
                                        }
                                    }
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(if (isFocused) 0x668BFFFF else 0x3C8BFFFF),
                                            Color(if (isFocused) 0x4C00D2FF else 0x2600D2FF)
                                        )
                                    ),
                                    RoundedCornerShape(50)
                                )
                                .border(
                                    BorderStroke(
                                        if (isFocused) 1.15.dp else 0.9.dp,
                                        Brush.linearGradient(
                                            listOf(
                                                Color(if (isFocused) 0xE6FFFFFF else 0xAA8BFFFF),
                                                Color(if (isFocused) 0x3300D2FF else 0x1E00D2FF),
                                                Color(if (isFocused) 0x668BFFFF else 0x388BFFFF)
                                            )
                                        )
                                    ),
                                    RoundedCornerShape(50)
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Standalone Single Living Water Button / Surface
// ---------------------------------------------------------------------------

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LiquidLensSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    isActive: Boolean = false,
    activeColor: Color = Color(0xFF8BFFFF),
    height: Dp? = 40.dp,
    width: Dp? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp),
    blurRadius: Dp = 14.dp,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
    onFocusChange: ((Boolean) -> Unit)? = null,
    content: @Composable RowScope.(tint: Color, isFocused: Boolean) -> Unit
) {
    val isAqua = LocalIsAquaTheme.current
    val isMonochrome = LocalIsMonochromeTheme.current
    val accentKey = LocalAccentColor.current
    val classicFocusColor = if (isMonochrome) Color.White else TvAccent.getColor(accentKey)
    val classicFocusInk = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentKey)
    val backdrop = LocalLiquidLensBackdrop.current
    val density = LocalDensity.current
    val waterTime = rememberWaterTime()
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) { onFocusChange?.invoke(focused) }

    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Always crisp white on focus for Aqua glass; classic theme ink otherwise
    val tint by animateColorAsState(
        targetValue = when {
            focused -> if (isAqua) Color.White else classicFocusInk
            isActive -> activeColor
            else -> if (isAqua) Color(0xFFE6FAFF) else Color(0xFFE2E8F0)
        },
        label = "standaloneLensTint"
    )

    val blurPx = with(density) { blurRadius.toPx() }
    val useAgsl = isAqua && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        backdrop != null && backdrop.hasContent && boxSize.width > 0 && boxSize.height > 0

    val sizeMod = when {
        width != null && height != null -> Modifier.size(width = width, height = height)
        height != null -> Modifier.height(height)
        width != null -> Modifier.width(width)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .then(sizeMod)
            .shadow(
                elevation = if (isAqua && focused) 12.dp else if (isAqua) 4.dp else 0.dp,
                shape = shape,
                ambientColor = if (isAqua && focused) Color(0xAA00D2FF) else if (isAqua) Color(0x4400B4D8) else Color.Transparent,
                spotColor = if (isAqua) Color(0x5504101C) else Color.Transparent
            )
            .onGloballyPositioned {
                rootOrigin = it.positionInRoot()
                boxSize = it.size
            }
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        if (!isAqua) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        color = when {
                            focused -> classicFocusColor
                            isActive -> classicFocusColor.copy(alpha = 0.20f)
                            else -> Color(0x18FFFFFF)
                        },
                        shape = shape
                    )
                    .then(
                        if (!focused) {
                            Modifier.border(
                                BorderStroke(0.75.dp, if (isActive) classicFocusColor.copy(alpha = 0.45f) else Color(0x1EFFFFFF)),
                                shape
                            )
                        } else Modifier
                    )
            )
        } else if (useAgsl) {
            val w = boxSize.width.toFloat().coerceAtLeast(1f)
            val h = boxSize.height.toFloat().coerceAtLeast(1f)
            val trackShader = remember { RuntimeShader(LENS_TRACK_AGSL) }
            val dropletShader = remember { RuntimeShader(LENS_DROPLET_AGSL) }
            val cachedBlur = remember(blurPx) {
                AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            }
            val effect = remember(w, h, cachedBlur, focused, isActive, waterTime) {
                if (focused) {
                    buildLensDropletEffect(dropletShader, Size(w, h), minOf(w, h) * 0.5f, waterTime, 1f, 1.14f)
                } else {
                    buildLensTrackEffect(
                        trackShader,
                        cachedBlur,
                        Size(w, h),
                        minOf(w, h) * 0.5f,
                        waterTime,
                        if (isActive) Color(0x2800D2FF) else Color(0x180C4A6E)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        renderEffect = effect
                        clip = true
                        this.shape = shape
                    }
                    .drawBehind {
                        clipRect {
                            translate(backdrop.rootOffset.x - rootOrigin.x, backdrop.rootOffset.y - rootOrigin.y) {
                                drawLayer(backdrop.layer)
                            }
                        }
                    }
            )
        } else {
            val sweepShift = kotlin.math.sin(waterTime * 0.9f) * 0.5f + 0.5f
            val bgBrush = when {
                focused -> Brush.verticalGradient(listOf(Color(0x8800C4E8), Color(0x9E00658A)))
                isActive -> Brush.verticalGradient(listOf(Color(0x5200B8DC), Color(0x66062E46)))
                else -> Brush.verticalGradient(listOf(Color(0xC20B2B42), Color(0xCC061928)))
            }
            val sheenBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    (sweepShift * 0.45f).coerceIn(0f, 0.5f) to Color.Transparent,
                    (0.28f + sweepShift * 0.44f).coerceIn(0.1f, 0.9f) to Color(0xFF8BFFFF).copy(
                        alpha = if (focused) 0.24f else if (isActive) 0.14f else 0.08f
                    ),
                    (0.55f + sweepShift * 0.45f).coerceIn(0.5f, 1f) to Color.Transparent
                )
            )
            val borderAlpha = if (focused) 0.95f else if (isActive) 0.62f else 0.34f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgBrush, shape)
                    .background(sheenBrush, shape)
                    .border(
                        BorderStroke(
                            if (focused) 1.15.dp else 0.9.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFE0FFFF).copy(alpha = borderAlpha),
                                    Color(0xFF00D2FF).copy(alpha = borderAlpha * 0.22f),
                                    Color(0xFF8BFFFF).copy(alpha = borderAlpha * 0.42f)
                                )
                            )
                        ),
                        shape
                    )
            )
        }

        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = tint,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = Color.White
            ),
            scale = ClickableSurfaceDefaults.scale(1f, 1f, 1f),
            border = ClickableSurfaceDefaults.border(Border.None, Border.None),
            modifier = sizeMod.then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        ) {
            if (width != null) {
                Box(modifier = Modifier.then(sizeMod), contentAlignment = Alignment.Center) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = horizontalArrangement
                    ) {
                        content(tint, focused)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .then(if (height != null) Modifier.fillMaxHeight() else Modifier)
                        .padding(contentPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = horizontalArrangement
                ) {
                    content(tint, focused)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Centered Surface-based Item (zero Button minWidth offset!)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LiquidLensItem(
    key: Any,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = Color(0xFF8BFFFF),
    height: Dp = 40.dp,
    width: Dp? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.(tint: Color, isFocused: Boolean) -> Unit
) {
    val bar = LocalLiquidLensBar.current
    val isAqua = LocalIsAquaTheme.current
    val isMonochrome = LocalIsMonochromeTheme.current
    val accentKey = LocalAccentColor.current
    val classicFocusColor = if (isMonochrome) Color.White else TvAccent.getColor(accentKey)
    val classicFocusInk = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentKey)
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused, bar) { bar?.setFocused(key, focused) }
    LaunchedEffect(isActive, bar) { bar?.setActive(key, isActive) }

    val tint by animateColorAsState(
        targetValue = when {
            focused -> if (isAqua) Color.White else classicFocusInk
            isActive -> activeColor
            else -> if (isAqua) Color(0xFFE6FAFF) else Color(0xFFE2E8F0)
        },
        label = "lensItemTint"
    )

    val sizeMod = if (width != null) Modifier.size(width = width, height = height) else Modifier.height(height)

    // Classic mode renders each item as an independent separated pill/circle button
    val classicContainer = when {
        !isAqua && focused -> classicFocusColor
        !isAqua && isActive -> classicFocusColor.copy(alpha = 0.20f)
        !isAqua -> Color(0x18FFFFFF)
        else -> Color.Transparent
    }
    val classicBorder = if (!isAqua && !focused) {
        Border(
            border = BorderStroke(
                width = if (isActive) 0.85.dp else 0.75.dp,
                color = if (isActive) classicFocusColor.copy(alpha = 0.45f) else Color(0x1FFFFFFF)
            ),
            shape = RoundedCornerShape(50)
        )
    } else Border.None

    Box(
        modifier = Modifier.onGloballyPositioned { bar?.register(key, it.boundsInWindow()) },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = classicContainer,
                contentColor = tint,
                focusedContainerColor = if (isAqua) Color.Transparent else classicFocusColor,
                focusedContentColor = if (isAqua) Color.White else classicFocusInk
            ),
            scale = ClickableSurfaceDefaults.scale(1f, if (isAqua) 1f else 1.05f, 1f),
            border = ClickableSurfaceDefaults.border(
                border = classicBorder,
                focusedBorder = Border.None
            ),
            modifier = modifier.then(sizeMod)
        ) {
            if (width != null) {
                Box(
                    modifier = Modifier.size(width = width, height = height),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        content(tint, focused)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(contentPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    content(tint, focused)
                }
            }
        }
    }
}
