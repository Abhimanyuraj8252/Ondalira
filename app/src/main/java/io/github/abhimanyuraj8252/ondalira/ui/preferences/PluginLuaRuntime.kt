// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Restricted Lua interpreter for Ondalira plugins, written in pure Kotlin
 * (no new dependencies, no Android types) so it is unit-testable on the JVM
 * and safe to run in-process for untrusted plugin scripts.
 *
 * Supported language subset (Lua 5.x flavoured):
 * - local/global variables, numbers (double), strings, booleans, nil
 * - tables as arrays and maps: constructors, indexing, `#` length border,
 *   `pairs` / `ipairs` / `next`
 * - functions, closures/upvalues, varargs (`...`, `select`), multiple
 *   return values, method definitions/calls (`a:b()`), recursion
 * - `if/elseif/else`, `while`, `repeat/until`, numeric and generic `for`,
 *   `do/end`, `return`, `break`
 * - arithmetic (`+ - * / // % ^`), concatenation (`..`), comparison
 *   (`== ~= < <= > >=`), logic (`and or not`), bitwise (`& | ~ << >>`),
 *   length (`#`), unary minus; numeric strings coerce in arithmetic as in Lua
 * - libraries: `string` (len/upper/lower/sub/rep/find-plain/format/byte/
 *   char/reverse), `math` (floor/ceil/abs/sqrt/sin/cos/tan/asin/acos/atan/
 *   exp/log/max/min/fmod/modf/type, pi/huge), `table`
 *   (insert/remove/concat/pack/unpack/sort), and the globals `print`
 *   (captured), `tostring`, `tonumber`, `type`, `pairs`, `ipairs`, `next`,
 *   `select`, `error`, `assert`, `pcall`, `rawget`, `rawset`, `rawequal`,
 *   `unpack`, `_G`, `_VERSION`. String values index into the string library,
 *   so `"abc":upper()` works.
 *
 * Deliberately absent (evaluate to `nil`, never provided): `os`, `io`,
 * `require`, `loadfile`, `load`, `dofile`, `coroutine`, `debug`, `package`,
 * metatables (`setmetatable`/`getmetatable`), `goto`, and pattern matching
 * (`string.find` is plain-text only). There is no filesystem, network or
 * reflection access of any kind; the only way out is the host bridge below.
 *
 * Host bridge, available to scripts as the global table `ondalira`:
 * - `ondalira.command(name, argsTable)` calls the host-supplied callback
 *   with the command name and the args table converted to a
 *   `Map<String, Any?>` (numeric keys stringified, nested pure-array tables
 *   become `List`s) and returns the callback's result converted back to Lua
 *   (null/Boolean/Number/String/Map/Iterable/Array). With no callback
 *   registered it raises a Lua error. A callback exception becomes a Lua
 *   error (catchable with `pcall`), except coroutine cancellation, which is
 *   rethrown.
 * - `ondalira.log(...)` appends a line to [Outcome.logs] (like `print`).
 *
 * Entry convention: the top-level chunk always runs first (so definitions
 * register). Then, if the script defined a global `onAction` function and an
 * action was supplied (or neither action nor position was supplied), it is
 * called as `onAction(ctxTable, action)`; otherwise, if it defined
 * `onPosition`, that is called as `onPosition(positionMs)`. Supplying an
 * action/position the script has no handler for is an error outcome. When no
 * entry function is called, the chunk's own `return` value is the result.
 *
 * Safety: every run is bounded by [Limits] — a step/fuel budget (fatal, not
 * catchable by `pcall`), a call-depth cap, and string/table/source/output
 * size caps. [run] never throws for script problems; it returns a structured
 * [Outcome] with `ok=false`, an error message and, when known, a 1-based
 * source line. Value conversion out of Lua: nil→null, boolean→Boolean,
 * integral number→Long, other number→Double, string→String, pure-array
 * table→List, other table→Map<String, Any?>, function→"<function>".
 */
object PluginLuaRuntime {

  /** Resource bounds for one run. Values are coerced into sane ranges. */
  data class Limits(
    /** Max interpreter steps (statements, expressions, loop iterations, calls). */
    val fuel: Int = 100_000,
    /** Max nested Lua/builtin call depth. */
    val maxCallDepth: Int = 64,
    /** Max length of any string the script creates. */
    val maxStringLength: Int = 65_536,
    /** Max entries in any one table the script creates. */
    val maxTableSize: Int = 10_000,
    /** Max script source length in characters. */
    val maxSourceLength: Int = 262_144,
    /** Max captured `print`/`ondalira.log` lines; extras are dropped. */
    val maxOutputLines: Int = 256,
  )

  /** Structured result of [run]; script failures are values, not exceptions. */
  data class Outcome(
    val ok: Boolean,
    /** Converted return value of the entry function or chunk; null on error/nil. */
    val value: Any?,
    /** Captured `print` / `ondalira.log` lines, in order. */
    val logs: List<String>,
    /** Error message when [ok] is false, otherwise null. */
    val error: String?,
    /** 1-based source line of the error when known, otherwise null. */
    val errorLine: Int?,
    /** Interpreter steps consumed (never exceeds the fuel limit by much). */
    val stepsUsed: Int,
    /** True when output lines were dropped past [Limits.maxOutputLines]. */
    val outputTruncated: Boolean,
  )

  /**
   * Runs [source] under [limits]. [hostCommand] backs `ondalira.command`;
   * [onLog] is invoked for each captured output line as it is produced.
   * [context] becomes the `ctx` table passed to `onAction(ctx, action)`;
   * [action] and [positionMs] select the entry handler as documented above.
   */
  fun run(
    source: String,
    hostCommand: ((name: String, args: Map<String, Any?>) -> Any?)? = null,
    limits: Limits = Limits(),
    context: Map<String, Any?> = emptyMap(),
    action: String? = null,
    positionMs: Long? = null,
    onLog: ((String) -> Unit)? = null,
  ): Outcome {
    val lim = coerce(limits)
    if (source.length > lim.maxSourceLength) {
      return Outcome(
        ok = false,
        value = null,
        logs = emptyList(),
        error = "script source too large (${source.length} > ${lim.maxSourceLength} chars)",
        errorLine = null,
        stepsUsed = 0,
        outputTruncated = false,
      )
    }
    val interp = Interpreter(lim, hostCommand, onLog)
    return try {
      val chunk = Parser(Lexer(source).tokenize()).parseChunk()
      val chunkScope = Scope(parent = null, varargs = emptyList(), functionBoundary = true)
      var result: LuaValue = LuaNil
      try {
        interp.execBlock(chunk, chunkScope)
      } catch (ret: ReturnSignal) {
        result = ret.values.firstOrNull() ?: LuaNil
      }
      val onAction = interp.globalValue("onAction")
      val onPosition = interp.globalValue("onPosition")
      when {
        action != null -> {
          if (onAction !is LuaFunc) {
            throw LuaError("script does not define onAction(ctx, action)", 0)
          }
          val ctx = interp.kotlinToLua(context, 0)
          result = interp.callValue(onAction, listOf(ctx, LuaStr(action)), 0).firstOrNull() ?: LuaNil
        }
        positionMs != null -> {
          if (onPosition !is LuaFunc) {
            throw LuaError("script does not define onPosition(ms)", 0)
          }
          result =
            interp.callValue(onPosition, listOf(LuaNum(positionMs.toDouble())), 0).firstOrNull()
              ?: LuaNil
        }
        onAction is LuaFunc -> {
          val ctx = interp.kotlinToLua(context, 0)
          result = interp.callValue(onAction, listOf(ctx, LuaStr("")), 0).firstOrNull() ?: LuaNil
        }
        onPosition is LuaFunc -> {
          result = interp.callValue(onPosition, listOf(LuaNum(0.0)), 0).firstOrNull() ?: LuaNil
        }
        else -> Unit // plain top-level script; result already holds its return value
      }
      Outcome(
        ok = true,
        value = interp.luaToKotlin(result, 0),
        logs = interp.logs.toList(),
        error = null,
        errorLine = null,
        stepsUsed = interp.steps,
        outputTruncated = interp.outputTruncated,
      )
    } catch (e: LuaError) {
      Outcome(
        ok = false,
        value = null,
        logs = interp.logs.toList(),
        error = e.message,
        errorLine = e.line.takeIf { it > 0 },
        stepsUsed = interp.steps,
        outputTruncated = interp.outputTruncated,
      )
    } catch (e: StackOverflowError) {
      Outcome(
        ok = false,
        value = null,
        logs = interp.logs.toList(),
        error = "script nesting too deep (stack overflow)",
        errorLine = null,
        stepsUsed = interp.steps,
        outputTruncated = interp.outputTruncated,
      )
    } catch (e: Exception) {
      if (isCancellation(e)) throw e
      Outcome(
        ok = false,
        value = null,
        logs = interp.logs.toList(),
        error = "internal runtime error: ${e.message ?: e.javaClass.simpleName}",
        errorLine = null,
        stepsUsed = interp.steps,
        outputTruncated = interp.outputTruncated,
      )
    }
  }

  /** Syntax-checks [source] without running it; returns the error or null if valid. */
  fun check(source: String, limits: Limits = Limits()): String? {
    val lim = coerce(limits)
    if (source.length > lim.maxSourceLength) {
      return "script source too large (${source.length} > ${lim.maxSourceLength} chars)"
    }
    return try {
      Parser(Lexer(source).tokenize()).parseChunk()
      null
    } catch (e: LuaError) {
      if (e.line > 0) "line ${e.line}: ${e.message}" else e.message
    } catch (e: StackOverflowError) {
      "script nesting too deep (stack overflow)"
    }
  }

  private fun coerce(limits: Limits): Limits =
    Limits(
      fuel = limits.fuel.coerceIn(1, 10_000_000),
      maxCallDepth = limits.maxCallDepth.coerceIn(1, 256),
      maxStringLength = limits.maxStringLength.coerceIn(16, 1_000_000),
      maxTableSize = limits.maxTableSize.coerceIn(16, 100_000),
      maxSourceLength = limits.maxSourceLength.coerceIn(1, 4_000_000),
      maxOutputLines = limits.maxOutputLines.coerceIn(0, 10_000),
    )

