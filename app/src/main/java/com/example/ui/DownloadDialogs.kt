package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.downloads.DownloadAudioOption
import com.example.downloads.DownloadStorageMode
import com.example.downloads.DownloadTarget
import com.example.downloads.DownloadVideoOption
import com.example.downloads.DubbingOption
import com.example.downloads.PlaylistPresets
import com.example.viewmodel.DownloadConfigSheetState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadConfigDialog(
    sheetState: DownloadConfigSheetState,
    storageMode: DownloadStorageMode,
    customFolderName: String,
    onDismiss: () -> Unit,
    onOpenStorageSettings: () -> Unit,
    onStartSingleDownload: (
        target: DownloadTarget.SingleVideo,
        includeVideo: Boolean,
        selectedVideo: DownloadVideoOption?,
        selectedAudio: DownloadAudioOption?,
        selectedDubbing: DubbingOption?
    ) -> Unit,
    onStartPlaylistDownload: (
        target: DownloadTarget.Playlist,
        includeVideo: Boolean,
        targetMaxHeight: Int,
        targetVideoLabel: String,
        targetAudioQualityTier: String,
        targetAudioLabel: String,
        preferredDubbing: DubbingOption
    ) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val target = sheetState.target
    val inspected = sheetState.inspected

    var includeVideo by remember(target) { mutableStateOf(true) }

    // Single Video selections
    var selectedVideoOption by remember(target, inspected) {
        mutableStateOf(
            inspected?.videoOptions?.firstOrNull { it.height <= 1080 }
                ?: inspected?.videoOptions?.firstOrNull()
        )
    }
    var selectedDubbingOption by remember(target, inspected) {
        mutableStateOf(inspected?.dubbingOptions?.firstOrNull())
    }
    val matchingAudioOptions = remember(inspected, selectedDubbingOption, includeVideo, selectedVideoOption) {
        val allAudio = inspected?.audioOptions.orEmpty()
        val dubFiltered = if (selectedDubbingOption != null) {
            allAudio.filter { it.dubbingKey == selectedDubbingOption!!.key }.ifEmpty { allAudio }
        } else {
            allAudio
        }
        val preferredFormat = if (includeVideo) selectedVideoOption?.formatName else "MPEG_4"
        dubFiltered.sortedWith(
            compareBy<DownloadAudioOption> {
                when (preferredFormat) {
                    "WEBM" -> if (it.formatName.contains("WEBM") || it.formatName.contains("OPUS")) 0 else 1
                    else -> if (it.formatName.contains("M4A")) 0 else 1
                }
            }.thenByDescending { it.bitrate }
        )
    }
    var selectedAudioOption by remember(target, inspected) {
        mutableStateOf<DownloadAudioOption?>(null)
    }
    LaunchedEffect(matchingAudioOptions) {
        if (selectedAudioOption == null || matchingAudioOptions.none { it.optionKey == selectedAudioOption?.optionKey }) {
            selectedAudioOption = matchingAudioOptions.firstOrNull()
        }
    }

    // Playlist presets
    var selectedPlaylistVideoPreset by remember(target) {
        mutableStateOf(PlaylistPresets.videoQualities.first())
    }
    var selectedPlaylistAudioPreset by remember(target) {
        mutableStateOf(PlaylistPresets.audioQualities.first())
    }
    var selectedPlaylistDubbing by remember(target) {
        mutableStateOf(PlaylistPresets.dubbingPreferences.first())
    }

    val isPlaylist = target is DownloadTarget.Playlist
    val isShort = (target as? DownloadTarget.SingleVideo)?.isShort == true || (inspected?.isShort == true)
    val accent = if (!includeVideo || isShort) secondary else primary
    val dialogShape = RoundedCornerShape(26.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .diffusedNeonBoxGlow(
                    startColor = accent,
                    endColor = if (accent == primary) secondary else primary,
                    cornerRadius = 26.dp,
                    glowRadius = 18.dp,
                    glowAlpha = 0.34f,
                    shadowAlpha = 0.7f,
                    shadowOffsetY = 6.dp
                )
                .clip(dialogShape)
                .background(MaterialTheme.colorScheme.surface)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.2f), Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.08f),
                            radius = size.width * 0.65f
                        )
                    )
                }
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(accent.copy(alpha = 0.8f), primary.copy(alpha = 0.45f))
                    ),
                    shape = dialogShape
                )
                .padding(18.dp)
                .testTag("download_config_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = accent,
                                glowRadius = 12.dp,
                                glowAlpha = 0.38f
                            )
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(primary, secondary))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                !includeVideo -> Icons.Default.MusicNote
                                isPlaylist -> Icons.AutoMirrored.Filled.PlaylistPlay
                                isShort -> Icons.Default.Bolt
                                else -> Icons.Default.Download
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val badgeLabel = when {
                            isPlaylist && !includeVideo -> "PLAYLIST AUDIO OFFLINE"
                            isPlaylist -> "SCARICA INTERA PLAYLIST"
                            !includeVideo -> "SOLO AUDIO • BRANO"
                            isShort -> "SCARICA SHORT"
                            else -> "SCARICA VIDEO"
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        val title = when (target) {
                            is DownloadTarget.SingleVideo -> inspected?.title ?: target.title
                            is DownloadTarget.Playlist -> target.title
                        }
                        Text(
                            text = title.ifBlank { "Contenuto YouTube" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Chiudi",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                NeonLaserDivider()
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 470.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Video Track ON/OFF Toggle
                    val toggleShape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(toggleShape)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                            .border(
                                1.dp,
                                if (includeVideo) primary.copy(alpha = 0.45f) else secondary.copy(alpha = 0.65f),
                                toggleShape
                            )
                            .clickable { includeVideo = !includeVideo }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (includeVideo) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = null,
                            tint = if (includeVideo) primary else secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (includeVideo) "Traccia video attiva" else "Solo traccia audio (Canzone)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (includeVideo) {
                                    "Scarica flussi video e audio separati per la massima compatibilità"
                                } else if (isPlaylist) {
                                    "Estrae solo la traccia audio per tutta la playlist"
                                } else {
                                    "Salva solo l'audio nella sezione Musica / Audio"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        Switch(
                            checked = includeVideo,
                            onCheckedChange = { includeVideo = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = primary,
                                checkedTrackColor = primary.copy(alpha = 0.35f),
                                uncheckedThumbColor = secondary,
                                uncheckedTrackColor = secondary.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier.testTag("download_toggle_video")
                        )
                    }

                    if (!isPlaylist && sheetState.isLoadingOptions) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = primary,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Analisi flussi ufficiali YouTube...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                        }
                    } else if (!isPlaylist && sheetState.error != null) {
                        Text(
                            text = sheetState.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        // Video Quality Section (only if Video Track is enabled)
                        if (includeVideo) {
                            DialogSectionHeader(
                                icon = Icons.Default.HighQuality,
                                title = "Qualità Video",
                                accent = primary
                            )
                            if (isPlaylist) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PlaylistPresets.videoQualities.forEach { preset ->
                                        NeonOptionChip(
                                            label = preset.first,
                                            selected = selectedPlaylistVideoPreset == preset,
                                            accent = primary,
                                            onClick = { selectedPlaylistVideoPreset = preset }
                                        )
                                    }
                                }
                            } else {
                                val videoList = inspected?.videoOptions.orEmpty()
                                if (videoList.isEmpty()) {
                                    Text(
                                        text = "Nessuna traccia video trovata",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        videoList.forEach { opt ->
                                            NeonOptionChip(
                                                label = opt.label,
                                                selected = selectedVideoOption?.qualityKey == opt.qualityKey,
                                                accent = primary,
                                                onClick = { selectedVideoOption = opt }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Auto-Dubbing / Audio Track Selector:
                        // Shown on Single Video when multiple tracks exist, and ALWAYS on Playlists!
                        val showDubbingSection = isPlaylist || (inspected?.hasMultipleDubbingTracks == true)
                        if (showDubbingSection) {
                            DialogSectionHeader(
                                icon = Icons.Default.RecordVoiceOver,
                                title = if (isPlaylist) "Doppiaggio / Autodoppiaggio (Playlist)" else "Doppiaggio / Traccia Audio",
                                accent = secondary
                            )
                            if (isPlaylist) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PlaylistPresets.dubbingPreferences.forEach { dub ->
                                        NeonOptionChip(
                                            label = dub.label,
                                            selected = selectedPlaylistDubbing.key == dub.key,
                                            accent = secondary,
                                            onClick = { selectedPlaylistDubbing = dub }
                                        )
                                    }
                                }
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    inspected?.dubbingOptions.orEmpty().forEach { dub ->
                                        NeonOptionChip(
                                            label = dub.label,
                                            selected = selectedDubbingOption?.key == dub.key,
                                            accent = secondary,
                                            onClick = { selectedDubbingOption = dub }
                                        )
                                    }
                                }
                            }
                        }

                        // Audio Quality Selector
                        DialogSectionHeader(
                            icon = Icons.Default.GraphicEq,
                            title = "Qualità Audio",
                            accent = if (includeVideo) primary else secondary
                        )
                        if (isPlaylist) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlaylistPresets.audioQualities.forEach { preset ->
                                    NeonOptionChip(
                                        label = preset.first,
                                        selected = selectedPlaylistAudioPreset == preset,
                                        accent = secondary,
                                        onClick = { selectedPlaylistAudioPreset = preset }
                                    )
                                }
                            }
                        } else {
                            if (matchingAudioOptions.isEmpty()) {
                                Text(
                                    text = "Nessuna traccia audio trovata",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    matchingAudioOptions.forEach { opt ->
                                        NeonOptionChip(
                                            label = opt.label,
                                            selected = selectedAudioOption?.optionKey == opt.optionKey,
                                            accent = if (includeVideo) primary else secondary,
                                            onClick = { selectedAudioOption = opt }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Offline Metadata Notice
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(primary.copy(alpha = 0.08f))
                            .border(0.8.dp, primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Salva offline: titolo, copertina, avatar canale, descrizione, statistiche, sottotitoli e commenti.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }

                    // Destination Folder Shortcut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
                            .border(0.8.dp, secondary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenStorageSettings)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        val destText = if (storageMode == DownloadStorageMode.CUSTOM_FOLDER) {
                            "Destinazione: $customFolderName"
                        } else {
                            "Destinazione: Memoria Interna"
                        }
                        Text(
                            text = destText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Cambia",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = secondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Confirm CTA
                val canStart = isPlaylist || (!sheetState.isLoadingOptions && sheetState.error == null)
                val ctaShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .diffusedNeonBoxGlow(
                            startColor = accent,
                            endColor = primary,
                            cornerRadius = 16.dp,
                            glowRadius = if (canStart) 12.dp else 0.dp,
                            glowAlpha = if (canStart) 0.36f else 0f
                        )
                        .clip(ctaShape)
                        .background(
                            if (canStart) {
                                Brush.horizontalGradient(listOf(primary, secondary))
                            } else {
                                Brush.horizontalGradient(
                                    listOf(Color.Gray.copy(alpha = 0.35f), Color.Gray.copy(alpha = 0.35f))
                                )
                            }
                        )
                        .clickable(enabled = canStart) {
                            when (target) {
                                is DownloadTarget.SingleVideo -> {
                                    onStartSingleDownload(
                                        target,
                                        includeVideo,
                                        selectedVideoOption,
                                        selectedAudioOption,
                                        selectedDubbingOption
                                    )
                                }
                                is DownloadTarget.Playlist -> {
                                    onStartPlaylistDownload(
                                        target,
                                        includeVideo,
                                        selectedPlaylistVideoPreset.second,
                                        selectedPlaylistVideoPreset.first,
                                        selectedPlaylistAudioPreset.second,
                                        selectedPlaylistAudioPreset.first,
                                        selectedPlaylistDubbing
                                    )
                                }
                            }
                        }
                        .padding(vertical = 13.dp)
                        .testTag("download_confirm_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isPlaylist) "Avvia Download Playlist" else "Avvia Download",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadStorageSettingsDialog(
    storageMode: DownloadStorageMode,
    customFolderName: String,
    onDismiss: () -> Unit,
    onSelectInternal: () -> Unit,
    onSelectCustomFolder: (Uri) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val shape = RoundedCornerShape(24.dp)

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onSelectCustomFolder(treeUri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 480.dp)
                .diffusedNeonBoxGlow(
                    startColor = primary,
                    endColor = secondary,
                    cornerRadius = 24.dp,
                    glowRadius = 16.dp,
                    glowAlpha = 0.34f,
                    shadowAlpha = 0.65f
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.2.dp, primary.copy(alpha = 0.65f), shape)
                .padding(20.dp)
                .testTag("download_storage_settings_dialog")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Posizione Download",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Chiudi",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }

                Text(
                    text = "Scegli dove salvare video, Shorts, playlist e tracce audio scaricate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                )

                // Option 1: Internal App Storage
                StorageOptionCard(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Memoria Interna",
                    subtitle = "Archivio privato dell'app (veloce, sempre disponibile)",
                    selected = storageMode == DownloadStorageMode.INTERNAL,
                    accent = primary,
                    onClick = onSelectInternal
                )

                // Option 2: External / Custom Folder via Android Native File Manager
                StorageOptionCard(
                    icon = Icons.Default.SdStorage,
                    title = "Memoria Esterna / Cartella",
                    subtitle = if (storageMode == DownloadStorageMode.CUSTOM_FOLDER) {
                        "Cartella attiva: $customFolderName"
                    } else {
                        "Seleziona una cartella precisa tramite il File Manager Android"
                    },
                    selected = storageMode == DownloadStorageMode.CUSTOM_FOLDER,
                    accent = secondary,
                    onClick = { folderPickerLauncher.launch(null) }
                )

                // Action to pick/change folder cleanly
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(secondary.copy(alpha = 0.16f))
                        .border(1.dp, secondary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .clickable { folderPickerLauncher.launch(null) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("pick_custom_folder_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Scegli cartella con File Manager",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) accent.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.background.copy(alpha = 0.6f)
            )
            .border(
                width = if (selected) 1.4.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Selezionato",
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DialogSectionHeader(
    icon: ImageVector,
    title: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun NeonOptionChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(shape)
            .background(
                if (selected) accent.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
            )
            .border(
                width = if (selected) 1.3.dp else 0.8.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}
