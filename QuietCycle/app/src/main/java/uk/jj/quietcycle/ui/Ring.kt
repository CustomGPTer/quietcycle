// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uk.jj.quietcycle.logic.Forecast
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** What the ring shows, in cycle days counted from 1. */
data class RingModel(
    val length: Int,
    /** Today's place on the ring, or null for no marker. */
    val day: Int?,
    /** Logged period days, starting at day 1. */
    val periodDays: Int,
    /** Further days this period would run if it lasts its usual length. */
    val periodAhead: Int,
    val fertile: IntRange?,
    val ovulation: IntRange?,
    /** The first day the next period could reasonably start. */
    val dueFrom: Int?,
)

fun ringModel(f: Forecast): RingModel? {
    val cs = f.cycleStart ?: return null
    val day = f.cycleDay ?: return null
    val length = max(f.stats.centre, day)
    val episode = f.episodes.last()
    val periodDays = episode.length.coerceAtMost(length)
    val ahead = f.expectedPeriodEnd?.let { (it - episode.end).toInt() } ?: 0
    fun clip(a: Long, b: Long): IntRange? {
        val x = (a - cs + 1).toInt().coerceAtLeast(1)
        val y = (b - cs + 1).toInt().coerceAtMost(length)
        return if (x <= y) x..y else null
    }
    val est = f.fertile.firstOrNull()
    val due = f.next?.let { (it.early - cs + 1).toInt() }?.coerceAtLeast(periodDays + ahead + 1)?.takeIf { it <= length }
    return RingModel(length, day, periodDays, ahead, est?.let { clip(it.start, it.end) }, est?.let { clip(it.ovEarly, it.ovLate) }, due)
}

/**
 * The cycle drawn as a ring, starting at the top and running clockwise.
 * [reveal] sweeps the ring in from 0 to 1. The marker glides to today's place, and a soft halo breathes behind it
 * unless reduced motion is on.
 */
@Composable
fun CycleRing(
    model: RingModel?,
    modifier: Modifier = Modifier,
    reveal: Float = 1f,
    stroke: Dp = 20.dp,
    breathe: Boolean = true,
    description: String = "",
    content: @Composable BoxScope.() -> Unit,
) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val pulse = if (breathe && !reduce) {
        val t = rememberInfiniteTransition(label = "halo")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo")
        v
    } else 0.5f
    val target = model?.day?.let { (it - 0.5f) / model.length } ?: 0f
    val marker by animateFloatAsState(target, if (reduce) snap() else tween(900, easing = FastOutSlowInEasing), label = "marker")

    Box(modifier.semantics { if (description.isNotEmpty()) contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val pad = sw * 0.9f
            val r = (size.minDimension - sw) / 2f - pad
            val c = center
            // Halo
            drawCircle(
                Brush.radialGradient(listOf(p.accent.copy(alpha = 0.10f + 0.08f * pulse), Color.Transparent), c, r + pad + sw * (0.2f + 0.5f * pulse)),
                r + pad + sw, c,
            )
            // Track
            drawCircle(p.inset, r, c, style = Stroke(sw))
            if (model == null) {
                drawCircle(p.inkFaint.copy(alpha = 0.55f), r, c, style = Stroke(sw * 0.12f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * 0.12f, sw * 0.55f)), cap = StrokeCap.Round))
                return@Canvas
            }
            val len = model.length.toFloat()
            fun arc(color: Color, from: Int, to: Int, width: Float = sw, effect: PathEffect? = null) =
                dayArc(color, from, to, len, r, c, width, reveal, effect)

            model.fertile?.let { arc(p.fertileSoft, it.first, it.last) }
            model.ovulation?.let { arc(p.fertile, it.first, it.last, sw * 0.30f) }
            model.dueFrom?.let { arc(p.period.copy(alpha = 0.85f), it, model.length, sw * 0.30f, PathEffect.dashPathEffect(floatArrayOf(sw * 0.02f, sw * 0.55f))) }
            if (model.periodAhead > 0) arc(p.period.copy(alpha = 0.32f), model.periodDays + 1, (model.periodDays + model.periodAhead).coerceAtMost(model.length))
            if (model.periodDays > 0) arc(p.period, 1, model.periodDays)

            if (model.day != null && reveal > 0.02f) {
                val a = Math.toRadians((-90.0 + 360.0 * marker * reveal))
                val at = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                drawCircle(p.ink.copy(alpha = 0.10f), sw * 0.98f, at)
                drawCircle(p.surface, sw * 0.78f, at)
                drawCircle(p.ink, sw * 0.78f, at, style = Stroke(sw * 0.16f))
                drawCircle(p.ink, sw * 0.20f, at)
            }
        }
        content()
    }
}

/** Draws the arc covering cycle days [from]..[to], with rounded ends that stay inside those days. */
private fun DrawScope.dayArc(color: Color, from: Int, to: Int, len: Float, r: Float, c: Offset, width: Float, reveal: Float, effect: PathEffect?) {
    if (to < from) return
    val cap = Math.toDegrees((width / 2f / r).toDouble()).toFloat()
    var start = -90f + (from - 1) / len * 360f
    var end = -90f + to / len * 360f
    end = minOf(end, -90f + reveal * 360f)
    if (end - start > 2.4f * cap) { start += cap; end -= cap }
    if (end <= start) return
    drawArc(
        color, start, end - start, useCenter = false,
        topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
        style = Stroke(width, cap = StrokeCap.Round, pathEffect = effect),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RingLegend(showFertile: Boolean) {
    val p = LocalPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LegendDot(p.period, "Period")
        if (showFertile) {
            LegendDot(p.fertileSoft, "Estimated fertile days", ring = p.fertile)
            LegendBar(p.fertile, "Ovulation range")
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String, ring: Color? = null) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(ring ?: color), contentAlignment = Alignment.Center) {
            if (ring != null) Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
    }
}

@Composable
fun LegendBar(color: Color, label: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(16.dp).height(4.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
    }
}
