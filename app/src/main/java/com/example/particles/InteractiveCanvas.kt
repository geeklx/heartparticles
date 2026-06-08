package com.example.particles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged

@Composable
fun InteractiveHeartCanvas(
    engine: ParticleEngine,
    tickState: Long, // Used to trigger only-draw phase invalidation
    touchPoints: List<Offset>,
    onTouchPointsChanged: (List<Offset>) -> Unit,
    particleLimit: Int,
    isGlowEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    // Capture background gradient brushes for nebula look
    val cosmicBackground = remember {
        Brush.radialGradient(
            colors = listOf(
                Color(0x1B1B042C), // Nebula hot core
                Color(0x100D031F), // Nebula dust
                Color(0xFF03010C)  // Pure deep space
            ),
            radius = 1200f
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // 1. Double tap to explode
                .pointerInput(engine) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            engine.triggerExplosion(force = 550f)
                        }
                    )
                }
                // 2. Continuous raw multi-touch tracking
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            val points = pressedChanges.map { it.position }
                            onTouchPointsChanged(points)
                            
                            // Let parents or children handle scroll/system navigation safely
                            if (pressedChanges.isNotEmpty()) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        engine.initLayout(size.width.toFloat(), size.height.toFloat())
                    }
                }
        ) {
            // Read tickState inside draw scope to invalidate ONLY the drawing phase
            val t = tickState 

            // Draw deep space background
            drawRect(brush = cosmicBackground)

            val activeRenderCount = particleLimit.coerceAtIn(100, engine.particles.size)

            // OPTIMIZATION: Draw particles with minimum graphics state allocation
            for (i in 0 until activeRenderCount) {
                val p = engine.particles[i]

                val px = p.x
                val py = p.y
                val s = p.size
                val baseColor = p.color
                val alpha = p.alpha

                // Out-of-bounds protection
                if (px.isNaN() || py.isNaN()) continue

                if (isGlowEnabled) {
                    // Layer 1: Ambient soft aura glow halo (Large, very transparent)
                    drawCircle(
                        color = baseColor.copy(alpha = alpha * 0.14f),
                        radius = s * 3.4f,
                        center = Offset(px, py),
                        blendMode = BlendMode.Screen
                    )

                    // Layer 2: Core highly saturated color skin
                    drawCircle(
                        color = baseColor.copy(alpha = alpha * 0.8f),
                        radius = s * 1.6f,
                        center = Offset(px, py),
                        blendMode = BlendMode.Screen
                    )

                    // Layer 3: White-hot shining center core (provides realistic plasma intensity)
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.95f),
                        radius = s * 0.75f,
                        center = Offset(px, py),
                        blendMode = BlendMode.Screen
                    )
                } else {
                    // Non-glow fall-back for older engines or performance mode
                    drawCircle(
                        color = baseColor.copy(alpha = alpha * 1.0f),
                        radius = s * 1.5f,
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}

// Utility to limit integer boundaries safely
private fun Int.coerceAtIn(minimumValue: Int, maximumValue: Int): Int {
    return if (this < minimumValue) minimumValue else if (this > maximumValue) maximumValue else this
}
