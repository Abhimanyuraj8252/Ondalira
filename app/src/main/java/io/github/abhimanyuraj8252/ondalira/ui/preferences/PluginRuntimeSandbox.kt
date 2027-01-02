// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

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
      RuntimeCompatEntry("recipe-json", "Visual Recipe (JSON)", "Active", true, "Runs authorized chapter/bookmark recipes (1–4 actions) in Chapters."),
      RuntimeCompatEntry("js-module", "JS Module (.mjs)", "Bounded (Sandbox)", true, "Isolated AndroidX JavaScriptSandbox supporting onPosition(positionMs) & onAction(ctx, action); 32 MiB heap, 750 ms budget, no ambient network/FS (network only via the mediated allowedDomains-gated network.request command). No fixed script/package size cap."),
      RuntimeCompatEntry("theme-json", "Theme Tokens (JSON)", "Applies Live", true, "Declarative accent/surface colors (ui.theme only, no actions). Executes no code; enabling applies the colors live, disabling restores the stock theme."),
      RuntimeCompatEntry("lua-restricted", "Lua Restricted SDK", "Bounded (Interpreter)", true, "Runs in the in-app restricted Lua interpreter: onAction(ctx, action) / onPosition(positionMs), ondalira.command bridge, fuel-bounded, no os/io/require. Legacy mpv Lua remains the separate trusted Developer zone."),
      RuntimeCompatEntry("wasm", "WebAssembly (.wasm)", "Bounded (Interpreter)", true, "Runs in the in-app metered WASM interpreter: onAction/onPosition/main/run exports, ondalira.command/position_ms host imports, fuel and memory caps. SIMD/GC/atomics not supported."),
      RuntimeCompatEntry("aidl-companion", "Android Companion APK", "Contract Only", false, "External signed companion APK contract; never loads DEX into player."),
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
    // No fixed script size cap; only dangerous host-escape patterns are rejected.
    return SandboxScanResult(allowed = findings.isEmpty(), findings = findings)
  }

  fun compatFor(runtime: String): RuntimeCompatEntry? =
    compatibilityMatrix.firstOrNull { it.runtime.equals(runtime, ignoreCase = true) }
}
