package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock
import com.example.data.SubscribedChannel
import com.example.viewmodel.SubscriptionsViewModel

private val PillButtonShape = RoundedCornerShape(20.dp)
private val FilterChipShape = RoundedCornerShape(16.dp)
private val ChannelRowCardShape = RoundedCornerShape(16.dp)
private val SearchFieldShape = RoundedCornerShape(16.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    onVideoClick: (VideoMock) -> Unit = {},
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    viewModel: SubscriptionsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showAllChannels by remember { mutableStateOf(false) }

    if (uiState.subscribedChannels.isEmpty()) {
        SubscriptionsEmptyState(
            modifier = modifier,
            bottomPadding = bottomPadding
        )
        return
    }

    if (showAllChannels) {
        AllSubscribedChannelsScreen(
            channels = uiState.alphabeticalChannels,
            selectedChannelUrl = uiState.selectedChannelUrl,
            bottomPadding = bottomPadding,
            onBack = { showAllChannels = false },
            onChannelClick = { channel ->
                onChannelClick(channel.channelUrl, channel.channelName, channel.avatarUrl)
            },
            onFilterChannelFeed = { channel ->
                viewModel.selectChannel(channel.channelUrl)
                showAllChannels = false
            },
            modifier = modifier
        )
        return
    }

    val pullRefreshState = rememberPullToRefreshState()
    val hasSelection = uiState.selectedChannelUrl != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("subscriptions_screen")
    ) {
        // Floating Backlit Top-20 Most-Watched YouTuber Icons Row + "Tutti" button
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
                .testTag("subscribed_channels_row"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                items = uiState.topChannels,
                key = { it.channelUrl },
                contentType = { "channel_avatar" }
            ) { channel ->
                val isSelected = uiState.selectedChannelUrl == channel.channelUrl
                FloatingChannelAvatarItem(
                    channel = channel,
                    isSelected = isSelected,
                    dimmed = hasSelection && !isSelected,
                    onClick = { viewModel.selectChannel(channel.channelUrl) }
                )
            }

            item(
                key = "all_channels_button",
                contentType = "all_channels_button"
            ) {
                AllChannelsRowButton(
                    totalCount = uiState.totalChannelCount,
                    onClick = { showAllChannels = true }
                )
            }
        }

        // Glowing Neon Laser Beam Divider
        NeonLaserDivider()

        // Selected channel action bar directly below divider when filtering by a single YouTuber
        val selectedChannel = remember(uiState.subscribedChannels, uiState.selectedChannelUrl) {
            uiState.subscribedChannels.find { it.channelUrl == uiState.selectedChannelUrl }
        }
        AnimatedVisibility(
            visible = selectedChannel != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            selectedChannel?.let { channel ->
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.secondary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                            .heightIn(min = 48.dp)
                            .clip(PillButtonShape)
                            .background(MaterialTheme.colorScheme.surface, PillButtonShape)
                            .border(
                                width = 1.dp,
                                color = secondary.copy(alpha = 0.45f),
                                shape = PillButtonShape
                            )
                            .clickable { viewModel.clearSelection() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("subscriptions_clear_filter_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = channel.channelName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.subscriptions_show_all_feed),
                            tint = secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .diffusedNeonBoxGlow(
                                startColor = primary,
                                endColor = secondary,
                                cornerRadius = 20.dp,
                                glowRadius = 10.dp,
                                glowAlpha = 0.24f,
                                shadowAlpha = 0.44f,
                                shadowOffsetY = 3.dp
                            )
                            .clip(PillButtonShape)
                            .background(MaterialTheme.colorScheme.surface, PillButtonShape)
                            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.08f)
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.34f),
                                shape = PillButtonShape
                            )
                            .clickable {
                                onChannelClick(channel.channelUrl, channel.channelName, channel.avatarUrl)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("go_to_channel_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.go_to_channel),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.go_to_channel),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Latest Videos (1 per row) & Shorts (2 per row)
        PullToRefreshBox(
            isRefreshing = uiState.isLoading,
            onRefresh = { viewModel.refreshFeed() },
            state = pullRefreshState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val displayedItems = uiState.displayedItems

            if (displayedItems.isEmpty() && uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (displayedItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.subscriptions_no_videos),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val shortsQueue = remember(displayedItems) {
                    displayedItems.filter { it.isShort }.map { it.video }
                }
                val gridState = rememberLazyGridState()

                LaunchedEffect(uiState.selectedChannelUrl) {
                    if (gridState.firstVisibleItemIndex > 0) {
                        gridState.scrollToItem(0)
                    }
                }

                val shouldLoadMore by remember {
                    derivedStateOf {
                        val layoutInfo = gridState.layoutInfo
                        val total = layoutInfo.totalItemsCount
                        val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        total > 0 && lastVisible >= total - 4
                    }
                }

                LaunchedEffect(
                    shouldLoadMore,
                    uiState.selectedChannelUrl,
                    uiState.isLoading,
                    uiState.isPaginating,
                    uiState.hasMoreItems
                ) {
                    if (shouldLoadMore && !uiState.isLoading && !uiState.isPaginating && uiState.hasMoreItems) {
                        viewModel.loadMore()
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("subscriptions_feed_grid"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 14.dp,
                        bottom = 16.dp + bottomPadding
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(
                        items = displayedItems,
                        key = { "${it.channelUrl}|${it.video.id}|${it.isShort}" },
                        span = { item -> GridItemSpan(if (item.isShort) 1 else 2) },
                        contentType = { item -> if (item.isShort) "short" else "video" }
                    ) { feedItem ->
                        if (feedItem.isShort) {
                            ShortItem(
                                video = feedItem.video,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val clickedIdx = shortsQueue.indexOfFirst { it.id == feedItem.video.id }.coerceAtLeast(0)
                                    onShortClick(shortsQueue, clickedIdx)
                                },
                                onChannelClick = {
                                    onChannelClick(
                                        feedItem.video.channelUrl,
                                        feedItem.video.author,
                                        feedItem.video.avatarUrl
                                    )
                                }
                            )
                        } else {
                            VideoItem(
                                video = feedItem.video,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onVideoClick(feedItem.video) },
                                onChannelClick = {
                                    onChannelClick(
                                        feedItem.video.channelUrl,
                                        feedItem.video.author,
                                        feedItem.video.avatarUrl
                                    )
                                }
                            )
                        }
                    }

                    if (uiState.isPaginating) {
                        item(
                            key = "subscriptions_loading_more",
                            span = { GridItemSpan(2) },
                            contentType = "loading_more"
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllChannelsRowButton(
    totalCount: Int,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("subscriptions_all_channels_button"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .diffusedNeonCircleGlow(
                    glowColor = secondary,
                    glowRadius = 10.dp,
                    glowAlpha = 0.28f,
                    shadowAlpha = 0.46f
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.06f, accentAlpha = 0.09f)
                .border(
                    width = 1.5.dp,
                    brush = neonRimBrush(secondary, primary, topAlpha = 0.85f, bottomAlpha = 0.36f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.List,
                contentDescription = stringResource(R.string.subscriptions_all_channels_title),
                tint = primary,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.subscriptions_all_channels_cta, totalCount),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AllSubscribedChannelsScreen(
    channels: List<SubscribedChannel>,
    selectedChannelUrl: String?,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onChannelClick: (SubscribedChannel) -> Unit,
    onFilterChannelFeed: (SubscribedChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var searchQuery by remember { mutableStateOf("") }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val groupedChannels = remember(channels, searchQuery) {
        val trimmed = searchQuery.trim()
        val filtered = if (trimmed.isEmpty()) {
            channels
        } else {
            channels.filter { it.channelName.contains(trimmed, ignoreCase = true) }
        }
        filtered.groupBy { channel ->
            val firstChar = channel.channelName.trim().firstOrNull()?.uppercaseChar()
            if (firstChar != null && firstChar.isLetter()) firstChar.toString() else "#"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("subscriptions_all_channels_screen")
    ) {
        // Header with Back button, title, and count badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 8.dp,
                        glowAlpha = 0.24f,
                        shadowAlpha = 0.42f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                        shape = CircleShape
                    )
                    .testTag("subscriptions_all_channels_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Indietro",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.subscriptions_all_channels_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(PillButtonShape)
                    .background(primary.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = primary.copy(alpha = 0.48f),
                        shape = PillButtonShape
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = channels.size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
        }

        // Compact alphabetical search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("subscriptions_all_channels_search"),
            placeholder = {
                Text(
                    text = stringResource(R.string.subscriptions_all_channels_search_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancella ricerca",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }
            },
            singleLine = true,
            shape = SearchFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = primary,
                unfocusedBorderColor = primary.copy(alpha = 0.35f),
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            )
        )

        Spacer(modifier = Modifier.height(6.dp))
        NeonLaserDivider()

        if (groupedChannels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = bottomPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.subscriptions_no_matching_channels),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("subscriptions_all_channels_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 20.dp + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                groupedChannels.forEach { (letter, groupChannels) ->
                    item(
                        key = "header_$letter",
                        contentType = "letter_header"
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                            modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
                        )
                    }

                    items(
                        items = groupChannels,
                        key = { it.channelUrl },
                        contentType = { "channel_row" }
                    ) { channel ->
                        AlphabeticalChannelRow(
                            channel = channel,
                            isSelectedInFeed = selectedChannelUrl == channel.channelUrl,
                            onChannelClick = { onChannelClick(channel) },
                            onFilterFeedClick = { onFilterChannelFeed(channel) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlphabeticalChannelRow(
    channel: SubscribedChannel,
    isSelectedInFeed: Boolean,
    onChannelClick: () -> Unit,
    onFilterFeedClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .diffusedNeonBoxGlow(
                startColor = if (isSelectedInFeed) secondary else primary,
                endColor = if (isSelectedInFeed) primary else secondary,
                cornerRadius = 16.dp,
                glowRadius = 8.dp,
                glowAlpha = if (isSelectedInFeed) 0.28f else 0.14f,
                shadowAlpha = 0.40f,
                shadowOffsetY = 3.dp
            )
            .clip(ChannelRowCardShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.04f, accentAlpha = 0.06f)
            .border(
                width = if (isSelectedInFeed) 1.3.dp else 0.9.dp,
                brush = neonRimBrush(
                    if (isSelectedInFeed) secondary else primary,
                    if (isSelectedInFeed) primary else secondary,
                    topAlpha = 0.65f,
                    bottomAlpha = 0.24f
                ),
                shape = ChannelRowCardShape
            )
            .clickable(onClick = onChannelClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("alphabetical_channel_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.2.dp,
                    brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (channel.avatarUrl.isNotEmpty()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = channel.channelName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = channel.channelName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = channel.channelName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (channel.notificationsEnabled) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = stringResource(R.string.channel_notifications_on),
                        tint = secondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.go_to_channel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
        }

        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(FilterChipShape)
                .background(
                    if (isSelectedInFeed) secondary.copy(alpha = 0.18f)
                    else primary.copy(alpha = 0.12f)
                )
                .border(
                    width = 1.dp,
                    color = if (isSelectedInFeed) secondary.copy(alpha = 0.72f) else primary.copy(alpha = 0.45f),
                    shape = FilterChipShape
                )
                .clickable(onClick = onFilterFeedClick)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("filter_channel_feed_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.subscriptions_filter_feed),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelectedInFeed) secondary else primary
            )
        }
    }
}

@Composable
private fun FloatingChannelAvatarItem(
    channel: SubscribedChannel,
    isSelected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "avatarScale"
    )
    val itemAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.45f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "avatarAlpha"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val borderBrush = remember(isSelected, primary, secondary) {
        if (isSelected) {
            Brush.linearGradient(colors = listOf(primary, secondary))
        } else {
            Brush.linearGradient(
                colors = listOf(primary.copy(alpha = 0.65f), secondary.copy(alpha = 0.45f))
            )
        }
    }

    Column(
        modifier = Modifier
            .width(72.dp)
            .alpha(itemAlpha)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("subscribed_channel_avatar"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .scale(scale)
                .diffusedNeonCircleGlow(
                    glowColor = if (isSelected) secondary else primary,
                    glowRadius = if (isSelected) 12.dp else 7.dp,
                    glowAlpha = if (isSelected) 0.42f else 0.20f,
                    shadowAlpha = 0.46f
                )
                .border(
                    width = if (isSelected) 2.2.dp else 1.4.dp,
                    brush = borderBrush,
                    shape = CircleShape
                )
                .padding(if (isSelected) 3.dp else 2.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            if (channel.avatarUrl.isNotEmpty()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = channel.channelName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = channel.channelName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = channel.channelName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) {
                primary
            } else {
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun NeonLaserDivider() {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Wide outer ambient dispersion bloom
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.5f to primary.copy(alpha = 0.14f),
                        1.0f to Color.Transparent
                    )
                )
        )
        // Secondary mid-bloom horizontal fade
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary.copy(alpha = 0.24f),
                            secondary.copy(alpha = 0.36f),
                            primary.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    )
                )
        )
        // Bright laser core beam
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.8.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary.copy(alpha = 0.88f),
                            Color.White.copy(alpha = 0.92f),
                            secondary.copy(alpha = 0.88f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
private fun SubscriptionsEmptyState(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 32.dp)
            .padding(bottom = bottomPadding)
            .testTag("subscriptions_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val primary = MaterialTheme.colorScheme.primary
            val secondary = MaterialTheme.colorScheme.secondary
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 14.dp,
                        glowAlpha = 0.30f,
                        shadowAlpha = 0.48f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.2.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.32f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Subscriptions,
                    contentDescription = stringResource(R.string.subscriptions_empty_title),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.subscriptions_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.subscriptions_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                textAlign = TextAlign.Center
            )
        }
    }
}
