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
    private var backgroundGrid: FloatArray? = null

    // Low-pass filter for coordinate tracking
    private var smoothedX = 0.5f
    private var smoothedY = 0.5f
    private val smoothingFactor = 0.22f

    // History tracking for circles / twirling
    private val centroidHistory = ArrayList<Offset>()
    private val maxHistorySize = 15

    // Noise filtering voting history to ensure transition is buttery smooth
    private val gestureVoteHistory = ArrayList<Int>()
    private val maxVoteHistorySize = 10

    override fun analyze(image: ImageProxy) {
        val buffer = image.planes[0].buffer // Y (Luma) channel
        val width = image.width
        val height = image.height
        val rowStride = image.planes[0].rowStride

        // Downsample Y buffer directly to our low-resolution grid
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

        // Initialize EMA background model on first frame
        var bg = backgroundGrid
        if (bg == null) {
            bg = FloatArray(gridWidth * gridHeight)
            for (i in 0 until gridWidth * gridHeight) {
                bg[i] = currentGrid[i].toFloat()
            }
            backgroundGrid = bg
        } else {
            // Adaptive Background Update: adjust background model slowly (alpha = 0.015)
            // This filters out static surroundings and captures the hand perfectly even if it stands completely still!
            for (i in 0 until gridWidth * gridHeight) {
                bg[i] = bg[i] * 0.985f + currentGrid[i].toFloat() * 0.015f
            }
        }

        // Extract foreground hand blob
        val threshold = 23f
        var foregroundCount = 0
        var sumX = 0f
        var sumY = 0f

        var minX = gridWidth
        var maxX = -1
        var minY = gridHeight
        var maxY = -1

        val activeXList = ArrayList<Int>()
        val activeYList = ArrayList<Int>()

        for (gy in 0 until gridHeight) {
            for (gx in 0 until gridWidth) {
                val idx = gy * gridWidth + gx
                val diff = abs(currentGrid[idx].toFloat() - bg[idx])
                if (diff > threshold) {
                    foregroundCount++
                    sumX += gx
                    sumY += gy

                    activeXList.add(gx)
                    activeYList.add(gy)

                    if (gx < minX) minX = gx
                    if (gx > maxX) maxX = gx
                    if (gy < minY) minY = gy
                    if (gy > maxY) maxY = gy
                }
            }
        }

        // Require a reasonable hand size to trigger tracking and skip remote or tiny disturbances
        if (foregroundCount >= 35 && activeXList.isNotEmpty()) {
            val cx = sumX / foregroundCount
            val cy = sumY / foregroundCount

            val targetX = cx / gridWidth
            val targetY = cy / gridHeight

            // Mirror X because front camera sensor coordinates are horizontally reversed
            val mirroredTargetX = 1f - targetX

            // Intercept jumping coordinates by smoothing
            smoothedX += (mirroredTargetX - smoothedX) * smoothingFactor
            smoothedY += (targetY - smoothedY) * smoothingFactor

            val currentCentroid = Offset(mirroredTargetX, targetY)
            onAirGestureDetected(Offset(smoothedX, smoothedY))

            // Analyse Hand Geometry
            val boxW = maxX - minX + 1
            val boxH = maxY - minY + 1
            val boxArea = boxW * boxH
            val density = foregroundCount.toFloat() / boxArea.coerceAtLeast(1)

            // Spacial variance (spread) calculation
            var distanceSum = 0f
            for (i in 0 until activeXList.size) {
                val dx = activeXList[i] - cx
                val dy = activeYList[i] - cy
                distanceSum += sqrt(dx * dx + dy * dy)
            }
            val avgDistanceToCentroid = distanceSum / foregroundCount

            // Centroid history tracking for twirling circular gesture detection
            centroidHistory.add(currentCentroid)
            if (centroidHistory.size > maxHistorySize) {
                centroidHistory.removeAt(0)
            }

            var isTwirling = false
            if (centroidHistory.size >= 8) {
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
                val hW = histMaxX - histMinX
                val hH = histMaxY - histMinY
                val hAvgX = histSumX / centroidHistory.size
                val hAvgY = histSumY / centroidHistory.size

                // If centroid moves in a substantial orbit
                if (hW > 0.06f && hH > 0.06f) {
                    var prevAngle = 0f
                    var angleAccum = 0f
                    var netRotationAccum = 0f
                    for (i in 0 until centroidHistory.size) {
                        val p = centroidHistory[i]
                        val angle = atan2(p.y - hAvgY, p.x - hAvgX)
                        if (i > 0) {
                            var diff = angle - prevAngle
                            while (diff > Math.PI) diff -= (2 * Math.PI).toFloat()
                            while (diff < -Math.PI) diff += (2 * Math.PI).toFloat()
                            angleAccum += abs(diff)
                            netRotationAccum += diff
                        }
                        prevAngle = angle
                    }
                    // If continuous orbital circular sweeps are detected, flag circular twirling
                    if (angleAccum > 2.2f && abs(netRotationAccum) > 1.4f) {
                        isTwirling = true
                    }
                }
            }

            // Finger Projection Analysis for Peace Sign (✌️)
            // Isolate upper portion of the hand bounding box (where fingers usually stick out)
            val upperHalfY = minY + (boxH * 0.55f).toInt()
            val colCounts = IntArray(boxW)
            for (i in 0 until activeXList.size) {
                val gx = activeXList[i]
                val gy = activeYList[i]
                if (gy <= upperHalfY) {
                    val localColIndex = (gx - minX).coerceIn(0, boxW - 1)
                    colCounts[localColIndex]++
                }
            }

            // Smooth 1D column projection list
            val colCountSmoothed = FloatArray(boxW)
            for (x in 0 until boxW) {
                var sum = 0f
                var count = 0
                for (offset in -1..1) {
                    val neighbor = x + offset
                    if (neighbor in 0 until boxW) {
                        sum += colCounts[neighbor]
                        count++
                    }
                }
                colCountSmoothed[x] = sum / count.coerceAtLeast(1)
            }

            // Find peaks (fingers) in the smoothed projecting histogram
            val peaks = ArrayList<Int>()
            for (x in 1 until boxW - 1) {
                if (colCountSmoothed[x] > 1.25f &&
                    colCountSmoothed[x] >= colCountSmoothed[x - 1] &&
                    colCountSmoothed[x] >= colCountSmoothed[x + 1]) {
                    peaks.add(x)
                }
            }

            // Filter out minor noisy peaks that are extremely close to each other
            val cleanPeaks = ArrayList<Int>()
            for (p in peaks) {
                if (cleanPeaks.isEmpty() || abs(p - cleanPeaks.last()) >= 3) {
                    cleanPeaks.add(p)
                }
            }

            // Determine gesture mapping
            val candidateGesture = when {
                // 1. Circling finger twirling gesture overrides others
                isTwirling -> 4

                // 2. Fist ✊: compact shape, highly dense, aspect ratios are square-ish, spread is small
                density > 0.56f && boxW.toFloat() / boxH in 0.65f..1.45f && avgDistanceToCentroid < 5.8f -> 3

                // 3. Peace sign ✌️: Exactly 2 distinct upright column peaks with spacing inside
                cleanPeaks.size == 2 && abs(cleanPeaks[1] - cleanPeaks[0]) in 3..14 -> 1

                // 4. Open Hand ✋: Large bounding area, wide spread, sparse density
                density < 0.40f && avgDistanceToCentroid > 7.1f -> 2

                // 5. Default is beautiful heartbeat form 💖
                else -> 0
            }

            // Record into vote history to eliminate transient noise/flickers
            gestureVoteHistory.add(candidateGesture)
            if (gestureVoteHistory.size > maxVoteHistorySize) {
                gestureVoteHistory.removeAt(0)
            }

            // Majority Vote calculation
            val votes = IntArray(5)
            for (v in gestureVoteHistory) {
                votes[v]++
            }
            var finalGesture = 0
            var maxVotes = -1
            for (g in 0..4) {
                if (votes[g] > maxVotes) {
                    maxVotes = votes[g]
                    finalGesture = g
                }
            }

            onGestureTypeDetected(finalGesture)
        }

        image.close()
    }
}
