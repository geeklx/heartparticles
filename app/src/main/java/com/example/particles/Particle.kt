package com.example.particles

import androidx.compose.ui.graphics.Color

data class Particle(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var homeX: Float = 0f,
    var homeY: Float = 0f,
    var size: Float = 4f,
    var color: Color = Color.Magenta,
    var alpha: Float = 1f,
    var angleOffset: Float = 0f,
    var life: Float = 1f,     // 1.0 down to 0.0 for free-form modes
    var maxLife: Float = 1f,
    var randomSpeedFactor: Float = 1f
)
