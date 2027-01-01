/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * L1 Room cache for lyrics, in its own small database.
 *
 * Deliberately separate from the shared `OndaliraDatabase`: lyrics rows are
 * disposable cache, and a dedicated database means no shared schema
 * version bump or migration can break (or be broken by) unrelated work.
 * Rows are keyed by [LyricsCacheKey] — a stable SHA-256 of the track URI
 * plus its duration — so the same file re-tagged to a different edit
 * (different duration) never inherits the old edit's lyrics or offset,
 * and no raw path is stored. Each row also remembers the user's chosen
 * source and sync offset for that song (L4).
 */
@Entity(tableName = "lyrics_cache")
internal data class LyricsCacheEntity(
  @PrimaryKey val cacheKey: String,
  val source: String,
  val label: String,
  val candidateDurationSeconds: Double?,
  val offsetMs: Int,
  val lyricsJson: String,
  val updatedAtMs: Long,
)

@Dao
internal interface LyricsCacheDao {
  @Query("SELECT * FROM lyrics_cache WHERE cacheKey = :cacheKey LIMIT 1")
  suspend fun find(cacheKey: String): LyricsCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LyricsCacheEntity)

  @Query("DELETE FROM lyrics_cache WHERE cacheKey = :cacheKey")
  suspend fun delete(cacheKey: String)

  @Query(
    "DELETE FROM lyrics_cache WHERE cacheKey NOT IN " +
      "(SELECT cacheKey FROM lyrics_cache ORDER BY updatedAtMs DESC LIMIT :keep)",
  )
  suspend fun trim(keep: Int)
}

@Database(entities = [LyricsCacheEntity::class], version = 1, exportSchema = false)
internal abstract class LyricsCacheDatabase : RoomDatabase() {
  abstract fun lyricsCacheDao(): LyricsCacheDao
}

class LyricsRoomCache(
  context: Context,
) : LyricsSyncCache {
  private val dao: LyricsCacheDao by lazy {
    Room
      .databaseBuilder(context.applicationContext, LyricsCacheDatabase::class.java, "lyrics-cache.db")
      .fallbackToDestructiveMigration(dropAllTables = true)
      .build()
      .lyricsCacheDao()
  }
  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun read(track: LyricsTrackRef): LyricsCandidate? =
    withContext(Dispatchers.IO) {
      runCatching {
        val row = dao.find(LyricsCacheKey.of(track)) ?: return@runCatching null
        val lyrics = json.decodeFromString<Lyrics>(row.lyricsJson)
        if (!lyrics.isValid()) {
          dao.delete(row.cacheKey)
          return@runCatching null
        }
        LyricsCandidate(
          source = LyricsSyncSource.ROOM_CACHE,
          lyrics = lyrics,
          candidateDurationSeconds = row.candidateDurationSeconds,
          label = row.label,
        )
      }.onFailure { error ->
        if (error is kotlinx.coroutines.CancellationException) throw error
        Log.w(TAG, "Lyrics cache read failed: ${error.javaClass.simpleName}")
      }.getOrNull()
    }

  override suspend fun rememberedChoice(track: LyricsTrackRef): Pair<LyricsSyncSource, Int>? =
    withContext(Dispatchers.IO) {
      runCatching {
        val row = dao.find(LyricsCacheKey.of(track)) ?: return@runCatching null
        val source =
          LyricsSyncSource.entries.firstOrNull { it.name == row.source } ?: return@runCatching null
        source to LyricsSyncOffset.clamp(row.offsetMs)
      }.getOrNull()
    }

  override suspend fun write(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
    offsetMs: Int,
  ) {
    if (!candidate.lyrics.isValid()) return
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = json.encodeToString(candidate.lyrics)
        if (bytes.length > MAX_ENTRY_CHARS) return@runCatching
        dao.upsert(
          LyricsCacheEntity(
            cacheKey = LyricsCacheKey.of(track),
            source = candidate.source.name,
            label = candidate.label,
            candidateDurationSeconds = candidate.candidateDurationSeconds,
            offsetMs = LyricsSyncOffset.clamp(offsetMs),
            lyricsJson = bytes,
            updatedAtMs = System.currentTimeMillis(),
          ),
        )
        dao.trim(MAX_ENTRIES)
      }.onFailure { error ->
        if (error is kotlinx.coroutines.CancellationException) throw error
        Log.w(TAG, "Lyrics cache write failed: ${error.javaClass.simpleName}")
      }
    }
  }

  private companion object {
    const val TAG = "LyricsRoomCache"
    const val MAX_ENTRY_CHARS = 2 * 1024 * 1024
    const val MAX_ENTRIES = 512
  }
}
