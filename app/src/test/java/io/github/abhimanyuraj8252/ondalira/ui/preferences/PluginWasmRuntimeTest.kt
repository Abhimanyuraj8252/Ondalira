// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Modules are hand-assembled with the tiny builder below so the tests prove
 * the interpreter against real binary encoding, not a fixture blob.
 */
class PluginWasmRuntimeTest {

  // --- minimal WASM assembler -------------------------------------------------
  private fun b(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

  private fun cat(vararg parts: ByteArray): ByteArray =
    parts.fold(ByteArray(0)) { acc, part -> acc + part }

  private fun uleb(value: Int): ByteArray {
    var remaining = value
    val out = mutableListOf<Byte>()
    do {
      var byte = remaining and 0x7F
      remaining = remaining ushr 7
      if (remaining != 0) byte = byte or 0x80
      out += byte.toByte()
    } while (remaining != 0)
    return out.toByteArray()
  }

  private fun sleb(value: Int): ByteArray {
    var remaining = value
    val out = mutableListOf<Byte>()
    while (true) {
      var byte = remaining and 0x7F
      remaining = remaining shr 7
      val signBitSet = byte and 0x40 != 0
      if ((remaining == 0 && !signBitSet) || (remaining == -1 && signBitSet)) {
        out += byte.toByte()
        return out.toByteArray()
      }
      byte = byte or 0x80
      out += byte.toByte()
    }
  }

  private fun vec(items: List<ByteArray>): ByteArray =
    cat(uleb(items.size), *items.toTypedArray())

  private fun section(id: Int, payload: ByteArray): ByteArray =
    cat(b(id), uleb(payload.size), payload)

  private fun name(text: String): ByteArray {
    val bytes = text.encodeToByteArray()
    return cat(uleb(bytes.size), bytes)
  }

  private fun module(vararg sections: ByteArray): ByteArray =
    cat(b(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00), *sections)

  private fun funcType(params: List<Int>, results: List<Int>): ByteArray =
    cat(b(0x60), uleb(params.size), b(*params.toIntArray()), uleb(results.size), b(*results.toIntArray()))

  private fun export(exportName: String, kind: Int, index: Int): ByteArray =
    cat(name(exportName), b(kind), uleb(index))

  /** [locals] are (run-length, value-type) pairs; [body] excludes the final end. */
  private fun codeEntry(locals: List<Pair<Int, Int>>, body: ByteArray): ByteArray {
    val localDecls = vec(locals.map { (count, type) -> cat(uleb(count), b(type)) })
    val full = cat(localDecls, body, b(0x0B))
    return cat(uleb(full.size), full)
  }

  private fun i32Const(value: Int): ByteArray = cat(b(0x41), sleb(value))

  private fun i64Const(value: Int): ByteArray = cat(b(0x42), sleb(value))

  private fun f64Const(value: Double): ByteArray {
    val bits = value.toRawBits()
    return cat(b(0x44), ByteArray(8) { (bits ushr (8 * it)).toByte() })
  }

  private fun dataSegment(offset: Int, bytes: ByteArray): ByteArray =
    cat(b(0x00), i32Const(offset), b(0x0B), uleb(bytes.size), bytes)

  private fun <T> success(result: WasmResult<T>): T = when (result) {
    is WasmResult.Success -> result.value
    is WasmResult.Failure -> fail("expected success, got ${result.error}").let { error("unreachable") }
  }

  private fun failureKind(result: WasmResult<*>): WasmErrorKind = when (result) {
    is WasmResult.Success -> fail("expected failure, got ${result.value}").let { error("unreachable") }
    is WasmResult.Failure -> result.error.kind
  }

  private fun i32Result(result: WasmResult<WasmExecutionResult>): Int =
    (success(result).values.single() as WasmValue.I32).value

  private companion object {
    const val I32 = 0x7F
    const val I64 = 0x7E
    const val F64 = 0x7C
  }

  // --- tests -------------------------------------------------------------------

  @Test
  fun arithmeticAndParameters() {
    val bytes = module(
      section(1, vec(listOf(funcType(emptyList(), listOf(I32)), funcType(listOf(I32, I32), listOf(I32))))),
      section(3, vec(listOf(uleb(0), uleb(1)))),
      section(7, vec(listOf(export("main", 0, 0), export("mul", 0, 1)))),
      section(
        10,
        vec(
          listOf(
            // main: i32.const 40; i32.const 2; i32.add
            codeEntry(emptyList(), cat(i32Const(40), i32Const(2), b(0x6A))),
            // mul: local.get 0; local.get 1; i32.mul
            codeEntry(emptyList(), b(0x20, 0x00, 0x20, 0x01, 0x6C)),
          ),
        ),
      ),
    )
    val runtime = success(PluginWasmRuntime.load(bytes))
    assertEquals(setOf("main", "mul"), runtime.exportNames)
    val entry = success(runtime.callEntry())
    assertEquals("main", entry.entry)
    assertEquals(42, (entry.values.single() as WasmValue.I32).value)
    assertTrue(entry.fuelUsed > 0)
    assertEquals(42, i32Result(runtime.call("mul", listOf(WasmValue.I32(6), WasmValue.I32(7)))))
    assertEquals(
      WasmErrorKind.TYPE_MISMATCH,
      failureKind(runtime.call("mul", listOf(WasmValue.I32(6)))),
    )
    assertEquals(WasmErrorKind.MISSING_EXPORT, failureKind(runtime.call("nope")))
  }

  @Test
  fun loopSumOneToHundred() {
    // locals: 0 = i, 1 = sum
    val body = cat(
      i32Const(1), b(0x21, 0x00), // i = 1
      b(0x02, 0x40), // block
      b(0x03, 0x40), //   loop
      b(0x20, 0x00), i32Const(100), b(0x4A), //     i > 100
      b(0x0D, 0x01), //     br_if block
      b(0x20, 0x01, 0x20, 0x00, 0x6A, 0x21, 0x01), // sum += i
      b(0x20, 0x00), i32Const(1), b(0x6A, 0x21, 0x00), // i += 1
      b(0x0C, 0x00), //     br loop
      b(0x0B), //   end loop
      b(0x0B), // end block
      b(0x20, 0x01), // sum
    )
    val bytes = module(
      section(1, vec(listOf(funcType(emptyList(), listOf(I32))))),
      section(3, vec(listOf(uleb(0)))),
      section(7, vec(listOf(export("run", 0, 0)))),
      section(10, vec(listOf(codeEntry(listOf(2 to I32), body)))),
    )
    assertEquals(5050, i32Result(PluginWasmRuntime.run(bytes)))
  }

  @Test
  fun memoryStoreLoadDataSegmentAndBounds() {
    val main = cat(
      i32Const(0), i32Const(0x12345678), b(0x36, 0x00, 0x00), // i32.store at 0
      i32Const(0), b(0x2D, 0x00, 0x01), // i32.load8_u offset=1 -> 0x56
      i32Const(16), b(0x2D, 0x00, 0x00), // i32.load8_u at 16 -> 'O'
      b(0x6A), // add
    )
    val oob = cat(i32Const(65536), b(0x28, 0x00, 0x00)) // i32.load past one page
    val grow = cat(i32Const(100), b(0x40, 0x00)) // memory.grow 100 pages
    val bytes = module(
      section(1, vec(listOf(funcType(emptyList(), listOf(I32))))),
      section(3, vec(listOf(uleb(0), uleb(0), uleb(0)))),
      section(5, vec(listOf(cat(b(0x00), uleb(1))))), // memory: min 1 page
      section(
        7,
        vec(
          listOf(
            export("main", 0, 0), export("oob", 0, 1), export("grow", 0, 2),
            export("memory", 2, 0),
          ),
        ),
      ),
      section(
        10,
        vec(
          listOf(
            codeEntry(emptyList(), main),
            codeEntry(emptyList(), oob),
            codeEntry(emptyList(), grow),
          ),
        ),
      ),
      section(11, vec(listOf(dataSegment(16, "Ondalira".encodeToByteArray())))),
    )
    val runtime = success(PluginWasmRuntime.load(bytes))
    assertEquals(0x56 + 'O'.code, i32Result(runtime.callEntry()))
    assertEquals(1, runtime.memoryPages)
    assertEquals("Ondalira", success(runtime.readUtf8(16, 8)))
    assertEquals(WasmErrorKind.TRAP, failureKind(runtime.call("oob")))
    // Default cap is 16 pages, so growing by 100 must fail in-band with -1.
    assertEquals(-1, i32Result(runtime.call("grow")))
    assertEquals(1, runtime.memoryPages)
    assertEquals(WasmErrorKind.TRAP, failureKind(runtime.readMemory(65530, 16)))
  }

  @Test
  fun hostImportCommandCallback() {
    val bytes = module(
      section(
        1,
        vec(
          listOf(
            funcType(listOf(I32, I32), listOf(I32)), // host command(ptr, len) -> i32
            funcType(emptyList(), listOf(I32)),
          ),
        ),
      ),
      section(
        2,
        vec(listOf(cat(name("ondalira"), name("command"), b(0x00), uleb(0)))),
      ),
      section(3, vec(listOf(uleb(1)))),
      section(5, vec(listOf(cat(b(0x00), uleb(1))))),
      section(7, vec(listOf(export("onAction", 0, 1)))),
      section(
        10,
        vec(
          listOf(
            // onAction: i32.const 0; i32.const 4; call 0 (ondalira.command)
            codeEntry(emptyList(), cat(i32Const(0), i32Const(4), b(0x10, 0x00))),
          ),
        ),
      ),
      section(11, vec(listOf(dataSegment(0, "play".encodeToByteArray())))),
    )

    // No host callback: the import cannot be satisfied.
    assertEquals(WasmErrorKind.MISSING_IMPORT, failureKind(PluginWasmRuntime.load(bytes)))

    lateinit var runtime: PluginWasmRuntime
    var seenModule: String? = null
    var seenName: String? = null
    var seenCommand: String? = null
    val host: WasmHostFunction = { moduleName, fieldName, args ->
      seenModule = moduleName
      seenName = fieldName
      val ptr = (args[0] as WasmValue.I32).value
      val len = (args[1] as WasmValue.I32).value
      seenCommand = success(runtime.readUtf8(ptr, len))
      listOf(WasmValue.I32(7))
    }
    runtime = success(PluginWasmRuntime.load(bytes, host))
    assertEquals(7, i32Result(runtime.callEntry()))
    assertEquals("ondalira", seenModule)
    assertEquals("command", seenName)
    assertEquals("play", seenCommand)

    // A host returning the wrong shape is a structured HOST_ERROR, not a crash.
    val badHost: WasmHostFunction = { _, _, _ -> emptyList() }
    val badRuntime = success(PluginWasmRuntime.load(bytes, badHost))
    assertEquals(WasmErrorKind.HOST_ERROR, failureKind(badRuntime.callEntry()))
  }

  @Test
  fun fuelBudgetTrapsInfiniteLoop() {
    val bytes = module(
      section(1, vec(listOf(funcType(emptyList(), emptyList())))),
      section(3, vec(listOf(uleb(0)))),
      section(7, vec(listOf(export("main", 0, 0)))),
      // main: loop; br 0; end
      section(10, vec(listOf(codeEntry(emptyList(), b(0x03, 0x40, 0x0C, 0x00, 0x0B))))),
    )
    val result = PluginWasmRuntime.run(bytes, limits = WasmLimits(fuel = 1_000))
    assertEquals(WasmErrorKind.FUEL_EXHAUSTED, failureKind(result))
  }

  @Test
  fun ifElseCallIndirectAndFloat() {
    val main = cat(
      i32Const(1),
      b(0x04, I32), // if (result i32)
      i32Const(41), i32Const(0), b(0x11, 0x01, 0x00), // call_indirect type 1, table 0
      b(0x05), // else
      i32Const(0),
      b(0x0B), // end
    )
    val inc = cat(b(0x20, 0x00), i32Const(1), b(0x6A))
    val approx = cat(f64Const(1.5), f64Const(2.25), b(0xA0)) // f64.add
    val bytes = module(
      section(
        1,
        vec(
          listOf(
            funcType(emptyList(), listOf(I32)),
            funcType(listOf(I32), listOf(I32)),
            funcType(emptyList(), listOf(F64)),
          ),
        ),
      ),
      section(3, vec(listOf(uleb(0), uleb(1), uleb(2)))),
      section(4, vec(listOf(cat(b(0x70, 0x00), uleb(1))))), // table: 1 funcref
      section(7, vec(listOf(export("main", 0, 0), export("approx", 0, 2)))),
      // element segment: table[0] = func 1 (inc)
      section(9, vec(listOf(cat(b(0x00), i32Const(0), b(0x0B), vec(listOf(uleb(1))))))),
      section(
        10,
        vec(
          listOf(
            codeEntry(emptyList(), main),
            codeEntry(emptyList(), inc),
            codeEntry(emptyList(), approx),
          ),
        ),
      ),
    )
    val runtime = success(PluginWasmRuntime.load(bytes))
    assertEquals(42, i32Result(runtime.callEntry()))
    val approxResult = success(runtime.call("approx"))
    assertEquals(3.75, (approxResult.values.single() as WasmValue.F64).value, 0.0)
  }

  @Test
  fun globalsPersistAcrossCallsAndOnPositionEntry() {
    val counter = cat(
      b(0x23, 0x00), i32Const(5), b(0x6A), // global.get 0; +5
      b(0x24, 0x00), // global.set 0
      b(0x23, 0x00), // global.get 0
    )
    val bytes = module(
      section(1, vec(listOf(funcType(emptyList(), listOf(I32))))),
      section(3, vec(listOf(uleb(0)))),
      // global: mutable i32 = 10
      section(6, vec(listOf(cat(b(I32, 0x01), i32Const(10), b(0x0B))))),
      section(7, vec(listOf(export("main", 0, 0)))),
      section(10, vec(listOf(codeEntry(emptyList(), counter)))),
    )
    val runtime = success(PluginWasmRuntime.load(bytes))
    assertEquals(15, i32Result(runtime.callEntry()))
    assertEquals(20, i32Result(runtime.callEntry()))

    // onPosition(positionMs: i64) -> i32, resolved by callEntry.
    val onPosition = module(
      section(1, vec(listOf(funcType(listOf(I64), listOf(I32))))),
      section(3, vec(listOf(uleb(0)))),
      section(7, vec(listOf(export("onPosition", 0, 0)))),
      // local.get 0; i64.const 0; i64.gt_s
      section(10, vec(listOf(codeEntry(emptyList(), cat(b(0x20, 0x00), i64Const(0), b(0x55)))))),
    )
    assertEquals(
      1,
      i32Result(PluginWasmRuntime.run(onPosition, listOf(WasmValue.I64(5_000)))),
    )
  }

  @Test
  fun invalidModulesAndTrapsAreStructured() {
    assertEquals(
      WasmErrorKind.INVALID_MODULE,
      failureKind(PluginWasmRuntime.load("not wasm at all".encodeToByteArray())),
    )
    assertEquals(
      WasmErrorKind.INVALID_MODULE,
      failureKind(PluginWasmRuntime.load(b(0x00, 0x61, 0x73, 0x6D))),
    )
    // Division by zero traps instead of throwing.
    val divZero = module(
      section(1, vec(listOf(funcType(emptyList(), listOf(I32))))),
      section(3, vec(listOf(uleb(0)))),
      section(7, vec(listOf(export("main", 0, 0)))),
      section(10, vec(listOf(codeEntry(emptyList(), cat(i32Const(1), i32Const(0), b(0x6D)))))),
    )
    assertEquals(WasmErrorKind.TRAP, failureKind(PluginWasmRuntime.run(divZero)))
    // No entry point exported.
    val noEntry = module(
      section(1, vec(listOf(funcType(emptyList(), emptyList())))),
      section(3, vec(listOf(uleb(0)))),
      section(7, vec(listOf(export("helper", 0, 0)))),
      section(10, vec(listOf(codeEntry(emptyList(), b(0x01))))), // nop
    )
    assertEquals(WasmErrorKind.MISSING_EXPORT, failureKind(PluginWasmRuntime.run(noEntry)))
    // Declared memory above the cap is refused at load.
    val hugeMemory = module(
      section(5, vec(listOf(cat(b(0x00), uleb(100))))),
    )
    assertEquals(WasmErrorKind.MEMORY_LIMIT, failureKind(PluginWasmRuntime.load(hugeMemory)))
  }

  @Test
  fun brTableMultiValueBulkMemoryAndStart() {
    // pick(x): br_table dispatch returning 10 / 20 / 30.
    val pick = cat(
      b(0x02, I32), // block (result i32)
      b(0x02, 0x40), b(0x02, 0x40), b(0x02, 0x40),
      b(0x20, 0x00),
      b(0x0E, 0x03, 0x00, 0x01, 0x02, 0x02), // br_table 0 1 2, default 2
      b(0x0B), i32Const(10), b(0x0C, 0x02),
      b(0x0B), i32Const(20), b(0x0C, 0x01),
      b(0x0B), i32Const(30),
      b(0x0B),
    )
    // multi: block (param i32) (result i32 i32) via type index 2; 21 -> (42, 21) -> 63.
    val multi = cat(
      i32Const(21),
      b(0x02, 0x02), // block (type 2)
      b(0x22, 0x00), i32Const(2), b(0x6C), // local.tee 0; *2
      b(0x20, 0x00), // local.get 0
      b(0x0B), // end block
      b(0x6A), // i32.add
    )
    // main: memory.fill/copy round-trip plus the start function's global.
    val main = cat(
      i32Const(0), i32Const(65), i32Const(4), b(0xFC, 0x0B, 0x00), // memory.fill 'A' x4
      i32Const(16), i32Const(0), i32Const(4), b(0xFC, 0x0A, 0x00, 0x00), // memory.copy
      i32Const(17), b(0x2D, 0x00, 0x00), // load8_u -> 65
      b(0x23, 0x00), b(0x6A), // + global (set to 3 by start)
    )
    val init = cat(i32Const(3), b(0x24, 0x00)) // global.set 0
    val sat = cat(f64Const(1e30), b(0xFC, 0x02)) // i32.trunc_sat_f64_s
    val bytes = module(
      section(
        1,
        vec(
          listOf(
            funcType(emptyList(), listOf(I32)),
            funcType(listOf(I32), listOf(I32)),
            funcType(listOf(I32), listOf(I32, I32)),
            funcType(emptyList(), emptyList()),
          ),
        ),
      ),
      section(3, vec(listOf(uleb(0), uleb(1), uleb(0), uleb(3), uleb(0)))),
      section(5, vec(listOf(cat(b(0x00), uleb(1))))),
      section(6, vec(listOf(cat(b(I32, 0x01), i32Const(0), b(0x0B))))),
      section(
        7,
        vec(
          listOf(
            export("main", 0, 0), export("pick", 0, 1),
            export("multi", 0, 2), export("sat", 0, 4),
          ),
        ),
      ),
      section(8, uleb(3)), // start = init
      section(
        10,
        vec(
          listOf(
            codeEntry(emptyList(), main),
            codeEntry(emptyList(), pick),
            codeEntry(listOf(1 to I32), multi),
            codeEntry(emptyList(), init),
            codeEntry(emptyList(), sat),
          ),
        ),
      ),
    )
    val runtime = success(PluginWasmRuntime.load(bytes))
    assertEquals(68, i32Result(runtime.callEntry()))
    assertEquals(10, i32Result(runtime.call("pick", listOf(WasmValue.I32(0)))))
    assertEquals(20, i32Result(runtime.call("pick", listOf(WasmValue.I32(1)))))
    assertEquals(30, i32Result(runtime.call("pick", listOf(WasmValue.I32(5)))))
    assertEquals(63, i32Result(runtime.call("multi")))
    assertEquals(Int.MAX_VALUE, i32Result(runtime.call("sat")))
  }
}
