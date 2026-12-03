package com.gearsense.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.gearsense.app.data.HardwareTestEngine
import com.gearsense.app.data.StereoChannel
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class DeadPixelColorSpec(
  val color: Color,
  @StringRes val nameRes: Int,
)

// Exact diagnostic primary/neutral RGB test signals required for dead-pixel inspection
private val DEAD_PIXEL_COLORS = listOf(
  DeadPixelColorSpec(Color(0xFFFF0000), R.string.hwtest_color_red),
  DeadPixelColorSpec(Color(0xFF00FF00), R.string.hwtest_color_green),
  DeadPixelColorSpec(Color(0xFF0000FF), R.string.hwtest_color_blue),
  DeadPixelColorSpec(Color(0xFFFFFFFF), R.string.hwtest_color_white),
  DeadPixelColorSpec(Color(0xFF000000), R.string.hwtest_color_black),
  DeadPixelColorSpec(Color(0xFF808080), R.string.hwtest_color_gray),
)

private data class ActiveTouchPoint(
  val id: Long,
  val position: Offset,
  val slotIndex: Int,
)

@Composable
fun HardwareTestScreen(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val engine = remember(context) { HardwareTestEngine(context.applicationContext) }
  val hasVibrator = remember(engine) { engine.hasVibrator() }
  val scope = rememberCoroutineScope()

  var isDeadPixelTestOpen by rememberSaveable { mutableStateOf(false) }
  var playingChannel by remember { mutableStateOf<StereoChannel?>(null) }
  var audioJob by remember { mutableStateOf<Job?>(null) }

  DisposableEffect(engine) {
    onDispose {
      audioJob?.cancel()
      audioJob = null
      engine.cancelVibration()
    }
  }

  val playStereo: (StereoChannel) -> Unit = { channel ->
    audioJob?.cancel()
    playingChannel = channel
    audioJob = scope.launch {
      try {
        engine.playStereoTone(channel = channel)
      } finally {
        if (playingChannel == channel) {
          playingChannel = null
        }
      }
    }
  }

  HardwareTestScreenContent(
    hasVibrator = hasVibrator,
    playingChannel = playingChannel,
    onLaunchDeadPixelTest = { isDeadPixelTestOpen = true },
    onPlayStereoChannel = playStereo,
    onTriggerShortClick = { engine.triggerShortClick() },
    onTriggerLongPattern = { engine.triggerLongPattern() },
    modifier = modifier,
  )

  if (isDeadPixelTestOpen) {
    DeadPixelTestFullscreenDialog(
      onDismiss = { isDeadPixelTestOpen = false },
    )
  }
}

@Composable
private fun HardwareTestScreenContent(
  hasVibrator: Boolean,
  playingChannel: StereoChannel?,
  onLaunchDeadPixelTest: () -> Unit,
  onPlayStereoChannel: (StereoChannel) -> Unit,
  onTriggerShortClick: () -> Unit,
  onTriggerLongPattern: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("hardware_test_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      DeadPixelTestCard(
        onLaunchTest = onLaunchDeadPixelTest,
      )

      MultiTouchTestCard()

      StereoSpeakerTestCard(
        playingChannel = playingChannel,
        onPlayChannel = onPlayStereoChannel,
      )

      VibrationHapticsTestCard(
        hasVibrator = hasVibrator,
        onTriggerShortClick = onTriggerShortClick,
        onTriggerLongPattern = onTriggerLongPattern,
      )
    }
  }
}

