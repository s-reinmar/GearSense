package com.gearsense.app.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.gearsense.app.ui.theme.GearSenseTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Animated circular donut progress indicator drawn with native Compose [Canvas].
 * Uses rounded stroke caps and displays centered primary and secondary labels.
 */
@Composable
fun DonutProgressChart(
  progress: Float,
  centerText: String,
  subText: String,
  color: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
  size: Dp = 148.dp,
  strokeWidth: Dp = 14.dp,
  trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
  val clampedProgress = progress.coerceIn(0f, 1f)
  val animatedProgress by animateFloatAsState(
    targetValue = clampedProgress,
    animationSpec = tween(
      durationMillis = 550,
      easing = FastOutSlowInEasing,
    ),
    label = "donut_progress_animation",
  )

  val outlineGlow = color.copy(alpha = 0.16f)
  val semanticDescription = "$centerText $subText"

  Box(
    modifier = modifier
      .size(size)
      .semantics { contentDescription = semanticDescription }
      .testTag("donut_progress_chart"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = strokeWidth.toPx().coerceAtMost(this.size.minDimension / 4f)
      val diameter = this.size.minDimension - strokePx
      val topLeft = Offset(
        x = (this.size.width - diameter) / 2f,
        y = (this.size.height - diameter) / 2f,
      )
      val arcSize = Size(diameter, diameter)

      // Background ring track
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

      if (animatedProgress > 0.001f) {
        val sweepAngle = animatedProgress * 360f

        // Subtle halo beneath active progress arc for depth
        drawArc(
          color = outlineGlow,
          startAngle = -90f,
          sweepAngle = sweepAngle,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx * 1.35f, cap = StrokeCap.Round),
        )

        // Primary progress arc
        drawArc(
          color = color,
          startAngle = -90f,
          sweepAngle = sweepAngle,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    Column(
      modifier = Modifier.padding(horizontal = strokeWidth + 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = centerText,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subText.isNotBlank()) {
        Text(
          text = subText,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Lightweight smooth sparkline chart with soft gradient fill, background helper grid,
 * and min / max / current value labels. Built purely on Compose [Canvas].
 */
@Composable
fun LiveLineChart(
  values: List<Float>,
  lineColor: Color = MaterialTheme.colorScheme.primary,
  unit: String = "",
  minLabel: Boolean = true,
  modifier: Modifier = Modifier,
  chartHeight: Dp = 128.dp,
) {
  val sanitizedValues = remember(values) { values.filter { it.isFinite() } }
  val stats = remember(sanitizedValues) { computeRangeStats(sanitizedValues) }

  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
  val dotCoreColor = MaterialTheme.colorScheme.surface
  val currentText = stats?.let { formatChartValue(it.current, unit) } ?: "—"
  val maxText = stats?.let { formatChartValue(it.max, unit) } ?: "—"
  val minText = stats?.let { formatChartValue(it.min, unit) } ?: "—"

  val currentLabel = stringResource(R.string.chart_label_current)
  val maxLabel = stringResource(R.string.chart_label_max)
  val minLabelText = stringResource(R.string.chart_label_min)
  val emptyStateText = stringResource(R.string.chart_empty_state)

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("live_line_chart"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(lineColor),
          )
          Column {
            Text(
              text = currentLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = currentText,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (minLabel) {
            ChartStatPill(
              label = minLabelText,
              value = minText,
            )
          }
          ChartStatPill(
            label = maxLabel,
            value = maxText,
          )
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(chartHeight),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawHorizontalGrid(
            gridColor = gridColor,
            lineCount = 4,
          )

          if (sanitizedValues.isEmpty() || stats == null) {
            return@Canvas
          }

          val verticalPadding = 10.dp.toPx()
          val horizontalPadding = 6.dp.toPx()
          val plotWidth = (size.width - horizontalPadding * 2f).coerceAtLeast(1f)
          val plotHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)
          val baselineY = size.height - verticalPadding

          val points = mapSeriesToPoints(
            series = sanitizedValues,
            minBound = stats.plotMin,
            maxBound = stats.plotMax,
            startX = horizontalPadding,
            plotWidth = plotWidth,
            topY = verticalPadding,
            plotHeight = plotHeight,
          )

          if (points.size == 1) {
            val single = points.first()
            drawLine(
              color = lineColor.copy(alpha = 0.4f),
              start = Offset(horizontalPadding, single.y),
              end = Offset(size.width - horizontalPadding, single.y),
              strokeWidth = 1.5.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )
            drawLiveEndpoint(
              center = single,
              color = lineColor,
              coreColor = dotCoreColor,
            )
            return@Canvas
          }

          val strokePath = buildSmoothPath(points)
          val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(points.last().x, baselineY)
            lineTo(points.first().x, baselineY)
            close()
          }

          drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
              colors = listOf(
                lineColor.copy(alpha = 0.28f),
                lineColor.copy(alpha = 0.05f),
                Color.Transparent,
              ),
              startY = verticalPadding,
              endY = baselineY,
            ),
          )

          drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(
              width = 2.5.dp.toPx(),
              cap = StrokeCap.Round,
              join = StrokeJoin.Round,
            ),
          )

          drawLiveEndpoint(
            center = points.last(),
            color = lineColor,
            coreColor = dotCoreColor,
          )
        }

        if (sanitizedValues.isEmpty()) {
          Text(
            text = emptyStateText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/**
 * Three-axis live line chart (e.g. X / Y / Z sensor channels) with a compact top color legend
 * and shared amplitude scale. Uses colors from [MaterialTheme.colorScheme].
 */
@Composable
fun MultiAxisLiveChart(
  xValues: List<Float>,
  yValues: List<Float>,
  zValues: List<Float>,
  modifier: Modifier = Modifier,
  unit: String = "",
  chartHeight: Dp = 140.dp,
  xColor: Color = MaterialTheme.colorScheme.primary,
  yColor: Color = MaterialTheme.colorScheme.tertiary,
  zColor: Color = MaterialTheme.colorScheme.error,
) {
  val cleanX = remember(xValues) { xValues.filter { it.isFinite() } }
  val cleanY = remember(yValues) { yValues.filter { it.isFinite() } }
  val cleanZ = remember(zValues) { zValues.filter { it.isFinite() } }

  val combinedBounds = remember(cleanX, cleanY, cleanZ) {
    val all = ArrayList<Float>(cleanX.size + cleanY.size + cleanZ.size).apply {
      addAll(cleanX)
      addAll(cleanY)
      addAll(cleanZ)
    }
    computeRangeStats(all)
  }

  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
  val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
  val dotCoreColor = MaterialTheme.colorScheme.surface
  val emptyStateText = stringResource(R.string.chart_empty_state)
  val minLabelText = stringResource(R.string.chart_label_min)
  val maxLabelText = stringResource(R.string.chart_label_max)

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("multi_axis_live_chart"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AxisLegendChip(
          axisLabel = stringResource(R.string.chart_axis_x),
          valueText = cleanX.lastOrNull()?.let { formatChartValue(it, unit) } ?: "—",
          color = xColor,
          modifier = Modifier.weight(1f),
        )
        AxisLegendChip(
          axisLabel = stringResource(R.string.chart_axis_y),
          valueText = cleanY.lastOrNull()?.let { formatChartValue(it, unit) } ?: "—",
          color = yColor,
          modifier = Modifier.weight(1f),
        )
        AxisLegendChip(
          axisLabel = stringResource(R.string.chart_axis_z),
          valueText = cleanZ.lastOrNull()?.let { formatChartValue(it, unit) } ?: "—",
          color = zColor,
          modifier = Modifier.weight(1f),
        )
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(chartHeight),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawHorizontalGrid(
            gridColor = gridColor,
            lineCount = 4,
          )

          val bounds = combinedBounds ?: return@Canvas
          val verticalPadding = 10.dp.toPx()
          val horizontalPadding = 6.dp.toPx()
          val plotWidth = (size.width - horizontalPadding * 2f).coerceAtLeast(1f)
          val plotHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)

          // Emphasize the 0 baseline when values cross zero (common for 3-axis sensors)
          if (bounds.plotMin < 0f && bounds.plotMax > 0f) {
            val zeroRatio = (0f - bounds.plotMin) / (bounds.plotMax - bounds.plotMin)
            val zeroY = verticalPadding + plotHeight * (1f - zeroRatio)
            drawLine(
              color = zeroLineColor,
              start = Offset(0f, zeroY),
              end = Offset(size.width, zeroY),
              strokeWidth = 1.dp.toPx(),
            )
          }

          val channels = listOf(
            cleanX to xColor,
            cleanY to yColor,
            cleanZ to zColor,
          )

          channels.forEach { (series, seriesColor) ->
            if (series.isEmpty()) return@forEach

            val points = mapSeriesToPoints(
              series = series,
              minBound = bounds.plotMin,
              maxBound = bounds.plotMax,
              startX = horizontalPadding,
              plotWidth = plotWidth,
              topY = verticalPadding,
              plotHeight = plotHeight,
            )

            if (points.size >= 2) {
              drawPath(
                path = buildSmoothPath(points),
                color = seriesColor,
                style = Stroke(
                  width = 2.dp.toPx(),
                  cap = StrokeCap.Round,
                  join = StrokeJoin.Round,
                ),
              )
            }

            drawLiveEndpoint(
              center = points.last(),
              color = seriesColor,
              coreColor = dotCoreColor,
              radiusDp = 3.5.dp,
            )
          }
        }

        if (combinedBounds == null) {
          Text(
            text = emptyStateText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (combinedBounds != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "$minLabelText: ${formatChartValue(combinedBounds.min, unit)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "$maxLabelText: ${formatChartValue(combinedBounds.max, unit)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ChartStatPill(
  label: String,
  value: String,
) {
  Column(horizontalAlignment = Alignment.End) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun AxisLegendChip(
  axisLabel: String,
  valueText: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(
      width = 1.dp,
      color = color.copy(alpha = 0.35f),
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(color),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = axisLabel,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = valueText,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

private data class ChartRangeStats(
  val min: Float,
  val max: Float,
  val current: Float,
  val plotMin: Float,
  val plotMax: Float,
)

private fun computeRangeStats(values: List<Float>): ChartRangeStats? {
  if (values.isEmpty()) return null
  var minValue = values.first()
  var maxValue = values.first()
  for (value in values) {
    if (value < minValue) minValue = value
    if (value > maxValue) maxValue = value
  }
  val span = maxValue - minValue
  val padding = if (span < 1e-4f) {
    max(abs(minValue) * 0.1f, 1f)
  } else {
    span * 0.1f
  }
  return ChartRangeStats(
    min = minValue,
    max = maxValue,
    current = values.last(),
    plotMin = minValue - padding,
    plotMax = maxValue + padding,
  )
}

private fun mapSeriesToPoints(
  series: List<Float>,
  minBound: Float,
  maxBound: Float,
  startX: Float,
  plotWidth: Float,
  topY: Float,
  plotHeight: Float,
): List<Offset> {
  val range = (maxBound - minBound).coerceAtLeast(1e-4f)
  if (series.size == 1) {
    val normalizedY = ((series.first() - minBound) / range).coerceIn(0f, 1f)
    return listOf(
      Offset(
        x = startX + plotWidth / 2f,
        y = topY + plotHeight * (1f - normalizedY),
      ),
    )
  }

  val stepX = plotWidth / (series.size - 1).toFloat()
  return List(series.size) { index ->
    val normalizedY = ((series[index] - minBound) / range).coerceIn(0f, 1f)
    Offset(
      x = startX + index * stepX,
      y = topY + plotHeight * (1f - normalizedY),
    )
  }
}

/**
 * Builds a monotonic cubic Bezier spline passing through all [points]
 * without vertical overshoot beyond local extrema.
 */
private fun buildSmoothPath(points: List<Offset>): Path {
  val path = Path()
  if (points.isEmpty()) return path
  path.moveTo(points.first().x, points.first().y)
  for (index in 1 until points.size) {
    val prev = points[index - 1]
    val curr = points[index]
    val midX = (prev.x + curr.x) / 2f
    path.cubicTo(
      x1 = midX,
      y1 = prev.y,
      x2 = midX,
      y2 = curr.y,
      x3 = curr.x,
      y3 = curr.y,
    )
  }
  return path
}

private fun DrawScope.drawHorizontalGrid(
  gridColor: Color,
  lineCount: Int,
) {
  if (lineCount < 2) return
  val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
  val strokePx = 1.dp.toPx()
  val verticalPadding = 10.dp.toPx()
  val usableHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)

  for (i in 0 until lineCount) {
    val y = verticalPadding + (usableHeight * i / (lineCount - 1).toFloat())
    drawLine(
      color = gridColor,
      start = Offset(0f, y),
      end = Offset(size.width, y),
      strokeWidth = strokePx,
      pathEffect = dash,
    )
  }
}

private fun DrawScope.drawLiveEndpoint(
  center: Offset,
  color: Color,
  coreColor: Color,
  radiusDp: Dp = 4.dp,
) {
  val radiusPx = radiusDp.toPx()
  drawCircle(
    color = color.copy(alpha = 0.24f),
    radius = radiusPx * 2f,
    center = center,
  )
  drawCircle(
    color = color,
    radius = radiusPx,
    center = center,
  )
  drawCircle(
    color = coreColor,
    radius = radiusPx * 0.45f,
    center = center,
  )
}

private fun formatChartValue(value: Float, unit: String): String {
  val absVal = abs(value)
  val formatted = when {
    absVal >= 100f || absVal == 0f -> String.format(Locale.getDefault(), "%.0f", value)
    absVal >= 10f -> String.format(Locale.getDefault(), "%.1f", value)
    else -> String.format(Locale.getDefault(), "%.2f", value)
  }
  return if (unit.isBlank()) formatted else "$formatted $unit"
}

@Preview(name = "Charts Light", showBackground = true)
@Preview(name = "Charts Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ChartComponentsPreview() {
  GearSenseTheme(dynamicColor = false) {
    Surface(color = MaterialTheme.colorScheme.background) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        DonutProgressChart(
          progress = 0.74f,
          centerText = "74%",
          subText = "Pamięć RAM",
          color = MaterialTheme.colorScheme.primary,
        )

        LiveLineChart(
          values = listOf(1420f, 1680f, 1550f, 1920f, 2140f, 2050f, 2380f, 2210f),
          lineColor = MaterialTheme.colorScheme.tertiary,
          unit = "MHz",
          minLabel = true,
        )

        MultiAxisLiveChart(
          xValues = listOf(0.12f, 0.45f, -0.22f, 0.31f, 0.08f, -0.15f, 0.24f),
          yValues = listOf(9.75f, 9.82f, 9.61f, 9.88f, 9.79f, 9.84f, 9.81f),
          zValues = listOf(-0.40f, -0.18f, 0.25f, -0.12f, 0.05f, 0.19f, -0.08f),
          unit = "m/s²",
        )

        Spacer(modifier = Modifier.height(4.dp))
      }
    }
  }
}
