// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import androidx.compose.ui.graphics.asImageBitmap
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import fi.iki.elonen.NanoHTTPD
import kotlinx.serialization.Serializable
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

internal data class SharedFileEntry(
  val id: String,
  val uri: Uri,
  val name: String,
  val mimeType: String,
  val sizeBytes: Long,
)

internal class PairingGate(private val pin: String) {
  private var attempts = 0
  private var paired = false

  @Synchronized fun accept(input: String): Boolean {
    if (paired || attempts >= 5) return false
    attempts++
    paired = pin == input
    return paired
  }
}

internal object LocalShareManager {
  private val random = SecureRandom()
  @Volatile private var server: OndaliraShareServer? = null
  var activeToken: String = ""
    private set
  var pairingCode: String = ""
    private set
  var expiresAtMs: Long = 0L
    private set
  var sharePort: Int = 0
    private set
  var approvedFiles: List<SharedFileEntry> = emptyList()
    private set
  val activeTransfers = java.util.concurrent.atomic.AtomicInteger(0)
  val bytesTransferred = java.util.concurrent.atomic.AtomicLong(0L)
  val cancelEpoch = java.util.concurrent.atomic.AtomicInteger(0)
  var isRunning: Boolean
    get() = server != null && (expiresAtMs == 0L || System.currentTimeMillis() < expiresAtMs)
    private set(_) = Unit

  fun generateToken(): String {
    val bytes = ByteArray(16)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun generatePairingPin(): String = "%06d".format(random.nextInt(1_000_000))

  fun isTokenAuthorized(provided: String?, currentToken: String, nowMs: Long, expiryMs: Long): Boolean {
    if (currentToken.isBlank() || provided.isNullOrBlank()) return false
    if (expiryMs > 0L && nowMs >= expiryMs) return false
    if (provided.length != currentToken.length) return false
    var diff = 0
    for (i in provided.indices) diff = diff or (provided[i].code xor currentToken[i].code)
    return diff == 0
  }

  fun localLanIp(): String? {
    return runCatching {
      NetworkInterface.getNetworkInterfaces()?.toList()
        ?.filter { it.isUp && !it.isLoopback }
        ?.flatMap { it.inetAddresses.toList() }
        ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
        ?.hostAddress
    }.getOrNull()
  }

  fun start(context: Context, files: List<SharedFileEntry>, durationMinutes: Int): Result<String> {
    stop()
    val ip = localLanIp() ?: return Result.failure(IllegalStateException("Connect to a Wi-Fi network first."))
    if (files.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one file to share."))
    val token = generateToken()
    val pin = generatePairingPin()
    val expiry = System.currentTimeMillis() + durationMinutes.coerceIn(1, 120) * 60_000L
    val appContext = context.applicationContext
    val created = OndaliraShareServer(appContext, files.toList(), token, expiry, ip, pin)
    return runCatching {
      created.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
      server = created
      android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        if (server === created) stop()
      }, (expiry - System.currentTimeMillis()).coerceAtLeast(0))
      activeToken = token
      pairingCode = pin
      expiresAtMs = expiry
      sharePort = created.listeningPort
      approvedFiles = files.toList()
      activeTransfers.set(0)
      bytesTransferred.set(0L)
      // Token stays in the URL fragment (#token=...), never in the HTTP query string or Referer headers.
      "http://$ip:$sharePort/#token=$token"
    }.onFailure {
      created.stop()
      stop()
    }
  }

  fun cancelActiveTransfers() {
    cancelEpoch.incrementAndGet()
  }

  fun stop() {
    cancelEpoch.incrementAndGet()
    val previous = server
    server = null
    try {
      previous?.stop()
    } catch (_: Exception) {
    }
    activeToken = ""
    pairingCode = ""
    expiresAtMs = 0L
    sharePort = 0
    approvedFiles = emptyList()
    activeTransfers.set(0)
  }

