/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.MpvConfigOverride
import io.github.abhimanyuraj8252.ondalira.preferences.MpvConfigOverridePolicy
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import org.koin.compose.koinInject

@Composable
fun MpvConfigOverride.isOwnedByMpvConf(): Boolean {
  val selectedOptions = currentMpvConfigOverrideOptions()
  return optionNames.any(selectedOptions::contains)
}

@Composable
fun isMpvOptionOwnedByConfig(optionName: String): Boolean = optionName in currentMpvConfigOverrideOptions()

@Composable
fun isAnyMpvOptionOwnedByConfig(optionNames: Set<String>): Boolean {
  val selectedOptions = currentMpvConfigOverrideOptions()
  return optionNames.any(selectedOptions::contains)
}

@Composable
fun currentMpvConfigOverrideOptions(): Set<String> {
  val preferences = koinInject<AdvancedPreferences>()
  val storedValues by preferences.mpvConfOverrides.collectAsState()
  return remember(storedValues) {
    MpvConfigOverridePolicy.effectiveOptionNames(MpvConfigOverride.resolveOptionNames(storedValues))
  }
}
