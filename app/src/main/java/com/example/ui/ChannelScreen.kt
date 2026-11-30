package com.example.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock
import com.example.newpipe.CommunityPost
import com.example.notifications.NeonNotificationManager
import com.example.utils.FormatUtils
import com.example.viewmodel.ChannelViewModel

private enum class ChannelContentTab {
    ALL, VIDEOS, SHORTS, PLAYLISTS, POSTS
}

private sealed interface ChannelFeedRow {
    val rowKey: String

    data class VideoRow(val video: VideoMock) : ChannelFeedRow {
        override val rowKey: String = "v|${video.id}"
    }

    data class ShortsPairRow(val left: VideoMock, val right: VideoMock?) : ChannelFeedRow {
        override val rowKey: String = "s|${left.id}|${right?.id ?: ""}"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChannelScreen(
    channelUrl: String,
    channelName: String,
    avatarUrl: String,
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
    onVideoClick: (VideoMock) -> Unit = {},
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onPlaylistClick: (String) -> Unit = {},
    viewModel: ChannelViewModel = viewModel()
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isDescriptionExpanded by remember(channelUrl) { mutableStateOf(false) }
    var selectedTab by remember(channelUrl) { mutableStateOf(ChannelContentTab.ALL) }
    var pendingBellToggle by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldToggleBell = pendingBellToggle
        pendingBellToggle = false
        if (granted) {
            if (shouldToggleBell) {
                viewModel.toggleNotifications()
            }
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.notification_permission_denied),
                Toast.LENGTH_LONG
            ).show()
            NeonNotificationManager.openNotificationSettings(context)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { event ->
            Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            if (event.openSettingsIfBlocked) {
                NeonNotificationManager.openNotificationSettings(context)
            }
        }
    }

    LaunchedEffect(channelUrl) {
        viewModel.loadChannel(channelUrl, channelName, avatarUrl)
    }

