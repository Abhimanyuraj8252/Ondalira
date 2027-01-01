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

  @Test fun rejectUnknownVersions() {
    check(BackupPolicy.schema(null, 2) == 1)
    check(BackupPolicy.schema("2", 2) == 2)
    for (version in listOf("0", "3", "new", "")) {
      check(runCatching { BackupPolicy.schema(version, 2) }.isFailure)
    }
  }
}
