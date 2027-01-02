// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.preferences.BackupPolicy
import org.junit.Test

class BackupPolicyTest {
  @Test fun excludePrivateState() {
    for (name in listOf("secure_folder_pin_hash","secure_folder_security_answer_salt","spotify_sp_dc_cookie",
      "ai_openai_api_key","private_key","authorization","auth_token","lua_script","user_password")) {
      check(!BackupPolicy.allows(name, 31))
    }
    check(BackupPolicy.allows("pinned_folders", BackupPolicy.LIBRARY))
    check(!BackupPolicy.allows("pinned_folders", BackupPolicy.PLAYBACK))
    check(BackupPolicy.allows("player_speed", BackupPolicy.PLAYBACK))
    check(!BackupPolicy.allows("dark_mode", BackupPolicy.SERVERS))
  }

  @Test fun acceptLegacyBackupRoot() {
    // Backups written before the rename start with mpvRxSettings, in any casing.
    for (root in listOf("OndaliraSettings", "ondalirasettings", "mpvRxSettings", "MPVRXSETTINGS", "MpvrxSettings")) {
      check(BackupPolicy.isAcceptedRoot(root)) { root }
    }
    for (root in listOf(null, "", "settings", "OndaliraSetting", "mpvRxSetting", "preferences")) {
      check(!BackupPolicy.isAcceptedRoot(root)) { root.toString() }
    }
    check(BackupPolicy.isLegacyRoot("mpvRxSettings"))
    check(!BackupPolicy.isLegacyRoot("OndaliraSettings"))
  }

  @Test fun legacyFormat3BackupNeedsNoChecksum() {
    // Pre-rename format 3 backups (e.g. version 3.5.1) predate the checksum footer and
    // must still restore; current format 3 exports must present a verified checksum.
    check(BackupPolicy.checksumSatisfied("mpvRxSettings", 3, verified = false))
    check(BackupPolicy.checksumSatisfied("MPVRXSETTINGS", 3, verified = false))
    check(!BackupPolicy.checksumSatisfied("OndaliraSettings", 3, verified = false))
    check(BackupPolicy.checksumSatisfied("OndaliraSettings", 3, verified = true))
    check(BackupPolicy.checksumSatisfied("OndaliraSettings", 2, verified = false))
    check(BackupPolicy.checksumSatisfied("mpvRxSettings", 1, verified = false))
  }

  @Test fun rejectUnknownVersions() {
    check(BackupPolicy.schema(null, 2) == 1)
    check(BackupPolicy.schema("2", 2) == 2)
    for (version in listOf("0", "3", "new", "")) {
      check(runCatching { BackupPolicy.schema(version, 2) }.isFailure)
    }
  }
}
