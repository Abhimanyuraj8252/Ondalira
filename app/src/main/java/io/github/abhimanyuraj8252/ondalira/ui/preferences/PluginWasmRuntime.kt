// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin WebAssembly (MVP + sign-extension, multi-value, bulk-memory and
 * reference-types core) interpreter for Ondalira plugins. No dependencies, no
 * Android APIs, no ambient host access: the only way out of the sandbox is a
 * host function import supplied by the caller, e.g.
 *
 * ```
 * (import "ondalira" "command" (func (param i32 i32) (result i32)))
 * ```
 *
 * where the two i32s are typically a pointer/length pair into linear memory
 * that the host reads back with [PluginWasmRuntime.readUtf8] (capture the
 * runtime in a `lateinit var` before [PluginWasmRuntime.load] returns; host
 * callbacks run on the calling thread while the runtime is executing).
 *
 * Every execution is bounded by [WasmLimits]: one fuel unit per instruction
 * (bulk memory/table operations additionally charge per byte/element),
 * a linear-memory page cap, a call-depth cap and a value-stack cap.
 * All failures are returned as structured [WasmResult.Failure] values;
 * guest traps never escape as exceptions.
 */

enum class WasmValueType { I32, I64, F32, F64, FUNCREF }

sealed class WasmValue {
  abstract val type: WasmValueType

  data class I32(val value: Int) : WasmValue() {
    override val type get() = WasmValueType.I32
  }

  data class I64(val value: Long) : WasmValue() {
    override val type get() = WasmValueType.I64
  }

  data class F32(val value: Float) : WasmValue() {
    override val type get() = WasmValueType.F32
  }

  data class F64(val value: Double) : WasmValue() {
    override val type get() = WasmValueType.F64
  }

  /** Function reference; [functionIndex] is null for `ref.null func`. */
  data class FuncRef(val functionIndex: Int?) : WasmValue() {
    override val type get() = WasmValueType.FUNCREF
  }
}

data class WasmFuncType(val params: List<WasmValueType>, val results: List<WasmValueType>)

enum class WasmExternalKind { FUNCTION, TABLE, MEMORY, GLOBAL }

data class WasmImport(
  val module: String,
  val name: String,
  val kind: WasmExternalKind,
  /** Declared signature for function imports, null otherwise. */
  val functionType: WasmFuncType?,
)

data class WasmExport(val name: String, val kind: WasmExternalKind, val index: Int)

enum class WasmErrorKind {
  INVALID_ARGUMENT,
  INVALID_MODULE,
  UNSUPPORTED,
  TYPE_MISMATCH,
  MISSING_EXPORT,
  MISSING_IMPORT,
  TRAP,
  FUEL_EXHAUSTED,
  MEMORY_LIMIT,
  RESOURCE_LIMIT,
  STACK_OVERFLOW,
  HOST_ERROR,
}

data class WasmError(val kind: WasmErrorKind, val message: String, val offset: Int? = null)

sealed interface WasmResult<out T> {
  data class Success<T>(val value: T) : WasmResult<T>

  data class Failure(val error: WasmError) : WasmResult<Nothing>

  fun getOrNull(): T? = (this as? Success)?.value

  fun errorOrNull(): WasmError? = (this as? Failure)?.error

  val isSuccess: Boolean get() = this is Success
}

inline fun <T, R> WasmResult<T>.map(transform: (T) -> R): WasmResult<R> =
  when (this) {
    is WasmResult.Success -> WasmResult.Success(transform(value))
    is WasmResult.Failure -> this
  }

/**
 * Host import callback. Invoked for every imported function call with the
 * import's module/name and the already type-checked arguments; the returned
 * values must match the import's declared results exactly, otherwise the
 * call fails with [WasmErrorKind.HOST_ERROR]. Throwing also yields
 * HOST_ERROR. The callback must not re-enter [PluginWasmRuntime.call] on the
 * same runtime, but may read/write its memory on the calling thread.
 */
typealias WasmHostFunction =
  (module: String, name: String, args: List<WasmValue>) -> List<WasmValue>

data class WasmLimits(
  /** Instructions allowed per top-level call (and for the start function). */
  val fuel: Long = 1_000_000,
  /** Hard cap on linear memory, in 64 KiB pages, whatever the module declares. */
  val maxMemoryPages: Int = 16,
  val maxCallDepth: Int = 256,
  val maxValueStack: Int = 10_000,
  val maxModuleBytes: Int = 4 * 1024 * 1024,
  val maxTableElements: Int = 1_000_000,
)

data class WasmExecutionResult(
  /** Export that was invoked. */
  val entry: String,
  val values: List<WasmValue>,
  val fuelUsed: Long,
  val memoryPages: Int,
)

