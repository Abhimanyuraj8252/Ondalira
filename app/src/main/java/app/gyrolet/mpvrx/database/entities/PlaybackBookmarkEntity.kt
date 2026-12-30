package app.gyrolet.mpvrx.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
  tableName = "playback_bookmarks",
  foreignKeys = [
    ForeignKey(
      entity = AudiobookTrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["bookTrackId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["mediaId"]), Index(value = ["bookTrackId"]), Index(value = ["profileId"])],
)
data class PlaybackBookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val mediaId: String,
  val positionMs: Long,
  val title: String,
  val createdAt: Long = System.currentTimeMillis(),
  val bookTrackId: Long? = null,
  @ColumnInfo(defaultValue = "'default'")
  val profileId: String = "default",
) {
  companion object {
    fun audiobookMediaId(bookId: Long): String = "audiobook:$bookId"
  }
}