  private class OndaliraShareServer(
    private val context: Context,
    private val files: List<SharedFileEntry>,
    private val token: String,
    private val expiryMs: Long,
    ip: String,
    pin: String,
  ) : NanoHTTPD(ip, 0) {
    private val pairing = PairingGate(pin)
    private val access = generateToken()
    private val cookieName = "ondalira_" + token.take(12)
    override fun serve(session: IHTTPSession): Response {
      val now = System.currentTimeMillis()
      val uri = session.uri
      fun denied() = newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain",
        "Invalid PIN, expired session or already paired. Start a new share after five failed attempts.")
      if (server !== this || now >= expiryMs) return denied()
      val client = session.remoteIpAddress ?: return denied()
      if (!client.matches(Regex("[0-9.]{7,15}")) ||
        !runCatching { java.net.InetAddress.getByName(client).isSiteLocalAddress }.getOrDefault(false)) return denied()
      if (!isTokenAuthorized(session.cookies.read(cookieName), access, now, expiryMs)) {
        val bearer = session.headers["authorization"]
          ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
          ?.removePrefix("Bearer ")
          ?.removePrefix("bearer ")
          ?.trim()
        val bearerOk = isTokenAuthorized(bearer, access, now, expiryMs)
        if (!bearerOk) {
          if (uri == "/" && session.method == Method.GET) {
            return newFixedLengthResponse(
              Response.Status.OK,
              "text/html; charset=utf-8",
              """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>Ondalira</title>
              <style>body{margin:0;padding:24px;background:#0E1A22;color:#F0F5F8;font-family:system-ui,sans-serif}
              h2{color:#52CFD2}input,button{width:100%;padding:12px;margin-top:10px;border-radius:12px;border:1px solid #2A404F;box-sizing:border-box}
              button{background:#52CFD2;color:#0E1A22;font-weight:700;border:none}</style></head>
              <body><form method="post" action="/pair" id="pf"><h2>Pair with Ondalira</h2>
              <p>Unencrypted local Wi-Fi transfer — use only on a trusted private network.</p>
              <input type="hidden" name="token" id="tok">
              <label>One-time 6-digit PIN<input name="pin" type="password" inputmode="numeric" required maxlength="6" pattern="[0-9]{6}"></label>
              <button type="submit">Pair</button></form>
              <script>var m=/token=([0-9a-f]+)/i.exec(location.hash||'');if(m){document.getElementById('tok').value=m[1];history.replaceState(null,'','/');}</script>
              </body></html>""",
            ).apply {
              addHeader("Cache-Control", "no-store")
              addHeader("Referrer-Policy", "no-referrer")
              addHeader("X-Frame-Options", "DENY")
              addHeader("X-Content-Type-Options", "nosniff")
            }
          }
          if (uri != "/pair" || session.method != Method.POST ||
            (session.headers["content-length"]?.toIntOrNull() ?: 0) !in 1..128 ||
            session.headers["content-type"]?.startsWith("application/x-www-form-urlencoded") != true
          ) return denied()
          session.parseBody(hashMapOf())
          val postedToken = session.parameters["token"]?.singleOrNull()
          if (!isTokenAuthorized(postedToken, token, now, expiryMs)) return denied()
          if (!pairing.accept(session.parameters["pin"]?.singleOrNull().orEmpty())) return denied()
          return newFixedLengthResponse(Response.Status.REDIRECT_SEE_OTHER, "text/plain", "Paired").apply {
            addHeader("Location", "/")
            addHeader("Cache-Control", "no-store")
            addHeader("Referrer-Policy", "no-referrer")
            addHeader("Set-Cookie", "$cookieName=$access; Path=/; HttpOnly; SameSite=Strict")
          }
        }
      }
      if (session.method != Method.GET && session.method != Method.HEAD) return denied()
      if (uri.startsWith("/file/")) {
        val fileId = uri.removePrefix("/file/")
        val entry = files.firstOrNull { it.id == fileId }
          ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "File not shared.")
        val rawStream = runCatching { context.contentResolver.openInputStream(entry.uri) }.getOrNull()
          ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "File unavailable.")
        val startEpoch = cancelEpoch.get()
        activeTransfers.incrementAndGet()
        val tracked =
          object : java.io.FilterInputStream(rawStream) {
            private var closed = false

            private fun checkActive() {
              if (server !== this@OndaliraShareServer || cancelEpoch.get() != startEpoch) {
                throw java.io.IOException("Transfer cancelled")
              }
            }

            override fun read(): Int {
              checkActive()
              val b = super.read()
              if (b >= 0) bytesTransferred.addAndGet(1L)
              return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
              checkActive()
              val n = super.read(b, off, len)
              if (n > 0) bytesTransferred.addAndGet(n.toLong())
              return n
            }

