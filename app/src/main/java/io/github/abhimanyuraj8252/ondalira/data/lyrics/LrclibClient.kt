/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.data.lyrics

import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.LYRICS_AGENT
import io.github.abhimanyuraj8252.ondalira.network.awaitResponse
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.DurationVerdict
import io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncMath
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * LRCLIB client for the sync pipeline: duration-aware fetch plus the
 * community publish flow.
 *
 * Fetch: 8 s call timeout; HTTP 429/5xx (and any network failure) fall
 * back silently to the caller's cached copy — the user just keeps the
 * lyrics they already had, no error surface. A fetched record is only
 * [FetchResult.Found.autoAcceptable] when its duration is within
 * [LyricsSyncMath.AUTO_ACCEPT_DURATION_DIFF_SECONDS] of the playing
 * track; otherwise it is a duration mismatch to badge, not to apply.
 *
 * Publish: the user's Contribute tap is their decision — there is no
 * extra permission gate. The payload is validated technically first
 * (title/artist/duration present, timestamps ordered and inside the
 * track), then the normal LRCLIB proof-of-work flow runs:
 * `POST /api/request-challenge`, solve off the main thread, then
 * `POST /api/publish` with the `X-Publish-Token` header. Nothing is
 * ever uploaded without that tap calling [publish].
 */
