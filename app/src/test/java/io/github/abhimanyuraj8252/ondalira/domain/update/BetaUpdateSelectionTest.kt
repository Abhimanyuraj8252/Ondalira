// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Beta channel regression: stable-only repo must never error. */
class BetaUpdateSelectionTest {
  private fun release(
    tag: String,
    draft: Boolean = false,
    publishedAt: String = "2027-01-02T00:00:00Z",
    assets: List<Asset> = emptyList(),
  ) = Release(tag, tag, "", publishedAt, assets, draft = draft)

  @Test
  fun stableOnlyRepoHasNoBetaAndDoesNotThrow() {
    // The reported bug: Beta ON read /releases/latest (v3.6.0) and threw
    // "Unrecognized CI build tag". Selection must simply find no beta.
    assertNull(pickBetaRelease(listOf(release("v3.6.0"), release("v3.5.1"))))
    assertNull(pickBetaRelease(emptyList()))
  }

  @Test
  fun newestCiBuildWinsAndDraftsAreSkipped() {
    val picked =
      pickBetaRelease(
        listOf(
          release("v3.6.0"),
          release("ci-31300010"),
          release("ci-31300099", draft = true),
          release("ci-31300050"),
        ),
      )
    assertEquals("ci-31300050", picked?.tagName)
  }

  @Test
  fun ciAssetVersionCodeAcceptsOndaliraAndLegacyNames() {
    val beta = release("ci-31300050")
    fun asset(name: String) = Asset("https://example.invalid/$name", name, 1L, "application/vnd.android.package-archive")
    assertEquals(313000502L, beta.ciApkVersionCode(asset("Ondalira-arm64-v8a-ci-31300050.apk")))
    assertEquals(313000500L, beta.ciApkVersionCode(asset("mpvRx-universal-ci-31300050.apk")))
    assertNull(beta.ciApkVersionCode(asset("Ondalira-arm64-v8a-v3.6.0.apk")))
  }
}
