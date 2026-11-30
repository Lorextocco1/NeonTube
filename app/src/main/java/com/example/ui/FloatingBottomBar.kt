package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

val FloatingBottomBarReservedHeight = 88.dp

object AppRoutes {
    const val HOME = "home"
    const val SUBSCRIPTIONS = "subscriptions"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val PLAYLIST = "playlist/{playlistUrl}"
    const val CHANNEL = "channel?url={url}&name={name}&avatar={avatar}"

    fun channelRoute(url: String, name: String, avatar: String): String {
        val encUrl = android.net.Uri.encode(url)
        val encName = android.net.Uri.encode(name)
        val encAvatar = android.net.Uri.encode(avatar)
        return "channel?url=$encUrl&name=$encName&avatar=$encAvatar"
    }
}

@Composable
fun FloatingBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val barShape = RoundedCornerShape(24.dp)
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 24.dp,
                glowRadius = 18.dp,
                glowAlpha = 0.28f,
                shadowAlpha = 0.62f,
                shadowOffsetY = 6.dp
            )
            .clip(barShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary = primary, secondary = secondary, sheenAlpha = 0.06f, accentAlpha = 0.08f)
            .border(
                width = 1.1.dp,
                brush = neonRimBrush(primary = primary, secondary = secondary, topAlpha = 0.72f, bottomAlpha = 0.42f),
                shape = barShape
            )
            .testTag("floating_bottom_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FloatingNavItem(
                label = stringResource(R.string.nav_home),
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                selected = currentRoute == AppRoutes.HOME,
                testTag = "bottom_nav_home",
                onClick = { onNavigate(AppRoutes.HOME) },
                modifier = Modifier.weight(1f)
            )

            FloatingNavItem(
                label = stringResource(R.string.nav_subscriptions),
                selectedIcon = Icons.Filled.Subscriptions,
                unselectedIcon = Icons.Outlined.Subscriptions,
                selected = currentRoute == AppRoutes.SUBSCRIPTIONS,
                testTag = "bottom_nav_subscriptions",
                onClick = { onNavigate(AppRoutes.SUBSCRIPTIONS) },
                modifier = Modifier.weight(1f)
            )

            FloatingNavItem(
                label = stringResource(R.string.nav_library),
                selectedIcon = Icons.Filled.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                selected = currentRoute == AppRoutes.LIBRARY,
                testTag = "bottom_nav_library",
                onClick = { onNavigate(AppRoutes.LIBRARY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FloatingNavItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val itemShape = RoundedCornerShape(18.dp)
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navItemColor"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navIndicatorColor"
    )

    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(itemShape)
            .background(indicatorColor, itemShape)
            .then(
                if (selected) {
                    Modifier
                        .border(
                            width = 0.8.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(primary.copy(alpha = 0.55f), secondary.copy(alpha = 0.3f))
                            ),
                            shape = itemShape
                        )
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        primary.copy(alpha = 0.22f),
                                        Color.Transparent
                                    )
                                ),
                                radius = size.maxDimension * 0.65f
                            )
                        }
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
