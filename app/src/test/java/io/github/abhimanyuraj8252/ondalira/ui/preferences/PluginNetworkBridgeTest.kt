// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * network.request mediated bridge: pure policy (domain matching, URL/header
 * validation, redirects, budgets, private-address guard), broker gating and
 * error isolation, all without touching the network (fake transport).
 */
class PluginNetworkBridgeTest {

  @Before
  fun clearResults() {
    PluginNetworkResultStore.clearAll()
  }

  private fun bundle(
    permissions: List<String> = listOf("player.read", "ui.action", "network.request"),
    allowedDomains: List<String> = listOf("api.example.com", "*.cdn.example.org"),
    enabled: Boolean = true,
    grantScope: String = "While enabled",
  ) = InstalledBundleV2(
    manifest = PluginManifestV2(
      id = "dev.test.net",
      name = "Net Test",
      version = "1.0.0",
      hostApi = PluginHostApiRange(1, 1),
      runtime = "js-module",
      entry = "main.mjs",
      permissions = permissions,
      allowedDomains = allowedDomains,
      actions = listOf(PluginActionSpec("act", "player.chapters", "Act")),
    ),
    sha256 = "0".repeat(64),
    sizeBytes = 1,
    files = listOf("manifest.json", "main.mjs"),
    entryPreview = "",
    enabled = enabled,
    grantScope = grantScope,
  )

  private class FakeTransport(
    private val handler: (PluginNetworkRequest) -> PluginNetworkRawResponse,
  ) : PluginNetworkTransport {
    val seen = mutableListOf<PluginNetworkRequest>()
    override fun execute(request: PluginNetworkRequest, timeoutMs: Long): PluginNetworkRawResponse {
      seen += request
      assertTrue("timeout budget must be positive and bounded", timeoutMs in 1..PluginNetworkPolicy.TOTAL_TIMEOUT_MS)
      return handler(request)
    }
  }

