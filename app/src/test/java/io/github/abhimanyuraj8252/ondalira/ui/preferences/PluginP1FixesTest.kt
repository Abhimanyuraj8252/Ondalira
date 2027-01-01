// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P1 plugin fixes: no artificial storage cap (disk-space based only),
 * execute-path bundle cache, and relaxed JS entry format (helpers allowed,
 * imports/async rejected with clear errors, old exact format unchanged).
 */
class PluginP1FixesTest {
  @Before
  fun setUp() {
    BundleActions.clearEntryCacheForTests()
  }

  // ── 1. Storage quota: disk-space based, no artificial cap ────────────────

  @Test
  fun storageQuotaHasNoArtificialCapOnlyDiskSpace() {
    val gib = 1024L * 1024 * 1024
    // Far beyond the old 10 MiB per-profile cap: fine when the disk has room.
    assertTrue(PluginInvocationBroker.checkStorageQuota(500L * 1024 * 1024, gib).withinLimit)
    assertTrue(PluginInvocationBroker.checkStorageQuota(gib, gib).withinLimit)
    // Only a genuinely full volume refuses, and a zero-growth write always fits.
    assertFalse(PluginInvocationBroker.checkStorageQuota(gib + 1, gib).withinLimit)
    assertFalse(PluginInvocationBroker.checkStorageQuota(1L, 0L).withinLimit)
    assertTrue(PluginInvocationBroker.checkStorageQuota(0L, 0L).withinLimit)
  }

  @Test
  fun pluginStorageBridgeStoresBeyondOldCapAndReportsDiskFullClearly() {
    val tmp = kotlin.io.path.createTempDirectory("ond_p1_store_test").toFile()
    try {
      val bigValue = "x".repeat(11 * 1024 * 1024) // beyond the old 10 MiB cap
      val written =
        PluginStorageBridge.applyMutationsInDir(
          baseDir = tmp,
          profileId = "default",
          pluginId = "dev.ondalira.big",
          setEntries = mapOf("blob" to bigValue),
          removeKeys = emptyList(),
          quotaCheck = { delta ->
            PluginInvocationBroker.checkStorageQuota(delta, Long.MAX_VALUE).withinLimit
          },
        ).getOrThrow()
      assertEquals(bigValue.length, written["blob"]!!.length)
      assertEquals(
        bigValue.length,
        PluginStorageBridge.readMap(tmp, "default", "dev.ondalira.big")["blob"]!!.length,
      )

      // Disk-full refusal is a clear storage message, never a quota cap.
      val refused =
        PluginStorageBridge.applyMutationsInDir(
          tmp, "default", "dev.ondalira.big",
          mapOf("more" to "y"), emptyList(), quotaCheck = { false },
        )
      assertTrue(refused.isFailure)
      val message = refused.exceptionOrNull()!!.message!!
      assertTrue(message.contains("storage is full", ignoreCase = true))
      assertFalse(message.contains("10 MiB"))
    } finally {
      tmp.deleteRecursively()
    }
  }

  // ── 2. Execute-path cache ────────────────────────────────────────────────

  private fun manifest(name: String = "Cache Test") =
    PluginManifestV2(
      id = "dev.ondalira.cache",
      name = name,
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action"),
      actions = listOf(PluginActionSpec("act", "player.more", "Act")),
    )

  private fun fingerprint(
    path: String = "/data/pkg/package.vqp",
    sizeBytes: Long = 4096L,
    modifiedMs: Long = 1_700_000_000_000L,
    sha256: String = "abc123",
    manifest: PluginManifestV2 = manifest(),
  ) = BundleFileFingerprint(path, sizeBytes, modifiedMs, sha256, manifest)

  @Test
  fun bundleEntryCacheHitOnlyWhenFingerprintUnchanged() {
    val cache = BundleEntryCache(maxEntries = 4)
    val fp = fingerprint()
    assertNull(cache.get(fp))
    cache.put(fp, "entry-source")
    assertEquals("entry-source", cache.get(fp)) // hit: unchanged bundle
    // Any change to file identity or bundle record is a miss (re-inspect).
    assertNull(cache.get(fingerprint(modifiedMs = fp.modifiedMs + 1)))
    assertNull(cache.get(fingerprint(sizeBytes = fp.sizeBytes + 1)))
    assertNull(cache.get(fingerprint(path = "/data/other/package.vqp")))
    assertNull(cache.get(fingerprint(sha256 = "different")))
    assertNull(cache.get(fingerprint(manifest = manifest(name = "Renamed"))))
    assertEquals("entry-source", cache.get(fp))
  }