  private fun isCancellation(e: Throwable): Boolean =
    e is InterruptedException || e.javaClass.name == "kotlinx.coroutines.CancellationException"
}

// ---------------------------------------------------------------------------
// Values
// ---------------------------------------------------------------------------

private sealed interface LuaValue

private object LuaNil : LuaValue

private data class LuaBool(val v: Boolean) : LuaValue

private data class LuaNum(val v: Double) : LuaValue

private data class LuaStr(val v: String) : LuaValue

private sealed interface LuaFunc : LuaValue

private class LuaClosure(
  val params: List<String>,
  val vararg: Boolean,
  val body: List<Stmt>,
  val env: Scope,
) : LuaFunc

private class LuaBuiltin(
  val name: String,
  val fn: (Interpreter, List<LuaValue>) -> List<LuaValue>,
) : LuaFunc

/** Table key with Lua equality: numbers/strings/booleans by value, rest by identity. */
private class LuaKey(val value: LuaValue) {
  override fun equals(other: Any?): Boolean {
    if (other !is LuaKey) return false
    val a = value
    val b = other.value
    return when {
      a is LuaNum && b is LuaNum -> a.v == b.v
      a is LuaStr && b is LuaStr -> a.v == b.v
      a is LuaBool && b is LuaBool -> a.v == b.v
      else -> a === b
    }
  }

  override fun hashCode(): Int =
    when (val v = value) {
      is LuaNum -> (if (v.v == 0.0) 0.0 else v.v).hashCode()
      is LuaStr -> v.v.hashCode()
      is LuaBool -> v.v.hashCode()
      else -> System.identityHashCode(v)
    }
}

private class LuaTable : LuaValue {
  val map = LinkedHashMap<LuaKey, LuaValue>()

  fun get(key: LuaValue): LuaValue = map[LuaKey(normalize(key))] ?: LuaNil

  fun rawSet(key: LuaValue, value: LuaValue) {
    val k = LuaKey(normalize(key))
    if (value is LuaNil) map.remove(k) else map[k] = value
  }

  /** Lua `#` border: count of contiguous integer keys starting at 1. */
  fun border(): Int {
    var n = 0
    while (map.containsKey(LuaKey(LuaNum((n + 1).toDouble())))) n++
    return n
  }

  private fun normalize(key: LuaValue): LuaValue =
    if (key is LuaNum && key.v == 0.0) LuaNum(0.0) else key
}

/** Lexical scope; closures capture the scope object, giving real upvalues. */
private class Scope(
  val parent: Scope?,
  val varargs: List<LuaValue>? = null,
  val functionBoundary: Boolean = false,
) {
  val vars = HashMap<String, LuaValue>()

  fun findScope(name: String): Scope? {
    var s: Scope? = this
    while (s != null) {
      if (s.vars.containsKey(name)) return s
      s = s.parent
    }
    return null
  }

  fun lookupVarargs(): List<LuaValue>? {
    var s: Scope? = this
    while (s != null) {
      if (s.varargs != null) return s.varargs
      if (s.functionBoundary) return null
      s = s.parent
    }
    return null
  }
}

private class LuaError(message: String, val line: Int, val fatal: Boolean = false) :
  Exception(message)

private class ReturnSignal(val values: List<LuaValue>) : Exception()

private object BreakSignal : Exception()

// ---------------------------------------------------------------------------
// Lexer
// ---------------------------------------------------------------------------

private enum class TokKind {
  NAME,
  NUMBER,
  STRING,
  SYM,
  EOF,
}

private data class Tok(val kind: TokKind, val text: String, val num: Double, val line: Int)

private val LUA_KEYWORDS =
  setOf(
    "and", "break", "do", "else", "elseif", "end", "false", "for", "function",
    "goto", "if", "in", "local", "nil", "not", "or", "repeat", "return",
    "then", "true", "until", "while",
  )

private class Lexer(private val src: String) {
  private var pos = 0
  private var line = 1

  fun tokenize(): List<Tok> {
    val out = ArrayList<Tok>()
    while (true) {
      skipSpaceAndComments()
      if (pos >= src.length) break
      val startLine = line
      val c = src[pos]
      when {
        c.isLetter() || c == '_' -> {
          val start = pos
          while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
          out.add(Tok(TokKind.NAME, src.substring(start, pos), 0.0, startLine))
        }
        c.isDigit() || (c == '.' && pos + 1 < src.length && src[pos + 1].isDigit()) ->
          out.add(readNumber(startLine))
        c == '"' || c == '\'' -> out.add(Tok(TokKind.STRING, readQuoted(c, startLine), 0.0, startLine))
        c == '[' && longBracketLevel(pos) >= 0 ->
          out.add(Tok(TokKind.STRING, readLongString(startLine), 0.0, startLine))
        else -> out.add(readSymbol(startLine))
      }
    }
    out.add(Tok(TokKind.EOF, "<eof>", 0.0, line))
    return out
  }

  private fun fail(message: String, atLine: Int = line): Nothing = throw LuaError(message, atLine)

  private fun skipSpaceAndComments() {
    while (pos < src.length) {
      val c = src[pos]
      when {
        c == '\n' -> {
          line++
          pos++
        }
        c.isWhitespace() -> pos++
        c == '-' && pos + 1 < src.length && src[pos + 1] == '-' -> {
          val commentLine = line
          pos += 2
          val level = if (pos < src.length && src[pos] == '[') longBracketLevel(pos) else -1
          if (level >= 0) {
            readLongBracket(level, commentLine) // discard block comment body
          } else {
            while (pos < src.length && src[pos] != '\n') pos++
          }
        }
        else -> return
      }
    }
  }

  /** Level of a long bracket opening at [at] (`[[`=0, `[=[`=1…), or -1 if none. */
  private fun longBracketLevel(at: Int): Int {
    if (at >= src.length || src[at] != '[') return -1
    var i = at + 1
    var level = 0
    while (i < src.length && src[i] == '=') {
      level++
      i++
    }
    return if (i < src.length && src[i] == '[') level else -1
  }

  /** Consumes a long bracket (pos must be at its `[`) and returns its body. */
  private fun readLongBracket(level: Int, startLine: Int): String {
    pos += level + 2 // '[', '='*level, '['
    if (pos < src.length && src[pos] == '\n') {
      pos++
      line++
    } else if (pos + 1 < src.length && src[pos] == '\r' && src[pos + 1] == '\n') {
      pos += 2
      line++
    }
    val close = "]" + "=".repeat(level) + "]"
    val end = src.indexOf(close, pos)
    if (end < 0) fail("unfinished long string/comment", startLine)
    val body = src.substring(pos, end)
    line += body.count { it == '\n' }
    pos = end + close.length
    return body
  }

  private fun readLongString(startLine: Int): String =
    readLongBracket(longBracketLevel(pos), startLine)

  private fun readQuoted(quote: Char, startLine: Int): String {
    pos++ // opening quote
    val sb = StringBuilder()
    while (true) {
      if (pos >= src.length) fail("unfinished string", startLine)
      val c = src[pos]
      when {
        c == quote -> {
          pos++
          return sb.toString()
        }
        c == '\n' -> fail("unfinished string", startLine)
        c == '\\' -> {
          pos++
          if (pos >= src.length) fail("unfinished string", startLine)
          val e = src[pos]
          pos++
          when (e) {
            'n' -> sb.append('\n')
            't' -> sb.append('\t')
            'r' -> sb.append('\r')
            'a' -> sb.append('\u0007')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'v' -> sb.append('\u000B')
            '\\' -> sb.append('\\')
            '"' -> sb.append('"')
            '\'' -> sb.append('\'')
            '\n' -> {
              sb.append('\n')
              line++
            }
            'x' -> {
              if (pos + 2 > src.length) fail("hexadecimal digit expected", startLine)
              val hex = src.substring(pos, pos + 2)
              val code = hex.toIntOrNull(16) ?: fail("hexadecimal digit expected", startLine)
              sb.append(code.toChar())
              pos += 2
            }
            'u' -> {
              if (pos >= src.length || src[pos] != '{') fail("missing '{' in \\u escape", startLine)
              val close = src.indexOf('}', pos)
              if (close < 0) fail("missing '}' in \\u escape", startLine)
              val code =
                src.substring(pos + 1, close).toIntOrNull(16)
                  ?: fail("invalid \\u escape", startLine)
              if (code !in 0..0x10FFFF) fail("\\u escape out of range", startLine)
              sb.appendCodePoint(code)
              pos = close + 1
            }
            'z' -> {
              while (pos < src.length && src[pos].isWhitespace()) {
                if (src[pos] == '\n') line++
                pos++
              }
            }
            in '0'..'9' -> {
              var digits = e.toString()
              while (digits.length < 3 && pos < src.length && src[pos].isDigit()) {
                digits += src[pos]
                pos++
              }
              val code = digits.toInt()
              if (code > 255) fail("decimal escape too large", startLine)
              sb.append(code.toChar())
            }
            else -> fail("invalid escape sequence '\\$e'", startLine)
          }
        }
        else -> {
          sb.append(c)
          pos++
        }
      }
    }
  }

