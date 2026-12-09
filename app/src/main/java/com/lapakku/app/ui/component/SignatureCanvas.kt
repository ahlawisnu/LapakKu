package com.lapakku.app.ui.component

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Kanvas tanda tangan sederhana: menggambar dengan jari, lalu diekspor ke Bitmap.
 */
@Composable
fun SignatureCanvas(
    modifier: Modifier = Modifier,
    onBitmapChanged: (Bitmap?) -> Unit
) {
    var paths by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var currentPath by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val strokeColor = MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> currentPath = listOf(offset) },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPath = currentPath + change.position
                        },
                        onDragEnd = {
                            if (currentPath.isNotEmpty()) paths = paths + listOf(currentPath)
                            currentPath = emptyList()
                        },
                        onDragCancel = { currentPath = emptyList() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                val allPaths = paths + if (currentPath.isNotEmpty()) listOf(currentPath) else emptyList()
                allPaths.forEach { path ->
                    if (path.size > 1) {
                        path.zipWithNext().forEach { (a, b) ->
                            drawLine(strokeColor, a, b, strokeWidth = 5.dp.toPx())
                        }
                    }
                }
                if (allPaths.isEmpty()) {
                    drawLine(
                        brush = Brush.linearGradient(listOf(strokeColor.copy(alpha = 0.3f), strokeColor.copy(alpha = 0.3f))),
                        start = Offset(40f, size.height - 50f),
                        end = Offset(size.width - 40f, size.height - 50f),
                        strokeWidth = 2f
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Gambar tanda tangan di atas",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    paths = emptyList()
                    currentPath = emptyList()
                    onBitmapChanged(null)
                }
            ) { Text("Hapus") }
            OutlinedButton(
                onClick = { onBitmapChanged(renderBitmap(paths, stroke = android.graphics.Color.BLACK)) }
            ) { Text("Pakai") }
        }
    }
}

/** Render paths Compose ke Bitmap Android. */
private fun renderBitmap(paths: List<List<Offset>>, stroke: Int): Bitmap? {
    if (paths.isEmpty()) return null
    val bitmap = Bitmap.createBitmap(800, 300, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = stroke
        style = Paint.Style.STROKE
        strokeWidth = 8f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val scaleX = 800f / 1000f
    val scaleY = 300f / 500f
    paths.forEach { path ->
        val androidPath = Path()
        path.forEachIndexed { i, offset ->
            val x = offset.x * scaleX
            val y = offset.y * scaleY
            if (i == 0) androidPath.moveTo(x, y) else androidPath.lineTo(x, y)
        }
        canvas.drawPath(androidPath, paint)
    }
    return bitmap
}