// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class ActionManifest(val api: Int, val id: String, val entry: String, val sha256: String)

internal object ActionPackage {
  private const val ENTRY = "action.json"
  private const val MANIFEST = "manifest.json"
  fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  fun pack(action: PlayerAction): ByteArray {
    val content = Json.encodeToString(action).encodeToByteArray()
    val manifest = ActionManifest(1, action.id, ENTRY, hash(content))
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
      for ((name, data) in listOf(MANIFEST to Json.encodeToString(manifest).encodeToByteArray(), ENTRY to content)) {
        zip.putNextEntry(ZipEntry(name).apply {
          method = ZipEntry.STORED
          size = data.size.toLong()
          compressedSize = size
          crc = CRC32().apply { update(data) }.value
        })
        zip.write(data)
        zip.closeEntry()
      }
    }
    return output.toByteArray()
  }

  // Flat JSON only. Reject duplicate fields even when the key is escaped.
  private fun checkFields(raw: String, count: Int) {
    var quoted = false
    var escaped = false
    var fields = 0
    for (c in raw) {
      if (escaped) escaped = false
      else if (quoted && c == '\\') escaped = true
      else if (c == '"') quoted = !quoted
      else if (!quoted && c == ':') fields++
    }
    require(fields == count)
  }

  private fun decode(bytes: ByteArray): PlayerAction {
    require(bytes.isNotEmpty())
    val raw = bytes.decodeToString(throwOnInvalidSequence = true)
    val action = Json.decodeFromString<PlayerAction>(raw)
    checkFields(raw, if (action.script) 6 else 5)
    return action
  }

  // No fixed package size cap (old 8 KiB .vqp / 4 KiB .json limits removed);
  // structural integrity (entry order, STORED, CRC, manifest digest) is still enforced.
  fun read(bytes: ByteArray): PlayerAction {
    require(bytes.isNotEmpty())
    if (bytes.first() != 80.toByte()) return decode(bytes)
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val end = bytes.size - 22
    require(end > 0 && buf.getInt(end) == 0x06054b50 && buf.getInt(end + 4) == 0 &&
      buf.getInt(end + 8) == 0x00020002 && buf.getShort(end + 20).toInt() == 0)
    var central = buf.getInt(end + 16)
    require(central in 1 until end && buf.getInt(end + 12) == end - central)
    val start = central
    var local = 0
    fun u16(i: Int) = buf.getShort(i).toInt() and 65535
    ZipInputStream(bytes.inputStream()).use { zip ->
      fun part(name: String): ByteArray {
        require(buf.getInt(central) == 0x02014b50 && buf.getInt(central + 42) == local)
        require(u16(central + 28) == name.length && u16(central + 10) == 0)
        require(bytes.copyOfRange(central + 46, central + 46 + name.length).contentEquals(name.encodeToByteArray()))
        val entry = checkNotNull(zip.nextEntry)
        require(entry.name == name && entry.method == ZipEntry.STORED && entry.size in 1L..Int.MAX_VALUE.toLong())
        val size = entry.size.toInt()
        require(buf.getInt(central + 20) == size && buf.getInt(central + 24) == size &&
          buf.getInt(central + 16) == entry.crc.toInt())
        local += 30 + u16(local + 26) + u16(local + 28) + size
        central += 46 + name.length + u16(central + 30) + u16(central + 32)
        return zip.readBytes().also { require(it.size == size) }
      }
      val raw = part(MANIFEST).decodeToString(throwOnInvalidSequence = true)
      checkFields(raw, 4)
      val manifest = Json.decodeFromString<ActionManifest>(raw)
      val content = part(ENTRY)
      require(central == end && local == start && zip.nextEntry == null)
      val action = decode(content)
      require(manifest == ActionManifest(1, action.id, ENTRY, hash(content)))
      return action
    }
  }
}
