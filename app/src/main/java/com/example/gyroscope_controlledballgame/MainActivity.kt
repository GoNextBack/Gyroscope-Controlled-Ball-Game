package com.example.gyroscope_controlledballgame

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import com.example.gyroscope_controlledballgame.ui.theme.GyroscopeControlledBallGameTheme
import kotlinx.coroutines.isActive
import androidx.compose.runtime.withFrameNanos

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val sensorManager = getSystemService<SensorManager>()
        setContent {
            GyroscopeControlledBallGameTheme {
                if (sensorManager != null) {
                    BallMazeGame(
                        sensorManager = sensorManager,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    MissingSensorMessage(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun BallMazeGame(
    sensorManager: SensorManager,
    modifier: Modifier = Modifier
) {
    var gyroscopeAvailable by remember { mutableStateOf(true) }
    val angularVelocityState = remember { mutableStateOf(Offset.Zero) }
    val latestVelocity by rememberUpdatedState(newValue = angularVelocityState.value)

    DisposableEffect(sensorManager) {
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyroscope == null) {
            gyroscopeAvailable = false
            onDispose { }
        } else {
            gyroscopeAvailable = true
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    // event.values[1] => rotation around Y, controls horizontal motion
                    // event.values[0] => rotation around X, controls vertical motion
                    angularVelocityState.value = Offset(
                        x = event.values[1],
                        y = event.values[0]
                    )
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(
                listener,
                gyroscope,
                SensorManager.SENSOR_DELAY_GAME
            )
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var ballCenter by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val ballRadius = with(density) { 18.dp.toPx() }

    val walls = remember(canvasSize) {
        WALL_LAYOUT.mapNotNull { it.toRect(canvasSize) }
    }
    val startRect = remember(canvasSize) { START_ZONE.toRect(canvasSize) }
    val finishRect = remember(canvasSize) { FINISH_ZONE.toRect(canvasSize) }

    LaunchedEffect(canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val start = startRect
            ballCenter = if (start != null) {
                Offset(
                    (start.left + start.right) / 2f,
                    (start.top + start.bottom) / 2f
                )
            } else {
                Offset(
                    canvasSize.width / 2f,
                    canvasSize.height - ballRadius * 2f
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        var lastFrameTimestamp = 0L
        while (isActive) {
            withFrameNanos { frameTime ->
                val currentVelocity = latestVelocity
                val hasCanvas = canvasSize.width > 0 && canvasSize.height > 0
                if (ballCenter != Offset.Zero && hasCanvas) {
                    if (lastFrameTimestamp != 0L) {
                        val dt = (frameTime - lastFrameTimestamp) / 1_000_000_000f
                        val sensitivity = 350f
                        val delta = Offset(
                            x = -currentVelocity.x * dt * sensitivity,
                            y = currentVelocity.y * dt * sensitivity
                        )
                        ballCenter = resolveMovement(
                            current = ballCenter,
                            delta = delta,
                            radius = ballRadius,
                            bounds = canvasSize,
                            walls = walls
                        )
                    }
                }
                lastFrameTimestamp = frameTime
            }
        }
    }

    val reachedGoal = finishRect?.let { circleIntersectsRect(ballCenter, ballRadius, it) } == true

    Box(
        modifier = modifier
            .background(Color(0xFF0D1117))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
        ) {
            startRect?.let { rect ->
                drawRoundRect(
                    color = Color(0xFF3949AB),
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f, 20f)
                )
            }

            finishRect?.let { rect ->
                drawRoundRect(
                    color = Color(0xFF2E7D32),
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f, 20f)
                )
            }

            walls.forEach { rect ->
                drawRoundRect(
                    color = Color(0xFF1F2933),
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f, 16f)
                )
            }

            if (ballCenter != Offset.Zero) {
                drawCircle(
                    color = if (reachedGoal) Color(0xFFFFF176) else Color(0xFFFFC107),
                    radius = ballRadius,
                    center = ballCenter
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Tilt to roll the ball",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Avoid the dark walls and reach the green zone",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            if (!gyroscopeAvailable) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Gyroscope not available on this device.",
                    color = Color(0xFFFF7043),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            } else if (reachedGoal) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Great job! You solved the maze.",
                    color = Color(0xFF81C784),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun MissingSensorMessage(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(Color(0xFF0D1117)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Sensor service unavailable on this device.",
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp)
        )
    }
}

private data class FractionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun toRect(size: IntSize): Rect? {
        if (size.width == 0 || size.height == 0) return null
        return Rect(
            left * size.width,
            top * size.height,
            right * size.width,
            bottom * size.height
        )
    }
}

private fun resolveMovement(
    current: Offset,
    delta: Offset,
    radius: Float,
    bounds: IntSize,
    walls: List<Rect>
): Offset {
    if (bounds.width == 0 || bounds.height == 0) return current

    val attempt = clampToBounds(
        Offset(current.x + delta.x, current.y + delta.y),
        radius,
        bounds
    )
    if (!collides(attempt, radius, walls)) return attempt

    val horizontal = clampToBounds(
        Offset(current.x + delta.x, current.y),
        radius,
        bounds
    )
    if (!collides(horizontal, radius, walls)) return horizontal

    val vertical = clampToBounds(
        Offset(current.x, current.y + delta.y),
        radius,
        bounds
    )
    if (!collides(vertical, radius, walls)) return vertical

    return current
}

private fun collides(center: Offset, radius: Float, walls: List<Rect>): Boolean =
    walls.any { circleIntersectsRect(center, radius, it) }

private fun clampToBounds(position: Offset, radius: Float, bounds: IntSize): Offset {
    if (bounds.width == 0 || bounds.height == 0) return position
    val minX = radius
    val maxX = (bounds.width.toFloat() - radius).coerceAtLeast(minX)
    val minY = radius
    val maxY = (bounds.height.toFloat() - radius).coerceAtLeast(minY)
    return Offset(
        x = position.x.coerceIn(minX, maxX),
        y = position.y.coerceIn(minY, maxY)
    )
}

private fun circleIntersectsRect(center: Offset, radius: Float, rect: Rect): Boolean {
    val nearestX = center.x.coerceIn(rect.left, rect.right)
    val nearestY = center.y.coerceIn(rect.top, rect.bottom)
    val dx = center.x - nearestX
    val dy = center.y - nearestY
    return dx * dx + dy * dy <= radius * radius
}

private val WALL_LAYOUT = listOf(
    FractionRect(0.08f, 0.20f, 0.92f, 0.25f),
    FractionRect(0.15f, 0.35f, 0.65f, 0.40f),
    FractionRect(0.35f, 0.28f, 0.40f, 0.75f),
    FractionRect(0.55f, 0.55f, 0.90f, 0.60f),
    FractionRect(0.60f, 0.72f, 0.65f, 0.95f),
    FractionRect(0.10f, 0.60f, 0.30f, 0.65f),
    FractionRect(0.25f, 0.75f, 0.50f, 0.80f)
)

private val START_ZONE = FractionRect(0.05f, 0.80f, 0.25f, 0.95f)
private val FINISH_ZONE = FractionRect(0.75f, 0.05f, 0.95f, 0.15f)
