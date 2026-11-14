package com.agorevski.haymaker.ui.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import com.agorevski.haymaker.motion.Landmark

/**
 * Compose skeleton overlay. [imageWidth]/[imageHeight] = PoseFrame image size; the skeleton is
 * fitted (FIT_CENTER) so it lines up with a PreviewView using ScaleType.FIT_CENTER.
 */
@Composable
fun SkeletonOverlay(
    landmarks: List<Landmark>,
    imageWidth: Int,
    imageHeight: Int,
    modifier: Modifier = Modifier,
    showFrame: Boolean = true,
) {
    val density = LocalDensity.current
    val painter = remember(density) {
        SkeletonPainter(strokeWidth = with(density) { 4f * this.density }, jointRadius = with(density) { 3.5f * this.density })
    }
    val rect = remember { RectF() }
    Canvas(modifier) {
        SkeletonPainter.fitRect(size.width, size.height, imageWidth.coerceAtLeast(1), imageHeight.coerceAtLeast(1), rect)
        if (showFrame) {
            drawRect(
                Color(0x553FC1FF), topLeft = androidx.compose.ui.geometry.Offset(rect.left, rect.top),
                size = androidx.compose.ui.geometry.Size(rect.width(), rect.height()), style = Stroke(2f),
            )
        }
        // Landmarks may lie outside the image (MediaPipe extrapolates); keep them inside the camera frame.
        clipRect(rect.left, rect.top, rect.right, rect.bottom) {
            drawIntoCanvas { painter.draw(it.nativeCanvas, landmarks, rect) }
        }
    }
}
