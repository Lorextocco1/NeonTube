package com.example.ytaccount

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.diffusedNeonBoxGlow
import com.example.ui.diffusedNeonCircleGlow
import com.example.ui.neonRimBrush
import com.example.ui.neonSurfaceSheen

/**
 * Isolated experimental YouTube/Google account association card rendered inside LibraryScreen.
 * Can be removed cleanly by removing its call site and deleting the com.example.ytaccount package.
 */
@Composable
fun YouTubeAccountCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val syncManager = remember(context) { YouTubeAccountSyncManager.getInstance(context) }
    val state by syncManager.uiState.collectAsStateWithLifecycle()
    var showSignInDialog by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = if (state.isSignedIn) 0.24f else 0.18f,
                shadowAlpha = 0.45f,
                shadowOffsetY = 4.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.08f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.64f, bottomAlpha = 0.30f),
                shape = cardShape
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("youtube_account_card")
    ) {
        if (!state.isSignedIn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .diffusedNeonCircleGlow(
                            glowColor = primary,
                            glowRadius = 10.dp,
                            glowAlpha = 0.30f,
                            shadowAlpha = 0.40f
                        )
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.14f))
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = stringResource(R.string.yt_account_card_title),
                        tint = primary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.yt_account_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.yt_account_experimental_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = secondary,
                            modifier = Modifier
                                .background(secondary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                .border(0.8.dp, secondary.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.yt_account_signed_out_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val loginBtnShape = RoundedCornerShape(22.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = primary,
                            endColor = secondary,
                            cornerRadius = 22.dp,
                            glowRadius = 10.dp,
                            glowAlpha = 0.34f,
                            shadowAlpha = 0.42f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(loginBtnShape)
                        .background(primary, loginBtnShape)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.85f, bottomAlpha = 0.40f),
                            shape = loginBtnShape
                        )
                        .clickable { showSignInDialog = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("youtube_sign_in_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Login,
                        contentDescription = stringResource(R.string.yt_account_sign_in),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.yt_account_sign_in),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = primary,
                                glowRadius = 10.dp,
                                glowAlpha = 0.32f,
                                shadowAlpha = 0.42f
                            )
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                width = 1.4.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.8f, bottomAlpha = 0.4f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.accountAvatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = state.accountAvatarUrl,
                                contentDescription = state.accountName.ifBlank { "Account YouTube" },
                                modifier = Modifier.size(46.dp),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = state.accountName.ifBlank { "Y" }.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = primary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.accountName.ifBlank { stringResource(R.string.yt_account_card_title) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            state.isSyncing -> stringResource(R.string.yt_account_syncing)
                            state.lastSyncedAt > 0L -> stringResource(
                                R.string.yt_account_sync_summary,
                                state.subscriptionsCount,
                                state.watchLaterCount,
                                state.historyCount,
                                state.playlistsCount
                            )
                            state.accountHandle.isNotBlank() -> state.accountHandle
                            else -> stringResource(R.string.yt_account_experimental_badge)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.isSyncing) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.errorMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val toggleShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(toggleShape)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.42f), toggleShape)
                        .border(
                            width = 0.8.dp,
                            color = primary.copy(alpha = if (state.twoWaySyncEnabled) 0.42f else 0.2f),
                            shape = toggleShape
                        )
                        .clickable { syncManager.setTwoWaySyncEnabled(!state.twoWaySyncEnabled) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.yt_account_two_way_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.yt_account_two_way_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = state.twoWaySyncEnabled,
                        onCheckedChange = { syncManager.setTwoWaySyncEnabled(it) },
                        modifier = Modifier.testTag("youtube_two_way_sync_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = primary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val syncShape = RoundedCornerShape(20.dp)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(syncShape)
                            .background(primary.copy(alpha = 0.16f), syncShape)
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.36f),
                                shape = syncShape
                            )
                            .clickable(enabled = !state.isSyncing) { syncManager.syncNow() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("youtube_sync_now_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = stringResource(R.string.yt_account_sync_now),
                                tint = primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = stringResource(
                                if (state.isSyncing) R.string.yt_account_syncing else R.string.yt_account_sync_now
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }

                    val logoutShape = RoundedCornerShape(20.dp)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(logoutShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), logoutShape)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                                shape = logoutShape
                            )
                            .clickable { syncManager.signOut() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("youtube_sign_out_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(R.string.yt_account_sign_out),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = stringResource(R.string.yt_account_sign_out),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }

    if (showSignInDialog) {
        YouTubeSignInDialog(
            onDismiss = { showSignInDialog = false },
            onCookiesCaptured = { cookieHeader, sapisid ->
                showSignInDialog = false
                syncManager.onCookiesCaptured(cookieHeader, sapisid)
            }
        )
    }
}