class PluginWasmRuntime private constructor(
  private val module: WasmModule,
  private val host: WasmHostFunction?,
  private val limits: WasmLimits,
) {
  val imports: List<WasmImport> get() = module.imports

  val exports: List<WasmExport> get() = module.exports

  val exportNames: Set<String> get() = module.exports.mapTo(LinkedHashSet()) { it.name }

  private val globals = arrayOfNulls<WasmValue>(module.globals.size)
  private var memory: ByteArray? = null
  private var memoryMaxPages: Int = 0
  private val tables = mutableListOf<Array<Int?>>()
  private val tableMaxElements = mutableListOf<Int?>()
  private val dataDropped = BooleanArray(module.dataSegments.size)
  private val elemDropped = BooleanArray(module.elemSegments.size)

  @Volatile private var executing = false

  private val functionImports: List<WasmImport> =
    module.imports.filter { it.kind == WasmExternalKind.FUNCTION }

  val memoryPages: Int get() = (memory?.size ?: 0) / PAGE_SIZE

  val memorySizeBytes: Int get() = memory?.size ?: 0

  /**
   * Invoke an exported function by name. [args] must match its declared
   * parameter types exactly. Not thread-safe for concurrent calls on one
   * instance: calls are serialised, and re-entry from a host callback fails.
   */
  fun call(
    export: String,
    args: List<WasmValue> = emptyList(),
  ): WasmResult<WasmExecutionResult> {
    val found = module.exports.firstOrNull { it.name == export }
      ?: return failure(WasmErrorKind.MISSING_EXPORT, "no export named \"$export\"")
    if (found.kind != WasmExternalKind.FUNCTION) {
      return failure(
        WasmErrorKind.TYPE_MISMATCH,
        "export \"$export\" is a ${found.kind.name.lowercase()}, not a function",
      )
    }
    return callFunction(export, found.index, args)
  }

  /**
   * Invoke the first exported entry point among `onAction`, `onPosition`,
   * `main`, `run` (in that order). Argument mismatch on the chosen entry is
   * a failure, it does not fall through to the next name.
   */
  fun callEntry(args: List<WasmValue> = emptyList()): WasmResult<WasmExecutionResult> {
    for (name in ENTRY_POINTS) {
      val found = module.exports.firstOrNull {
        it.name == name && it.kind == WasmExternalKind.FUNCTION
      }
      if (found != null) return callFunction(name, found.index, args)
    }
    return failure(
      WasmErrorKind.MISSING_EXPORT,
      "module exports none of the entry points ${ENTRY_POINTS.joinToString(", ")}",
    )
  }

  /** Bounds-checked copy of linear memory; safe to call from a host callback. */
  fun readMemory(offset: Int, length: Int): WasmResult<ByteArray> {
    if (offset < 0 || length < 0) {
      return failure(WasmErrorKind.INVALID_ARGUMENT, "negative memory offset/length")
    }
    synchronized(this) {
      val mem = memory
        ?: return failure(WasmErrorKind.TRAP, "module has no linear memory")
      if (offset.toLong() + length > mem.size) {
        return failure(
          WasmErrorKind.TRAP,
          "memory read [$offset, ${offset.toLong() + length}) out of bounds (size ${mem.size})",
        )
      }
      return WasmResult.Success(mem.copyOfRange(offset, offset + length))
    }
  }

  fun readUtf8(offset: Int, length: Int): WasmResult<String> =
    readMemory(offset, length).map { String(it, StandardCharsets.UTF_8) }

  /** Bounds-checked write into linear memory; safe to call from a host callback. */
  fun writeMemory(offset: Int, bytes: ByteArray): WasmResult<Unit> {
    if (offset < 0) return failure(WasmErrorKind.INVALID_ARGUMENT, "negative memory offset")
    synchronized(this) {
      val mem = memory
        ?: return failure(WasmErrorKind.TRAP, "module has no linear memory")
      if (offset.toLong() + bytes.size > mem.size) {
        return failure(
          WasmErrorKind.TRAP,
          "memory write [$offset, ${offset.toLong() + bytes.size}) out of bounds (size ${mem.size})",
        )
      }
      bytes.copyInto(mem, offset)
      return WasmResult.Success(Unit)
    }
  }

  private fun callFunction(
    entry: String,
    funcIndex: Int,
    args: List<WasmValue>,
  ): WasmResult<WasmExecutionResult> {
    val type = module.funcTypes[funcIndex]
    if (args.size != type.params.size || args.indices.any { args[it].type != type.params[it] }) {
      return failure(
        WasmErrorKind.TYPE_MISMATCH,
        "\"$entry\" expects (${type.params.joinToString(", ") { it.name.lowercase() }}) " +
          "but got (${args.joinToString(", ") { it.type.name.lowercase() }})",
      )
    }
    synchronized(this) {
      if (executing) {
        return failure(WasmErrorKind.HOST_ERROR, "re-entrant call into the same WASM runtime")
      }
      executing = true
      try {
        val state = ExecState(limits.fuel)
        val values = invoke(funcIndex, args, state)
        return WasmResult.Success(
          WasmExecutionResult(entry, values, state.fuelUsed, memoryPages),
        )
      } catch (e: WasmFailure) {
        return WasmResult.Failure(e.error)
      } finally {
        executing = false
      }
    }
  }

  /** Instantiate: globals, memory, tables, active segments, start function. */
  private fun initialize() {
    module.memoryType?.let { mem ->
      if (mem.minPages > limits.maxMemoryPages) {
        fail(
          WasmErrorKind.MEMORY_LIMIT,
          "module requires ${mem.minPages} memory pages, cap is ${limits.maxMemoryPages}",
        )
      }
      memory = ByteArray(mem.minPages * PAGE_SIZE)
      memoryMaxPages = minOf(mem.maxPages ?: limits.maxMemoryPages, limits.maxMemoryPages)
    }
    for (table in module.tableTypes) {
      if (table.minElements > limits.maxTableElements) {
        fail(
          WasmErrorKind.RESOURCE_LIMIT,
          "module requires a table of ${table.minElements} elements, cap is ${limits.maxTableElements}",
        )
      }
      tables += arrayOfNulls<Int>(table.minElements)
      tableMaxElements += table.maxElements?.let { minOf(it, limits.maxTableElements) }
        ?: limits.maxTableElements
    }
    module.globals.forEachIndexed { index, global ->
      val value = evalConst(global.init)
      if (value.type != global.type) {
        fail(WasmErrorKind.INVALID_MODULE, "global $index initializer type mismatch")
      }
      globals[index] = value
    }
    module.elemSegments.forEachIndexed { index, segment ->
      when (segment.kind) {
        ElemKind.DECLARATIVE -> elemDropped[index] = true
        ElemKind.PASSIVE -> Unit
        ElemKind.ACTIVE -> {
          val offset = evalOffset(segment.offset)
          val table = tables[segment.tableIndex]
          if (offset.toLong() + segment.items.size > table.size) {
            fail(WasmErrorKind.TRAP, "element segment $index out of bounds at instantiation")
          }
          segment.items.forEachIndexed { i, item -> table[offset + i] = item }
          elemDropped[index] = true
        }
      }
    }
    module.dataSegments.forEachIndexed { index, segment ->
      if (segment.active) {
        val mem = memory
          ?: fail(WasmErrorKind.INVALID_MODULE, "active data segment but no memory")
        val offset = evalOffset(segment.offset)
        if (offset.toLong() + segment.bytes.size > mem.size) {
          fail(WasmErrorKind.TRAP, "data segment $index out of bounds at instantiation")
        }
        segment.bytes.copyInto(mem, offset)
        dataDropped[index] = true
      }
    }
    module.startFunction?.let { start ->
      executing = true
      try {
        invoke(start, emptyList(), ExecState(limits.fuel))
      } finally {
        executing = false
      }
    }
  }

  private fun evalOffset(expr: ConstExpr?): Int {
    val value = evalConst(expr ?: fail(WasmErrorKind.INVALID_MODULE, "missing offset expression"))
    if (value !is WasmValue.I32) {
      fail(WasmErrorKind.INVALID_MODULE, "segment offset is not i32")
    }
    return value.value
  }

  private fun evalConst(expr: ConstExpr): WasmValue =
    when (expr) {
      is ConstExpr.Value -> expr.value
      is ConstExpr.GlobalGet ->
        globals.getOrNull(expr.index)
          ?: fail(
            WasmErrorKind.INVALID_MODULE,
            "constant expression reads uninitialized global ${expr.index}",
          )
    }

  // -------------------------------------------------------------------------
  // Interpreter core
  // -------------------------------------------------------------------------

  private fun invoke(funcIndex: Int, args: List<WasmValue>, state: ExecState): List<WasmValue> {
    if (state.depth >= limits.maxCallDepth) {
      fail(
        WasmErrorKind.STACK_OVERFLOW,
        "call depth exceeds cap ${limits.maxCallDepth}",
      )
    }
    state.depth++
    try {
      if (funcIndex < module.importedFunctionCount) {
        val hostImport = functionImports[funcIndex]
        val callback = host
          ?: fail(
            WasmErrorKind.MISSING_IMPORT,
            "no host callback for ${hostImport.module}.${hostImport.name}",
          )
        val results = try {
          callback(hostImport.module, hostImport.name, args)
        } catch (e: WasmFailure) {
          throw e
        } catch (e: Exception) {
          fail(
            WasmErrorKind.HOST_ERROR,
            "host function ${hostImport.module}.${hostImport.name} threw: ${e.message ?: e.javaClass.simpleName}",
          )
        }
        val expected = module.funcTypes[funcIndex].results
        if (results.size != expected.size ||
          results.indices.any { results[it].type != expected[it] }
        ) {
          fail(
            WasmErrorKind.HOST_ERROR,
            "host function ${hostImport.module}.${hostImport.name} returned " +
              "(${results.joinToString(", ") { it.type.name.lowercase() }}) but declared " +
              "(${expected.joinToString(", ") { it.name.lowercase() }})",
          )
        }
        return results
      }

      val function = module.definedFunctions[funcIndex - module.importedFunctionCount]
      val funcType = module.funcTypes[funcIndex]
      val locals = Array<WasmValue>(args.size + function.localTypes.size) { i ->
        if (i < args.size) args[i] else defaultValue(function.localTypes[i - args.size])
      }
      val stack = ArrayList<WasmValue>()
      val control = mutableListOf(
        ControlFrame(
          op = 0x02,
          blockType = funcType,
          stackBase = 0,
          startPc = 0,
          endPc = function.instructions.size,
          elsePc = -1,
          isFunction = true,
        ),
      )
      var pc = 0
      val instrs = function.instructions

      fun push(value: WasmValue) {
        if (stack.size >= limits.maxValueStack) {
          fail(WasmErrorKind.RESOURCE_LIMIT, "value stack exceeds cap ${limits.maxValueStack}")
        }
        stack += value
      }
      fun pop(): WasmValue {
        if (stack.isEmpty()) invalid("operand stack underflow")
        return stack.removeAt(stack.lastIndex)
      }
      fun popI32(): Int = (pop() as? WasmValue.I32)?.value
        ?: fail(WasmErrorKind.TYPE_MISMATCH, "expected i32 on operand stack")
      fun popI64(): Long = (pop() as? WasmValue.I64)?.value
        ?: fail(WasmErrorKind.TYPE_MISMATCH, "expected i64 on operand stack")
      fun popF32(): Float = (pop() as? WasmValue.F32)?.value
        ?: fail(WasmErrorKind.TYPE_MISMATCH, "expected f32 on operand stack")
      fun popF64(): Double = (pop() as? WasmValue.F64)?.value
        ?: fail(WasmErrorKind.TYPE_MISMATCH, "expected f64 on operand stack")
      fun popFuncRef(): Int? {
        val value = pop()
        if (value !is WasmValue.FuncRef) {
          fail(WasmErrorKind.TYPE_MISMATCH, "expected funcref on operand stack")
        }
        return value.functionIndex
      }
      fun checkTop(types: List<WasmValueType>, what: String) {
        if (stack.size < types.size) invalid("operand stack underflow at $what")
        for (i in types.indices) {
          if (stack[stack.size - types.size + i].type != types[i]) {
            fail(WasmErrorKind.TYPE_MISMATCH, "$what type mismatch")
          }
        }
      }
      fun takeTop(types: List<WasmValueType>, what: String): List<WasmValue> {
        checkTop(types, what)
        val values = stack.subList(stack.size - types.size, stack.size).toList()
        repeat(types.size) { stack.removeAt(stack.lastIndex) }
        return values
      }
      fun truncateStack(height: Int) {
        while (stack.size > height) stack.removeAt(stack.lastIndex)
      }
      // Returns the function results when branching to the implicit frame.
      fun branch(depth: Int): List<WasmValue>? {
        val frame = control[control.size - 1 - depth]
        return if (frame.op == 0x03) { // loop: keep frame, restart with its params
          val values = takeTop(frame.blockType.params, "loop branch")
          truncateStack(frame.stackBase)
          values.forEach { push(it) }
          val targetIndex = control.size - 1 - depth
          while (control.lastIndex > targetIndex) control.removeAt(control.lastIndex)
          pc = frame.startPc
          null
        } else {
          val values = takeTop(frame.blockType.results, "branch")
          if (frame.isFunction) return values
          truncateStack(frame.stackBase)
          values.forEach { push(it) }
          repeat(depth + 1) { control.removeAt(control.lastIndex) }
          pc = frame.endPc + 1
          null
        }
      }
      fun doCall(target: Int) {
        val calleeArgs = takeTop(module.funcTypes[target].params, "call arguments")
        invoke(target, calleeArgs, state).forEach { push(it) }
      }
      fun mem(): ByteArray = memory ?: invalid("memory instruction but module has no memory")
      fun effectiveAddress(offset: Long, size: Int): Int {
        val address = (popI32().toLong() and 0xFFFF_FFFFL) + offset
        if (address + size > mem().size) {
          trap("out of bounds memory access at $address (size $size, memory ${mem().size})")
        }
        return address.toInt()
      }
      fun load(size: Int, offset: Long): Long {
        val address = effectiveAddress(offset, size)
        val bytes = mem()
        var result = 0L
        for (i in size - 1 downTo 0) {
          result = (result shl 8) or (bytes[address + i].toLong() and 0xFF)
        }
        return result
      }
      fun store(size: Int, offset: Long, value: Long) {
        val address = effectiveAddress(offset, size)
        val bytes = mem()
        for (i in 0 until size) bytes[address + i] = (value ushr (8 * i)).toByte()
      }
      fun signExtend(value: Long, bits: Int): Long {
        val shift = 64 - bits
        return (value shl shift) shr shift
      }

      while (pc < instrs.size) {
        val instr = instrs[pc]
        state.consume(1)
        when (val op = instr.op) {
          0x00 -> trap("unreachable executed")
          0x01 -> pc++
          0x02, 0x03 -> { // block, loop
            val type = instr.blockType!!
            checkTop(type.params, "block parameters")
            control += ControlFrame(
              op, type, stack.size - type.params.size, pc + 1, instr.endPc, instr.elsePc, false,
            )
            pc++
          }
          0x04 -> { // if
            val condition = popI32()
            val type = instr.blockType!!
            checkTop(type.params, "if parameters")
            when {
              condition != 0 -> {
                control += ControlFrame(
                  op, type, stack.size - type.params.size, pc + 1, instr.endPc, instr.elsePc, false,
                )
                pc++
              }
              instr.elsePc >= 0 -> {
                control += ControlFrame(
                  op, type, stack.size - type.params.size, pc + 1, instr.endPc, instr.elsePc, false,
                )
                pc = instr.elsePc + 1
              }
              else -> pc = instr.endPc + 1 // params already are the results
            }
          }
          0x05 -> { // else: then-branch finished, skip to after end
            val frame = control.last()
            val values = takeTop(frame.blockType.results, "if results")
            truncateStack(frame.stackBase)
            values.forEach { push(it) }
            control.removeAt(control.lastIndex)
            pc = frame.endPc + 1
          }
          0x0B -> { // end
            val frame = control.last()
            val values = takeTop(frame.blockType.results, "block results")
            truncateStack(frame.stackBase)
            values.forEach { push(it) }
            control.removeAt(control.lastIndex)
            pc++
          }
          0x0C -> branch(instr.a.toInt())?.let { return it }
          0x0D -> if (popI32() != 0) branch(instr.a.toInt())?.let { return it } else pc++
          0x0E -> {
            val index = popI32().toLong() and 0xFFFF_FFFFL
            val targets = instr.targets!!
            val depth = if (index < targets.size) targets[index.toInt()] else instr.a.toInt()
            branch(depth)?.let { return it }
          }
          0x0F -> return takeTop(funcType.results, "return values")
          0x10 -> { doCall(instr.a.toInt()); pc++ }
          0x11 -> {
            val table = tables[instr.b.toInt()]
            val index = popI32().toLong() and 0xFFFF_FFFFL
            if (index >= table.size) trap("call_indirect index $index out of bounds")
            val target = table[index.toInt()]
              ?: trap("call_indirect through null function reference")
            if (module.funcTypes[target] != module.types[instr.a.toInt()]) {
              trap("call_indirect signature mismatch")
            }
            doCall(target)
            pc++
          }
          0x1A -> { pop(); pc++ }
          0x1B, 0x1C -> {
            val condition = popI32()
            val second = pop()
            val first = pop()
            if (first.type != second.type) {
              fail(WasmErrorKind.TYPE_MISMATCH, "select operands have different types")
            }
            if (op == 0x1C && first.type.ordinal != instr.a.toInt()) {
              fail(WasmErrorKind.TYPE_MISMATCH, "select operand type does not match declared type")
            }
            push(if (condition != 0) first else second)
            pc++
          }
          0x20 -> { push(locals[instr.a.toInt()]); pc++ }
          0x21 -> {
            val value = pop()
            if (value.type != locals[instr.a.toInt()].type) {
              fail(WasmErrorKind.TYPE_MISMATCH, "local.set type mismatch")
            }
            locals[instr.a.toInt()] = value
            pc++
          }
          0x22 -> {
            if (stack.isEmpty()) invalid("operand stack underflow at local.tee")
            val value = stack.last()
            if (value.type != locals[instr.a.toInt()].type) {
              fail(WasmErrorKind.TYPE_MISMATCH, "local.tee type mismatch")
            }
            locals[instr.a.toInt()] = value
            pc++
          }
          0x23 -> { push(globals[instr.a.toInt()]!!); pc++ }
          0x24 -> {
            val value = pop()
            if (value.type != module.globals[instr.a.toInt()].type) {
              fail(WasmErrorKind.TYPE_MISMATCH, "global.set type mismatch")
            }
            globals[instr.a.toInt()] = value
            pc++
          }
          0x25 -> {
            val table = tables[instr.a.toInt()]
            val index = popI32().toLong() and 0xFFFF_FFFFL
            if (index >= table.size) trap("table.get index $index out of bounds")
            push(WasmValue.FuncRef(table[index.toInt()]))
            pc++
          }
          0x26 -> {
            val value = popFuncRef()
            val table = tables[instr.a.toInt()]
            val index = popI32().toLong() and 0xFFFF_FFFFL
            if (index >= table.size) trap("table.set index $index out of bounds")
            table[index.toInt()] = value
            pc++
          }
          0x28 -> { push(WasmValue.I32(load(4, instr.b).toInt())); pc++ }
          0x29 -> { push(WasmValue.I64(load(8, instr.b))); pc++ }
          0x2A -> { push(WasmValue.F32(Float.fromBits(load(4, instr.b).toInt()))); pc++ }
          0x2B -> { push(WasmValue.F64(Double.fromBits(load(8, instr.b)))); pc++ }
          0x2C -> { push(WasmValue.I32(signExtend(load(1, instr.b), 8).toInt())); pc++ }
          0x2D -> { push(WasmValue.I32(load(1, instr.b).toInt())); pc++ }
          0x2E -> { push(WasmValue.I32(signExtend(load(2, instr.b), 16).toInt())); pc++ }
          0x2F -> { push(WasmValue.I32(load(2, instr.b).toInt())); pc++ }
          0x30 -> { push(WasmValue.I64(signExtend(load(1, instr.b), 8))); pc++ }
          0x31 -> { push(WasmValue.I64(load(1, instr.b))); pc++ }
          0x32 -> { push(WasmValue.I64(signExtend(load(2, instr.b), 16))); pc++ }
          0x33 -> { push(WasmValue.I64(load(2, instr.b))); pc++ }
          0x34 -> { push(WasmValue.I64(signExtend(load(4, instr.b), 32))); pc++ }
          0x35 -> { push(WasmValue.I64(load(4, instr.b))); pc++ }
          0x36 -> { val v = popI32(); store(4, instr.b, v.toLong()); pc++ }
          0x37 -> { val v = popI64(); store(8, instr.b, v); pc++ }
          0x38 -> { val v = popF32(); store(4, instr.b, v.toRawBits().toLong()); pc++ }
          0x39 -> { val v = popF64(); store(8, instr.b, v.toRawBits()); pc++ }
          0x3A -> { val v = popI32(); store(1, instr.b, v.toLong()); pc++ }
          0x3B -> { val v = popI32(); store(2, instr.b, v.toLong()); pc++ }
          0x3C -> { val v = popI64(); store(1, instr.b, v); pc++ }
          0x3D -> { val v = popI64(); store(2, instr.b, v); pc++ }
          0x3E -> { val v = popI64(); store(4, instr.b, v); pc++ }
          0x3F -> { push(WasmValue.I32(memoryPages)); pc++ }
          0x40 -> {
            val delta = popI32().toLong() and 0xFFFF_FFFFL
            val oldPages = memoryPages
            val newPages = oldPages + delta
            if (delta > 65536 || newPages > memoryMaxPages) {
              push(WasmValue.I32(-1))
            } else {
              val grown = ByteArray(newPages.toInt() * PAGE_SIZE)
              mem().copyInto(grown)
              memory = grown
              push(WasmValue.I32(oldPages))
            }
            pc++
          }
          0x41 -> { push(WasmValue.I32(instr.a.toInt())); pc++ }
          0x42 -> { push(WasmValue.I64(instr.a)); pc++ }
          0x43 -> { push(WasmValue.F32(Float.fromBits(instr.a.toInt()))); pc++ }
          0x44 -> { push(WasmValue.F64(Double.fromBits(instr.a))); pc++ }
          0x45 -> { push(WasmValue.I32(if (popI32() == 0) 1 else 0)); pc++ }
          in 0x46..0x4F, in 0x6A..0x78 -> {
            val b = popI32(); val a = popI32()
            push(WasmValue.I32(evalI32Binary(op, a, b))); pc++
          }
          0x50 -> { push(WasmValue.I32(if (popI64() == 0L) 1 else 0)); pc++ }
          in 0x51..0x5A, in 0x7C..0x8A -> {
            val b = popI64(); val a = popI64()
            push(evalI64Binary(op, a, b)); pc++
          }
          in 0x5B..0x60, in 0x92..0x98 -> {
            val b = popF32(); val a = popF32()
            push(evalF32Binary(op, a, b)); pc++
          }
          in 0x61..0x66, in 0xA0..0xA6 -> {
            val b = popF64(); val a = popF64()
            push(evalF64Binary(op, a, b)); pc++
          }
          in 0x67..0x69 -> { push(WasmValue.I32(evalI32Unary(op, popI32()))); pc++ }
          in 0x79..0x7B -> { push(WasmValue.I64(evalI64Unary(op, popI64()))); pc++ }
          in 0x8B..0x91 -> { push(WasmValue.F32(evalF32Unary(op, popF32()))); pc++ }
          in 0x99..0x9F -> { push(WasmValue.F64(evalF64Unary(op, popF64()))); pc++ }
          in 0xA7..0xC4 -> { push(evalConversion(op, pop())); pc++ }
          0xD0 -> { push(WasmValue.FuncRef(null)); pc++ }
          0xD1 -> { push(WasmValue.I32(if (popFuncRef() == null) 1 else 0)); pc++ }
          0xD2 -> { push(WasmValue.FuncRef(instr.a.toInt())); pc++ }
          in 0xFC00..0xFC11 -> {
            executeMisc(instr, state, ::pop, ::popI32, ::popFuncRef, ::push)
            pc++
          }
          else -> invalid("undecoded opcode 0x${op.toString(16)}")
        }
      }
      return takeTop(funcType.results, "function results")
    } finally {
      state.depth--
    }
  }

  private fun executeMisc(
    instr: Instr,
    state: ExecState,
    pop: () -> WasmValue,
    popI32: () -> Int,
    popFuncRef: () -> Int?,
    push: (WasmValue) -> Unit,
  ) {
    fun unsigned(value: Int): Long = value.toLong() and 0xFFFF_FFFFL
    when (val sub = instr.op - 0xFC00) {
      in 0..7 -> push(evalConversion(instr.op, pop()))
      8 -> { // memory.init
        val count = unsigned(popI32())
        val source = unsigned(popI32())
        val dest = unsigned(popI32())
        val segment = if (dataDropped[instr.a.toInt()]) {
          ByteArray(0)
        } else {
          module.dataSegments[instr.a.toInt()].bytes
        }
        val mem = memory ?: invalid("memory.init but module has no memory")
        if (source + count > segment.size || dest + count > mem.size) {
          trap("memory.init out of bounds")
        }
        state.consume(count)
        segment.copyInto(mem, dest.toInt(), source.toInt(), (source + count).toInt())
      }
      9 -> dataDropped[instr.a.toInt()] = true
      10 -> { // memory.copy
        val count = unsigned(popI32())
        val source = unsigned(popI32())
        val dest = unsigned(popI32())
        val mem = memory ?: invalid("memory.copy but module has no memory")
        if (source + count > mem.size || dest + count > mem.size) {
          trap("memory.copy out of bounds")
        }
        state.consume(count)
        System.arraycopy(mem, source.toInt(), mem, dest.toInt(), count.toInt())
      }
      11 -> { // memory.fill
        val count = unsigned(popI32())
        val value = popI32()
        val dest = unsigned(popI32())
        val mem = memory ?: invalid("memory.fill but module has no memory")
        if (dest + count > mem.size) trap("memory.fill out of bounds")
        state.consume(count)
        mem.fill(value.toByte(), dest.toInt(), (dest + count).toInt())
      }
      12 -> { // table.init
        val count = unsigned(popI32())
        val source = unsigned(popI32())
        val dest = unsigned(popI32())
        val segment = if (elemDropped[instr.a.toInt()]) {
          emptyList()
        } else {
          module.elemSegments[instr.a.toInt()].items
        }
        val table = tables[instr.b.toInt()]
        if (source + count > segment.size || dest + count > table.size) {
          trap("table.init out of bounds")
        }
        state.consume(count)
        for (i in 0 until count.toInt()) {
          table[dest.toInt() + i] = segment[source.toInt() + i]
        }
      }
      13 -> elemDropped[instr.a.toInt()] = true
      14 -> { // table.copy
        val count = unsigned(popI32())
        val source = unsigned(popI32())
        val dest = unsigned(popI32())
        val dstTable = tables[instr.a.toInt()]
        val srcTable = tables[instr.b.toInt()]
        if (source + count > srcTable.size || dest + count > dstTable.size) {
          trap("table.copy out of bounds")
        }
        state.consume(count)
        val slice = srcTable.copyOfRange(source.toInt(), (source + count).toInt())
        slice.copyInto(dstTable, dest.toInt())
      }
      15 -> { // table.grow
        val delta = unsigned(popI32())
        val init = popFuncRef()
        val index = instr.a.toInt()
        val oldSize = tables[index].size
        val cap = tableMaxElements[index] ?: limits.maxTableElements
        if (oldSize + delta > cap) {
          push(WasmValue.I32(-1))
        } else {
          val grown = arrayOfNulls<Int>((oldSize + delta).toInt())
          tables[index].copyInto(grown)
          grown.fill(init, oldSize, grown.size)
          tables[index] = grown
          push(WasmValue.I32(oldSize))
        }
      }
      16 -> push(WasmValue.I32(tables[instr.a.toInt()].size))
      17 -> { // table.fill
        val count = unsigned(popI32())
        val value = popFuncRef()
        val dest = unsigned(popI32())
        val table = tables[instr.a.toInt()]
        if (dest + count > table.size) trap("table.fill out of bounds")
        state.consume(count)
        table.fill(value, dest.toInt(), (dest + count).toInt())
      }
      else -> invalid("undecoded misc opcode 0xFC $sub")
    }
  }

  companion object {
    val ENTRY_POINTS: List<String> = listOf("onAction", "onPosition", "main", "run")

    /**
     * Parse and instantiate [bytes]. Imported functions require [host];
     * without one, loading a module that imports functions fails with
     * [WasmErrorKind.MISSING_IMPORT]. A start function, if present, runs
     * during load under [limits] fuel.
     */
    fun load(
      bytes: ByteArray,
      host: WasmHostFunction? = null,
      limits: WasmLimits = WasmLimits(),
    ): WasmResult<PluginWasmRuntime> {
      validateLimits(limits)?.let { return WasmResult.Failure(it) }
      if (bytes.size > limits.maxModuleBytes) {
        return failure(
          WasmErrorKind.RESOURCE_LIMIT,
          "module is ${bytes.size} bytes, cap is ${limits.maxModuleBytes}",
        )
      }
      return try {
        val module = WasmParser(bytes).parse()
        val firstImport = module.imports.firstOrNull { it.kind == WasmExternalKind.FUNCTION }
        if (firstImport != null && host == null) {
          fail(
            WasmErrorKind.MISSING_IMPORT,
            "module imports ${firstImport.module}.${firstImport.name} but no host callback was supplied",
          )
        }
        val runtime = PluginWasmRuntime(module, host, limits)
        runtime.initialize()
        WasmResult.Success(runtime)
      } catch (e: WasmFailure) {
        WasmResult.Failure(e.error)
      }
    }

    /** Load and immediately invoke the entry point; see [callEntry]. */
    fun run(
      bytes: ByteArray,
      args: List<WasmValue> = emptyList(),
      host: WasmHostFunction? = null,
      limits: WasmLimits = WasmLimits(),
    ): WasmResult<WasmExecutionResult> =
      when (val loaded = load(bytes, host, limits)) {
        is WasmResult.Success -> loaded.value.callEntry(args)
        is WasmResult.Failure -> loaded
      }

    private fun validateLimits(limits: WasmLimits): WasmError? =
      when {
        limits.fuel < 0 -> WasmError(WasmErrorKind.INVALID_ARGUMENT, "fuel must be >= 0")
        limits.maxMemoryPages !in 0..65536 ->
          WasmError(WasmErrorKind.INVALID_ARGUMENT, "maxMemoryPages must be in 0..65536")
        limits.maxCallDepth !in 1..1024 ->
          WasmError(WasmErrorKind.INVALID_ARGUMENT, "maxCallDepth must be in 1..1024")
        limits.maxValueStack < 1 ->
          WasmError(WasmErrorKind.INVALID_ARGUMENT, "maxValueStack must be >= 1")
        limits.maxModuleBytes < 8 ->
          WasmError(WasmErrorKind.INVALID_ARGUMENT, "maxModuleBytes must be >= 8")
        limits.maxTableElements < 0 ->
          WasmError(WasmErrorKind.INVALID_ARGUMENT, "maxTableElements must be >= 0")
        else -> null
      }
  }
}

