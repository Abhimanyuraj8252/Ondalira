// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Test

class SignedCatalogTest {
  private val pin = "4ed624fd69ec59cdfcd3ca7218e8e2c223b1e04a66290cae0990f546d5e173f4"
  private val raw = checkNotNull(javaClass.getResourceAsStream("/clock.catalog")).use { it.readBytes().decodeToString() }

  @Test fun checksSignerAndContents() {
    val catalog = SignedCatalog.verify(raw, pin)
    check(catalog.revision == 2 && catalog.actions.single().id == "clock")
    check(runCatching { SignedCatalog.verify(raw + " ", pin) }.isFailure)
    check(runCatching { SignedCatalog.verify(raw, "0".repeat(64)) }.isFailure)
    check(runCatching { SignedCatalog.verify("a".repeat(131073), pin) }.isFailure)
  }

  @Test fun publisherContinuityAndRollback() {
    val a = SignedCatalog.verify(raw, pin).actions.single()
    val before = InstalledAction(a, enabled = true, signer = pin, revision = 2, highestRevision = 2)
    val b = a.copy(title = "New clock")
    check(!before.allows(b, null, 0))
    check(!before.allows(b, "another", 3))
    check(!before.allows(b, pin, 1))
    val updated = before.replace(b, pin, 3)
    check(!updated.enabled)
    check(!updated.allows(b, pin, 2, rollback = true))
    val restored = updated.replace(a, pin, 2, rollback = true)
    check(restored.action == a && !restored.enabled && !restored.allows(b, pin, 3))
  }

  @Test fun onlyPublicRawUrls() {
    val url = "https://raw.githubusercontent.com/owner/repo/main/catalog"
    check(SignedCatalog.validUrl(url))
    for (bad in listOf(url + "?token=abc", url.replace("https", "http"), url.replace("main", ".."),
      url.replace(".com/", ".com@localhost/"), url.replace(".com/", ".com:8080/"))) {
      check(!SignedCatalog.validUrl(bad))
    }
  }
}