  private fun readNumber(startLine: Int): Tok {
    val start = pos
    if (src[pos] == '0' && pos + 1 < src.length && (src[pos + 1] == 'x' || src[pos + 1] == 'X')) {
      pos += 2
      val hexStart = pos
      while (pos < src.length && (src[pos].isDigit() || src[pos].lowercaseChar() in 'a'..'f')) pos++
      if (pos == hexStart) fail("malformed number", startLine)
      val text = src.substring(start, pos)
      val value =
        text.substring(2).toLongOrNull(16)?.toDouble()
          ?: fail("malformed number '$text'", startLine)
      return Tok(TokKind.NUMBER, text, value, startLine)
    }
    while (pos < src.length && src[pos].isDigit()) pos++
    if (pos < src.length && src[pos] == '.' && !(pos + 1 < src.length && src[pos + 1] == '.')) {
      pos++
      while (pos < src.length && src[pos].isDigit()) pos++
    }
    if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
      var i = pos + 1
      if (i < src.length && (src[i] == '+' || src[i] == '-')) i++
      if (i < src.length && src[i].isDigit()) {
        pos = i
        while (pos < src.length && src[pos].isDigit()) pos++
      }
    }
    val text = src.substring(start, pos)
    val value = text.toDoubleOrNull() ?: fail("malformed number '$text'", startLine)
    return Tok(TokKind.NUMBER, text, value, startLine)
  }

  private fun readSymbol(startLine: Int): Tok {
    val three = if (pos + 3 <= src.length) src.substring(pos, pos + 3) else ""
    if (three == "...") {
      pos += 3
      return Tok(TokKind.SYM, "...", 0.0, startLine)
    }
    val two = if (pos + 2 <= src.length) src.substring(pos, pos + 2) else ""
    if (two in setOf("..", "//", "==", "~=", "<=", ">=", "<<", ">>")) {
      pos += 2
      return Tok(TokKind.SYM, two, 0.0, startLine)
    }
    val c = src[pos]
    if (c in "+-*/%^#=<>(){}[];:,.&|~") {
      pos++
      return Tok(TokKind.SYM, c.toString(), 0.0, startLine)
    }
    fail("unexpected character '$c'", startLine)
  }
}

// ---------------------------------------------------------------------------
// AST
// ---------------------------------------------------------------------------

private sealed interface Stmt {
  val line: Int
}

private data class LocalDecl(
  val names: List<String>,
  val exprs: List<Expr>,
  override val line: Int,
) : Stmt

private data class LocalFunc(val name: String, val func: FuncExpr, override val line: Int) : Stmt

private data class Assign(
  val targets: List<Expr>,
  val exprs: List<Expr>,
  override val line: Int,
) : Stmt

private data class CallStmt(val expr: Expr, override val line: Int) : Stmt

private data class DoBlock(val body: List<Stmt>, override val line: Int) : Stmt

private data class WhileStmt(
  val cond: Expr,
  val body: List<Stmt>,
  override val line: Int,
) : Stmt

private data class RepeatStmt(
  val body: List<Stmt>,
  val cond: Expr,
  override val line: Int,
) : Stmt

private data class IfStmt(
  val branches: List<Pair<Expr, List<Stmt>>>,
  val elseBody: List<Stmt>,
  override val line: Int,
) : Stmt

private data class NumericFor(
  val name: String,
  val start: Expr,
  val limit: Expr,
  val step: Expr?,
  val body: List<Stmt>,
  override val line: Int,
) : Stmt

private data class GenericFor(
  val names: List<String>,
  val exprs: List<Expr>,
  val body: List<Stmt>,
  override val line: Int,
) : Stmt

private data class ReturnStmt(val exprs: List<Expr>, override val line: Int) : Stmt

private data class BreakStmt(override val line: Int) : Stmt

private sealed interface Expr {
  val line: Int
}

private data class NilLit(override val line: Int) : Expr

private data class BoolLit(val v: Boolean, override val line: Int) : Expr

private data class NumLit(val v: Double, override val line: Int) : Expr

private data class StrLit(val v: String, override val line: Int) : Expr

private data class VarargExpr(override val line: Int) : Expr

private data class NameExpr(val name: String, override val line: Int) : Expr

private data class IndexExpr(val obj: Expr, val key: Expr, override val line: Int) : Expr

private data class CallExpr(val fn: Expr, val args: List<Expr>, override val line: Int) : Expr

private data class MethodCallExpr(
  val obj: Expr,
  val name: String,
  val args: List<Expr>,
  override val line: Int,
) : Expr

private data class FuncExpr(
  val params: List<String>,
  val vararg: Boolean,
  val body: List<Stmt>,
  override val line: Int,
) : Expr

private sealed interface TableField

private data class PosField(val expr: Expr) : TableField

private data class NamedField(val name: String, val expr: Expr) : TableField

private data class KeyedField(val key: Expr, val expr: Expr) : TableField

private data class TableCtor(val fields: List<TableField>, override val line: Int) : Expr

private data class BinExpr(
  val op: String,
  val left: Expr,
  val right: Expr,
  override val line: Int,
) : Expr

private data class UnExpr(val op: String, val expr: Expr, override val line: Int) : Expr

private data class ParenExpr(val expr: Expr, override val line: Int) : Expr

// ---------------------------------------------------------------------------
// Parser (recursive descent with Lua operator precedence)
// ---------------------------------------------------------------------------

private class Parser(private val toks: List<Tok>) {
  private var pos = 0

  private val peek: Tok
    get() = toks[pos]

  private fun advance(): Tok = toks[pos++]

  private fun isSym(text: String): Boolean = peek.kind == TokKind.SYM && peek.text == text

  private fun isKw(text: String): Boolean = peek.kind == TokKind.NAME && peek.text == text

  private fun acceptSym(text: String): Boolean =
    if (isSym(text)) {
      pos++
      true
    } else {
      false
    }

  private fun acceptKw(text: String): Boolean =
    if (isKw(text)) {
      pos++
      true
    } else {
      false
    }

  private fun fail(message: String, tok: Tok = peek): Nothing =
    throw LuaError("syntax error: $message near '${tok.text}'", tok.line)

  private fun expectSym(text: String) {
    if (!acceptSym(text)) fail("expected '$text'")
  }

  private fun expectKw(text: String) {
    if (!acceptKw(text)) fail("expected '$text'")
  }

  private fun expectName(what: String = "name"): Tok {
    val tok = peek
    if (tok.kind != TokKind.NAME || tok.text in LUA_KEYWORDS) fail("expected $what")
    return advance()
  }

  fun parseChunk(): List<Stmt> {
    val body = parseBlock(emptySet())
    if (peek.kind != TokKind.EOF) fail("expected end of script")
    return body
  }

  private fun atBlockEnd(terminators: Set<String>): Boolean =
    peek.kind == TokKind.EOF || (peek.kind == TokKind.NAME && peek.text in terminators)

  private fun parseBlock(terminators: Set<String>): List<Stmt> {
    val stmts = ArrayList<Stmt>()
    while (!atBlockEnd(terminators)) {
      if (acceptSym(";")) continue
      stmts.add(parseStatement())
      acceptSym(";")
    }
    return stmts
  }

  private fun parseStatement(): Stmt {
    val tok = peek
    if (tok.kind == TokKind.NAME) {
      when (tok.text) {
        "do" -> {
          advance()
          val body = parseBlock(setOf("end"))
          expectKw("end")
          return DoBlock(body, tok.line)
        }
        "while" -> {
          advance()
          val cond = parseExpr()
          expectKw("do")
          val body = parseBlock(setOf("end"))
          expectKw("end")
          return WhileStmt(cond, body, tok.line)
        }
        "repeat" -> {
          advance()
          val body = parseBlock(setOf("until"))
          expectKw("until")
          val cond = parseExpr()
          return RepeatStmt(body, cond, tok.line)
        }
        "if" -> return parseIf()
        "for" -> return parseFor()
        "function" -> return parseFunctionStatement()
        "local" -> return parseLocal()
        "return" -> {
          advance()
          val exprs =
            if (
              peek.kind == TokKind.EOF || isSym(";") || isKw("end") || isKw("else") ||
                isKw("elseif") || isKw("until")
            ) {
              emptyList()
            } else {
              parseExprList()
            }
          return ReturnStmt(exprs, tok.line)
        }
        "break" -> {
          advance()
          return BreakStmt(tok.line)
        }
        "goto" -> fail("goto is not supported in restricted Lua", tok)
      }
    }
    // Assignment or call statement, both starting with a prefix expression.
    val first = parsePrefixExpr()
    if (isSym("=") || isSym(",")) {
      val targets = ArrayList<Expr>()
      targets.add(checkTarget(first))
      while (acceptSym(",")) targets.add(checkTarget(parsePrefixExpr()))
      expectSym("=")
      return Assign(targets, parseExprList(), tok.line)
    }
    if (first is CallExpr || first is MethodCallExpr) return CallStmt(first, tok.line)
    fail("expected a statement (assignment or function call)", tok)
  }

  private fun checkTarget(expr: Expr): Expr {
    if (expr is NameExpr || expr is IndexExpr) return expr
    fail("cannot assign to this expression", Tok(TokKind.SYM, "=", 0.0, expr.line))
  }

  private fun parseIf(): Stmt {
    val start = advance() // if
    val branches = ArrayList<Pair<Expr, List<Stmt>>>()
    val cond = parseExpr()
    expectKw("then")
    branches.add(cond to parseBlock(setOf("elseif", "else", "end")))
    while (acceptKw("elseif")) {
      val branchCond = parseExpr()
      expectKw("then")
      branches.add(branchCond to parseBlock(setOf("elseif", "else", "end")))
    }
    val elseBody =
      if (acceptKw("else")) parseBlock(setOf("end")) else emptyList()
    expectKw("end")
    return IfStmt(branches, elseBody, start.line)
  }

  private fun parseFor(): Stmt {
    val start = advance() // for
    val firstName = expectName("loop variable")
    if (acceptSym("=")) {
      val from = parseExpr()
      expectSym(",")
      val limit = parseExpr()
      val step = if (acceptSym(",")) parseExpr() else null
      expectKw("do")
      val body = parseBlock(setOf("end"))
      expectKw("end")
      return NumericFor(firstName.text, from, limit, step, body, start.line)
    }
    val names = ArrayList<String>()
    names.add(firstName.text)
    while (acceptSym(",")) names.add(expectName("loop variable").text)
    expectKw("in")
    val exprs = parseExprList()
    expectKw("do")
    val body = parseBlock(setOf("end"))
    expectKw("end")
    return GenericFor(names, exprs, body, start.line)
  }

  private fun parseFunctionStatement(): Stmt {
    val start = advance() // function
    var target: Expr = NameExpr(expectName("function name").text, start.line)
    while (acceptSym(".")) {
      val field = expectName("field name")
      target = IndexExpr(target, StrLit(field.text, field.line), field.line)
    }
    var method = false
    if (acceptSym(":")) {
      val field = expectName("method name")
      target = IndexExpr(target, StrLit(field.text, field.line), field.line)
      method = true
    }
    val func = parseFuncBody(start.line, method)
    return Assign(listOf(target), listOf(func), start.line)
  }

