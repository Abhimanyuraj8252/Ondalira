// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class EmbeddedLyricsExtractorTest {
  private fun frame(
    id: String,
    body: ByteArray,
    majorVersion: Int = 3,
  ): ByteArray {
    val out = ByteArrayOutputStream()
    if (majorVersion == 2) {
      out.write(id.toByteArray(Charsets.ISO_8859_1))
      out.write((body.size shr 16) and 0xFF)
      out.write((body.size shr 8) and 0xFF)
      out.write(body.size and 0xFF)
    } else {
      out.write(id.toByteArray(Charsets.ISO_8859_1))
      if (majorVersion == 4) {
        out.write((body.size shr 21) and 0x7F)
        out.write((body.size shr 14) and 0x7F)
        out.write((body.size shr 7) and 0x7F)
        out.write(body.size and 0x7F)
      } else {
        out.write((body.size shr 24) and 0xFF)
        out.write((body.size shr 16) and 0xFF)
        out.write((body.size shr 8) and 0xFF)
        out.write(body.size and 0xFF)
      }
      out.write(0)
      out.write(0)
    }
    out.write(body)
    return out.toByteArray()
  }

  private fun usltBody(text: String): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(3) // UTF-8
    out.write("eng".toByteArray(Charsets.ISO_8859_1))
    out.write(0) // empty descriptor
    out.write(text.toByteArray(Charsets.UTF_8))
    return out.toByteArray()
  }

  private fun syltBody(
    entries: List<Pair<String, Int>>,
    timestampFormat: Int = 2,
    contentType: Int = 1,
  ): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(3) // UTF-8
    out.write("eng".toByteArray(Charsets.ISO_8859_1))
    out.write(timestampFormat)
    out.write(contentType)
    out.write(0) // empty descriptor
    entries.forEach { (text, timeMs) ->
      out.write(text.toByteArray(Charsets.UTF_8))
      out.write(0)
      out.write((timeMs shr 24) and 0xFF)
      out.write((timeMs shr 16) and 0xFF)
      out.write((timeMs shr 8) and 0xFF)
      out.write(timeMs and 0xFF)
    }
    return out.toByteArray()
  }

  @Test
  fun syltBeatsPlainUsltInSameTag() {
    val tag =
      frame("USLT", usltBody("plain line one\nplain line two")) +
        frame(
          "SYLT",
          syltBody(
            listOf(
              "first synced line\n" to 1_000,
              "second synced line\n" to 5_000,
              "third synced line\n" to 9_000,
            ),
          ),
        )
    val texts = EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(3, 0, tag)
    assertEquals(2, texts.size)
    val best = EmbeddedLyricsExtractor.bestLyricsFromTexts(texts)
    assertNotNull(best)
    assertTrue(best!!.timing() >= LyricsTiming.LINE)
    val synced = requireNotNull(best.synced)
    assertEquals(listOf(1_000, 5_000, 9_000), synced.map { it.time })
    assertEquals("first synced line", synced.first().line)
  }

  @Test
  fun syltWordFragmentsKeepWordTimings() {
    val tag =
      frame(
        "SYLT",
        syltBody(
          listOf(
            "Hello " to 2_000,
            "brave " to 2_400,
            "world\n" to 2_900,
            "Next " to 6_000,
            "line\n" to 6_500,
          ),
        ),
      )
    val best =
      EmbeddedLyricsExtractor.bestLyricsFromTexts(
        EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(3, 0, tag),
      )
    assertNotNull(best)
    val synced = requireNotNull(best!!.synced)
    assertEquals(2, synced.size)
    assertEquals("Hello brave world", synced.first().line)
    assertTrue(best.timing() >= LyricsTiming.PARTIAL_WORD)
  }

  @Test
  fun syltRejectsMpegFrameTimestampsAndNonLyricContent() {
    val framesTag =
      frame("SYLT", syltBody(listOf("line\n" to 100), timestampFormat = 1))
    assertTrue(EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(3, 0, framesTag).isEmpty())
    val chordsTag =
      frame("SYLT", syltBody(listOf("Am\n" to 100), contentType = 5))
    assertTrue(EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(3, 0, chordsTag).isEmpty())
  }

  @Test
  fun id3v24SynchsafeAndV22ShortFramesParse() {
    val v24 =
      frame(
        "SYLT",
        syltBody(listOf("alpha\n" to 0, "beta\n" to 4_000)),
        majorVersion = 4,
      )
    val v24Texts = EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(4, 0, v24)
    assertEquals(1, v24Texts.size)
    assertTrue(v24Texts.single().contains("[00:04.00]"))

    val v22 =
      frame(
        "SLT",
        syltBody(listOf("alpha\n" to 0, "beta\n" to 4_000)),
        majorVersion = 2,
      )
    val v22Texts = EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(2, 0, v22)
    assertEquals(1, v22Texts.size)
  }

  @Test
  fun truncatedSyltEntryStopsCleanly() {
    val body = syltBody(listOf("kept line\n" to 1_000, "second line\n" to 5_000))
    val truncated = body.copyOf(body.size - 3) // cut inside last timestamp
    val texts =
      EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(
        3,
        0,
        frame("SYLT", truncated),
      )
    assertEquals(1, texts.size)
    assertTrue(texts.single().contains("kept line"))
  }

  @Test
  fun rankingPrefersSyncedRegardlessOfOrder() {
    val plain = "just some words\nmore words here"
    val synced = "[00:01.00]first\n[00:05.00]second\n[00:09.00]third"
    val plainFirst = EmbeddedLyricsExtractor.bestLyricsFromTexts(listOf(plain, synced))
    val syncedFirst = EmbeddedLyricsExtractor.bestLyricsFromTexts(listOf(synced, plain))
    assertEquals(LyricsTiming.LINE, plainFirst!!.timing())
    assertEquals(LyricsTiming.LINE, syncedFirst!!.timing())
    // LRC text inside a plain-named tag still beats unsynced text.
    val lrcInLyrics = EmbeddedLyricsExtractor.bestLyricsFromTexts(listOf(plain, synced))
    assertEquals(3, lrcInLyrics!!.synced!!.size)
  }

  @Test
  fun plainOnlyStillReturnsPlainAndEmptyReturnsNull() {
    val plain = EmbeddedLyricsExtractor.bestLyricsFromTexts(listOf("hello\nworld"))
    assertNotNull(plain)
    assertEquals(LyricsTiming.PLAIN, plain!!.timing())
    assertNull(EmbeddedLyricsExtractor.bestLyricsFromTexts(emptyList()))
    assertNull(EmbeddedLyricsExtractor.bestLyricsFromTexts(listOf("   ")))
  }

  private fun unsynchronise(data: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    for (byte in data) {
      out.write(byte.toInt())
      if (byte == 0xFF.toByte()) out.write(0)
    }
    return out.toByteArray()
  }

  @Test
  fun unsynchronisedV23TagStillYieldsSylt() {
    // 65_280 ms contains an FF byte, so unsynchronisation rewrites the tag.
    val tag =
      frame(
        "SYLT",
        syltBody(
          listOf(
            "first line\n" to 1_000,
            "second line\n" to 65_280,
            "third line\n" to 70_000,
          ),
        ),
      )
    val texts =
      EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(3, 0x80, unsynchronise(tag))
    val best = EmbeddedLyricsExtractor.bestLyricsFromTexts(texts)
    assertNotNull(best)
    assertEquals(
      listOf(1_000, 65_280, 70_000),
      best!!.synced!!.filter { it.line.isNotBlank() }.map { it.time },
    )
  }

  @Test
  fun unsynchronisedV24FrameStillYieldsSylt() {
    val body =
      unsynchronise(
        syltBody(
          listOf(
            "first line\n" to 1_000,
            "second line\n" to 65_280,
          ),
        ),
      )
    val out = ByteArrayOutputStream()
    out.write("SYLT".toByteArray(Charsets.ISO_8859_1))
    out.write((body.size shr 21) and 0x7F)
    out.write((body.size shr 14) and 0x7F)
    out.write((body.size shr 7) and 0x7F)
    out.write(body.size and 0x7F)
    out.write(0)
    out.write(0x02) // frame unsynchronisation flag
    out.write(body)
    val texts = EmbeddedLyricsExtractor.extractLyricsTextsFromId3Tag(4, 0, out.toByteArray())
    val best = EmbeddedLyricsExtractor.bestLyricsFromTexts(texts)
    assertNotNull(best)
    assertEquals(
      listOf(1_000, 65_280),
      best!!.synced!!.filter { it.line.isNotBlank() }.map { it.time },
    )
  }

  @Test
  fun flacVorbisCommentSyncedLyricsAreReadDirectly() {
    fun u32le(value: Int): ByteArray =
      byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte(),
      )
    val comment = ByteArrayOutputStream()
    val vendor = "test".toByteArray(Charsets.UTF_8)
    comment.write(u32le(vendor.size))
    comment.write(vendor)
    val entries =
      listOf(
        "TITLE=Song",
        "SYNCEDLYRICS=[00:01.00]first\n[00:05.00]second\n[00:09.00]third",
      )
    comment.write(u32le(entries.size))
    entries.forEach { entry ->
      val bytes = entry.toByteArray(Charsets.UTF_8)
      comment.write(u32le(bytes.size))
      comment.write(bytes)
    }
    val block = comment.toByteArray()
    val flac = ByteArrayOutputStream()
    flac.write("fLaC".toByteArray(Charsets.ISO_8859_1))
    flac.write(0x84) // last block, type 4 (Vorbis comment)
    flac.write((block.size shr 16) and 0xFF)
    flac.write((block.size shr 8) and 0xFF)
    flac.write(block.size and 0xFF)
    flac.write(block)

    val texts =
      EmbeddedLyricsExtractor.extractLyricsTextsFromFlac(
        ByteArrayInputStream(flac.toByteArray()),
      )
    val best = EmbeddedLyricsExtractor.bestLyricsFromTexts(texts)
    assertNotNull(best)
    assertTrue(best!!.timing() >= LyricsTiming.LINE)
    assertEquals(listOf(1_000, 5_000, 9_000), best.synced!!.map { it.time })
  }

  @Test
  fun mp4LyricsAtomIsReadDirectly() {
    fun box(type: ByteArray, payload: ByteArray): ByteArray {
      val out = ByteArrayOutputStream()
      val size = payload.size + 8
      out.write((size shr 24) and 0xFF)
      out.write((size shr 16) and 0xFF)
      out.write((size shr 8) and 0xFF)
      out.write(size and 0xFF)
      out.write(type)
      out.write(payload)
      return out.toByteArray()
    }
    fun box(type: String, payload: ByteArray): ByteArray =
      box(type.toByteArray(Charsets.ISO_8859_1), payload)

    val dataPayload = ByteArrayOutputStream()
    dataPayload.write(byteArrayOf(0, 0, 0, 1)) // UTF-8 type indicator
    dataPayload.write(byteArrayOf(0, 0, 0, 0)) // locale
    dataPayload.write(
      "[00:02.00]first\n[00:06.00]second".toByteArray(Charsets.UTF_8),
    )
    val lyrItem =
      box(
        byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte()),
        box("data", dataPayload.toByteArray()),
      )
    val metaPayload = ByteArrayOutputStream()
    metaPayload.write(byteArrayOf(0, 0, 0, 0)) // version/flags
    metaPayload.write(box("ilst", lyrItem))
    val mp4 = ByteArrayOutputStream()
    mp4.write(box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1)))
    mp4.write(box("mdat", ByteArray(64)))
    mp4.write(box("moov", box("udta", box("meta", metaPayload.toByteArray()))))

    val texts =
      EmbeddedLyricsExtractor.extractLyricsTextsFromMp4(
        ByteArrayInputStream(mp4.toByteArray()),
      )
    val best = EmbeddedLyricsExtractor.bestLyricsFromTexts(texts)
    assertNotNull(best)
    assertEquals(listOf(2_000, 6_000), best!!.synced!!.map { it.time })
  }
}
