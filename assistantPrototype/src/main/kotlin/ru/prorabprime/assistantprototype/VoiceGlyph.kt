package ru.prorabprime.assistantprototype

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun VoiceGlyph(stop: Boolean = false) {
    val color = MaterialTheme.colorScheme.onPrimary
    val label = if (stop) "Завершить запись" else "Записать голосовое сообщение"
    Canvas(Modifier.size(24.dp).semantics { contentDescription = label }) {
        if (stop) {
            val edge = 12.dp.toPx()
            drawRoundRect(
                color,
                Offset(center.x - edge / 2, center.y - edge / 2),
                Size(edge, edge),
                CornerRadius(2.dp.toPx()),
            )
        } else {
            val stroke = 2.dp.toPx()
            val capsuleWidth = 6.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(center.x - capsuleWidth / 2, 2.dp.toPx()),
                size = Size(capsuleWidth, 12.dp.toPx()),
                cornerRadius = CornerRadius(capsuleWidth / 2),
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                size = Size(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawLine(
                color,
                Offset(center.x, 19.dp.toPx()),
                Offset(center.x, 22.dp.toPx()),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}
