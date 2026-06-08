package com.example.particles

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.ui.geometry.Offset
import java.nio.ByteBuffer
import kotlin.math.abs

class AirGestureAnalyzer(
    private val onAirGestureDetected: (Offset) -> Unit
) : ImageAnalysis.Analyzer {

    private val gridWidth = 40
    private val gridHeight = 30
    private var prevGrid: IntArray? = null

    // Low-pass filter to make hand tracking ultra-smooth and damped
    private var smoothedX = 0.5f
    private var smoothedY = 0.5f
    private val smoothingFactor = 0.15f // Lower means smoother/more damped

    override fun analyze(image: ImageProxy) {
        val buffer = image.planes[0].buffer // Y (Luma) channel
        val width = image.width
        val height = image.height
        val rowStride = image.planes[0].rowStride

        // Downsample Y buffer directly to our motion grid
        val currentGrid = IntArray(gridWidth * gridHeight)
        val cellW = width / gridWidth
        val cellH = height / gridHeight

        for (gy in 0 until gridHeight) {
            for (gx in 0 until gridWidth) {
                // Read a sample pixel from the center of this grid cell
                val px = (gx * cellW).toInt().coerceIn(0, width - 1)
                val py = (gy * cellH).toInt().coerceIn(0, height - 1)
                
                // Fetch direct pixel index in buffer safely
                val index = py * rowStride + px
                if (index < buffer.remaining()) {
                    currentGrid[gy * gridWidth + gx] = buffer.get(index).toInt() and 0xFF
                }
            }
        }

        val lastGrid = prevGrid
        if (lastGrid != null) {
            var sumX = 0f
            var sumY = 0f
            var totalMotionWeight = 0f

            // Frame differencing on the low-resolution grid
            for (gy in 0 until gridHeight) {
                for (gx in 0 until gridWidth) {
                    val idx = gy * gridWidth + gx
                    val diff = abs(currentGrid[idx] - lastGrid[idx])

                    // If motion change in luminance is substantial, count it as hand gesture
                    if (diff > 25) { 
                        val weight = diff.toFloat()
                        sumX += gx * weight
                        sumY += gy * weight
                        totalMotionWeight += weight
                    }
                }
            }

            if (totalMotionWeight > 800f) { // Require a minimum cumulative hand movement to trigger tracking
                // Centroid coordinates (normalized 0.0 to 1.0)
                val targetX = (sumX / totalMotionWeight) / gridWidth
                val targetY = (sumY / totalMotionWeight) / gridHeight

                // Mirror X axis because front camera is mirrored
                val mirroredTargetX = 1f - targetX

                // Apply low-pass smoother for beautiful damping
                smoothedX += (mirroredTargetX - smoothedX) * smoothingFactor
                smoothedY += (targetY - smoothedY) * smoothingFactor

                // Post the smoothed Air Touch coordinate back to the main thread
                onAirGestureDetected(Offset(smoothedX, smoothedY))
            }
        }

        prevGrid = currentGrid
        image.close()
    }
}
