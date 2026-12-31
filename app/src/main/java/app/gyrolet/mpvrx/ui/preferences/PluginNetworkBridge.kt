// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import app.gyrolet.mpvrx.network.SharedHttpClient
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Mediated `network.request` bridge (the 20th permission, now real instead of
 * enforced-by-absence). The JS sandbox still has no ambient network: a plugin
 * returns a `network.request` host command, the host broker-checks it
 * (manifest declares the permission + user grant + enabled, see
 * [PluginPermissionBroker]), executes it here, and delivers the outcome as
 * `ctx.networkResult` on the next invocation via [PluginNetworkResultStore]
 * (same async pattern as files.pick; no user-confirmation surface, because
 * the manifest's `allowedDomains` plus the grant scope are the consent, shown
 * at install/grant time).
 *
 * Safety envelope, all enforced host-side regardless of what the script asks:
 *  - https only, port 443 only, no embedded credentials, no fragment.
 *  - Host must match the manifest `allowedDomains`: exact host, or
 *    `*.example.com` for subdomains (never the apex, never a bare `*`).
 *  - Private/loopback/link-local targets are always refused, even if listed
 *    in `allowedDomains`, and DNS answers are re-checked at connect time
 *    (rebinding guard) — plugins cannot reach the LAN or the device itself.
 *  - Redirects are followed manually (max [PluginNetworkPolicy.MAX_REDIRECTS])
 *    and every hop is re-validated against the same rules; `Authorization`
 *    is dropped on a cross-host hop.
 *  - Budgets: [PluginNetworkPolicy.TOTAL_TIMEOUT_MS] total across all hops,
 *    response body streamed up to [PluginNetworkPolicy.MAX_RESPONSE_BYTES]
 *    with a `truncated` flag, request body and header counts bounded.
 *  - No app cookies: the client derives from [SharedHttpClient] (shared
 *    pool/dispatcher) with `CookieJar.NO_COOKIES`; `Cookie` request headers
 *    and `Set-Cookie` response headers are refused/dropped. A plugin's own
 *    `Authorization` header is allowed (its own API key, its own domain).
 *  - Error isolation: every failure (deny, DNS, TLS, timeout, HTTP error
 *    status is NOT a failure) becomes a [PluginNetworkResult] with `ok=false`
 *    and a clear `error`; nothing throws into the host except cancellation.
 *
 * Pure policy (domain matching, URL/header validation, redirect decisions,
 * budgeted reads, private-address checks) lives in [PluginNetworkPolicy] so
 * it is unit-testable without network; the transport is injectable for the
 * same reason.
 */

/** One mediated network request as returned by the script. */
@Serializable
internal data class PluginNetworkRequest(
  val url: String,
  /** GET or POST (case-insensitive on input, normalized to uppercase). */
  val method: String = "GET",
  val headers: Map<String, String> = emptyMap(),
  /** POST body text; must be null/empty for GET. */
  val body: String? = null,
)

/** Outcome delivered to the plugin as `ctx.networkResult` on its next run. */
@Serializable
internal data class PluginNetworkResult(
  /** True when an HTTP response was received (any status); false on deny/transport failure. */
  val ok: Boolean,
  /** HTTP status code, or 0 when no response was received. */
  val status: Int = 0,
  /** Response headers, lowercased names, multi-values joined with ", "; Set-Cookie dropped. */
  val headers: Map<String, String> = emptyMap(),
  /** Response body decoded as text (charset from Content-Type, else UTF-8; lossy for binary). */
  val body: String = "",
  /** True when the body exceeded the size budget and [body] is only its head. */
  val truncated: Boolean = false,
  /** URL the plugin asked for. */
  val url: String = "",
  /** URL that produced the response, after redirects. */
  val finalUrl: String = "",
  val method: String = "GET",
  val redirectCount: Int = 0,
  /** Clear deny/failure reason when [ok] is false. */
  val error: String? = null,
  val completedAtMs: Long = System.currentTimeMillis(),
)

/** Raw transport response; the bridge owns and closes [body]. */
internal class PluginNetworkRawResponse(
  val status: Int,
  val headers: Map<String, List<String>>,
  val body: InputStream,
)

