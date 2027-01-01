// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Xml
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.network.awaitResponse
import io.github.abhimanyuraj8252.ondalira.preferences.DownloadPreferences
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class PodcastEpisode(
  val id: String,
  val title: String,
  val audioUrl: String,
  val pubDate: String = "",
  val duration: String = "",
  val played: Boolean = false,
  val localPath: String = "",
  val bookmarksMs: List<Long> = emptyList(),
)

@Serializable
data class PodcastFeed(
  val url: String,
  val title: String,
  val episodes: List<PodcastEpisode> = emptyList(),
  val retainNextN: Int = 3,
  val autoRefresh: Boolean = true,
  val lastRefreshedMs: Long = 0L,
)

internal object FeedParsers {
  fun parseOpmlUrls(xml: String): List<String> {
    val urls = linkedSetOf<String>()
    val regex = Regex("""xmlUrl\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
    regex.findAll(xml).forEach { match ->
      urls += match.groupValues[1].replace("&amp;", "&").trim()
    }
    return urls.toList()
  }

  fun parseRssFeed(xml: String, fallbackUrl: String): PodcastFeed {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(StringReader(xml))
    var feedTitle = fallbackUrl
    var inItem = false
    var tag = ""
    var epTitle = ""
    var epAudio = ""
    var epDate = ""
    var epDur = ""
    var epGuid = ""
    val episodes = mutableListOf<PodcastEpisode>()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          tag = parser.name.orEmpty().lowercase()
          if (tag == "item" || tag == "entry") {
            inItem = true
            epTitle = ""
            epAudio = ""
            epDate = ""
            epDur = ""
            epGuid = ""
          } else if (inItem && tag == "enclosure") {
            val url = parser.getAttributeValue(null, "url").orEmpty()
            if (url.startsWith("http")) epAudio = url
          } else if (inItem && tag == "link") {
            val href = parser.getAttributeValue(null, "href").orEmpty()
            val rel = parser.getAttributeValue(null, "rel").orEmpty()
            if (href.startsWith("http") && (rel == "enclosure" || epAudio.isBlank())) epAudio = href
          }
        }
        XmlPullParser.TEXT -> {
          val text = parser.text?.trim().orEmpty()
          if (text.isNotEmpty()) {
            if (!inItem && tag == "title" && feedTitle == fallbackUrl) {
              feedTitle = text
            } else if (inItem) {
              when (tag) {
                "title" -> if (epTitle.isBlank()) epTitle = text
                "guid", "id" -> if (epGuid.isBlank()) epGuid = text
                "pubdate", "published", "updated" -> if (epDate.isBlank()) epDate = text.take(16)
                "itunes:duration", "duration" -> if (epDur.isBlank()) epDur = text
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val endName = parser.name.orEmpty().lowercase()
          if (endName == "item" || endName == "entry") {
            if (epAudio.isNotBlank() && epTitle.isNotBlank()) {
              episodes +=
                PodcastEpisode(
                  id = epGuid.ifBlank { epAudio },
                  title = epTitle,
                  audioUrl = epAudio,
                  pubDate = epDate,
                  duration = epDur,
                )
            }
            inItem = false
          }
          tag = ""
        }
      }
      event = parser.next()
    }
    return PodcastFeed(url = fallbackUrl, title = feedTitle, episodes = episodes.distinctBy { it.id }.take(100))
  }
}

@Serializable
object PodcastLibraryScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val httpClient = koinInject<OkHttpClient>()
    val json = koinInject<Json>()
    val downloadPrefs = koinInject<DownloadPreferences>()
    val downloadCoordinator = koinInject<io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator>()
    val downloadLocations = koinInject<io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLocations>()
    val downloadDb = koinInject<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>()
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ondalira_podcasts", Context.MODE_PRIVATE) }
    var refreshSchedule by remember { mutableStateOf(PodcastRefreshScheduler.getSchedule(context)) }
    var wifiOnlyRefresh by remember { mutableStateOf(PodcastRefreshScheduler.isWifiOnly(context)) }
    val budgetMb = remember { downloadPrefs.storageBudgetMb.get().coerceAtLeast(128) }

    var episodeLinks by remember { mutableStateOf("") }
    if (episodeLinks.isNotEmpty()) {
      io.github.abhimanyuraj8252.ondalira.ui.downloads.BatchLinksDialog(
        singleVideo = false, initialInput = episodeLinks,
        onDismiss = { episodeLinks = "" },
        onQueued = { count -> AppToast.makeText(context, "Queued $count episodes", AppToast.LENGTH_SHORT).show() },
      )
    }

    var feeds by remember {
      mutableStateOf(
        runCatching {
          val raw = prefs.getString("feeds_json", "[]") ?: "[]"
          json.decodeFromString(ListSerializer(PodcastFeed.serializer()), raw)
        }.getOrDefault(emptyList()),
      )
    }
    var feedUrlInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    fun saveFeeds(updated: List<PodcastFeed>) {
      feeds = updated
      prefs.edit().putString("feeds_json", json.encodeToString(ListSerializer(PodcastFeed.serializer()), updated)).apply()
    }

    suspend fun fetchFeed(url: String): Result<PodcastFeed> =
      withContext(Dispatchers.IO) {
        runCatching {
          require(url.startsWith("http://") || url.startsWith("https://")) { "Enter an http or https RSS feed URL" }
          val req = Request.Builder().url(url).header("User-Agent", "Ondalira Podcast/1.0").get().build()
          httpClient.newCall(req).awaitResponse().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            val source = res.body.source()
            require(!source.request(4L * 1024 * 1024 + 1)) { "Feed exceeds 4 MiB" }
            val body = res.body.string()
            FeedParsers.parseRssFeed(body, url)
          }
        }
      }

    fun addFeedUrl(url: String) {
      val trimmed = url.trim()
      if (trimmed.isBlank()) return
      scope.launch {
        isLoading = true
        fetchFeed(trimmed)
          .onSuccess { fetched ->
            val existing = feeds.firstOrNull { it.url == fetched.url }
            val playedIds = existing?.episodes?.filter { it.played }?.map { it.id }?.toSet().orEmpty()
            val merged =
              fetched.copy(
                episodes = fetched.episodes.map { ep -> ep.copy(played = ep.id in playedIds) },
                retainNextN = existing?.retainNextN ?: 3,
                autoRefresh = existing?.autoRefresh ?: true,
                lastRefreshedMs = System.currentTimeMillis(),
              )
            saveFeeds(feeds.filterNot { it.url == merged.url } + merged)
            feedUrlInput = ""
            AppToast.makeText(context, "Loaded ${merged.title} (${merged.episodes.size} episodes)", AppToast.LENGTH_SHORT).show()
          }.onFailure { err ->
            AppToast.makeText(context, "Feed error: ${err.message}", AppToast.LENGTH_LONG).show()
          }
        isLoading = false
      }
    }

    val opmlLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          isLoading = true
          val urls =
            withContext(Dispatchers.IO) {
              runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                  val buffer = CharArray(8192)
                  buildString {
                    while (true) {
                      val size = reader.read(buffer)
                      if (size < 0) break
                      require(length + size <= 1024 * 1024)
                      append(buffer, 0, size)
                    }
                  }
                }
              }.getOrNull()?.let(FeedParsers::parseOpmlUrls).orEmpty()
            }
          if (urls.isEmpty()) {
            AppToast.makeText(context, "No RSS URLs found in OPML file", AppToast.LENGTH_SHORT).show()
          } else {
            var added = 0
            urls.take(15).forEach { u ->
              fetchFeed(u).onSuccess { f ->
                val played = feeds.firstOrNull { it.url == f.url }?.episodes.orEmpty().filter { it.played }.map { it.id }.toSet()
                val refreshed = f.copy(episodes = f.episodes.map { it.copy(played = it.id in played) })
                saveFeeds(feeds.filterNot { it.url == f.url } + refreshed)
                added++
              }
            }
            AppToast.makeText(context, "Imported $added of ${urls.size} feeds", AppToast.LENGTH_SHORT).show()
          }
          isLoading = false
        }
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_podcasts),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Mic,
              title = "Podcasts & Lectures",
              summary = "Subscribe to RSS feeds, keep episodes offline and pick up right where you left off.",
              category = "Media · Audio",
              accentKey = "podcast music",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf("${feeds.size} feeds", "${feeds.sumOf { it.episodes.size }} episodes", "${feeds.sumOf { f -> f.episodes.count { it.localPath.isNotBlank() } }} offline"),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ADD RSS OR OPML FEED", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                AppTextField(
                  value = feedUrlInput,
                  onValueChange = { feedUrlInput = it },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                  placeholder = { Text("https://example.com/feed.xml", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Button(
                    onClick = { addFeedUrl(feedUrlInput) },
                    enabled = !isLoading && feedUrlInput.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    if (isLoading) {
                      CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                      Spacer(Modifier.width(6.dp))
                    }
                    Text("Subscribe", maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(
                    onClick = { opmlLauncher.launch(arrayOf("text/xml", "application/xml", "text/x-opml", "*/*")) },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text("Import OPML") }
                }
              }
            }
          }

          if (feeds.isNotEmpty()) {
            item(key = "schedule_card") {
              val plan =
                remember(feeds, budgetMb) {
                  PodcastRetentionPlanner.planRetainedEpisodes(feeds, budgetMb.toLong() * 1024L * 1024L)
                }
              val queuedCount = plan.sumOf { it.episodesToQueue.size }
              val skippedCount = plan.sumOf { it.skippedDueToBudget }
              val estBytes = plan.sumOf { it.estimatedTotalBytes }
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = OndaliraSurface.cardColor(),
                border = OndaliraSurface.cardBorder(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 6.dp),
              ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text("AUTO-REFRESH & RETENTION BUDGET", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.primary)
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    PodcastRefreshSchedule.entries.forEach { option ->
                      FilterChip(
                        colors = OndaliraControls.filterColors(),
                        shape = CircleShape,
                        selected = refreshSchedule == option,
                        onClick = {
                          refreshSchedule = option
                          PodcastRefreshScheduler.apply(context, option, wifiOnlyRefresh)
                        },
                        label = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                      )
                    }
                    Spacer(Modifier.width(8.dp))
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text("Wi-Fi / unmetered only", style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
                    IconSwitch(
                      checked = wifiOnlyRefresh,
                      onCheckedChange = {
                        wifiOnlyRefresh = it
                        PodcastRefreshScheduler.apply(context, refreshSchedule, it)
                      },
                    )
                  }
                  Text(
                    "Plan: $queuedCount episodes (~${formatBytes(estBytes)}) within ${budgetMb} MB budget" +
                      if (skippedCount > 0) " · $skippedCount skipped (budget full)" else "",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = cs.onSurfaceVariant,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                      onClick = {
                        val urls = plan.flatMap { rec -> rec.episodesToQueue }.distinctBy { it.audioUrl }
                        if (urls.isEmpty()) return@Button
                        scope.launch {
                          val pid = UserProfileStore.getActiveId(context)
                          val (queued, skipped) = withContext(Dispatchers.IO) {
                            val existing = downloadDb.downloadItemDao().getAll(pid).mapNotNull { it.sourceUrl ?: it.url }.toSet()
                            var q = 0
                            var s = 0
                            urls.forEach { ep ->
                              if (ep.audioUrl in existing || ep.localPath.isNotBlank()) {
                                s++
                              } else if (downloadCoordinator.enqueue(ep.audioUrl, ep.title, io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator.Format.AUDIO) != io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator.Route.UNSUPPORTED) {
                                q++
                              } else {
                                s++
                              }
                            }
                            q to s
                          }
                          AppToast.makeText(context, "Queued $queued episodes ($skipped already saved/unsupported)", AppToast.LENGTH_SHORT).show()
                        }
                      },
                      enabled = queuedCount > 0,
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Text("Queue Planned ($queuedCount)", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                      onClick = {
                        val urls = plan.flatMap { rec -> rec.episodesToQueue.map { it.audioUrl } }.distinct()
                        if (urls.isNotEmpty()) episodeLinks = urls.joinToString("\n")
                      },
                      enabled = queuedCount > 0,
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Text("Review Batch", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                      onClick = {
                        scope.launch {
                          val relinked = withContext(Dispatchers.IO) {
                            val dirs = listOf(downloadLocations.linksDir(), context.filesDir)
                            val files = dirs.flatMap { it.listFiles()?.toList().orEmpty() }.filter { it.isFile }
                            var count = 0
                            val updatedFeeds = feeds.map { f ->
                              f.copy(
                                episodes = f.episodes.map { ep ->
                                  if (ep.localPath.isNotBlank() && java.io.File(ep.localPath).isFile) ep
                                  else {
                                    val cleanTitle = io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLocations.sanitizeName(ep.title).lowercase()
                                    val hit = files.firstOrNull { file ->
                                      val base = file.nameWithoutExtension.lowercase()
                                      base == cleanTitle || (cleanTitle.length >= 6 && base.contains(cleanTitle))
                                    }
                                    if (hit != null) { count++; ep.copy(localPath = hit.absolutePath) } else ep
                                  }
                                },
                              )
                            }
                            if (count > 0) updatedFeeds to count else null
                          }
                          if (relinked != null) {
                            saveFeeds(relinked.first)
                            AppToast.makeText(context, "Relinked ${relinked.second} offline episode(s)", AppToast.LENGTH_SHORT).show()
                          } else {
                            AppToast.makeText(context, "No matching offline episode files found", AppToast.LENGTH_SHORT).show()
                          }
                        }
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      modifier = Modifier.weight(1f),
                    ) { Text("Relink Offline") }
                    Button(
                      onClick = { feeds.forEach { f -> addFeedUrl(f.url) } },
                      enabled = !isLoading,
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Text("Refresh All", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }

          if (feeds.isEmpty()) {
            item {
              PreferenceCard {
                Text(
                  "No podcast or lecture feeds yet. Add an RSS URL or import an OPML file — cached episodes stay browsable offline in airplane mode.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = cs.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
              }
            }
          } else {
            feeds.forEach { feed ->
              item(key = "hdr_${feed.url}") {
                PreferenceSectionHeader(title = feed.title)
              }
              item(key = "act_${feed.url}") {
                PreferenceCard {
                  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        "${feed.episodes.size} episodes · ${feed.episodes.count { it.played }} played · Keep ${feed.retainNextN}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Row {
                        IconButton(onClick = { addFeedUrl(feed.url) }) { Icon(Icons.RoundedFilled.Refresh, "Refresh feed") }
                        IconButton(onClick = { saveFeeds(feeds.filterNot { it.url == feed.url }) }) { Icon(Icons.RoundedFilled.Delete, "Remove feed") }
                      }
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      listOf(1, 3, 5, 10).forEach { n ->
                        FilterChip(
                          selected = feed.retainNextN == n,
                          onClick = {
                            saveFeeds(feeds.map { if (it.url == feed.url) it.copy(retainNextN = n) else it })
                          },
                          label = { Text("Retain $n", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                      }
                      Spacer(Modifier.width(8.dp))
                    }
                  }
                }
              }
              item(key = "queue_${feed.url}") {
                val pending = feed.episodes.filterNot { it.played }.map { it.audioUrl }.distinct()
                if (pending.isNotEmpty()) {
                  Row(Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin)) {
                    for (count in listOf(1, 3, 5).filter { it <= pending.size }) {
                      androidx.compose.material3.TextButton(onClick = {
                        episodeLinks = pending.take(count).joinToString("\n")
                      }) { Text("Save next $count") }
                    }
                  }
                }
              }
              items(feed.episodes.distinctBy { it.id }, key = { "${feed.url}_${it.id}" }) { ep ->
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = OndaliraSurface.cardColor(),
                  border = OndaliraSurface.cardBorder(),
                  modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 4.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        ep.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (ep.played) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (ep.played) cs.onSurfaceVariant else cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val meta = listOf(
                        ep.pubDate,
                        ep.duration,
                        if (ep.localPath.isNotBlank() && java.io.File(ep.localPath).isFile) "Offline" else "",
                        if (ep.bookmarksMs.isNotEmpty()) "${ep.bookmarksMs.size} marks" else "",
                        if (ep.played) "Played" else "",
                      ).filter { it.isNotBlank() }.joinToString(" · ")
                      if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                      }
                    }
                    IconButton(onClick = { episodeLinks = ep.audioUrl }) {
                      Icon(Icons.RoundedFilled.Download, "Download episode")
                    }
                    IconButton(onClick = {
                      val toggled =
                        feeds.map { f ->
                          if (f.url != feed.url) f
                          else f.copy(episodes = f.episodes.map { if (it.id == ep.id) it.copy(played = !it.played) else it })
                        }
                      saveFeeds(toggled)
                    }) {
                      Icon(
                        if (ep.played) Icons.RoundedFilled.CheckCircle else Icons.RoundedFilled.Check,
                        if (ep.played) "Mark unplayed" else "Mark played",
                        tint = if (ep.played) cs.primary else cs.onSurfaceVariant,
                      )
                    }
                    IconButton(onClick = {
                      val marked =
                        feeds.map { f ->
                          if (f.url != feed.url) f
                          else f.copy(episodes = f.episodes.map { if (it.id == ep.id) it.copy(bookmarksMs = (it.bookmarksMs + System.currentTimeMillis()).takeLast(10)) else it })
                        }
                      saveFeeds(marked)
                      AppToast.makeText(context, "Saved episode bookmark", AppToast.LENGTH_SHORT).show()
                    }) {
                      Icon(Icons.RoundedFilled.Bookmark, "Bookmark episode", tint = if (ep.bookmarksMs.isNotEmpty()) cs.primary else cs.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                      runCatching {
                        val offline = ep.localPath.takeIf { it.isNotBlank() && java.io.File(it).isFile }
                        val targetUri = if (offline != null) Uri.fromFile(java.io.File(offline)) else Uri.parse(ep.audioUrl)
                        val intent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                          setPackage(context.packageName)
                        }
                        context.startActivity(intent)
                      }.onFailure {
                        AppToast.makeText(context, "Unable to play episode stream", AppToast.LENGTH_SHORT).show()
                      }
                    }) {
                      Icon(Icons.RoundedFilled.PlayArrow, "Play episode", tint = cs.primary)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
