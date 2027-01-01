/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class Batch3To5Test {
  @Test
  fun encryptedBackupRoundTripSucceedsAndRejectsWrongPassphrase() {
    val payload = """{"ondalira_dashboard::local_only_mode":"B:true"}""".encodeToByteArray()
    val encrypted = EncryptedBackupCrypto.encrypt(payload, "correct-horse-99")
    val decrypted = EncryptedBackupCrypto.decrypt(encrypted, "correct-horse-99")
    assertEquals(String(payload), String(decrypted))

    var wrongRejected = false
    try {
      EncryptedBackupCrypto.decrypt(encrypted, "wrong-password-11")
    } catch (_: AEADBadTagException) {
      wrongRejected = true
    }
    assertTrue("Wrong passphrase must fail GCM authentication", wrongRejected)
  }

  @Test
  fun encryptedBackupRejectsTamperedCiphertext() {
    val encrypted = EncryptedBackupCrypto.encrypt("hello".encodeToByteArray(), "secret123")
    encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0xFF).toByte()
    var failed = false
    try {
      EncryptedBackupCrypto.decrypt(encrypted, "secret123")
    } catch (_: AEADBadTagException) {
      failed = true
    }
    assertTrue("Tampered ciphertext must fail authentication", failed)
  }

  @Test
  fun secretKeyDetectorFlagsApiKeysAndTokens() {
    assertTrue(EncryptedBackupCrypto.isSecretKey("ai_openrouter_api_key"))
    assertTrue(EncryptedBackupCrypto.isSecretKey("server_password"))
    assertTrue(EncryptedBackupCrypto.isSecretKey("auth_token"))
    assertFalse(EncryptedBackupCrypto.isSecretKey("active_profile_id"))
  }

  @Test
  fun mediaLinkAnalyzerStripsTrackingParamsAndRejectsUnsafeSchemes() {
    val dirty = "https://example.com/watch.mp4?v=123&utm_source=x&fbclid=abc&si=zzz#frag"
    val clean = MediaLinkUtils.cleanAndClassify(dirty)
    assertTrue(clean.valid)
    assertEquals("https://example.com/watch.mp4?v=123", clean.cleaned)

    val stream = MediaLinkUtils.cleanAndClassify("https://example.com/live/master.m3u8")
    assertEquals("HLS / DASH Stream", stream.kind)

    val unsafe = MediaLinkUtils.cleanAndClassify("javascript:alert(1)")
    assertFalse(unsafe.valid)
  }

  @Test
  fun commandCatalogAndToolsHubCoverAllMajorTools() {
    val aesHits = CommandCatalog.filter("aes")
    assertTrue(aesHits.any { it.title == "Encrypted Backup & Rollback" })
    val reelsHits = CommandCatalog.filter("reels")
    assertTrue(reelsHits.any { it.title == "Short-Video Feed" })
    assertTrue(ToolsHubCatalog.all.size >= 13)
    assertFalse(ToolsHubCatalog.all.any { it.id == "network" || it.id == "jellyfin" })
    assertTrue(ToolsHubCatalog.filter("short-video", "Media").any { it.id == "reels" })
  }
}
