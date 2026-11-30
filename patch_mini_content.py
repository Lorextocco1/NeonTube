with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Replace miniPlayerHeight = 64.dp with 80.dp
content = content.replace("val miniPlayerHeight = 64.dp", "val miniPlayerHeight = 80.dp")
content = content.replace("val miniPlayerWidth = 120.dp", "val miniPlayerWidth = 142.dp") # 16:9 of 80 is 142

row_content = """                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = uiState.uploaderName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }"""

new_row_content = """                            // Channel Icon
                            if (uiState.uploaderAvatarUrl.isNotEmpty()) {
                                coil.compose.AsyncImage(
                                    model = uiState.uploaderAvatarUrl,
                                    contentDescription = "Avatar",
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${uiState.uploaderName} • ${Utils.formatViewCount(uiState.subscriberCount)} iscritti",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }"""

content = content.replace(row_content, new_row_content)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)