  @Test
  fun bundleEntryCacheIsBoundedLruAndThreadSafe() {
    val cache = BundleEntryCache(maxEntries = 2)
    cache.put(fingerprint(path = "/a"), "a")
    cache.put(fingerprint(path = "/b"), "b")
    assertEquals("a", cache.get(fingerprint(path = "/a"))) // a now most-recent
    cache.put(fingerprint(path = "/c"), "c") // evicts b, the eldest
    assertEquals(2, cache.size())
    assertNull(cache.get(fingerprint(path = "/b")))
    assertEquals("a", cache.get(fingerprint(path = "/a")))
    assertEquals("c", cache.get(fingerprint(path = "/c")))

    val shared = BundleEntryCache(maxEntries = 8)
    val threads =
      (0 until 8).map { t ->
        thread {
          repeat(200) { n ->
            val fp = fingerprint(path = "/p$t-$n", modifiedMs = n.toLong())
            shared.put(fp, "src-$t-$n")
            shared.get(fp)
            shared.get(fingerprint())
          }
        }
      }
    threads.forEach { it.join() }
    assertTrue(shared.size() <= 8)
  }

  private fun storedZip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zip ->
      for ((name, data) in entries) {
        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = data.size.toLong()
        entry.crc = CRC32().apply { update(data) }.value
        entry.time = 1_700_000_000_000L
        zip.putNextEntry(entry)
        zip.write(data)
        zip.closeEntry()
      }
    }
    return baos.toByteArray()
  }

  private fun bundleZip(entrySource: String): ByteArray {
    val manifestJson =
      """{"schemaVersion":1,"id":"dev.ondalira.cache","name":"Cache Test","version":"1.0.0","runtime":"js-module","entry":"index.mjs","permissions":["player.read","ui.action"],"actions":[{"id":"act","slot":"player.more","title":"Act"}]}"""
    return storedZip(
      listOf(
        "manifest.json" to manifestJson.toByteArray(),
        "index.mjs" to entrySource.toByteArray(),
      ),
    )
  }

  @Test
  fun decodeActionFromFileReusesVerifiedSourceUntilFileChanges() {
    val oldSource = "export function onAction(ctx, action) { return 'old'; }"
    val newSource = "export function onAction(ctx, action) { return 'new'; }"
    assertEquals(oldSource.length, newSource.length)
    val oldZip = bundleZip(oldSource)
    val newZip = bundleZip(newSource)
    assertEquals(oldZip.size, newZip.size) // same size: only mtime/hash differ

    val file = File.createTempFile("ondalira-bundle", ".vqp")
    try {
      file.writeBytes(oldZip)
      assertTrue(file.setLastModified(1_700_000_000_000L))
      val installed =
        InstalledBundleV2(
          manifest(),
          PluginPlatformV2.sha256Hex(oldZip),
          oldZip.size.toLong(),
          listOf("manifest.json", "index.mjs"),
          oldSource,
        )
      val first = BundleActions.decodeActionFromFile(installed, file, "act")
      assertTrue(first.playerAction.source!!.contains("'old'"))

      // Same size + same mtime: cached verified source is reused without
      // re-hashing/re-inspecting (the swapped bytes would fail the hash).
      val mtime = file.lastModified()
      file.writeBytes(newZip)
      assertTrue(file.setLastModified(mtime))
      val cached = BundleActions.decodeActionFromFile(installed, file, "act")
      assertTrue(cached.playerAction.source!!.contains("'old'"))

      // File changed (mtime moved): full re-verification runs and refuses.
      assertTrue(file.setLastModified(mtime + 60_000L))
      assertTrue(
        runCatching { BundleActions.decodeActionFromFile(installed, file, "act") }.isFailure,
      )
    } finally {
      file.delete()
      BundleActions.clearEntryCacheForTests()
    }
  }

  // ── 3. JS entry format ───────────────────────────────────────────────────

  private fun wrapError(source: String): String {
    val result = runCatching { BundleActions.wrapJsEntry(source) }
    assertTrue("expected wrap to fail for: $source", result.isFailure)
    return result.exceptionOrNull()!!.message!!
  }

  @Test
  fun oldExactEntryFormatStillWorks() {
    val position =
      BundleActions.wrapJsEntry(
        "export function onPosition(positionMs) { return 'at ' + positionMs; }",
      )
    assertEquals(BundleActions.JsEntryKind.ON_POSITION, position.kind)
    assertTrue(position.body.contains("function onPosition(positionMs)"))
    assertTrue(position.body.contains("return onPosition(__ondalira_positionMs);"))
    assertFalse(position.body.contains("export"))

    val action =
      BundleActions.wrapJsEntry(
        "export function onAction(ctx, action) { return action.title; }",
      )
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, action.kind)
    assertTrue(action.body.contains("return onAction(__ondalira_ctx, __ondalira_action);"))
  }

  @Test
  fun helperAndMultiFunctionModuleIsAccepted() {
    val entry =
      BundleActions.wrapJsEntry(
        """
        const PREFIX = "hi ";
        function shout(text) { return PREFIX + text.toUpperCase(); }
        const suffix = (text) => text + "!";
        export function onAction(ctx, action) {
          return suffix(shout(action.title));
        }
        function unusedHelper() { return 1; }
        export { unusedHelper };
        """.trimIndent(),
      )
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, entry.kind)
    assertTrue(entry.body.contains("function shout(text)"))
    assertTrue(entry.body.contains("const PREFIX"))
    assertTrue(entry.body.contains("function unusedHelper()"))
    assertFalse(entry.body.contains("export"))
    assertTrue(entry.body.trimEnd().endsWith("return onAction(__ondalira_ctx, __ondalira_action);"))

    // Arrow-function entry, plain declaration + export list, renamed params.
    val event =
      BundleActions.wrapJsEntry(
        """
        function label(name) { return "ev:" + name; }
        export const onEvent = (context, name) => label(name);
        """.trimIndent(),
      )
    assertEquals(BundleActions.JsEntryKind.ON_EVENT, event.kind)
    assertTrue(event.body.contains("return onEvent(__ondalira_ctx, __ondalira_event);"))

    val plain =
      BundleActions.wrapJsEntry(
        """
        function onAction(c, a) { return a.title; }
        export { onAction };
        """.trimIndent(),
      )
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, plain.kind)
  }

  @Test
  fun helperModuleDecodesThroughBundlePath() {
    val source =
      """
      function shout(text) { return text.toUpperCase(); }
      export function onAction(ctx, action) { return shout(action.title); }
      """.trimIndent()
    val zip = bundleZip(source)
    val installed =
      InstalledBundleV2(
        manifest(),
        PluginPlatformV2.sha256Hex(zip),
        zip.size.toLong(),
        listOf("manifest.json", "index.mjs"),
        source,
      )
    val decoded = BundleActions.decodeAction(installed, zip, "act")
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, decoded.jsEntryKind)
    assertTrue(decoded.playerAction.source!!.contains("function shout(text)"))
  }

  @Test
  fun asyncEntryAndHelpersAreRejectedWithClearMessage() {
    val entryMessage =
      wrapError("export async function onAction(ctx, action) { return 'x'; }")
    assertTrue(entryMessage.contains("Async plugin functions are not supported"))
    assertTrue(entryMessage.contains("synchronously"))

    val arrowMessage =
      wrapError("export const onAction = async (ctx, action) => 'x';")
    assertTrue(arrowMessage.contains("Async plugin functions are not supported"))

    val helperMessage =
      wrapError(
        """
        async function load() { return 1; }
        export function onAction(ctx, action) { return 'x'; }
        """.trimIndent(),
      )
    assertTrue(helperMessage.contains("Async plugin functions are not supported"))
  }

  @Test
  fun importsAreRejectedWithClearMessage() {
    val staticMessage =
      wrapError(
        """
        import { shout } from "./helpers.js";
        export function onAction(ctx, action) { return shout(action.title); }
        """.trimIndent(),
      )
    assertTrue(staticMessage.contains("Plugin imports are not supported"))
    assertTrue(staticMessage.contains("entry file"))

    val dynamicMessage =
      wrapError(
        """
        export function onAction(ctx, action) { const m = import("./helpers.js"); return 'x'; }
        """.trimIndent(),
      )
    assertTrue(dynamicMessage.contains("Plugin imports are not supported"))

    val reExportMessage = wrapError("""export { shout } from "./helpers.js";""")
    assertTrue(reExportMessage.contains("Plugin imports are not supported"))
  }

  @Test
  fun importAsyncAndExportInsideStringsCommentsAndRegexAreIgnored() {
    val entry =
      BundleActions.wrapJsEntry(
        """
        // import { x } from "./x.js"; async function onAction() {}
        const note = "import y; async function onEvent() {} export function onPosition() {}";
        const pattern = /async function onAction\(/;
        const tpl = `export function onEvent() {}`;
        export function onAction(ctx, action) { return note + action.title; }
        """.trimIndent(),
      )
    assertEquals(BundleActions.JsEntryKind.ON_ACTION, entry.kind)
  }

  @Test
  fun missingMultipleAndGeneratorEntriesAreRejectedClearly() {
    assertTrue(
      wrapError("function helper() { return 1; }")
        .contains("define exactly one entry function"),
    )
    assertTrue(
      wrapError(
        """
        export function onAction(ctx, action) { return 'a'; }
        export function onEvent(ctx, event) { return 'e'; }
        """.trimIndent(),
      ).contains("exactly one entry function"),
    )
    assertTrue(
      wrapError("export function* onAction(ctx, action) { yield 'x'; }")
        .contains("Generator plugin entry"),
    )
  }
}
