// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.download.HttpTransferRange
import io.github.abhimanyuraj8252.ondalira.preferences.BackupInputStream
import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Test

class TransferSafetyTest {
  @Test fun validatorRequiresStrongTagAndSameResource() {
    val url = "https://example.invalid/clip.mp4?private=fixture"
    val tag = "\"revision:1\""
    val validator = checkNotNull(HttpTransferRange.validator(url, tag))
    check(validator.substringAfter(':') == tag)
    check(!validator.contains(url))
    check(HttpTransferRange.validator(url, "W/$tag") == null)
    check(HttpTransferRange.validator(url, null) == null)
    check(HttpTransferRange.validator(url, "\"one\", \"two\"") == null)
    check(HttpTransferRange.validator("$url&other=1", tag) != validator)
  }

  @Test fun rangeMustFinishTheSameRepresentation() {
    check(HttpTransferRange.completeSize("bytes 30-99/100", 30, 70) == 100L)
    check(HttpTransferRange.completeSize("bytes 30-99/100", 30, -1) == 100L)
    check(HttpTransferRange.completeSize("bytes 29-99/100", 30, 71) == null)
    check(HttpTransferRange.completeSize("bytes 30-89/100", 30, 60) == null)
    check(HttpTransferRange.completeSize("bytes 30-99/*", 30, 70) == null)
    check(HttpTransferRange.completeSize("bytes 30-99/100", 30, 69) == null)
  }

  @Test fun providerCannotSendMoreThanDeclaredLimit() {
    BackupInputStream(ByteArrayInputStream(ByteArray(3)), 3).use { stream ->
      check(stream.readNBytes(6).size == 3)
    }
    BackupInputStream(ByteArrayInputStream(ByteArray(4)), 3).use { stream ->
      val read = runCatching { stream.read(ByteArray(8)) }
      check(read.exceptionOrNull() is IOException)
    }
  }
}
