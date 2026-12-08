package com.quandev.smartalarm.ui.wake

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quandev.smartalarm.ui.theme.SmartAlarmTheme

private val PreviewShape = RoundedCornerShape(28.dp)

/**
 * Active-alarm surface. Nothing here can dismiss the alarm: the system back gesture is
 * consumed and there is deliberately no button. The host closes this screen only after the
 * ViewModel reports that the scanned code matches the registered target.
 */
@Composable
fun WakeScreen(
    timeText: String,
    label: String,
    modifier: Modifier = Modifier,
    statusMessage: String? = null,
    cameraPreview: @Composable BoxScope.() -> Unit = { CameraPreviewPlaceholder() },
) {
    BackHandler(enabled = true) {
        // Intentionally swallowed: the alarm can only be dismissed by scanning the saved QR.
    }

    WakeScreenContent(
        timeText = timeText,
        label = label,
        statusMessage = statusMessage,
        cameraPreview = cameraPreview,
        modifier = modifier,
    )
}

@Composable
private fun WakeScreenContent(
    timeText: String,
    label: String,
    statusMessage: String?,
    cameraPreview: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    // "tnum" keeps every digit the same width so the clock never jitters.
    val clockStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = 64.sp,
        lineHeight = 68.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        AlarmIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = timeText,
            style = clockStyle,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        if (label.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            val side = minOf(maxWidth, maxHeight)
            Box(
                modifier = Modifier
                    .size(side)
                    .clip(PreviewShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                cameraPreview()
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = statusMessage ?: "Quét mã QR đã đăng ký để tắt báo thức",
            style = MaterialTheme.typography.bodyLarge,
            color = if (statusMessage == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AlarmIndicator() {
    val transition = rememberInfiniteTransition(label = "alarmIndicator")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alarmIndicatorAlpha",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = dotAlpha)),
        )
        Text(
            text = "BÁO THỨC ĐANG KÊU",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 2.sp,
        )
    }
}

@Composable
private fun CameraPreviewPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Camera preview",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 780)
@Composable
private fun WakeScreenPreview() {
    SmartAlarmTheme {
        WakeScreenContent(
            timeText = "06:30",
            label = "Thức dậy đi làm",
            statusMessage = null,
            cameraPreview = { CameraPreviewPlaceholder() },
        )
    }
}
