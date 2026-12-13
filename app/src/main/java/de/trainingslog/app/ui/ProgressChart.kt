package de.trainingslog.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.Metric
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.ui.theme.Barlow
import de.trainingslog.app.ui.theme.BarlowCondensed
import de.trainingslog.app.ui.theme.TNUM
import de.trainingslog.app.ui.theme.Tl
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private val axisStyle = TextStyle(fontFamily = Barlow, fontSize = 13.sp, fontFeatureSettings = TNUM)
private val repStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, fontFeatureSettings = TNUM)
private val lastStyle = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFeatureSettings = TNUM)

/** Chart geometry, shared by drawing and touch handling. */
private class Geo(
    val w: Float, val h: Float, val l: Float, val r: Float, val t: Float, val b: Float,
    val lo: Double, val hi: Double, val step: Double, val px: FloatArray, val py: FloatArray, val narrow: Boolean,
) {
    fun y(v: Double): Float = t + ((hi - v) / (hi - lo)).toFloat() * (h - t - b)
    fun nearest(x: Float): Int = px.indices.minBy { abs(px[it] - x) }
    fun ticks(): List<Double> = generateSequence(lo) { it + step }.takeWhile { it <= hi + step / 2 }.toList()
}

private fun tickLabel(v: Double) = Fmt.num(Calc.round2(v))

private fun geo(values: List<Double>, days: List<Long>, w: Float, h: Float, d: Density, tm: TextMeasurer): Geo = with(d) {
    val narrow = w.toDp().value < 520
    var lo = values.min(); var hi = values.max()
    if (hi == lo) { hi += 1; lo = max(0.0, lo - 1) }
    val pv = (hi - lo) * .18
    lo = max(0.0, lo - pv); hi += pv
    val st = Calc.niceStep((hi - lo) / 4)
    lo = floor(lo / st) * st; hi = ceil(hi / st) * st
    // Margins wide enough for the y labels and the value printed after the last dot.
    var widest = 0
    var y = lo
    while (y <= hi + st / 2) { widest = max(widest, tm.measure(tickLabel(y), axisStyle).size.width); y += st }
    val lastW = tm.measure(Fmt.num1(values.last()), lastStyle).size.width
    val l = max((if (narrow) 38 else 48).dp.toPx(), widest + 12.dp.toPx())
    val r = max((if (narrow) 50 else 66).dp.toPx(), lastW + 20.dp.toPx())
    val t = 30.dp.toPx(); val b = 30.dp.toPx()
    val x0 = days.first(); val x1 = days.last(); val iw = w - l - r
    val px = FloatArray(days.size) { i -> if (x1 == x0) l + iw / 2 else l + (days[i] - x0).toFloat() / (x1 - x0) * iw }
    val g = Geo(w, h, l, r, t, b, lo, hi, st, px, FloatArray(values.size), narrow)
    values.forEachIndexed { i, v -> g.py[i] = g.y(v) }
    g
}

