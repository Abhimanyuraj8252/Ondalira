/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.jellyfin

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Guards the episode-row download slot against dead buttons: a state may only
 * render as a button when a real action backs it. "Downloaded" is a status,
 * so it must always resolve to the non-clickable indicator.
 */
class EpisodeDownloadAffordanceTest {
  @Test
  fun downloadedIsAlwaysAStatusIndicatorNeverAButton() {
    for (hasDownload in listOf(true, false)) {
      for (hasCancel in listOf(true, false)) {
        assertEquals(
          EpisodeDownloadAffordance.DOWNLOADED_INDICATOR,
          episodeDownloadAffordance(EpisodeDownloadState.DOWNLOADED, hasDownload, hasCancel),
        )
      }
    }
  }

  @Test
  fun notDownloadedIsAButtonOnlyWithADownloadAction() {
    assertEquals(
      EpisodeDownloadAffordance.DOWNLOAD,
      episodeDownloadAffordance(EpisodeDownloadState.NOT_DOWNLOADED, hasDownloadAction = true, hasCancelAction = false),
    )
    assertEquals(
      EpisodeDownloadAffordance.NONE,
      episodeDownloadAffordance(EpisodeDownloadState.NOT_DOWNLOADED, hasDownloadAction = false, hasCancelAction = true),
    )
  }

  @Test
  fun activeIsACancelButtonOnlyWithACancelAction() {
    assertEquals(
      EpisodeDownloadAffordance.CANCEL,
      episodeDownloadAffordance(EpisodeDownloadState.ACTIVE, hasDownloadAction = false, hasCancelAction = true),
    )
    assertEquals(
      EpisodeDownloadAffordance.ACTIVE_INDICATOR,
      episodeDownloadAffordance(EpisodeDownloadState.ACTIVE, hasDownloadAction = true, hasCancelAction = false),
    )
  }

  @Test
  fun noStateRendersNothing() {
    assertEquals(
      EpisodeDownloadAffordance.NONE,
      episodeDownloadAffordance(null, hasDownloadAction = true, hasCancelAction = true),
    )
  }
}
