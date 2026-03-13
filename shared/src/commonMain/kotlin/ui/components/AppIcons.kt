package ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Custom icons for Compose Multiplatform common code.
 *
 * Material Icons are not available in common code, so we create
 * simple custom icons using Canvas drawing.
 */
object AppIcons {

    /**
     * Arrow back icon (chevron left).
     */
    @Composable
    fun ArrowBack(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val path = Path().apply {
                moveTo(size.width * 0.65f, size.height * 0.15f)
                lineTo(size.width * 0.35f, size.height * 0.5f)
                lineTo(size.width * 0.65f, size.height * 0.85f)
            }
            drawPath(path, color = tint, style = stroke)
        }
    }

    /**
     * Add/Plus icon.
     */
    @Composable
    fun Add(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(
                color = tint,
                start = Offset(size.width * 0.5f, size.height * 0.2f),
                end = Offset(size.width * 0.5f, size.height * 0.8f),
                strokeWidth = stroke.width
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.2f, size.height * 0.5f),
                end = Offset(size.width * 0.8f, size.height * 0.5f),
                strokeWidth = stroke.width
            )
        }
    }

    /**
     * Close/X icon.
     */
    @Composable
    fun Close(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(
                color = tint,
                start = Offset(size.width * 0.25f, size.height * 0.25f),
                end = Offset(size.width * 0.75f, size.height * 0.75f),
                strokeWidth = stroke.width
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.75f, size.height * 0.25f),
                end = Offset(size.width * 0.25f, size.height * 0.75f),
                strokeWidth = stroke.width
            )
        }
    }

    /**
     * Send icon (paper plane).
     */
    @Composable
    fun Send(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            val path = Path().apply {
                moveTo(size.width * 0.1f, size.height * 0.5f)
                lineTo(size.width * 0.9f, size.height * 0.5f)
                moveTo(size.width * 0.7f, size.height * 0.25f)
                lineTo(size.width * 0.9f, size.height * 0.5f)
                lineTo(size.width * 0.7f, size.height * 0.75f)
            }
            drawPath(path, color = tint, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    /**
     * Delete/Trash icon.
     */
    @Composable
    fun Delete(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            // Top line
            drawLine(
                color = tint,
                start = Offset(size.width * 0.3f, size.height * 0.2f),
                end = Offset(size.width * 0.7f, size.height * 0.2f),
                strokeWidth = stroke.width
            )
            // Body
            drawRect(
                color = tint,
                topLeft = Offset(size.width * 0.25f, size.height * 0.3f),
                size = Size(size.width * 0.5f, size.height * 0.55f),
                style = Stroke(width = 2.dp.toPx())
            )
            // Bottom lines
            drawLine(
                color = tint,
                start = Offset(size.width * 0.35f, size.height * 0.85f),
                end = Offset(size.width * 0.35f, size.height * 0.95f),
                strokeWidth = stroke.width
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.5f, size.height * 0.85f),
                end = Offset(size.width * 0.5f, size.height * 0.95f),
                strokeWidth = stroke.width
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.65f, size.height * 0.85f),
                end = Offset(size.width * 0.65f, size.height * 0.95f),
                strokeWidth = stroke.width
            )
        }
    }

    /**
     * Settings/Gear icon.
     */
    @Composable
    fun Settings(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Circle in center
            drawCircle(
                color = tint,
                radius = size.width * 0.15f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // Outer gear teeth
            for (i in 0 until 8) {
                val angle = i * 45f * (Math.PI / 180f).toFloat()
                val startX = center.x + (size.width * 0.35f * kotlin.math.cos(angle))
                val startY = center.y + (size.height * 0.35f * kotlin.math.sin(angle))
                val endX = center.x + (size.width * 0.45f * kotlin.math.cos(angle))
                val endY = center.y + (size.height * 0.45f * kotlin.math.sin(angle))
                drawLine(
                    color = tint,
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }

    /**
     * Chat/Speech bubble icon.
     */
    @Composable
    fun Chat(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Speech bubble
            drawRoundRect(
                color = tint,
                topLeft = Offset(size.width * 0.1f, size.height * 0.15f),
                size = Size(size.width * 0.75f, size.height * 0.55f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            // Tail
            val path = Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.7f)
                lineTo(size.width * 0.15f, size.height * 0.9f)
                lineTo(size.width * 0.4f, size.height * 0.7f)
            }
            drawPath(path, color = tint, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    /**
     * Cloud icon.
     */
    @Composable
    fun Cloud(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Simple cloud shape
            val path = Path().apply {
                moveTo(size.width * 0.25f, size.height * 0.6f)
                cubicTo(
                    size.width * 0.1f, size.height * 0.5f,
                    size.width * 0.15f, size.height * 0.25f,
                    size.width * 0.35f, size.height * 0.3f
                )
                cubicTo(
                    size.width * 0.4f, size.height * 0.15f,
                    size.width * 0.6f, size.height * 0.15f,
                    size.width * 0.65f, size.height * 0.3f
                )
                cubicTo(
                    size.width * 0.85f, size.height * 0.25f,
                    size.width * 0.9f, size.height * 0.5f,
                    size.width * 0.75f, size.height * 0.6f
                )
                lineTo(size.width * 0.25f, size.height * 0.6f)
                close()
            }
            drawPath(path, color = tint, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
    }

    /**
     * Computer/Device icon.
     */
    @Composable
    fun Computer(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Screen
            drawRect(
                color = tint,
                topLeft = Offset(size.width * 0.1f, size.height * 0.15f),
                size = Size(size.width * 0.8f, size.height * 0.5f),
                style = Stroke(width = 2.dp.toPx())
            )
            // Stand
            drawLine(
                color = tint,
                start = Offset(size.width * 0.5f, size.height * 0.65f),
                end = Offset(size.width * 0.5f, size.height * 0.8f),
                strokeWidth = 2.dp.toPx()
            )
            // Base
            drawLine(
                color = tint,
                start = Offset(size.width * 0.3f, size.height * 0.8f),
                end = Offset(size.width * 0.7f, size.height * 0.8f),
                strokeWidth = 2.dp.toPx()
            )
        }
    }

    /**
     * Download icon.
     */
    @Composable
    fun CloudDownload(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Cloud outline
            val cloudPath = Path().apply {
                moveTo(size.width * 0.25f, size.height * 0.45f)
                cubicTo(
                    size.width * 0.1f, size.height * 0.35f,
                    size.width * 0.15f, size.height * 0.15f,
                    size.width * 0.35f, size.height * 0.2f
                )
                cubicTo(
                    size.width * 0.4f, size.height * 0.05f,
                    size.width * 0.6f, size.height * 0.05f,
                    size.width * 0.65f, size.height * 0.2f
                )
                cubicTo(
                    size.width * 0.85f, size.height * 0.15f,
                    size.width * 0.9f, size.height * 0.35f,
                    size.width * 0.75f, size.height * 0.45f
                )
            }
            drawPath(cloudPath, color = tint, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))

            // Arrow down
            drawLine(
                color = tint,
                start = Offset(size.width * 0.5f, size.height * 0.5f),
                end = Offset(size.width * 0.5f, size.height * 0.85f),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.35f, size.height * 0.7f),
                end = Offset(size.width * 0.5f, size.height * 0.85f),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.65f, size.height * 0.7f),
                end = Offset(size.width * 0.5f, size.height * 0.85f),
                strokeWidth = 2.dp.toPx()
            )
        }
    }

    /**
     * Info icon.
     */
    @Composable
    fun Info(
        modifier: Modifier = Modifier.size(24.dp),
        tint: Color = Color.Unspecified
    ) {
        Canvas(modifier = modifier) {
            // Circle
            drawCircle(
                color = tint,
                radius = size.width * 0.4f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // Dot
            drawCircle(
                color = tint,
                radius = 1.5.dp.toPx(),
                center = Offset(center.x, center.y - size.height * 0.15f)
            )
            // Line
            drawLine(
                color = tint,
                start = Offset(center.x, center.y),
                end = Offset(center.x, center.y + size.height * 0.2f),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}