// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.components.AppSecureTextField
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.preferences.components.SwitchPreference
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object EncryptedBackupCrypto {
  private val MAGIC = byteArrayOf('O'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(), 'B'.code.toByte(), 1)
  private const val SALT_LEN = 16
  private const val IV_LEN = 12
  private const val ITERATIONS = 100_000
  private const val KEY_BITS = 256
  private const val TAG_BITS = 128

  private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val bytes = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(bytes, "AES")
  }

  fun encrypt(plaintext: ByteArray, passphrase: String): ByteArray {
    require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
    val random = SecureRandom()
    val salt = ByteArray(SALT_LEN).also(random::nextBytes)
    val iv = ByteArray(IV_LEN).also(random::nextBytes)
    val key = deriveKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plaintext)
    return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + ciphertext.size)
      .put(MAGIC)
      .put(salt)
      .put(iv)
      .put(ciphertext)
      .array()
  }

  fun decrypt(blob: ByteArray, passphrase: String): ByteArray {
    require(blob.size > MAGIC.size + SALT_LEN + IV_LEN + 16) { "Invalid or truncated backup file" }
    for (i in MAGIC.indices) {
      require(blob[i] == MAGIC[i]) { "Not an Ondalira encrypted backup (.ondbak)" }
    }
    var pos = MAGIC.size
    val salt = blob.copyOfRange(pos, pos + SALT_LEN)
    pos += SALT_LEN
    val iv = blob.copyOfRange(pos, pos + IV_LEN)
    pos += IV_LEN
    val ciphertext = blob.copyOfRange(pos, blob.size)
    val key = deriveKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    return cipher.doFinal(ciphertext)
  }

  /** Strips secrets (API keys, passwords, cookies, tokens) by default. */
  fun isSecretKey(key: String): Boolean {
    val k = key.lowercase()
    return listOf("api_key", "apikey", "password", "cookie", "token", "secret", "passphrase", "credential").any(k::contains)
  }
}

private val BACKUP_PREF_FILES =
  listOf(
    "ondalira_playback_profiles",
    "ondalira_offline_planner",
    "ondalira_accessibility",
    "ondalira_podcasts",
    "ondalira_download_templates",
    "ondalira_extensions",
    "ondalira_dashboard",
  )

