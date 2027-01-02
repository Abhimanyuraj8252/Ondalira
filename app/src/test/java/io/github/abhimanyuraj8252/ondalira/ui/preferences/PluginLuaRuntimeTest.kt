// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginLuaRuntimeTest {

  private fun runOk(
    source: String,
    hostCommand: ((String, Map<String, Any?>) -> Any?)? = null,
    limits: PluginLuaRuntime.Limits = PluginLuaRuntime.Limits(),
    context: Map<String, Any?> = emptyMap(),
    action: String? = null,
    positionMs: Long? = null,
  ): PluginLuaRuntime.Outcome {
    val outcome = PluginLuaRuntime.run(source, hostCommand, limits, context, action, positionMs)
    assertTrue("expected ok, got error: ${outcome.error}", outcome.ok)
    assertNull(outcome.error)
    return outcome
  }

  @Test
  fun arithmeticAndPrecedence() {
    assertEquals(14L, runOk("return 2 + 3 * 4").value)
    assertEquals(20L, runOk("return (2 + 3) * 4").value)
    assertEquals(-4L, runOk("return -2^2").value)
    assertEquals(512L, runOk("return 2^3^2").value)
    assertEquals(3L, runOk("return 7 // 2").value)
    assertEquals(1L, runOk("return -7 % 4").value) // Lua modulo takes divisor's sign
    assertEquals(2.5, runOk("return 5 / 2").value)
    assertEquals(11L, runOk("return '10' + 1").value) // numeric-string coercion
    assertEquals(0xF0L, runOk("return 0xF0").value)
  }

  @Test
  fun stringsConcatAndComparison() {
    assertEquals("hello world", runOk("return 'hello' .. ' ' .. 'world'").value)
    assertEquals("n=42", runOk("return 'n=' .. 42").value)
    assertEquals("a1b", runOk("return 'a' .. 1 .. 'b'").value)
    assertEquals(true, runOk("return 'abc' < 'abd' and 3 >= 3 and 1 ~= 2").value)
    assertEquals("line\nbreak\ttab", runOk("""return "line\nbreak\ttab"""").value)
    assertEquals("long\nstring", runOk("return [[long\nstring]]").value)
    assertEquals(5L, runOk("return #'hello'").value)
  }

  @Test
  fun localsGlobalsAndScope() {
    val outcome =
      runOk(
        """
        local x = 1
        do local x = 2 end
        y = 10
        local a, b = 3, 4
        a, b = b, a
        return x + y + a * 100 + b
        """
      )
    assertEquals(1L + 10 + 400 + 3, outcome.value)
    assertEquals(true, runOk("return undefinedGlobal == nil").value)
  }

  @Test
  fun tablesArrayAndMap() {
    val outcome =
      runOk(
        """
        local t = {10, 20, 30, name = "ondalira", [100] = "far"}
        t.extra = true
        t[2] = 99
        return #t, t[2], t.name, t[100], t.extra, t.missing
        """
      )
    // Multiple returns: only the first is the outcome value.
    assertEquals(3L, outcome.value)
    assertEquals(
      listOf(10L, 20L, 30L),
      runOk("return {10, 20, 30}").value,
    )
    assertEquals(
      mapOf("name" to "ondalira", "count" to 2L),
      runOk("return {name = 'ondalira', count = 2}").value,
    )
    assertEquals(
      mapOf("1" to "a", "key" to "b"),
      runOk("return {'a', key = 'b'}").value,
    )
  }

  @Test
  fun functionsClosuresAndRecursion() {
    val outcome =
      runOk(
        """
        local function fib(n)
          if n < 2 then return n end
          return fib(n - 1) + fib(n - 2)
        end
        local function counter()
          local n = 0
          return function() n = n + 1 return n end
        end
        local c = counter()
        c() c()
        return fib(15) + c()
        """
      )
    assertEquals(610L + 3, outcome.value)
  }

  @Test
  fun varargsAndMultipleReturns() {
    val outcome =
      runOk(
        """
        local function sum(...)
          local total = 0
          for _, v in ipairs({...}) do total = total + v end
          return total, select('#', ...)
        end
        local total, count = sum(1, 2, 3, 4)
        return total * 10 + count
        """
      )
    assertEquals(104L, outcome.value)
  }

  @Test
  fun methodsAndSelf() {
    val outcome =
      runOk(
        """
        local player = {position = 100}
        function player:advance(ms) self.position = self.position + ms return self.position end
        return player:advance(50)
        """
      )
    assertEquals(150L, outcome.value)
  }

  @Test
  fun controlFlow() {
    val outcome =
      runOk(
        """
        local total = 0
        for i = 1, 10 do
          if i % 2 == 0 then total = total + i end
        end
        local n = 0
        while n < 5 do n = n + 1 end
        repeat n = n - 1 until n == 0
        for i = 10, 1, -3 do total = total + 1 end
        if total > 100 then return -1
        elseif total == 34 then return total
        else return 0 end
        """
      )
    assertEquals(34L, outcome.value)
  }

  @Test
  fun breakAndGenericFor() {
    val outcome =
      runOk(
        """
        local t = {a = 1, b = 2, c = 3}
        local sum = 0
        for k, v in pairs(t) do sum = sum + v end
        local seen = {}
        for i, v in ipairs({5, 6, 7, 8}) do
          if v == 7 then break end
          seen[#seen + 1] = v
        end
        return sum * 100 + #seen * 10 + seen[2]
        """
      )
    assertEquals(600L + 20 + 6, outcome.value)
  }

  @Test
  fun logicOperatorsReturnOperands() {
    assertEquals("fallback", runOk("return nil or 'fallback'").value)
    assertEquals(false, runOk("return false and 'never'").value)
    assertEquals(true, runOk("return not nil").value)
    assertEquals(false, runOk("return not 0").value) // 0 is truthy in Lua
    assertEquals("yes", runOk("return 1 < 2 and 'yes' or 'no'").value)
  }

  @Test
  fun stringLibrary() {
    assertEquals("HELLO", runOk("return string.upper('hello')").value)
    assertEquals("hello", runOk("return ('HELLO'):lower()").value)
    assertEquals("ell", runOk("return string.sub('hello', 2, 4)").value)
    assertEquals("llo", runOk("return string.sub('hello', -3)").value)
    assertEquals("ababab", runOk("return string.rep('ab', 3)").value)
    assertEquals("a-a-a", runOk("return string.rep('a', 3, '-')").value)
    assertEquals(5L, runOk("return string.len('hello')").value)
    val find = runOk("local a, b = string.find('hello world', 'wor') return a * 10 + b")
    assertEquals(79L, find.value)
    assertNull(runOk("return string.find('hello', 'z')").value)
    assertEquals("x=42 y=1.50 s=hi %", runOk("return string.format('x=%d y=%.2f s=%s %%', 42, 1.5, 'hi')").value)
    assertEquals("ff", runOk("return string.format('%x', 255)").value)
    assertEquals("cba", runOk("return string.reverse('abc')").value)
  }

  @Test
  fun mathAndTableLibraries() {
    assertEquals(3L, runOk("return math.floor(3.7)").value)
    assertEquals(4L, runOk("return math.ceil(3.2)").value)
    assertEquals(9L, runOk("return math.max(1, 9, 4)").value)
    assertEquals(4L, runOk("return math.sqrt(16)").value) // integral numbers convert to Long
    val outcome =
      runOk(
        """
        local t = {3, 1, 2}
        table.insert(t, 4)
        table.insert(t, 1, 0)
        table.sort(t)
        local removed = table.remove(t)
        return table.concat(t, ',') .. '|' .. removed
        """
      )
    assertEquals("0,1,2,3|4", outcome.value)
    assertEquals(
      "3,2,1",
      runOk("local t = {1, 2, 3} table.sort(t, function(a, b) return a > b end) return table.concat(t, ',')").value,
    )
    assertEquals(60L, runOk("local a, b, c = table.unpack({10, 20, 30}) return a + b + c").value)
  }

  @Test
  fun conversionsAndPrintCapture() {
    val outcome =
      runOk(
        """
        print("hello", 42, true, nil)
        ondalira.log("from plugin")
        return tostring(1.5) .. '|' .. type({}) .. '|' .. type(print) .. '|' .. tonumber('0x10')
        """
      )
    assertEquals("1.5|table|function|16", outcome.value)
    assertEquals(listOf("hello\t42\ttrue\tnil", "from plugin"), outcome.logs)
    assertFalse(outcome.outputTruncated)
  }

  @Test
  fun hostCommandBridge() {
    var seenName: String? = null
    var seenArgs: Map<String, Any?>? = null
    val outcome =
      runOk(
        """
        local result = ondalira.command("player.seek", {positionMs = 5000, tags = {"a", "b"}})
        return result
        """,
        hostCommand = { name, args ->
          seenName = name
          seenArgs = args
          mapOf("ok" to true, "positionMs" to 5000)
        },
      )
    assertEquals("player.seek", seenName)
    assertEquals(5000L, seenArgs?.get("positionMs"))
    assertEquals(listOf("a", "b"), seenArgs?.get("tags"))
    assertEquals(mapOf("ok" to true, "positionMs" to 5000L), outcome.value)
  }

  @Test
  fun hostCommandErrorsAreLuaErrors() {
    val noHandler = PluginLuaRuntime.run("return ondalira.command('x', {})")
    assertFalse(noHandler.ok)
    assertTrue(noHandler.error!!.contains("no host command handler"))

    val outcome =
      runOk(
        """
        local ok, err = pcall(function() return ondalira.command("boom", {}) end)
        return tostring(ok) .. '|' .. err
        """,
        hostCommand = { _, _ -> throw IllegalStateException("host exploded") },
      )
    assertEquals("false|host command 'boom' failed: host exploded", outcome.value)
  }

  @Test
  fun onActionEntryConvention() {
    val outcome =
      runOk(
        """
        local loaded = true
        function onAction(ctx, action)
          return ctx.title .. ':' .. action .. ':' .. tostring(loaded)
        end
        """,
        context = mapOf("title" to "Song"),
        action = "play",
      )
    assertEquals("Song:play:true", outcome.value)
  }

  @Test
  fun onPositionEntryConvention() {
    val outcome =
      runOk(
        "function onPosition(ms) return ms * 2 end",
        positionMs = 1500,
      )
    assertEquals(3000L, outcome.value)
  }

  @Test
  fun missingEntryHandlerIsStructuredError() {
    val outcome = PluginLuaRuntime.run("local x = 1", action = "play")
    assertFalse(outcome.ok)
    assertTrue(outcome.error!!.contains("onAction"))
    val positionOutcome = PluginLuaRuntime.run("local x = 1", positionMs = 10)
    assertFalse(positionOutcome.ok)
    assertTrue(positionOutcome.error!!.contains("onPosition"))
  }

  @Test
  fun sandboxHasNoOsIoOrRequire() {
    val outcome =
      runOk(
        "return tostring(os) .. '|' .. tostring(io) .. '|' .. tostring(require) .. '|' .. " +
          "tostring(loadfile) .. '|' .. tostring(load) .. '|' .. tostring(dofile)"
      )
    assertEquals("nil|nil|nil|nil|nil|nil", outcome.value)
    val callOs = PluginLuaRuntime.run("os.execute('rm -rf /')")
    assertFalse(callOs.ok)
    assertTrue(callOs.error!!.contains("attempt to index"))
  }

  @Test
  fun fuelBudgetStopsInfiniteLoop() {
    val outcome =
      PluginLuaRuntime.run(
        "while true do end",
        limits = PluginLuaRuntime.Limits(fuel = 5_000),
      )
    assertFalse(outcome.ok)
    assertTrue(outcome.error!!.contains("step budget exceeded"))
    assertTrue(outcome.stepsUsed > 5_000)
  }

  @Test
  fun fuelExhaustionIsNotCatchableByPcall() {
    val outcome =
      PluginLuaRuntime.run(
        "while true do pcall(function() while true do end end) end",
        limits = PluginLuaRuntime.Limits(fuel = 5_000),
      )
    assertFalse(outcome.ok)
    assertTrue(outcome.error!!.contains("step budget exceeded"))
  }

  @Test
  fun recursionDepthCap() {
    val outcome =
      PluginLuaRuntime.run(
        "local function f() return f() end return f()",
        limits = PluginLuaRuntime.Limits(maxCallDepth = 16),
      )
    assertFalse(outcome.ok)
    assertTrue(outcome.error!!.contains("call depth limit"))
  }

  @Test
  fun stringAndTableCaps() {
    val stringOutcome =
      PluginLuaRuntime.run(
        "return string.rep('x', 100000)",
        limits = PluginLuaRuntime.Limits(maxStringLength = 1_000),
      )
    assertFalse(stringOutcome.ok)
    assertTrue(stringOutcome.error!!.contains("string size limit"))

    val concatOutcome =
      PluginLuaRuntime.run(
        "local s = 'x' for i = 1, 30 do s = s .. s end return s",
        limits = PluginLuaRuntime.Limits(maxStringLength = 1_000),
      )
    assertFalse(concatOutcome.ok)
    assertTrue(concatOutcome.error!!.contains("string size limit"))

    val tableOutcome =
      PluginLuaRuntime.run(
        "local t = {} for i = 1, 100 do t[i] = i end return #t",
        limits = PluginLuaRuntime.Limits(maxTableSize = 16),
      )
    assertFalse(tableOutcome.ok)
    assertTrue(tableOutcome.error!!.contains("table size limit"))
  }

  @Test
  fun syntaxAndRuntimeErrorsAreStructured() {
    val syntax = PluginLuaRuntime.run("local x = \nreturn x")
    assertFalse(syntax.ok)
    assertNotNull(syntax.error)
    assertNotNull(syntax.errorLine)

    val runtime = PluginLuaRuntime.run("local t = nil\nreturn t.field")
    assertFalse(runtime.ok)
    assertTrue(runtime.error!!.contains("attempt to index"))
    assertEquals(2, runtime.errorLine)

    val raised = PluginLuaRuntime.run("error('custom failure')")
    assertFalse(raised.ok)
    assertEquals("custom failure", raised.error)

    assertNull(PluginLuaRuntime.check("local x = 1 return x"))
    assertNotNull(PluginLuaRuntime.check("if true then"))
  }

  @Test
  fun pcallCatchesErrors() {
    val outcome =
      runOk(
        """
        local ok, err = pcall(function() error("nope") end)
        local ok2, value = pcall(function(a) return a * 2 end, 21)
        return tostring(ok) .. '|' .. err .. '|' .. tostring(ok2) .. '|' .. value
        """
      )
    assertEquals("false|nope|true|42", outcome.value)
  }

  @Test
  fun commentsAndLongBrackets() {
    val outcome =
      runOk(
        """
        -- line comment
        --[[
          block comment
        ]]
        local s = [==[contains ]] inside]==]
        return s
        """
      )
    assertEquals("contains ]] inside", outcome.value)
  }

  @Test
  fun outputLineCapTruncates() {
    val outcome =
      runOk(
        "for i = 1, 10 do print(i) end",
        limits = PluginLuaRuntime.Limits(maxOutputLines = 3),
      )
    assertEquals(listOf("1", "2", "3"), outcome.logs)
    assertTrue(outcome.outputTruncated)
  }
}
