package com.hazem.itqan.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The qibla: the great-circle bearing to the Kaaba from the saved place, and a compass from the phone's sensors turned
 * to true north with the magnetic declination there. The sensors' own accuracy is shown, with how to calibrate.
 */
@Composable
fun QiblaScreen(store: Store, onBack: () -> Unit, onSetPlace: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val s = data.settings.salah
    val lat = s.lat
    val lon = s.lon
    val haptic = LocalHapticFeedback.current

    var heading by remember { mutableStateOf<Float?>(null) } // true north, degrees
    var accuracy by remember { mutableIntStateOf(-1) }
    var hasSensor by remember { mutableStateOf(true) }
    DisposableEffect(lat, lon) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val declination = if (lat != null && lon != null) GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination else 0f
        val rot = FloatArray(9)
        val orient = FloatArray(3)
        val gravity = FloatArray(3)
        val geomag = FloatArray(3)
        var haveG = false
        var haveM = false
        var smooth = Float.NaN
        fun publish(azimuthRad: Float) {
            val deg = ((Math.toDegrees(azimuthRad.toDouble()).toFloat() + declination) + 360f) % 360f
            // A little smoothing across the 0/360 seam, so the needle doesn't shake.
            smooth = if (smooth.isNaN()) deg else {
                var d = deg - smooth
                if (d > 180) d -= 360f
                if (d < -180) d += 360f
                (smooth + d * 0.2f + 360f) % 360f
            }
            heading = smooth
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rot, e.values)
                        SensorManager.getOrientation(rot, orient)
                        publish(orient[0])
                    }
                    Sensor.TYPE_ACCELEROMETER -> { System.arraycopy(e.values, 0, gravity, 0, 3); haveG = true }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(e.values, 0, geomag, 0, 3); haveM = true
                        if (rotation == null) accuracy = e.accuracy
                    }
                }
                if (rotation == null && haveG && haveM && SensorManager.getRotationMatrix(rot, null, gravity, geomag)) {
                    SensorManager.getOrientation(rot, orient)
                    publish(orient[0])
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, a: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) accuracy = a
            }
        }
        if (rotation != null) {
            sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
            // The magnetometer's accuracy is what calibration changes; listen to it too where there is one.
            magnet?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        } else if (accel != null && magnet != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        } else {
            hasSensor = false
        }
        onDispose { sm.unregisterListener(listener) }
    }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.qibla), style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (lat == null || lon == null) {
                ItqanCard(padding = 16.dp) {
                    Text(stringResource(R.string.salah_no_place_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    PillButton(stringResource(R.string.salah_set_place), ItqanIcons.MyLocation, onSetPlace)
                }
                return@Column
            }
            val qibla = Salah.qibla(lat, lon).toFloat()
            val h = heading
            // How far the phone's top is from the qibla, -180..180.
            val off = if (h == null) null else ((qibla - h + 540f) % 360f) - 180f
            val aligned = off != null && abs(off) <= 3f
            LaunchedEffect(aligned) { if (aligned) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

            Text(
                stringResource(R.string.qibla_bearing, num(qibla.roundToInt()), num(Salah.distanceKm(lat, lon).roundToInt())),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center,
            )
            Compass(heading = h ?: 0f, qibla = qibla, aligned = aligned)
            Text(
                when {
                    !hasSensor -> stringResource(R.string.qibla_no_sensor)
                    off == null -> stringResource(R.string.qibla_waiting)
                    aligned -> stringResource(R.string.qibla_facing)
                    off > 0 -> stringResource(R.string.qibla_turn_right, num(abs(off).roundToInt()))
                    else -> stringResource(R.string.qibla_turn_left, num(abs(off).roundToInt()))
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (aligned) Palette.GreenText else Palette.Ink,
                textAlign = TextAlign.Center,
            )
            ItqanCard(padding = 14.dp, background = if (accuracy in 0..1) Palette.RedBg else Palette.Card) {
                Text(
                    stringResource(
                        R.string.qibla_accuracy,
                        stringResource(
                            when (accuracy) {
                                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_acc_high
                                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_acc_medium
                                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.qibla_acc_low
                                SensorManager.SENSOR_STATUS_UNRELIABLE -> R.string.qibla_acc_unreliable
                                else -> R.string.qibla_acc_unknown
                            },
                        ),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (accuracy in 0..1) Palette.Red else Palette.Ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.qibla_calibrate), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Text(stringResource(R.string.qibla_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** The dial turns with the phone so north stays north; the Kaaba arrow points along the qibla bearing. */
@Composable
private fun Compass(heading: Float, qibla: Float, aligned: Boolean) {
    // Turn the shortest way round, so the dial doesn't spin a full circle at the 0/360 seam.
    val turned = remember { floatArrayOf(-heading) }
    val d = ((-heading - turned[0] + 540f) % 360f) - 180f
    turned[0] += d
    val dial by animateFloatAsState(turned[0], tween(120), label = "dial")
    val ring = Palette.Line
    val ink = Palette.Ink
    val muted = Palette.Muted
    val green = if (aligned) Palette.Green else Palette.GreenText
    val gold = Palette.Gold
    val red = Palette.Red
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(280.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2 - 8f
            drawCircle(ring, r, c, style = Stroke(width = 10f))
            rotate(dial, c) {
                for (deg in 0 until 360 step 15) {
                    rotate(deg.toFloat(), c) {
                        val long = deg % 90 == 0
                        drawLine(if (long) ink else muted, Offset(c.x, c.y - r + 8f), Offset(c.x, c.y - r + if (long) 38f else 22f), strokeWidth = if (long) 5f else 2.5f)
                    }
                }
                // North, in red.
                val n = Path().apply {
                    moveTo(c.x, c.y - r + 44f); lineTo(c.x - 14f, c.y - r + 74f); lineTo(c.x + 14f, c.y - r + 74f); close()
                }
                drawPath(n, red)
                // The qibla arrow, from the centre towards the Kaaba.
                rotate(qibla, c) {
                    drawLine(green, c, Offset(c.x, c.y - r + 70f), strokeWidth = 12f)
                    val head = Path().apply {
                        moveTo(c.x, c.y - r + 30f); lineTo(c.x - 26f, c.y - r + 78f); lineTo(c.x + 26f, c.y - r + 78f); close()
                    }
                    drawPath(head, green)
                    drawRect(gold, topLeft = Offset(c.x - 16f, c.y - r + 6f), size = androidx.compose.ui.geometry.Size(32f, 22f))
                }
            }
            // The phone's top.
            drawLine(ink, Offset(c.x, 0f), Offset(c.x, 26f), strokeWidth = 6f)
            drawCircle(gold, 12f, c)
        }
    }
}
