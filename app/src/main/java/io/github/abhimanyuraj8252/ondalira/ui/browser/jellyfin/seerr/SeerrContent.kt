/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.jellyfin.seerr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.jellyfin.JellyfinServer
import io.github.abhimanyuraj8252.ondalira.presentation.components.pullrefresh.PullRefreshBox
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.states.EmptyState
import io.github.abhimanyuraj8252.ondalira.ui.browser.states.LoadingState
import io.github.abhimanyuraj8252.ondalira.ui.components.InlineSearchBar
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusGroup
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.tv.TvScreenFocusHost
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvContentFocus
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalNavigationPageActive
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast
import io.github.abhimanyuraj8252.ondalira.ui.utils.NavigationBackHandler as BackHandler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeerrContent(
  viewModel: SeerrViewModel,
  activeJellyfinServer: JellyfinServer?,
  onBackClick: () -> Unit,
  onOpenJellyfinItem: (jellyfinId: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsState()
  val context = LocalContext.current

  var isSearching by rememberSaveable { mutableStateOf(false) }
  val searchFocusRequester = remember { FocusRequester() }

  LaunchedEffect(uiState.actionMessage) {
    uiState.actionMessage?.let { msg ->
      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      viewModel.clearActionMessage()
    }
  }

  BackHandler(enabled = isSearching || uiState.isDetailSheetOpen || uiState.isConnectionDialogOpen) {
    when {
      uiState.isDetailSheetOpen -> viewModel.closeDetail()
      uiState.isConnectionDialogOpen -> viewModel.closeConnectionDialog()
      isSearching -> {
        isSearching = false
        viewModel.clearSearch()
      }
    }
  }

  val headerContainerColor =
    if (io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAppWallpaperActive.current) {
      Color.Transparent
    } else if (MaterialTheme.colorScheme.background == Color.Black) {
      Color.Black
    } else {
      MaterialTheme.colorScheme.surfaceContainer
    }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          io.github.abhimanyuraj8252.ondalira.ui.theme
            .wallpaperAwareBackgroundColor(),
        ),
  ) {
    // Top Bar Container
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(headerContainerColor),
    ) {
      if (isSearching) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          InlineSearchBar(
            query = uiState.searchQuery,
            onQueryChange = viewModel::onSearchQueryChanged,
            onSearch = viewModel::performSearch,
            modifier = Modifier.fillMaxWidth(),
            inputFieldModifier = Modifier.focusRequester(searchFocusRequester),
            placeholder = { Text(stringResource(R.string.seerr_search_placeholder)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.RoundedFilled.Search,
                contentDescription = null,
              )
            },
            trailingIcon = {
              IconButton(
                modifier = Modifier.tvFocusHighlight(CircleShape, clipToShape = false),
                onClick = {
                  if (uiState.searchQuery.isNotEmpty()) {
                    viewModel.clearSearch()
                  } else {
                    isSearching = false
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Close,
                  contentDescription = stringResource(R.string.generic_cancel),
                )
              }
            },
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
          )
        }
        LaunchedEffect(Unit) {
          searchFocusRequester.requestFocus()
        }
      } else {
        BrowserTopBar(
          title = stringResource(R.string.seerr_discover),
          isInSelectionMode = false,
          selectedCount = 0,
          totalCount = 0,
          onCancelSelection = { },
          onBackClick = onBackClick,
          onSearchClick = { isSearching = true },
          additionalActions = {
            IconButton(
              onClick = { viewModel.openConnectionDialog() },
              modifier = Modifier.padding(horizontal = 2.dp).tvFocusHighlight(CircleShape, clipToShape = false),
            ) {
              if (uiState.isConnected) {
                val rawAvatar = uiState.currentUser?.avatar
                val avatarUrl =
                  when {
                    rawAvatar.isNullOrBlank() -> null
                    rawAvatar.startsWith("http") -> rawAvatar
                    !uiState.serverUrl.isNullOrBlank() -> "${uiState.serverUrl.trimEnd(
                      '/',
                    )}/${rawAvatar.trimStart('/')}"
                    else -> null
                  }

                if (avatarUrl != null) {
                  io.github.abhimanyuraj8252.ondalira.presentation.components.RemoteImage(
                    maxDimensionPx = 256,
                    url = avatarUrl,
                    contentDescription = stringResource(R.string.seerr_connect_server),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier =
                      Modifier
                        .size(26.dp)
                        .clip(CircleShape),
                  )
                } else {
                  Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(26.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text =
                          (uiState.currentUser?.displayName ?: uiState.currentUser?.username ?: "U")
                            .take(
                              1,
                            ).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                      )
                    }
                  }
                }
              } else {
                Icon(
                  imageVector = Icons.RoundedFilled.Person,
                  contentDescription = stringResource(R.string.seerr_connect_server),
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(24.dp),
                )
              }
            }
          },
        )
      }
    }

    // Main Content
    val isRefreshing = remember { mutableStateOf(false) }

    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .weight(1f),
    ) {
      TvScreenFocusHost(
        scope = listOf("seerr", uiState.serverUrl, isSearching),
        safeArea = false,
        active =
          LocalNavigationPageActive.current &&
            !isSearching &&
            !uiState.isDetailSheetOpen &&
            !uiState.isConnectionDialogOpen,
        focusRequestKey = uiState.isConnected to uiState.isLoadingContent,
      ) {
        if (!uiState.isConnected) {
          EmptyState(
            icon = Icons.RoundedFilled.Explore,
            title = stringResource(R.string.seerr_not_connected),
            message = stringResource(R.string.seerr_connect_cta),
            action = {
              Button(
                onClick = { viewModel.openConnectionDialog() },
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .tvFocusHighlight(RoundedCornerShape(12.dp), clipToShape = false),
              ) {
                Icon(Icons.RoundedFilled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.seerr_connect_server), fontWeight = FontWeight.SemiBold)
              }
            },
          )
        } else if (isSearching) {
          // Search Results View
          if (uiState.isSearching) {
            LoadingState(
              icon = Icons.RoundedFilled.Search,
              title = stringResource(R.string.seerr_discover),
            )
          } else if (uiState.searchResults.isEmpty() && uiState.searchQuery.isNotBlank()) {
            EmptyState(
              icon = Icons.RoundedFilled.Search,
              title = stringResource(R.string.ui_no_results_found),
              message = stringResource(R.string.jellyfin_no_results_message, uiState.searchQuery),
            )
          } else {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(130.dp),
              contentPadding = PaddingValues(16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(16.dp),
              modifier = Modifier.fillMaxSize().tvContentFocus(),
            ) {
              items(uiState.searchResults, key = { "${it.mediaType}_${it.id}" }) { item ->
                SeerrMediaCard(
                  item = item,
                  onClick = { viewModel.openDetail(item) },
                  cardWidth = 140.dp,
                )
              }
            }
          }
        } else {
          // Dashboard with PullRefresh
          PullRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.loadDashboard() },
            modifier = Modifier.fillMaxSize(),
          ) {
            LazyColumn(
              contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(18.dp),
              modifier = Modifier.fillMaxSize().tvContentFocus(),
            ) {
              // 1. Recently Added Section on Top
              if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_recently_added),
                    items = uiState.recentlyAdded,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }

              // 2. Combined Requests (Active & Available) Carousel
              val combinedRequests = uiState.activeRequests + uiState.availableRequests
              if (combinedRequests.isNotEmpty()) {
                item {
                  Column(modifier = Modifier.fillMaxWidth()) {
                    SeerrSectionHeader(title = stringResource(R.string.seerr_requests))
                    LazyRow(
                      contentPadding = PaddingValues(horizontal = 16.dp),
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                      modifier = Modifier.fillMaxWidth().tvFocusGroup(),
                    ) {
                      items(combinedRequests, key = { it.id }) { req ->
                        SeerrRequestCard(
                          request = req,
                          baseUrl = uiState.serverUrl,
                          isAdmin = uiState.currentUser?.isAdmin() == true,
                          onClick = { viewModel.openDetailFromRequest(req) },
                          onApprove = { viewModel.approveRequest(req.id) },
                          onDecline = { viewModel.declineRequest(req.id) },
                          onDelete = { viewModel.deleteRequest(req.id, req.media.tmdbId, req.media.mediaType) },
                        )
                      }
                    }
                  }
                }
              }

              // 3. Trending
              if (uiState.trendingItems.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_trending),
                    items = uiState.trendingItems,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }

              // Popular Movies
              if (uiState.popularMovies.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_popular_movies),
                    items = uiState.popularMovies,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }

              // Popular TV Shows
              if (uiState.popularTv.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_popular_tv),
                    items = uiState.popularTv,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }

              // Upcoming Movies
              if (uiState.upcomingMovies.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_upcoming_movies),
                    items = uiState.upcomingMovies,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }

              // Upcoming TV Shows
              if (uiState.upcomingTv.isNotEmpty()) {
                item {
                  SeerrSliderRow(
                    title = stringResource(R.string.seerr_upcoming_tv),
                    items = uiState.upcomingTv,
                    onItemClick = viewModel::openDetail,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Detail Bottom Sheet
    if (uiState.isDetailSheetOpen) {
      SeerrDetailSheet(
        searchItem = uiState.selectedSearchItem,
        details = uiState.selectedMediaDetails,
        isLoading = uiState.isDetailLoading,
        isRequesting = uiState.isRequesting,
        isAdmin = uiState.currentUser?.isAdmin() == true,
        radarrServers = uiState.radarrServers,
        sonarrServers = uiState.sonarrServers,
        isLoadingServers = uiState.isLoadingServers,
        onDismiss = viewModel::closeDetail,
        onRequest = viewModel::requestMedia,
        onApprove = viewModel::approveRequest,
        onDecline = viewModel::declineRequest,
        onDeleteRequest = { reqId ->
          val tmdbId = uiState.selectedSearchItem?.id ?: uiState.selectedMediaDetails?.id
          val type =
            uiState.selectedSearchItem?.mediaType
              ?: if (uiState.selectedMediaDetails?.seasons != null) "tv" else "movie"
          viewModel.deleteRequest(reqId, tmdbId, type)
        },
        onDeleteMedia = { mediaId ->
          val tmdbId = uiState.selectedSearchItem?.id ?: uiState.selectedMediaDetails?.id
          val type =
            uiState.selectedSearchItem?.mediaType
              ?: if (uiState.selectedMediaDetails?.seasons != null) "tv" else "movie"
          viewModel.deleteMedia(mediaId, tmdbId, type)
        },
        onOpenJellyfinItem = { id ->
          viewModel.closeDetail()
          onOpenJellyfinItem(id)
        },
      )
    }

    // Connection / Login Bottom Sheet
    SeerrConnectionDialog(
      isOpen = uiState.isConnectionDialogOpen,
      isConnected = uiState.isConnected,
      currentUser = uiState.currentUser,
      currentServerUrl = uiState.serverUrl,
      currentApiKey = uiState.apiKey,
      activeJellyfinServer = activeJellyfinServer,
      isConnecting = uiState.isConnecting,
      errorMessage = uiState.connectionError,
      onDismiss = viewModel::closeConnectionDialog,
      onConnectWithCredentials = viewModel::connectWithCredentials,
      onConnectWithApiKey = viewModel::connectWithApiKey,
      onDisconnect = viewModel::disconnect,
    )
  }
}
