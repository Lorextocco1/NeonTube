package com.example.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.VideoMock

@Composable
fun ChannelSearchItem(
    channel: VideoMock,
    isSubscribed: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onToggleSubscribe: () -> Unit = {}
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val cardShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 16.dp,
                glowRadius = 10.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.45f,
                shadowOffsetY = 4.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.055f, accentAlpha = 0.08f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.68f, bottomAlpha = 0.30f),
                shape = cardShape
            )
            .clickable { onClick() }
            .padding(14.dp)
            .testTag("search_channel_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 10.dp,
                        glowAlpha = 0.32f,
                        shadowAlpha = 0.45f
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(colors = listOf(primary, secondary)),
                        shape = CircleShape
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (channel.avatarUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.avatarUrl,
                        contentDescription = "Avatar di ${channel.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = {
                            ChannelAvatarFallback(channelName = channel.title)
                        }
                    )
                } else {
                    ChannelAvatarFallback(channelName = channel.title)
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = secondary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .border(
                            width = 0.8.dp,
                            color = secondary.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_channel_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                }

                Text(
                    text = channel.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (channel.views.isNotBlank()) {
                    Text(
                        text = channel.views,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (channel.channelDescription.isNotBlank()) {
                    Text(
                        text = channel.channelDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (channel.channelUrl.isNotBlank()) {
                val buttonShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = primary,
                            endColor = secondary,
                            cornerRadius = 22.dp,
                            glowRadius = if (isSubscribed) 7.dp else 11.dp,
                            glowAlpha = if (isSubscribed) 0.16f else 0.34f,
                            shadowAlpha = 0.38f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(buttonShape)
                        .background(
                            color = if (isSubscribed) MaterialTheme.colorScheme.surface else primary,
                            shape = buttonShape
                        )
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.38f),
                            shape = buttonShape
                        )
                        .clickable { onToggleSubscribe() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("search_channel_subscribe_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(if (isSubscribed) R.string.subscribed else R.string.subscribe),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSubscribed) primary else MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelAvatarFallback(channelName: String) {
    val initial = channelName.trim().firstOrNull()?.uppercaseChar()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        if (initial != null) {
            Text(
                text = initial.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
