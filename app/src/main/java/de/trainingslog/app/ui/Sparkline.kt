package de.trainingslog.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.ui.theme.Tl

/** Small e1RM line (total reps if the exercise has only bodyweight sets). */
@Composable
fun Sparkline(logs: List<SessionLog>, modifier: Modifier) {
    if (logs.size < 2) { Box(modifier); return }
    val red = Tl.c.red
    val values = remember(logs) { val m = Calc.sparkMetric(logs); logs.map { Calc.value(it, m) } }
    Canvas(modifier) {
        val lo = values.min(); val hi = values.max(); val rg = (hi - lo).takeIf { it > 0 } ?: 1.0
        val pad = 3.dp.toPx()
        val path = Path()
        values.forEachIndexed { i, v ->
            val p = Offset(i / (values.size - 1f) * size.width, (size.height - pad - ((v - lo) / rg).toFloat() * (size.height - 2 * pad)))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, red, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}
