package com.gearsense.app.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme

@Composable
fun AboutScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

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
        .testTag("about_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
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
            .padding(horizontal = 24.dp, vertical = 28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(
              width = 1.dp,
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_gearsense_app_icon),
              contentDescription = stringResource(R.string.cd_gearsense_emblem),
              modifier = Modifier
                .padding(12.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp)),
            )
          }

          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          StatusBadge(
            text = stringResource(R.string.about_motto),
            type = BadgeType.Good,
            modifier = Modifier.testTag("about_privacy_badge"),
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.about_section_app_info),
        icon = Icons.Rounded.Info,
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.about_label_name),
          value = stringResource(R.string.app_name),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.about_label_version),
          value = versionLabel,
          badge = stringResource(R.string.about_badge_ready),
          badgeType = BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.about_label_package),
          value = BuildConfig.APPLICATION_ID,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.about_section_privacy),
        icon = Icons.Rounded.VerifiedUser,
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.about_label_privacy),
          value = stringResource(R.string.about_motto),
          description = stringResource(R.string.about_desc_privacy),
          badge = stringResource(R.string.about_badge_local),
          badgeType = BadgeType.Good,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.about_label_stack),
          value = stringResource(R.string.about_value_stack),
          description = stringResource(R.string.about_desc_stack),
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AboutScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    AboutScreen()
  }
}
