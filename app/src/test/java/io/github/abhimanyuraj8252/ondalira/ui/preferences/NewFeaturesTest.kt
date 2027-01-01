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

class NewFeaturesTest {
  @Test
  fun localShareTokenAuthorizationEnforcesMatchAndExpiry() {
    val token = LocalShareManager.generateToken()
    val now = 1_000_000L

    assertEquals(32, token.length)
    assertTrue(LocalShareManager.isTokenAuthorized(token, token, now, now + 60_000L))
    assertFalse(LocalShareManager.isTokenAuthorized("wrong", token, now, now + 60_000L))
    assertFalse(LocalShareManager.isTokenAuthorized(token, token, now + 60_000L, now + 60_000L))
    assertFalse(LocalShareManager.isTokenAuthorized("", token, now, 0L))
    assertTrue(LocalShareManager.isTokenAuthorized(token, token, now, 0L))
  }

  @Test
  fun localSharePairingPinIsSixDigits() {
    val pin = LocalShareManager.generatePairingPin()
    assertEquals(6, pin.length)
    assertTrue(pin.all { it.isDigit() })
  }

  @Test
  fun opmlParserExtractsUniqueHttpsAndHttpFeedUrls() {
    val opml =
      """
      <opml version="2.0">
        <body>
          <outline text="Show A" xmlUrl="https://example.com/a.xml" />
          <outline text="Show B" xmlUrl="http://example.com/b.xml?x=1&amp;y=2" />
          <outline text="Dup A" xmlUrl="https://example.com/a.xml" />
        </body>
      </opml>
      """.trimIndent()

    val urls = FeedParsers.parseOpmlUrls(opml)
    assertEquals(
      listOf("https://example.com/a.xml", "http://example.com/b.xml?x=1&y=2"),
      urls,
    )
  }

  @Test
  fun playbackProfilePresetsIncludeAllRequiredProfiles() {
    val ids = PlaybackProfilePresets.builtin.map { it.id }.toSet()
    assertTrue(ids.containsAll(listOf("balanced", "cinema", "anime", "speech", "battery")))
  }
}
