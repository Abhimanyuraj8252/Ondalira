/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.content.Context
import android.util.LruCache
import io.github.abhimanyuraj8252.ondalira.data.lyrics.LrcLibApiService
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.BiniLyricsProvider
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.LyricsFetchQuery
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.LyricsProviderRegistry
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.ProviderOutcome
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.TrackRef
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.withBackgroundVocals
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsAutoSyncDecision
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsAutoSyncGate
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsOffsetEstimator
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourcePriority
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.preferences.AudioPreferences
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import io.github.abhimanyuraj8252.ondalira.utils.media.EmbeddedLyricsExtractor
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsAligner
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsAudioEnvelope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Lyrics for one track, plus which of its sources they came from. */
data class LyricsResult(
  val embeddedLyrics: Lyrics? = null,
  val onlineLyrics: Lyrics? = null,
  val activeLyrics: Lyrics? = null,
  val selectedSource: LyricsSourceType = LyricsSourceType.EMBEDDED,
  val availableSources: List<LyricsSourceType> = emptyList(),
  /** Which provider stands behind [onlineLyrics]. */
  val onlineProvider: LyricsProvider? = null,
  /**
   * What the picker should show: the chosen provider when it came through, or
   * null when the answer came from the automatic race and the choice is moot.
   */
  val preferredOnlineProvider: LyricsProvider? = null,
  /** What the automatic race produced, kept so switching back to it is free. */
  val autoOnlineLyrics: Lyrics? = null,
  val autoOnlineProvider: LyricsProvider? = null,
  /** Every online answer seen for this track, so changing provider costs no network. */
  val onlineByProvider: Map<LyricsProvider, Lyrics> = emptyMap(),
  /** Providers that answered with nothing for this track. */
  val missingProviders: Set<LyricsProvider> = emptySet(),
  /** Providers that errored out or timed out for this track. */
  val failedProviders: Set<LyricsProvider> = emptySet(),
  /** A saved copy from the editor / Tap-to-Sync exists for this track. */
  val hasSavedEdits: Boolean = false,
  /** A saved copy the user imported (file/paste) exists for this track. */
  val hasImportedLyrics: Boolean = false,
  /** A synced copy fetched online and saved for offline use exists. */
  val hasAutoSyncedLyrics: Boolean = false,
  /**
   * Title/artist/duration signature the online lookup in this result was
   * attempted with. A cached result whose lookup ran before the track
   * metadata landed must not block a later load that knows the title.
   */
  val onlineLookupKey: String? = null,
  /** The remembered source for this song was picked by the user by hand. */
  val rememberedSourceChosenByUser: Boolean = false,
) {
  /** Any per-song saved copy (edited, imported or auto-synced) exists. */
  val hasSavedLyricsCopy: Boolean
    get() = hasSavedEdits || hasImportedLyrics || hasAutoSyncedLyrics
  /** Folds what one lookup learned about each provider into this track's statuses. */
  fun withOutcomes(result: OnlineLyricsResult): LyricsResult {
    val answered = result.byProvider.keys
    return copy(
      missingProviders = (missingProviders - answered - result.failed) + result.missing,
      failedProviders = (failedProviders - answered - result.missing) + result.failed,
    )
  }
}

/** What one online lookup produced, and what else it saw on the way. */
data class OnlineLyricsResult(
  val provider: LyricsProvider? = null,
  val lyrics: Lyrics? = null,
  /** Whether this came from the automatic race rather than one chosen source. */
  val raced: Boolean = false,
  val byProvider: Map<LyricsProvider, Lyrics> = emptyMap(),
  val missing: Set<LyricsProvider> = emptySet(),
  val failed: Set<LyricsProvider> = emptySet(),
)

internal data class PlaybackLyricsSnapshot(
  val mediaPath: String,
  val generation: Long,
  val lyrics: Lyrics?,
  val offsetMs: Int,
  val isLoading: Boolean,
  val errorMessage: String?,
  val publisherActive: Boolean = true,
)

/**
 * Where the player gets its lyrics.
 *
 * Embedded tags and a sidecar `.lrc` are read locally; everything else is
 * fetched from one of the [LyricsProvider]s. On an automatic lookup every
 * provider is asked at the same time and their answers are taken in priority
 * order, so a miss on a slow host costs only the wait for its budget rather
 * than a round trip before the next is tried — and the first word-timed answer
 * in that order wins outright.
 */
