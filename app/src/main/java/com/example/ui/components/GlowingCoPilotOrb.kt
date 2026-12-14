package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import kotlin.math.roundToInt

private val OrbSwirlColors = listOf(
    Color(0xFF38BDF8), // Glowing Cyan
    Color(0xFF4285F4), // Electric Blue
    Color(0xFF8B5CF6), // Deep Violet
    Color(0xFFEC4899), // Magenta Pulse
    Color(0xFF38BDF8)  // Loop cleanly
)

@Composable
fun GlowingCoPilotOrbVisual(
    sizeDp: Float,
    orbAlpha: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "copilot_orb_glow")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val containerDp = (sizeDp + 16f).dp
    Canvas(
        modifier = modifier
            .size(containerDp)
            .alpha(orbAlpha.coerceIn(AppPreferences.MIN_ORB_ALPHA, AppPreferences.MAX_ORB_ALPHA))
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val orbRadius = (sizeDp.dp.toPx() / 2f).coerceAtMost(minOf(cx, cy) * 0.85f)
        val auraRadius = (orbRadius * 1.24f * pulse).coerceAtMost(minOf(cx, cy))

        // Outer glowing halo
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.40f to Color(0xAA4285F4),
                    0.75f to Color(0x668B5CF6),
                    1.0f to Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = auraRadius
            ),
            radius = auraRadius,
            center = Offset(cx, cy)
        )

        // Rotating fluid gradient body
        rotate(degrees = angle, pivot = Offset(cx, cy)) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = OrbSwirlColors,
                    center = Offset(cx, cy)
                ),
                radius = orbRadius,
                center = Offset(cx, cy)
            )
        }

        // Luminous inner glow core
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xEEFFFFFF),
                    0.45f to Color(0x9960A5FA),
                    1.0f to Color(0x228B5CF6)
                ),
                center = Offset(cx - orbRadius * 0.16f, cy - orbRadius * 0.16f),
                radius = orbRadius
            ),
            radius = orbRadius * 0.78f,
            center = Offset(cx, cy)
        )

        // Subtle center 'X' showing tap closes AI
        val cross = orbRadius * 0.24f
        val stroke = (orbRadius * 0.11f).coerceAtLeast(2.2f)
        drawLine(
            color = Color.White,
            start = Offset(cx - cross, cy - cross),
            end = Offset(cx + cross, cy + cross),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(cx - cross, cy + cross),
            end = Offset(cx + cross, cy - cross),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Floating, drag-anywhere in-app orb overlay. Drag to place anywhere on screen;
 * tap once to close/stop Co-Pilot AI.
 */
@Composable
fun DraggableInAppCoPilotOrb(
    sizeDp: Float,
    orbAlpha: Float,
    onCloseAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val boxPx = with(density) { (sizeDp + 16f).dp.toPx() }

        var offsetX by remember(maxW) {
            mutableFloatStateOf((maxW - boxPx - with(density) { 16.dp.toPx() }).coerceAtLeast(0f))
        }
        var offsetY by remember(maxH) {
            mutableFloatStateOf((maxH * 0.58f).coerceIn(0f, (maxH - boxPx).coerceAtLeast(0f)))
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        offsetX.coerceIn(0f, (maxW - boxPx).coerceAtLeast(0f)).roundToInt(),
                        offsetY.coerceIn(0f, (maxH - boxPx).coerceAtLeast(0f)).roundToInt()
                    )
                }
                .pointerInput(maxW, maxH, boxPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, (maxW - boxPx).coerceAtLeast(0f))
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, (maxH - boxPx).coerceAtLeast(0f))
                    }
                }
                .clip(CircleShape)
                .clickable(onClick = onCloseAi)
                .minimumInteractiveComponentSize()
                .semantics {
                    contentDescription = "Floating Co-Pilot Orb. Drag anywhere or tap to close AI."
                }
                .testTag("copilot_floating_orb"),
            contentAlignment = Alignment.Center
        ) {
            GlowingCoPilotOrbVisual(
                sizeDp = sizeDp,
                orbAlpha = orbAlpha
            )
        }
    }
}

@Composable
fun OrbCustomizationPanel(
    orbSizeDp: Float,
    orbAlpha: Float,
    floatOverApps: Boolean,
    hasOverlayPermission: Boolean,
    onOrbSizeChange: (Float) -> Unit,
    onOrbAlphaChange: (Float) -> Unit,
    onToggleFloatOverApps: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Floating Co-Pilot Orb",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Drag anywhere on screen • Tap orb to close AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlowingCoPilotOrbVisual(
                    sizeDp = orbSizeDp.coerceIn(36f, 64f),
                    orbAlpha = orbAlpha
                )
            }

            Column {
                Text(
                    text = "Orb Size: ${orbSizeDp.roundToInt()} dp",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = orbSizeDp,
                    onValueChange = onOrbSizeChange,
                    valueRange = AppPreferences.MIN_ORB_SIZE_DP..AppPreferences.MAX_ORB_SIZE_DP,
                    modifier = Modifier.testTag("orb_size_slider")
                )
            }

            val transparencyPct = ((1f - orbAlpha) * 100f).roundToInt().coerceIn(0, 80)
            Column {
                Text(
                    text = "Transparency: $transparencyPct% (${(orbAlpha * 100f).roundToInt()}% visible)",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = orbAlpha,
                    onValueChange = onOrbAlphaChange,
                    valueRange = AppPreferences.MIN_ORB_ALPHA..AppPreferences.MAX_ORB_ALPHA,
                    modifier = Modifier.testTag("orb_alpha_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Float Over Roblox & Games",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = if (hasOverlayPermission) {
                            "Overlay permission granted — orb stays visible over other apps."
                        } else {
                            "Optional: allow Display Over Other Apps to float orb on top of Roblox."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasOverlayPermission) {
                    Switch(
                        checked = floatOverApps,
                        onCheckedChange = onToggleFloatOverApps,
                        modifier = Modifier.testTag("orb_float_over_apps_switch")
                    )
                } else {
                    OutlinedButton(
                        onClick = onRequestOverlayPermission,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("orb_grant_overlay_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = "Allow floating orb over apps",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Allow Float")
                    }
                }
            }
        }
    }
}
