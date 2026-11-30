package com.example.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

enum class DownloadStorageMode {
    INTERNAL,
    CUSTOM_FOLDER
}

object DownloadPreferences {
    private const val PREFS_NAME = "neontube_download_prefs"
    private const val KEY_STORAGE_MODE = "storage_mode"
    private const val KEY_TREE_URI = "custom_tree_uri"
    private const val KEY_FOLDER_LABEL = "custom_folder_label"

    fun getStorageMode(context: Context): DownloadStorageMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STORAGE_MODE, DownloadStorageMode.INTERNAL.name)
        return runCatching { DownloadStorageMode.valueOf(raw ?: DownloadStorageMode.INTERNAL.name) }
            .getOrDefault(DownloadStorageMode.INTERNAL)
    }

    fun getCustomTreeUri(context: Context): Uri? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun getCustomFolderLabel(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FOLDER_LABEL, null)?.takeIf { it.isNotBlank() }
            ?: "Cartella selezionata"
    }

    fun setInternalStorage(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORAGE_MODE, DownloadStorageMode.INTERNAL.name)
            .apply()
    }

    fun setCustomFolderUri(context: Context, treeUri: Uri): String {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            // Some providers may not grant persistable permissions, handled gracefully during write
        }

        val displayLabel = resolveTreeDisplayName(context, treeUri)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORAGE_MODE, DownloadStorageMode.CUSTOM_FOLDER.name)
            .putString(KEY_TREE_URI, treeUri.toString())
            .putString(KEY_FOLDER_LABEL, displayLabel)
            .apply()
        return displayLabel
    }

    fun hasValidCustomPermission(context: Context): Boolean {
        val uri = getCustomTreeUri(context) ?: return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
    }

    fun resolveTreeDisplayName(context: Context, treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
            docId.substringAfter(':', docId).ifBlank { "Memoria esterna" }
        } catch (_: Exception) {
            treeUri.lastPathSegment?.substringAfter(':', "Memoria esterna") ?: "Memoria esterna"
        }
    }
}
