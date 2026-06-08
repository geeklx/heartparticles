package com.example.particles

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.*

class ParticleEngine(private val maxParticles: Int = 1500) {
    val particles = ArrayList<Particle>(maxParticles)
    private var isInitialized = false

    var width: Float = 1000f
    var height: Float = 1500f

    init {
        // Pre-allocate all particles to prevent runtime memory allocations and GC spikes
        for (i in 0 until maxParticles) {
            particles.add(
                Particle(
                    angleOffset = (Math.random() * 2 * Math.PI).toFloat(),
                    maxLife = 1.5f + (Math.random() * 1.5f).toFloat(),
                    randomSpeedFactor = 0.5f + (Math.random() * 1.0f).toFloat()
                )
            )
        }
    }

    fun initLayout(w: Float, h: Float) {
        width = w
        height = h
        val centerX = w / 2f
        val centerY = h / 2f

        val minDimension = min(w, h)
        // Heart scale based on screen size
        val baseScale = minDimension / 36f

        for (i in 0 until maxParticles) {
            val p = particles[i]
            // Precompute default home coordinates forming the heart shape
            val t = (i.toFloat() / maxParticles) * (2f * Math.PI.toFloat())
            val hx = 16f * sin(t).pow(3)
            val hy = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t))

            // Assign home layout coordinates
            p.homeX = centerX + hx * baseScale
            p.homeY = centerY + hy * baseScale

