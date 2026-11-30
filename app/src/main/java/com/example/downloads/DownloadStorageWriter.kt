package com.example.downloads

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.OutputStream

object DownloadStorageWriter {

    private const val ROOT_FOLDER_NAME = "NeonTubeDownloads"

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(56)
        return cleaned.ifBlank { "neontube_media" }
    }

    suspend fun writeToConfiguredDestination(
        context: Context,
        folderSegments: List<String>,
        fileName: String,
        mimeType: String,
        writer: suspend (OutputStream) -> Unit
    ): Uri {
        val mode = DownloadPreferences.getStorageMode(context)
        val treeUri = DownloadPreferences.getCustomTreeUri(context)
        if (mode == DownloadStorageMode.CUSTOM_FOLDER && treeUri != null) {
            try {
                return writeToSafTree(context, treeUri, folderSegments, fileName, mimeType, writer)
            } catch (_: Exception) {
                // Fall through to app internal storage if external SAF folder became unavailable
            }
        }
        return writeToInternalStorage(context, folderSegments, fileName, writer)
    }

    private suspend fun writeToInternalStorage(
        context: Context,
        folderSegments: List<String>,
        fileName: String,
        writer: suspend (OutputStream) -> Unit
    ): Uri {
        var dir = File(context.filesDir, ROOT_FOLDER_NAME)
        folderSegments.forEach { seg ->
            dir = File(dir, sanitizeFileName(seg))
        }
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val outFile = File(dir, fileName)
        if (outFile.exists()) {
            outFile.delete()
        }
        outFile.outputStream().buffered().use { output ->
            writer(output)
            output.flush()
        }
        return Uri.fromFile(outFile)
    }

    private suspend fun writeToSafTree(
        context: Context,
        treeUri: Uri,
        folderSegments: List<String>,
        fileName: String,
        mimeType: String,
        writer: suspend (OutputStream) -> Unit
    ): Uri {
        val resolver = context.contentResolver
        var currentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        var currentDirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)

        val fullSegments = listOf(ROOT_FOLDER_NAME) + folderSegments.map { sanitizeFileName(it) }
        for (segment in fullSegments) {
            val childDirUri = findOrCreateSafDirectory(resolver, treeUri, currentDocId, currentDirUri, segment)
                ?: throw IllegalStateException("Impossibile creare la cartella $segment nella memoria selezionata")
            currentDirUri = childDirUri
            currentDocId = DocumentsContract.getDocumentId(childDirUri)
        }

        // Remove any previous file with the same name inside the target folder
        findSafChildByName(resolver, treeUri, currentDocId, fileName)?.let { existingUri ->
            try {
                DocumentsContract.deleteDocument(resolver, existingUri)
            } catch (_: Exception) {}
        }

        val targetUri = DocumentsContract.createDocument(resolver, currentDirUri, mimeType, fileName)
            ?: throw IllegalStateException("Impossibile creare il file $fileName")

        resolver.openOutputStream(targetUri, "w")?.buffered()?.use { output ->
            writer(output)
            output.flush()
        } ?: throw IllegalStateException("Impossibile aprire il flusso di scrittura per $fileName")

        return targetUri
    }

    private fun findOrCreateSafDirectory(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        parentDocUri: Uri,
        folderName: String
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0)
                val name = cursor.getString(1)
                val mime = cursor.getString(2)
                if (name.equals(folderName, ignoreCase = false) &&
                    mime == DocumentsContract.Document.MIME_TYPE_DIR
                ) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            folderName
        )
    }

    private fun findSafChildByName(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        targetName: String
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0)
                val name = cursor.getString(1)
                if (name == targetName) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return null
    }

    fun deleteUriQuietly(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                uri.path?.let { path ->
                    val file = File(path)
                    if (file.exists()) {
                        file.delete()
                    }
                    val parent = file.parentFile
                    if (parent != null && parent.isDirectory && parent.listFiles()?.isEmpty() == true) {
                        parent.delete()
                    }
                }
            } else if (uri.scheme == "content") {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }
        } catch (_: Exception) {
        }
    }
}
