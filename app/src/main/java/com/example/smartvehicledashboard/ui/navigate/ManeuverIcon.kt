package com.example.smartvehicledashboard.ui.navigate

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.smartvehicledashboard.navigation.ManeuverKind
import kotlin.math.cos
import kotlin.math.sin

/** The turn arrow in the navigation banner, drawn in code for every kind of manoeuvre. */
@Composable
fun ManeuverIcon(kind: ManeuverKind, color: Color, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val stroke = w * 0.11f
        val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bottom = Offset(w * 0.5f, w * 0.92f)
        val middle = Offset(w * 0.5f, w * 0.5f)

        when (kind) {
            ManeuverKind.Arrive -> {
                drawCircle(color, radius = w * 0.30f, center = Offset(w / 2, w * 0.42f), style = style)
                drawCircle(color, radius = w * 0.10f, center = Offset(w / 2, w * 0.42f))
            }
            ManeuverKind.Roundabout -> {
                drawCircle(color, radius = w * 0.2f, center = Offset(w / 2, w * 0.42f), style = style)
                drawLine(color, bottom, Offset(w / 2, w * 0.62f), stroke, StrokeCap.Round)
                // Out at the top right
                val from = Offset(w * 0.64f, w * 0.28f)
                val to = Offset(w * 0.86f, w * 0.08f)
                drawLine(color, from, to, stroke, StrokeCap.Round)
                arrowHead(to, angleDeg = -45f, color, stroke)
            }
            ManeuverKind.UTurn -> {
                val path = Path().apply {
                    moveTo(w * 0.66f, w * 0.92f)
                    lineTo(w * 0.66f, w * 0.40f)
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(Offset(w * 0.30f, w * 0.22f), Size(w * 0.36f, w * 0.36f)),
                        startAngleDegrees = 0f, sweepAngleDegrees = -180f, forceMoveTo = false,
                    )
                    lineTo(w * 0.30f, w * 0.62f)
                }
                drawPath(path, color, style = style)
                arrowHead(Offset(w * 0.30f, w * 0.66f), angleDeg = 90f, color, stroke)
            }
            else -> {
                // A stem up the middle, then bent by the turn's angle (0 = straight on)
                val angle = when (kind) {
                    ManeuverKind.SlightLeft -> -45f
                    ManeuverKind.Left -> -90f
                    ManeuverKind.SharpLeft -> -135f
                    ManeuverKind.SlightRight -> 45f
                    ManeuverKind.Right -> 90f
                    ManeuverKind.SharpRight -> 135f
                    else -> 0f
                }
                val heading = Math.toRadians((angle - 90f).toDouble())
                val length = if (angle == 0f) w * 0.42f else w * 0.36f
                val end = Offset(
                    middle.x + (cos(heading) * length).toFloat(),
                    middle.y + (sin(heading) * length).toFloat(),
                )
                val path = Path().apply {
                    moveTo(bottom.x, bottom.y)
                    lineTo(middle.x, middle.y)
                    lineTo(end.x, end.y)
                }
                drawPath(path, color, style = style)
                arrowHead(end, angleDeg = angle - 90f, color, stroke)
            }
        }
    }
}

/** A filled triangle pointing along [angleDeg] (0° = right, -90° = up) with its tip at [tip]. */
private fun DrawScope.arrowHead(tip: Offset, angleDeg: Float, color: Color, stroke: Float) {
    val a = Math.toRadians(angleDeg.toDouble())
    val back = stroke * 1.9f
    val half = stroke * 1.5f
    val baseX = tip.x - (cos(a) * back).toFloat()
    val baseY = tip.y - (sin(a) * back).toFloat()
    val nx = (-sin(a) * half).toFloat()
    val ny = (cos(a) * half).toFloat()
    val head = Path().apply {
        moveTo(tip.x + (cos(a) * stroke * 0.4f).toFloat(), tip.y + (sin(a) * stroke * 0.4f).toFloat())
        lineTo(baseX + nx, baseY + ny)
        lineTo(baseX - nx, baseY - ny)
        close()
    }
    drawPath(head, color)
}
