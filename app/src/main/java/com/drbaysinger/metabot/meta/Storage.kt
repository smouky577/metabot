package com.drbaysinger.metabot.meta

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.FileOutputStream

object Storage {
    const val FOLDER = "Pictures/Metabot"

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { return it }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "photo"
    }

    fun read(context: Context, uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot open $uri")

    /** New file in Pictures/Metabot. The original is never touched. */
    fun saveCopy(context: Context, originalName: String, suffix: String, data: Processed): Uri {
        val base = originalName.substringBeforeLast('.').ifBlank { "photo" }
        val name = "$base$suffix.${data.format.ext}"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, data.format.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IllegalStateException("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { it.write(data.bytes) } ?: throw IllegalStateException("No output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** Writes over the picked file. Returns false when the app may not write there. */
    fun overwrite(context: Context, uri: Uri, bytes: ByteArray): Boolean = runCatching {
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "rwt") }.getOrNull()
            ?: context.contentResolver.openFileDescriptor(uri, "wt")
            ?: return false
        pfd.use {
            FileOutputStream(it.fileDescriptor).use { fos ->
                fos.channel.truncate(0)
                fos.write(bytes)
                fos.channel.truncate(bytes.size.toLong())
            }
        }
        true
    }.getOrDefault(false)
}