/** Injectable HTTP transport so bridge logic is testable without network. */
internal fun interface PluginNetworkTransport {
  /** Executes one already-validated request; may throw on transport failure. */
  fun execute(request: PluginNetworkRequest, timeoutMs: Long): PluginNetworkRawResponse
}

internal object PluginNetworkPolicy {
  const val OP = "network.request"
  const val PERMISSION = "network.request"
  const val TOTAL_TIMEOUT_MS = 10_000L
  const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
  const val MAX_REQUEST_BODY_BYTES = 256 * 1024
  const val MAX_REDIRECTS = 5
  const val MAX_HEADERS = 32
  const val MAX_URL_LENGTH = 2048

  private val labelRegex = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
  private val headerNameRegex = Regex("^[!#$%&'*+\\-.^_`|~0-9A-Za-z]+$")
  // Hop-by-hop / smuggling / session headers a plugin may never set. Host and
  // Content-Length are derived by OkHttp from the validated URL/body.
  private val forbiddenRequestHeaders =
    setOf(
      "host", "content-length", "connection", "keep-alive", "transfer-encoding",
      "te", "trailer", "upgrade", "expect", "proxy-authorization",
      "proxy-connection", "cookie", "set-cookie",
    )
  private val redirectStatuses = setOf(301, 302, 303, 307, 308)

  /**
   * Normalizes one manifest `allowedDomains` entry, or null when it is not a
   * usable pattern. Accepted: `api.example.com`, `*.example.com`, an IP
   * literal (bracketed IPv6 allowed). Rejected: schemes, ports, paths,
   * userinfo, bare `*`, wildcards anywhere but the `*.` prefix, single-label
   * names. Private targets normalize fine here but are refused at request
   * time by [validateRequest]/the DNS guard, so the error can say why.
   */
  fun normalizeAllowedDomain(raw: String): String? {
    var value = raw.trim().lowercase(Locale.ROOT)
    if (value.isEmpty() || value.length > 253) return null
    if (value.any { it.isWhitespace() || it.isISOControl() }) return null
    if (value.contains("://") || value.contains('/') || value.contains('@') || value.contains('#') || value.contains('?')) {
      return null
    }
    val wildcard = value.startsWith("*.")
    if (wildcard) value = value.drop(2)
    if (value.contains('*')) return null
    if (value.startsWith("[") && value.endsWith("]")) value = value.substring(1, value.length - 1)
    if (value.endsWith(".")) value = value.dropLast(1)
    if (value.isEmpty()) return null
    if (isIpLiteral(value)) return if (wildcard) null else value
    if (value.contains(':')) return null // unbracketed IPv6 / host:port
    val labels = value.split('.')
    if (labels.size < 2) return null
    if (labels.any { !labelRegex.matches(it) }) return null
    return if (wildcard) "*.$value" else value
  }

  /** Usable (normalized) patterns from a manifest list; unusable entries dropped. */
  fun usableAllowedDomains(allowedDomains: List<String>): List<String> =
    allowedDomains.mapNotNull { normalizeAllowedDomain(it) }.distinct()

  private fun normalizeHost(host: String): String =
    host.trim().lowercase(Locale.ROOT).removeSuffix(".")

  /**
   * Exact-host or `*.domain` matching. `*.example.com` matches
   * `api.example.com` and `a.b.example.com`, never `example.com` itself and
   * never a lookalike suffix (`badexample.com`, `example.com.evil.com`).
   */
  fun isHostAllowed(host: String, allowedDomains: List<String>): Boolean {
    val normalizedHost = normalizeHost(host)
    if (normalizedHost.isEmpty()) return false
    return usableAllowedDomains(allowedDomains).any { pattern ->
      if (pattern.startsWith("*.")) {
        val suffix = pattern.drop(1) // ".example.com"
        normalizedHost.endsWith(suffix) && normalizedHost.length > suffix.length
      } else {
        normalizedHost == pattern
      }
    }
  }

