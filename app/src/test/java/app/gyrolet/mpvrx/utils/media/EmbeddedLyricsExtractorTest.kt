// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.media

import app.gyrolet.mpvrx.domain.lyrics.LyricsTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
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
}
