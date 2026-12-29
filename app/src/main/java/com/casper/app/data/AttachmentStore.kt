package com.casper.app.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copies picker-owned content into app-private storage. The returned path remains
 * usable after the picker grant expires; no broad storage permission is required.
 */
class AttachmentStore(private val context: Context) {
    companion object {
        const val MAX_ATTACHMENT_BYTES = 100L * 1024L * 1024L
        private const val BUFFER_SIZE = 32 * 1024
    }

    fun import(uri: Uri, conversationId: String): ChatAttachmentEntity {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        val displayName = queryDisplayName(uri).ifBlank { "attachment" }
            .replace("/", "_").replace("\\", "_").replace(":", "_").replace("*", "_").replace("?", "_").replace("\"", "_").replace("<", "_").replace(">", "_").replace("|", "_")
            .take(180)
        val directory = File(context.filesDir, "casper_attachments")
        check(directory.exists() || directory.mkdirs()) { "تعذر إنشاء مجلد المرفقات" }
        val id = UUID.randomUUID().toString()
        val destination = File(directory, id)
        var total = 0L
        try {
            val input = resolver.openInputStream(uri) ?: error("تعذر فتح الملف المحدد")
            input.use { source ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_ATTACHMENT_BYTES) { "حجم الملف يتجاوز 100 ميغابايت" }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            require(total > 0L) { "الملف فارغ" }
            val kind = when {
                mime.startsWith("image/") -> "image"
                mime.startsWith("video/") -> "video"
                else -> "file"
            }
            return ChatAttachmentEntity(
                id = id,
                conversationId = conversationId,
                displayName = displayName,
                mimeType = mime,
                localPath = destination.absolutePath,
                sizeBytes = total,
                kind = kind
            )
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        var cursor: Cursor? = null
        return try {
            cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index).orEmpty() else ""
            } else ""
        } finally {
            cursor?.close()
        }
    }
}
