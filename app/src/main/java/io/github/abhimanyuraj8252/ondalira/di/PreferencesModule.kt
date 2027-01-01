/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.di

import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AiPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AudioPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.DecoderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.DownloadPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.FoldersPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.GesturePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.MediaServerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.NetworkBookmarkPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SecureFolderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SeerrPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SettingsManager
import io.github.abhimanyuraj8252.ondalira.preferences.SubtitlesPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.YtdlPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.AndroidPreferenceStore
import io.github.abhimanyuraj8252.ondalira.preferences.preference.PreferenceStore
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val PreferencesModule =
  module {
    single { AndroidPreferenceStore(androidContext()) }.bind(PreferenceStore::class)

    single { AppearancePreferences(get(), androidContext()) }
    singleOf(::PlayerPreferences)
    singleOf(::GesturePreferences)
    singleOf(::DecoderPreferences)
    singleOf(::SubtitlesPreferences)
    singleOf(::AudioPreferences)
    singleOf(::AdvancedPreferences)
    single { BrowserPreferences(get(), androidContext()) }
    singleOf(::FoldersPreferences)
    singleOf(::NetworkBookmarkPreferences)
    singleOf(::AiPreferences)
    singleOf(::YtdlPreferences)
    singleOf(::SettingsManager)
    singleOf(::SecureFolderPreferences)
    singleOf(::SeerrPreferences)
    singleOf(::MediaServerPreferences)
    singleOf(::DownloadPreferences)
  }
