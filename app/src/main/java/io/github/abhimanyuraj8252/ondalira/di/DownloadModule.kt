/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.di

import io.github.abhimanyuraj8252.ondalira.domain.download.AppDownloadManager
import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLocations
import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadOutputReservations
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import io.github.abhimanyuraj8252.ondalira.domain.download.YtdlpDownloadEngine
import io.github.abhimanyuraj8252.ondalira.domain.jellyfin.JellyfinOfflineSyncManager
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val DownloadModule =
  module {
    single { DownloadLocations(androidContext(), get()) }
    single { DownloadOutputReservations(get<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>().downloadItemDao()) }
    single {
      AppDownloadManager(
        androidContext(),
        get<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>().downloadItemDao(),
        get(),
        get(),
      )
    }
    single { YtdlpDownloadEngine(androidContext(), get(), get()) }
    single { LinkDownloadCoordinator(get(), get()) }
    single {
      JellyfinOfflineSyncManager(
        androidContext(),
        get<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>().downloadItemDao(),
        get(),
        get(),
      )
    }
  }