            override fun close() {
              if (!closed) {
                closed = true
                activeTransfers.decrementAndGet()
              }
              super.close()
            }
          }
        val safeName = entry.name.map { if (it.isISOControl() || it in "\"/\\") '_' else it }.joinToString("")
        return newChunkedResponse(Response.Status.OK, "application/octet-stream", tracked).apply {
          addHeader("Content-Disposition", "attachment; filename=\"$safeName\"")
          addHeader("Cache-Control", "no-store")
        }
      }
      val rows =
        files.joinToString("\n") { entry ->
          val escaped = entry.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
          """<a class="card" href="/file/${entry.id}"><div><strong>$escaped</strong><span>${formatBytes(entry.sizeBytes)}</span></div><b>Download</b></a>"""
        }
      val html =
        """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Ondalira Local Share</title>
        <style>body{margin:0;padding:24px;background:#0E1A22;color:#F0F5F8;font-family:system-ui,sans-serif}
        h1{margin:0 0 6px;color:#52CFD2;font-size:22px}p{margin:0 0 20px;color:#9BB0BD;font-size:14px}
        .card{display:flex;justify-content:space-between;align-items:center;padding:16px;margin-bottom:12px;
        background:#162530;border:1px solid #2A404F;border-radius:16px;color:#F0F5F8;text-decoration:none}
        .card span{display:block;color:#9BB0BD;font-size:12px;margin-top:4px}.card b{color:#52CFD2;font-size:13px}</style>
        </head><body><h1>Ondalira Local Share</h1><p>Consent-based LAN transfer · Only selected files are visible.</p>$rows</body></html>"""
      return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html).apply {
        addHeader("Cache-Control", "no-store")
      }
    }
  }
}

private fun queryFileMeta(context: Context, uri: Uri, index: Int): SharedFileEntry {
  var name = "shared_file_$index"
  var size = 0L
  val _ =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          name = c.getString(0) ?: name
          size = if (!c.isNull(1)) c.getLong(1) else 0L
        }
      }
    }
  val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
  return SharedFileEntry(id = "f$index", uri = uri, name = name, mimeType = mime, sizeBytes = size)
}

