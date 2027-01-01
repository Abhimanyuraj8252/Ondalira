// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Private, non-backed-up receipts. Never store the original URL, cookies or extractor arguments. */
internal class CompletedTransferStore(private val context: Context) {
  @Serializable
  data class Receipt(val path: String, val fingerprint: String, val completed: Long)

  private val folder get() = File(context.noBackupFilesDir, "completed-transfers")

  fun save(file: File, identity: CompletedDownload): File {
    val directory = folder
    check(directory.isDirectory || directory.mkdirs())
    val path = File(directory, UUID.randomUUID().toString() + ".json")
    val record = Receipt(file.absolutePath, identity.encode(), System.currentTimeMillis())
    val atomic = AtomicFile(path)
    val stream = atomic.startWrite()
    try {
      stream.write(Json.encodeToString(record).encodeToByteArray())
      atomic.finishWrite(stream)
    } catch (failure: Exception) {
      atomic.failWrite(stream)
      throw failure
    }
    return path
  }

  fun read(): List<Pair<File, Receipt>> =
    folder.listFiles().orEmpty().mapNotNull { file ->
      if (file.extension != "json" || file.length() !in 1L..32768L) return@mapNotNull null
      runCatching {
        val record = Json.decodeFromString<Receipt>(file.readText())
        require(File(record.path).isAbsolute && CompletedDownload.decode(record.fingerprint) != null)
        file to record
      }.getOrNull()
    }.sortedByDescending { it.second.completed }
}
