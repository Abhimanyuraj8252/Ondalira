/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.repository.lyrics

import android.content.Context
import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import java.security.MessageDigest

/**
 * Per-track lyrics timing offset the user dialled in with the ±0.1s/±0.5s
 * controls, remembered across loads and app restarts.
 *
 * Sign convention (matches how the offset is applied everywhere it is read:
 * `targetTime = positionMs + offsetMs` in
 * [app.gyrolet.mpvrx.utils.media.LyricsUtils.getActiveLineIndex] and the
 * `rawPositionMs = position + syncOffsetMs` lambdas in the lyrics UI):
 * a **positive** offset makes lines light up **earlier** (the lyrics are
 * shifted ahead, so use it when the displayed lyrics lag behind the singing),
 * and a **negative** offset makes them light up **later** (use it when the
 * lyrics run ahead of the singing). The existing "+0.5s"/"-0.5s" button
 * labels do not spell that direction out; see the Phase 1 report for the
 * suggested label strings.
 *
 * The key follows the [EditedLyricsStore] pattern — a SHA-256 of the track
 * identity, never the raw path — extended with the lyrics source, because the
 * same file can be a few hundred milliseconds off from one provider and exact
 * from the embedded tag: an offset tuned for one source must not leak into
 * another. Storage is a dedicated SharedPreferences file (the repo's pattern
 * for small per-item state) written with `apply()`, so a tap on the offset
 * controls costs no disk wait on the UI thread and no polling anywhere.
 */
internal object LyricsSyncOffset {
  /** Hard bound either way; beyond this the "offset" is a different edit, not drift. */
  const val MAX_OFFSET_MS = 10_000

  fun clamp(offsetMs: Int): Int = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)

  /**
   * Which lyrics an offset belongs to. Online lyrics are keyed by the provider
   * that actually supplied them when known, so switching provider restores
   * that provider's own offset instead of carrying the previous one over.
   */
  fun sourceKey(
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): String =
    when (selectedSource) {
      LyricsSourceType.ONLINE -> "ONLINE:${onlineProvider?.name ?: "AUTO"}"
      LyricsSourceType.EMBEDDED -> "EMBEDDED"
      LyricsSourceType.LOCAL -> "LOCAL"
    }

  fun key(
    mediaPath: String,
    sourceKey: String,
  ): String {
    val digest =
      MessageDigest
        .getInstance("SHA-256")
        .digest("$mediaPath\n$sourceKey".toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return "lyrics_sync_offset_$digest"
  }
}

/** The slice of storage the offset store needs, so the logic is unit-testable off-device. */
internal interface LyricsSyncOffsetBackend {
  fun get(key: String): Int

  fun put(
    key: String,
    offsetMs: Int,
  )

  fun remove(key: String)
}

internal class LyricsSyncOffsetStore(
  private val backend: LyricsSyncOffsetBackend,
) {
  constructor(context: Context) : this(SharedPreferencesBackend(context))

  /** The saved offset for this track+source, clamped; 0 when none was ever saved. */
  fun read(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): Int {
    if (mediaPath.isBlank()) return 0
    return LyricsSyncOffset.clamp(
      backend.get(LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider))),
    )
  }

  /**
   * Saves [offsetMs] for this track+source and returns the clamped value that
   * was stored. Zero removes the entry, so reset leaves no stale row behind.
   */
  fun write(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    offsetMs: Int,
  ): Int {
    val clamped = LyricsSyncOffset.clamp(offsetMs)
    if (mediaPath.isBlank()) return clamped
    val key = LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider))
    if (clamped == 0) backend.remove(key) else backend.put(key, clamped)
    return clamped
  }

  private class SharedPreferencesBackend(
    context: Context,
  ) : LyricsSyncOffsetBackend {
    private val preferences by lazy {
      context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    override fun get(key: String): Int = preferences.getInt(key, 0)

    override fun put(
      key: String,
      offsetMs: Int,
    ) {
      preferences.edit().putInt(key, offsetMs).apply()
    }

    override fun remove(key: String) {
      preferences.edit().remove(key).apply()
    }
  }

  private companion object {
    const val PREFERENCES_NAME = "lyrics_sync_offsets"
  }
}