private const val PAGE_SIZE = 65536

private fun <T> failure(kind: WasmErrorKind, message: String): WasmResult<T> =
  WasmResult.Failure(WasmError(kind, message))

private class WasmFailure(val error: WasmError) : RuntimeException(error.message)

private fun fail(kind: WasmErrorKind, message: String, offset: Int? = null): Nothing =
  throw WasmFailure(WasmError(kind, message, offset))

private fun invalid(message: String, offset: Int? = null): Nothing =
  fail(WasmErrorKind.INVALID_MODULE, message, offset)

private fun trap(message: String): Nothing = fail(WasmErrorKind.TRAP, message)

// ---------------------------------------------------------------------------
// Parsed module model
// ---------------------------------------------------------------------------

private data class MemoryType(val minPages: Int, val maxPages: Int?)
private data class TableType(val minElements: Int, val maxElements: Int?)
private data class GlobalDef(val type: WasmValueType, val mutable: Boolean, val init: ConstExpr)

private sealed interface ConstExpr {
  data class Value(val value: WasmValue) : ConstExpr
  data class GlobalGet(val index: Int) : ConstExpr
}

private enum class ElemKind { ACTIVE, PASSIVE, DECLARATIVE }

private data class ElemSegment(
  val kind: ElemKind,
  val tableIndex: Int,
  val offset: ConstExpr?,
  val items: List<Int?>,
)

