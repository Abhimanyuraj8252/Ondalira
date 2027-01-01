// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.player.studySpeeds
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReleaseRegressionTest {
  @Test fun encryptedRollbackRejectsWrongPasswordAndTampering() {
    val bytes = """{"notes::deck":"T:[1]"}""".encodeToByteArray()
    val sealed = EncryptedBackupCrypto.encrypt(bytes, "test password")
    check(EncryptedBackupCrypto.decrypt(sealed, "test password").contentEquals(bytes))
    check(runCatching { EncryptedBackupCrypto.decrypt(sealed, "wrong password") }.isFailure)
    sealed[sealed.lastIndex] = (sealed.last().toInt() xor 1).toByte()
    check(runCatching { EncryptedBackupCrypto.decrypt(sealed, "test password") }.isFailure)
  }

  @Test fun dialogueSearchUsesCueBoundaries() {
    val lines = sequenceOf("1", "00:01:02,250 --> 00:01:04,000", "मुझे घर जाना है", "", "नमस्ते")
    check(LocalCommandSearch.dialogue(lines, "घर")?.first == 62.25)
    check(LocalCommandSearch.dialogue(lines, "नमस्ते") == null)
    check(LocalCommandSearch.dialogue(sequenceOf("01:02.550 --> 01:04.000", "Hi"), "hi")?.first == 62.55)
  }

  @Test fun pairingRequiresPinAndRejectsReuse() {
    val pairing = PairingGate("013456")
    check(!pairing.accept("wrong"))
    check(pairing.accept("013456"))
    check(!pairing.accept("013456"))
    val locked = PairingGate("123456")
    repeat(5) { check(!locked.accept("000000")) }
    check(!locked.accept("123456"))
  }

  @Test fun linkValidation() {
    check(!MediaLinkUtils.cleanAndClassify("https://foo:bar@example.org/a").valid)
    check(!MediaLinkUtils.cleanAndClassify("https:///bad").valid)
    check(MediaLinkUtils.cleanAndClassify("https://example.org/a.mp4?token=123").kind == "Direct Video")
  }

  @Test fun boundedStudyReplayEndsAtOriginalSpeed() {
    check(studySpeeds(StudyModeConfig(repeatCount = 3, speedRamp = .5f), 1.0) == listOf(.5, .75, 1.0))
    check(studySpeeds(StudyModeConfig(repeatCount = 0), 1.25) == listOf(1.25))
    check(studySpeeds(StudyModeConfig(repeatCount = 100), 1.0).size == 10)
  }

  @Test fun chapterActionVerifiesContentAndMinimumPermissions() {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
      fun add(name: String, data: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(data.encodeToByteArray())
        zip.closeEntry()
      }
      add("manifest.json", """{"id":"sample.mark","name":"Mark","runtime":"recipe-json","entry":"recipe.json",
        "permissions":["markers.write","ui.action","player.read"],"actions":[{"id":"mark","title":"Mark here"}]}""")
      add("recipe.json", """{"label":"Review"}""")
    }
    val bytes = output.toByteArray()
    val bundle = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
    check(BundleActions.decode(bundle, bytes).render(42000) == "Review 42s")
    check(!BundleActions.supported(bundle.manifest.copy(permissions = listOf("player.read"))))
    check(!BundleActions.supported(bundle.manifest.copy(permissions = bundle.manifest.permissions + "network.request")))
    check(runCatching { BundleActions.decode(bundle, bytes + 0.toByte()) }.isFailure)
  }
}