@Serializable
object LocalSharingScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val selected = remember { mutableStateListOf<SharedFileEntry>().apply { addAll(LocalShareManager.approvedFiles) } }
    var expiryMinutes by remember { mutableIntStateOf(15) }
    var shareUrl by remember {
      mutableStateOf(
        if (LocalShareManager.isRunning) {
          val ip = LocalShareManager.localLanIp() ?: "127.0.0.1"
          "http://$ip:${LocalShareManager.sharePort}/#token=${LocalShareManager.activeToken}"
        } else {
          ""
        },
      )
    }
    var running by remember { mutableStateOf(LocalShareManager.isRunning) }
    var pairingPin by remember { mutableStateOf(LocalShareManager.pairingCode) }
    var expiresAt by remember { mutableLongStateOf(LocalShareManager.expiresAtMs) }
    var activeTransfers by remember { mutableIntStateOf(LocalShareManager.activeTransfers.get()) }
    var transferredBytes by remember { mutableLongStateOf(LocalShareManager.bytesTransferred.get()) }
    var showSecurityWarning by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(running) {
      while (running) {
        if (!LocalShareManager.isRunning) {
          running = false
          shareUrl = ""
          pairingPin = ""
          expiresAt = 0L
          activeTransfers = 0
          break
        }
        activeTransfers = LocalShareManager.activeTransfers.get()
        transferredBytes = LocalShareManager.bytesTransferred.get()
        kotlinx.coroutines.delay(500L)
      }
    }

    androidx.compose.runtime.LaunchedEffect(expiresAt, running) {
      if (running) {
        kotlinx.coroutines.delay((expiresAt - System.currentTimeMillis()).coerceAtLeast(0L))
        running = false
        shareUrl = ""
        pairingPin = ""
      }
    }

    val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
          if (running) LocalShareManager.stop()
          selected.clear()
          uris.forEachIndexed { idx, uri ->
            selected += queryFileMeta(context, uri, idx)
          }
          if (running) {
            running = false
            shareUrl = ""
            pairingPin = ""
          }
        }
      }

    if (showSecurityWarning) {
      io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog(
        onDismissRequest = { showSecurityWarning = false },
        title = { Text("Trusted Wi-Fi Only (Unencrypted HTTP)") },
        text = {
          Text(
            "Local LAN sharing uses unencrypted HTTP over your Wi-Fi network. Anyone able to sniff traffic on an untrusted public network could intercept shared files. The pairing token is kept in the URL fragment (#token=…) and exchanged via POST /pair for an HttpOnly session cookie, never sent in query strings.\n\nContinue only on a private, trusted network.",
          )
        },
        confirmButton = {
          io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton(
            onClick = {
              showSecurityWarning = false
              LocalShareManager.start(context, selected, expiryMinutes)
                .onSuccess { url ->
                  shareUrl = url
                  pairingPin = LocalShareManager.pairingCode
                  expiresAt = LocalShareManager.expiresAtMs
                  running = true
                  AppToast.makeText(context, "Sharing started on local Wi-Fi", AppToast.LENGTH_SHORT).show()
                }.onFailure { err ->
                  AppToast.makeText(context, err.message ?: "Failed to start share server", AppToast.LENGTH_LONG).show()
                }
            },
          ) { Text("I Trust This Network") }
        },
        dismissButton = {
          io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton(
            onClick = { showSecurityWarning = false },
          ) { Text("Cancel") }
        },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_local_sharing),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Share,
              title = "Local Sharing",
              summary = "Share exact files over your own Wi-Fi with a PIN — nothing leaves your network.",
              category = "Streaming · LAN",
              accentKey = "share wifi",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, (if (running) cs.primary else cs.outlineVariant).copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  if (running) "ACTIVE SESSION" else "OFFLINE / REVOKED",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = if (running) cs.primary else cs.onSurfaceVariant,
                )
                if (running) {
                  val code = remember(shareUrl) {
                    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                      shareUrl, com.google.zxing.BarcodeFormat.QR_CODE, 384, 384)
                    val pixels = IntArray(384 * 384) { index ->
                      if (matrix[index % 384, index / 384]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    }
                    android.graphics.Bitmap.createBitmap(pixels, 384, 384, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
                  }
                  androidx.compose.foundation.Image(code, "Scan to pair", Modifier.size(192.dp))
                  Text("Scan once and enter this PIN on the receiving device. Use trusted Wi-Fi only. HTTP transfers are unencrypted.")
                  Text(
                    text = "PIN: ${pairingPin.chunked(3).joinToString(" ")}",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                  )
                  Text(
                    text = shareUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = if (expiresAt == 0L) "No expiry · Stops only when you revoke." else "Expires in ~${((expiresAt - System.currentTimeMillis()).coerceAtLeast(0L) / 60_000L) + 1} min.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "Transferred: ${formatBytes(transferredBytes)} · $activeTransfers active",
                      style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                      color = cs.onSurfaceVariant,
                    )
                    if (activeTransfers > 0) {
                      androidx.compose.material3.TextButton(
                        onClick = {
                          LocalShareManager.cancelActiveTransfers()
                          AppToast.makeText(context, "Active transfer cancelled", AppToast.LENGTH_SHORT).show()
                        },
                      ) { Text("Cancel transfer", color = cs.error) }
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                      onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Ondalira Share Link", shareUrl))
                        AppToast.makeText(context, "Share link copied", AppToast.LENGTH_SHORT).show()
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      modifier = Modifier.weight(1f),
                    ) { Text(androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_action_copy_link)) }
                    Button(
                      onClick = {
                        LocalShareManager.stop()
                        running = false
                        shareUrl = ""
                        pairingPin = ""
                        expiresAt = 0L
                        AppToast.makeText(context, "Session revoked — old link blocked", AppToast.LENGTH_SHORT).show()
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = cs.error),
                      modifier = Modifier.weight(1f),
                    ) { Text(androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_action_revoke_stop)) }
                  }
                } else {
                  Text("Private Wi-Fi File Transfer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  Text(
                    "Only files you explicitly select are shared over your local Wi-Fi with a one-time random token. Revoking immediately invalidates the link and exposes zero other folders.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                  )
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Selected Files (${selected.size})", position = PreferenceSectionPosition.First) }

          item {
            PreferenceCard {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = { picker.launch(arrayOf("video/*", "audio/*", "*/*")) },
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_action_choose_files))
                }
                Button(
                  onClick = { showSecurityWarning = true },
                  enabled = selected.isNotEmpty() && !running,
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  modifier = Modifier.weight(1f),
                ) { Text(androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_action_start_sharing)) }
              }

              if (selected.isEmpty()) {
                Text(
                  "No files chosen yet. Tap 'Choose Files' to grant explicit per-file access.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
              } else {
                selected.toList().forEach { entry ->
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(formatBytes(entry.sizeBytes), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    if (!running) {
                      IconButton(onClick = { selected.remove(entry) }) {
                        Icon(Icons.RoundedFilled.Close, "Remove file")
                      }
                    }
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Session Expiry", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(15 to "15 min", 60 to "1 hour", 120 to "2 hours").forEach { (mins, label) ->
                  FilterChip(
                    colors = OndaliraControls.filterColors(),
                    shape = CircleShape,
                    selected = expiryMinutes == mins,
                    enabled = !running,
                    onClick = { expiryMinutes = mins },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
            }
          }
        }
      }
    }
  }
}