private class DataSegment(val active: Boolean, val offset: ConstExpr?, val bytes: ByteArray)

private class DefinedFunction(
  val typeIndex: Int,
  val localTypes: List<WasmValueType>,
  val body: ByteArray,
) {
  var instructions: List<Instr> = emptyList()
}

private class WasmModule(
  val types: List<WasmFuncType>,
  val imports: List<WasmImport>,
  /** Signature of every function in index space, imports first. */
  val funcTypes: List<WasmFuncType>,
  val importedFunctionCount: Int,
  val definedFunctions: List<DefinedFunction>,
  val tableTypes: List<TableType>,
  val memoryType: MemoryType?,
  val globals: List<GlobalDef>,
  val exports: List<WasmExport>,
  val startFunction: Int?,
  val elemSegments: List<ElemSegment>,
  val dataSegments: List<DataSegment>,
)

// ---------------------------------------------------------------------------
// Binary reader
// ---------------------------------------------------------------------------

private class Reader(private val bytes: ByteArray, var pos: Int, val end: Int) {
  val remaining: Int get() = end - pos

  fun u8(): Int {
    if (pos >= end) invalid("unexpected end of module", pos)
    return bytes[pos++].toInt() and 0xFF
  }

  fun peekU8(): Int {
    if (pos >= end) invalid("unexpected end of module", pos)
    return bytes[pos].toInt() and 0xFF
  }

  fun take(count: Int): ByteArray {
    if (count < 0 || count > remaining) invalid("unexpected end of module", pos)
    val out = bytes.copyOfRange(pos, pos + count)
    pos += count
    return out
  }

  fun uleb(maxBytes: Int = 5): Long {
    var result = 0L
    var shift = 0
    repeat(maxBytes) {
      val byte = u8()
      result = result or ((byte and 0x7F).toLong() shl shift)
      if (byte and 0x80 == 0) return result
      shift += 7
    }
    invalid("LEB128 value too long", pos)
  }

  fun sleb(maxBytes: Int): Long {
    var result = 0L
    var shift = 0
    repeat(maxBytes) {
      val byte = u8()
      result = result or ((byte and 0x7F).toLong() shl shift)
      shift += 7
      if (byte and 0x80 == 0) {
        if (shift < 64 && byte and 0x40 != 0) result = result or (-1L shl shift)
        return result
      }
    }
    invalid("LEB128 value too long", pos)
  }

  fun u32(): Int {
    val value = uleb(5)
    if (value > 0xFFFF_FFFFL) invalid("u32 out of range: $value", pos)
    return value.toInt()
  }

  /** Vector length, sanity-capped so a hostile count cannot force allocation. */
  fun count(what: String, boundedByRemaining: Boolean = true): Int {
    val value = u32()
    if (value < 0 || value > 1_000_000) invalid("$what count too large", pos)
    if (boundedByRemaining && value > remaining) {
      invalid("$what count $value exceeds remaining section bytes", pos)
    }
    return value
  }

  fun name(): String {
    val length = u32()
    if (length < 0 || length > remaining) invalid("name length out of bounds", pos)
    val raw = take(length)
    return try {
      StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(raw))
        .toString()
    } catch (e: CharacterCodingException) {
      invalid("name is not valid UTF-8", pos - length)
    }
  }

  fun f32Bits(): Int {
    val b = take(4)
    return (b[0].toInt() and 0xFF) or
      ((b[1].toInt() and 0xFF) shl 8) or
      ((b[2].toInt() and 0xFF) shl 16) or
      ((b[3].toInt() and 0xFF) shl 24)
  }

  fun f64Bits(): Long {
    val b = take(8)
    var result = 0L
    for (i in 7 downTo 0) result = (result shl 8) or (b[i].toLong() and 0xFF)
    return result
  }
}

// ---------------------------------------------------------------------------
// Module parser
// ---------------------------------------------------------------------------