  private fun parseLocal(): Stmt {
    val start = advance() // local
    if (acceptKw("function")) {
      val name = expectName("function name")
      return LocalFunc(name.text, parseFuncBody(start.line, method = false), start.line)
    }
    val names = ArrayList<String>()
    names.add(expectName("variable name").text)
    while (acceptSym(",")) names.add(expectName("variable name").text)
    val exprs = if (acceptSym("=")) parseExprList() else emptyList()
    return LocalDecl(names, exprs, start.line)
  }

  private fun parseFuncBody(line: Int, method: Boolean): FuncExpr {
    expectSym("(")
    val params = ArrayList<String>()
    if (method) params.add("self")
    var vararg = false
    if (!isSym(")")) {
      while (true) {
        if (acceptSym("...")) {
          vararg = true
          break
        }
        params.add(expectName("parameter name").text)
        if (!acceptSym(",")) break
      }
    }
    expectSym(")")
    val body = parseBlock(setOf("end"))
    expectKw("end")
    return FuncExpr(params, vararg, body, line)
  }

  private fun parseExprList(): List<Expr> {
    val exprs = ArrayList<Expr>()
    exprs.add(parseExpr())
    while (acceptSym(",")) exprs.add(parseExpr())
    return exprs
  }

  // Lua binary priorities: (left, right); right < left means right-associative.
  private fun binPriority(op: String): Pair<Int, Int>? =
    when (op) {
      "or" -> 1 to 1
      "and" -> 2 to 2
      "<", ">", "<=", ">=", "~=", "==" -> 3 to 3
      "|" -> 4 to 4
      "~" -> 5 to 5
      "&" -> 6 to 6
      "<<", ">>" -> 7 to 7
      ".." -> 9 to 8
      "+", "-" -> 10 to 10
      "*", "/", "//", "%" -> 11 to 11
      "^" -> 14 to 13
      else -> null
    }

  private fun peekBinOp(): String? {
    val tok = peek
    return when {
      tok.kind == TokKind.NAME && (tok.text == "and" || tok.text == "or") -> tok.text
      tok.kind == TokKind.SYM -> tok.text.takeIf { binPriority(it) != null }
      else -> null
    }
  }

  private fun parseExpr(limit: Int = 0): Expr {
    val tok = peek
    var left: Expr =
      when {
        isSym("-") || isSym("#") || isSym("~") || isKw("not") -> {
          advance()
          // Unary priority 12: below ^ (14) so -2^2 == -(2^2), above the rest.
          UnExpr(tok.text, parseExpr(12), tok.line)
        }
        else -> parseSimpleExpr()
      }
    while (true) {
      val op = peekBinOp() ?: break
      val (leftPri, rightPri) = binPriority(op)!!
      if (leftPri <= limit) break
      val opTok = advance()
      val right = parseExpr(rightPri)
      left = BinExpr(op, left, right, opTok.line)
    }
    return left
  }

  private fun parseSimpleExpr(): Expr {
    val tok = peek
    return when {
      isKw("nil") -> {
        advance()
        NilLit(tok.line)
      }
      isKw("true") -> {
        advance()
        BoolLit(true, tok.line)
      }
      isKw("false") -> {
        advance()
        BoolLit(false, tok.line)
      }
      tok.kind == TokKind.NUMBER -> {
        advance()
        NumLit(tok.num, tok.line)
      }
      tok.kind == TokKind.STRING -> {
        advance()
        StrLit(tok.text, tok.line)
      }
      isSym("...") -> {
        advance()
        VarargExpr(tok.line)
      }
      isKw("function") -> {
        advance()
        parseFuncBody(tok.line, method = false)
      }
      isSym("{") -> parseTableCtor()
      else -> parsePrefixExpr()
    }
  }

  private fun parsePrefixExpr(): Expr {
    val tok = peek
    var expr: Expr =
      when {
        tok.kind == TokKind.NAME && tok.text !in LUA_KEYWORDS -> {
          advance()
          NameExpr(tok.text, tok.line)
        }
        isSym("(") -> {
          advance()
          val inner = parseExpr()
          expectSym(")")
          ParenExpr(inner, tok.line)
        }
        else -> fail("expected an expression", tok)
      }
    while (true) {
      val suffix = peek
      expr =
        when {
          isSym(".") -> {
            advance()
            val field = expectName("field name")
            IndexExpr(expr, StrLit(field.text, field.line), suffix.line)
          }
          isSym("[") -> {
            advance()
            val key = parseExpr()
            expectSym("]")
            IndexExpr(expr, key, suffix.line)
          }
          isSym(":") -> {
            advance()
            val name = expectName("method name")
            MethodCallExpr(expr, name.text, parseCallArgs(), suffix.line)
          }
          isSym("(") || peek.kind == TokKind.STRING || isSym("{") ->
            CallExpr(expr, parseCallArgs(), suffix.line)
          else -> return expr
        }
    }
  }

  private fun parseCallArgs(): List<Expr> {
    val tok = peek
    return when {
      isSym("(") -> {
        advance()
        val args = if (isSym(")")) emptyList() else parseExprList()
        expectSym(")")
        args
      }
      tok.kind == TokKind.STRING -> {
        advance()
        listOf(StrLit(tok.text, tok.line))
      }
      isSym("{") -> listOf(parseTableCtor())
      else -> fail("expected call arguments", tok)
    }
  }

  private fun parseTableCtor(): Expr {
    val start = advance() // {
    val fields = ArrayList<TableField>()
    while (!isSym("}")) {
      val tok = peek
      when {
        isSym("[") -> {
          advance()
          val key = parseExpr()
          expectSym("]")
          expectSym("=")
          fields.add(KeyedField(key, parseExpr()))
        }
        tok.kind == TokKind.NAME && tok.text !in LUA_KEYWORDS &&
          pos + 1 < toks.size && toks[pos + 1].kind == TokKind.SYM && toks[pos + 1].text == "=" -> {
          advance() // name
          advance() // =
          fields.add(NamedField(tok.text, parseExpr()))
        }
        else -> fields.add(PosField(parseExpr()))
      }
      if (!acceptSym(",") && !acceptSym(";")) break
    }
    expectSym("}")
    return TableCtor(fields, start.line)
  }
}

// ---------------------------------------------------------------------------
// Interpreter
// ---------------------------------------------------------------------------

