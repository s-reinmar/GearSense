package com.gearsense.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

enum class BadgeType {
  Good,
  Warning,
  Neutral,
}

data class LiveMetricTileItem(
  val id: String,
  val title: String,
  val value: String,
  val subtitle: String? = null,
  val progress: Float? = null,
  val status: BadgeType = BadgeType.Neutral,
)

@Composable
fun MetricSectionCard(
  title: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  headerBadge: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 16.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
              .padding(8.dp)
              .size(20.dp),
          )
        }

        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )

        if (headerBadge != null) {
          headerBadge()
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
      )
      Spacer(modifier = Modifier.height(4.dp))

      content()
    }
  }
}

@Composable
fun ReadableInfoRow(
  label: String,
  value: String,
  description: String? = null,
  badge: String? = null,
  badgeType: BadgeType = BadgeType.Neutral,
  modifier: Modifier = Modifier,
  onCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val copiedTemplate = stringResource(R.string.copied_to_clipboard, value)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        if (onCopied != null) {
          onCopied(value)
        } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
          Toast.makeText(context, copiedTemplate, Toast.LENGTH_SHORT).show()
        }
      }
      .padding(horizontal = 16.dp, vertical = 12.dp)
      .testTag("info_row_${label.lowercase().replace(' ', '_')}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )

      if (badge != null) {
        StatusBadge(
          text = badge,
          type = badgeType,
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )

      Icon(
        imageVector = Icons.Rounded.ContentCopy,
        contentDescription = stringResource(R.string.cd_copy_value),
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(16.dp),
      )
    }

    if (!description.isNullOrBlank()) {
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun MetricProgressRow(
  label: String,
  progress: Float,
  primaryText: String,
  secondaryText: String,
  badge: String? = null,
  badgeType: BadgeType = BadgeType.Neutral,
  modifier: Modifier = Modifier,
) {
  val animatedProgress by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 350),
    label = "metric_progress",
  )

  val indicatorColor = when (badgeType) {
    BadgeType.Good -> MaterialTheme.colorScheme.tertiary
    BadgeType.Warning -> MaterialTheme.colorScheme.error
    BadgeType.Neutral -> MaterialTheme.colorScheme.primary
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )

      if (badge != null) {
        StatusBadge(text = badge, type = badgeType)
      }
    }

    LinearProgressIndicator(
      progress = { animatedProgress },
      modifier = Modifier
        .fillMaxWidth()
        .height(10.dp)
        .clip(RoundedCornerShape(999.dp))
        .testTag("metric_progress_bar"),
      color = indicatorColor,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Round,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = primaryText,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = secondaryText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun LiveMetricTileGrid(
  items: List<LiveMetricTileItem>,
  modifier: Modifier = Modifier,
  onTileCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items.chunked(2).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rowItems.forEach { item ->
          LiveMetricTile(
            item = item,
            modifier = Modifier.weight(1f),
            onClick = {
              val copyText = "${item.title}: ${item.value}"
              val clipboard = context.getSystemService(ClipboardManager::class.java)
              clipboard?.setPrimaryClip(ClipData.newPlainText(item.title, copyText))
              if (onTileCopied != null) {
                onTileCopied(copyText)
              } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                Toast.makeText(
                  context,
                  context.getString(R.string.copied_to_clipboard, copyText),
                  Toast.LENGTH_SHORT,
                ).show()
              }
            },
          )
        }
        if (rowItems.size == 1) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun LiveMetricTile(
  item: LiveMetricTileItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val indicatorColor = when (item.status) {
    BadgeType.Good -> MaterialTheme.colorScheme.tertiary
    BadgeType.Warning -> MaterialTheme.colorScheme.error
    BadgeType.Neutral -> MaterialTheme.colorScheme.primary
  }

  Surface(
    onClick = onClick,
    modifier = modifier
      .heightIn(min = 84.dp)
      .testTag("live_metric_tile_${item.id}"),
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
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (item.progress != null) {
          Text(
            text = "${(item.progress.coerceIn(0f, 1f) * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = indicatorColor,
          )
        }
      }

      Text(
        text = item.value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (item.progress != null) {
        val animatedProgress by animateFloatAsState(
          targetValue = item.progress.coerceIn(0f, 1f),
          animationSpec = tween(durationMillis = 300),
          label = "tile_progress_${item.id}",
        )
        LinearProgressIndicator(
          progress = { animatedProgress },
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(999.dp)),
          color = indicatorColor,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
          strokeCap = StrokeCap.Round,
        )
      }

      if (!item.subtitle.isNullOrBlank()) {
        Text(
          text = item.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun StatusBadge(
  text: String,
  type: BadgeType,
  modifier: Modifier = Modifier,
) {
  val (containerColor, contentColor) = when (type) {
    BadgeType.Good -> {
      MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    BadgeType.Warning -> {
      MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    BadgeType.Neutral -> {
      MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
  }

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = containerColor,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = contentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}
