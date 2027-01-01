// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PlayerActionTest {
  private val sample = PlayerAction(1, "study-note", "Mark for revision", "Review", "bookmark")

  @Test fun roundTripStartsDisabled() {
    val action = Json.decodeFromString<PlayerAction>(Json.encodeToString(sample))
    assertFalse(InstalledAction(action).enabled)
    assertTrue(action.writes)
    assertFalse(action.copy(operation = "timestamp").writes)
    assertEquals("Review 42s", action.render(42999))
  }

  @Test fun changingCapabilitiesRevokesGrants() {
    val first = InstalledAction(sample, enabled = true)
    val next = first.replace(sample.copy(operation = "timestamp"))
    assertFalse(next.enabled)
    assertEquals(first.action, next.previous)
    val rolledBack = next.copy(enabled = true).replace(checkNotNull(next.previous))
    assertFalse(rolledBack.enabled)
    assertEquals(sample, rolledBack.action)
    assertTrue(runCatching { first.replace(sample.copy(id = "new-id")) }.isFailure)
  }

  @Test fun temporaryPermissionIsSingleUseAndBoundToTheReviewedAction() {
    val entry = InstalledAction(sample)
    ActionStore.grantOnce(sample)
    assertFalse(ActionStore.consume(entry.replace(sample.copy(operation = "timestamp"))))
    assertTrue(ActionStore.consume(entry))
    assertFalse(ActionStore.consume(entry))
    ActionStore.grantOnce(sample)
    ActionStore.clearTemporary()
    assertFalse(ActionStore.consume(entry))
  }

  @Test fun invalidManifestIsRejected() {
    listOf<() -> Unit>(
      { sample.copy(api = 2) }, { sample.copy(operation = "shell") },
      { sample.copy(title = "A\u202eB") }, { sample.copy(id = "../file") },
      { sample.copy(label = "x".repeat(41)) },
      { val _ = Json.decodeFromString<PlayerAction>(Json.encodeToString(InstalledAction(sample, true))) },
    ).forEach { assertTrue(runCatching(it).isFailure) }
  }

  @Test fun isolatedFormatterLimits() {
    val action = sample.copy(operation = "javascript", source = TimeScript.SAMPLE)
    assertFalse(action.writes)
    assertEquals(action, Json.decodeFromString<PlayerAction>(Json.encodeToString(action)))
    assertTrue(runCatching { action.copy(source = null) }.isFailure)
    assertTrue(runCatching { action.copy(source = "é".repeat(100_000)) }.isSuccess) // no artificial source cap
    assertTrue(runCatching { action.copy(operation = "bookmark") }.isFailure)
    assertEquals("42s", TimeScript.validateResult("42s"))
    for (bad in listOf("", "a".repeat(81), "A\u202eB", "two\nlines")) {
      assertTrue(runCatching { TimeScript.validateResult(bad) }.isFailure)
    }
  }

  @Test fun queueOrderIsRespected() {
    assertEquals(1, io.github.abhimanyuraj8252.ondalira.domain.download.fittingDownloads(1024, listOf(700L, 400L, 100L)))
    assertEquals(2, io.github.abhimanyuraj8252.ondalira.domain.download.fittingDownloads(1024, listOf(700L, 324L)))
    assertEquals(0, io.github.abhimanyuraj8252.ondalira.domain.download.fittingDownloads(0, listOf(12L)))
  }
}
