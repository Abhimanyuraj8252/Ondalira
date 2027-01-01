// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.player.controls

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.VideoAspect

internal fun VideoAspect.icon() =
  when (this) {
    VideoAspect.Fit -> Icons.RoundedFilled.AspectRatio
    VideoAspect.Crop -> Icons.RoundedFilled.FitScreen
    VideoAspect.Stretch -> Icons.RoundedFilled.ZoomOutMap
  }
