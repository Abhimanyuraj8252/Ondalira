/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.content.Context
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import java.security.MessageDigest

/**
 * Per-track lyrics timing offset the user dialled in with the ±0.1s/±0.5s
 * controls, remembered across loads and app restarts.
 *
 * Sign convention (matches how the offset is applied everywhere it is read:
 * `targetTime = positionMs + offsetMs` in
 * [io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.getActiveLineIndex] and the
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
      LyricsSourceType.IMPORTED -> "IMPORTED"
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

/**
 * Where an offset came from, when Auto Sync set it: the offset that was
 * there before (Undo restores exactly this), the offset Auto Sync
 * applied, and the measured singing delay behind it (core sign:
 * positive = singing later than the stamps, lyrics ran ahead). Its
 * presence is also how Auto Sync knows an existing offset is its own
 * work it may re-measure, not a manual offset it must never overwrite.
 * Any manual offset change clears it.
 */
data class LyricsAutoOffsetProvenance(
  val previousOffsetMs: Int,
  val appliedOffsetMs: Int,
  val singingDelayMs: Int,
)

/**
 * The per-song lyrics source that was settled for a track: which slot,
 * which online provider when online, and whether the user chose it by
 * hand. A hand choice is never switched away from automatically; an
 * automatic choice (a measurement proved this source locks) is
 * remembered so later plays open on the synced source directly, with
 * its saved offset, and no click or re-measurement.
 */
data class LyricsRememberedSource(
  val source: LyricsSourceType,
  val onlineProvider: LyricsProvider? = null,
  val chosenByUser: Boolean = false,
)

/** The slice of storage the offset store needs, so the logic is unit-testable off-device. */
internal interface LyricsSyncOffsetBackend {
  fun get(key: String): Int

  fun put(
    key: String,
    offsetMs: Int,
  )

  fun remove(key: String)

  /** String values (remembered source, verified fingerprint); null when absent. */
  fun getString(key: String): String? = null

  fun putString(
    key: String,
    value: String,
  ) = Unit

