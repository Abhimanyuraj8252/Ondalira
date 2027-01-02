// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Executes `lua-restricted` and `wasm` bundle entries through the in-app
 * interpreters ([PluginLuaRuntime] / [PluginWasmRuntime]) and converts the
 * outcome into the same [ParsedActionReturn] shape the JS sandbox produces,
 * so storage/settings/host-command mediation and permission checks in
 * [BundleActions] apply identically to every runtime.
 *
 * Lua: entry `onAction(ctx, action)` / `onPosition(positionMs)`, or a plain
 * chunk returning a string / table `{type=..., text=..., commands={...}}`.
 * `ondalira.command(op, argsTable)` queues a mediated host command.
 *
 * WASM: entry export `onAction` / `onPosition` / `main` / `run`. Host import
 * `ondalira.command(ptr, len)` reads a UTF-8 command name from guest memory
 * (optionally `op:offsetMs` / `op:positionMs` numeric suffix) and queues it;
 * `ondalira.position_ms() -> i64` and `ondalira.duration_ms() -> i64` expose
 * playback position. A numeric return is shown as the action text.
 */
internal object PluginRuntimeExec {

  suspend fun run(
    decoded: BundleActions.DecodedBundleAction,
    ctx: ActionScriptContext,
  ): ParsedActionReturn = withContext(Dispatchers.Default) {
    val source = decoded.playerAction.source.orEmpty()
    val commands = mutableListOf<PluginHostCommand>()
    fun queue(name: String, args: Map<String, Any?>) {
      require(commands.size < 64) { "Too many host commands" }
      commands += hostCommand(name, args)
    }
    val text: String = when (decoded.playerAction.operation) {
      "lua-restricted" -> {
        val outcome = PluginLuaRuntime.run(
          source = source,
          hostCommand = { name, args -> queue(name, args); true },
          context = mapOf(
            "positionMs" to ctx.positionMs,
            "durationMs" to ctx.durationMs,
            "title" to ctx.title,
            "profile" to ctx.profile,
            "storage" to ctx.storage,
          ),
          action = decoded.spec.id,
          positionMs = ctx.positionMs,
        )
        check(outcome.ok) { outcome.error ?: "Lua execution failed" }
        luaText(outcome.value, decoded.spec.title, commands)
      }
      "wasm" -> {
        val bytes = runCatching { java.util.Base64.getDecoder().decode(source) }
          .getOrElse { error("WASM entry is not valid base64") }
        var runtimeRef: PluginWasmRuntime? = null
        val host: WasmHostFunction = { module, name, args ->
          when {
            module == "ondalira" && name == "command" -> {
              val ptr = (args.getOrNull(0) as? WasmValue.I32)?.value ?: error("command(ptr,len) needs i32 ptr")
              val len = (args.getOrNull(1) as? WasmValue.I32)?.value ?: error("command(ptr,len) needs i32 len")
              val raw = runtimeRef?.readUtf8(ptr, len)?.getOrNull() ?: error("command name unreadable")
              val parts = raw.split(":", limit = 2)
              val num = parts.getOrNull(1)?.toLongOrNull()
              queue(parts[0], if (num != null) mapOf("offsetMs" to num, "positionMs" to num) else emptyMap())
              listOf(WasmValue.I32(1))
            }
            module == "ondalira" && name == "position_ms" -> listOf(WasmValue.I64(ctx.positionMs))
            module == "ondalira" && name == "duration_ms" -> listOf(WasmValue.I64(ctx.durationMs))
            else -> error("Unknown host import $module.$name")
          }
        }
        val runtime = when (val loaded = PluginWasmRuntime.load(bytes, host)) {
          is WasmResult.Success -> loaded.value
          is WasmResult.Failure -> error(loaded.error.message)
        }
        runtimeRef = runtime
        val result = when (val r = runtime.callEntry(listOf(WasmValue.I64(ctx.positionMs)))) {
          is WasmResult.Success -> r.value
          is WasmResult.Failure -> when (val r2 = runtime.callEntry()) {
            is WasmResult.Success -> r2.value
            is WasmResult.Failure -> error(r.error.message)
          }
        }
        val first = result.values.firstOrNull()
        val shown = when (first) {
          is WasmValue.I32 -> first.value.toString()
          is WasmValue.I64 -> first.value.toString()
          is WasmValue.F32 -> first.value.toString()
          is WasmValue.F64 -> first.value.toString()
          else -> decoded.spec.title
        }
        "${decoded.spec.title} · ${TimeScript.validateResult(shown.take(80).ifBlank { decoded.spec.title })}"
      }
      else -> error("Unsupported runtime ${decoded.playerAction.operation}")
    }
    ParsedActionReturn(writesBookmark = false, text = text, commands = commands)
  }

  private fun luaText(value: Any?, title: String, commands: MutableList<PluginHostCommand>): String {
    return when (value) {
      is String -> if (value.trimStart().startsWith("{")) {
        val parsed = TimeScript.parseActionReturnFull(value, title, canWriteBookmark = false)
        commands += parsed.commands
        parsed.text
      } else {
        "$title · ${TimeScript.validateResult(value.take(80))}"
      }
      is Map<*, *> -> {
        @Suppress("UNCHECKED_CAST")
        val map = value as Map<String, Any?>
        (map["commands"] as? List<*>)?.forEach { entry ->
          (entry as? Map<*, *>)?.let { cmd ->
            @Suppress("UNCHECKED_CAST")
            val c = cmd as Map<String, Any?>
            val op = c["op"]?.toString() ?: return@let
            commands += hostCommand(op, c)
          }
        }
        val text = map["text"]?.toString()?.take(80)?.ifBlank { null } ?: title
        "$title · ${TimeScript.validateResult(text)}"
      }
      null -> title
      else -> "$title · ${TimeScript.validateResult(value.toString().take(80))}"
    }
  }

  internal fun hostCommand(name: String, args: Map<String, Any?>): PluginHostCommand {
    fun long(key: String): Long? = (args[key] as? Number)?.toLong()
    fun int(key: String): Int? = (args[key] as? Number)?.toInt()
    fun str(key: String): String? = args[key]?.toString()
    return PluginHostCommand(
      op = name,
      positionMs = long("positionMs"),
      offsetMs = long("offsetMs"),
      speed = (args["speed"] as? Number)?.toDouble(),
      uri = str("uri"),
      title = str("title"),
      next = args["next"] == true,
      index = int("index"),
      fromIndex = int("fromIndex"),
      toIndex = int("toIndex"),
      url = str("url"),
      fileName = str("fileName"),
      content = str("content"),
      mimeType = str("mimeType"),
      trackId = int("trackId"),
      newName = str("newName"),
      destinationPath = str("destinationPath"),
      accent = str("accent"),
      surface = str("surface"),
      toolId = str("toolId"),
      method = str("method"),
      body = str("body"),
    )
  }
}