@Composable
fun ProgressChart(logs: List<SessionLog>, metric: Metric, modifier: Modifier) {
    val c = Tl.c
    if (logs.isEmpty()) {
        Box(
            modifier.drawBehind {
                drawRoundRect(
                    c.line, cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            Text("Noch keine Einträge. Trag unten deinen ersten Satz ein.", color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
        }
        return
    }
    val tm = rememberTextMeasurer()
    val values = remember(logs, metric) { logs.map { Calc.value(it, metric) } }
    val days = remember(logs) { logs.map { it.date.toEpochDay() } }
    var sel by remember(logs, metric) { mutableStateOf<Int?>(null) }
    val desc = "Fortschritt ${metric.label}: ${logs.size} Einheiten, zuletzt ${Fmt.num1(values.last())} ${metric.unit} am ${Fmt.dateShort(logs.last().date)}"

    Canvas(
        modifier
            .semantics { contentDescription = desc }
            .pointerInput(values, days) {
                detectTapGestures { o ->
                    val i = geo(values, days, size.width.toFloat(), size.height.toFloat(), this, tm).nearest(o.x)
                    sel = if (sel == i) null else i
                }
            }
            .pointerInput(values, days) {
                // Long-press and drag to scrub; a plain horizontal swipe is left to the pager (switches metric).
                detectDragGesturesAfterLongPress(
                    onDragStart = { o -> sel = geo(values, days, size.width.toFloat(), size.height.toFloat(), this, tm).nearest(o.x) },
                ) { ch, _ ->
                    ch.consume()
                    sel = geo(values, days, size.width.toFloat(), size.height.toFloat(), this, tm).nearest(ch.position.x)
                }
            },
    ) {
        val g = geo(values, days, size.width, size.height, this, tm)
        val n = values.size

        // Grid and y labels
        for (v in g.ticks()) {
            val yy = g.y(v)
            drawLine(c.line, Offset(g.l, yy), Offset(size.width - g.r + 8.dp.toPx(), yy), 1.dp.toPx())
            text(tm, tickLabel(v), axisStyle, c.mute, c.bg, g.l - 8.dp.toPx(), yy + 4.dp.toPx(), align = 1f)
        }
        // x labels, thinned; the last one always shown
        val gap = (if (g.narrow) 60 else 76).dp.toPx()
        val lx = g.px.last()
        var prev = -1e9f
        for (i in 0 until n) {
            val x = g.px[i]; val last = i == n - 1
            if (last || (x - prev >= gap && lx - x >= gap)) {
                text(tm, Fmt.dateShort(logs[i].date), axisStyle, c.mute, c.bg, x, size.height - 8.dp.toPx(), align = if (last && n > 1) 1f else .5f)
                prev = x
            }
        }
        // Area and line
        val line = Path().apply { for (i in 0 until n) if (i == 0) moveTo(g.px[i], g.py[i]) else lineTo(g.px[i], g.py[i]) }
        val area = Path().apply {
            addPath(line)
            lineTo(g.px.last(), size.height - g.b); lineTo(g.px.first(), size.height - g.b); close()
        }
        drawPath(area, c.soft)
        drawPath(line, c.red, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))

        // Selection guide
        val s = sel?.takeIf { it < n }
        if (s != null) {
            drawLine(c.mute.copy(alpha = .6f), Offset(g.px[s], g.t - 6.dp.toPx()), Offset(g.px[s], size.height - g.b), 1.dp.toPx())
        }
        // Dots and rep labels
        val spacing = if (n > 1) (g.px.last() - g.px.first()) / (n - 1) else 99.dp.toPx()
        for (i in 0 until n) {
            val p = Offset(g.px[i], g.py[i]); val last = i == n - 1
            if (last) drawCircle(c.red, 6.dp.toPx(), p)
            else {
                drawCircle(c.bg, 4.dp.toPx(), p)
                drawCircle(c.red, 4.dp.toPx(), p, style = Stroke(2.5.dp.toPx()))
            }
            if (metric == Metric.TOP && (spacing >= 28.dp.toPx() || last)) {
                val reps = Calc.topSet(logs[i].sets)?.reps ?: 0
                text(tm, "×$reps", repStyle, c.blue, c.bg, p.x, p.y - 12.dp.toPx(), align = .5f)
            }
        }
        // Value of the last session
        text(tm, Fmt.num1(values.last()), lastStyle, c.ink, c.bg, g.px.last() + 10.dp.toPx(), g.py.last() + 6.dp.toPx(), align = 0f)

        if (s != null) tooltip(tm, g, s, logs[s], values[s], metric, c.band, c.red.copy(alpha = .25f))
    }
}

/** Draws [s] with its baseline at [baseline]; align 0 = start, .5 = centre, 1 = end at [x]. Backed by a small plate in [halo]. */
private fun DrawScope.text(tm: TextMeasurer, s: String, style: TextStyle, color: Color, halo: Color, x: Float, baseline: Float, align: Float) {
    val r = tm.measure(s, style.copy(color = color))
    val tl = Offset(x - r.size.width * align, baseline - r.firstBaseline)
    // Small plate in the background colour so labels stay readable where they cross a line.
    val p = 2.dp.toPx()
    drawRoundRect(halo, Offset(tl.x - p, tl.y + p), Size(r.size.width + 2 * p, r.size.height - 2 * p), CornerRadius(p * 2))
    drawText(r, topLeft = tl)
}

private fun DrawScope.tooltip(tm: TextMeasurer, g: Geo, i: Int, log: SessionLog, value: Double, metric: Metric, bg: Color, ring: Color) {
    val text: AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(Fmt.dateLong(log.date)) }
        append("\n")
        append(Fmt.sets(log.sets))
        append("\n")
        withStyle(SpanStyle(color = Color(0xFFC4C4BF))) { append(metric.label + ": " + Fmt.num1(value) + " " + metric.unit) }
    }
    val pad = 8.dp.toPx()
    val maxW = min(240.dp.toPx(), size.width - 16.dp.toPx() - 2 * pad).toInt().coerceAtLeast(1)
    val r = tm.measure(text, TextStyle(fontFamily = Barlow, fontSize = 13.sp, lineHeight = 18.sp, color = Color.White, fontFeatureSettings = TNUM), constraints = Constraints(maxWidth = maxW))
    val bw = r.size.width + 2 * pad; val bh = r.size.height + 2 * pad
    val x = (g.px[i] - bw / 2).coerceIn(4.dp.toPx(), size.width - bw - 4.dp.toPx())
    val y = if (g.py[i] - bh - 14.dp.toPx() >= 0f) g.py[i] - bh - 14.dp.toPx() else g.py[i] + 14.dp.toPx()
    drawCircle(ring, 11.dp.toPx(), Offset(g.px[i], g.py[i]))
    drawRoundRect(bg, Offset(x, y), Size(bw, bh), CornerRadius(8.dp.toPx()))
    drawText(r, topLeft = Offset(x + pad, y + pad))
}
