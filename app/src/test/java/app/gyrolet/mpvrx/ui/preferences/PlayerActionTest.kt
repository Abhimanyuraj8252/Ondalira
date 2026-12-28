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

  @Test fun invalidManifestIsRejected() {
    listOf<() -> Unit>(
      { sample.copy(api = 2) }, { sample.copy(operation = "shell") },
      { sample.copy(title = "A\u202eB") }, { sample.copy(id = "../file") },
      { sample.copy(label = "x".repeat(41)) },
      { Json.decodeFromString<PlayerAction>(Json.encodeToString(InstalledAction(sample, true))) },
    ).forEach { assertTrue(runCatching(it).isFailure) }
  }
}