@Serializable
object EncryptedBackupScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val json = remember { Json { encodeDefaults = true } }
    val rollbackFile = remember { File(context.filesDir, "last_restore_rollback.json") }

    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var excludeSecrets by remember { mutableStateOf(true) }
    var statusText by remember { mutableStateOf("AES-256-GCM encrypted backup · PBKDF2 100k rounds") }
    var hasRollback by remember { mutableStateOf(rollbackFile.exists()) }

    fun collectSnapshotJson(): String {
      val map = linkedMapOf<String, String>()
      BACKUP_PREF_FILES.forEach { fileName ->
        val prefs = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)
        prefs.all.forEach { (k, v) ->
          if (excludeSecrets && EncryptedBackupCrypto.isSecretKey(k)) return@forEach
          val typed =
            when (v) {
              is Boolean -> "B:$v"
              is Int -> "I:$v"
              is Long -> "L:$v"
              is Float -> "F:$v"
              is String -> "S:$v"
              else -> null
            }
          if (typed != null) map["$fileName::$k"] = typed
        }
      }
      return json.encodeToString(MapSerializer(String.serializer(), String.serializer()), map)
    }

    fun applySnapshotJson(raw: String): Int {
      val map = json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw)
      val grouped = map.entries.groupBy { it.key.substringBefore("::") }
      var restoredCount = 0
      grouped.forEach { (fileName, entries) ->
        if (fileName !in BACKUP_PREF_FILES) return@forEach
        val editor = context.getSharedPreferences(fileName, Context.MODE_PRIVATE).edit()
        entries.forEach { (fullKey, typed) ->
          val key = fullKey.substringAfter("::")
          when (typed.take(2)) {
            "B:" -> {
              editor.putBoolean(key, typed.drop(2).toBooleanStrict())
              restoredCount++
            }
            "I:" -> {
              editor.putInt(key, typed.drop(2).toInt())
              restoredCount++
            }
            "L:" -> {
              editor.putLong(key, typed.drop(2).toLong())
              restoredCount++
            }
            "F:" -> {
              editor.putFloat(key, typed.drop(2).toFloat())
              restoredCount++
            }
            "S:" -> {
              editor.putString(key, typed.drop(2))
              restoredCount++
            }
          }
        }
        editor.apply()
      }
      return restoredCount
    }

    val exportLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              runCatching {
                val raw = collectSnapshotJson().encodeToByteArray()
                val blob = EncryptedBackupCrypto.encrypt(raw, passphrase)
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(blob) }
                blob.size
              }
            }
          result.onSuccess { bytes ->
            statusText = "Exported encrypted backup ($bytes bytes)"
            AppToast.makeText(context, statusText, AppToast.LENGTH_SHORT).show()
          }.onFailure { err ->
            statusText = "Export failed: ${err.message}"
            AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
          }
        }
      }

    val importLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              runCatching {
                val blob = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
                val decrypted = EncryptedBackupCrypto.decrypt(blob, passphrase).decodeToString()
                // Save rollback snapshot BEFORE mutating any preference store
                rollbackFile.writeText(collectSnapshotJson())
                applySnapshotJson(decrypted)
              }
            }
          result.onSuccess { count ->
            hasRollback = rollbackFile.exists()
            statusText = "Restored $count settings · Rollback snapshot saved"
            AppToast.makeText(context, statusText, AppToast.LENGTH_SHORT).show()
          }.onFailure { err ->
            statusText = "Restore blocked (wrong passphrase or damaged file): ${err.message}"
            AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
          }
        }
      }

    Scaffold(
      topBar = {
        SettingsTopAppBar(
          title = "Encrypted Backup & Rollback",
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
            Surface(
              shape = RoundedCornerShape(22.dp),
              color = cs.surfaceContainer,
              border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENCRYPTED VAULT BACKUP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                AppSecureTextField(
                  value = passphrase,
                  onValueChange = { passphrase = it },
                  modifier = Modifier.fillMaxWidth(),
                  placeholder = { Text("Enter passphrase (min 6 chars)") },
                  textObfuscationMode = if (showPassphrase) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = { showPassphrase = !showPassphrase },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                  ) { Text(if (showPassphrase) "Hide" else "Show") }
                  Button(
                    onClick = { exportLauncher.launch("ondalira-backup.ondbak") },
                    enabled = passphrase.length >= 6,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                  ) { Text("Export .ondbak") }
                }
                OutlinedButton(
                  onClick = { importLauncher.launch(arrayOf("*/*")) },
                  enabled = passphrase.length >= 6,
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Verify & Restore Encrypted Backup") }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Safety & Rollback", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = excludeSecrets,
                onValueChange = { excludeSecrets = it },
                title = { Text("Exclude Secrets & API Keys") },
                summary = { Text("Skips keys, passwords, cookies and tokens during export") },
              )
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = {
                    val res = runCatching { applySnapshotJson(rollbackFile.readText()) }
                    res.onSuccess { count ->
                      statusText = "Rolled back $count settings to pre-restore snapshot"
                      AppToast.makeText(context, statusText, AppToast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      AppToast.makeText(context, "Rollback failed: ${err.message}", AppToast.LENGTH_LONG).show()
                    }
                  },
                  enabled = hasRollback,
                  shape = RoundedCornerShape(50),
                  colors = ButtonDefaults.buttonColors(containerColor = cs.secondary),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(if (hasRollback) "Rollback Last Restore" else "No Rollback Snapshot Yet")
                }
              }
            }
          }
        }
      }
    }
  }
}
