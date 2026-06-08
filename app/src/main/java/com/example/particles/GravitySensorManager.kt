package com.example.particles

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class GravitySensorManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _tiltX = MutableStateFlow(0f)
    val tiltX: StateFlow<Float> = _tiltX

    private val _tiltY = MutableStateFlow(0f)
    val tiltY: StateFlow<Float> = _tiltY

    private var isRegistered = false

    fun startListening() {
        if (sensorManager != null && accelerometer != null && !isRegistered) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            isRegistered = true
        }
    }

    fun stopListening() {
        if (sensorManager != null && isRegistered) {
            sensorManager.unregisterListener(this)
            isRegistered = false
            _tiltX.value = 0f
            _tiltY.value = 0f
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            // event.values[0] is translation along X axis (tilting right gives negative, left positive)
            // event.values[1] is translation along Y axis (tilting forward gives positive, backward negative)
            // Use low pass/simple coefficients
            val rx = -event.values[0]
            val ry = event.values[1]
            _tiltX.value = rx
            _tiltY.value = ry
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required
    }
}