private class Interpreter(
  val limits: PluginLuaRuntime.Limits,
  private val hostCommand: ((String, Map<String, Any?>) -> Any?)?,
  private val onLog: ((String) -> Unit)?,
) {
  var steps = 0
    private set

  private var depth = 0
  private var currentLine = 0
  val logs = ArrayList<String>()
  var outputTruncated = false
    private set

  val globals = LuaTable()
  val stringLib = LuaTable()

  init {
    installBuiltins()
  }

  fun globalValue(name: String): LuaValue = globals.get(LuaStr(name))

  private fun step(line: Int) {
    if (line > 0) currentLine = line
    steps++
    if (steps > limits.fuel) {
      throw LuaError(
        "step budget exceeded (fuel=${limits.fuel}); script stopped",
        currentLine,
        fatal = true,
      )
    }
  }

  fun appendLog(text: String) {
    if (logs.size >= limits.maxOutputLines) {
      outputTruncated = true
      return
    }
    logs.add(text)
    onLog?.invoke(text)
  }

  // -- statements -----------------------------------------------------------

  fun execBlock(stmts: List<Stmt>, scope: Scope) {
    for (stmt in stmts) execStmt(stmt, scope)
  }

  private fun execStmt(stmt: Stmt, scope: Scope) {
    step(stmt.line)
    when (stmt) {
      is LocalDecl -> {
        val values = evalList(stmt.exprs, scope)
        stmt.names.forEachIndexed { i, name ->
          scope.vars[name] = values.getOrElse(i) { LuaNil }
        }
      }
      is LocalFunc -> {
        scope.vars[stmt.name] =
          LuaClosure(stmt.func.params, stmt.func.vararg, stmt.func.body, scope)
      }
      is Assign -> {
        val values = evalList(stmt.exprs, scope)
        stmt.targets.forEachIndexed { i, target ->
          assignTarget(target, values.getOrElse(i) { LuaNil }, scope)
        }
      }
      is CallStmt -> eval(stmt.expr, scope)
      is DoBlock -> execBlock(stmt.body, Scope(scope))
      is WhileStmt -> {
        while (truthy(eval(stmt.cond, scope))) {
          step(stmt.line)
          try {
            execBlock(stmt.body, Scope(scope))
          } catch (_: BreakSignal) {
            break
          }
        }
      }
      is RepeatStmt -> {
        while (true) {
          step(stmt.line)
          val bodyScope = Scope(scope)
          try {
            execBlock(stmt.body, bodyScope)
          } catch (_: BreakSignal) {
            break
          }
          // Lua: the until condition sees locals declared in the body.
          if (truthy(eval(stmt.cond, bodyScope))) break
        }
      }
      is IfStmt -> {
        var done = false
        for ((cond, body) in stmt.branches) {
          if (truthy(eval(cond, scope))) {
            execBlock(body, Scope(scope))
            done = true
            break
          }
        }
        if (!done && stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, Scope(scope))
      }
      is NumericFor -> {
        val from = toNumber(eval(stmt.start, scope), stmt.line, "for initial value")
        val limit = toNumber(eval(stmt.limit, scope), stmt.line, "for limit")
        val stepBy =
          if (stmt.step != null) toNumber(eval(stmt.step, scope), stmt.line, "for step") else 1.0
        if (stepBy == 0.0) throw LuaError("'for' step is zero", stmt.line)
        var i = from
        while (if (stepBy > 0) i <= limit else i >= limit) {
          step(stmt.line)
          val bodyScope = Scope(scope)
          bodyScope.vars[stmt.name] = LuaNum(i)
          try {
            execBlock(stmt.body, bodyScope)
          } catch (_: BreakSignal) {
            break
          }
          i += stepBy
        }
      }
      is GenericFor -> {
        val control = evalList(stmt.exprs, scope)
        val iterator = control.getOrElse(0) { LuaNil }
        val state = control.getOrElse(1) { LuaNil }
        var controlVar = control.getOrElse(2) { LuaNil }
        while (true) {
          step(stmt.line)
          val results = callValue(iterator, listOf(state, controlVar), stmt.line)
          val first = results.firstOrNull() ?: LuaNil
          if (first is LuaNil) break
          controlVar = first
          val bodyScope = Scope(scope)
          stmt.names.forEachIndexed { i, name ->
            bodyScope.vars[name] = results.getOrElse(i) { LuaNil }
          }
          try {
            execBlock(stmt.body, bodyScope)
          } catch (_: BreakSignal) {
            break
          }
        }
      }
      is ReturnStmt -> throw ReturnSignal(evalList(stmt.exprs, scope))
      is BreakStmt -> throw BreakSignal
    }
  }

  private fun assignTarget(target: Expr, value: LuaValue, scope: Scope) {
    when (target) {
      is NameExpr -> {
        val owner = scope.findScope(target.name)
        if (owner != null) owner.vars[target.name] = value
        else globals.rawSet(LuaStr(target.name), value)
      }
      is IndexExpr -> {
        val obj = eval(target.obj, scope)
        val key = eval(target.key, scope)
        indexSet(obj, key, value, target.line)
      }
      else -> throw LuaError("cannot assign to this expression", target.line)
    }
  }

  // -- expressions ----------------------------------------------------------

  private fun evalList(exprs: List<Expr>, scope: Scope): List<LuaValue> {
    if (exprs.isEmpty()) return emptyList()
    val out = ArrayList<LuaValue>(exprs.size)
    for (i in 0 until exprs.size - 1) out.add(eval(exprs[i], scope))
    out.addAll(evalMulti(exprs[exprs.size - 1], scope))
    return out
  }

  /** Values of an expression in last position, where calls/varargs expand. */
  private fun evalMulti(expr: Expr, scope: Scope): List<LuaValue> =
    when (expr) {
      is CallExpr -> callValue(eval(expr.fn, scope), evalList(expr.args, scope), expr.line)
      is MethodCallExpr -> {
        val obj = eval(expr.obj, scope)
        val fn = indexGet(obj, LuaStr(expr.name), expr.line)
        callValue(fn, listOf(obj) + evalList(expr.args, scope), expr.line)
      }
      is VarargExpr -> {
        step(expr.line)
        scope.lookupVarargs()
          ?: throw LuaError("cannot use '...' outside a vararg function", expr.line)
      }
      else -> listOf(eval(expr, scope))
    }

  fun eval(expr: Expr, scope: Scope): LuaValue {
    step(expr.line)
    return when (expr) {
      is NilLit -> LuaNil
      is BoolLit -> LuaBool(expr.v)
      is NumLit -> LuaNum(expr.v)
      is StrLit -> {
        checkString(expr.v, expr.line)
        LuaStr(expr.v)
      }
      is VarargExpr -> evalMulti(expr, scope).firstOrNull() ?: LuaNil
      is NameExpr -> {
        val owner = scope.findScope(expr.name)
        if (owner != null) owner.vars.getValue(expr.name) else globals.get(LuaStr(expr.name))
      }
      is IndexExpr -> indexGet(eval(expr.obj, scope), eval(expr.key, scope), expr.line)
      is CallExpr, is MethodCallExpr -> evalMulti(expr, scope).firstOrNull() ?: LuaNil
      is FuncExpr -> LuaClosure(expr.params, expr.vararg, expr.body, scope)
      is TableCtor -> evalTableCtor(expr, scope)
      is ParenExpr -> eval(expr.expr, scope)
      is UnExpr -> evalUnary(expr, scope)
      is BinExpr -> evalBinary(expr, scope)
    }
  }

  private fun evalTableCtor(expr: TableCtor, scope: Scope): LuaValue {
    val table = LuaTable()
    var arrayIndex = 1
    expr.fields.forEachIndexed { i, field ->
      when (field) {
        is PosField -> {
          if (i == expr.fields.size - 1) {
            for (value in evalMulti(field.expr, scope)) {
              tableSet(table, LuaNum(arrayIndex.toDouble()), value, expr.line)
              arrayIndex++
            }
          } else {
            tableSet(table, LuaNum(arrayIndex.toDouble()), eval(field.expr, scope), expr.line)
            arrayIndex++
          }
        }
        is NamedField -> tableSet(table, LuaStr(field.name), eval(field.expr, scope), expr.line)
        is KeyedField ->
          tableSet(table, eval(field.key, scope), eval(field.expr, scope), expr.line)
      }
    }
    return table
  }

  private fun evalUnary(expr: UnExpr, scope: Scope): LuaValue {
    val value = eval(expr.expr, scope)
    return when (expr.op) {
      "not" -> LuaBool(!truthy(value))
      "-" -> LuaNum(-toNumber(value, expr.line, "unary minus operand"))
      "#" ->
        when (value) {
          is LuaStr -> LuaNum(value.v.length.toDouble())
          is LuaTable -> LuaNum(value.border().toDouble())
          else ->
            throw LuaError("attempt to get length of a ${typeName(value)} value", expr.line)
        }
      "~" -> LuaNum(toInteger(value, expr.line).inv().toDouble())
      else -> throw LuaError("unknown unary operator '${expr.op}'", expr.line)
    }
  }

  private fun evalBinary(expr: BinExpr, scope: Scope): LuaValue {
    when (expr.op) {
      "and" -> {
        val left = eval(expr.left, scope)
        return if (truthy(left)) eval(expr.right, scope) else left
      }
      "or" -> {
        val left = eval(expr.left, scope)
        return if (truthy(left)) left else eval(expr.right, scope)
      }
    }
    val left = eval(expr.left, scope)
    val right = eval(expr.right, scope)
    return when (expr.op) {
      "==" -> LuaBool(luaEquals(left, right))
      "~=" -> LuaBool(!luaEquals(left, right))
      "<" -> LuaBool(compare(left, right, expr.line) < 0)
      "<=" -> LuaBool(compare(left, right, expr.line) <= 0)
      ">" -> LuaBool(compare(left, right, expr.line) > 0)
      ">=" -> LuaBool(compare(left, right, expr.line) >= 0)
      ".." -> {
        val text = concatOperand(left, expr.line) + concatOperand(right, expr.line)
        checkString(text, expr.line)
        LuaStr(text)
      }
      "&" -> LuaNum((toInteger(left, expr.line) and toInteger(right, expr.line)).toDouble())
      "|" -> LuaNum((toInteger(left, expr.line) or toInteger(right, expr.line)).toDouble())
      "~" -> LuaNum((toInteger(left, expr.line) xor toInteger(right, expr.line)).toDouble())
      "<<" -> LuaNum(shiftLeft(toInteger(left, expr.line), toInteger(right, expr.line)).toDouble())
      ">>" -> LuaNum(shiftRight(toInteger(left, expr.line), toInteger(right, expr.line)).toDouble())
      "+", "-", "*", "/", "//", "%", "^" -> arith(expr.op, left, right, expr.line)
      else -> throw LuaError("unknown operator '${expr.op}'", expr.line)
    }
  }

  private fun arith(op: String, left: LuaValue, right: LuaValue, line: Int): LuaValue {
    val a = toNumber(left, line, "arithmetic operand")
    val b = toNumber(right, line, "arithmetic operand")
    val result =
      when (op) {
        "+" -> a + b
        "-" -> a - b
        "*" -> a * b
        "/" -> a / b
        "//" -> floor(a / b)
        "%" -> a - floor(a / b) * b
        "^" -> a.pow(b)
        else -> Double.NaN
      }
    return LuaNum(result)
  }

  private fun shiftLeft(value: Long, by: Long): Long =
    when {
      by >= 64 || by <= -64 -> 0L
      by >= 0 -> value shl by.toInt()
      else -> value ushr (-by).toInt()
    }

  private fun shiftRight(value: Long, by: Long): Long =
    when {
      by >= 64 || by <= -64 -> 0L
      by >= 0 -> value ushr by.toInt()
      else -> value shl (-by).toInt()
    }

  // -- calls ----------------------------------------------------------------

  fun callValue(fn: LuaValue, args: List<LuaValue>, line: Int): List<LuaValue> {
    step(line)
    if (fn !is LuaFunc) {
      throw LuaError("attempt to call a ${typeName(fn)} value", line)
    }
    if (depth >= limits.maxCallDepth) {
      throw LuaError("call depth limit exceeded (max ${limits.maxCallDepth})", line)
    }
    depth++
    try {
      return when (fn) {
        is LuaBuiltin -> fn.fn(this, args)
        is LuaClosure -> {
          val callScope =
            Scope(
              parent = fn.env,
              varargs = if (fn.vararg) args.drop(fn.params.size) else null,
              functionBoundary = true,
            )
          fn.params.forEachIndexed { i, name ->
            callScope.vars[name] = args.getOrElse(i) { LuaNil }
          }
          try {
            execBlock(fn.body, callScope)
            emptyList()
          } catch (ret: ReturnSignal) {
            ret.values
          }
        }
      }
    } finally {
      depth--
    }
  }

  // -- tables / indexing ------------------------------------------------------

  fun indexGet(obj: LuaValue, key: LuaValue, line: Int): LuaValue =
    when (obj) {
      is LuaTable -> obj.get(key)
      is LuaStr -> if (key is LuaStr) stringLib.get(key) else LuaNil
      else -> throw LuaError("attempt to index a ${typeName(obj)} value", line)
    }

  private fun indexSet(obj: LuaValue, key: LuaValue, value: LuaValue, line: Int) {
    if (obj !is LuaTable) {
      throw LuaError("attempt to index a ${typeName(obj)} value", line)
    }
    tableSet(obj, key, value, line)
  }

  fun tableSet(table: LuaTable, key: LuaValue, value: LuaValue, line: Int) {
    if (key is LuaNil) throw LuaError("table index is nil", line)
    if (key is LuaNum && key.v.isNaN()) throw LuaError("table index is NaN", line)
    if (value !is LuaNil && table !== globals) {
      val isNew = table.get(key) is LuaNil
      if (isNew && table.map.size >= limits.maxTableSize) {
        throw LuaError("table size limit exceeded (max ${limits.maxTableSize} entries)", line)
      }
    }
    table.rawSet(key, value)
  }

  fun checkString(text: String, line: Int): String {
    if (text.length > limits.maxStringLength) {
      throw LuaError("string size limit exceeded (max ${limits.maxStringLength} chars)", line)
    }
    return text
  }

  // -- coercions --------------------------------------------------------------

  fun truthy(value: LuaValue): Boolean =
    !(value is LuaNil || (value is LuaBool && !value.v))

  fun typeName(value: LuaValue): String =
    when (value) {
      is LuaNil -> "nil"
      is LuaBool -> "boolean"
      is LuaNum -> "number"
      is LuaStr -> "string"
      is LuaTable -> "table"
      is LuaFunc -> "function"
    }

  fun display(value: LuaValue): String =
    when (value) {
      is LuaNil -> "nil"
      is LuaBool -> value.v.toString()
      is LuaNum -> formatNumber(value.v)
      is LuaStr -> value.v
      is LuaTable -> "table: 0x${Integer.toHexString(System.identityHashCode(value))}"
      is LuaFunc -> "function: 0x${Integer.toHexString(System.identityHashCode(value))}"
    }

  fun formatNumber(d: Double): String {
    if (d.isNaN()) return "nan"
    if (d.isInfinite()) return if (d > 0) "inf" else "-inf"
    if (d == floor(d) && abs(d) < 1e15) return d.toLong().toString()
    var text = String.format(Locale.US, "%.14g", d)
    // Java's %g keeps trailing zeros ("1.5000000000000"); Lua trims them.
    val expIndex = text.indexOf('e')
    val mantissa = if (expIndex >= 0) text.substring(0, expIndex) else text
    val exponent = if (expIndex >= 0) text.substring(expIndex) else ""
    text = mantissa.trimEnd('0').trimEnd('.') + exponent
    return text
  }

  fun parseNumber(text: String): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
      return trimmed.substring(2).toLongOrNull(16)?.toDouble()
    }
    if (trimmed.startsWith("-0x") || trimmed.startsWith("-0X")) {
      return trimmed.substring(3).toLongOrNull(16)?.let { -it.toDouble() }
    }
    if (!trimmed.matches(Regex("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?"))) return null
    return trimmed.toDoubleOrNull()
  }

  fun toNumberOrNull(value: LuaValue): Double? =
    when (value) {
      is LuaNum -> value.v
      is LuaStr -> parseNumber(value.v)
      else -> null
    }

  fun toNumber(value: LuaValue, line: Int, what: String): Double =
    toNumberOrNull(value)
      ?: throw LuaError("attempt to use a ${typeName(value)} value as $what (number expected)", line)

  fun toInteger(value: LuaValue, line: Int): Long {
    val d = toNumber(value, line, "integer operand")
    if (d.isNaN() || d.isInfinite() || d != floor(d) || d < Long.MIN_VALUE.toDouble() ||
      d > Long.MAX_VALUE.toDouble()
    ) {
      throw LuaError("number has no integer representation", line)
    }
    return d.toLong()
  }

  private fun concatOperand(value: LuaValue, line: Int): String =
    when (value) {
      is LuaStr -> value.v
      is LuaNum -> formatNumber(value.v)
      else -> throw LuaError("attempt to concatenate a ${typeName(value)} value", line)
    }

  fun luaEquals(a: LuaValue, b: LuaValue): Boolean =
    when {
      a is LuaNil && b is LuaNil -> true
      a is LuaBool && b is LuaBool -> a.v == b.v
      a is LuaNum && b is LuaNum -> a.v == b.v
      a is LuaStr && b is LuaStr -> a.v == b.v
      else -> a === b
    }

  private fun compare(a: LuaValue, b: LuaValue, line: Int): Int =
    when {
      a is LuaNum && b is LuaNum -> a.v.compareTo(b.v)
      a is LuaStr && b is LuaStr -> a.v.compareTo(b.v)
      else ->
        throw LuaError(
          "attempt to compare ${typeName(a)} with ${typeName(b)}",
          line,
        )
    }

  // -- host conversion ----------------------------------------------------------

  fun luaToKotlin(value: LuaValue, depth: Int): Any? {
    if (depth > 32) throw LuaError("table nesting too deep to convert", currentLine)
    return when (value) {
      is LuaNil -> null
      is LuaBool -> value.v
      is LuaNum ->
        if (value.v == floor(value.v) && abs(value.v) < 9.0e15) value.v.toLong() else value.v
      is LuaStr -> value.v
      is LuaFunc -> "<function>"
      is LuaTable -> {
        val size = value.map.size
        val border = value.border()
        if (size > 0 && border == size) {
          (1..size).map { i -> luaToKotlin(value.get(LuaNum(i.toDouble())), depth + 1) }
        } else {
          val out = LinkedHashMap<String, Any?>()
          for ((key, entry) in value.map) {
            out[keyToString(key.value)] = luaToKotlin(entry, depth + 1)
          }
          out
        }
      }
    }
  }

  private fun keyToString(key: LuaValue): String =
    when (key) {
      is LuaStr -> key.v
      is LuaNum ->
        if (key.v == floor(key.v) && abs(key.v) < 9.0e15) key.v.toLong().toString()
        else formatNumber(key.v)
      is LuaBool -> key.v.toString()
      else -> display(key)
    }

  /** Args table for the host: always a map, numeric keys stringified. */
  fun tableToHostMap(table: LuaTable): Map<String, Any?> {
    val out = LinkedHashMap<String, Any?>()
    for ((key, entry) in table.map) {
      out[keyToString(key.value)] = luaToKotlin(entry, 1)
    }
    return out
  }

  fun kotlinToLua(value: Any?, depth: Int): LuaValue {
    if (depth > 32) throw LuaError("host value nesting too deep", currentLine)
    return when (value) {
      null -> LuaNil
      is Boolean -> LuaBool(value)
      is Number -> LuaNum(value.toDouble())
      is String -> LuaStr(checkString(value, currentLine))
      is Map<*, *> -> {
        val table = LuaTable()
        for ((k, v) in value) {
          tableSet(table, LuaStr(k.toString()), kotlinToLua(v, depth + 1), currentLine)
        }
        table
      }
      is Iterable<*> -> {
        val table = LuaTable()
        var i = 1
        for (item in value) {
          tableSet(table, LuaNum(i.toDouble()), kotlinToLua(item, depth + 1), currentLine)
          i++
        }
        table
      }
      is Array<*> -> kotlinToLua(value.toList(), depth)
      is IntArray -> kotlinToLua(value.toList(), depth)
      is LongArray -> kotlinToLua(value.toList(), depth)
      is DoubleArray -> kotlinToLua(value.toList(), depth)
      else ->
        throw LuaError(
          "unsupported host value type: ${value.javaClass.simpleName}",
          currentLine,
        )
    }
  }

  fun hostCommandOrNull(): ((String, Map<String, Any?>) -> Any?)? = hostCommand
}

