/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R

/**
 * The one shared Ondalira logo, used on every page/header that shows the
 * brand mark (Music, Network, Tools, Profile, Settings tiles, About,
 * onboarding, player header, TV rail, plugin cards).
 *
 * The approved dragon artwork is transparent and already circular, so it
 * sits directly on the page background — exactly like the Music Folders
 * header. Never wrap this in a Surface/Box with a background, border or
 * ring: a coloured container behind the logo is the "ajeeb box" the owner
 * flagged, and it must look identical on every page. Only [size] varies
 * with context; the artwork itself never changes.
 */
@Composable
internal fun OndaliraLogo(
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  contentDescription: String? = null,
) {
  Image(
    painter = painterResource(R.drawable.ondalira_dragon),
    contentDescription = contentDescription,
    modifier = modifier.size(size).clip(CircleShape),
    contentScale = ContentScale.Crop,
  )
}
