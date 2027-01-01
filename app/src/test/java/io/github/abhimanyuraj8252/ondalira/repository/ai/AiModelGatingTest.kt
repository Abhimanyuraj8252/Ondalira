/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.repository.ai

import io.github.abhimanyuraj8252.ondalira.preferences.AiPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AiProvider
import io.github.abhimanyuraj8252.ondalira.preferences.preference.Preference
import io.github.abhimanyuraj8252.ondalira.preferences.preference.PreferenceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelGatingTest {
  private class MapPreferenceStore(
    initial: Map<String, Any> = emptyMap(),
  ) : PreferenceStore {
    private val values = initial.toMutableMap()

    override fun getString(key: String, defaultValue: String): Preference<String> = pref(key, defaultValue)
    override fun getLong(key: String, defaultValue: Long): Preference<Long> = pref(key, defaultValue)
    override fun getInt(key: String, defaultValue: Int): Preference<Int> = pref(key, defaultValue)
    override fun getFloat(key: String, defaultValue: Float): Preference<Float> = pref(key, defaultValue)
    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> = pref(key, defaultValue)
    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> = pref(key, defaultValue)
    override fun <T> getObject(
      key: String,
      defaultValue: T,
      serializer: (T) -> String,
      deserializer: (String) -> T,
    ): Preference<T> =
      object : Preference<T> {
        override fun key(): String = key
        override fun get(): T = (values[key] as? String)?.let(deserializer) ?: defaultValue
        override fun set(value: T) {
          values[key] = serializer(value)
        }
        override fun isSet(): Boolean = values.containsKey(key)
        override fun delete() {
          values.remove(key)
        }
        override fun defaultValue(): T = defaultValue
        override fun changes(): Flow<T> = MutableStateFlow(get())
        override fun stateIn(scope: kotlinx.coroutines.CoroutineScope): StateFlow<T> = MutableStateFlow(get())
      }

    override fun getAll(): Map<String, *> = values.toMap()

    @Suppress("UNCHECKED_CAST")
    private fun <T> pref(key: String, defaultValue: T): Preference<T> =
      object : Preference<T> {
        override fun key(): String = key
        override fun get(): T = (values[key] as? T) ?: defaultValue
        override fun set(value: T) {
          values[key] = value as Any
        }
        override fun isSet(): Boolean = values.containsKey(key)
        override fun delete() {
          values.remove(key)
        }
        override fun defaultValue(): T = defaultValue
        override fun changes(): Flow<T> = MutableStateFlow(get())
        override fun stateIn(scope: kotlinx.coroutines.CoroutineScope): StateFlow<T> = MutableStateFlow(get())
      }
  }

  @Test
  fun legacyModelsAreNotMigratedWithoutApiKey() {
    val store =
      MapPreferenceStore(
        mapOf(
          "ai_provider" to AiProvider.OPENROUTER.name,
          "ai_available_models" to """[{"id":"openai/gpt-4o","displayName":"GPT-4o","isFree":false}]""",
          "ai_selected_model" to "openai/gpt-4o",
          "ai_openrouter_api_key" to "",
        ),
      )

    val prefs = AiPreferences(store)

    assertEquals("[]", prefs.availableModelsFor(AiProvider.OPENROUTER).get())
    assertEquals("", prefs.selectedModelFor(AiProvider.OPENROUTER).get())
  }

  @Test
  fun legacyModelsAreMigratedWhenApiKeyExists() {
    val cached = """[{"id":"openai/gpt-4o","displayName":"GPT-4o","isFree":false}]"""
    val store =
      MapPreferenceStore(
        mapOf(
          "ai_provider" to AiProvider.OPENROUTER.name,
          "ai_available_models" to cached,
          "ai_selected_model" to "openai/gpt-4o",
          "ai_openrouter_api_key" to "sk-or-test",
        ),
      )

    val prefs = AiPreferences(store)

    assertEquals(cached, prefs.availableModelsFor(AiProvider.OPENROUTER).get())
    assertEquals("openai/gpt-4o", prefs.selectedModelFor(AiProvider.OPENROUTER).get())
  }

  @Test
  fun openRouterRejectsBlankApiKeyBeforeNetworkCall() =
    runBlocking {
      val client = OpenRouterClient(OkHttpClient(), Json { ignoreUnknownKeys = true })

      val models = client.fetchModels("")
      val speech = client.fetchSpeechModels("   ")

      assertTrue(models.isFailure)
      assertTrue(speech.isFailure)
    }

  @Test
  fun textModelFilterExcludesNonChatModels() {
    assertTrue(AiModelCapabilities.isTextGenerationModel("openai/gpt-4.1"))
    assertTrue(AiModelCapabilities.isTextGenerationModel("anthropic/claude-sonnet-4"))
    assertFalse(AiModelCapabilities.isTextGenerationModel("openai/whisper-large-v3"))
    assertFalse(AiModelCapabilities.isTextGenerationModel("openai/text-embedding-3-large"))
    assertFalse(AiModelCapabilities.isTextGenerationModel("openai/dall-e-3"))
  }
}
