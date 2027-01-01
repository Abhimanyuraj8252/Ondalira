/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.di

import io.github.abhimanyuraj8252.ondalira.domain.anime4k.Anime4KManager
import io.github.abhimanyuraj8252.ondalira.domain.fonts.GoogleFontsRepository
import io.github.abhimanyuraj8252.ondalira.domain.hdr.HdrToysManager
import io.github.abhimanyuraj8252.ondalira.domain.hdr.MpvShaderRuntime
import io.github.abhimanyuraj8252.ondalira.domain.torrent.TorrentStreamingEngine
import io.github.abhimanyuraj8252.ondalira.network.AndroidCookieJar
import io.github.abhimanyuraj8252.ondalira.network.SharedHttpClient
import io.github.abhimanyuraj8252.ondalira.preferences.AiPreferences
import io.github.abhimanyuraj8252.ondalira.repository.IntroDbRepository
import io.github.abhimanyuraj8252.ondalira.repository.ai.AiClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.AiService
import io.github.abhimanyuraj8252.ondalira.repository.ai.AnthropicClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.GroqClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.GroqSpeechClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.OpenAiClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.OpenCodeClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.OpenRouterClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.OpenRouterSpeechClient
import io.github.abhimanyuraj8252.ondalira.repository.ai.RealtimeSubtitleService
import io.github.abhimanyuraj8252.ondalira.repository.ai.SubtitleGenerationService
import io.github.abhimanyuraj8252.ondalira.repository.ai.TogetherClient
import io.github.abhimanyuraj8252.ondalira.repository.subtitle.OnlineSubtitleFileStore
import io.github.abhimanyuraj8252.ondalira.repository.subtitle.OnlineSubtitleOrchestrator
import io.github.abhimanyuraj8252.ondalira.repository.subtitlehub.SubtitleHubRepository
import io.github.abhimanyuraj8252.ondalira.repository.wyzie.WyzieSearchRepository
import io.github.abhimanyuraj8252.ondalira.ui.player.MpvConfigCache
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSessionShaderRuntime
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.util.concurrent.TimeUnit

val domainModule =
  module {
    single { AndroidCookieJar() }
    single<OkHttpClient> {
      SharedHttpClient.derive {
        connectTimeout(30, TimeUnit.SECONDS)
        cookieJar(get<AndroidCookieJar>())
      }
    }
    single { Anime4KManager(androidContext()) }
    single<MpvShaderRuntime> { PlaybackSessionShaderRuntime }
    single { MpvConfigCache(androidContext(), get()) }
    single { HdrToysManager(androidContext(), get()) }
    single { GoogleFontsRepository(androidContext(), get()) }
    single { OnlineSubtitleFileStore(androidContext(), get()) }
    single { WyzieSearchRepository(androidContext(), get(), get(), get(), get()) }
    single { SubtitleHubRepository(get(), get(), get(), get()) }
    single { OnlineSubtitleOrchestrator(get<WyzieSearchRepository>(), get<SubtitleHubRepository>()) }
    single { IntroDbRepository(get(), get(), androidContext()) }
    single { OpenCodeClient(get(), get()) }
    single { GroqClient(get(), get()) }
    single { OpenAiClient(get(), get()) }
    single { AnthropicClient(get(), get()) }
    single { OpenRouterClient(get(), get()) }
    single { TogetherClient(get(), get()) }
    single { GroqSpeechClient(get(), get()) }
    single { OpenRouterSpeechClient(get(), get()) }
    single<AiClient>(named("opencode")) { OpenCodeClient(get(), get()) }
    single<AiClient>(named("groq")) { GroqClient(get(), get()) }
    single<AiClient>(named("openai")) { OpenAiClient(get(), get()) }
    single<AiClient>(named("anthropic")) { AnthropicClient(get(), get()) }
    single<AiClient>(named("openrouter")) { OpenRouterClient(get(), get()) }
    single<AiClient>(named("together")) { TogetherClient(get(), get()) }
    single<AiClient>(named("custom_openai")) {
      val preferences = get<AiPreferences>()
      OpenAiClient(
        get(),
        get(),
        baseUrl = { preferences.customOpenAiBaseUrl.get() },
        providerName = "Custom OpenAI-compatible",
        compatible = true,
      )
    }
    single { SubtitleGenerationService(androidContext(), get(), get(), get(), get(), get()) }
    single { RealtimeSubtitleService(androidContext(), get(), get(), get(), get(), get(), get()) }
    single {
      AiService(
        androidContext(),
        get<AiPreferences>(),
        get<AiClient>(named("opencode")),
        get<AiClient>(named("groq")),
        get<AiClient>(named("openai")),
        get<AiClient>(named("anthropic")),
        get<AiClient>(named("openrouter")),
        get<AiClient>(named("together")),
        get<AiClient>(named("custom_openai")),
        get<Json>(),
      )
    }
    single {
      io.github.abhimanyuraj8252.ondalira.domain.syncplay
        .SyncplayManager(androidContext())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.lyrics
        .LrcLibApiService(get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .AppleMusicArtworkRepository(get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .TidalArtworkRepository(get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .SpotifyToken(androidContext(), get(), get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .SpotifyArtworkRepository(get(), get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .MotionArtworkResolver(get(), get(), get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.artwork
        .HighQualityArtworkRepository(androidContext(), get(), get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.lyrics
        .LyricsTranslationService(get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.repository.lyrics
        .LyricsRepository(androidContext(), get(), get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.data.lyrics
        .LrclibClient(get())
    }
    single {
      io.github.abhimanyuraj8252.ondalira.repository.lyrics
        .LyricsRoomCache(androidContext())
    }
    single {
      // Phase A Auto Sync (1 Jan): envelope + cross-correlation estimator,
      // no model and no APK growth. One engine instance backs both L3
      // hooks (offset measurement and plain-text smart alignment).
      io.github.abhimanyuraj8252.ondalira.repository.lyrics
        .LyricsAutoSyncEngine(androidContext())
    }
    single {
      val autoSync = get<io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsAutoSyncEngine>()
      io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsSyncManager(
        cache = get<io.github.abhimanyuraj8252.ondalira.repository.lyrics.LyricsRoomCache>(),
        autoFixOffset = autoSync,
        smartAlign = autoSync,
      )
    }
    single { TorrentStreamingEngine(androidContext()) }
    single {
      io.github.abhimanyuraj8252.ondalira.repository
        .SeerrRepository(get(), get(), get())
    }
  }