  private fun raw(
    status: Int,
    body: String = "",
    headers: Map<String, List<String>> = emptyMap(),
  ) = PluginNetworkRawResponse(status, headers, ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)))

  // ── Domain patterns ─────────────────────────────────────────────────────

  @Test
  fun allowedDomainNormalization() {
    assertEquals("api.example.com", PluginNetworkPolicy.normalizeAllowedDomain(" API.Example.COM. "))
    assertEquals("*.example.com", PluginNetworkPolicy.normalizeAllowedDomain("*.EXAMPLE.com."))
    assertEquals("203.0.113.7", PluginNetworkPolicy.normalizeAllowedDomain("203.0.113.7"))
    assertEquals("::1", PluginNetworkPolicy.normalizeAllowedDomain("[::1]"))
    // Unusable patterns are dropped, never widened.
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("*"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("https://api.example.com"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("api.example.com:443"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("api.example.com/path"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("api.*.example.com"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("example"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain("-bad.example.com"))
    assertNull(PluginNetworkPolicy.normalizeAllowedDomain(""))
    assertEquals(
      listOf("api.example.com"),
      PluginNetworkPolicy.usableAllowedDomains(listOf("api.example.com", "*", "nope")),
    )
  }

  @Test
  fun hostMatchingExactAndWildcard() {
    val domains = listOf("api.example.com", "*.cdn.example.org")
    assertTrue(PluginNetworkPolicy.isHostAllowed("api.example.com", domains))
    assertTrue(PluginNetworkPolicy.isHostAllowed("API.EXAMPLE.COM.", domains))
    assertTrue(PluginNetworkPolicy.isHostAllowed("img.cdn.example.org", domains))
    assertTrue(PluginNetworkPolicy.isHostAllowed("a.b.cdn.example.org", domains))
    // Wildcard never covers the apex; exact never covers subdomains/lookalikes.
    assertFalse(PluginNetworkPolicy.isHostAllowed("cdn.example.org", domains))
    assertFalse(PluginNetworkPolicy.isHostAllowed("sub.api.example.com", domains))
    assertFalse(PluginNetworkPolicy.isHostAllowed("badexample.com", domains))
    assertFalse(PluginNetworkPolicy.isHostAllowed("api.example.com.evil.com", domains))
    assertFalse(PluginNetworkPolicy.isHostAllowed("example.com", domains))
    assertFalse(PluginNetworkPolicy.isHostAllowed("api.example.com", emptyList()))
  }

  // ── URL / method / header validation ────────────────────────────────────

  @Test
  fun requestValidationAcceptsAllowedHttps() {
    val domains = listOf("api.example.com", "*.cdn.example.org")
    val get = PluginNetworkPolicy.validateRequest(
      PluginNetworkRequest("https://api.example.com/v1/items?q=1"),
      domains,
    ).getOrThrow()
    assertEquals("GET", get.method)
    assertTrue(
      PluginNetworkPolicy.validateRequest(
        PluginNetworkRequest("https://img.cdn.example.org:443/a.png"),
        domains,
      ).isSuccess,
    )
    val post = PluginNetworkPolicy.validateRequest(
      PluginNetworkRequest(
        url = "https://api.example.com/v1/items",
        method = "post",
        headers = mapOf("Authorization" to "Bearer plugin-key", "Content-Type" to "application/json"),
        body = """{"x":1}""",
      ),
      domains,
    ).getOrThrow()
    assertEquals("POST", post.method)
  }

  @Test
  fun requestValidationDeniesUnsafeRequests() {
    val domains = listOf("api.example.com")
    fun denied(request: PluginNetworkRequest, allowed: List<String> = domains) =
      assertTrue(
        request.url,
        PluginNetworkPolicy.validateRequest(request, allowed).isFailure,
      )
    denied(PluginNetworkRequest("http://api.example.com/")) // https only
    denied(PluginNetworkRequest("https://other.example.com/")) // not allowlisted
    denied(PluginNetworkRequest("https://user:pass@api.example.com/")) // credentials
    denied(PluginNetworkRequest("https://api.example.com/#frag")) // fragment
    denied(PluginNetworkRequest("https://api.example.com:8443/")) // port
    denied(PluginNetworkRequest("https://api.example.com/", method = "DELETE"))
    denied(PluginNetworkRequest("https://api.example.com/", body = "nope")) // GET body
    denied(
      PluginNetworkRequest(
        "https://api.example.com/",
        method = "POST",
        body = "x".repeat(PluginNetworkPolicy.MAX_REQUEST_BODY_BYTES + 1),
      ),
    )
    denied(PluginNetworkRequest("https://api.example.com/", headers = mapOf("Cookie" to "session=1")))
    denied(PluginNetworkRequest("https://api.example.com/", headers = mapOf("Host" to "evil.com")))
    denied(PluginNetworkRequest("https://api.example.com/", headers = mapOf("X-Test" to "a\r\nInjected: 1")))
    denied(PluginNetworkRequest("https://api.example.com/"), allowed = emptyList())
    denied(PluginNetworkRequest("https://api.example.com/"), allowed = listOf("*", "junk"))
  }

  @Test
  fun privateTargetsAlwaysDeniedEvenWhenAllowlisted() {
    val domains = listOf("192.168.1.1", "127.0.0.1", "localhost", "nas.local", "[::1]")
    for (url in listOf(
      "https://192.168.1.1/admin",
      "https://127.0.0.1/",
      "https://localhost/",
      "https://nas.local/",
      "https://[::1]/",
    )) {
      assertTrue(url, PluginNetworkPolicy.validateRequest(PluginNetworkRequest(url), domains).isFailure)
    }
  }

  @Test
  fun privateAddressGuard() {
    fun private(ip: String) = PluginNetworkPolicy.isPrivateAddress(InetAddress.getByName(ip))
    assertFalse(private("8.8.8.8"))
    assertFalse(private("172.32.0.1")) // just outside 172.16.0.0/12
    assertFalse(private("2606:4700:4700::1111"))
    assertTrue(private("10.0.0.1"))
    assertTrue(private("172.16.0.1"))
    assertTrue(private("192.168.0.1"))
    assertTrue(private("127.0.0.1"))
    assertTrue(private("169.254.1.1"))
    assertTrue(private("100.64.0.1")) // CGNAT
    assertTrue(private("0.0.0.0"))
    assertTrue(private("::1"))
    assertTrue(private("fe80::1"))
    assertTrue(private("fd00::1"))
    assertTrue(private("::ffff:192.168.0.1"))
  }

  // ── Redirect policy ─────────────────────────────────────────────────────

  @Test
  fun redirectDecisions() {
    val domains = listOf("api.example.com", "cdn.example.org")
    val current = PluginNetworkRequest(
      url = "https://api.example.com/start",
      method = "POST",
      headers = mapOf("Authorization" to "Bearer k", "Content-Type" to "application/json"),
      body = "{}",
    )
    // Relative redirect on the same host keeps method/body/authorization (307).
    val same = PluginNetworkPolicy.nextRedirectRequest(current, 307, "/next", domains).getOrThrow()!!
    assertEquals("https://api.example.com/next", same.url)
    assertEquals("POST", same.method)
    assertEquals("{}", same.body)
    assertEquals("Bearer k", same.headers["Authorization"])
    // Cross-host redirect drops Authorization.
    val cross = PluginNetworkPolicy.nextRedirectRequest(
      current, 307, "https://cdn.example.org/file", domains,
    ).getOrThrow()!!
    assertNull(cross.headers["Authorization"])
    // 303 turns POST into GET and drops body + content type.
    val seeOther = PluginNetworkPolicy.nextRedirectRequest(current, 303, "/done", domains).getOrThrow()!!
    assertEquals("GET", seeOther.method)
    assertNull(seeOther.body)
    assertNull(seeOther.headers["Content-Type"])
    // Non-redirects are delivered as-is.
    assertNull(PluginNetworkPolicy.nextRedirectRequest(current, 200, "/x", domains).getOrNull())
    assertNull(PluginNetworkPolicy.nextRedirectRequest(current, 302, null, domains).getOrNull())
    // Downgrade and unlisted targets are refused.
    assertTrue(
      PluginNetworkPolicy.nextRedirectRequest(current, 302, "http://api.example.com/x", domains).isFailure,
    )
    assertTrue(
      PluginNetworkPolicy.nextRedirectRequest(current, 302, "https://evil.example.net/x", domains).isFailure,
    )
    assertTrue(
      PluginNetworkPolicy.nextRedirectRequest(current, 302, "https://192.168.0.1/x", domains).isFailure,
    )
  }

  // ── Budgets / response shaping ──────────────────────────────────────────

  @Test
  fun budgetedReadAndTruncationFlag() {
    val exact = PluginNetworkPolicy.readBudgeted(ByteArrayInputStream("12345".toByteArray()), maxBytes = 5)
    assertEquals("12345", String(exact.first))
    assertFalse(exact.second)
    val over = PluginNetworkPolicy.readBudgeted(ByteArrayInputStream("123456789".toByteArray()), maxBytes = 5)
    assertEquals("12345", String(over.first))
    assertTrue(over.second)
    val empty = PluginNetworkPolicy.readBudgeted(ByteArrayInputStream(ByteArray(0)), maxBytes = 5)
    assertEquals(0, empty.first.size)
    assertFalse(empty.second)
  }

  @Test
  fun responseHeadersSanitized() {
    val headers = PluginNetworkPolicy.sanitizeResponseHeaders(
      mapOf(
        "Content-Type" to listOf("application/json"),
        "Set-Cookie" to listOf("session=secret"),
        "X-Multi" to listOf("a", "b"),
      ),
    )
    assertEquals("application/json", headers["content-type"])
    assertEquals("a, b", headers["x-multi"])
    assertFalse(headers.containsKey("set-cookie"))
  }

  // ── Broker gating ───────────────────────────────────────────────────────

  @Test
  fun brokerAllowsOnlyDeclaredGrantedWithDomains() {
    assertTrue(PluginPermissionBroker.isAllowed(bundle(), "network.request"))
    // Declared but no usable allowedDomains: clear deny naming the fix.
    val noDomains = PluginPermissionBroker.check(bundle(allowedDomains = emptyList()), "network.request")
    assertTrue(noDomains is PluginPermissionBroker.Decision.Denied)
    assertTrue((noDomains as PluginPermissionBroker.Decision.Denied).reason.contains("allowedDomains"))
    assertFalse(
      PluginPermissionBroker.isAllowed(bundle(allowedDomains = listOf("*")), "network.request"),
    )
    // Not declared / grant Deny / disabled: denied like every permission.
    assertFalse(
      PluginPermissionBroker.isAllowed(
        bundle(permissions = listOf("player.read", "ui.action")),
        "network.request",
      ),
    )
    assertFalse(PluginPermissionBroker.isAllowed(bundle(grantScope = "Deny"), "network.request"))
    assertFalse(PluginPermissionBroker.isAllowed(bundle(enabled = false), "network.request"))
    // Pre-flight validation mirrors the broker + policy without network.
    assertTrue(
      PluginNetworkBridge.validate(bundle(), PluginNetworkRequest("https://api.example.com/")).isSuccess,
    )
    assertTrue(
      PluginNetworkBridge.validate(bundle(), PluginNetworkRequest("https://evil.example.net/")).isFailure,
    )
  }

  // ── Execution via fake transport ────────────────────────────────────────

  @Test
  fun executeSuccessStoresResultForNextInvocation() = runBlocking {
    val transport = FakeTransport {
      raw(
        200,
        """{"ok":true}""",
        mapOf("Content-Type" to listOf("application/json"), "Set-Cookie" to listOf("s=1")),
      )
    }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/v1"),
      transport,
    )
    assertTrue(result.ok)
    assertEquals(200, result.status)
    assertEquals("""{"ok":true}""", result.body)
    assertFalse(result.truncated)
    assertEquals("https://api.example.com/v1", result.finalUrl)
    assertFalse(result.headers.containsKey("set-cookie"))
    assertEquals(result, PluginNetworkResultStore.latest("dev.test.net"))
    assertEquals(1, transport.seen.size)
  }

  @Test
  fun executeHttpErrorStatusIsStillAResponse() = runBlocking {
    val transport = FakeTransport { raw(500, "server error") }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/v1"),
      transport,
    )
    assertTrue(result.ok)
    assertEquals(500, result.status)
    assertEquals("server error", result.body)
    assertNull(result.error)
  }

  @Test
  fun executeTransportFailureIsIsolatedErrorResult() = runBlocking {
    val transport = FakeTransport { throw IOException("connection reset") }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/v1"),
      transport,
    )
    assertFalse(result.ok)
    assertEquals(0, result.status)
    assertTrue(result.error!!.contains("connection reset"))
    // Stored for ctx delivery; host keeps working afterwards.
    assertEquals(result, PluginNetworkResultStore.latest("dev.test.net"))
  }

  @Test
  fun executeDeniedNeverTouchesTransport() = runBlocking {
    val transport = FakeTransport { raw(200, "should not happen") }
    val noPermission = PluginNetworkBridge.execute(
      bundle(permissions = listOf("player.read", "ui.action")),
      PluginNetworkRequest("https://api.example.com/v1"),
      transport,
    )
    assertFalse(noPermission.ok)
    assertTrue(noPermission.error!!.contains("network.request"))
    val wrongDomain = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://evil.example.net/v1"),
      transport,
    )
    assertFalse(wrongDomain.ok)
    assertTrue(wrongDomain.error!!.contains("allowedDomains"))
    val plainHttp = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("http://api.example.com/v1"),
      transport,
    )
    assertFalse(plainHttp.ok)
    assertEquals(0, transport.seen.size)
  }

  @Test
  fun executeFollowsAllowedRedirectAndRefusesDisallowed() = runBlocking {
    val transport = FakeTransport { request ->
      if (request.url.endsWith("/start")) {
        raw(302, "", mapOf("Location" to listOf("https://img.cdn.example.org/final")))
      } else {
        raw(200, "landed")
      }
    }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/start"),
      transport,
    )
    assertTrue(result.ok)
    assertEquals("landed", result.body)
    assertEquals(1, result.redirectCount)
    assertEquals("https://img.cdn.example.org/final", result.finalUrl)

    val evil = FakeTransport {
      raw(302, "", mapOf("Location" to listOf("https://evil.example.net/steal")))
    }
    val refused = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/start"),
      evil,
    )
    assertFalse(refused.ok)
    assertTrue(refused.error!!.contains("allowedDomains"))
    assertEquals(1, evil.seen.size) // second hop never executed
  }

  @Test
  fun executeRedirectLoopIsBounded() = runBlocking {
    val transport = FakeTransport {
      raw(302, "", mapOf("Location" to listOf("https://api.example.com/loop")))
    }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/loop"),
      transport,
    )
    assertFalse(result.ok)
    assertTrue(result.error!!.contains("redirects"))
    assertEquals(PluginNetworkPolicy.MAX_REDIRECTS + 1, transport.seen.size)
  }

  @Test
  fun executeTruncatesOversizedResponse() = runBlocking {
    val big = ByteArray(PluginNetworkPolicy.MAX_RESPONSE_BYTES + 1024) { 'a'.code.toByte() }
    val transport = FakeTransport {
      PluginNetworkRawResponse(200, emptyMap(), ByteArrayInputStream(big))
    }
    val result = PluginNetworkBridge.execute(
      bundle(),
      PluginNetworkRequest("https://api.example.com/big"),
      transport,
    )
    assertTrue(result.ok)
    assertTrue(result.truncated)
    assertEquals(PluginNetworkPolicy.MAX_RESPONSE_BYTES, result.body.length)
  }

  // ── Result store ────────────────────────────────────────────────────────

  @Test
  fun resultStoreKeepsLatestAndIsBounded() {
    val first = PluginNetworkResult(ok = true, status = 200, body = "one")
    val second = PluginNetworkResult(ok = true, status = 201, body = "two")
    PluginNetworkResultStore.put("dev.test.a", first)
    PluginNetworkResultStore.put("dev.test.a", second)
    assertEquals(second, PluginNetworkResultStore.latest("dev.test.a"))
    PluginNetworkResultStore.clear("dev.test.a")
    assertNull(PluginNetworkResultStore.latest("dev.test.a"))
    repeat(PluginNetworkResultStore.MAX_RESULTS + 5) { i ->
      PluginNetworkResultStore.put("dev.test.$i", first)
    }
    assertNull(PluginNetworkResultStore.latest("dev.test.0")) // eldest evicted
    assertEquals(
      first,
      PluginNetworkResultStore.latest("dev.test.${PluginNetworkResultStore.MAX_RESULTS + 4}"),
    )
  }
}