private class WasmParser(private val bytes: ByteArray) {
  private var types: List<WasmFuncType> = emptyList()
  private val imports = mutableListOf<WasmImport>()
  private val funcTypeIndices = mutableListOf<Int>()
  private var importedFunctionCount = 0
  private val tableTypes = mutableListOf<TableType>()
  private var memoryType: MemoryType? = null
  private val globals = mutableListOf<GlobalDef>()
  private var exports: List<WasmExport> = emptyList()
  private var startFunction: Int? = null
  private var elemSegments: List<ElemSegment> = emptyList()
  private var dataCount: Int? = null
  private var definedFunctions: List<DefinedFunction> = emptyList()
  private var dataSegments: List<DataSegment> = emptyList()

  fun parse(): WasmModule {
    if (bytes.size < 8) invalid("module too small (${bytes.size} bytes)", 0)
    if (
      bytes[0] != 0x00.toByte() || bytes[1] != 0x61.toByte() ||
        bytes[2] != 0x73.toByte() || bytes[3] != 0x6D.toByte()
    ) {
      invalid("bad magic, not a WebAssembly module", 0)
    }
    val version = (bytes[4].toInt() and 0xFF) or ((bytes[5].toInt() and 0xFF) shl 8) or
      ((bytes[6].toInt() and 0xFF) shl 16) or ((bytes[7].toInt() and 0xFF) shl 24)
    if (version != 1) {
      fail(WasmErrorKind.UNSUPPORTED, "unsupported WASM binary version $version", 4)
    }
    val reader = Reader(bytes, 8, bytes.size)
    var lastRank = -1
    while (reader.remaining > 0) {
      val sectionStart = reader.pos
      val id = reader.u8()
      val size = reader.u32()
      if (size < 0 || size > reader.remaining) {
        invalid("section $id size $size out of bounds", sectionStart)
      }
      val section = Reader(bytes, reader.pos, reader.pos + size)
      if (id == 0) {
        section.pos = section.end // custom section: skipped wholesale
      } else {
        val rank = SECTION_RANK[id]
          ?: invalid("unknown section id $id", sectionStart)
        if (rank <= lastRank) invalid("section $id out of order or duplicated", sectionStart)
        lastRank = rank
        when (id) {
          1 -> types = parseTypes(section)
          2 -> parseImports(section)
          3 -> parseFunctionSection(section)
          4 -> parseTables(section)
          5 -> parseMemories(section)
          6 -> parseGlobals(section)
          7 -> exports = parseExports(section)
          8 -> startFunction = section.u32()
          9 -> elemSegments = parseElements(section)
          12 -> dataCount = section.count("data count", boundedByRemaining = false)
          10 -> definedFunctions = parseCode(section)
          11 -> dataSegments = parseData(section)
        }
      }
      if (section.remaining != 0) {
        invalid("section $id has ${section.remaining} trailing bytes", section.pos)
      }
      reader.pos = section.end
    }
    return finish()
  }

  private fun finish(): WasmModule {
    if (definedFunctions.size != funcTypeIndices.size - importedFunctionCount) {
      invalid(
        "function section declares ${funcTypeIndices.size - importedFunctionCount} " +
          "functions but code section has ${definedFunctions.size} bodies",
      )
    }
    dataCount?.let { declared ->
      if (declared != dataSegments.size) {
        invalid("data count section says $declared but ${dataSegments.size} segments present")
      }
    }
    val funcTypes = funcTypeIndices.map { types[it] }
    val seenExports = HashSet<String>()
    for (export in exports) {
      if (!seenExports.add(export.name)) invalid("duplicate export \"${export.name}\"")
      val bound = when (export.kind) {
        WasmExternalKind.FUNCTION -> funcTypes.size
        WasmExternalKind.TABLE -> tableTypes.size
        WasmExternalKind.MEMORY -> if (memoryType == null) 0 else 1
        WasmExternalKind.GLOBAL -> globals.size
      }
      if (export.index < 0 || export.index >= bound) {
        invalid("export \"${export.name}\" index ${export.index} out of range")
      }
    }
    startFunction?.let { start ->
      if (start < 0 || start >= funcTypes.size) invalid("start function index out of range")
      val type = funcTypes[start]
      if (type.params.isNotEmpty() || type.results.isNotEmpty()) {
        invalid("start function must have type [] -> []")
      }
    }
    for (global in globals) {
      val init = (global.init as? ConstExpr.Value)?.value
      if (init is WasmValue.FuncRef && init.functionIndex != null &&
        init.functionIndex !in funcTypes.indices
      ) {
        invalid("global initializer ref.func index out of range")
      }
    }
    val module = WasmModule(
      types, imports.toList(), funcTypes, importedFunctionCount, definedFunctions,
      tableTypes.toList(), memoryType, globals.toList(), exports, startFunction,
      elemSegments, dataSegments,
    )
    // Decode every body now: malformed bytecode is rejected at load, not mid-call.
    for (function in definedFunctions) {
      function.instructions = decodeFunction(module, function, dataCount)
    }
    return module
  }

  private fun valueType(reader: Reader): WasmValueType =
    when (val byte = reader.u8()) {
      0x7F -> WasmValueType.I32
      0x7E -> WasmValueType.I64
      0x7D -> WasmValueType.F32
      0x7C -> WasmValueType.F64
      0x70 -> WasmValueType.FUNCREF
      0x7B -> fail(WasmErrorKind.UNSUPPORTED, "v128 (SIMD) types are not supported", reader.pos - 1)
      0x6F -> fail(WasmErrorKind.UNSUPPORTED, "externref is not supported", reader.pos - 1)
      else -> invalid("unknown value type 0x${byte.toString(16)}", reader.pos - 1)
    }

  private fun parseTypes(reader: Reader): List<WasmFuncType> {
    val count = reader.count("type")
    return List(count) {
      val form = reader.u8()
      if (form != 0x60) {
        fail(
          WasmErrorKind.UNSUPPORTED,
          "only function types (0x60) are supported, got 0x${form.toString(16)}",
          reader.pos - 1,
        )
      }
      val params = List(reader.count("parameter")) { valueType(reader) }
      val results = List(reader.count("result")) { valueType(reader) }
      WasmFuncType(params, results)
    }
  }

  private fun limitsPair(reader: Reader, what: String): Pair<Int, Int?> {
    val flags = reader.u32()
    if (flags and 0x02 != 0) {
      fail(WasmErrorKind.UNSUPPORTED, "shared $what is not supported", reader.pos)
    }
    if (flags and 0x04 != 0) {
      fail(WasmErrorKind.UNSUPPORTED, "64-bit $what is not supported", reader.pos)
    }
    if (flags and 0x01.inv() != 0) invalid("invalid $what limits flags $flags", reader.pos)
    val min = reader.u32()
    val max = if (flags and 0x01 != 0) reader.u32() else null
    if (min < 0 || (max != null && (max < 0 || min > max))) {
      invalid("invalid $what limits min=$min max=$max", reader.pos)
    }
    return min to max
  }

  private fun parseImports(reader: Reader) {
    repeat(reader.count("import")) {
      val moduleName = reader.name()
      val fieldName = reader.name()
      when (val kind = reader.u8()) {
        0x00 -> {
          val typeIndex = reader.u32()
          if (typeIndex !in types.indices) invalid("import $moduleName.$fieldName type index out of range")
          imports += WasmImport(moduleName, fieldName, WasmExternalKind.FUNCTION, types[typeIndex])
          funcTypeIndices += typeIndex
          importedFunctionCount++
        }
        0x01 -> {
          tableTypes += parseTableType(reader)
          imports += WasmImport(moduleName, fieldName, WasmExternalKind.TABLE, null)
        }
        0x02 -> {
          if (memoryType != null) {
            fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
          }
          val (min, max) = limitsPair(reader, "memory")
          if (min > 65536 || (max != null && max > 65536)) invalid("memory limits exceed 65536 pages")
          memoryType = MemoryType(min, max)
          imports += WasmImport(moduleName, fieldName, WasmExternalKind.MEMORY, null)
        }
        0x03 -> fail(
          WasmErrorKind.UNSUPPORTED,
          "imported globals are not supported ($moduleName.$fieldName)",
        )
        else -> invalid("unknown import kind $kind", reader.pos - 1)
      }
    }
  }

  private fun parseTableType(reader: Reader): TableType {
    val elemType = reader.u8()
    if (elemType != 0x70) {
      fail(
        WasmErrorKind.UNSUPPORTED,
        "only funcref tables are supported, got 0x${elemType.toString(16)}",
        reader.pos - 1,
      )
    }
    val (min, max) = limitsPair(reader, "table")
    return TableType(min, max)
  }

  private fun parseFunctionSection(reader: Reader) {
    repeat(reader.count("function")) {
      val typeIndex = reader.u32()
      if (typeIndex !in types.indices) invalid("function type index $typeIndex out of range")
      funcTypeIndices += typeIndex
    }
  }

  private fun parseTables(reader: Reader) {
    repeat(reader.count("table")) { tableTypes += parseTableType(reader) }
  }

  private fun parseMemories(reader: Reader) {
    repeat(reader.count("memory")) {
      if (memoryType != null) {
        fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
      }
      val (min, max) = limitsPair(reader, "memory")
      if (min > 65536 || (max != null && max > 65536)) invalid("memory limits exceed 65536 pages")
      memoryType = MemoryType(min, max)
    }
  }

  private fun constExpr(reader: Reader): ConstExpr {
    val expr = when (val opcode = reader.u8()) {
      0x41 -> ConstExpr.Value(WasmValue.I32(reader.sleb(5).toInt()))
      0x42 -> ConstExpr.Value(WasmValue.I64(reader.sleb(10)))
      0x43 -> ConstExpr.Value(WasmValue.F32(Float.fromBits(reader.f32Bits())))
      0x44 -> ConstExpr.Value(WasmValue.F64(Double.fromBits(reader.f64Bits())))
      0x23 -> ConstExpr.GlobalGet(reader.u32())
      0xD0 -> {
        val heapType = reader.sleb(5)
        if (heapType != -16L) {
          fail(WasmErrorKind.UNSUPPORTED, "only ref.null func is supported")
        }
        ConstExpr.Value(WasmValue.FuncRef(null))
      }
      0xD2 -> ConstExpr.Value(WasmValue.FuncRef(reader.u32()))
      else -> fail(
        WasmErrorKind.UNSUPPORTED,
        "unsupported constant expression opcode 0x${opcode.toString(16)}",
        reader.pos - 1,
      )
    }
    if (reader.u8() != 0x0B) invalid("constant expression missing end opcode", reader.pos - 1)
    return expr
  }

  private fun parseGlobals(reader: Reader) {
    repeat(reader.count("global")) {
      val type = valueType(reader)
      val mutable = when (val byte = reader.u8()) {
        0x00 -> false
        0x01 -> true
        else -> invalid("invalid global mutability byte $byte", reader.pos - 1)
      }
      globals += GlobalDef(type, mutable, constExpr(reader))
    }
  }

