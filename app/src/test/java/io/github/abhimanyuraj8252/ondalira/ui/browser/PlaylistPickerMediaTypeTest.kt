// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser

import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.folderPreviewIncludesMedia
import io.github.abhimanyuraj8252.ondalira.ui.browser.folderlist.folderBlacklistHides
import org.junit.Test

class PlaylistPickerMediaTypeTest {
  @Test fun audioFolderPreviewUsesSongsOnly() {
    // Audio picker / Music tab: never a video frame, whatever the browser preference says.
    check(folderPreviewIncludesMedia(isAudioOnly = true, includeAudio = true, mediaIsAudio = true))
    check(!folderPreviewIncludesMedia(isAudioOnly = true, includeAudio = true, mediaIsAudio = false))
    check(folderPreviewIncludesMedia(isAudioOnly = true, includeAudio = false, mediaIsAudio = true))
    check(!folderPreviewIncludesMedia(isAudioOnly = true, includeAudio = false, mediaIsAudio = false))
  }

  @Test fun videoOnlyFolderPreviewUsesVideosOnly() {
    // Video picker (includeAudio pinned off): never song artwork.
    check(!folderPreviewIncludesMedia(isAudioOnly = false, includeAudio = false, mediaIsAudio = true))
    check(folderPreviewIncludesMedia(isAudioOnly = false, includeAudio = false, mediaIsAudio = false))
  }

  @Test fun mixedBrowserPreviewUsesEither() {
    check(folderPreviewIncludesMedia(isAudioOnly = false, includeAudio = true, mediaIsAudio = true))
    check(folderPreviewIncludesMedia(isAudioOnly = false, includeAudio = true, mediaIsAudio = false))
  }

  @Test fun videoOnlyListHidesVideoBlacklistedFolderDespiteAudio() {
    // includeAudioBrowser on, folder blacklisted for video only: the mixed browser keeps it for
    // its songs, the video picker must not.
    check(
      !folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = false,
        includeAudio = true,
        audioHidden = false,
        videoHidden = true,
      ),
    )
    check(
      folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = true,
        includeAudio = true,
        audioHidden = false,
        videoHidden = true,
      ),
    )
    // Not video-blacklisted: shown in both.
    check(
      !folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = true,
        includeAudio = true,
        audioHidden = false,
        videoHidden = false,
      ),
    )
    // Audio blacklist alone never hides a folder from the video picker.
    check(
      !folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = true,
        includeAudio = true,
        audioHidden = true,
        videoHidden = false,
      ),
    )
  }

  @Test fun mixedAndAudioBlacklistBehaviourUnchanged() {
    // Mixed browser, audio not included: video blacklist hides.
    check(
      folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = false,
        includeAudio = false,
        audioHidden = false,
        videoHidden = true,
      ),
    )
    // Mixed browser, both blacklisted: hides.
    check(
      folderBlacklistHides(
        audioOnly = false,
        forceExcludeAudio = false,
        includeAudio = true,
        audioHidden = true,
        videoHidden = true,
      ),
    )
    // Audio-only list follows the audio blacklist alone.
    check(
      folderBlacklistHides(
        audioOnly = true,
        forceExcludeAudio = false,
        includeAudio = false,
        audioHidden = true,
        videoHidden = false,
      ),
    )
    check(
      !folderBlacklistHides(
        audioOnly = true,
        forceExcludeAudio = false,
        includeAudio = false,
        audioHidden = false,
        videoHidden = true,
      ),
    )
  }
}
