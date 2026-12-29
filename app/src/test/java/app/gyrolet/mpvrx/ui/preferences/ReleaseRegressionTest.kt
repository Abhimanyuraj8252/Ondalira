// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import app.gyrolet.mpvrx.ui.player.studySpeeds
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
