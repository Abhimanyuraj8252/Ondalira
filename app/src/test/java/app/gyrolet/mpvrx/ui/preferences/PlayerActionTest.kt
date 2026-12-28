// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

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
      { Json.decodeFromString<PlayerAction>(Json.encodeToString(InstalledAction(sample, true))) },
    ).forEach { assertTrue(runCatching(it).isFailure) }
  }
}