    val shouldPaginate by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 1 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(
        shouldPaginate,
        selectedTab,
        uiState.isLoading,
        uiState.isPaginatingVideos,
        uiState.isPaginatingShorts,
        uiState.isPaginatingPlaylists,
        uiState.isPaginatingPosts,
        uiState.hasMoreVideos,
        uiState.hasMoreShorts,
        uiState.hasMorePlaylists,
        uiState.hasMorePosts
    ) {
        if (shouldPaginate && !uiState.isLoading) {
            when (selectedTab) {
                ChannelContentTab.ALL -> if (uiState.hasMoreAll && !uiState.isPaginatingAll) viewModel.loadMoreAll()
                ChannelContentTab.VIDEOS -> if (uiState.hasMoreVideos && !uiState.isPaginatingVideos) viewModel.loadMoreVideos()
                ChannelContentTab.SHORTS -> if (uiState.hasMoreShorts && !uiState.isPaginatingShorts) viewModel.loadMoreShorts()
                ChannelContentTab.PLAYLISTS -> if (uiState.hasMorePlaylists && !uiState.isPaginatingPlaylists) viewModel.loadMorePlaylists()
                ChannelContentTab.POSTS -> if (uiState.hasMorePosts && !uiState.isPaginatingPosts) viewModel.loadMorePosts()
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val pullRefreshState = rememberPullToRefreshState()

    val displayedVideos = remember(uiState.allEntries, uiState.videos, uiState.shorts, selectedTab) {
        when (selectedTab) {
            ChannelContentTab.ALL -> uiState.allEntries.map { it.video }
            ChannelContentTab.VIDEOS -> uiState.videos
            ChannelContentTab.SHORTS -> uiState.shorts
            ChannelContentTab.PLAYLISTS, ChannelContentTab.POSTS -> emptyList()
        }
    }

    val feedRows = remember(displayedVideos) {
        val rows = mutableListOf<ChannelFeedRow>()
        var i = 0
        while (i < displayedVideos.size) {
            val item = displayedVideos[i]
            if (item.isShort) {
                val next = displayedVideos.getOrNull(i + 1)?.takeIf { it.isShort }
                rows.add(ChannelFeedRow.ShortsPairRow(left = item, right = next))
                i += if (next != null) 2 else 1
            } else {
                rows.add(ChannelFeedRow.VideoRow(item))
                i += 1
            }
        }
        rows
    }

    val shortsQueue = remember(uiState.shorts, displayedVideos) {
        displayedVideos.filter { it.isShort }.ifEmpty { uiState.shorts }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("channel_screen")
    ) {
        PullToRefreshBox(
            isRefreshing = uiState.isLoading && (uiState.allEntries.isNotEmpty() || uiState.playlists.isNotEmpty() || uiState.posts.isNotEmpty()),
            onRefresh = { viewModel.refresh() },
            state = pullRefreshState,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("channel_content_list"),
                contentPadding = PaddingValues(bottom = 20.dp + bottomPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Full-width Channel Header: Banner, Avatar, Name, Subscribers, Description, Actions, Laser Divider, Tabs
                item(key = "channel_header") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Expanded Channel Banner ("Immagine superiore")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .testTag("channel_banner_box")
                        ) {
                            if (uiState.bannerUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = uiState.bannerUrl,
                                    contentDescription = "Banner di ${uiState.channelName}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    primary.copy(alpha = 0.25f),
                                                    MaterialTheme.colorScheme.surface,
                                                    secondary.copy(alpha = 0.22f)
                                                )
                                            )
                                        )
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                                            )
                                        )
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                primary.copy(alpha = 0.6f),
                                                secondary.copy(alpha = 0.6f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        // Circular Backlit Channel Avatar overlapping bottom of banner
                        val displayAvatar = uiState.avatarUrl.ifEmpty { avatarUrl }
                        val displayName = uiState.channelName.ifBlank { channelName.ifBlank { "Canale" } }

                        Box(
                            modifier = Modifier
                                .offset(y = (-42).dp)
                                .size(88.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 16.dp,
                                    glowAlpha = 0.42f,
                                    shadowAlpha = 0.54f
                                )
                                .border(
                                    width = 2.dp,
                                    brush = Brush.linearGradient(colors = listOf(primary, secondary)),
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .testTag("channel_header_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (displayAvatar.isNotEmpty()) {
                                AsyncImage(
                                    model = displayAvatar,
                                    contentDescription = displayName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = (-28).dp)
                                .padding(horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                if (uiState.isVerified) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = "Canale verificato",
                                        tint = primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (uiState.subscriberCount >= 0L) {
                                    ChannelStatChip(
                                        text = "${FormatUtils.formatNumber(uiState.subscriberCount)} iscritti",
                                        accentColor = primary
                                    )
                                }
                                if (uiState.videos.isNotEmpty()) {
                                    ChannelStatChip(
                                        text = "${uiState.videos.size} video",
                                        accentColor = primary.copy(alpha = 0.85f)
                                    )
                                }
                                if (uiState.shorts.isNotEmpty()) {
                                    ChannelStatChip(
                                        text = "${uiState.shorts.size} Shorts",
                                        accentColor = secondary
                                    )
                                }
                                if (uiState.playlists.isNotEmpty()) {
                                    ChannelStatChip(
                                        text = "${uiState.playlists.size} playlist",
                                        accentColor = primary.copy(alpha = 0.75f)
                                    )
                                }
                            }

                            if (uiState.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                val descShape = RoundedCornerShape(14.dp)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                                        .diffusedNeonBoxGlow(
                                            startColor = primary,
                                            endColor = secondary,
                                            cornerRadius = 14.dp,
                                            glowRadius = if (isDescriptionExpanded) 11.dp else 8.dp,
                                            glowAlpha = if (isDescriptionExpanded) 0.22f else 0.14f,
                                            shadowAlpha = 0.42f,
                                            shadowOffsetY = 3.dp
                                        )
                                        .clip(descShape)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), descShape)
                                        .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
                                        .border(
                                            width = 1.dp,
                                            brush = neonRimBrush(
                                                primary,
                                                secondary,
                                                topAlpha = if (isDescriptionExpanded) 0.68f else 0.44f,
                                                bottomAlpha = 0.24f
                                            ),
                                            shape = descShape
                                        )
                                        .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("channel_description_box")
                                ) {
                                    Text(
                                        text = uiState.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                            .testTag("channel_description_toggle"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (isDescriptionExpanded) {
                                                    R.string.channel_collapse_description
                                                } else {
                                                    R.string.channel_expand_description
                                                }
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primary
                                        )
                                        Icon(
                                            imageVector = if (isDescriptionExpanded) {
                                                Icons.Default.ExpandLess
                                            } else {
                                                Icons.Default.ExpandMore
                                            },
                                            contentDescription = stringResource(
                                                if (isDescriptionExpanded) {
                                                    R.string.channel_collapse_description
                                                } else {
                                                    R.string.channel_expand_description
                                                }
                                            ),
                                            tint = primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val subscribeShape = RoundedCornerShape(24.dp)
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .diffusedNeonBoxGlow(
                                            startColor = primary,
                                            endColor = secondary,
                                            cornerRadius = 24.dp,
                                            glowRadius = if (uiState.isSubscribed) 8.dp else 13.dp,
                                            glowAlpha = if (uiState.isSubscribed) 0.18f else 0.38f,
                                            shadowAlpha = 0.45f,
                                            shadowOffsetY = 3.dp
                                        )
                                        .clip(subscribeShape)
                                        .background(
                                            color = if (uiState.isSubscribed) {
                                                MaterialTheme.colorScheme.surface
                                            } else {
                                                primary
                                            },
                                            shape = subscribeShape
                                        )
                                        .border(
                                            width = 1.dp,
                                            brush = neonRimBrush(primary, secondary, topAlpha = 0.82f, bottomAlpha = 0.40f),
                                            shape = subscribeShape
                                        )
                                        .clickable { viewModel.toggleSubscription() }
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                        .testTag("channel_subscribe_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (uiState.isSubscribed) R.string.subscribed else R.string.subscribe
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.isSubscribed) {
                                            primary
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        }
                                    )
                                }

                                val bellActive = uiState.notificationsEnabled
                                val bellShape = RoundedCornerShape(24.dp)
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .diffusedNeonBoxGlow(
                                            startColor = primary,
                                            endColor = secondary,
                                            cornerRadius = 24.dp,
                                            glowRadius = if (bellActive) 12.dp else 8.dp,
                                            glowAlpha = if (bellActive) 0.34f else 0.16f,
                                            shadowAlpha = 0.40f,
                                            shadowOffsetY = 2.dp
                                        )
                                        .clip(bellShape)
                                        .background(
                                            color = if (bellActive) {
                                                primary.copy(alpha = 0.2f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            shape = bellShape
                                        )
                                        .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                                        .border(
                                            width = if (bellActive) 1.4.dp else 1.dp,
                                            brush = neonRimBrush(
                                                primary,
                                                secondary,
                                                topAlpha = if (bellActive) 0.88f else 0.56f,
                                                bottomAlpha = if (bellActive) 0.46f else 0.24f
                                            ),
                                            shape = bellShape
                                        )
                                        .clickable {
                                            if (!bellActive &&
                                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                !NeonNotificationManager.hasNotificationPermission(context)
                                            ) {
                                                pendingBellToggle = true
                                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                viewModel.toggleNotifications()
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("channel_notification_bell_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            bellActive -> Icons.Filled.NotificationsActive
                                            uiState.isSubscribed -> Icons.Default.NotificationsOff
                                            else -> Icons.Outlined.NotificationsNone
                                        },
                                        contentDescription = stringResource(
                                            if (bellActive) {
                                                R.string.channel_notifications_on
                                            } else {
                                                R.string.channel_notifications_off
                                            }
                                        ),
                                        tint = if (bellActive) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (bellActive) "Attive" else "Avvisi",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (bellActive) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }

                        ChannelLaserDivider(modifier = Modifier.offset(y = (-12).dp))

                        // 5 Channel Category Tabs: Tutti, Video, Shorts, Playlist, Post
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("channel_tabs_row"),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                ChannelTabChip(
                                    label = stringResource(R.string.channel_tab_all),
                                    selected = selectedTab == ChannelContentTab.ALL,
                                    testTag = "channel_tab_all",
                                    onClick = { selectedTab = ChannelContentTab.ALL }
                                )
                            }
                            item {
                                ChannelTabChip(
                                    label = stringResource(R.string.channel_tab_videos),
                                    selected = selectedTab == ChannelContentTab.VIDEOS,
                                    testTag = "channel_tab_videos",
                                    onClick = { selectedTab = ChannelContentTab.VIDEOS }
                                )
                            }
                            item {
                                ChannelTabChip(
                                    label = stringResource(R.string.channel_tab_shorts),
                                    selected = selectedTab == ChannelContentTab.SHORTS,
                                    testTag = "channel_tab_shorts",
                                    onClick = { selectedTab = ChannelContentTab.SHORTS }
                                )
                            }
                            item {
                                ChannelTabChip(
                                    label = stringResource(R.string.channel_tab_playlists),
                                    selected = selectedTab == ChannelContentTab.PLAYLISTS,
                                    testTag = "channel_tab_playlists",
                                    onClick = { selectedTab = ChannelContentTab.PLAYLISTS }
                                )
                            }
                            item {
                                ChannelTabChip(
                                    label = stringResource(R.string.channel_tab_posts),
                                    selected = selectedTab == ChannelContentTab.POSTS,
                                    testTag = "channel_tab_posts",
                                    onClick = { selectedTab = ChannelContentTab.POSTS }
                                )
                            }
                        }
                    }
                }

                // Body content based on selected tab
                if (uiState.isLoading && uiState.allEntries.isEmpty() && uiState.playlists.isEmpty() && uiState.posts.isEmpty()) {
                    item(key = "channel_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = primary)
                        }
                    }
                } else if (uiState.error != null && uiState.allEntries.isEmpty() && uiState.playlists.isEmpty() && uiState.posts.isEmpty()) {
                    item(key = "channel_error") {
                        Text(
                            text = uiState.error!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp)
                        )
                    }
                } else {
                    when (selectedTab) {
                        ChannelContentTab.ALL, ChannelContentTab.VIDEOS, ChannelContentTab.SHORTS -> {
                            if (feedRows.isEmpty()) {
                                item(key = "channel_empty_videos") {
                                    ChannelEmptyStateText(text = stringResource(R.string.channel_no_content))
                                }
                            } else {
                                items(
                                    items = feedRows,
                                    key = { it.rowKey },
                                    contentType = { row ->
                                        when (row) {
                                            is ChannelFeedRow.VideoRow -> "video_row"
                                            is ChannelFeedRow.ShortsPairRow -> "shorts_pair_row"
                                        }
                                    }
                                ) { row ->
                                    when (row) {
                                        is ChannelFeedRow.VideoRow -> {
                                            VideoItem(
                                                video = row.video,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp),
                                                onClick = { onVideoClick(row.video) }
                                            )
                                        }
                                        is ChannelFeedRow.ShortsPairRow -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                ShortItem(
                                                    video = row.left,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        val idx = shortsQueue.indexOfFirst { it.id == row.left.id }.coerceAtLeast(0)
                                                        onShortClick(shortsQueue.ifEmpty { listOf(row.left) }, idx)
                                                    }
                                                )
                                                if (row.right != null) {
                                                    ShortItem(
                                                        video = row.right,
                                                        modifier = Modifier.weight(1f),
                                                        onClick = {
                                                            val idx = shortsQueue.indexOfFirst { it.id == row.right.id }.coerceAtLeast(0)
                                                            onShortClick(shortsQueue.ifEmpty { listOf(row.right) }, idx)
                                                        }
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                                val isFeedPaginating = when (selectedTab) {
                                    ChannelContentTab.ALL -> uiState.isPaginatingAll
                                    ChannelContentTab.VIDEOS -> uiState.isPaginatingVideos
                                    ChannelContentTab.SHORTS -> uiState.isPaginatingShorts
                                    else -> false
                                }
                                if (isFeedPaginating) {
                                    item(key = "channel_feed_loading_more", contentType = "loading_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = primary)
                                        }
                                    }
                                }
                            }
                        }

                        ChannelContentTab.PLAYLISTS -> {
                            if (uiState.playlists.isEmpty()) {
                                item(key = "channel_empty_playlists") {
                                    ChannelEmptyStateText(text = stringResource(R.string.channel_no_playlists))
                                }
                            } else {
                                items(
                                    items = uiState.playlists,
                                    key = { "pl|${it.id}" }
                                ) { playlist ->
                                    VideoItem(
                                        video = playlist,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        onClick = { onPlaylistClick(playlist.id) }
                                    )
                                }
                                if (uiState.isPaginatingPlaylists) {
                                    item(key = "channel_playlists_loading_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = primary)
                                        }
                                    }
                                }
                            }
                        }

                        ChannelContentTab.POSTS -> {
                            if (uiState.posts.isEmpty()) {
                                item(key = "channel_empty_posts") {
                                    ChannelEmptyStateText(text = stringResource(R.string.channel_no_posts))
                                }
                            } else {
                                items(
                                    items = uiState.posts,
                                    key = { "post|${it.id}" }
                                ) { post ->
                                    CommunityPostCard(
                                        post = post,
                                        onAttachedVideoClick = { attached ->
                                            if (attached.isShort) {
                                                onShortClick(listOf(attached), 0)
                                            } else {
                                                onVideoClick(attached)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                    )
                                }
                                if (uiState.isPaginatingPosts) {
                                    item(key = "channel_posts_loading_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top-left floating back button
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 14.dp, start = 14.dp)
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = primary,
                    glowRadius = 11.dp,
                    glowAlpha = 0.30f,
                    shadowAlpha = 0.48f
                )
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.62f), CircleShape)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.34f),
                    shape = CircleShape
                )
                .zIndex(2f)
                .testTag("channel_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Indietro",
                tint = primary
            )
        }
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    onAttachedVideoClick: (VideoMock) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val cardShape = RoundedCornerShape(18.dp)
    var selectedPollIndex by remember(post.id) { mutableStateOf<Int?>(null) }

    Box(
        modifier = modifier
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 18.dp,
                glowRadius = 10.dp,
                glowAlpha = 0.22f,
                shadowAlpha = 0.48f,
                shadowOffsetY = 4.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.62f, bottomAlpha = 0.28f),
                shape = cardShape
            )
            .padding(16.dp)
            .testTag("channel_post_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (post.isSharedPost) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.channel_post_shared),
                        tint = secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (post.sharedAuthorName.isNotBlank()) {
                            "${stringResource(R.string.channel_post_shared)} • ${post.sharedAuthorName}"
                        } else {
                            stringResource(R.string.channel_post_shared)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = secondary
                    )
                }
            }

            // Author header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .border(1.dp, primary.copy(alpha = 0.6f), CircleShape)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (post.authorAvatarUrl.isNotEmpty()) {
                        AsyncImage(
                            model = post.authorAvatarUrl,
                            contentDescription = post.authorName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = post.authorName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = post.authorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (post.publishedTime.isNotBlank()) {
                        Text(
                            text = post.publishedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            // Post text body
            if (post.contentText.isNotBlank()) {
                Text(
                    text = post.contentText,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Post images (single full-width or swipeable carousel)
            if (post.imageUrls.size == 1) {
                val imgShape = RoundedCornerShape(14.dp)
                AsyncImage(
                    model = post.imageUrls.first(),
                    contentDescription = "Immagine del post di ${post.authorName}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 360.dp)
                        .clip(imgShape)
                        .border(1.dp, primary.copy(alpha = 0.25f), imgShape),
                    contentScale = ContentScale.Crop
                )
            } else if (post.imageUrls.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(post.imageUrls) { idx, imgUrl ->
                        val imgShape = RoundedCornerShape(14.dp)
                        AsyncImage(
                            model = imgUrl,
                            contentDescription = "Immagine ${idx + 1} del post di ${post.authorName}",
                            modifier = Modifier
                                .width(240.dp)
                                .height(210.dp)
                                .clip(imgShape)
                                .border(1.dp, primary.copy(alpha = 0.35f), imgShape),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            // Poll options
            if (post.pollOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    post.pollOptions.forEachIndexed { idx, option ->
                        val isChosen = selectedPollIndex == idx
                        val optShape = RoundedCornerShape(12.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(optShape)
                                .background(
                                    if (isChosen) primary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
                                )
                                .border(
                                    width = if (isChosen) 1.5.dp else 1.dp,
                                    color = if (isChosen) primary else primary.copy(alpha = 0.28f),
                                    shape = optShape
                                )
                                .clickable { selectedPollIndex = idx }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Poll,
                                    contentDescription = null,
                                    tint = if (isChosen) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = option.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isChosen) primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (option.votePercentage.isNotBlank()) {
                                Text(
                                    text = option.votePercentage,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                            }
                        }
                    }
                    if (post.pollTotalVotes.isNotBlank()) {
                        Text(
                            text = post.pollTotalVotes,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            // Attached video preview inside the post
            post.attachedVideo?.let { attached ->
                val attachShape = RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(attachShape)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f), attachShape)
                        .border(1.dp, primary.copy(alpha = 0.35f), attachShape)
                        .clickable { onAttachedVideoClick(attached) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    ) {
                        if (attached.thumbnailUrl.isNotEmpty()) {
                            AsyncImage(
                                model = attached.thumbnailUrl,
                                contentDescription = attached.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(44.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 10.dp,
                                    glowAlpha = 0.36f,
                                    shadowAlpha = 0.50f
                                )
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.66f), CircleShape)
                                .border(1.dp, primary.copy(alpha = 0.80f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Riproduci",
                                tint = primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        if (attached.duration.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = attached.duration,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = attached.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (attached.views.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = attached.views,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }

            // Footer: Likes & Comments
            if (post.likeCount.isNotBlank() || post.commentCount.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (post.likeCount.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = "Mi piace",
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = post.likeCount,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                        }
                    }
                    if (post.commentCount.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Comment,
                                contentDescription = "Commenti",
                                tint = secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = post.commentCount,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelEmptyStateText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
    )
}

@Composable
private fun ChannelStatChip(
    text: String,
    accentColor: Color
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, accentColor.copy(alpha = 0.45f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = accentColor
        )
    }
}

@Composable
private fun ChannelTabChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(
                if (selected) {
                    Modifier.diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 18.dp,
                        glowRadius = 9.dp,
                        glowAlpha = 0.24f,
                        shadowAlpha = 0.38f,
                        shadowOffsetY = 2.dp
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(
                color = if (selected) primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                shape = shape
            )
            .border(
                width = if (selected) 1.4.dp else 1.dp,
                brush = neonRimBrush(
                    primary,
                    secondary,
                    topAlpha = if (selected) 0.86f else 0.38f,
                    bottomAlpha = if (selected) 0.44f else 0.18f
                ),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChannelLaserDivider(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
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