  private fun parseExports(reader: Reader): List<WasmExport> =
    List(reader.count("export")) {
      val name = reader.name()
      val kind = when (val byte = reader.u8()) {
        0x00 -> WasmExternalKind.FUNCTION
        0x01 -> WasmExternalKind.TABLE
        0x02 -> WasmExternalKind.MEMORY
        0x03 -> WasmExternalKind.GLOBAL
        else -> invalid("unknown export kind $byte", reader.pos - 1)
      }
      WasmExport(name, kind, reader.u32())
    }

  private fun parseElements(reader: Reader): List<ElemSegment> =
    List(reader.count("element segment")) {
      when (val form = reader.u32()) {
        0 -> {
          val offset = constExpr(reader)
          val items = List(reader.count("element")) { funcIndex(reader) }
          ElemSegment(ElemKind.ACTIVE, 0, offset, items)
        }
        1, 3 -> {
          if (reader.u8() != 0x00) invalid("element segment kind byte must be 0x00")
          val items = List(reader.count("element")) { funcIndex(reader) }
          ElemSegment(if (form == 1) ElemKind.PASSIVE else ElemKind.DECLARATIVE, 0, null, items)
        }
        2 -> {
          val tableIndex = reader.u32()
          val offset = constExpr(reader)
          if (reader.u8() != 0x00) invalid("element segment kind byte must be 0x00")
          val items = List(reader.count("element")) { funcIndex(reader) }
          ElemSegment(ElemKind.ACTIVE, tableIndex, offset, items)
        }
        4 -> {
          val offset = constExpr(reader)
          val items = List(reader.count("element")) { refExpr(reader) }
          ElemSegment(ElemKind.ACTIVE, 0, offset, items)
        }
        5, 7 -> {
          refType(reader)
          val items = List(reader.count("element")) { refExpr(reader) }
          ElemSegment(if (form == 5) ElemKind.PASSIVE else ElemKind.DECLARATIVE, 0, null, items)
        }
        6 -> {
          val tableIndex = reader.u32()
          val offset = constExpr(reader)
          refType(reader)
          val items = List(reader.count("element")) { refExpr(reader) }
          ElemSegment(ElemKind.ACTIVE, tableIndex, offset, items)
        }
        else -> invalid("unknown element segment form $form")
      }.also { segment ->
        if (segment.kind == ElemKind.ACTIVE && segment.tableIndex !in tableTypes.indices) {
          invalid("element segment table index ${segment.tableIndex} out of range")
        }
      }
    }

  private fun funcIndex(reader: Reader): Int {
    val index = reader.u32()
    if (index !in funcTypeIndices.indices) invalid("function index $index out of range")
    return index
  }

  private fun refType(reader: Reader) {
    if (reader.u8() != 0x70) {
      fail(WasmErrorKind.UNSUPPORTED, "only funcref element segments are supported")
    }
  }

  private fun refExpr(reader: Reader): Int? =
    when (val value = (constExpr(reader) as? ConstExpr.Value)?.value) {
      is WasmValue.FuncRef -> value.functionIndex?.also {
        if (it !in funcTypeIndices.indices) invalid("function index $it out of range")
      }
      else -> invalid("element expression is not a function reference")
    }

  private fun parseCode(reader: Reader): List<DefinedFunction> {
    val count = reader.count("code entry")
    return List(count) { i ->
      val bodySize = reader.u32()
      if (bodySize < 0 || bodySize > reader.remaining) {
        invalid("function body $i size out of bounds", reader.pos)
      }
      val body = Reader(bytes, reader.pos, reader.pos + bodySize)
      val localTypes = mutableListOf<WasmValueType>()
      repeat(body.count("local declaration")) {
        val runLength = body.u32()
        if (runLength < 0 || localTypes.size + runLength > MAX_LOCALS) {
          fail(WasmErrorKind.RESOURCE_LIMIT, "too many locals in function $i")
        }
        val type = valueType(body)
        repeat(runLength) { localTypes += type }
      }
      val exprBytes = body.take(body.remaining)
      reader.pos += bodySize
      val typeIndex = funcTypeIndices.getOrNull(importedFunctionCount + i)
        ?: invalid("code entry $i has no matching function declaration")
      DefinedFunction(typeIndex, localTypes, exprBytes)
    }
  }

  private fun parseData(reader: Reader): List<DataSegment> =
    List(reader.count("data segment")) {
      when (val form = reader.u32()) {
        0 -> {
          val offset = constExpr(reader)
          DataSegment(true, offset, reader.take(reader.u32()))
        }
        1 -> DataSegment(false, null, reader.take(reader.u32()))
        2 -> {
          val memIndex = reader.u32()
          if (memIndex != 0) {
            fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
          }
          val offset = constExpr(reader)
          DataSegment(true, offset, reader.take(reader.u32()))
        }
        else -> invalid("unknown data segment form $form")
      }
    }

  private companion object {
    // Canonical section order; data-count (12) sits between element and code.
    val SECTION_RANK = mapOf(
      1 to 0, 2 to 1, 3 to 2, 4 to 3, 5 to 4, 6 to 5, 7 to 6, 8 to 7, 9 to 8,
      12 to 9, 10 to 10, 11 to 11,
    )
    const val MAX_LOCALS = 50_000
  }
}

// ---------------------------------------------------------------------------
// Instruction decoding (load-time validation of immediates and structure)
// ---------------------------------------------------------------------------

/**
 * One decoded instruction. [a]/[b] carry immediates (indices, constants,
 * memarg align/offset); 0xFC-prefixed opcodes are stored as 0xFC00 + sub-op.
 * For block/loop/if, [elsePc]/[endPc] point at the matching else/end.
 */
private class Instr(
  val op: Int,
  val a: Long = 0,
  val b: Long = 0,
  val targets: IntArray? = null,
  val blockType: WasmFuncType? = null,
) {
  var elsePc: Int = -1
  var endPc: Int = -1
}

private fun decodeFunction(
  module: WasmModule,
  function: DefinedFunction,
  dataCount: Int?,
): List<Instr> {
  val funcType = module.types[function.typeIndex]
  val locals = funcType.params + function.localTypes
  val reader = Reader(function.body, 0, function.body.size)
  val instrs = mutableListOf<Instr>()
  // Open structured instructions: index into instrs, plus whether else was seen.
  val open = mutableListOf<Pair<Int, Boolean>>()

  fun blockType(): WasmFuncType {
    val value = reader.sleb(5)
    return when {
      value == -64L -> WasmFuncType(emptyList(), emptyList())
      value >= 0 -> {
        if (value > Int.MAX_VALUE || value.toInt() !in module.types.indices) {
          invalid("block type index $value out of range", reader.pos)
        }
        module.types[value.toInt()]
      }
      else -> {
        val type = when (value) {
          -1L -> WasmValueType.I32
          -2L -> WasmValueType.I64
          -3L -> WasmValueType.F32
          -4L -> WasmValueType.F64
          -16L -> WasmValueType.FUNCREF
          else -> invalid("invalid block type $value", reader.pos)
        }
        WasmFuncType(emptyList(), listOf(type))
      }
    }
  }

  fun branchDepth(): Int {
    val depth = reader.u32()
    if (depth < 0 || depth > open.size) {
      invalid("branch depth $depth exceeds nesting ${open.size}", reader.pos)
    }
    return depth
  }

  fun memarg(naturalAlign: Int): Instr {
    if (module.memoryType == null) invalid("memory instruction but module has no memory")
    val align = reader.u32()
    if (align >= 64) {
      fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
    }
    if (align < 0 || align > naturalAlign) {
      invalid("alignment $align exceeds natural alignment $naturalAlign", reader.pos)
    }
    val offset = reader.uleb(5)
    if (offset > 0xFFFF_FFFFL) invalid("memory offset out of range", reader.pos)
    return Instr(0, align.toLong(), offset)
  }

  while (true) {
    if (reader.remaining == 0) invalid("function body missing final end opcode")
    val opcodePos = reader.pos
    val opcode = reader.u8()
    when (opcode) {
      0x02, 0x03, 0x04 -> { // block, loop, if
        val type = blockType()
        open += instrs.size to false
        instrs += Instr(opcode, blockType = type)
      }
      0x05 -> { // else
        val (index, seenElse) = open.lastOrNull()
          ?: invalid("else without matching if", opcodePos)
        if (instrs[index].op != 0x04 || seenElse) invalid("else without matching if", opcodePos)
        open[open.lastIndex] = index to true
        instrs[index].elsePc = instrs.size
        instrs += Instr(opcode)
      }
      0x0B -> { // end
        if (open.isEmpty()) {
          if (reader.remaining != 0) invalid("trailing bytes after function end", reader.pos)
          return instrs
        }
        val (index, seenElse) = open.removeAt(open.lastIndex)
        val opener = instrs[index]
        if (opener.op == 0x04 && !seenElse) {
          val type = opener.blockType!!
          if (type.params != type.results) {
            invalid("if without else must have identical parameter and result types", opcodePos)
          }
        }
        opener.endPc = instrs.size
        instrs += Instr(opcode)
      }
      0x0C, 0x0D -> instrs += Instr(opcode, branchDepth().toLong()) // br, br_if
      0x0E -> { // br_table
        val count = reader.count("br_table target")
        val targets = IntArray(count) { branchDepth() }
        instrs += Instr(opcode, branchDepth().toLong(), targets = targets)
      }
      0x10 -> { // call
        val index = reader.u32()
        if (index !in module.funcTypes.indices) invalid("call target $index out of range", opcodePos)
        instrs += Instr(opcode, index.toLong())
      }
      0x11 -> { // call_indirect
        val typeIndex = reader.u32()
        val tableIndex = reader.u32()
        if (typeIndex !in module.types.indices) invalid("call_indirect type index out of range", opcodePos)
        if (tableIndex !in module.tableTypes.indices) invalid("call_indirect table index out of range", opcodePos)
        instrs += Instr(opcode, typeIndex.toLong(), tableIndex.toLong())
      }
      0x1C -> { // select (typed)
        val types = List(reader.count("select type")) {
          when (val byte = reader.u8()) {
            0x7F -> WasmValueType.I32
            0x7E -> WasmValueType.I64
            0x7D -> WasmValueType.F32
            0x7C -> WasmValueType.F64
            0x70 -> WasmValueType.FUNCREF
            else -> invalid("invalid select type 0x${byte.toString(16)}", reader.pos - 1)
          }
        }
        if (types.size != 1) invalid("typed select must declare exactly one type", opcodePos)
        instrs += Instr(opcode, types[0].ordinal.toLong())
      }
      0x20, 0x21, 0x22 -> { // local.get/set/tee
        val index = reader.u32()
        if (index !in locals.indices) invalid("local index $index out of range", opcodePos)
        instrs += Instr(opcode, index.toLong())
      }
      0x23, 0x24 -> { // global.get/set
        val index = reader.u32()
        val global = module.globals.getOrNull(index)
          ?: invalid("global index $index out of range", opcodePos)
        if (opcode == 0x24 && !global.mutable) {
          invalid("global.set on immutable global $index", opcodePos)
        }
        instrs += Instr(opcode, index.toLong())
      }
      0x25, 0x26 -> { // table.get/set
        val index = reader.u32()
        if (index !in module.tableTypes.indices) invalid("table index $index out of range", opcodePos)
        instrs += Instr(opcode, index.toLong())
      }
      in 0x28..0x3E -> { // loads and stores
        val natural = when (opcode) {
          0x28, 0x2A, 0x36, 0x38, 0x35, 0x3E -> 2
          0x29, 0x2B, 0x37, 0x39 -> 3
          0x2C, 0x2D, 0x30, 0x31, 0x3A, 0x3C -> 0
          else -> 1
        }
        val arg = memarg(natural)
        instrs += Instr(opcode, arg.a, arg.b)
      }
      0x3F, 0x40 -> { // memory.size/grow
        if (module.memoryType == null) invalid("memory instruction but module has no memory")
        val memIndex = reader.u32()
        if (memIndex != 0) fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
        instrs += Instr(opcode)
      }
      0x41 -> {
        val value = reader.sleb(5)
        if (value !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
          invalid("i32.const out of range", opcodePos)
        }
        instrs += Instr(opcode, value)
      }
      0x42 -> instrs += Instr(opcode, reader.sleb(10))
      0x43 -> instrs += Instr(opcode, reader.f32Bits().toLong())
      0x44 -> instrs += Instr(opcode, reader.f64Bits())
      0xD0 -> { // ref.null
        val heapType = reader.sleb(5)
        if (heapType != -16L) fail(WasmErrorKind.UNSUPPORTED, "only ref.null func is supported")
        instrs += Instr(opcode)
      }
      0xD2 -> { // ref.func
        val index = reader.u32()
        if (index !in module.funcTypes.indices) invalid("ref.func index $index out of range", opcodePos)
        instrs += Instr(opcode, index.toLong())
      }
      0xFC -> instrs += decodeMisc(reader, module, dataCount, opcodePos)
      0xFB, 0xFD, 0xFE -> fail(
        WasmErrorKind.UNSUPPORTED,
        "opcode prefix 0x${opcode.toString(16)} (GC/SIMD/atomics) is not supported",
        opcodePos,
      )
      0x00, 0x01, 0x0F, 0x1A, 0x1B, 0xD1, // unreachable, nop, return, drop, select, ref.is_null
      in 0x45..0xC4, // comparisons, arithmetic, conversions, sign extension
      -> instrs += Instr(opcode)
      else -> fail(
        WasmErrorKind.UNSUPPORTED,
        "opcode 0x${opcode.toString(16)} is not supported",
        opcodePos,
      )
    }
  }
}