// ---------------------------------------------------------------------------
// Built-in libraries (string / math / table subsets + host bridge)
// ---------------------------------------------------------------------------

private fun List<LuaValue>.arg(index: Int): LuaValue = getOrElse(index) { LuaNil }

private fun Interpreter.needString(value: LuaValue, what: String): String =
  when (value) {
    is LuaStr -> value.v
    is LuaNum -> formatNumber(value.v)
    else -> throw LuaError("$what: string expected, got ${typeName(value)}", 0)
  }

private fun Interpreter.needTable(value: LuaValue, what: String): LuaTable =
  value as? LuaTable
    ?: throw LuaError("$what: table expected, got ${typeName(value)}", 0)

private fun Interpreter.needNumber(value: LuaValue, what: String): Double =
  toNumberOrNull(value)
    ?: throw LuaError("$what: number expected, got ${typeName(value)}", 0)

private fun Interpreter.builtin(
  table: LuaTable,
  name: String,
  fn: (Interpreter, List<LuaValue>) -> List<LuaValue>,
) {
  table.rawSet(LuaStr(name), LuaBuiltin(name, fn))
}

private fun Interpreter.nextPair(table: LuaTable, control: LuaValue): List<LuaValue> {
  val entries = table.map.entries.toList()
  if (control is LuaNil) {
    val first = entries.firstOrNull() ?: return listOf(LuaNil)
    return listOf(first.key.value, first.value)
  }
  val index = entries.indexOfFirst { luaEquals(it.key.value, control) }
  if (index < 0) throw LuaError("invalid key to 'next'", 0)
  val next = entries.getOrNull(index + 1) ?: return listOf(LuaNil)
  return listOf(next.key.value, next.value)
}

