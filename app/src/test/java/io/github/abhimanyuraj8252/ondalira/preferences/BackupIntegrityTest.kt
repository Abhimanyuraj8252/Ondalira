// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.preferences

import java.io.File
import org.junit.Test

class BackupIntegrityTest {
  @Test fun protectsDocument() {
    val file = File.createTempFile("backup-test", ".xml")
    try {
      file.writeText("<settings>" + "abc".repeat(25000) + "</settings>")
      check(!BackupIntegrity.verified(file))
      check(runCatching { BackupIntegrity.seal(file, file.length()) }.isFailure)
      BackupIntegrity.seal(file, 100000)
      check(BackupIntegrity.verified(file))
      val bytes = file.readBytes()
      file.writeBytes(bytes.copyOf(bytes.size - 1))
      check(!BackupIntegrity.verified(file))
      bytes[300] = 65
      file.writeBytes(bytes)
      check(runCatching { BackupIntegrity.verified(file) }.isFailure)
    } finally {
      file.delete()
    }
  }
}