private fun decodeMisc(
  reader: Reader,
  module: WasmModule,
  dataCount: Int?,
  opcodePos: Int,
): Instr {
  val sub = reader.u32()
  val op = 0xFC00 + sub
  fun memoryIndex() {
    if (module.memoryType == null) invalid("memory instruction but module has no memory")
    if (reader.u32() != 0) fail(WasmErrorKind.UNSUPPORTED, "multiple memories are not supported")
  }
  fun tableIndex(): Int {
    val index = reader.u32()
    if (index !in module.tableTypes.indices) invalid("table index $index out of range", opcodePos)
    return index
  }
  return when (sub) {
    in 0..7 -> Instr(op) // trunc_sat family
    8 -> { // memory.init
      val dataIndex = reader.u32()
      memoryIndex()
      val declared = dataCount
        ?: invalid("memory.init requires a data count section", opcodePos)
      if (dataIndex !in 0 until declared) invalid("data index $dataIndex out of range", opcodePos)
      Instr(op, dataIndex.toLong())
    }
    9 -> { // data.drop
      val dataIndex = reader.u32()
      val declared = dataCount
        ?: invalid("data.drop requires a data count section", opcodePos)
      if (dataIndex !in 0 until declared) invalid("data index $dataIndex out of range", opcodePos)
      Instr(op, dataIndex.toLong())
    }
    10 -> { memoryIndex(); memoryIndex(); Instr(op) } // memory.copy
    11 -> { memoryIndex(); Instr(op) } // memory.fill
    12 -> { // table.init
      val elemIndex = reader.u32()
      val table = tableIndex()
      if (elemIndex !in module.elemSegments.indices) {
        invalid("element index $elemIndex out of range", opcodePos)
      }
      Instr(op, elemIndex.toLong(), table.toLong())
    }
    13 -> { // elem.drop
      val elemIndex = reader.u32()
      if (elemIndex !in module.elemSegments.indices) {
        invalid("element index $elemIndex out of range", opcodePos)
      }
      Instr(op, elemIndex.toLong())
    }
    14 -> { // table.copy
      val dst = tableIndex()
      val src = tableIndex()
      Instr(op, dst.toLong(), src.toLong())
    }
    15, 16, 17 -> Instr(op, tableIndex().toLong()) // table.grow/size/fill
    else -> fail(WasmErrorKind.UNSUPPORTED, "misc opcode 0xFC $sub is not supported", opcodePos)
  }
}

// ---------------------------------------------------------------------------
// Execution state and numeric semantics
// ---------------------------------------------------------------------------

private class ExecState(private var fuelRemaining: Long) {
  var fuelUsed: Long = 0
    private set
  var depth: Int = 0

  fun consume(amount: Long) {
    if (amount > fuelRemaining) {
      fail(WasmErrorKind.FUEL_EXHAUSTED, "fuel budget exhausted ($fuelUsed units used)")
    }
    fuelRemaining -= amount
    fuelUsed += amount
  }
}

private class ControlFrame(
  val op: Int,
  val blockType: WasmFuncType,
  val stackBase: Int,
  val startPc: Int,
  val endPc: Int,
  val elsePc: Int,
  val isFunction: Boolean,
)

private fun defaultValue(type: WasmValueType): WasmValue =
  when (type) {
    WasmValueType.I32 -> WasmValue.I32(0)
    WasmValueType.I64 -> WasmValue.I64(0)
    WasmValueType.F32 -> WasmValue.F32(0f)
    WasmValueType.F64 -> WasmValue.F64(0.0)
    WasmValueType.FUNCREF -> WasmValue.FuncRef(null)
  }

private fun bool(value: Boolean): Int = if (value) 1 else 0

private fun evalI32Binary(op: Int, a: Int, b: Int): Int =
  when (op) {
    0x46 -> bool(a == b)
    0x47 -> bool(a != b)
    0x48 -> bool(a < b)
    0x49 -> bool(Integer.compareUnsigned(a, b) < 0)
    0x4A -> bool(a > b)
    0x4B -> bool(Integer.compareUnsigned(a, b) > 0)
    0x4C -> bool(a <= b)
    0x4D -> bool(Integer.compareUnsigned(a, b) <= 0)
    0x4E -> bool(a >= b)
    0x4F -> bool(Integer.compareUnsigned(a, b) >= 0)
    0x6A -> a + b
    0x6B -> a - b
    0x6C -> a * b
    0x6D -> {
      if (b == 0) trap("integer divide by zero")
      if (a == Int.MIN_VALUE && b == -1) trap("integer overflow")
      a / b
    }
    0x6E -> {
      if (b == 0) trap("integer divide by zero")
      Integer.divideUnsigned(a, b)
    }
    0x6F -> {
      if (b == 0) trap("integer divide by zero")
      a % b
    }
    0x70 -> {
      if (b == 0) trap("integer divide by zero")
      Integer.remainderUnsigned(a, b)
    }
    0x71 -> a and b
    0x72 -> a or b
    0x73 -> a xor b
    0x74 -> a shl (b and 31)
    0x75 -> a shr (b and 31)
    0x76 -> a ushr (b and 31)
    0x77 -> Integer.rotateLeft(a, b)
    0x78 -> Integer.rotateRight(a, b)
    else -> invalid("undecoded i32 opcode 0x${op.toString(16)}")
  }

private fun evalI64Binary(op: Int, a: Long, b: Long): WasmValue =
  when (op) {
    in 0x51..0x5A -> WasmValue.I32(
      when (op) {
        0x51 -> bool(a == b)
        0x52 -> bool(a != b)
        0x53 -> bool(a < b)
        0x54 -> bool(java.lang.Long.compareUnsigned(a, b) < 0)
        0x55 -> bool(a > b)
        0x56 -> bool(java.lang.Long.compareUnsigned(a, b) > 0)
        0x57 -> bool(a <= b)
        0x58 -> bool(java.lang.Long.compareUnsigned(a, b) <= 0)
        0x59 -> bool(a >= b)
        else -> bool(java.lang.Long.compareUnsigned(a, b) >= 0)
      },
    )
    else -> WasmValue.I64(
      when (op) {
        0x7C -> a + b
        0x7D -> a - b
        0x7E -> a * b
        0x7F -> {
          if (b == 0L) trap("integer divide by zero")
          if (a == Long.MIN_VALUE && b == -1L) trap("integer overflow")
          a / b
        }
        0x80 -> {
          if (b == 0L) trap("integer divide by zero")
          java.lang.Long.divideUnsigned(a, b)
        }
        0x81 -> {
          if (b == 0L) trap("integer divide by zero")
          a % b
        }
        0x82 -> {
          if (b == 0L) trap("integer divide by zero")
          java.lang.Long.remainderUnsigned(a, b)
        }
        0x83 -> a and b
        0x84 -> a or b
        0x85 -> a xor b
        0x86 -> a shl (b.toInt() and 63)
        0x87 -> a shr (b.toInt() and 63)
        0x88 -> a ushr (b.toInt() and 63)
        0x89 -> java.lang.Long.rotateLeft(a, b.toInt())
        0x8A -> java.lang.Long.rotateRight(a, b.toInt())
        else -> invalid("undecoded i64 opcode 0x${op.toString(16)}")
      },
    )
  }

