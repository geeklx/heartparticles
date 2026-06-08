package com.example.particles

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.ui.geometry.Offset
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class AirGestureAnalyzer(
    private val onAirGestureDetected: (Offset) -> Unit,
    private val onGestureTypeDetected: (Int) -> Unit // Constant mapping: 0: Heart, 1: Peace, 2: Open, 3: Fist, 4: Twirl
) : ImageAnalysis.Analyzer {

    private val gridWidth = 40
    private val gridHeight = 30
    private var prevGrid: IntArray? = null

    // Low-pass filter for coordinate tracking
    private var smoothedX = 0.5f
    private var smoothedY = 0.5f
    private val smoothingFactor = 0.15f

    // History tracking for circles / twirling
    private val centroidHistory = ArrayList<Offset>()
    private val maxHistorySize = 18

    // Noise filtering voting history
    private val gestureVoteHistory = ArrayList<Int>()
    private val maxVoteHistorySize = 12

    override fun analyze(image: ImageProxy) {
        val buffer = image.planes[0].buffer // Y (Luma) channel
        val width = image.width
        val height = image.height
        val rowStride = image.planes[0].rowStride

        // Downsample Y buffer directly to our motion grid
        val currentGrid = IntArray(gridWidth * gridHeight)
        val cellW = width.toFloat() / gridWidth
        val cellH = height.toFloat() / gridHeight

        for (gy in 0 until gridHeight) {
            val yOffset = (gy * cellH).toInt().coerceIn(0, height - 1) * rowStride
            for (gx in 0 until gridWidth) {
                val xOffset = (gx * cellW).toInt().coerceIn(0, width - 1)
                val index = yOffset + xOffset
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

            val activePointsX = ArrayList<Float>()
            val activePointsY = ArrayList<Float>()
            val activeWeights = ArrayList<Float>()

            // Frame differencing on the low-resolution grid
            for (gy in 0 until gridHeight) {
                for (gx in 0 until gridWidth) {
                    val idx = gy * gridWidth + gx
                    val diff = abs(currentGrid[idx] - lastGrid[idx])

                    // Lower thresholds to stay highly sensitive to hand movements
                    if (diff > 20) { 
                        val weight = diff.toFloat()
                        sumX += gx * weight
                        sumY += gy * weight
                        totalMotionWeight += weight

                        activePointsX.add(gx.toFloat())
                        activePointsY.add(gy.toFloat())
                        activeWeights.add(weight)
                    }
                }
            }

            if (totalMotionWeight > 600f && activePointsX.isNotEmpty()) {
                // Centroid coordinates (normalized 0.0 to 1.0)
                val cx = sumX / totalMotionWeight
                val cy = sumY / totalMotionWeight

                val targetX = cx / gridWidth
                val targetY = cy / gridHeight

                // Mirror X axis because front camera is mirrored
                val mirroredTargetX = 1f - targetX

                // Apply low-pass smoother for beautiful damping
                smoothedX += (mirroredTargetX - smoothedX) * smoothingFactor
                smoothedY += (targetY - smoothedY) * smoothingFactor

                val currentCentroid = Offset(mirroredTargetX, targetY)
                onAirGestureDetected(Offset(smoothedX, smoothedY))

                // --- 1. Compute Spatial Spread (Variance) ---
                var varSum = 0f
                for (i in 0 until activePointsX.size) {
                    val dx = activePointsX[i] - cx
                    val dy = activePointsY[i] - cy
                    varSum += (dx * dx + dy * dy) * activeWeights[i]
                }
                val spread = sqrt(varSum / totalMotionWeight)

                // --- 2. Track Centroid History for Circular Twirling ---
                centroidHistory.add(currentCentroid)
                if (centroidHistory.size > maxHistorySize) {
                    centroidHistory.removeAt(0)
                }

                var isTwirling = false
                if (centroidHistory.size >= 10) {
                    var histMinX = 1f; var histMaxX = 0f
                    var histMinY = 1f; var histMaxY = 0f
                    var histSumX = 0f; var histSumY = 0f

                    for (p in centroidHistory) {
                        if (p.x < histMinX) histMinX = p.x
                        if (p.x > histMaxX) histMaxX = p.x
                        if (p.y < histMinY) histMinY = p.y
                        if (p.y > histMaxY) histMaxY = p.y
                        histSumX += p.x
                        histSumY += p.y
                    }

                    val boxW = histMaxX - histMinX
                    val boxH = histMaxY - histMinY
                    val hAvgX = histSumX / centroidHistory.size
                    val hAvgY = histSumY / centroidHistory.size

                    // If boundary size is notable (meaning user isn't holding hand static)
                    if (boxW > 0.08f && boxH > 0.08f) {
                        var prevAngle = 0f
                        var totalAngleSweep = 0f
                        var netAngleSum = 0f

                        for (i in 0 until centroidHistory.size) {
                            val p = centroidHistory[i]
                            val angle = atan2(p.y - hAvgY, p.x - hAvgX)
                            if (i > 0) {
                                var diffAngle = angle - prevAngle
                                // Wrap to [-PI, PI]
                                while (diffAngle > Math.PI) diffAngle -= (2 * Math.PI).toFloat()
                                while (diffAngle < -Math.PI) diffAngle += (2 * Math.PI).toFloat()
                                totalAngleSweep += abs(diffAngle)
                                netAngleSum += diffAngle
                            }
                            prevAngle = angle
                        }

                        // High cumulative rotational sweep indicates continuous circling wave
                        if (totalAngleSweep > 2.8f && abs(netAngleSum) > 1.8f) {
                            isTwirling = true
                        }
                    }
                }

                // --- 3. Compute Finger Counts via Row/Column Projection for Peace Sign (✌️) ---
                val colWeights = FloatArray(gridWidth)
                for (i in 0 until activePointsX.size) {
                    val gx = activePointsX[i].toInt().coerceIn(0, gridWidth - 1)
                    colWeights[gx] += activeWeights[i]
                }

                // Smooth column histogram
                val colWeightsSmoothed = FloatArray(gridWidth)
                for (x in 1 until gridWidth - 1) {
                    colWeightsSmoothed[x] = (colWeights[x - 1] + colWeights[x] + colWeights[x + 1]) / 3f
                }

                // Detect column peaks (fingers count projection)
                var peakCount = 0
                val peakPositions = ArrayList<Int>()
                for (x in 2 until gridWidth - 2) {
                    if (colWeightsSmoothed[x] > 50f && 
                        colWeightsSmoothed[x] > colWeightsSmoothed[x - 1] && 
                        colWeightsSmoothed[x] > colWeightsSmoothed[x - 2] && 
                        colWeightsSmoothed[x] > colWeightsSmoothed[x + 1] && 
                        colWeightsSmoothed[x] > colWeightsSmoothed[x + 2]) {
                        peakPositions.add(x)
                        peakCount++
                    }
                }

                // Let's decide current candidate gesture state
                val candidateGesture = when {
                    // Fist/Clench: Highly tiny, condensed cluster movement
                    spread < 4.1f -> 3 

                    // Open hand: High spatial distribution and activity spread
                    spread > 7.4f -> 2 

                    // Twirling circles
                    isTwirling -> 4

                    // Peace gesture (✌️): 2 distinct upright column peaks with spacing in between
                    peakCount == 2 && abs(peakPositions[1] - peakPositions[0]) in 3..11 -> 1

                    // Default heartbeat shape
                    else -> 0
                }

                // Write into our vote history to prevent flickering
                gestureVoteHistory.add(candidateGesture)
                if (gestureVoteHistory.size > maxVoteHistorySize) {
                    gestureVoteHistory.removeAt(0)
                }

                // Mode Voting
                val voteCounts = IntArray(5)
                for (v in gestureVoteHistory) {
                    voteCounts[v]++
                }
                var finalGesture = 0
                var maxVotes = -1
                for (g in 0..4) {
                    if (voteCounts[g] > maxVotes) {
                        maxVotes = voteCounts[g]
                        finalGesture = g
                    }
                }

                onGestureTypeDetected(finalGesture)
            }
        }

        prevGrid = currentGrid
        image.close()
    }
}
