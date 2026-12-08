package com.quandev.smartalarm.ui.qr

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.quandev.smartalarm.ui.theme.SmartAlarmTheme

private val ViewfinderSize = 260.dp
private val PanelShape = RoundedCornerShape(24.dp)

/**
 * Full-screen scanner used to register the dismissal QR/barcode.
 *
 * The camera pipeline is injected through [cameraPreview] so this composable stays a pure
 * UI layer: the host binds CameraX and calls back into the ViewModel when a code is detected.
 */
@Composable
fun QrRegistrationScreen(
    cameraPermissionGranted: Boolean,
    onRequestCameraPermission: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    statusMessage: String? = null,
    cameraPreview: @Composable BoxScope.() -> Unit = { CameraPreviewPlaceholder() },
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            cameraPreview()
        }

        ViewfinderScrim()

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Đăng ký mã QR",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Quét mã bạn muốn dùng để tắt báo thức.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        if (!cameraPermissionGranted) {
            PermissionPanel(
                onRequestCameraPermission = onRequestCameraPermission,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            )
        }

        if (cameraPermissionGranted) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PanelShape,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Căn chỉnh mã QR trong khung",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = statusMessage
                                    ?: "Mã sẽ được lưu ngay khi nhận diện thành công.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (statusMessage == null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dark scrim with a transparent square hole in the middle. Building it from four boxes keeps
 * the camera surface untouched (no clear-blend layer needed).
 */
@Composable
private fun ViewfinderScrim() {
    val scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f)

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(scrimColor),
        )
        Row(modifier = Modifier
            .fillMaxWidth()
            .height(ViewfinderSize),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(scrimColor),
            )
            ViewfinderFrame(modifier = Modifier.size(ViewfinderSize))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(scrimColor),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(scrimColor),
        )
    }
}

@Composable
private fun ViewfinderFrame(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "qrScanner")
    val scanProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanProgress",
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 2.dp.toPx()
            val cornerRadius = 24.dp.toPx()
            drawRoundRect(
                color = accent,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(
                    width = size.width - strokeWidth,
                    height = size.height - strokeWidth,
                ),
                cornerRadius = CornerRadius(cornerRadius),
                style = Stroke(width = strokeWidth),
            )
            val horizontalInset = 24.dp.toPx()
            val scanLineY = 16.dp.toPx() + (size.height - 32.dp.toPx()) * scanProgress
            drawLine(
                color = accent.copy(alpha = 0.7f),
                start = Offset(horizontalInset, scanLineY),
                end = Offset(size.width - horizontalInset, scanLineY),
                strokeWidth = 2.dp.toPx(),
            )
        }
    }
}

@Composable
private fun PermissionPanel(
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PanelShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Cần quyền truy cập camera",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "SmartAlarm dùng camera để quét mã QR. Hình ảnh chỉ được xử lý trên thiết bị của bạn.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onRequestCameraPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
            ) {
                Text(text = "Cho phép camera")
            }
        }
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
        Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true, heightDp = 780)
@Composable
private fun QrRegistrationScreenPreview() {
    SmartAlarmTheme {
        QrRegistrationScreen(
            cameraPermissionGranted = true,
            onRequestCameraPermission = {},
            onClose = {},
            statusMessage = null,
        )
    }
}

@Preview(showBackground = true, heightDp = 780)
@Composable
private fun QrRegistrationPermissionPreview() {
    SmartAlarmTheme {
        QrRegistrationScreen(
            cameraPermissionGranted = false,
            onRequestCameraPermission = {},
            onClose = {},
        )
    }
}