@Composable
private fun DeadPixelTestCard(
  onLaunchTest: () -> Unit,
) {
  MetricSectionCard(
    title = stringResource(R.string.hwtest_card_pixels),
    icon = Icons.Rounded.Tv,
    headerBadge = {
      StatusBadge(
        text = stringResource(R.string.hwtest_pixels_badge),
        type = BadgeType.Neutral,
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.hwtest_pixels_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = onLaunchTest,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("dead_pixel_launch_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Fullscreen,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.hwtest_pixels_launch))
      }
    }
  }
}

@Composable
private fun DeadPixelTestFullscreenDialog(
  onDismiss: () -> Unit,
) {
  var colorIndex by rememberSaveable { mutableIntStateOf(0) }
  var showStartupHint by rememberSaveable { mutableStateOf(true) }
  val currentSpec = DEAD_PIXEL_COLORS[colorIndex]
  val currentColorName = stringResource(currentSpec.nameRes)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
      dismissOnBackPress = true,
      dismissOnClickOutside = false,
    ),
  ) {
    val dialogView = LocalView.current
    val hostContext = LocalContext.current

    DisposableEffect(dialogView, hostContext) {
      val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
      val activityWindow = hostContext.findActivity()?.window

      dialogWindow?.let { win ->
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        win.setDimAmount(0f)
        @Suppress("DEPRECATION")
        run {
          win.statusBarColor = AndroidColor.TRANSPARENT
          win.navigationBarColor = AndroidColor.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          win.attributes = win.attributes.apply {
            layoutInDisplayCutoutMode =
              WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
          }
        }
        WindowCompat.setDecorFitsSystemWindows(win, false)
        WindowCompat.getInsetsController(win, dialogView).apply {
          systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
          hide(WindowInsetsCompat.Type.systemBars())
        }
      }

      activityWindow?.let { win ->
        WindowCompat.getInsetsController(win, win.decorView).apply {
          systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
          hide(WindowInsetsCompat.Type.systemBars())
        }
      }

      onDispose {
        activityWindow?.let { win ->
          WindowCompat.getInsetsController(win, win.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(currentSpec.color)
        .pointerInput(Unit) {
          detectTapGestures(
            onTap = {
              showStartupHint = false
              colorIndex = (colorIndex + 1) % DEAD_PIXEL_COLORS.size
            },
            onLongPress = {
              onDismiss()
            },
          )
        }
        .testTag("dead_pixel_fullscreen_surface"),
      contentAlignment = Alignment.Center,
    ) {
      if (showStartupHint) {
        Surface(
          modifier = Modifier
            .padding(24.dp)
            .widthIn(max = 360.dp),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
          tonalElevation = 6.dp,
          border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
          ),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = stringResource(
                R.string.hwtest_pixels_hint_title,
                colorIndex + 1,
                DEAD_PIXEL_COLORS.size,
                currentColorName,
              ),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              textAlign = TextAlign.Center,
            )
            Text(
              text = stringResource(R.string.hwtest_pixels_hint_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            FilledTonalButton(
              onClick = onDismiss,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("dead_pixel_exit_button"),
            ) {
              Text(text = stringResource(R.string.hwtest_pixels_exit))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MultiTouchTestCard() {
  var activeTouches by remember { mutableStateOf<List<ActiveTouchPoint>>(emptyList()) }
  var maxTouches by rememberSaveable { mutableIntStateOf(0) }

  val colorScheme = MaterialTheme.colorScheme
  val touchPalette = remember(colorScheme) {
    listOf(
      colorScheme.primary,
      colorScheme.tertiary,
      colorScheme.error,
      colorScheme.secondary,
      colorScheme.inversePrimary,
      colorScheme.onSurfaceVariant,
    )
  }
  val gridColor = colorScheme.outlineVariant.copy(alpha = 0.45f)
  val labelBgColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
  val labelTextStyle = MaterialTheme.typography.labelSmall.copy(
    color = colorScheme.onSurface,
    fontWeight = FontWeight.SemiBold,
  )
  val textMeasurer = rememberTextMeasurer()

  MetricSectionCard(
    title = stringResource(R.string.hwtest_card_multitouch),
    icon = Icons.Rounded.TouchApp,
    headerBadge = {
      StatusBadge(
        text = stringResource(R.string.hwtest_multitouch_max, maxTouches),
        type = if (maxTouches >= 2) BadgeType.Good else BadgeType.Neutral,
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusBadge(
            text = stringResource(R.string.hwtest_multitouch_active, activeTouches.size),
            type = if (activeTouches.isNotEmpty()) BadgeType.Good else BadgeType.Neutral,
          )
          StatusBadge(
            text = stringResource(R.string.hwtest_multitouch_max, maxTouches),
            type = BadgeType.Neutral,
          )
        }

        TextButton(
          onClick = {
            maxTouches = activeTouches.size
          },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("multitouch_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(text = stringResource(R.string.hwtest_multitouch_reset))
        }
      }

      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .height(256.dp)
          .clip(RoundedCornerShape(16.dp))
          .testTag("multitouch_canvas_area"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(touchPalette.size) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent()
                  val pressedPoints = event.changes
                    .filter { it.pressed }
                    .mapIndexed { index, change ->
                      change.consume()
                      ActiveTouchPoint(
                        id = change.id.value,
                        position = change.position,
                        slotIndex = index,
                      )
                    }
                  activeTouches = pressedPoints
                  if (pressedPoints.size > maxTouches) {
                    maxTouches = pressedPoints.size
                  }
                }
              }
            },
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
            val gridStroke = 1.dp.toPx()

            // Subtle reference crosshair grid
            for (step in 1..3) {
              val x = size.width * step / 4f
              val y = size.height * step / 4f
              drawLine(
                color = gridColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = gridStroke,
                pathEffect = dash,
              )
              drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = gridStroke,
                pathEffect = dash,
              )
            }

            val outerRadius = 40.dp.toPx()
            val ringRadius = 30.dp.toPx()
            val ringStroke = 3.dp.toPx()
            val coreRadius = 6.dp.toPx()
            val labelPadH = 6.dp.toPx()
            val labelPadV = 3.dp.toPx()
            val labelGap = 10.dp.toPx()

            activeTouches.forEach { point ->
              val paletteIndex = ((point.id and 0x7FFFFFFFL) % touchPalette.size.toLong()).toInt()
              val fingerColor = touchPalette[paletteIndex]
              val pos = point.position

              // Axis guide lines under finger
              drawLine(
                color = fingerColor.copy(alpha = 0.28f),
                start = Offset(pos.x, 0f),
                end = Offset(pos.x, size.height),
                strokeWidth = 1.dp.toPx(),
              )
              drawLine(
                color = fingerColor.copy(alpha = 0.28f),
                start = Offset(0f, pos.y),
                end = Offset(size.width, pos.y),
                strokeWidth = 1.dp.toPx(),
              )

              // Glow, ring, and center dot
              drawCircle(
                color = fingerColor.copy(alpha = 0.18f),
                radius = outerRadius,
                center = pos,
              )
              drawCircle(
                color = fingerColor,
                radius = ringRadius,
                center = pos,
                style = Stroke(width = ringStroke),
              )
              drawCircle(
                color = fingerColor,
                radius = coreRadius,
                center = pos,
              )

              // Coordinates pill clamped cleanly inside canvas bounds
              val coordLabel = "#${point.slotIndex + 1} (${pos.x.roundToInt()}, ${pos.y.roundToInt()})"
              val textLayout = textMeasurer.measure(
                text = coordLabel,
                style = labelTextStyle,
              )
              val boxWidth = textLayout.size.width + labelPadH * 2f
              val boxHeight = textLayout.size.height + labelPadV * 2f
              val desiredX = (pos.x - boxWidth / 2f).coerceIn(4f, (size.width - boxWidth - 4f).coerceAtLeast(4f))
              val desiredY = if (pos.y - outerRadius - labelGap - boxHeight >= 4f) {
                pos.y - outerRadius - labelGap - boxHeight
              } else {
                (pos.y + outerRadius + labelGap).coerceAtMost((size.height - boxHeight - 4f).coerceAtLeast(4f))
              }

              drawRoundRect(
                color = labelBgColor,
                topLeft = Offset(desiredX, desiredY),
                size = Size(boxWidth, boxHeight),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
              )
              drawText(
                textLayoutResult = textLayout,
                topLeft = Offset(desiredX + labelPadH, desiredY + labelPadV),
              )
            }
          }

          if (activeTouches.isEmpty()) {
            Text(
              text = stringResource(R.string.hwtest_multitouch_prompt),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 24.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StereoSpeakerTestCard(
  playingChannel: StereoChannel?,
  onPlayChannel: (StereoChannel) -> Unit,
) {
  val badgeText = when (playingChannel) {
    StereoChannel.Left -> stringResource(R.string.hwtest_stereo_badge_left)
    StereoChannel.Right -> stringResource(R.string.hwtest_stereo_badge_right)
    null -> stringResource(R.string.hwtest_stereo_badge_idle)
  }

  MetricSectionCard(
    title = stringResource(R.string.hwtest_card_stereo),
    icon = Icons.Rounded.VolumeUp,
    headerBadge = {
      StatusBadge(
        text = badgeText,
        type = if (playingChannel != null) BadgeType.Good else BadgeType.Neutral,
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.hwtest_stereo_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        StereoChannelButton(
          label = stringResource(R.string.hwtest_stereo_left),
          isActive = playingChannel == StereoChannel.Left,
          onClick = { onPlayChannel(StereoChannel.Left) },
          modifier = Modifier
            .weight(1f)
            .testTag("stereo_left_button"),
        )
        StereoChannelButton(
          label = stringResource(R.string.hwtest_stereo_right),
          isActive = playingChannel == StereoChannel.Right,
          onClick = { onPlayChannel(StereoChannel.Right) },
          modifier = Modifier
            .weight(1f)
            .testTag("stereo_right_button"),
        )
      }
    }
  }
}

@Composable
private fun StereoChannelButton(
  label: String,
  isActive: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (isActive) {
    Button(
      onClick = onClick,
      modifier = modifier.heightIn(min = 48.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.VolumeUp,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  } else {
    FilledTonalButton(
      onClick = onClick,
      modifier = modifier.heightIn(min = 48.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.VolumeUp,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun VibrationHapticsTestCard(
  hasVibrator: Boolean,
  onTriggerShortClick: () -> Unit,
  onTriggerLongPattern: () -> Unit,
) {
  MetricSectionCard(
    title = stringResource(R.string.hwtest_card_haptics),
    icon = Icons.Rounded.Vibration,
    headerBadge = {
      StatusBadge(
        text = stringResource(
          if (hasVibrator) R.string.hwtest_haptics_available else R.string.hwtest_haptics_unavailable,
        ),
        type = if (hasVibrator) BadgeType.Good else BadgeType.Warning,
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(
          if (hasVibrator) R.string.hwtest_haptics_desc else R.string.hwtest_haptics_unavailable_desc,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        FilledTonalButton(
          onClick = onTriggerShortClick,
          enabled = hasVibrator,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("haptics_short_click_button"),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text(
            text = stringResource(R.string.hwtest_haptics_click),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onTriggerLongPattern,
          enabled = hasVibrator,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("haptics_long_pattern_button"),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text(
            text = stringResource(R.string.hwtest_haptics_pattern),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun HardwareTestScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    HardwareTestScreenContent(
      hasVibrator = true,
      playingChannel = StereoChannel.Left,
      onLaunchDeadPixelTest = {},
      onPlayStereoChannel = {},
      onTriggerShortClick = {},
      onTriggerLongPattern = {},
    )
  }
}