class LyricsRepository(
  private val context: Context,
  lrcLibApiService: LrcLibApiService,
  private val audioPreferences: AudioPreferences,
) {
  companion object {
    private const val TAG = "LyricsRepository"
    private val BRACKETED_REGEX =
      Regex(
        """[\(\[\{\uFF08\uFF3B\uFF5B\u3010\u300E\u300C\u3014\u3008\u300A]([^)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B\u300C]*)[\)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B\u300C]""",
      )
    private val TRACK_NO_REGEX = Regex("""^\s*\d{1,3}\s*[\._-]\s+""")
    private val RECORDING_VERSION_REGEX =
      Regex(
        """\b(live|remix|remixed|mix|acoustic|unplugged|instrumental|karaoke|demo|edit|cover|sped|slowed|nightcore|lofi|extended|remaster|remastered)\b""",
        RegexOption.IGNORE_CASE,
      )
    private val YOUTUBE_ID_REGEX = Regex("""\s*\[[a-zA-Z0-9_-]{6,16}\]\s*$""")
    private val MEDIA_EXT_REGEX =
      Regex(
        """\.(mp3|flac|m4a|aac|wav|ogg|opus|wma|alac|ape|mp4|mkv|webm|avi|mov|flv|wmv|m4v|3gp|ts)$""",
        RegexOption.IGNORE_CASE,
      )
    private val YOUTUBE_NOISE_REGEX =
      Regex(
        """(?i)\b(official\s+(music\s+)?video|official\s+audio|official\s+lyric\s+video|lyric\s+video|lyrics\s+video|lyrical\s+video|full\s+song\s+lyrics|full\s+song|full\s+video|video\s+song|music\s+video|lyrical|lyrics|audio|visualizer|remastered|remaster|4k|hd|8k|mv)\b""",
      )
    private val SEGMENT_DELIMITER_REGEX = Regex("""\s*[|｜¦/／]\s*""")
    private val HYPHEN_DELIMITER_REGEX = Regex("""\s*[-–—－]\s*""")
    private val UNKNOWN_ARTISTS = setOf("", "unknown", "unknown artist", "<unknown>", "various artists", "various")
    private val YOUTUBE_VIDEO_REGEX =
      Regex(
        """(?:youtube\.com/watch\?(?:[^#]*&)?v=|music\.youtube\.com/watch\?(?:[^#]*&)?v=|youtu\.be/|youtube\.com/shorts/)([A-Za-z0-9_-]{11})""",
      )

    /** How many title/artist guesses a lookup hands the providers. */
    private const val MAX_REFS = 8

    /**
     * Longest the lookup will wait to find out which recording this is.
     *
     * Short on purpose. Knowing the recording makes every match better, but
     * not knowing it only leaves the lookup where it was before, and an empty
     * panel because one host is slow is the worse failure.
     */
    private const val IDENTIFY_TIMEOUT_MS = 2_500L

    /** How many recordings to keep in hand. */
    private const val REMEMBERED_RECORDINGS = 100

    /** The video behind a playing path, when the path is a YouTube URL at all. */
    fun videoIdFrom(path: String?): String? =
      path
        ?.takeIf { it.isNotBlank() }
        ?.let { YOUTUBE_VIDEO_REGEX.find(it) }
        ?.groupValues
        ?.get(1)
  }

  private val registry = LyricsProviderRegistry(lrcLibApiService)
  private val playbackLyricsLock = Any()
  private var playbackLyricsOwner: Any? = null
  private val playbackLyricsState = MutableStateFlow<PlaybackLyricsSnapshot?>(null)
  internal val playbackLyrics = playbackLyricsState.asStateFlow()

  internal fun publishPlaybackLyrics(
    owner: Any,
    snapshot: PlaybackLyricsSnapshot,
  ) {
    synchronized(playbackLyricsLock) {
      playbackLyricsOwner = owner
      playbackLyricsState.value = snapshot
    }
  }

  internal fun releasePlaybackLyrics(owner: Any) {
    synchronized(playbackLyricsLock) {
      if (playbackLyricsOwner === owner) {
        playbackLyricsOwner = null
        playbackLyricsState.value = playbackLyricsState.value?.copy(publisherActive = false)
      }
    }
  }

  /**
   * The online provider to try first for this listening session. Null is the
   * automatic provider race, which is the fresh-session default: it takes the
   * best-timed answer that fits the playing track, with LRCLIB as the last
   * resort when nothing else has words. The choice remains session-scoped
   * rather than becoming a persisted setting.
   */
  @Volatile
  var preferredProvider: LyricsProvider? = null
    private set

  private data class CacheKey(
    val mediaPath: String,
    val allowOnline: Boolean,
    val autoFetchOnline: Boolean,
  )

  private fun cacheKey(
    mediaPath: String,
    allowOnline: Boolean,
  ): CacheKey = CacheKey(mediaPath, allowOnline, audioPreferences.lyricsAutoFetchOnline.get())

  private val cache = LruCache<CacheKey, LyricsResult>(64)

  // Permanent storage (filesDir), not cacheDir: a synced copy saved
  // online must still be there offline after Android purges caches.
  // The old cache-dir location is read as a legacy fallback.
  private val providerCache =
    LyricsProviderCache(
      directory = File(context.filesDir, "lyrics/providers-v4"),
      legacyDirectory = File(context.cacheDir, "lyrics/providers-v4"),
    )
  private val editedLyricsStore = EditedLyricsStore(File(context.filesDir, "lyrics/edited-v1"))

  // Estimated timings for untimed embedded lyrics, saved per song so
  // offline highlight does not re-decode the audio on every cold load.
  // Separate from editedLyricsStore: an estimate never outranks the
  // file's tags and never blocks the online search (see its doc).
  private val estimatedLyricsStore =
    EstimatedLyricsStore(File(context.filesDir, "lyrics/estimated-v1"))
  private val syncOffsetStore = LyricsSyncOffsetStore(context)

  /**
   * The user's saved timing offset for this track from this source, clamped to
   * ±10s; 0 when none was saved. Positive lights lines up earlier, negative
   * later — see [LyricsSyncOffset] for the sign convention.
   */
  fun lyricsSyncOffset(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): Int = syncOffsetStore.read(mediaPath, selectedSource, onlineProvider)

  /** Saves the offset for this track+source; returns the clamped value stored. */
  fun saveLyricsSyncOffset(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    offsetMs: Int,
    fromAutoSync: Boolean = false,
  ): Int =
    syncOffsetStore.write(mediaPath, selectedSource, onlineProvider, offsetMs, fromAutoSync)

  /**
   * Auto Sync provenance for this track+source when the saved offset is
   * Auto Sync's own work (Undo target + measured delay); null when the
   * offset is manual or absent. A provenance whose applied offset no
   * longer matches the saved offset is stale and reported as null.
   */
  fun lyricsAutoOffsetProvenance(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): LyricsAutoOffsetProvenance? {
    val provenance = syncOffsetStore.readProvenance(mediaPath, selectedSource, onlineProvider)
      ?: return null
    val current = syncOffsetStore.read(mediaPath, selectedSource, onlineProvider)
    return provenance.takeIf { it.appliedOffsetMs == current }
  }

  /** Records that Auto Sync applied this offset, with the previous one kept for Undo. */
  fun recordLyricsAutoOffset(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    provenance: LyricsAutoOffsetProvenance,
  ) = syncOffsetStore.writeProvenance(mediaPath, selectedSource, onlineProvider, provenance)

  /** The settled per-song source choice (user-picked or measurement-proved), if any. */
  fun rememberedLyricsSource(mediaPath: String): LyricsRememberedSource? =
    syncOffsetStore.readRememberedSource(mediaPath)

  /**
   * Remembers the settled source for this song so later plays open on it
   * directly — with its own saved offset slot — instead of re-deciding
   * and possibly flipping to a different source than the offset was
   * tuned for.
   */
  fun rememberLyricsSource(
    mediaPath: String,
    source: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    chosenByUser: Boolean,
  ) = syncOffsetStore.writeRememberedSource(
    mediaPath,
    LyricsRememberedSource(source, onlineProvider, chosenByUser),
  )

  /** Fingerprint automatic Auto Sync last verified for this track+source, if any. */
  fun lyricsAutoSyncVerifiedFingerprint(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
  ): String? = syncOffsetStore.readVerifiedFingerprint(mediaPath, selectedSource, onlineProvider)

  /** Marks this exact lyrics copy verified: later plays skip the measurement decode. */
  fun markLyricsAutoSyncVerified(
    mediaPath: String,
    selectedSource: LyricsSourceType,
    onlineProvider: LyricsProvider?,
    fingerprint: String,
  ) = syncOffsetStore.writeVerifiedFingerprint(mediaPath, selectedSource, onlineProvider, fingerprint)

  /**
   * The recording behind a track, once something has worked it out.
   *
   * In memory only: this is a shortcut, not a store, and losing it costs one
   * fuzzy match — which is what every lookup did before any of this.
   */
  private val isrcs = LruCache<String, String>(REMEMBERED_RECORDINGS)

  private fun cleanTitle(title: String): String =
    title
      .replace(MEDIA_EXT_REGEX, "")
      .replace(YOUTUBE_ID_REGEX, "")
      .replace(TRACK_NO_REGEX, "")
      .trim()

  private fun superCleanTitle(title: String): String {
    val step1 = cleanTitle(title)
    val firstSeg =
      step1
        .split(SEGMENT_DELIMITER_REGEX)
        .firstOrNull()
        ?.trim()
        .orEmpty()
        .ifBlank { step1 }
    val step2 =
      BRACKETED_REGEX
        .replace(firstSeg) { match ->
          if (RECORDING_VERSION_REGEX.containsMatchIn(match.value)) match.value else ""
        }.trim()
    val step3 = step2.split(" feat.", " ft.", " featuring", " Feat.", " Ft.", " feat ", " ft ").first().trim()
    val step4 =
      YOUTUBE_NOISE_REGEX
        .replace(step3) { match ->
          if (RECORDING_VERSION_REGEX.matches(match.value)) match.value else ""
        }.trim()
    return step4.ifBlank { step3.ifBlank { step1 } }
  }

  private fun cleanArtist(artist: String?): String {
    val raw = artist?.trim().orEmpty()
    if (raw.lowercase() in UNKNOWN_ARTISTS) return ""
    return raw.split(" feat.", " ft.", " featuring", " Feat.", " Ft.", " feat ", " ft ").first().trim()
  }

  private fun isLikelyChannelOrLabel(artist: String?): Boolean {
    val lower = artist?.trim().orEmpty().lowercase()
    if (lower.isBlank() || lower in UNKNOWN_ARTISTS) return true
    return lower.endsWith(" music") ||
      lower.endsWith(" records") ||
      lower.endsWith(" official") ||
      lower.endsWith(" entertainment") ||
      lower.endsWith(" channel") ||
      lower.endsWith(" series") ||
      lower.endsWith(" films") ||
      lower.endsWith(" company") ||
      lower.endsWith(" vevo") ||
      lower.contains("t-series") ||
      lower.contains("tseries") ||
      lower.contains("saregama") ||
      lower.contains("zee music") ||
      lower.contains("sony music") ||
      lower.contains("tips official") ||
      lower.contains("yrf") ||
      lower.contains("speed records") ||
      lower.contains("geet mp3") ||
      lower.contains("desire music") ||
      lower.contains("lofi girl") ||
      lower.contains("aditya music") ||
      lower.contains("lahari music")
  }

  /**
   * The guesses about what this file actually is, in the order they are worth
   * trying: the metadata as given, then the halves of an "Artist - Title" line
   * read both ways round, then any other segment of a multi-part title as an
   * artist, then the title on its own.
   */
  private fun buildRefs(
    rawTitle: String?,
    rawArtist: String?,
  ): List<TrackRef> {
    if (rawTitle.isNullOrBlank()) return emptyList()

    val baseTitle = cleanTitle(rawTitle)
    val segments = baseTitle.split(SEGMENT_DELIMITER_REGEX).map { it.trim() }.filter { it.isNotBlank() }
    val firstSeg = segments.firstOrNull() ?: baseTitle
    val primaryTitle = superCleanTitle(firstSeg)

    val cleanRawArtist = cleanArtist(rawArtist)
    val metadataArtist = if (isLikelyChannelOrLabel(cleanRawArtist)) "" else cleanRawArtist

    val refs = LinkedHashMap<String, TrackRef>()

    fun add(
      title: String,
      artist: String,
    ) {
      val cleanT = title.trim()
      if (cleanT.isBlank()) return
      val ref = TrackRef(cleanT, artist.trim())
      refs.putIfAbsent(ref.key(), ref)
    }

    if (metadataArtist.isNotBlank()) add(primaryTitle, metadataArtist)

    if (firstSeg.contains(HYPHEN_DELIMITER_REGEX)) {
      val parts = firstSeg.split(HYPHEN_DELIMITER_REGEX, limit = 2)
      if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
        val p0 = superCleanTitle(parts[0])
        val p1 = superCleanTitle(parts[1])
        // "A.R. Rahman - Raanjhanaa" and "Vaaroon - Mirzapur" are both common,
        // and nothing here knows which half is the artist.
        add(p1, p0)
        add(p0, p1)
      }
    }

    for (otherSeg in segments.drop(1)) {
      val cleanSeg = YOUTUBE_NOISE_REGEX.replace(BRACKETED_REGEX.replace(otherSeg, "").trim(), "").trim()
      if (cleanSeg.isBlank() || isLikelyChannelOrLabel(cleanSeg)) continue
      val firstArtist = cleanArtist(cleanSeg)
      if (firstArtist.isNotBlank()) add(primaryTitle, firstArtist)
      add(primaryTitle, cleanSeg)
    }

    add(primaryTitle, "")
    val rawFirstClean = cleanTitle(firstSeg)
    if (rawFirstClean != primaryTitle) add(rawFirstClean, "")

    return refs.values.toList().take(MAX_REFS)
  }

  suspend fun loadLyricsForTrack(
    mediaPath: String,
    title: String?,
    artist: String?,
    durationSeconds: Int = 0,
    forceRefresh: Boolean = false,
    allowOnline: Boolean = true,
    forceOnline: Boolean = false,
    album: String? = null,
    isrc: String? = null,
  ): LyricsResult =
    withContext(Dispatchers.IO) {
      val cacheKey = cacheKey(mediaPath, allowOnline)
      val remembered = syncOffsetStore.readRememberedSource(mediaPath)
      // A settled online source remembers its provider too: reopening on
      // a different provider would read a different offset slot and the
      // song would look unsynced even though its correction is saved.
      val requestedProvider =
        preferredProvider
          ?: remembered?.takeIf { it.source == LyricsSourceType.ONLINE }?.onlineProvider
      val durationMs = (durationSeconds.toLong() * 1000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
      val lookupKey =
        "${title.orEmpty().trim().lowercase()}|${artist.orEmpty().trim().lowercase()}|$durationSeconds"
      if (!forceRefresh && !forceOnline) {
        cache.get(cacheKey)?.let { existing ->
          // An online answer cached while the duration was still unknown that
          // fails the length bounds now that it is known must not be served
          // from memory either; fall through and look again.
          val existingOnlineFits = existing.onlineLyrics?.fitsLength(durationMs) ?: true
          // A cached result is only settled when a real synced source is
          // already standing, or the online lookup already ran with this
          // exact title/artist/duration. The old check also returned the
          // cache whenever no provider was preferred (null == null) or
          // auto-fetch was off, so a first load that ran before the
          // metadata landed — plain/estimated embedded, no online yet —
          // blocked every later load from ever finding the synced copy.
          val existingSynced =
            (existing.onlineLyrics?.timing() ?: LyricsTiming.PLAIN) >= LyricsTiming.LINE ||
              (existing.embeddedLyrics?.timing() ?: LyricsTiming.PLAIN) >= LyricsTiming.LINE
          val settled =
            !allowOnline || existingSynced || existing.onlineLookupKey == lookupKey
          if (existingOnlineFits &&
            settled &&
            (
              !allowOnline ||
                existingSynced ||
                !audioPreferences.lyricsAutoFetchOnline.get() ||
                existing.preferredOnlineProvider == requestedProvider
            )
          ) {
            return@withContext existing
          }
          if (existingOnlineFits && settled) {
            switchProvider(mediaPath, requestedProvider, allowOnline)?.let { return@withContext it }
          }
        }
      }

      Log.d(TAG, "Loading lyrics for: $title by $artist ($mediaPath)")

      // A per-song saved copy (edited, imported or auto-synced) always
      // wins over the file's own tags: it is what the user chose for
      // this song, and it keeps working offline.
      val savedCopy = editedLyricsStore.readWithOrigin(mediaPath)
      val edited = savedCopy?.first
      val savedOrigin = savedCopy?.second
      val embeddedRaw = edited ?: EmbeddedLyricsExtractor.extractEmbeddedLyrics(context, mediaPath)

      // Never delay usable embedded/local lyrics for an automatic provider search.
      // Plain unsynced embedded text is not usable for highlight/scroll, so it does
      // not block the automatic search; user-edited lyrics always win untouched.
      val embeddedIsSynced = (embeddedRaw?.timing() ?: LyricsTiming.PLAIN) >= LyricsTiming.LINE
      val online =
        if (allowOnline &&
          (
            forceOnline ||
              (audioPreferences.lyricsAutoFetchOnline.get() && edited == null && !embeddedIsSynced)
          )
        ) {
          fetchOnlineLyrics(
            rawTitle = title,
            rawArtist = artist,
            durationSeconds = durationSeconds,
            provider = requestedProvider,
            album = album,
            isrc = isrc,
            mediaPath = mediaPath,
            forceRefresh = forceRefresh,
          )
        } else if (allowOnline) {
          // No network on this path (auto-fetch off, a saved copy stands,
          // or the embedded copy is already synced and must not be
          // delayed) — but a synced copy saved from an earlier online
          // fetch is already on the device. It must keep highlighting
          // offline instead of falling back to plain/estimated embedded
          // text, and it stands as the candidate automatic Auto Sync
          // verifies against when the embedded timing cannot lock.
          // Disk only, never a request.
          cachedOnlineResult(providerCache.read(mediaPath), requestedProvider, durationMs)
            ?: OnlineLyricsResult()
        } else {
          OnlineLyricsResult()
        }

      val embedded =
        if (edited == null &&
          embeddedRaw != null &&
          embeddedRaw.isValid() &&
          embeddedRaw.timing() == LyricsTiming.PLAIN &&
          (online.lyrics?.timing() ?: LyricsTiming.PLAIN) < LyricsTiming.LINE
        ) {
          alignPlainEmbeddedLyrics(mediaPath, embeddedRaw, durationMs) ?: embeddedRaw
        } else {
          embeddedRaw
        }

      val sources = mutableListOf<LyricsSourceType>()
      if (embedded != null && embedded.isValid()) {
        sources.add(
          when (embedded.sourceType) {
            LyricsSourceType.LOCAL -> LyricsSourceType.LOCAL
            LyricsSourceType.IMPORTED -> LyricsSourceType.IMPORTED
            else -> LyricsSourceType.EMBEDDED
          },
        )
      }
      if (online.lyrics != null && online.lyrics.isValid()) {
        sources.add(LyricsSourceType.ONLINE)
      }

      // One priority rule for every load (see LyricsSourcePriority):
      // real synced timing always beats estimated/untimed — the old
      // strict-greater grade check let a line-timed embedded copy tie
      // and silently displace the online synced source the song was
      // already in sync with, offset slot and all — the remembered
      // per-song source settles synced-vs-synced, and a synced saved
      // copy is never displaced by grade alone.
      val defaultSelected =
        LyricsSourcePriority.choose(
          embedded = embedded,
          online = online.lyrics,
          remembered = remembered?.source,
          forceOnline = forceOnline,
          embeddedIsSavedCopy = edited != null,
        )

      val active =
        when (defaultSelected) {
          LyricsSourceType.EMBEDDED, LyricsSourceType.LOCAL, LyricsSourceType.IMPORTED ->
            embedded ?: online.lyrics
          LyricsSourceType.ONLINE -> online.lyrics ?: embedded
        }

      val autoResult = online.lyrics.takeIf { online.raced }
      val previous = if (forceRefresh) null else cache.get(cacheKey)
      val result =
        LyricsResult(
          embeddedLyrics = embedded,
          onlineLyrics = online.lyrics,
          activeLyrics = active,
          selectedSource = defaultSelected,
          availableSources = sources.distinct(),
          onlineProvider = online.provider,
          preferredOnlineProvider =
            if (requestedProvider != null && online.provider == requestedProvider) {
              online.provider
            } else {
              null
            },
          autoOnlineLyrics = autoResult,
          autoOnlineProvider = if (autoResult != null) online.provider else null,
          onlineByProvider =
            previous?.onlineByProvider.orEmpty().filterValues { it.fitsLength(durationMs) } + online.byProvider,
          missingProviders = previous?.missingProviders.orEmpty(),
          failedProviders = previous?.failedProviders.orEmpty(),
          hasSavedEdits = savedOrigin == SavedLyricsOrigin.EDITED,
          hasImportedLyrics = savedOrigin == SavedLyricsOrigin.IMPORTED,
          hasAutoSyncedLyrics = savedOrigin == SavedLyricsOrigin.AUTO_SYNCED,
          onlineLookupKey = lookupKey,
          rememberedSourceChosenByUser =
            remembered?.chosenByUser == true && remembered.source == defaultSelected,
        ).withOutcomes(online)

      currentCoroutineContext().ensureActive()
      cache.put(cacheKey, result)
      result
    }

  /**
   * Asks for online lyrics.
   *
   * With [provider] set, that one provider is asked — and if it has nothing,
   * the automatic race runs anyway rather than leaving the panel empty. Without
   * it every provider is raced and the first answer in priority order is taken.
   */
  suspend fun fetchOnlineLyrics(
    rawTitle: String?,
    rawArtist: String?,
    durationSeconds: Int = 0,
    provider: LyricsProvider? = null,
    album: String? = null,
    isrc: String? = null,
    mediaPath: String? = null,
    forceRefresh: Boolean = false,
  ): OnlineLyricsResult =
    withContext(Dispatchers.IO) {
      if (forceRefresh && !mediaPath.isNullOrBlank()) providerCache.remove(mediaPath)
      val durationMs = (durationSeconds.toLong() * 1000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
      val saved =
        if (!forceRefresh && !mediaPath.isNullOrBlank()) {
          // An answer saved before the length sanity bounds existed (or against a
          // then-unknown duration) that fails them now is a wrong answer: drop it
          // from the cache so this lookup asks the provider again instead of
          // serving — or being blocked by — the bad copy forever.
          providerCache.read(mediaPath).filter { (source, lyrics) ->
            val fits = lyrics.fitsLength(durationMs)
            if (!fits) {
              Log.d(TAG, "Dropping cached ${source.label} lyrics that do not fit this track's length")
              providerCache.remove(mediaPath, source)
            }
            fits
          }
        } else {
          emptyMap()
        }
      // Only a saved *synced* answer may short-circuit the lookup. A
      // saved plain/untimed answer used to return here and block the
      // race forever — and with the provider cache now in permanent
      // storage, "forever" stopped healing itself when Android purged
      // the cache directory. Plain saved answers stay as the fallback
      // below when the race finds nothing better.
      cachedOnlineResult(saved, provider, durationMs, requireSynced = true)
        ?.let { return@withContext it }
      if (rawTitle.isNullOrBlank()) {
        return@withContext cachedOnlineResult(saved, provider, durationMs) ?: OnlineLyricsResult()
      }
      // Inside the race, only synced saved answers count as cache hits;
      // a plain saved copy must not stop its provider being asked again.
      val raceSaved = saved.filterValues { it.timing() >= LyricsTiming.LINE }

      val query =
        LyricsFetchQuery(
          refs = buildRefs(rawTitle, rawArtist),
          durationMs = durationMs,
          album = album,
          videoId = videoIdFrom(mediaPath),
          isrc = isrc,
        )
      if (query.refs.isEmpty()) return@withContext OnlineLyricsResult()

      val resolved = withRecording(query)

      if (provider != null) {
        val outcome = fetchProvider(provider, resolved, mediaPath)
        if (outcome is ProviderOutcome.Found) {
          val answers = mediaPath?.let(providerCache::read).orEmpty() + (provider to outcome.lyrics)
          return@withContext OnlineLyricsResult(provider, outcome.lyrics, false, answers)
        }
        Log.d(TAG, "${provider.label} had nothing; falling back to the automatic lookup")
        val raced = raceWithLrcLibFallback(resolved, mediaPath, raceSaved, setOf(provider))
        val raceKnows = provider in raced.byProvider || provider in raced.missing || provider in raced.failed
        val merged =
          raced.copy(
            byProvider = mediaPath?.let(providerCache::read).orEmpty() + raced.byProvider,
            missing = if (!raceKnows && outcome == ProviderOutcome.Missing) raced.missing + provider else raced.missing,
            failed = if (!raceKnows && outcome == ProviderOutcome.Failed) raced.failed + provider else raced.failed,
          )
        return@withContext if (merged.lyrics != null) {
          merged
        } else {
          // Nothing synced anywhere: the saved plain words still beat
          // an empty panel, they just never block the search for sync.
          cachedOnlineResult(saved, null, durationMs)
            ?.copy(
              byProvider = merged.byProvider,
              missing = merged.missing,
              failed = merged.failed,
            ) ?: merged
        }
      }

      val result = raceWithLrcLibFallback(resolved, mediaPath, raceSaved)
      val merged =
        result.copy(byProvider = mediaPath?.let(providerCache::read).orEmpty() + result.byProvider)
      if (merged.lyrics != null) {
        merged
      } else {
        cachedOnlineResult(saved, null, durationMs)
          ?.copy(
            byProvider = merged.byProvider,
            missing = merged.missing,
            failed = merged.failed,
          ) ?: merged
      }
    }

  private fun cachedOnlineResult(
    answers: Map<LyricsProvider, Lyrics>,
    provider: LyricsProvider?,
    durationMs: Int,
    requireSynced: Boolean = false,
  ): OnlineLyricsResult? {
    // Answers that fail the length sanity bounds are not offered to the picker either.
    val fitting = answers.filterValues { it.fitsLength(durationMs) }
    if (provider != null) {
      val lyrics = fitting[provider] ?: return null
      if (requireSynced && lyrics.timing() < LyricsTiming.LINE) return null
      return OnlineLyricsResult(provider, lyrics, false, fitting)
    }
    val candidates = LyricsProvider.available.mapNotNull { source -> fitting[source]?.let { source to it } }
    // Best timing grade wins; inside one grade the last line closest to the
    // track length wins, with provider priority breaking near-ties.
    val winner = LyricsLengthFit.selectBest(candidates, durationMs) ?: return null
    if (requireSynced && winner.second.timing() < LyricsTiming.LINE) return null
    return OnlineLyricsResult(winner.first, winner.second, true, fitting)
  }

  private suspend fun fetchProvider(
    provider: LyricsProvider,
    query: LyricsFetchQuery,
    mediaPath: String?,
  ): ProviderOutcome =
    when (val outcome = registry.fetch(provider, query)) {
      is ProviderOutcome.Found ->
        // Only a fitting answer is cached; a wrong-length one is reported as a
        // miss so it is neither shown nor served from cache on the next play.
        if (outcome.lyrics.isValid() && outcome.lyrics.fitsLength(query.durationMs)) {
          val shaped = outcome.lyrics.withBackgroundVocals()
          currentCoroutineContext().ensureActive()
          if (!mediaPath.isNullOrBlank()) providerCache.write(mediaPath, provider, shaped)
          ProviderOutcome.Found(shaped)
        } else {
          ProviderOutcome.Missing
        }
      else -> outcome
    }

  /**
   * Names the recording before anybody is asked for words.
   *
   * A title is ambiguous where it matters: a single and its album cut share a
   * name, an artist and very nearly a length, and routinely differ in the
   * words. An ISRC settles it, and BiniLyrics is the one source here that
   * hands them out, so one short search up front gives every ISRC-capable
   * provider a name instead of a description. Capped and remembered, so a
   * slow host costs the match rather than the panel, and a track asked about
   * twice pays for it once.
   */
  private suspend fun withRecording(query: LyricsFetchQuery): LyricsFetchQuery {
    if (!query.isrc.isNullOrBlank()) return query
    if (LyricsProvider.BINI_LYRICS !in LyricsProvider.available) return query
    val key = recordingKey(query) ?: return query
    isrcs.get(key)?.let { return query.copy(isrc = it) }
    val found =
      withTimeoutOrNull(IDENTIFY_TIMEOUT_MS) {
        runCatching { BiniLyricsProvider.identifyIsrc(query) }
          .getOrElse { error -> if (error is CancellationException) throw error else null }
      } ?: return query
    isrcs.put(key, found)
    return query.copy(isrc = found)
  }

  private fun recordingKey(query: LyricsFetchQuery): String? {
    query.videoId?.takeIf { it.isNotBlank() }?.let { return it }
    val ref = query.primary
    if (ref.title.isBlank()) return null
    return "${ref.title}|${ref.artist}|${query.durationMs / 1000}"
  }

  /**
   * The automatic race, with LRCLIB as the safety net.
   *
   * When every provider missed or failed and the artist is unknown, LRCLIB
   * gets one more go with the title alone, closest length wins. That is
   * wrong more often than the exact lookups, so its answer is never written to
   * the per-provider cache and only ever shown when nothing better exists.
   */
  private suspend fun raceWithLrcLibFallback(
    query: LyricsFetchQuery,
    mediaPath: String?,
    cached: Map<LyricsProvider, Lyrics>,
    excluded: Set<LyricsProvider> = emptySet(),
  ): OnlineLyricsResult {
    val raced = raceProviders(query, mediaPath, cached, excluded)
    if (raced.lyrics != null || query.primary.artist.isNotBlank() || LyricsProvider.LRCLIB in excluded) return raced

    val loose =
      query.copy(
        refs = query.candidates().map { TrackRef(it.title, "") }.distinctBy { it.key() },
        isrc = null,
      )
    if (loose.refs.isEmpty()) return raced
    val outcome = registry.fetch(LyricsProvider.LRCLIB, loose)
    val lyrics =
      (outcome as? ProviderOutcome.Found)?.lyrics?.takeIf { it.isValid() && it.fitsLength(query.durationMs) }
        ?: return raced
    Log.d(TAG, "Nothing answered the race; using the loose LRCLIB title match")
    return OnlineLyricsResult(
      provider = LyricsProvider.LRCLIB,
      lyrics = lyrics,
      raced = true,
      byProvider = raced.byProvider + (LyricsProvider.LRCLIB to lyrics),
      missing = raced.missing - LyricsProvider.LRCLIB,
      failed = raced.failed - LyricsProvider.LRCLIB,
    )
  }

  /**
   * Whether timed lyrics could belong to a file this long — see
   * [LyricsLengthFit.fitsLength] for the bounds (overrun past the end, a last
   * line ending far too early, wrong-unit timestamps).
   */
  private fun Lyrics.fitsLength(durationMs: Int): Boolean = LyricsLengthFit.fitsLength(this, durationMs)

  /**
   * Every provider is asked together; the best timing grade wins, then the
   * last line closest to the track length, then provider priority.
   *
   * Answers are read in priority order, so the first full word-timed one that
   * also ends near the track length ends the race: nothing after it can beat
   * it by enough to matter. A word-timed answer from a visibly different edit
   * (ending far from the track length) keeps the race open, and a weaker
   * answer is held while the rest still have time to do better.
   */
  private suspend fun raceProviders(
    query: LyricsFetchQuery,
    mediaPath: String?,
    cached: Map<LyricsProvider, Lyrics>,
    excluded: Set<LyricsProvider> = emptySet(),
  ): OnlineLyricsResult =
    coroutineScope {
      val jobs =
        LyricsProvider.available.filterNot { it in excluded }.map { provider ->
          val start = if (provider in LyricsProvider.LAZY_PROVIDERS) CoroutineStart.LAZY else CoroutineStart.DEFAULT
          provider to
            async(Dispatchers.IO, start = start) {
              cached[provider]?.let(ProviderOutcome::Found) ?: fetchProvider(provider, query, mediaPath)
            }
        }

      try {
        var winner: Pair<LyricsProvider, Lyrics>? = null
        var winnerTiming = LyricsTiming.PLAIN
        val seen = mutableMapOf<LyricsProvider, Lyrics>()
        val missing = mutableSetOf<LyricsProvider>()
        val failed = mutableSetOf<LyricsProvider>()

        for ((provider, job) in jobs) {
          if (winner != null && winnerTiming > LyricsTiming.PLAIN && provider in LyricsProvider.LAZY_PROVIDERS) continue
          val outcome =
            runCatching { job.await() }
              .getOrElse { error -> if (error is CancellationException) throw error else ProviderOutcome.Failed }
          val found =
            when (outcome) {
              is ProviderOutcome.Found -> outcome.lyrics
              ProviderOutcome.Missing -> {
                missing += provider
                continue
              }
              ProviderOutcome.Failed -> {
                failed += provider
                continue
              }
            }
          if (!found.isValid()) {
            missing += provider
            continue
          }
          if (!found.fitsLength(query.durationMs)) {
            missing += provider
            continue
          }
          seen[provider] = found
          val timing = found.timing()
          Log.d(TAG, "${provider.label}: $timing")
          val currentWinner = winner
          val raceWinner =
            if (currentWinner == null ||
              LyricsLengthFit.isBetterCandidate(found, timing, currentWinner.second, winnerTiming, query.durationMs)
            ) {
              winnerTiming = timing
              provider to found
            } else {
              currentWinner
            }
          winner = raceWinner
          if (winnerTiming == LyricsTiming.WORD &&
            LyricsLengthFit.isCloseEnoughToStopRace(raceWinner.second, query.durationMs)
          ) {
            break
          }
        }

        if (winner != null) {
          seen[winner.first] = winner.second
          OnlineLyricsResult(
            provider = winner.first,
            lyrics = winner.second,
            raced = true,
            byProvider = seen.toMap(),
            missing = missing.toSet(),
            failed = failed.toSet(),
          )
        } else {
          OnlineLyricsResult(byProvider = seen.toMap(), missing = missing.toSet(), failed = failed.toSet())
        }
      } finally {
        jobs.forEach { it.second.cancel() }
      }
    }

  fun switchSource(
    mediaPath: String,
    sourceType: LyricsSourceType,
    allowOnline: Boolean = true,
  ): LyricsResult? {
    if (!allowOnline && sourceType == LyricsSourceType.ONLINE) return null
    val cacheKey = cacheKey(mediaPath, allowOnline)
    val existing = cache.get(cacheKey) ?: return null
    val newActive =
      when (sourceType) {
        LyricsSourceType.EMBEDDED, LyricsSourceType.LOCAL, LyricsSourceType.IMPORTED ->
          existing.embeddedLyrics ?: existing.onlineLyrics
        LyricsSourceType.ONLINE -> existing.onlineLyrics ?: existing.embeddedLyrics
      }
    // The embedded slot may hold a saved copy (local/imported): keep
    // its real source selected so the badge and the per-source sync
    // offset stay attached to the lyrics actually shown, whichever of
    // EMBEDDED/LOCAL/IMPORTED the caller asked for.
    val selected =
      if (sourceType == LyricsSourceType.ONLINE) {
        LyricsSourceType.ONLINE
      } else {
        when (existing.embeddedLyrics?.sourceType) {
          LyricsSourceType.LOCAL -> LyricsSourceType.LOCAL
          LyricsSourceType.IMPORTED -> LyricsSourceType.IMPORTED
          else -> LyricsSourceType.EMBEDDED
        }
      }
    val updated =
      existing.copy(
        selectedSource = selected,
        activeLyrics = newActive,
      )
    cache.put(cacheKey, updated)
    return updated
  }

  /**
   * Moves the online half of the result onto [provider], when this track has
   * already been fetched from it. Null for "not fetched yet", which is the
   * caller's signal to go and get it.
   */
  fun switchProvider(
    mediaPath: String,
    provider: LyricsProvider?,
    allowOnline: Boolean = true,
  ): LyricsResult? {
    if (!allowOnline) return null
    preferredProvider = provider
    val cacheKey = cacheKey(mediaPath, allowOnline)
    val existing = cache.get(cacheKey) ?: return null

    val picked =
      if (provider == null) {
        existing.autoOnlineLyrics?.let { it to existing.autoOnlineProvider }
      } else {
        existing.onlineByProvider[provider]?.let { it to provider }
      }

    val (lyrics, from) = picked ?: return null
    val updated =
      existing.copy(
        selectedSource = LyricsSourceType.ONLINE,
        onlineLyrics = lyrics,
        onlineProvider = from,
        preferredOnlineProvider = provider,
        activeLyrics = lyrics,
        availableSources = (existing.availableSources + LyricsSourceType.ONLINE).distinct(),
      )
    cache.put(cacheKey, updated)
    return updated
  }

  /**
   * Folds a fresh lookup into the cached result: every provider it heard from
   * joins the map, and its winner becomes the online lyrics if there is one.
   */
  fun mergeOnline(
    mediaPath: String,
    result: OnlineLyricsResult,
    allowOnline: Boolean = true,
  ): LyricsResult? {
    val cacheKey = cacheKey(mediaPath, allowOnline)
    val existing = cache.get(cacheKey) ?: return null
    val byProvider =
      if (result.byProvider.isEmpty()) {
        existing.onlineByProvider
      } else {
        existing.onlineByProvider +
          result.byProvider
      }
    val lyrics = result.lyrics?.takeIf { it.isValid() }
    val updated =
      existing
        .copy(
          onlineByProvider = byProvider,
          onlineLyrics = lyrics ?: existing.onlineLyrics,
          onlineProvider = result.provider ?: existing.onlineProvider,
          preferredOnlineProvider =
            if (result.raced) {
              null
            } else {
              result.provider ?: existing.preferredOnlineProvider
            },
          autoOnlineLyrics = if (result.raced) lyrics else existing.autoOnlineLyrics,
          autoOnlineProvider = if (result.raced) result.provider else existing.autoOnlineProvider,
          selectedSource = if (lyrics != null) LyricsSourceType.ONLINE else existing.selectedSource,
          activeLyrics = if (lyrics != null) lyrics else existing.activeLyrics,
          availableSources =
            if (lyrics != null) {
              (existing.availableSources + LyricsSourceType.ONLINE).distinct()
            } else {
              existing.availableSources
            },
        ).withOutcomes(result)
    cache.put(cacheKey, updated)
    return updated
  }

  fun hasEditedLyrics(mediaPath: String): Boolean = editedLyricsStore.contains(mediaPath)

  suspend fun saveEditedLyrics(
    mediaPath: String,
    lyrics: Lyrics,
  ) = saveSavedLyrics(mediaPath, lyrics, SavedLyricsOrigin.EDITED, LyricsSourceType.LOCAL)

  /**
   * Persists user-imported timestamped lyrics as this song's saved
   * copy (per-song, on-device, wins over embedded tags on every later
   * play, works offline) and makes them the active lyrics at once.
   * Callers validate first ([LyricsImporter]); an invalid import must
   * never reach here, so the previous lyrics stay untouched.
   */
  suspend fun saveImportedLyrics(
    mediaPath: String,
    lyrics: Lyrics,
  ) = saveSavedLyrics(mediaPath, lyrics, SavedLyricsOrigin.IMPORTED, LyricsSourceType.IMPORTED)

  /**
   * Persists synced lyrics fetched online ("Sync automatically") as
   * this song's saved copy, so the sync highlight keeps working
   * offline instead of depending on the next online fetch.
   */
  suspend fun saveAutoSyncedLyrics(
    mediaPath: String,
    lyrics: Lyrics,
  ) = saveSavedLyrics(mediaPath, lyrics, SavedLyricsOrigin.AUTO_SYNCED, LyricsSourceType.LOCAL)

  private suspend fun saveSavedLyrics(
    mediaPath: String,
    lyrics: Lyrics,
    origin: SavedLyricsOrigin,
    sourceType: LyricsSourceType,
  ) = withContext(Dispatchers.IO) {
    // Estimated timing is never laundered into real synced timing by
    // saving: the flag rides along, so priority keeps grading it plain.
    val saved = lyrics.copy(areFromRemote = false, sourceType = sourceType)
    editedLyricsStore.write(mediaPath, saved, origin)
    // The saved copy is this song's settled source; remember it so the
    // next play opens on it (and its offset slot) without re-deciding.
    syncOffsetStore.writeRememberedSource(
      mediaPath,
      LyricsRememberedSource(
        source = sourceType,
        onlineProvider = null,
        chosenByUser = origin != SavedLyricsOrigin.AUTO_SYNCED,
      ),
    )
    cache.snapshot().forEach { (key, existing) ->
      if (key.mediaPath == mediaPath) {
        cache.put(
          key,
          existing.copy(
            embeddedLyrics = saved,
            activeLyrics = saved,
            selectedSource = sourceType,
            availableSources =
              (
                existing.availableSources.filter { it == LyricsSourceType.ONLINE } +
                  sourceType
              ).distinct(),
            hasSavedEdits = origin == SavedLyricsOrigin.EDITED,
            hasImportedLyrics = origin == SavedLyricsOrigin.IMPORTED,
            hasAutoSyncedLyrics = origin == SavedLyricsOrigin.AUTO_SYNCED,
          ),
        )
      }
    }
  }

  suspend fun removeEditedLyrics(mediaPath: String) =
    withContext(Dispatchers.IO) {
      editedLyricsStore.remove(mediaPath)
      cache
        .snapshot()
        .keys
        .filter { it.mediaPath == mediaPath }
        .forEach { cache.remove(it) }
    }

  fun invalidate(
    mediaPath: String,
    allowOnline: Boolean = true,
  ) {
    cache.remove(cacheKey(mediaPath, allowOnline))
  }

  /**
   * Plain embedded lyrics get estimated line timings from the on-device
   * aligner (text weight + vocal onset envelope, no model) so they
   * highlight and scroll like synced lyrics, offline included. The
   * estimate is saved per song ([EstimatedLyricsStore], validated by
   * text fingerprint + duration) so later plays skip the audio decode;
   * it is still graded PLAIN and badged "Estimated", so real synced
   * lyrics always outrank it and no exact-sync claim is made. The
   * user's per-song offset / Sync-from-here correction rides on top of
   * these stamps and stays saved in [LyricsSyncOffsetStore] as before.
   * Null when there is too little to align; the plain text then shows
   * exactly as before. Runs off the main thread (caller is on IO, the
   * aligner/estimator hop to Default); every failure degrades to plain
   * text, never a crash.
   */
  private suspend fun alignPlainEmbeddedLyrics(
    mediaPath: String,
    embedded: Lyrics,
    durationMs: Int,
  ): Lyrics? {
    val lines =
      embedded.plain?.takeIf { it.count { line -> line.isNotBlank() } >= 2 }
        ?: embedded.synced?.map { it.line }?.takeIf { it.count { line -> line.isNotBlank() } >= 2 }
        ?: return null
    val fingerprint = EstimatedLyricsStore.fingerprint(lines)
    estimatedLyricsStore
      .read(mediaPath, fingerprint, durationMs.toLong(), LyricsAligner.ALIGNER_VERSION)
      ?.let { saved ->
        Log.d(TAG, "Serving ${saved.size} saved estimated lines for plain embedded lyrics")
        return embedded.copy(synced = saved, estimatedTiming = true)
      }

    val envelope =
      try {
        LyricsAudioEnvelope.read(context, mediaPath)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        Log.d(TAG, "Envelope read failed, proportional timing only: ${failure.message}")
        null
      }
    val effectiveDurationMs =
      when {
        durationMs > 0 -> durationMs.toLong()
        envelope != null -> envelope.durationMs
        else -> return null
      }
    // A hand-dialled offset was tuned against these stamps; shifting
    // the stamps underneath it would double the correction.
    val hasManualOffset =
      syncOffsetStore.read(mediaPath, embedded.sourceType, null) != 0
    val aligned =
      try {
        withContext(Dispatchers.Default) {
          val estimated =
            LyricsAligner.align(
              plainLines = lines,
              durationMs = effectiveDurationMs,
              novelty = envelope?.novelty,
              noveltyFrameMs = envelope?.frameMs ?: LyricsAudioEnvelope.FRAME_MS,
            )
          // Second pass with the auto-sync estimator: when it locks
          // confidently onto a constant delay the aligner left behind
          // (e.g. the vocal span started late), shift every stamp by
          // that much. The strict gate means a weak/drifting reading
          // changes nothing.
          val estimate =
            if (envelope != null && estimated.size >= LyricsOffsetEstimator.MIN_LINES) {
              LyricsOffsetEstimator.estimate(envelope.novelty, envelope.frameMs, estimated)
            } else {
              null
            }
          if (LyricsAutoSyncGate.decide(estimate, hasManualOffset) ==
            LyricsAutoSyncDecision.APPLY && estimate != null
          ) {
            Log.d(TAG, "Estimated timing shifted ${estimate.offsetMs}ms by offset estimator")
            LyricsAligner.shiftLines(estimated, estimate.offsetMs, effectiveDurationMs)
          } else {
            estimated
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        Log.w(TAG, "Estimated alignment failed; plain text stands", failure)
        return null
      }
    if (aligned.size < 2) return null
    estimatedLyricsStore.write(
      mediaPath = mediaPath,
      fingerprint = fingerprint,
      durationMs = effectiveDurationMs,
      alignerVersion = LyricsAligner.ALIGNER_VERSION,
      envelopeUsed = envelope != null,
      lines = aligned,
    )
    Log.d(TAG, "Aligned ${aligned.size} plain embedded lines on-device (estimated timing)")
    return embedded.copy(synced = aligned, estimatedTiming = true)
  }
}