  fun isIpLiteral(host: String): Boolean {
    val value = normalizeHost(host)
    if (value.contains(':')) {
      // IPv6 literal: hex groups and colons only (full parse in isPrivateHost).
      return value.all { it in '0'..'9' || it in 'a'..'f' || it == ':' || it == '.' }
    }
    val parts = value.split('.')
    return parts.size == 4 && parts.all { part ->
      part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } &&
        (part == "0" || !part.startsWith("0")) && part.toInt() in 0..255
    }
  }

  /**
   * True for loopback/private/link-local/CGNAT/multicast/reserved IP
   * literals and for `localhost` / `*.local` / `*.internal` names. Pure: IP
   * literals are parsed without DNS; names are only matched by suffix here
   * (resolved addresses are checked by [isPrivateAddress] at connect time).
   */
  fun isPrivateHost(host: String): Boolean {
    val value = normalizeHost(host)
    if (value == "localhost" || value.endsWith(".localhost")) return true
    if (value.endsWith(".local") || value.endsWith(".internal")) return true
    if (!isIpLiteral(value)) return false
    val address = runCatching { InetAddress.getByName(value) }.getOrNull() ?: return true
    return isPrivateAddress(address)
  }

  /** True when [address] is not a public unicast address (SSRF guard). */
  fun isPrivateAddress(address: InetAddress): Boolean {
    if (
      address.isAnyLocalAddress || address.isLoopbackAddress ||
      address.isLinkLocalAddress || address.isSiteLocalAddress ||
      address.isMulticastAddress
    ) {
      return true
    }
    val bytes = address.address
    return when (bytes.size) {
      4 -> {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        a == 0 || a == 10 || a == 127 ||
          (a == 100 && b in 64..127) || // CGNAT 100.64.0.0/10
          (a == 169 && b == 254) || // link-local
          (a == 172 && b in 16..31) ||
          (a == 192 && b == 168) ||
          (a == 192 && b == 0) || // 192.0.0.0/24 + TEST-NET-1 via 192.0.2.0/24 below
          (a == 198 && b in 18..19) || // benchmarking
          (a == 198 && b == 51) || (a == 203 && b == 0) || // TEST-NET-2/3
          a >= 240 // reserved / broadcast
      }
      16 -> {
        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        when {
          // IPv4-mapped ::ffff:a.b.c.d — judge the embedded IPv4 address.
          bytes.copyOfRange(0, 10).all { it == 0.toByte() } &&
            bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte() ->
            isPrivateAddress(InetAddress.getByAddress(bytes.copyOfRange(12, 16)))
          first and 0xFE == 0xFC -> true // unique-local fc00::/7
          first == 0xFE && second and 0xC0 == 0x80 -> true // link-local fe80::/10
          first == 0xFF -> true // multicast
          bytes.all { it == 0.toByte() } -> true // ::
          bytes.copyOfRange(0, 15).all { it == 0.toByte() } && bytes[15] == 1.toByte() -> true // ::1
          else -> false
        }
      }
      else -> true
    }
  }

  /**
   * Pure validation of one request against the manifest domains. Success
   * returns the normalized request (method uppercased, URL/host as given);
   * failure message is the clear deny shown to the plugin/user.
   */
  fun validateRequest(
    request: PluginNetworkRequest,
    allowedDomains: List<String>,
  ): Result<PluginNetworkRequest> =
    runCatching {
      val usable = usableAllowedDomains(allowedDomains)
      require(usable.isNotEmpty()) {
        "network.request denied: the manifest declares no usable allowedDomains."
      }
      val method = request.method.trim().uppercase(Locale.ROOT)
      require(method == "GET" || method == "POST") {
        "network.request only supports GET and POST, not '${request.method}'."
      }
      val url = request.url.trim()
      require(url.isNotEmpty() && url.length <= MAX_URL_LENGTH) {
        "network.request url must be 1..$MAX_URL_LENGTH characters."
      }
      require(url.none { it.isWhitespace() || it.isISOControl() || it == '\\' }) {
        "network.request url contains whitespace or control characters."
      }
      val uri = runCatching { URI(url) }.getOrElse {
        error("network.request url is not a valid URL.")
      }
      require(uri.scheme?.lowercase(Locale.ROOT) == "https") {
        "network.request only allows https urls."
      }
      require(uri.userInfo == null) { "network.request url must not embed credentials." }
      require(uri.fragment == null) { "network.request url must not contain a fragment." }
      require(uri.port == -1 || uri.port == 443) {
        "network.request only allows port 443."
      }
      val host = uri.host?.let { normalizeHost(it) }
      require(!host.isNullOrEmpty()) { "network.request url has no valid host." }
      require(!isPrivateHost(host)) {
        "network.request denied: '$host' is a private or local address."
      }
      require(isHostAllowed(host, usable)) {
        "network.request denied: '$host' is not in the manifest allowedDomains."
      }
      val body = request.body
      if (method == "GET") {
        require(body.isNullOrEmpty()) { "network.request GET must not carry a body." }
      } else {
        require((body?.toByteArray(Charsets.UTF_8)?.size ?: 0) <= MAX_REQUEST_BODY_BYTES) {
          "network.request body exceeds $MAX_REQUEST_BODY_BYTES bytes."
        }
      }
      require(request.headers.size <= MAX_HEADERS) {
        "network.request allows at most $MAX_HEADERS headers."
      }
      for ((name, value) in request.headers) {
        require(headerNameRegex.matches(name)) {
          "network.request header name '$name' is invalid."
        }
        require(name.lowercase(Locale.ROOT) !in forbiddenRequestHeaders) {
          "network.request header '$name' is managed by the host and cannot be set."
        }
        require(value.length <= 4096 && value.none { it.isISOControl() }) {
          "network.request header '$name' value is invalid."
        }
      }
      request.copy(url = url, method = method)
    }

  /**
   * Pure redirect decision. Returns the next request to execute, or null
   * when [status]/[location] is not a followable redirect (the response is
   * then delivered as-is). Failure means the redirect target breaks the
   * policy (downgrade to http, unlisted domain, private host, ...).
   * 301/302/303 turn POST into GET and drop the body; 307/308 preserve it.
   * `Authorization` is dropped when the host changes.
   */
  fun nextRedirectRequest(
    current: PluginNetworkRequest,
    status: Int,
    location: String?,
    allowedDomains: List<String>,
  ): Result<PluginNetworkRequest?> =
    runCatching {
      if (status !in redirectStatuses || location.isNullOrBlank()) return@runCatching null
      val target = runCatching { URI(current.url).resolve(location.trim()) }.getOrElse {
        error("network.request redirect Location is not a valid URL.")
      }
      val toGet = status == 303 || ((status == 301 || status == 302) && current.method == "POST")
      val currentHost = URI(current.url).host?.let { normalizeHost(it) }
      val targetHost = target.host?.let { normalizeHost(it) }
      val headers = current.headers.filterKeys { name ->
        val lower = name.lowercase(Locale.ROOT)
        !(toGet && lower == "content-type") &&
          !(lower == "authorization" && targetHost != currentHost)
      }
      validateRequest(
        PluginNetworkRequest(
          url = target.toString(),
          method = if (toGet) "GET" else current.method,
          headers = headers,
          body = if (toGet) null else current.body,
        ),
        allowedDomains,
      ).getOrThrow()
    }

  /** Streams at most [maxBytes] from [input]; second value flags truncation. */
  fun readBudgeted(input: InputStream, maxBytes: Int = MAX_RESPONSE_BYTES): Pair<ByteArray, Boolean> {
    val out = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val buffer = ByteArray(16 * 1024)
    var truncated = false
    while (true) {
      val remaining = maxBytes - out.size()
      // Read one byte past the budget so truncation is detected, not guessed.
      val read = input.read(buffer, 0, minOf(buffer.size, remaining + 1))
      if (read < 0) break
      if (read > remaining) {
        if (remaining > 0) out.write(buffer, 0, remaining)
        truncated = true
        break
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray() to truncated
  }

  /** Response headers for the plugin: lowercased, joined, Set-Cookie dropped, bounded. */
  fun sanitizeResponseHeaders(headers: Map<String, List<String>>): Map<String, String> {
    val out = linkedMapOf<String, String>()
    for ((name, values) in headers) {
      if (out.size >= 64) break
      val lower = name.lowercase(Locale.ROOT)
      if (lower == "set-cookie") continue
      out[lower] = values.joinToString(", ").take(4096)
    }
    return out
  }

  /** Decodes a response body using its Content-Type charset, else UTF-8 (lossy). */
  fun decodeBody(bytes: ByteArray, contentType: String?): String {
    val charsetName =
      contentType?.split(';')
        ?.map { it.trim() }
        ?.firstOrNull { it.startsWith("charset=", ignoreCase = true) }
        ?.substringAfter('=')
        ?.trim()
        ?.trim('"')
    val charset = charsetName
      ?.let { runCatching { Charset.forName(it) }.getOrNull() }
      ?: Charsets.UTF_8
    return String(bytes, charset)
  }
}

/**
 * Executes mediated network requests. Entry points are broker-gated and
 * error-isolated: the returned [PluginNetworkResult] is also stored in
 * [PluginNetworkResultStore] for delivery as `ctx.networkResult` on the
 * plugin's next invocation. One request per plugin may be in flight at a
 * time, so a plugin cannot fan out unbounded parallel calls.
 */
internal object PluginNetworkBridge {
  private val inFlight = mutableSetOf<String>()

  /**
   * Pure pre-flight check for command validation (no network): broker gate
   * plus full policy validation against the manifest domains.
   */
  fun validate(bundle: InstalledBundleV2, request: PluginNetworkRequest): Result<Unit> =
    runCatching {
      val decision = PluginPermissionBroker.check(bundle, PluginNetworkPolicy.PERMISSION)
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      PluginNetworkPolicy.validateRequest(request, bundle.manifest.allowedDomains).getOrThrow()
      Unit
    }

  /** Broker-gated execution for an installed bundle (domains from its manifest). */
  suspend fun execute(
    bundle: InstalledBundleV2,
    request: PluginNetworkRequest,
    transport: PluginNetworkTransport = OkHttpPluginNetworkTransport,
  ): PluginNetworkResult {
    val decision = PluginPermissionBroker.check(bundle, PluginNetworkPolicy.PERMISSION)
    if (decision is PluginPermissionBroker.Decision.Denied) {
      return store(bundle.manifest.id, failure(request, decision.reason))
    }
    return execute(bundle.manifest.id, bundle.manifest.allowedDomains, request, transport)
  }

  /**
   * Execution with an explicit domain allowlist (the coordinator may pass
   * `bundle.manifest.allowedDomains`; the bundle overload above already
   * does). Assumes the broker gate passed — prefer the bundle overload.
   */
  suspend fun execute(
    pluginId: String,
    allowedDomains: List<String>,
    request: PluginNetworkRequest,
    transport: PluginNetworkTransport = OkHttpPluginNetworkTransport,
  ): PluginNetworkResult {
    synchronized(inFlight) {
      if (!inFlight.add(pluginId)) {
        return store(
          pluginId,
          failure(request, "network.request denied: a request is already in flight for $pluginId."),
        )
      }
    }
    try {
      return store(pluginId, withContext(Dispatchers.IO) { runRequest(allowedDomains, request, transport) })
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // Error isolation: a network failure is a plugin error result, never a crash.
      return store(pluginId, failure(request, "network.request failed: ${safeMessage(e)}"))
    } finally {
      synchronized(inFlight) { inFlight.remove(pluginId) }
    }
  }

  private fun store(pluginId: String, result: PluginNetworkResult): PluginNetworkResult {
    PluginNetworkResultStore.put(pluginId, result)
    return result
  }

  private fun failure(request: PluginNetworkRequest, error: String): PluginNetworkResult =
    PluginNetworkResult(
      ok = false,
      url = request.url.trim().take(PluginNetworkPolicy.MAX_URL_LENGTH),
      finalUrl = request.url.trim().take(PluginNetworkPolicy.MAX_URL_LENGTH),
      method = request.method.trim().uppercase(Locale.ROOT).ifBlank { "GET" },
      error = error,
    )

  private fun safeMessage(e: Exception): String =
    (e.message ?: e.javaClass.simpleName)
      .filter { !it.isISOControl() }
      .take(200)
      .ifBlank { e.javaClass.simpleName }

  /** Blocking request loop with manual, re-validated redirect following. */
  private fun runRequest(
    allowedDomains: List<String>,
    request: PluginNetworkRequest,
    transport: PluginNetworkTransport,
  ): PluginNetworkResult {
    var current = PluginNetworkPolicy.validateRequest(request, allowedDomains)
      .getOrElse { return failure(request, it.message ?: "network.request denied.") }
    val deadlineMs = System.currentTimeMillis() + PluginNetworkPolicy.TOTAL_TIMEOUT_MS
    var redirects = 0
    while (true) {
      val remainingMs = deadlineMs - System.currentTimeMillis()
      if (remainingMs <= 0) {
        return failure(request, "network.request timed out after ${PluginNetworkPolicy.TOTAL_TIMEOUT_MS} ms.")
          .copy(finalUrl = current.url, redirectCount = redirects)
      }
      val raw = try {
        transport.execute(current, remainingMs)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        return failure(request, "network.request failed: ${safeMessage(e)}")
          .copy(finalUrl = current.url, redirectCount = redirects)
      }
      val location = raw.headers.entries
        .firstOrNull { it.key.equals("location", ignoreCase = true) }
        ?.value?.firstOrNull()
      val next = PluginNetworkPolicy.nextRedirectRequest(current, raw.status, location, allowedDomains)
      if (next.isFailure) {
        raw.body.close()
        return failure(
          request,
          next.exceptionOrNull()?.message ?: "network.request redirect denied.",
        ).copy(finalUrl = current.url, redirectCount = redirects)
      }
      val nextRequest = next.getOrNull()
      if (nextRequest == null) {
        val headers = PluginNetworkPolicy.sanitizeResponseHeaders(raw.headers)
        val (bytes, truncated) = raw.body.use { PluginNetworkPolicy.readBudgeted(it) }
        return PluginNetworkResult(
          ok = true,
          status = raw.status,
          headers = headers,
          body = PluginNetworkPolicy.decodeBody(bytes, headers["content-type"]),
          truncated = truncated,
          url = request.url.trim(),
          finalUrl = current.url,
          method = current.method,
          redirectCount = redirects,
        )
      }
      raw.body.close()
      if (redirects >= PluginNetworkPolicy.MAX_REDIRECTS) {
        return failure(
          request,
          "network.request exceeded ${PluginNetworkPolicy.MAX_REDIRECTS} redirects.",
        ).copy(finalUrl = current.url, redirectCount = redirects)
      }
      redirects++
      current = nextRequest
    }
  }
}

/**
 * Real transport: derives from the app's [SharedHttpClient] (shared pool and
 * dispatcher, no new dependency), with redirects off (the bridge follows
 * them manually), no cookie jar, a per-hop call timeout inside the total
 * budget, and a DNS guard that refuses private resolved addresses.
 */
internal object OkHttpPluginNetworkTransport : PluginNetworkTransport {
  private val guardedDns = Dns { hostname ->
    val addresses = Dns.SYSTEM.lookup(hostname)
    if (addresses.any { PluginNetworkPolicy.isPrivateAddress(it) }) {
      throw UnknownHostException(
        "network.request denied: '$hostname' resolves to a private or local address.",
      )
    }
    addresses
  }

  override fun execute(request: PluginNetworkRequest, timeoutMs: Long): PluginNetworkRawResponse {
    val client = SharedHttpClient.derive {
      followRedirects(false)
      followSslRedirects(false)
      cookieJar(CookieJar.NO_COOKIES)
      dns(guardedDns)
      retryOnConnectionFailure(false)
      callTimeout(timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
      connectTimeout(minOf(timeoutMs, 5_000L).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
      readTimeout(timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
      writeTimeout(timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
    }
    val builder = Request.Builder().url(request.url)
    var contentType: String? = null
    for ((name, value) in request.headers) {
      if (name.equals("content-type", ignoreCase = true)) {
        contentType = value.trim()
      } else {
        builder.header(name, value)
      }
    }
    when (request.method) {
      "POST" -> {
        val bodyText = request.body.orEmpty()
        val mediaType = contentType?.toMediaTypeOrNull()
          ?: if (bodyText.trimStart().startsWith("{") || bodyText.trimStart().startsWith("[")) {
            "application/json; charset=utf-8".toMediaTypeOrNull()
          } else {
            "text/plain; charset=utf-8".toMediaTypeOrNull()
          }
        builder.post(bodyText.toRequestBody(mediaType))
      }
      else -> builder.get()
    }
    val response = client.newCall(builder.build()).execute()
    val body = response.body
    if (body == null) {
      val status = response.code
      val headers = response.headers.names().associateWith { response.headers.values(it) }
      response.close()
      return PluginNetworkRawResponse(status, headers, java.io.ByteArrayInputStream(ByteArray(0)))
    }
    // Closing the returned stream closes the response body; the bridge
    // always closes it (budgeted read, redirect hop, or denial).
    return PluginNetworkRawResponse(
      status = response.code,
      headers = response.headers.names().associateWith { response.headers.values(it) },
      body = body.byteStream(),
    )
  }
}
