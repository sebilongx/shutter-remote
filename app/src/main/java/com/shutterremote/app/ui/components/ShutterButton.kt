package com.shutterremote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shutterremote.app.ui.ShutterMode
import com.shutterremote.app.ui.theme.RemoteColors

@Composable
fun ShutterButton(
    isConnected: Boolean,
    mode: ShutterMode,
    countdownRemaining: Int?,
    isTimelapseRunning: Boolean,
    timelapseProgress: Float,
    shutterPulseId: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && isConnected) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "shutterPressScale"
    )

    // Expanding pulse ring when shutter fires
    val pulseProgress = remember { Animatable(1f) }
    LaunchedEffect(shutterPulseId) {
        if (shutterPulseId > 0L) {
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
    }

    val isStopState = isTimelapseRunning && countdownRemaining == null
    val innerCornerRadius by animateDpAsState(
        targetValue = if (isStopState) 16.dp else 56.dp,
        animationSpec = tween(durationMillis = 220),
        label = "innerCorner"
    )
    val innerSize by animateDpAsState(
        targetValue = if (isStopState) 56.dp else 112.dp,
        animationSpec = tween(durationMillis = 220),
        label = "innerSize"
    )

    val ringColor = when {
        !isConnected -> RemoteColors.Border
        countdownRemaining != null -> RemoteColors.WarningAmber
        isTimelapseRunning -> RemoteColors.ShutterCrimson
        else -> RemoteColors.TextPrimary
    }

    val buttonFillColor = when {
        !isConnected -> RemoteColors.SurfaceElevated
        countdownRemaining != null -> RemoteColors.WarningAmber.copy(alpha = 0.20f)
        mode == ShutterMode.TIMELAPSE && !isTimelapseRunning -> RemoteColors.ShutterCrimson
        else -> RemoteColors.ShutterCrimson
    }

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        // Radiating flash pulse on shutter trigger
        if (pulseProgress.value < 1f) {
            Canvas(modifier = Modifier.size(196.dp)) {
                val progress = pulseProgress.value
                val baseRadius = size.minDimension * 0.36f
                val maxRadius = size.minDimension * 0.50f
                val currentRadius = baseRadius + (maxRadius - baseRadius) * progress
                drawCircle(
                    color = RemoteColors.ShutterCrimson.copy(alpha = (1f - progress) * 0.65f),
                    radius = currentRadius,
                    style = Stroke(width = (8.dp.toPx()) * (1f - progress * 0.6f))
                )
            }
        }

        // Outer metallic / progress ring
        Canvas(modifier = Modifier.size(148.dp)) {
            val strokePx = 5.dp.toPx()
            drawCircle(
                color = ringColor.copy(alpha = if (isTimelapseRunning) 0.25f else 0.9f),
                style = Stroke(width = strokePx)
            )

            if (isTimelapseRunning && countdownRemaining == null) {
                drawArc(
                    color = RemoteColors.ShutterCrimson,
                    startAngle = -90f,
                    sweepAngle = 360f * timelapseProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        // Main interactive inner trigger
        Box(
            modifier = Modifier
                .size(132.dp)
                .scale(pressScale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCornerRadius))
                    .background(buttonFillColor),
                contentAlignment = Alignment.Center
            ) {
                when {
                    countdownRemaining != null -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = countdownRemaining.toString(),
                                color = RemoteColors.WarningAmber,
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "BATAL",
                                color = RemoteColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp
                            )
                        }
                    }

                    !isConnected -> {
                        Text(
                            text = "OFFLINE",
                            color = RemoteColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        )
                    }

                    !isStopState -> {
                        Text(
                            text = if (mode == ShutterMode.TIMELAPSE) "MULAI" else "SHUTTER",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                }
            }
        }
    }
}
