// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Test

class ActionPackageTest {
  private val sample = PlayerAction(1, "study-note", "Study", "At", "bookmark")

  @Test fun readSdkBundle() {
    val data = checkNotNull(javaClass.getResourceAsStream("/clock.vqp")).use { it.readBytes() }
    val a = ActionPackage.read(data)
    check(a.script && a.id == "clock" && a.source == TimeScript.SAMPLE)
  }

  @Test fun roundTripAndRejectCorruption() {
    for (a in listOf(sample, sample.copy(operation = "javascript", source = TimeScript.SAMPLE))) {
      val bytes = ActionPackage.pack(a)
      check(ActionPackage.read(bytes) == a)
      for (bad in listOf(bytes.copyOf(bytes.size - 1), bytes + 0.toByte(), ByteArray(8193),
        bytes.clone().apply { this[60] = (this[60].toInt() xor 1).toByte() })) {
        check(runCatching { ActionPackage.read(bad) }.isFailure)
      }
    }
  }

  @Test fun rejectDuplicateJsonKeys() {
    val raw = """{"id":"study-note","title":"Study","label":"At","api":1,"operation":"bookmark"}"""
    check(ActionPackage.read(raw.encodeToByteArray()) == sample)
    check(runCatching { ActionPackage.read(raw.replace("{", """{"api":1,""").encodeToByteArray()) }.isFailure)
  }
}
