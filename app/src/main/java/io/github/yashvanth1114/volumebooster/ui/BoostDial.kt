package io.github.yashvanth1114.volumebooster.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yashvanth1114.volumebooster.R

private const val START_ANGLE = 135f
private const val FULL_SWEEP = 270f
private const val GRADIENT_OFFSET = 15f

/** Circular gauge showing the current boost level. */
@Composable
fun BoostDial(
    boostPercent: Int,
    maxPercent: Int,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val fraction by animateFloatAsState(
        targetValue = boostPercent.toFloat() / maxPercent,
        label = "boost",
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val idle = MaterialTheme.colorScheme.outline

    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.075f
            val inset = stroke / 2 + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = track,
                startAngle = START_ANGLE,
                sweepAngle = FULL_SWEEP,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            if (fraction > 0f) {
                // The sweep gradient starts at 0°, so rotate the canvas to line it up with the arc.
                // The arc starts GRADIENT_OFFSET degrees in, so its round start cap stays teal
                // instead of picking up the pink from the gradient's wrap-around.
                rotate(START_ANGLE - GRADIENT_OFFSET) {
                    drawArc(
                        brush = if (active) {
                            Brush.sweepGradient(
                                0f to BoostTeal,
                                0.05f to BoostTeal,
                                0.42f to BoostOrange,
                                0.8f to BoostPink,
                                1f to BoostPink,
                            )
                        } else {
                            Brush.linearGradient(listOf(idle, idle))
                        },
                        startAngle = GRADIENT_OFFSET,
                        sweepAngle = FULL_SWEEP * fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "+$boostPercent%",
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = stringResource(R.string.boost_label),
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 3.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
