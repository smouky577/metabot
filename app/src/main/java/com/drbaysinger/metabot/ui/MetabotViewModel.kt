package com.drbaysinger.metabot.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.FileProvider
import com.drbaysinger.metabot.meta.Downloader
import com.drbaysinger.metabot.meta.ExifTags
import com.drbaysinger.metabot.meta.NoImageException
import com.drbaysinger.metabot.meta.TooBigException
import java.io.File
import com.drbaysinger.metabot.meta.MetaReader
import com.drbaysinger.metabot.meta.MetaWriter
import com.drbaysinger.metabot.meta.PhotoInfo
import com.drbaysinger.metabot.meta.Processed
import com.drbaysinger.metabot.meta.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

data class PhotoItem(val uri: Uri, val name: String)

private class Out(val uri: Uri, val name: String, val message: String)

class MetabotViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    private val prefs = app.getSharedPreferences("metabot", Context.MODE_PRIVATE)

    var bulgarian by mutableStateOf(prefs.getBoolean("bg", Locale.getDefault().language == "bg"))
        private set
    val text: L10n get() = L10n(bulgarian)

    var overwrite by mutableStateOf(prefs.getBoolean("overwrite", false))
        private set
    var keepOrientation by mutableStateOf(prefs.getBoolean("keepOrientation", true))
        private set

    val photos = mutableStateListOf<PhotoItem>()
    val thumbs = mutableStateMapOf<Uri, Bitmap>()
    var selected by mutableStateOf(-1)
        private set
    var info by mutableStateOf<PhotoInfo?>(null)
        private set

    /** Pending edits: tag → new value, null = delete. */
    val edits = mutableStateMapOf<String, String?>()
    var newLocation by mutableStateOf<Pair<Double, Double>?>(null)
        private set

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    val lastSaved = mutableStateListOf<Uri>()

    val pendingCount: Int get() = edits.size + if (newLocation != null) 1 else 0
    val current: PhotoItem? get() = photos.getOrNull(selected)

    fun toggleLanguage() {
        bulgarian = !bulgarian
        prefs.edit().putBoolean("bg", bulgarian).apply()
    }

    fun setOverwriteMode(value: Boolean) {
        overwrite = value
        prefs.edit().putBoolean("overwrite", value).apply()
    }

    fun toggleKeepOrientation() {
        keepOrientation = !keepOrientation
        prefs.edit().putBoolean("keepOrientation", keepOrientation).apply()
    }

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val fresh = uris.filter { u -> photos.none { it.uri == u } }
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { fresh.map { PhotoItem(it, Storage.displayName(ctx, it)) } }
            photos.addAll(items)
            items.forEach { loadThumb(it.uri) }
            select(photos.indexOfFirst { it.uri == (items.firstOrNull()?.uri ?: uris.first()) })
        }
    }

    /** Downloads a photo (or the photo a web page shows) into the cache and opens it. */
    fun openUrl(link: String) {
        if (link.isBlank()) return
        work {
            val uri = try {
                withContext(Dispatchers.IO) {
                    val d = Downloader.fetch(link)
                    val dir = File(ctx.cacheDir, "downloads/${System.currentTimeMillis()}").apply { mkdirs() }
                    val file = File(dir, d.name).apply { writeBytes(d.bytes) }
                    FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
                }
            } catch (e: NoImageException) {
                message = text.noImage
                return@work
            } catch (e: TooBigException) {
                message = text.tooBig
                return@work
            }
            addUris(listOf(uri))
        }
    }

    private fun isDownloaded(uri: Uri) = uri.authority == "${ctx.packageName}.files"

    fun select(index: Int) {
        if (index !in photos.indices) return
        selected = index
        edits.clear()
        newLocation = null
        reload()
    }

    fun removeCurrent() {
        val i = selected
        if (i !in photos.indices) return
        thumbs.remove(photos[i].uri)
        photos.removeAt(i)
        info = null
        edits.clear()
        newLocation = null
        if (photos.isEmpty()) selected = -1 else select(minOf(i, photos.lastIndex))
    }

    private fun loadThumb(uri: Uri) = viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) {
            runCatching { MetaReader.thumbnail(Storage.read(ctx, uri), 192) }.getOrNull()
        }
        if (bmp != null) thumbs[uri] = bmp
    }

    private fun reload() {
        val item = current ?: return
        work {
            val result = withContext(Dispatchers.IO) { MetaReader.read(ctx, Storage.read(ctx, item.uri)) }
            if (current?.uri == item.uri) info = result
        }
    }

    // ---- Edits

    fun setTag(tag: String, value: String?) {
        val original = info?.tags?.firstOrNull { it.tag == tag }?.value
        if (value == original || (value == null && original == null)) edits.remove(tag) else edits[tag] = value
    }

    fun setLocation(lat: Double, lon: Double) {
        ExifTags.gps.forEach { edits.remove(it) }
        newLocation = lat to lon
    }

    fun clearLocation() {
        newLocation = null
        val present = info?.tags?.filter { it.tag.startsWith("GPS") }?.map { it.tag }.orEmpty()
        present.forEach { edits[it] = null }
    }

    fun discardEdits() {
        edits.clear()
        newLocation = null
    }

    fun saveEdits() {
        val item = current ?: return
        val changes = edits.toMap()
        val location = newLocation
        work {
            val result = withContext(Dispatchers.IO) {
                val processed = MetaWriter.edit(ctx, Storage.read(ctx, item.uri), changes, location)
                output(item, processed, "_edited")
            }
            done(item, result)
        }
    }

    fun removeGps() {
        val item = current ?: return
        val gps = info?.tags?.filter { it.tag.startsWith("GPS") }?.associate { it.tag to null as String? }.orEmpty()
        if (gps.isEmpty()) return
        work {
            val result = withContext(Dispatchers.IO) {
                output(item, MetaWriter.edit(ctx, Storage.read(ctx, item.uri), gps, null), "_nogps")
            }
            done(item, result)
        }
    }

    fun stripCurrent() {
        val item = current ?: return
        work {
            val result = withContext(Dispatchers.IO) {
                output(item, MetaWriter.strip(ctx, Storage.read(ctx, item.uri), keepOrientation), "_clean")
            }
            done(item, result)
        }
    }

    fun stripAll() {
        val items = photos.toList()
        work {
            var ok = 0
            var lastError: String? = null
            lastSaved.clear()
            for (item in items) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        output(item, MetaWriter.strip(ctx, Storage.read(ctx, item.uri), keepOrientation), "_clean")
                    }
                }
                res.onSuccess { ok++; lastSaved += it.uri; replace(item, it, reselect = false) }
                    .onFailure { lastError = it.message }
            }
            if (selected in photos.indices) select(selected)
            message = (if (overwrite) text.cleanedInPlace(ok, items.size) else text.cleaned(ok, items.size)) +
                (lastError?.let { "\n" + text.error(it) } ?: "")
        }
    }

    /** Writes the result per the chosen mode (runs off the main thread, touches no UI state). */
    private fun output(item: PhotoItem, data: Processed, suffix: String): Out {
        val t = text
        var note: String? = null
        if (overwrite && !isDownloaded(item.uri)) {
            if (data.converted) note = t.converted
            else if (Storage.overwrite(ctx, item.uri, data.bytes)) return Out(item.uri, item.name, t.overwritten)
            else note = t.overwriteFailed
        } else if (data.converted) note = t.converted
        val uri = Storage.saveCopy(ctx, item.name, suffix, data)
        val name = Storage.displayName(ctx, uri)
        return Out(uri, name, listOfNotNull(note, t.savedCopy(name)).joinToString("\n"))
    }

    private fun done(item: PhotoItem, out: Out) {
        lastSaved.clear()
        lastSaved += out.uri
        replace(item, out)
        message = out.message
    }

    private fun replace(old: PhotoItem, out: Out, reselect: Boolean = true) {
        val i = photos.indexOfFirst { it.uri == old.uri }
        if (i < 0) return
        thumbs.remove(old.uri)
        photos[i] = PhotoItem(out.uri, out.name)
        loadThumb(out.uri)
        if (reselect && i == selected) select(i)
    }

    // ---- Extract

    fun metadataText(): String {
        val item = current ?: return ""
        val i = info ?: return ""
        val t = text
        return buildString {
            appendLine(item.name)
            appendLine("${i.format.label} · ${i.width}×${i.height} · ${formatSize(i.fileSize)}")
            i.latLong?.let { appendLine("${t.location}: ${"%.6f".format(Locale.US, it[0])}, ${"%.6f".format(Locale.US, it[1])}") }
            i.tags.groupBy { it.group }.forEach { (g, tags) ->
                appendLine()
                appendLine("[${t.group(g)}]")
                tags.forEach { appendLine("${it.tag}: ${if (it.binary) "(binary, ${it.byteCount} bytes)" else it.value}") }
            }
        }
    }

    fun copyToClipboard() {
        val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("metadata", metadataText()))
        message = text.copied
    }

    fun exportFileName(): String = (current?.name?.substringBeforeLast('.') ?: "photo") + "_metadata.json"

    fun exportJson(target: Uri) {
        val item = current ?: return
        val i = info ?: return
        work {
            withContext(Dispatchers.IO) {
                val json = JSONObject().apply {
                    put("file", item.name)
                    put("format", i.format.label)
                    put("width", i.width)
                    put("height", i.height)
                    put("size", i.fileSize)
                    i.latLong?.let { put("location", JSONObject().put("latitude", it[0]).put("longitude", it[1])) }
                    val tags = JSONObject()
                    i.tags.forEach { tags.put(it.tag, if (it.binary) "(binary, ${it.byteCount} bytes)" else it.value) }
                    put("tags", tags)
                }
                ctx.contentResolver.openOutputStream(target, "wt")?.use { it.write(json.toString(2).toByteArray()) }
            }
            message = text.exported
        }
    }

    fun shareIntent(): Intent? {
        val uris = ArrayList(lastSaved.ifEmpty { listOfNotNull(current?.uri) })
        if (uris.isEmpty()) return null
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.type = "image/*"
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(intent, null)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                block()
            } catch (e: Throwable) {
                message = text.error(e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(Locale.US, bytes / 1_048_576.0)
    bytes >= 1024 -> "%.0f KB".format(Locale.US, bytes / 1024.0)
    else -> "$bytes B"
}
