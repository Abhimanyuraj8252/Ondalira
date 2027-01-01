/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginPlatformV2Test {

  private fun buildZip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
      }
    }
    return out.toByteArray()
  }

  @Test
  fun acceptsValidSection14QuickSceneV2Bundle() {
    val manifest =
      """
      {
        "schemaVersion": 1,
        "id": "dev.ondalira.samples.quickscene",
        "name": "Quick Scene",
        "version": "1.0.0",
        "hostApi": { "min": 1, "max": 1 },
        "runtime": "js-module",
        "entry": "main.mjs",
        "permissions": ["ui.action", "player.read", "markers.write"],
        "actions": [{ "id": "save-scene", "slot": "player.more", "title": "Save current scene" }]
      }
      """.trimIndent()
    val entry = "export async function onAction(ctx, action) { return { status: 'saved' }; }"
    val zip = buildZip(listOf("manifest.json" to manifest.encodeToByteArray(), "main.mjs" to entry.encodeToByteArray()))
    val inspected = PluginPlatformV2.inspectBundleArchive(zip, "Test").getOrThrow()
    assertEquals("dev.ondalira.samples.quickscene", inspected.manifest.id)
    assertEquals("js-module", inspected.manifest.runtime)
    assertFalse(inspected.enabled)
    assertEquals("Deny", inspected.grantScope)
  }

  @Test
  fun rejectsZipSlipCaseCollisionAndExecutablePayloads() {
    val manifest = """{"schemaVersion":1,"id":"dev.test.bad","name":"Bad","hostApi":{"min":1,"max":1},"runtime":"js-module","entry":"main.js"}"""
    val traversal = buildZip(listOf("manifest.json" to manifest.encodeToByteArray(), "../evil.js" to "x".encodeToByteArray()))
    assertTrue(PluginPlatformV2.inspectBundleArchive(traversal).isFailure)

    val collision = buildZip(listOf("manifest.json" to manifest.encodeToByteArray(), "main.js" to "a".encodeToByteArray(), "MAIN.JS" to "b".encodeToByteArray()))
    assertTrue(PluginPlatformV2.inspectBundleArchive(collision).isFailure)

    val binary = buildZip(listOf("manifest.json" to manifest.encodeToByteArray(), "main.js" to "a".encodeToByteArray(), "evil.so" to byteArrayOf(1, 2)))
    assertTrue(PluginPlatformV2.inspectBundleArchive(binary).isFailure)
  }

  @Test
  fun rejectsUnsupportedHostApiAndRuntime() {
    val futureApi = """{"schemaVersion":1,"id":"dev.test.future","name":"Future","hostApi":{"min":9,"max":10},"runtime":"js-module","entry":"main.js"}"""
    val zipApi = buildZip(listOf("manifest.json" to futureApi.encodeToByteArray(), "main.js" to "a".encodeToByteArray()))
    assertTrue(PluginPlatformV2.inspectBundleArchive(zipApi).isFailure)

    val badRuntime = """{"schemaVersion":1,"id":"dev.test.py","name":"Py","hostApi":{"min":1,"max":1},"runtime":"python-exec","entry":"main.js"}"""
    val zipRt = buildZip(listOf("manifest.json" to badRuntime.encodeToByteArray(), "main.js" to "a".encodeToByteArray()))
    assertTrue(PluginPlatformV2.inspectBundleArchive(zipRt).isFailure)
  }

  @Test
  fun validatesScriptFilenamesAndGithubRawUrls() {
    assertEquals("my_script.lua", PluginPlatformV2.sanitizeScriptFilename("folder/my script.lua"))
    assertEquals("helper.mjs", PluginPlatformV2.sanitizeScriptFilename("helper.mjs"))
    assertTrue(runCatching { PluginPlatformV2.sanitizeScriptFilename("evil.sh") }.isFailure)

    assertTrue(PluginPlatformV2.isValidSinglePluginUrl("https://raw.githubusercontent.com/user/repo/main/plugin.vqp"))
    assertTrue(PluginPlatformV2.isValidSinglePluginUrl("https://raw.githubusercontent.com/user/repo/main/tool.lua"))
    assertFalse(PluginPlatformV2.isValidSinglePluginUrl("https://evil.com/plugin.vqp"))
    assertFalse(PluginPlatformV2.isValidSinglePluginUrl("https://raw.githubusercontent.com/user/repo/main/plugin.vqp?token=1"))
  }
}