private fun evalI32Unary(op: Int, a: Int): Int =
  when (op) {
    0x67 -> Integer.numberOfLeadingZeros(a)
    0x68 -> Integer.numberOfTrailingZeros(a)
    0x69 -> Integer.bitCount(a)
    else -> invalid("undecoded i32 unary opcode 0x${op.toString(16)}")
  }

private fun evalI64Unary(op: Int, a: Long): Long =
  when (op) {
    0x79 -> java.lang.Long.numberOfLeadingZeros(a).toLong()
    0x7A -> java.lang.Long.numberOfTrailingZeros(a).toLong()
    0x7B -> java.lang.Long.bitCount(a).toLong()
    else -> invalid("undecoded i64 unary opcode 0x${op.toString(16)}")
  }

private fun wasmMin(a: Double, b: Double): Double =
  when {
    a.isNaN() || b.isNaN() -> Double.NaN
    a == b -> if (a.toRawBits() < 0 || b.toRawBits() < 0) -0.0 else 0.0
    else -> minOf(a, b)
  }

private fun wasmMax(a: Double, b: Double): Double =
  when {
    a.isNaN() || b.isNaN() -> Double.NaN
    a == b -> if (a.toRawBits() < 0 && b.toRawBits() < 0) -0.0 else 0.0
    else -> maxOf(a, b)
  }

private fun evalF32Binary(op: Int, a: Float, b: Float): WasmValue =
  when (op) {
    in 0x5B..0x60 -> WasmValue.I32(
      when (op) {
        0x5B -> bool(a == b)
        0x5C -> bool(a != b)
        0x5D -> bool(a < b)
        0x5E -> bool(a > b)
        0x5F -> bool(a <= b)
        else -> bool(a >= b)
      },
    )
    else -> WasmValue.F32(
      when (op) {
        0x92 -> a + b
        0x93 -> a - b
        0x94 -> a * b
        0x95 -> a / b
        0x96 -> wasmMin(a.toDouble(), b.toDouble()).toFloat()
        0x97 -> wasmMax(a.toDouble(), b.toDouble()).toFloat()
        0x98 -> Math.copySign(a, b)
        else -> invalid("undecoded f32 opcode 0x${op.toString(16)}")
      },
    )
  }

private fun evalF64Binary(op: Int, a: Double, b: Double): WasmValue =
  when (op) {
    in 0x61..0x66 -> WasmValue.I32(
      when (op) {
        0x61 -> bool(a == b)
        0x62 -> bool(a != b)
        0x63 -> bool(a < b)
        0x64 -> bool(a > b)
        0x65 -> bool(a <= b)
        else -> bool(a >= b)
      },
    )
    else -> WasmValue.F64(
      when (op) {
        0xA0 -> a + b
        0xA1 -> a - b
        0xA2 -> a * b
        0xA3 -> a / b
        0xA4 -> wasmMin(a, b)
        0xA5 -> wasmMax(a, b)
        0xA6 -> Math.copySign(a, b)
        else -> invalid("undecoded f64 opcode 0x${op.toString(16)}")
      },
    )
  }

private fun truncToZero(a: Double): Double =
  if (a >= 0.0 || a.isNaN()) Math.floor(a) else Math.ceil(a)

private fun evalF32Unary(op: Int, a: Float): Float =
  when (op) {
    0x8B -> Math.abs(a)
    0x8C -> -a
    0x8D -> Math.ceil(a.toDouble()).toFloat()
    0x8E -> Math.floor(a.toDouble()).toFloat()
    0x8F -> truncToZero(a.toDouble()).toFloat()
    0x90 -> Math.rint(a.toDouble()).toFloat()
    0x91 -> Math.sqrt(a.toDouble()).toFloat()
    else -> invalid("undecoded f32 unary opcode 0x${op.toString(16)}")
  }

private fun evalF64Unary(op: Int, a: Double): Double =
  when (op) {
    0x99 -> Math.abs(a)
    0x9A -> -a
    0x9B -> Math.ceil(a)
    0x9C -> Math.floor(a)
    0x9D -> truncToZero(a)
    0x9E -> Math.rint(a)
    0x9F -> Math.sqrt(a)
    else -> invalid("undecoded f64 unary opcode 0x${op.toString(16)}")
  }

private fun truncToI32(value: Double, unsigned: Boolean, saturate: Boolean): Int {
  if (value.isNaN()) {
    if (saturate) return 0
    trap("invalid conversion to integer")
  }
  val truncated = truncToZero(value)
  return if (unsigned) {
    when {
      truncated > 4294967295.0 ->
        if (saturate) -1 else trap("integer overflow")
      truncated < 0.0 ->
        if (saturate) 0 else trap("integer overflow")
      else -> truncated.toLong().toInt()
    }
  } else {
    when {
      truncated > Int.MAX_VALUE.toDouble() ->
        if (saturate) Int.MAX_VALUE else trap("integer overflow")
      truncated < Int.MIN_VALUE.toDouble() ->
        if (saturate) Int.MIN_VALUE else trap("integer overflow")
      else -> truncated.toInt()
    }
  }
}

private fun truncToI64(value: Double, unsigned: Boolean, saturate: Boolean): Long {
  if (value.isNaN()) {
    if (saturate) return 0L
    trap("invalid conversion to integer")
  }
  val truncated = truncToZero(value)
  return if (unsigned) {
    when {
      truncated >= 18446744073709551616.0 ->
        if (saturate) -1L else trap("integer overflow")
      truncated < 0.0 ->
        if (saturate) 0L else trap("integer overflow")
      truncated < 9223372036854775808.0 -> truncated.toLong()
      else -> (truncated - 9223372036854775808.0).toLong() + Long.MIN_VALUE
    }
  } else {
    when {
      truncated >= 9223372036854775808.0 ->
        if (saturate) Long.MAX_VALUE else trap("integer overflow")
      truncated < -9223372036854775808.0 ->
        if (saturate) Long.MIN_VALUE else trap("integer overflow")
      else -> truncated.toLong()
    }
  }
}

private fun unsignedI64ToF64(value: Long): Double =
  if (value >= 0) {
    value.toDouble()
  } else {
    (value ushr 1).toDouble() * 2.0 + (value and 1L).toDouble()
  }

private fun evalConversion(op: Int, value: WasmValue): WasmValue {
  fun i32(): Int = (value as? WasmValue.I32)?.value
    ?: fail(WasmErrorKind.TYPE_MISMATCH, "conversion expects i32")
  fun i64(): Long = (value as? WasmValue.I64)?.value
    ?: fail(WasmErrorKind.TYPE_MISMATCH, "conversion expects i64")
  fun f32(): Float = (value as? WasmValue.F32)?.value
    ?: fail(WasmErrorKind.TYPE_MISMATCH, "conversion expects f32")
  fun f64(): Double = (value as? WasmValue.F64)?.value
    ?: fail(WasmErrorKind.TYPE_MISMATCH, "conversion expects f64")
  return when (op) {
    0xA7 -> WasmValue.I32(i64().toInt())
    0xA8 -> WasmValue.I32(truncToI32(f32().toDouble(), unsigned = false, saturate = false))
    0xA9 -> WasmValue.I32(truncToI32(f32().toDouble(), unsigned = true, saturate = false))
    0xAA -> WasmValue.I32(truncToI32(f64(), unsigned = false, saturate = false))
    0xAB -> WasmValue.I32(truncToI32(f64(), unsigned = true, saturate = false))
    0xAC -> WasmValue.I64(i32().toLong())
    0xAD -> WasmValue.I64(i32().toLong() and 0xFFFF_FFFFL)
    0xAE -> WasmValue.I64(truncToI64(f32().toDouble(), unsigned = false, saturate = false))
    0xAF -> WasmValue.I64(truncToI64(f32().toDouble(), unsigned = true, saturate = false))
    0xB0 -> WasmValue.I64(truncToI64(f64(), unsigned = false, saturate = false))
    0xB1 -> WasmValue.I64(truncToI64(f64(), unsigned = true, saturate = false))
    0xB2 -> WasmValue.F32(i32().toFloat())
    0xB3 -> WasmValue.F32((i32().toLong() and 0xFFFF_FFFFL).toFloat())
    0xB4 -> WasmValue.F32(i64().toFloat())
    0xB5 -> WasmValue.F32(unsignedI64ToF64(i64()).toFloat())
    0xB6 -> WasmValue.F32(f64().toFloat())
    0xB7 -> WasmValue.F64(i32().toDouble())
    0xB8 -> WasmValue.F64((i32().toLong() and 0xFFFF_FFFFL).toDouble())
    0xB9 -> WasmValue.F64(i64().toDouble())
    0xBA -> WasmValue.F64(unsignedI64ToF64(i64()))
    0xBB -> WasmValue.F64(f32().toDouble())
    0xBC -> WasmValue.I32(f32().toRawBits())
    0xBD -> WasmValue.I64(f64().toRawBits())
    0xBE -> WasmValue.F32(Float.fromBits(i32()))
    0xBF -> WasmValue.F64(Double.fromBits(i64()))
    0xC0 -> WasmValue.I32((i32() shl 24) shr 24)
    0xC1 -> WasmValue.I32((i32() shl 16) shr 16)
    0xC2 -> WasmValue.I64((i64() shl 56) shr 56)
    0xC3 -> WasmValue.I64((i64() shl 48) shr 48)
    0xC4 -> WasmValue.I64((i64() shl 32) shr 32)
    0xFC00 -> WasmValue.I32(truncToI32(f32().toDouble(), unsigned = false, saturate = true))
    0xFC01 -> WasmValue.I32(truncToI32(f32().toDouble(), unsigned = true, saturate = true))
    0xFC02 -> WasmValue.I32(truncToI32(f64(), unsigned = false, saturate = true))
    0xFC03 -> WasmValue.I32(truncToI32(f64(), unsigned = true, saturate = true))
    0xFC04 -> WasmValue.I64(truncToI64(f32().toDouble(), unsigned = false, saturate = true))
    0xFC05 -> WasmValue.I64(truncToI64(f32().toDouble(), unsigned = true, saturate = true))
    0xFC06 -> WasmValue.I64(truncToI64(f64(), unsigned = false, saturate = true))
    0xFC07 -> WasmValue.I64(truncToI64(f64(), unsigned = true, saturate = true))
    else -> invalid("undecoded conversion opcode 0x${op.toString(16)}")
  }
}
