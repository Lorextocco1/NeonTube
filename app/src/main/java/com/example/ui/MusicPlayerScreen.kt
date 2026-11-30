package com.example.ui

import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import coil.compose.SubcomposeAsyncImage
import com.example.CommentsSection
import com.example.R
import com.example.RelatedItemsSection
import com.example.VideoMock
import com.example.utils.FormatUtils
import com.example.utils.TextUtils
import com.example.viewmodel.PlayerState

@Composable
fun MusicPlayerTopBar(
    isAudioOnlyOffline: Boolean,
    isOfflineMode: Boolean,
    isSubtitlesEnabled: Boolean,
    onMinimize: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                        MaterialTheme.colorScheme.background.copy(alpha = 0.0f)
                    )
                )
            )
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 12.dp)
    ) {
        IconButton(
            onClick = onMinimize,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = primary,
                    glowRadius = 9.dp,
                    glowAlpha = 0.24f,
                    shadowAlpha = 0.44f
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.80f))
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(primary, secondary, topAlpha = 0.65f, bottomAlpha = 0.28f),
                    shape = CircleShape
                )
                .testTag("music_player_minimize_button")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.music_player_minimize),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .diffusedNeonBoxGlow(
                    startColor = primary,
                    endColor = secondary,
                    cornerRadius = 20.dp,
                    glowRadius = 8.dp,
                    glowAlpha = 0.20f,
                    shadowAlpha = 0.40f,
                    shadowOffsetY = 2.dp
                )
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.08f)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.36f),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = when {
                    isAudioOnlyOffline -> stringResource(R.string.music_player_badge_audio)
                    isOfflineMode -> "${stringResource(R.string.music_player_badge_video)} • OFFLINE"
                    else -> stringResource(R.string.music_player_badge_video)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleSubtitles,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("music_subtitles_button")
            ) {
                Icon(
                    imageVector = if (isSubtitlesEnabled) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                    contentDescription = if (isSubtitlesEnabled) "Disattiva sottotitoli" else "Attiva sottotitoli",
                    tint = if (isSubtitlesEnabled) primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isAudioOnlyOffline) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("music_fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = "Schermo intero",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onOpenOptions,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("music_options_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Opzioni",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerExpandedContent(
    uiState: PlayerState,
    scrollState: ScrollState,
    topBarTotalHeight: Dp,
    mediaTopGap: Dp,
    mediaHeight: Dp,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    hasNext: Boolean,
    hasPrevious: Boolean,
    isInWatchLater: Boolean,
    isDownloaded: Boolean,
    canDownload: Boolean,
    canShare: Boolean = true,
    canAddToPlaylist: Boolean = true,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVideoClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onShortClick: (List<VideoMock>, Int) -> Unit,
    onChannelClick: (String, String, String) -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onRequestDownload: () -> Unit,
    onShare: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onSelectPlaylistItem: (Int, VideoMock) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    var isDescriptionExpanded by remember { mutableStateOf(false) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekSliderFraction by remember { mutableFloatStateOf(0f) }

    val sliderFraction = if (isSeeking) {
        seekSliderFraction
    } else if (duration > 0L) {
        (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayedPositionMs = if (isSeeking && duration > 0L) {
        (seekSliderFraction * duration).toLong()
    } else {
        currentPosition
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.24f),
                        secondary.copy(alpha = 0.12f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .drawBehind {
                // Soft ambient stage lighting behind album artwork & upper player region
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.20f),
                            primary.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.22f),
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.28f, size.height * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.16f),
                            secondary.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.34f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.78f, size.height * 0.34f)
                )
            }
            .testTag("music_player_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Reserved slot where GlobalPlayerOverlay's animated PlayerBox / Cover Artwork renders
                Spacer(modifier = Modifier.height(topBarTotalHeight + mediaTopGap + mediaHeight))

                Spacer(modifier = Modifier.height(22.dp))

                // 1. Track Title directly below cover/video
                Text(
                    text = uiState.title.ifBlank { "Caricamento..." },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_player_title")
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 2. YouTuber / Artist name & icon directly under the title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (uiState.uploaderUrl.isNotBlank()) {
                                Modifier.clickable {
                                    onChannelClick(
                                        uiState.uploaderUrl,
                                        uiState.uploaderName,
                                        uiState.uploaderAvatarUrl
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(vertical = 6.dp)
                        .testTag("music_player_artist"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MusicArtistAvatar(
                        avatarUrl = uiState.uploaderAvatarUrl,
                        artistName = uiState.uploaderName,
                        size = 28.dp
                    )
                    Text(
                        text = uiState.uploaderName.ifBlank { "Artista" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. Music Seekbar & Time Labels
                Slider(
                    value = sliderFraction,
                    onValueChange = { fraction ->
                        isSeeking = true
                        seekSliderFraction = fraction
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) {
                            onSeekTo((seekSliderFraction * duration).toLong())
                        }
                        isSeeking = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_seekbar")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = FormatUtils.formatTime(displayedPositionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatTime(duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 4. Transport Controls: Previous, Play/Pause, Next
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = hasPrevious,
                        modifier = Modifier
                            .size(56.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = if (hasPrevious) secondary else Color.Transparent,
                                glowRadius = 10.dp,
                                glowAlpha = if (hasPrevious) 0.25f else 0f,
                                shadowAlpha = 0.4f
                            )
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                width = 1.dp,
                                color = if (hasPrevious) primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                shape = CircleShape
                            )
                            .testTag("music_previous_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = stringResource(R.string.music_player_previous),
                            tint = if (hasPrevious) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(76.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = primary,
                                glowRadius = 18.dp,
                                glowAlpha = 0.45f,
                                shadowAlpha = 0.55f
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(primary, secondary)
                                )
                            )
                            .testTag("music_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.music_player_pause else R.string.music_player_play
                            ),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        enabled = hasNext,
                        modifier = Modifier
                            .size(56.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = if (hasNext) secondary else Color.Transparent,
                                glowRadius = 10.dp,
                                glowAlpha = if (hasNext) 0.25f else 0f,
                                shadowAlpha = 0.4f
                            )
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                width = 1.dp,
                                color = if (hasNext) primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                shape = CircleShape
                            )
                            .testTag("music_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = stringResource(R.string.music_player_next),
                            tint = if (hasNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Neon laser divider separating the Music Hero from the standard lower details section
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    primary.copy(alpha = 0.20f),
                                    secondary.copy(alpha = 0.28f),
                                    primary.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    primary.copy(alpha = 0.75f),
                                    Color.White.copy(alpha = 0.85f),
                                    secondary.copy(alpha = 0.75f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            // 5. Lower Standard Video Details Section (Channel row with Subscribe/Watch Later/Download + Stats + Description + Comments + Related)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp, vertical = 18.dp)
            ) {
                // Full Channel Action Row transferred here
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (uiState.uploaderUrl.isNotEmpty()) {
                                    Modifier.clickable {
                                        onChannelClick(
                                            uiState.uploaderUrl,
                                            uiState.uploaderName,
                                            uiState.uploaderAvatarUrl
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(end = 8.dp)
                            .testTag("player_channel_info"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MusicArtistAvatar(
                            avatarUrl = uiState.uploaderAvatarUrl,
                            artistName = uiState.uploaderName,
                            size = 40.dp,
                            modifier = Modifier
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 9.dp,
                                    glowAlpha = 0.32f,
                                    shadowAlpha = 0.45f
                                )
                                .border(
                                    width = 1.2.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.36f),
                                    shape = CircleShape
                                )
                                .testTag("player_channel_avatar")
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.uploaderName.ifBlank { "Canale" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FormatUtils.formatNumber(uiState.subscriberCount)} iscritti",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (uiState.uploaderUrl.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val buttonShape = RoundedCornerShape(24.dp)
                        val isSubscribed = uiState.isSubscribed
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .diffusedNeonBoxGlow(
                                    startColor = primary,
                                    endColor = secondary,
                                    cornerRadius = 24.dp,
                                    glowRadius = if (isSubscribed) 8.dp else 12.dp,
                                    glowAlpha = if (isSubscribed) 0.18f else 0.36f,
                                    shadowAlpha = 0.44f,
                                    shadowOffsetY = 3.dp
                                )
                                .clip(buttonShape)
                                .background(
                                    color = if (isSubscribed) MaterialTheme.colorScheme.surface else primary,
                                    shape = buttonShape
                                )
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.80f, bottomAlpha = 0.38f),
                                    shape = buttonShape
                                )
                                .clickable { onToggleSubscribe() }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("subscribe_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(if (isSubscribed) R.string.subscribed else R.string.subscribe),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSubscribed) primary else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Action Pills Row: Share, Watch Later, Download
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canShare) {
                        val pillShape = RoundedCornerShape(24.dp)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .diffusedNeonBoxGlow(
                                    startColor = primary,
                                    endColor = secondary,
                                    cornerRadius = 24.dp,
                                    glowRadius = 8.dp,
                                    glowAlpha = 0.18f,
                                    shadowAlpha = 0.38f,
                                    shadowOffsetY = 2.dp
                                )
                                .clip(pillShape)
                                .background(MaterialTheme.colorScheme.surface, pillShape)
                                .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.65f, bottomAlpha = 0.30f),
                                    shape = pillShape
                                )
                                .clickable { onShare() }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("player_share_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.share_action),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.share_action),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val saveShape = RoundedCornerShape(24.dp)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .diffusedNeonBoxGlow(
                                startColor = primary,
                                endColor = secondary,
                                cornerRadius = 24.dp,
                                glowRadius = if (isInWatchLater) 12.dp else 8.dp,
                                glowAlpha = if (isInWatchLater) 0.34f else 0.18f,
                                shadowAlpha = 0.38f,
                                shadowOffsetY = 2.dp
                            )
                            .clip(saveShape)
                            .background(
                                color = if (isInWatchLater) primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                                shape = saveShape
                            )
                            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(
                                    primary,
                                    secondary,
                                    topAlpha = if (isInWatchLater) 0.88f else 0.65f,
                                    bottomAlpha = if (isInWatchLater) 0.48f else 0.30f
                                ),
                                shape = saveShape
                            )
                            .clickable { onToggleWatchLater() }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("player_watch_later_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isInWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = stringResource(
                                if (isInWatchLater) R.string.watch_later_saved else R.string.watch_later_save
                            ),
                            tint = if (isInWatchLater) primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isInWatchLater) R.string.watch_later_saved_short_label else R.string.watch_later_short_label
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isInWatchLater) primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (canDownload) {
                        val dlShape = RoundedCornerShape(24.dp)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .diffusedNeonBoxGlow(
                                    startColor = secondary,
                                    endColor = primary,
                                    cornerRadius = 24.dp,
                                    glowRadius = if (isDownloaded) 12.dp else 8.dp,
                                    glowAlpha = if (isDownloaded) 0.34f else 0.18f,
                                    shadowAlpha = 0.38f,
                                    shadowOffsetY = 2.dp
                                )
                                .clip(dlShape)
                                .background(
                                    color = if (isDownloaded) secondary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                                    shape = dlShape
                                )
                                .neonSurfaceSheen(secondary, primary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(
                                        secondary,
                                        primary,
                                        topAlpha = if (isDownloaded) 0.88f else 0.65f,
                                        bottomAlpha = if (isDownloaded) 0.48f else 0.30f
                                    ),
                                    shape = dlShape
                                )
                                .clickable { onRequestDownload() }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("player_download_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                contentDescription = if (isDownloaded) "Scaricato offline" else "Scarica brano o video",
                                tint = if (isDownloaded) secondary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isDownloaded) R.string.downloaded_short_label else R.string.download_short_label
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDownloaded) secondary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (canAddToPlaylist) {
                        val plShape = RoundedCornerShape(24.dp)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .diffusedNeonBoxGlow(
                                    startColor = primary,
                                    endColor = secondary,
                                    cornerRadius = 24.dp,
                                    glowRadius = 8.dp,
                                    glowAlpha = 0.20f,
                                    shadowAlpha = 0.38f,
                                    shadowOffsetY = 2.dp
                                )
                                .clip(plShape)
                                .background(MaterialTheme.colorScheme.surface, plShape)
                                .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.65f, bottomAlpha = 0.30f),
                                    shape = plShape
                                )
                                .clickable { onAddToPlaylist() }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("player_add_to_playlist_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = stringResource(R.string.add_to_playlist_cd),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_to_playlist_action),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Expandable Stats & Description Card (same content as standard VideoDetailsSection)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = uiState.uploadDate,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${FormatUtils.formatNumber(uiState.likeCount)} mi piace",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.uploadTime.isNotEmpty()) {
                                Text(
                                    text = uiState.uploadTime,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = { isDescriptionExpanded = !isDescriptionExpanded }) {
                        Icon(
                            imageVector = if (isDescriptionExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Espandi descrizione",
                            tint = primary
                        )
                    }
                }

                if (isDescriptionExpanded && uiState.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val descShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .diffusedNeonBoxGlow(
                                startColor = primary,
                                endColor = secondary,
                                cornerRadius = 14.dp,
                                glowRadius = 12.dp,
                                glowAlpha = 0.24f,
                                shadowAlpha = 0.48f,
                                shadowOffsetY = 4.dp
                            )
                            .clip(descShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.62f, bottomAlpha = 0.28f),
                                shape = descShape
                            )
                    ) {
                        val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
                        val linkColor = primary.toArgb()

                        AndroidView(
                            factory = { context ->
                                TextView(context).apply {
                                    movementMethod = LinkMovementMethod.getInstance()
                                    textSize = 14f
                                }
                            },
                            update = { textView ->
                                textView.setTextColor(textColor)
                                textView.setLinkTextColor(linkColor)
                                val formattedText = uiState.description.replace("\n", "<br>")
                                val htmlText = HtmlCompat.fromHtml(
                                    formattedText,
                                    HtmlCompat.FROM_HTML_MODE_COMPACT
                                )
                                textView.text = TextUtils.handleDescriptionTimestamps(htmlText, onSeekTo)
                            },
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (com.example.PlaybackManager.isPlaylistSession && com.example.PlaybackManager.playlist.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    PlaylistQueueDropdown(
                        playlistTitle = com.example.PlaybackManager.playlistTitle,
                        playlist = com.example.PlaybackManager.playlist,
                        currentIndex = com.example.PlaybackManager.currentIndex,
                        onSelectItem = onSelectPlaylistItem
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Comments Section
                if (uiState.isLoadingComments) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = primary)
                    }
                } else if (uiState.commentsDisabled) {
                    Text(
                        text = "I commenti sono disabilitati per questo brano.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else if (uiState.comments.isNotEmpty()) {
                    CommentsSection(comments = uiState.comments)
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Related Items Section
                if (uiState.relatedVideos.isNotEmpty() || uiState.relatedPlaylists.isNotEmpty()) {
                    RelatedItemsSection(
                        videos = uiState.relatedVideos,
                        playlists = uiState.relatedPlaylists,
                        onVideoClick = onVideoClick,
                        onPlaylistClick = onPlaylistClick,
                        onShortClick = onShortClick,
                        onChannelClick = onChannelClick
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun MusicArtistAvatar(
    avatarUrl: String,
    artistName: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    if (avatarUrl.isNotBlank()) {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = artistName,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(size * 0.6f)
                    )
                }
            }
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(size * 0.6f)
            )
        }
    }
}