private fun Interpreter.installBuiltins() {
  // -- core globals ---------------------------------------------------------
  builtin(globals, "print") { interp, args ->
    interp.appendLog(args.joinToString("\t") { interp.display(it) })
    emptyList()
  }
  builtin(globals, "tostring") { interp, args -> listOf(LuaStr(interp.display(args.arg(0)))) }
  builtin(globals, "type") { interp, args ->
    val value = args.arg(0)
    if (value is LuaNil && args.isEmpty()) throw LuaError("type: value expected", 0)
    listOf(LuaStr(interp.typeName(value)))
  }
  builtin(globals, "tonumber") { interp, args ->
    val value = args.arg(0)
    val base = args.arg(1)
    when {
      base is LuaNil -> {
        val number = interp.toNumberOrNull(value)
        listOf(if (number == null) LuaNil else LuaNum(number))
      }
      value is LuaStr -> {
        val radix = interp.needNumber(base, "tonumber base").toInt()
        if (radix !in 2..36) throw LuaError("tonumber: base out of range", 0)
        val parsed = value.v.trim().toLongOrNull(radix)
        listOf(if (parsed == null) LuaNil else LuaNum(parsed.toDouble()))
      }
      else -> throw LuaError("tonumber: string expected when a base is given", 0)
    }
  }
  builtin(globals, "error") { interp, args ->
    val value = args.arg(0)
    throw LuaError(if (value is LuaStr) value.v else interp.display(value), 0)
  }
  builtin(globals, "assert") { interp, args ->
    if (!interp.truthy(args.arg(0))) {
      val message = args.arg(1)
      throw LuaError(
        if (message is LuaNil) "assertion failed!" else interp.display(message),
        0,
      )
    }
    args
  }
  builtin(globals, "pcall") { interp, args ->
    val fn = args.arg(0)
    try {
      listOf(LuaBool(true)) + interp.callValue(fn, args.drop(1), 0)
    } catch (e: LuaError) {
      if (e.fatal) throw e
      listOf(LuaBool(false), LuaStr(e.message ?: "error"))
    }
  }
  builtin(globals, "select") { _, args ->
    val selector = args.arg(0)
    when {
      selector is LuaStr && selector.v == "#" -> listOf(LuaNum((args.size - 1).toDouble()))
      selector is LuaNum -> {
        var index = selector.v.toInt()
        if (index < 0) index = args.size + index
        if (index < 1) throw LuaError("select: index out of range", 0)
        args.drop(index)
      }
      else -> throw LuaError("select: '#' or number expected", 0)
    }
  }
  builtin(globals, "next") { interp, args ->
    interp.nextPair(interp.needTable(args.arg(0), "next"), args.arg(1))
  }
  builtin(globals, "pairs") { interp, args ->
    val table = interp.needTable(args.arg(0), "pairs")
    val iterator =
      LuaBuiltin("next") { inner, iterArgs -> inner.nextPair(table, iterArgs.arg(1)) }
    listOf(iterator, table, LuaNil)
  }
  builtin(globals, "ipairs") { interp, args ->
    val table = interp.needTable(args.arg(0), "ipairs")
    val iterator =
      LuaBuiltin("ipairs-iterator") { _, iterArgs ->
        val index = (iterArgs.arg(1) as? LuaNum)?.v?.toInt() ?: 0
        val nextIndex = index + 1
        val value = table.get(LuaNum(nextIndex.toDouble()))
        if (value is LuaNil) listOf(LuaNil) else listOf(LuaNum(nextIndex.toDouble()), value)
      }
    listOf(iterator, table, LuaNum(0.0))
  }
  builtin(globals, "rawget") { interp, args ->
    listOf(interp.needTable(args.arg(0), "rawget").get(args.arg(1)))
  }
  builtin(globals, "rawset") { interp, args ->
    val table = interp.needTable(args.arg(0), "rawset")
    interp.tableSet(table, args.arg(1), args.arg(2), 0)
    listOf(table)
  }
  builtin(globals, "rawequal") { interp, args ->
    listOf(LuaBool(interp.luaEquals(args.arg(0), args.arg(1))))
  }
  globals.rawSet(LuaStr("_G"), globals)
  globals.rawSet(LuaStr("_VERSION"), LuaStr("Lua 5.4 (restricted)"))
  // os / io / require / loadfile / load / dofile / coroutine / debug /
  // package / setmetatable / getmetatable are intentionally never installed:
  // they read as nil and any attempt to call them is a plain Lua error.

  installStringLib()
  installMathLib()
  installTableLib()
  installHostBridge()
  globals.rawSet(LuaStr("unpack"), (globals.get(LuaStr("table")) as LuaTable).get(LuaStr("unpack")))
}

private fun Interpreter.installStringLib() {
  builtin(stringLib, "len") { interp, args ->
    listOf(LuaNum(interp.needString(args.arg(0), "string.len").length.toDouble()))
  }
  builtin(stringLib, "upper") { interp, args ->
    listOf(LuaStr(interp.needString(args.arg(0), "string.upper").uppercase(Locale.ROOT)))
  }
  builtin(stringLib, "lower") { interp, args ->
    listOf(LuaStr(interp.needString(args.arg(0), "string.lower").lowercase(Locale.ROOT)))
  }
  builtin(stringLib, "reverse") { interp, args ->
    listOf(LuaStr(interp.needString(args.arg(0), "string.reverse").reversed()))
  }
  builtin(stringLib, "sub") { interp, args ->
    val text = interp.needString(args.arg(0), "string.sub")
    val length = text.length
    var from = if (args.size > 1) interp.needNumber(args.arg(1), "string.sub start").toInt() else 1
    var to = if (args.size > 2) interp.needNumber(args.arg(2), "string.sub end").toInt() else -1
    if (from < 0) from += length + 1
    if (to < 0) to += length + 1
    from = from.coerceIn(1, length + 1)
    to = to.coerceIn(0, length)
    listOf(LuaStr(if (from > to) "" else text.substring(from - 1, to)))
  }
  builtin(stringLib, "rep") { interp, args ->
    val text = interp.needString(args.arg(0), "string.rep")
    val count = interp.needNumber(args.arg(1), "string.rep count").toInt()
    val separator =
      if (args.size > 2 && args.arg(2) !is LuaNil) {
        interp.needString(args.arg(2), "string.rep separator")
      } else {
        ""
      }
    if (count <= 0) {
      listOf(LuaStr(""))
    } else {
      val total =
        text.length.toLong() * count + separator.length.toLong() * (count - 1)
      if (total > interp.limits.maxStringLength) {
        throw LuaError(
          "string size limit exceeded (max ${interp.limits.maxStringLength} chars)",
          0,
        )
      }
      val sb = StringBuilder(total.toInt())
      repeat(count) { i ->
        if (i > 0) sb.append(separator)
        sb.append(text)
      }
      listOf(LuaStr(sb.toString()))
    }
  }
  builtin(stringLib, "find") { interp, args ->
    // Plain-text search only; Lua patterns are not part of the restricted subset.
    val text = interp.needString(args.arg(0), "string.find")
    val needle = interp.needString(args.arg(1), "string.find pattern")
    var init = if (args.size > 2) interp.needNumber(args.arg(2), "string.find init").toInt() else 1
    if (init < 0) init += text.length + 1
    init = init.coerceIn(1, text.length + 1)
    val index = text.indexOf(needle, init - 1)
    if (index < 0) {
      listOf(LuaNil)
    } else {
      listOf(LuaNum((index + 1).toDouble()), LuaNum((index + needle.length).toDouble()))
    }
  }
  builtin(stringLib, "byte") { interp, args ->
    val text = interp.needString(args.arg(0), "string.byte")
    var from = if (args.size > 1) interp.needNumber(args.arg(1), "string.byte start").toInt() else 1
    var to = if (args.size > 2) interp.needNumber(args.arg(2), "string.byte end").toInt() else from
    if (from < 0) from += text.length + 1
    if (to < 0) to += text.length + 1
    from = from.coerceIn(1, text.length + 1)
    to = to.coerceIn(0, text.length)
    if (from > to) emptyList()
    else (from..to).map { LuaNum(text[it - 1].code.toDouble()) }
  }
  builtin(stringLib, "char") { interp, args ->
    val sb = StringBuilder()
    for (arg in args) {
      val code = interp.needNumber(arg, "string.char").toInt()
      if (code !in 0..0x10FFFF) throw LuaError("string.char: value out of range", 0)
      sb.appendCodePoint(code)
    }
    listOf(LuaStr(interp.checkString(sb.toString(), 0)))
  }
  builtin(stringLib, "format") { interp, args ->
    listOf(LuaStr(interp.formatString(args)))
  }
  globals.rawSet(LuaStr("string"), stringLib)
}

/** `string.format` subset: %d %i %o %u %x %X %e %E %f %g %G %c %s %q %%. */
private fun Interpreter.formatString(args: List<LuaValue>): String {
  val format = needString(args.arg(0), "string.format")
  val out = StringBuilder()
  var argIndex = 1
  var i = 0
  while (i < format.length) {
    val c = format[i]
    if (c != '%') {
      out.append(c)
      i++
      continue
    }
    if (i + 1 < format.length && format[i + 1] == '%') {
      out.append('%')
      i += 2
      continue
    }
    var j = i + 1
    val flags = StringBuilder()
    while (j < format.length && format[j] in "-+ #0") {
      flags.append(format[j])
      j++
    }
    val widthStart = j
    while (j < format.length && format[j].isDigit()) j++
    val width = format.substring(widthStart, j)
    var precision = ""
    if (j < format.length && format[j] == '.') {
      val precisionStart = j
      j++
      while (j < format.length && format[j].isDigit()) j++
      precision = format.substring(precisionStart, j)
    }
    if (j >= format.length) throw LuaError("string.format: incomplete format specifier", 0)
    val conversion = format[j]
    j++
    if (argIndex >= args.size) throw LuaError("string.format: missing argument", 0)
    val value = args[argIndex]
    argIndex++
    val spec = "%" + flags + width + precision
    val piece =
      try {
        when (conversion) {
          'd', 'i' ->
            String.format(Locale.US, spec + "d", needNumber(value, "string.format").toLong())
          'o' -> String.format(Locale.US, spec + "o", needNumber(value, "string.format").toLong())
          'u' ->
            String.format(
              Locale.US,
              spec + "d",
              needNumber(value, "string.format").toLong() and 0xFFFFFFFFL,
            )
          'x', 'X' ->
            String.format(Locale.US, spec + conversion, needNumber(value, "string.format").toLong())
          'e', 'E', 'f', 'g', 'G' ->
            String.format(Locale.US, spec + conversion, needNumber(value, "string.format"))
          'c' -> {
            val code = needNumber(value, "string.format").toInt()
            if (code !in 0..0x10FFFF) throw LuaError("string.format: %c out of range", 0)
            val charText = String(Character.toChars(code))
            val widthValue = width.toIntOrNull() ?: 0
            when {
              charText.length >= widthValue -> charText
              flags.contains('-') -> charText.padEnd(widthValue)
              else -> charText.padStart(widthValue)
            }
          }
          's' -> {
            var text = display(value)
            val precisionValue = precision.removePrefix(".").toIntOrNull()
            if (precisionValue != null && text.length > precisionValue) {
              text = text.substring(0, precisionValue)
            }
            val widthValue = width.toIntOrNull() ?: 0
            when {
              text.length >= widthValue -> text
              flags.contains('-') -> text.padEnd(widthValue)
              else -> text.padStart(widthValue)
            }
          }
          'q' -> {
            val text = needString(value, "string.format %q")
            buildString {
              append('"')
              for (ch in text) {
                when (ch) {
                  '"' -> append("\\\"")
                  '\\' -> append("\\\\")
                  '\n' -> append("\\n")
                  '\r' -> append("\\r")
                  '\t' -> append("\\t")
                  else ->
                    if (ch.code < 32) append("\\%03d".format(ch.code)) else append(ch)
                }
              }
              append('"')
            }
          }
          else -> throw LuaError("string.format: unsupported conversion '%$conversion'", 0)
        }
      } catch (e: java.util.IllegalFormatException) {
        throw LuaError("string.format: invalid format specifier '%$conversion'", 0)
      }
    out.append(piece)
    if (out.length > limits.maxStringLength) {
      throw LuaError("string size limit exceeded (max ${limits.maxStringLength} chars)", 0)
    }
    i = j
  }
  return checkString(out.toString(), 0)
}

