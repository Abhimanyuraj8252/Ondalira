// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

data class RuntimeCompatEntry(
  val runtime: String,
  val label: String,
  val executionStatus: String,
  val isolatedInApp: Boolean,
  val note: String,
)

data class SandboxScanResult(
  val allowed: Boolean,
  val findings: List<String>,
)

object PluginRuntimeSandbox {
  val compatibilityMatrix: List<RuntimeCompatEntry> =
    listOf(
      RuntimeCompatEntry("recipe-json", "Visual Recipe (JSON)", "Active", true, "Runs authorized chapter/bookmark recipes in Chapters."),
      RuntimeCompatEntry("js-module", "JS / TS Module (.mjs)", "Bounded", true, "Constrained onPosition/action host; Node/DOM/reflection blocked."),
      RuntimeCompatEntry("theme-json", "Theme Tokens (JSON)", "Import/Validate", true, "Schema-validated semantic colors & layout presets."),
      RuntimeCompatEntry("lua-restricted", "Lua Restricted SDK", "Legacy / Separate", false, "Static-checked on import; host mpv Lua lives in Developer trust zone."),
      RuntimeCompatEntry("wasm", "WebAssembly (.wasm)", "Preview Contract", false, "Manifest validated; requires companion/runtime build for live execution."),
      RuntimeCompatEntry("aidl-companion", "Android Companion APK", "Contract Only", false, "Separate APK signed & paired externally; never loads DEX into player."),
    )

  private val forbiddenJsPatterns =
    listOf(
      Regex("""\beval\s*\("""),
      Regex("""\bnew\s+Function\s*\("""),
      Regex("""\brequire\s*\(\s*['"](child_process|fs|net|os|vm|http|https)['"]\s*\)"""),
      Regex("""\bprocess\s*\.\s*(env|exit|binding)"""),
      Regex("""\bjava\.lang\.Runtime\b"""),
      Regex("""\bProcessBuilder\b"""),
      Regex("""\bClass\.forName\b"""),
    )

  private val forbiddenLuaPatterns =
    listOf(
      Regex("""\bos\.execute\s*\("""),
      Regex("""\bio\.popen\s*\("""),
      Regex("""\bloadfile\s*\("""),
      Regex("""\bdofile\s*\("""),
      Regex("""\brequire\s*\(\s*['"]ffi['"]\s*\)"""),
      Regex("""\bpackage\.loadlib\s*\("""),
      Regex("""\bdebug\.setmetatable\s*\("""),
    )

  /** Static safety scan rejecting dangerous host escapes prior to enablement. */
  fun scanSource(runtime: String, source: String): SandboxScanResult {
    val findings = mutableListOf<String>()
    val patterns =
      when (runtime.lowercase()) {
        "js-module", "javascript", "mjs" -> forbiddenJsPatterns
        "lua-restricted", "lua" -> forbiddenLuaPatterns
        else -> emptyList()
      }
    for (regex in patterns) {
      val hit = regex.find(source)
      if (hit != null) findings += "Blocked call: ${hit.value.trim()}"
    }
    if (source.encodeToByteArray().size > PluginPlatformV2.MAX_SCRIPT_BYTES) {
      findings += "Script exceeds ${PluginPlatformV2.MAX_SCRIPT_BYTES / 1024} KiB limit"
    }
    return SandboxScanResult(allowed = findings.isEmpty(), findings = findings)
  }

  fun compatFor(runtime: String): RuntimeCompatEntry? =
    compatibilityMatrix.firstOrNull { it.runtime.equals(runtime, ignoreCase = true) }
}