  fun removeString(key: String) = Unit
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
    fromAutoSync: Boolean = false,
  ): Int {
    val clamped = LyricsSyncOffset.clamp(offsetMs)
    if (mediaPath.isBlank()) return clamped
    val key = LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider))
    if (clamped == 0) backend.remove(key) else backend.put(key, clamped)
    // A hand-dialled offset is manual from now on: Auto Sync must not
    // treat it as its own earlier work (and Undo must not resurrect).
    if (!fromAutoSync) clearProvenanceKeys(key)
    return clamped
  }

  /** Auto Sync provenance for this track+source, or null when the offset is manual/none. */
  fun readProvenance(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): LyricsAutoOffsetProvenance? {
    if (mediaPath.isBlank()) return null
    val key = LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider))
    if (backend.get(key + PROVENANCE_PRESENT_SUFFIX) != 1) return null
    return LyricsAutoOffsetProvenance(
      previousOffsetMs = LyricsSyncOffset.clamp(backend.get(key + PROVENANCE_PREVIOUS_SUFFIX)),
      appliedOffsetMs = LyricsSyncOffset.clamp(backend.get(key + PROVENANCE_APPLIED_SUFFIX)),
      singingDelayMs = backend.get(key + PROVENANCE_DELAY_SUFFIX).coerceIn(-10_000, 10_000),
    )
  }

  /** Records that Auto Sync applied [LyricsAutoOffsetProvenance.appliedOffsetMs] here. */
  fun writeProvenance(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    provenance: LyricsAutoOffsetProvenance,
  ) {
    if (mediaPath.isBlank()) return
    val key = LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider))
    backend.put(key + PROVENANCE_PRESENT_SUFFIX, 1)
    backend.put(key + PROVENANCE_PREVIOUS_SUFFIX, LyricsSyncOffset.clamp(provenance.previousOffsetMs))
    backend.put(key + PROVENANCE_APPLIED_SUFFIX, LyricsSyncOffset.clamp(provenance.appliedOffsetMs))
    backend.put(key + PROVENANCE_DELAY_SUFFIX, provenance.singingDelayMs.coerceIn(-10_000, 10_000))
  }

  fun clearProvenance(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ) {
    if (mediaPath.isBlank()) return
    clearProvenanceKeys(
      LyricsSyncOffset.key(mediaPath, LyricsSyncOffset.sourceKey(selectedSource, onlineProvider)),
    )
  }

  /**
   * The remembered per-song source choice, or null when none was settled.
   * Stored beside the offsets in the same preferences file: source and
   * offset belong together, because the offset slot is keyed by source —
   * losing the source choice silently reads a different (empty) offset
   * slot and the song looks unsynced again even though nothing was
   * deleted.
   */
  fun readRememberedSource(mediaPath: String): LyricsRememberedSource? {
    if (mediaPath.isBlank()) return null
    val raw = backend.getString(rememberedSourceKey(mediaPath)) ?: return null
    val parts = raw.split("|")
    val source =
      LyricsSourceType.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return null
    val provider =
      parts
        .getOrNull(1)
        ?.takeIf { it.isNotBlank() }
        ?.let { name -> LyricsProvider.entries.firstOrNull { it.name == name } }
    return LyricsRememberedSource(
      source = source,
      onlineProvider = if (source == LyricsSourceType.ONLINE) provider else null,
      chosenByUser = parts.getOrNull(2) == "user",
    )
  }

  /** Remembers the settled source for this song; never clears offsets or provenance. */
  fun writeRememberedSource(
    mediaPath: String,
    remembered: LyricsRememberedSource,
  ) {
    if (mediaPath.isBlank()) return
    // An automatic choice must not downgrade a hand choice for the same
    // slot: once the user picked this source themselves, it stays theirs.
    val existing = readRememberedSource(mediaPath)
    val chosenByUser =
      remembered.chosenByUser ||
        (existing?.chosenByUser == true &&
          existing.source == remembered.source &&
          existing.onlineProvider == remembered.onlineProvider)
    val value =
      listOf(
        remembered.source.name,
        remembered.onlineProvider?.name.orEmpty(),
        if (chosenByUser) "user" else "auto",
      ).joinToString("|")
    backend.putString(rememberedSourceKey(mediaPath), value)
  }

  /**
   * Fingerprint of the lyrics copy automatic Auto Sync last verified for
   * this track+source (measured clean, or corrected with the saved
   * offset). While the copy is unchanged, later plays skip the decode
   * entirely — the saved offset already holds the sync.
   */
  fun readVerifiedFingerprint(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): String? {
    if (mediaPath.isBlank()) return null
    return backend.getString(verifiedKey(mediaPath, selectedSource, onlineProvider))
  }

  fun writeVerifiedFingerprint(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    fingerprint: String,
  ) {
    if (mediaPath.isBlank() || fingerprint.isBlank()) return
    backend.putString(verifiedKey(mediaPath, selectedSource, onlineProvider), fingerprint)
  }

  /** Drops the verified marker (Undo, manual offset, source change): measure again next time. */
  fun clearVerifiedFingerprint(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ) {
    if (mediaPath.isBlank()) return
    backend.removeString(verifiedKey(mediaPath, selectedSource, onlineProvider))
  }

  private fun rememberedSourceKey(mediaPath: String): String =
    LyricsSyncOffset.key(mediaPath, "REMEMBERED_SOURCE")

  private fun verifiedKey(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): String =
    LyricsSyncOffset.key(
      mediaPath,
      "AUTO_VERIFIED:" + LyricsSyncOffset.sourceKey(selectedSource, onlineProvider),
    )

  private fun clearProvenanceKeys(key: String) {
    backend.remove(key + PROVENANCE_PRESENT_SUFFIX)
    backend.remove(key + PROVENANCE_PREVIOUS_SUFFIX)
    backend.remove(key + PROVENANCE_APPLIED_SUFFIX)
    backend.remove(key + PROVENANCE_DELAY_SUFFIX)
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

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(
      key: String,
      value: String,
    ) {
      preferences.edit().putString(key, value).apply()
    }

    override fun removeString(key: String) {
      preferences.edit().remove(key).apply()
    }
  }

  private companion object {
    const val PREFERENCES_NAME = "lyrics_sync_offsets"
    const val PROVENANCE_PRESENT_SUFFIX = "_auto_present"
    const val PROVENANCE_PREVIOUS_SUFFIX = "_auto_previous"
    const val PROVENANCE_APPLIED_SUFFIX = "_auto_applied"
    const val PROVENANCE_DELAY_SUFFIX = "_auto_delay"
  }
}