private fun Interpreter.installMathLib() {
  val math = LuaTable()
  fun unary(name: String, fn: (Double) -> Double) {
    builtin(math, name) { interp, args ->
      listOf(LuaNum(fn(interp.needNumber(args.arg(0), "math.$name"))))
    }
  }
  unary("floor") { floor(it) }
  unary("ceil") { ceil(it) }
  unary("abs") { abs(it) }
  unary("sqrt") { sqrt(it) }
  unary("sin") { sin(it) }
  unary("cos") { cos(it) }
  unary("tan") { tan(it) }
  unary("asin") { asin(it) }
  unary("acos") { acos(it) }
  unary("exp") { exp(it) }
  builtin(math, "atan") { interp, args ->
    val y = interp.needNumber(args.arg(0), "math.atan")
    val x = args.arg(1)
    listOf(LuaNum(if (x is LuaNil) atan(y) else atan2(y, interp.needNumber(x, "math.atan"))))
  }
  builtin(math, "log") { interp, args ->
    val value = interp.needNumber(args.arg(0), "math.log")
    val base = args.arg(1)
    listOf(
      LuaNum(
        when {
          base is LuaNil -> ln(value)
          interp.needNumber(base, "math.log base") == 10.0 -> log10(value)
          else -> ln(value) / ln(interp.needNumber(base, "math.log base"))
        }
      )
    )
  }
  builtin(math, "max") { interp, args ->
    if (args.isEmpty()) throw LuaError("math.max: value expected", 0)
    listOf(LuaNum(args.maxOf { interp.needNumber(it, "math.max") }))
  }
  builtin(math, "min") { interp, args ->
    if (args.isEmpty()) throw LuaError("math.min: value expected", 0)
    listOf(LuaNum(args.minOf { interp.needNumber(it, "math.min") }))
  }
  builtin(math, "fmod") { interp, args ->
    val a = interp.needNumber(args.arg(0), "math.fmod")
    val b = interp.needNumber(args.arg(1), "math.fmod")
    listOf(LuaNum(a - (a / b).toLong() * b))
  }
  builtin(math, "modf") { interp, args ->
    val value = interp.needNumber(args.arg(0), "math.modf")
    val integral = if (value < 0) ceil(value) else floor(value)
    listOf(LuaNum(integral), LuaNum(value - integral))
  }
  builtin(math, "type") { _, args ->
    val value = args.arg(0)
    if (value !is LuaNum) {
      listOf(LuaNil)
    } else {
      listOf(LuaStr(if (value.v == floor(value.v)) "integer" else "float"))
    }
  }
  math.rawSet(LuaStr("pi"), LuaNum(Math.PI))
  math.rawSet(LuaStr("huge"), LuaNum(Double.POSITIVE_INFINITY))
  globals.rawSet(LuaStr("math"), math)
}

private fun Interpreter.installTableLib() {
  val table = LuaTable()
  builtin(table, "insert") { interp, args ->
    val target = interp.needTable(args.arg(0), "table.insert")
    val border = target.border()
    val position: Int
    val value: LuaValue
    if (args.size >= 3) {
      position = interp.needNumber(args.arg(1), "table.insert position").toInt()
      value = args.arg(2)
    } else {
      position = border + 1
      value = args.arg(1)
    }
    if (position < 1 || position > border + 1) {
      throw LuaError("table.insert: position out of bounds", 0)
    }
    for (i in border downTo position) {
      target.rawSet(LuaNum((i + 1).toDouble()), target.get(LuaNum(i.toDouble())))
    }
    interp.tableSet(target, LuaNum(position.toDouble()), value, 0)
    emptyList()
  }
  builtin(table, "remove") { interp, args ->
    val target = interp.needTable(args.arg(0), "table.remove")
    val border = target.border()
    val position =
      if (args.size > 1 && args.arg(1) !is LuaNil) {
        interp.needNumber(args.arg(1), "table.remove position").toInt()
      } else {
        border
      }
    if (border == 0 || position < 1 || position > border) {
      if (position == border + 1 || border == 0) return@builtin listOf(LuaNil)
      throw LuaError("table.remove: position out of bounds", 0)
    }
    val removed = target.get(LuaNum(position.toDouble()))
    for (i in position until border) {
      target.rawSet(LuaNum(i.toDouble()), target.get(LuaNum((i + 1).toDouble())))
    }
    target.rawSet(LuaNum(border.toDouble()), LuaNil)
    listOf(removed)
  }
  builtin(table, "concat") { interp, args ->
    val target = interp.needTable(args.arg(0), "table.concat")
    val separator =
      if (args.size > 1 && args.arg(1) !is LuaNil) {
        interp.needString(args.arg(1), "table.concat separator")
      } else {
        ""
      }
    val from =
      if (args.size > 2 && args.arg(2) !is LuaNil) {
        interp.needNumber(args.arg(2), "table.concat start").toInt()
      } else {
        1
      }
    val to =
      if (args.size > 3 && args.arg(3) !is LuaNil) {
        interp.needNumber(args.arg(3), "table.concat end").toInt()
      } else {
        target.border()
      }
    if (to - from > interp.limits.maxTableSize) {
      throw LuaError("table.concat: range too large", 0)
    }
    val sb = StringBuilder()
    for (i in from..to) {
      if (i > from) sb.append(separator)
      sb.append(interp.needString(target.get(LuaNum(i.toDouble())), "table.concat element"))
      if (sb.length > interp.limits.maxStringLength) {
        throw LuaError(
          "string size limit exceeded (max ${interp.limits.maxStringLength} chars)",
          0,
        )
      }
    }
    listOf(LuaStr(sb.toString()))
  }
  builtin(table, "pack") { interp, args ->
    val packed = LuaTable()
    args.forEachIndexed { i, value ->
      interp.tableSet(packed, LuaNum((i + 1).toDouble()), value, 0)
    }
    interp.tableSet(packed, LuaStr("n"), LuaNum(args.size.toDouble()), 0)
    listOf(packed)
  }
  builtin(table, "unpack") { interp, args ->
    val target = interp.needTable(args.arg(0), "table.unpack")
    val from =
      if (args.size > 1 && args.arg(1) !is LuaNil) {
        interp.needNumber(args.arg(1), "table.unpack start").toInt()
      } else {
        1
      }
    val to =
      if (args.size > 2 && args.arg(2) !is LuaNil) {
        interp.needNumber(args.arg(2), "table.unpack end").toInt()
      } else {
        target.border()
      }
    if (to - from + 1 > interp.limits.maxTableSize) {
      throw LuaError("table.unpack: too many results", 0)
    }
    if (from > to) emptyList()
    else (from..to).map { target.get(LuaNum(it.toDouble())) }
  }
  builtin(table, "sort") { interp, args ->
    val target = interp.needTable(args.arg(0), "table.sort")
    val comparator = args.arg(1)
    val border = target.border()
    val items = (1..border).map { target.get(LuaNum(it.toDouble())) }.toMutableList()
    val ordering =
      Comparator<LuaValue> { a, b ->
        val less =
          if (comparator is LuaNil) {
            when {
              a is LuaNum && b is LuaNum -> a.v < b.v
              a is LuaStr && b is LuaStr -> a.v < b.v
              else ->
                throw LuaError(
                  "table.sort: attempt to compare ${interp.typeName(a)} with ${interp.typeName(b)}",
                  0,
                )
            }
          } else {
            interp.truthy(interp.callValue(comparator, listOf(a, b), 0).firstOrNull() ?: LuaNil)
          }
        when {
          less -> -1
          interp.luaEquals(a, b) -> 0
          else -> 1
        }
      }
    items.sortWith(ordering)
    items.forEachIndexed { i, value ->
      target.rawSet(LuaNum((i + 1).toDouble()), value)
    }
    emptyList()
  }
  globals.rawSet(LuaStr("table"), table)
}

private fun Interpreter.installHostBridge() {
  val ondalira = LuaTable()
  builtin(ondalira, "command") { interp, args ->
    val name = interp.needString(args.arg(0), "ondalira.command name")
    val host =
      interp.hostCommandOrNull()
        ?: throw LuaError("ondalira.command: no host command handler registered", 0)
    val argsTable =
      when (val raw = args.arg(1)) {
        is LuaNil -> emptyMap()
        is LuaTable -> interp.tableToHostMap(raw)
        else -> throw LuaError("ondalira.command: args table expected", 0)
      }
    val result =
      try {
        host(name, argsTable)
      } catch (e: LuaError) {
        throw e
      } catch (e: Exception) {
        if (e is InterruptedException ||
          e.javaClass.name == "kotlinx.coroutines.CancellationException"
        ) {
          throw e
        }
        throw LuaError("host command '$name' failed: ${e.message ?: e.javaClass.simpleName}", 0)
      }
    listOf(interp.kotlinToLua(result, 0))
  }
  builtin(ondalira, "log") { interp, args ->
    interp.appendLog(args.joinToString("\t") { interp.display(it) })
    emptyList()
  }
  ondalira.rawSet(LuaStr("version"), LuaStr("1.0"))
  globals.rawSet(LuaStr("ondalira"), ondalira)
}
