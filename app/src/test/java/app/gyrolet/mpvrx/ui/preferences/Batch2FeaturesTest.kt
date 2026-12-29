package app.gyrolet.mpvrx.ui.preferences

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch2FeaturesTest {
  @Test
  fun downloadTemplateSanitizerStripsShellMetacharacters() {
    val dirty = "format-sort=res:720; rm -rf / `whoami` \$HOME | cat & echo"
    val clean = DownloadTemplatePresets.sanitizeRawOptions(dirty)
    assertFalse(clean.contains(";"))
    assertFalse(clean.contains("`"))
    assertFalse(clean.contains("\$"))
    assertFalse(clean.contains("|"))
    assertFalse(clean.contains("&"))
    assertTrue(clean.startsWith("format-sort=res:720"))
  }

  @Test
  fun downloadTemplateDefaultsCoverSealCorePresets() {
    val ids = DownloadTemplatePresets.defaults.map { it.id }.toSet()
    assertTrue(ids.containsAll(listOf("best_video", "data_saver", "audio_only", "compat_mp4", "playlist_archive")))
  }
}