class LrclibClient(
  okHttpClient: OkHttpClient,
) {
  private val client =
    okHttpClient
      .newBuilder()
      .callTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .build()
  private val json =
    Json {
      ignoreUnknownKeys = true
      isLenient = true
    }

  sealed interface FetchResult {
    data class Found(
      val record: LrcLibResponse,
      val verdict: DurationVerdict,
    ) : FetchResult {
      val autoAcceptable: Boolean get() = verdict == DurationVerdict.AUTO_ACCEPT
    }

    /** No record, or the service asked us to back off: keep whatever is cached. */
    data class UseCache(
      val reason: String,
    ) : FetchResult
  }

  /**
   * Exact-then-search fetch. [cached] is returned (as [FetchResult.UseCache]
   * semantics: caller keeps it) whenever LRCLIB is unreachable, rate
   * limited, or has nothing duration-matched — silently.
   */
  suspend fun fetch(
    trackName: String,
    artistName: String,
    albumName: String?,
    durationSeconds: Int,
  ): FetchResult =
    withContext(Dispatchers.IO) {
      try {
        val exact =
          if (artistName.isNotBlank() && durationSeconds > 0) {
            getJson<LrcLibResponse>(
              "get",
              mapOf(
                "track_name" to trackName,
                "artist_name" to artistName,
                "album_name" to albumName.orEmpty(),
                "duration" to durationSeconds.toString(),
              ),
            )
          } else {
            null
          }
        val record =
          exact?.takeIf { it.hasLyrics() }
            ?: search(trackName, artistName, durationSeconds)
            ?: return@withContext FetchResult.UseCache("no LRCLIB record")
        FetchResult.Found(
          record = record,
          verdict = LyricsSyncMath.durationVerdict(durationSeconds, record.duration),
        )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (e: Exception) {
        Log.w(TAG, "fetch failed silently: ${e.javaClass.simpleName}")
        FetchResult.UseCache("network")
      }
    }

  private suspend fun search(
    trackName: String,
    artistName: String,
    durationSeconds: Int,
  ): LrcLibResponse? {
    val params =
      if (artistName.isNotBlank()) {
        mapOf("track_name" to trackName, "artist_name" to artistName)
      } else {
        mapOf("q" to trackName)
      }
    val hits = getJson<List<LrcLibResponse>>("search", params).orEmpty().filter { it.hasLyrics() }
    if (hits.isEmpty()) return null
    // Duration-matched synced first; a mismatch is still returned so the
    // comparison sheet can badge it — it is just never auto-applied.
    return hits.minWithOrNull(
      compareBy<LrcLibResponse> {
        if (LyricsSyncMath.durationVerdict(durationSeconds, it.duration) == DurationVerdict.AUTO_ACCEPT) 0 else 1
      }.thenBy { if (it.syncedLyrics.isNullOrBlank()) 1 else 0 }
        .thenBy { kotlin.math.abs(it.duration - durationSeconds) },
    )
  }

  private suspend inline fun <reified T> getJson(
    endpoint: String,
    params: Map<String, String>,
  ): T? {
    val url =
      "$BASE_URL/$endpoint".toHttpUrlOrNull()?.newBuilder()?.apply {
        params.forEach { (key, value) -> if (value.isNotBlank()) addQueryParameter(key, value) }
      }?.build() ?: return null
    val request =
      Request
        .Builder()
        .url(url)
        .header("User-Agent", LYRICS_AGENT)
        .get()
        .build()
    return client.newCall(request).awaitResponse().use { response ->
      // 429/5xx: silent cached fallback, exactly like a network failure.
      if (response.code == 429 || response.code >= 500 || !response.isSuccessful) {
        null
      } else {
        response.body.string().takeIf { it.isNotBlank() }?.let { json.decodeFromString<T>(it) }
      }
    }
  }

  // ---- Publish (community contribution) ----

  @Serializable
  data class PublishPayload(
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val duration: Int,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
  )

  sealed interface PublishResult {
    data object Published : PublishResult

    data class Invalid(
      val problems: List<String>,
    ) : PublishResult

    data class Failed(
      val message: String,
    ) : PublishResult
  }

  /**
   * Technical validation only — no permission gate. Returns the list of
   * problems (empty = publishable): title/artist/duration present, some
   * lyric text, and synced timestamps ordered and inside the track.
   */
  fun validate(payload: PublishPayload): List<String> =
    buildList {
      if (payload.trackName.isBlank()) add("Track title is missing.")
      if (payload.artistName.isBlank()) add("Artist name is missing.")
      if (payload.duration <= 0) add("Track duration is unknown.")
      val plain = payload.plainLyrics?.takeIf { it.isNotBlank() }
      val synced = payload.syncedLyrics?.takeIf { it.isNotBlank() }
      if (plain == null && synced == null) add("There are no lyrics to contribute.")
      if (synced != null) {
        val stamps =
          LRC_STAMP_REGEX.findAll(synced).map { match ->
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toLong()
            val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLong()
            (minutes * 60 + seconds) * 1000 + fraction
          }.toList()
        if (stamps.isEmpty()) add("Synced lyrics carry no timestamps.")
        if (stamps.zipWithNext().any { (previous, next) -> next < previous }) {
          add("Synced timestamps are not in order.")
        }
        if (payload.duration > 0 && stamps.any { it > payload.duration * 1000L + STAMP_OVERRUN_MS }) {
          add("A synced timestamp sits past the end of the track.")
        }
      }
    }

  /**
   * Publishes [payload] to the LRCLIB community database. Called only
   * from the user's Contribute tap. Challenge solving runs on
   * [Dispatchers.Default]; the whole call is cancellable (track switch,
   * sheet close) and never crashes the caller.
   */
  suspend fun publish(payload: PublishPayload): PublishResult {
    val problems = validate(payload)
    if (problems.isNotEmpty()) return PublishResult.Invalid(problems)
    return try {
      val challenge =
        withContext(Dispatchers.IO) { requestChallenge() }
          ?: return PublishResult.Failed("LRCLIB did not issue a publish challenge. Try again in a moment.")
      val token =
        withContext(Dispatchers.Default) {
          val context = currentCoroutineContext()
          LrclibPow.solve(challenge.prefix, challenge.target) { context.ensureActive() }
        } ?: return PublishResult.Failed("Publish challenge could not be solved. Try again.")
      withContext(Dispatchers.IO) {
        val request =
          Request
            .Builder()
            .url("$BASE_URL/publish")
            .header("User-Agent", LYRICS_AGENT)
            .header("X-Publish-Token", token)
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).awaitResponse().use { response ->
          when {
            response.isSuccessful -> PublishResult.Published
            response.code == 429 -> PublishResult.Failed("LRCLIB is rate limiting right now. Try again later.")
            else -> PublishResult.Failed("LRCLIB rejected the contribution (HTTP ${response.code}).")
          }
        }
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (e: Exception) {
      Log.w(TAG, "publish failed: ${e.javaClass.simpleName}")
      PublishResult.Failed("Could not reach LRCLIB. Check the connection and try again.")
    }
  }

  @Serializable
  private data class Challenge(
    val prefix: String,
    val target: String,
  )

  private suspend fun requestChallenge(): Challenge? {
    val request =
      Request
        .Builder()
        .url("$BASE_URL/request-challenge")
        .header("User-Agent", LYRICS_AGENT)
        .post("{}".toRequestBody(JSON_MEDIA_TYPE))
        .build()
    return client.newCall(request).awaitResponse().use { response ->
      if (!response.isSuccessful) {
        null
      } else {
        response.body.string().takeIf { it.isNotBlank() }?.let { json.decodeFromString<Challenge>(it) }
      }
    }
  }

  private fun LrcLibResponse.hasLyrics(): Boolean =
    !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()

  private companion object {
    const val TAG = "LrclibClient"
    const val BASE_URL = "https://lrclib.net/api"
    const val FETCH_TIMEOUT_SECONDS = 8L
    const val STAMP_OVERRUN_MS = 5_000L
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    val LRC_STAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")
  }
}

/**
 * LRCLIB proof of work: find the smallest nonce whose
 * `SHA-256(prefix + nonce)` digest, read big-endian, is at or below the
 * hex [target]. Returns the `prefix:nonce` publish token, or null when
 * the target is malformed or [maxIterations] is exhausted. Pure and
 * cancellable via [checkActive] so it is unit-testable off-device.
 */
object LrclibPow {
  fun solve(
    prefix: String,
    targetHex: String,
    maxIterations: Long = DEFAULT_MAX_ITERATIONS,
    checkActive: () -> Unit = {},
  ): String? {
    val target = hexToBytes(targetHex) ?: return null
    if (prefix.isBlank() || target.isEmpty()) return null
    val digest = MessageDigest.getInstance("SHA-256")
    val prefixBytes = prefix.toByteArray(Charsets.UTF_8)
    var nonce = 0L
    while (nonce < maxIterations) {
      if (nonce % CANCEL_CHECK_INTERVAL == 0L) checkActive()
      digest.reset()
      digest.update(prefixBytes)
      val hash = digest.digest(nonce.toString().toByteArray(Charsets.UTF_8))
      if (isAtOrBelow(hash, target)) return "$prefix:$nonce"
      nonce++
    }
    return null
  }

  internal fun isAtOrBelow(
    hash: ByteArray,
    target: ByteArray,
  ): Boolean {
    val length = maxOf(hash.size, target.size)
    for (index in 0 until length) {
      val hashByte = hash.getOrElse(index - (length - hash.size)) { 0 }.toInt() and 0xFF
      val targetByte = target.getOrElse(index - (length - target.size)) { 0 }.toInt() and 0xFF
      if (hashByte != targetByte) return hashByte < targetByte
    }
    return true
  }

  internal fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.trim().removePrefix("0x")
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    return runCatching {
      ByteArray(clean.length / 2) { index ->
        clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
      }
    }.getOrNull()
  }

  /** Base LRCLIB difficulty needs ~16M hashes on average; allow generous headroom. */
  const val DEFAULT_MAX_ITERATIONS = 200_000_000L
  private const val CANCEL_CHECK_INTERVAL = 65_536L
}