            // Initialize position at home
            if (!isInitialized) {
                p.x = p.homeX
                p.y = p.homeY
                isInitialized = true
            }
        }
    }

    // Circular spawn pointer for emission modes to avoid allocations
    private var spawnIndex = 0

    fun update(
        dt: Float,
        touchPoints: List<Offset>,
        tiltX: Float,
        tiltY: Float,
        bpm: Float,
        damping: Float,      // friction coefficient
        pullForce: Float,    // attraction index
        mode: Int,           // 0: Heart Magnet, 1: Stardust Stream, 2: Gravity Orbit
        paletteIndex: Int,
        particleLimit: Int,   // e.g. 500-1500 slider
        timeSec: Float,
        interactiveWind: Boolean, // gravity sensor enabled
        heartScaleSlider: Float, // adjustable heart scale size (0.5 to 1.5)
        activeGesture: Int = 0 // 0: Heart, 1: Peace, 2: Open, 3: Fist, 4: Twirl
    ) {
        val centerX = width / 2f
        val centerY = height / 2f
        val minDimension = min(width, height)
        val baseScale = (minDimension / 36f) * heartScaleSlider

        // Calculate double-systole pulse contraction
        val beatTime = timeSec * (bpm / 60f) * 2f * Math.PI.toFloat()
        // Dual thump pulse: rapid bump, slight decay, secondary bump, rest
        val pulseFactor = 1.0f + 0.08f * (
            sin(beatTime).coerceAtLeast(0f).pow(6) + 
            0.5f * sin(beatTime * 2.3f).coerceAtLeast(0f).pow(4)
        )

        // Ensure current active particle configurations are updated
        val activeCount = particleLimit.coerceIn(100, maxParticles)

        // Stream generator mode: Emit coordinates continuous burst if touching
        if (mode == 1 && touchPoints.isNotEmpty()) {
            val spawnRate = (350 * dt).toInt().coerceIn(2, 10)
            for (s in 0 until spawnRate) {
                // Pick a finger randomly to emit from
                val touch = touchPoints.random()
                val p = particles[spawnIndex]
                p.x = touch.x + (Math.random() * 16 - 8).toFloat()
                p.y = touch.y + (Math.random() * 16 - 8).toFloat()

                // Generate random initial ejection velocities
                val angle = (Math.random() * 2 * Math.PI).toFloat()
                val speed = (50f + Math.random() * 120f).toFloat() * p.randomSpeedFactor
                p.vx = cos(angle) * speed
                p.vy = sin(angle) * speed - 100f // Lift up bias

                p.life = p.maxLife
                p.alpha = 1f
                p.angleOffset = (Math.random() * 2 * Math.PI).toFloat()

                spawnIndex = (spawnIndex + 1) % activeCount
            }
        }

        // Precompute values for peace sign to avoid division in the loop
        val palmCount = (activeCount * 0.45f).toInt()
        val indexFingerCount = (activeCount * 0.28f).toInt()
        val middleFingerCount = activeCount - palmCount - indexFingerCount

        // Loop and apply physical updates to the slice of particles
        for (i in 0 until activeCount) {
            val p = particles[i]

            // Recalculate target coordinates (homeX, homeY) based on detected gesture state
            val t = (i.toFloat() / activeCount) * (2f * Math.PI.toFloat())
            var hx = 0f
            var hy = 0f

            when (activeGesture) {
                0 -> { // Standard Heart ❤️
                    hx = 16f * sin(t).pow(3)
                    hy = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)) - 5.5f
                    p.homeX = centerX + hx * baseScale * pulseFactor
                    p.homeY = centerY + hy * baseScale * pulseFactor
                }
                1 -> { // Peace / Victory hand ✌️
                    if (i < palmCount) {
                        val angle = (i.toFloat() / palmCount) * (2f * Math.PI.toFloat())
                        val r = 5.2f + 0.6f * sin(angle * 3f)
                        hx = r * cos(angle)
                        hy = 4.0f + r * sin(angle)
                    } else if (i < palmCount + indexFingerCount) {
                        val tIdx = (i - palmCount).toFloat() / indexFingerCount
                        val progress = if (tIdx < 0.5f) tIdx * 2f else (1f - tIdx) * 2f
                        hx = -2.5f - progress * 1.5f
                        hy = 1f - progress * 14.5f
                    } else {
                        val tMid = (i - palmCount - indexFingerCount).toFloat() / middleFingerCount
                        val progress = if (tMid < 0.5f) tMid * 2f else (1f - tMid) * 2f
                        hx = 1.8f + progress * 1.5f
                        hy = 1f - progress * 16.0f
                    }
                    val hxCentered = hx
                    val hyCentered = hy + 2.2f // Centers peace sign vertically around y=0
                    p.homeX = centerX + hxCentered * baseScale * 0.95f * pulseFactor
                    p.homeY = centerY + hyCentered * baseScale * 0.95f * pulseFactor
                }
                2 -> { // Open Cosmos ✋ (large expanded layout)
                    hx = 16f * sin(t).pow(3)
                    hy = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)) - 5.5f
                    p.homeX = centerX + hx * baseScale * 1.4f * pulseFactor
                    p.homeY = centerY + hy * baseScale * 1.4f * pulseFactor
                }
                3 -> { // Concentrated Fist ✊ (imploded/collapsed super-density white core)
                    hx = 16f * sin(t).pow(3)
                    hy = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)) - 5.5f
                    p.homeX = centerX + hx * baseScale * 0.35f * pulseFactor
                    p.homeY = centerY + hy * baseScale * 0.35f * pulseFactor
                }
                4 -> { // Twirl Spiral 🌀 (whirlpool galactic cosmos)
                    val arm = i % 3
                    val theta = (i.toFloat() / activeCount) * 8.5f * Math.PI.toFloat() + timeSec * 1.5f
                    val rad = 1.5f + (i.toFloat() / activeCount) * 13f
                    hx = rad * cos(theta + arm * 2f * Math.PI.toFloat() / 3f)
                    hy = rad * sin(theta + arm * 2f * Math.PI.toFloat() / 3f)
                    p.homeX = centerX + hx * baseScale * 1.05f * pulseFactor
                    p.homeY = centerY + hy * baseScale * 1.05f * pulseFactor
                }
            }

            // Compute actual colors based on distance to heart structure to look amazing!
            p.color = getPaletteColor(paletteIndex, p, i, activeCount, timeSec)

            // Tilt force vector from G-sensor
            val gx = if (interactiveWind) tiltX * 80f else 0f
            val gy = if (interactiveWind) tiltY * 80f else 0f

            when (mode) {
                0 -> { // Beating Heart magnet
                    var ax = 0f
                    var ay = 0f

                    if (touchPoints.isNotEmpty()) {
                        // Find closest touch point
                        var closestTouch: Offset? = null
                        var minDist = Float.MAX_VALUE
                        for (touch in touchPoints) {
                            val dx = touch.x - p.x
                            val dy = touch.y - p.y
                            val distSq = dx * dx + dy * dy
                            if (distSq < minDist) {
                                minDist = distSq
                                closestTouch = touch
                            }
                        }

                        if (closestTouch != null) {
                            val dx = closestTouch.x - p.x
                            val dy = closestTouch.y - p.y
                            val dist = sqrt(dx * dx + dy * dy) + 1f
                            
                            // Highly interactive magnetic pull force
                            val dPull = (pullForce * 12000f) / (dist + 80f)
                            ax += (dx / dist) * dPull
                            ay += (dy / dist) * dPull
                        }
                    }

                    // Jelly Spring-back force returning particles to home shape
                    val k = if (activeGesture == 3) 28f else 15f // faster spring when clenching
                    val sx = (p.homeX - p.x) * k
                    val sy = (p.homeY - p.y) * k

                    ax += sx + gx
                    ay += sy + gy

                    // If user is doing circling/twirling finger movement, inject extra orbital vortex
                    if (activeGesture == 4) {
                        val vx = p.x - centerX
                        val vy = p.y - centerY
                        val vdist = sqrt(vx * vx + vy * vy) + 5f
                        ax += (-vy / vdist) * 230f
                        ay += (vx / vdist) * 230f
                    }

                    // Integrate Acceleration to Velocity
                    p.vx = (p.vx + ax * dt) * damping
                    p.vy = (p.vy + ay * dt) * damping

                    // Integrate Velocity to Position
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.alpha = 1.0f // Fully visible heart
                }

                1 -> { // Stardust Stream free flow
                    p.life -= dt
                    if (p.life < 0f) p.life = 0f

                    // Shrink and fade
                    val lifeRatio = p.life / p.maxLife
                    p.alpha = lifeRatio.coerceIn(0f, 1f)
                    p.size = (3f + 10f * lifeRatio) * p.randomSpeedFactor

                    // Elegant wavy floating draft physics
                    val waveFrequency = 4f
                    val waveScale = 35f
                    val upwardDraft = -150f

                    val ax = sin(p.y * 0.01f + p.angleOffset + timeSec * waveFrequency) * waveScale + gx
                    val ay = upwardDraft * p.randomSpeedFactor + gy

                    p.vx = (p.vx + ax * dt) * damping
                    p.vy = (p.vy + ay * dt) * damping

                    p.x += p.vx * dt
                    p.y += p.vy * dt

                    // If a particle dies and no touch, respawn in beautiful random locations
                    if (p.life <= 0f && touchPoints.isEmpty()) {
                        // Slowly disperse back to heart layout
                        p.x = p.homeX + (Math.random() * 50 - 25).toFloat()
                        p.y = p.homeY + (Math.random() * 50 - 25).toFloat()
                        p.vx = 0f
                        p.vy = 0f
                        p.life = p.maxLife * 0.5f // quiet glowing stars
                    }
                }

                2 -> { // Gravity whirlpool orbit around finger
                    var ax = 0f
                    var ay = 0f

                    if (touchPoints.isNotEmpty()) {
                        // Find closest finger to orbit around
                        var closestTouch: Offset? = null
                        var minDist = Float.MAX_VALUE
                        for (touch in touchPoints) {
                            val dx = touch.x - p.x
                            val dy = touch.y - p.y
                            val distSq = dx * dx + dy * dy
                            if (distSq < minDist) {
                                minDist = distSq
                                closestTouch = touch
                            }
                        }

                        if (closestTouch != null) {
                            val dx = closestTouch.x - p.x
                            val dy = closestTouch.y - p.y
                            val dist = sqrt(dx * dx + dy * dy) + 1f

                            // Gravitational traction
                            val dPull = (pullForce * 18000f) / (dist + 120f)
                            val pushRadialX = (dx / dist) * dPull
                            val pushRadialY = (dy / dist) * dPull

                            // Tangential orbital velocity to spin around finger
                            val spinSpeed = 200f * pullForce
                            val pushTangentX = (-dy / dist) * spinSpeed
                            val pushTangentY = (dx / dist) * spinSpeed

                            ax += pushRadialX + pushTangentX
                            ay += pushRadialY + pushTangentY
                        }
                    } else {
                        // Orbit center of screen when untouched
                        val dx = p.homeX - p.x
                        val dy = p.homeY - p.y
                        val dist = sqrt(dx * dx + dy * dy) + 10f
                        
                        // Centripetal force of the center heart structure
                        ax += (dx / dist) * 120f
                        ay += (dy / dist) * 120f

                        // Subtle spin
                        ax += (-dy / dist) * 80f
                        ay += (dx / dist) * 80f
                    }

                    ax += gx
                    ay += gy

                    p.vx = (p.vx + ax * dt) * damping
                    p.vy = (p.vy + ay * dt) * damping

                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.alpha = 1.0f
                }
            }
        }
    }

    private fun getPaletteColor(paletteIndex: Int, p: Particle, index: Int, total: Int, time: Float): Color {
        // Base coordinate ratio to create dynamic gradient flows inside the heart
        val dx = p.x - (width / 2f)
        val dy = p.y - (height / 2.2f)
        val distToCenter = sqrt(dx * dx + dy * dy)
        val maxDist = (width + height) / 4f
        val normDist = (distToCenter / maxDist).coerceIn(0f, 1f)

        return when (paletteIndex) {
            0 -> { // Aurora Cycle (极光幻境) - Emerald teals, vivid purples, cyan
                val hue = (normDist * 160f + time * 35f + p.angleOffset * 10f) % 360f
                Color.hsv(hue, 0.85f, 0.95f)
            }
            1 -> { // Ruby Lava (熔岩炽热) - Glowing reds, hot gold, orange, fuchsia
                val mix = (normDist * 2f + time * 0.5f) % 2f
                if (mix < 1f) {
                    val ratio = mix
                    // Interpolate between Intense Red and Hot Pink
                    lerpColor(Color(0xFFFF0D55), Color(0xFFFFB300), ratio)
                } else {
                    val ratio = mix - 1f
                    // Golden amber back to crimson
                    lerpColor(Color(0xFFFFB300), Color(0xFFFF0303), ratio)
                }
            }
            2 -> { // Cyber Neon (极地冰蓝) - Cyber teals, indigo, electronic violas
                val hue = (200f + normDist * 80f + time * 20f) % 360f
                Color.hsv(hue, 0.9f, 0.98f)
            }
            else -> { // Rainbow Dust (星云炫彩) - All colors of the rainbow, scrolling fast
                val hue = (index.toFloat() / total * 360f + time * 50f) % 360f
                Color.hsv(hue, 0.9f, 0.95f)
            }
        }
    }

    private fun lerpColor(c1: Color, c2: Color, fraction: Float): Color {
        val f = fraction.coerceIn(0f, 1f)
        return Color(
            red = c1.red + (c2.red - c1.red) * f,
            green = c1.green + (c2.green - c1.green) * f,
            blue = c1.blue + (c2.blue - c1.blue) * f,
            alpha = c1.alpha + (c2.alpha - c1.alpha) * f
        )
    }

    // Explode shockwave triggered on double tap or button press
    fun triggerExplosion(force: Float = 400f) {
        val centerX = width / 2f
        val centerY = height / 2.2f

        for (p in particles) {
            val dx = p.x - centerX
            val dy = p.y - centerY
            val dist = sqrt(dx * dx + dy * dy) + 1f
            
            // Radial velocity throw outward
            val angle = atan2(dy, dx)
            val burstSpd = (50f + Math.random() * force).toFloat()
            p.vx = cos(angle) * burstSpd
            p.vy = sin(angle) * burstSpd
            if (p.life > 0f) {
                p.life = p.maxLife // revitalize life
            }
        }
    }
}
