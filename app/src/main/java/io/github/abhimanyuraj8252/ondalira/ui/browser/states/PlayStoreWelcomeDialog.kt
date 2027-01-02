// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser.states

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberConnectedShape

@Composable
internal fun PlayStoreWelcomeDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val colors = MaterialTheme.colorScheme
  val githubUrl = stringResource(R.string.github_repo_url)
  val telegramUrl = stringResource(R.string.telegram_group_url)
  val continueFocus = rememberTvInitialFocusRequester()

  fun openLink(url: String) {
    try {
      context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
      AppToast.warning(context, resources.getString(R.string.no_app_for_action))
    }
  }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(Icons.RoundedFilled.AutoAwesome, contentDescription = null, modifier = Modifier.size(24.dp))
    },
    title = {
      val welcomeTitle = stringResource(R.string.play_store_welcome_title)
      Text(
        text = welcomeTitle,
        style =
          MaterialTheme.typography.headlineSmall.copy(
            fontFamily =
              io.github.abhimanyuraj8252.ondalira.ui.theme.expressiveDisplayFontForText(welcomeTitle),
            fontWeight = FontWeight.ExtraBold,
          ),
        color = MaterialTheme.colorScheme.onSurface,
        softWrap = true,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = stringResource(R.string.play_store_welcome_intro),
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          softWrap = true,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          WelcomeLink(
            title = stringResource(R.string.play_store_welcome_github_title),
            description = stringResource(R.string.play_store_welcome_github_description),
            icon = AppIcon(R.drawable.ic_github),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            containerColor = colors.primary.copy(alpha = 0.14f),
            contentColor = colors.onSurface,
            accentColor = colors.primary,
            onClick = { openLink(githubUrl) },
          )
          WelcomeLink(
            title = stringResource(R.string.play_store_welcome_telegram_title),
            description = stringResource(R.string.play_store_welcome_telegram_description),
            icon = Icons.RoundedFilled.Person,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            containerColor = colors.secondary.copy(alpha = 0.14f),
            contentColor = colors.onSurface,
            accentColor = colors.secondary,
            onClick = { openLink(telegramUrl) },
          )
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(
        onClick = onDismiss,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .tvInitialFocus(continueFocus),
      ) {
        Text(
          text = stringResource(R.string.play_store_welcome_continue),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          softWrap = true,
        )
      }
    },
  )
}

@Composable
private fun WelcomeLink(
  title: String,
  description: String,
  icon: AppIcon,
  shape: Shape,
  containerColor: Color,
  contentColor: Color,
  accentColor: Color,
  onClick: () -> Unit,
) {
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  Surface(
    onClick = onClick,
    modifier =
      Modifier
        .fillMaxWidth()
        .tvFocusHighlight(shape, clipToShape = false)
        .then(
          io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheenModifier(shape, glass),
        ),
    shape = shape,
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    contentColor = contentColor,
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.softAccentPillColor(accentColor, glass),
        contentColor = accentColor,
      ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = title,
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.titleMediumEmphasized,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          softWrap = true,
        )
        Text(
          text = description,
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          softWrap = true,
        )
      }
      Icon(Icons.RoundedFilled.Link, contentDescription = null, modifier = Modifier.size(20.dp), tint = accentColor)
    }
  }
}
