package com.drbaysinger.metabot.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drbaysinger.metabot.meta.ExifTags
import com.drbaysinger.metabot.meta.Group
import com.drbaysinger.metabot.meta.Iptc
import android.content.ClipboardManager
import android.content.Context
import com.drbaysinger.metabot.meta.MetaTag
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MetabotScreen(vm: MetabotViewModel) {
    val t = vm.text
    val context = LocalContext.current
    var about by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var locationDialog by remember { mutableStateOf(false) }
    var linkDialog by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addUris(it) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportJson)
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.message = null
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar(vm) { about = true }
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent, trackColor = Line)
        else Spacer(Modifier.height(4.dp))

        if (vm.photos.isEmpty()) {
            EmptyState(t, onLink = { linkDialog = true }) { pick.launch(arrayOf("image/*")) }
        } else {
            Content(
                vm = vm,
                onPick = { pick.launch(arrayOf("image/*")) },
                onLink = { linkDialog = true },
                onExport = { export.launch(vm.exportFileName()) },
                onShare = { vm.shareIntent()?.let(context::startActivity) },
                onMap = { lat, lon ->
                    val geo = Uri.parse("geo:$lat,$lon?q=$lat,$lon")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geo)) }
                },
                onEdit = { editing = it },
                onLocation = { locationDialog = true },
            )
        }
    }

    if (about) AboutDialog { about = false }
    editing?.let { tag -> EditDialog(vm, tag) { editing = null } }
    if (locationDialog) LocationDialog(vm) { locationDialog = false }
    if (linkDialog) LinkDialog(vm) { linkDialog = false }
}

@Composable
private fun TopBar(vm: MetabotViewModel, onAbout: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Metabot", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            LanguageFlag(bulgarian = vm.bulgarian, onClick = vm::toggleLanguage)
            Text(
                "by Dr. Baysinger",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.clickable(onClick = onAbout).padding(start = 8.dp, top = 14.dp, bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(t: L10n, onLink: () -> Unit, onPick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(t.emptyTitle, color = Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(t.emptyBody, color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
        Text(t.emptyShare, color = Grey, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(28.dp))
        Primary(t.pick, Modifier.fillMaxWidth(), onClick = onPick)
        Spacer(Modifier.height(10.dp))
        Secondary(t.fromLink, Modifier.fillMaxWidth(), onClick = onLink)
    }
}

private const val SETTINGS = "settings"
private const val ACTIONS = "actions"

@Composable
private fun Content(
    vm: MetabotViewModel,
    onPick: () -> Unit,
    onLink: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onMap: (Double, Double) -> Unit,
    onEdit: (String) -> Unit,
    onLocation: () -> Unit,
) {
    val t = vm.text
    val info = vm.info
    val enabled = !vm.busy
    // Sections are collapsed by default; the open ones stay open when switching photos.
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    fun toggle(section: String) { expanded = if (section in expanded) expanded - section else expanded + section }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            val item = vm.current
            Column(Modifier.cardBg().padding(12.dp)) {
                info?.preview?.let {
                    Image(
                        it.asImageBitmap(), null,
                        Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit,
                    )
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item?.name ?: "", color = Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (info != null) Text(
                            "${info.format.label} · ${info.width}×${info.height} · ${formatSize(info.fileSize)} · ${info.tags.size} tags",
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    TextButton(onClick = vm::removeCurrent, enabled = enabled) { Text("✕", color = Muted, fontSize = 18.sp) }
                }
            }
        }
        if (vm.photos.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(vm.photos, key = { _, p -> p.uri.toString() }) { i, p ->
                    val bmp = vm.thumbs[p.uri]
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Card)
                            .border(2.dp, if (i == vm.selected) Accent else Line, RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) { vm.select(i) },
                    ) {
                        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Secondary(t.pick, Modifier.weight(1f), enabled, onClick = onPick)
                Secondary(t.fromLink, Modifier.weight(1f), enabled, onClick = onLink)
            }
        }
        if (info != null) item {
            Button(
                onClick = vm::stripCurrent, enabled = enabled, modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Danger, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
            ) { Text(t.strip, fontWeight = FontWeight.Bold) }
        }
        // With a single photo this would do the same as the red button.
        if (vm.photos.size > 1) item {
            Primary(t.stripAll(vm.photos.size), Modifier.fillMaxWidth(), enabled, onClick = vm::stripAll)
        }
        if (info != null && vm.pendingCount > 0) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Primary(t.saveEdits(vm.pendingCount), Modifier.weight(2f), enabled, onClick = vm::saveEdits)
                Secondary(t.discard, Modifier.weight(1f), enabled, onClick = vm::discardEdits)
            }
        }
        val settingsOpen = SETTINGS in expanded
        item(key = SETTINGS) {
            SectionHeader(t.settings, if (vm.overwrite) t.overwrite else t.asCopy, 0, settingsOpen) { toggle(SETTINGS) }
        }
        if (settingsOpen) item { ModeRow(vm) }
        if (info != null) {
            val actionsOpen = ACTIONS in expanded
            item(key = ACTIONS) {
                SectionHeader(t.actions, "", if (vm.newLocation != null) 1 else 0, actionsOpen) { toggle(ACTIONS) }
            }
            if (actionsOpen) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Secondary(t.removeGps, Modifier.weight(1f), enabled && info.tags.any { it.group == Group.GPS }, onClick = vm::removeGps)
                            Secondary(t.share, Modifier.weight(1f), enabled, onClick = onShare)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Secondary(t.exportJson, Modifier.weight(1f), enabled, onClick = onExport)
                            Secondary(t.copy, Modifier.weight(1f), enabled, onClick = vm::copyToClipboard)
                        }
                    }
                }
                item { LocationRow(vm, onMap, onLocation) }
                item { AddFieldRow(vm, onEdit) }
            }

            if (info.tags.isEmpty()) item {
                Text(t.noMeta, color = Muted, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
            }
            val added = vm.edits.filter { (tag, v) -> v != null && info.tags.none { it.tag == tag } }.keys
            val groups = info.tags.groupBy { it.group }.toMutableMap()
            added.forEach { tag ->
                val g = ExifTags.group(tag)
                groups[g] = groups[g].orEmpty() + MetaTag(tag, "", g, false, 0)
            }
            Group.entries.forEach { g ->
                val tags = groups[g] ?: return@forEach
                val open = g.name in expanded
                item(key = "h_$g") {
                    SectionHeader(
                        title = t.group(g),
                        trailing = "${tags.size}",
                        edited = tags.count { vm.edits.containsKey(it.tag) },
                        open = open,
                    ) { toggle(g.name) }
                }
                if (open) items(tags, key = { "t_${it.tag}" }) { tag -> TagRow(vm, tag, enabled) { onEdit(tag.tag) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeRow(vm: MetabotViewModel) {
    val t = vm.text
    // Chips and the checkbox wrap onto a second line on narrow screens.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(t.asCopy, !vm.overwrite) { vm.setOverwriteMode(false) }
        Chip(t.overwrite, vm.overwrite) { vm.setOverwriteMode(true) }
        Row(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = vm::toggleKeepOrientation).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                vm.keepOrientation, { vm.toggleKeepOrientation() },
                colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = OnAccent, uncheckedColor = Grey),
            )
            Text(t.keepOrientation, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LocationRow(vm: MetabotViewModel, onMap: (Double, Double) -> Unit, onLocation: () -> Unit) {
    val t = vm.text
    val info = vm.info ?: return
    val gpsDeleted = info.tags.filter { it.group == Group.GPS }.let { g -> g.isNotEmpty() && g.all { vm.edits.containsKey(it.tag) } }
    val loc = vm.newLocation ?: info.latLong?.let { it[0] to it[1] }?.takeIf { !gpsDeleted }
    Row(
        Modifier.cardBg().clickable(enabled = !vm.busy, onClick = onLocation).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.location, color = Muted, fontSize = 12.sp)
                if (vm.newLocation != null) Badge(t.newLocation, Gold)
                else if (gpsDeleted) Badge(t.deleted, Danger)
            }
            Text(
                loc?.let { "%.6f, %.6f".format(Locale.US, it.first, it.second) } ?: "—",
                color = Text, fontFamily = FontFamily.Monospace, fontSize = 14.sp,
            )
        }
        if (loc != null) TextButton(onClick = { onMap(loc.first, loc.second) }) { Text(t.map, color = Accent) }
    }
}

@Composable
private fun AddFieldRow(vm: MetabotViewModel, onEdit: (String) -> Unit) {
    val t = vm.text
    val info = vm.info ?: return
    var open by remember { mutableStateOf(false) }
    val options = t.addable.filter { tag -> info.tags.none { it.tag == tag } && !vm.edits.containsKey(tag) }
    if (options.isEmpty()) return
    Box {
        Secondary(t.addField, Modifier.fillMaxWidth(), !vm.busy) { open = true }
        DropdownMenu(open, { open = false }, containerColor = Surface2) {
            options.forEach { tag ->
                DropdownMenuItem(
                    text = { Text(t.tagName(tag), color = Text) },
                    onClick = { open = false; onEdit(tag) },
                )
            }
        }
    }
}

@Composable
private fun TagRow(vm: MetabotViewModel, tag: MetaTag, enabled: Boolean, onClick: () -> Unit) {
    val t = vm.text
    val pending = vm.edits.containsKey(tag.tag)
    val newValue = vm.edits[tag.tag]
    val deleted = pending && newValue == null
    val shown = when {
        pending && newValue != null -> newValue
        tag.binary -> "(binary, ${tag.byteCount} bytes)"
        else -> tag.value
    }
    Row(
        Modifier
            .cardBg(if (pending) Gold else null)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.tagName(tag.tag), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (deleted) Badge(t.deleted, Danger) else if (pending) Badge(t.edited, Gold)
            }
            Text(
                shown.ifBlank { "—" },
                color = if (deleted) Grey else Text,
                fontSize = 14.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (deleted) TextDecoration.LineThrough else null,
            )
        }
    }
}

@Composable
private fun EditDialog(vm: MetabotViewModel, tag: String, onClose: () -> Unit) {
    val t = vm.text
    val original = vm.info?.tags?.firstOrNull { it.tag == tag }
    val structural = tag in ExifTags.structural
    val iptc = tag.startsWith(Iptc.PREFIX)
    val readOnly = iptc || structural || original?.binary == true || tag == "Xmp" || tag == "MakerNote"
    val isDate = ExifTags.isDate(tag) && tag != "GPSDateStamp"
    var value by remember { mutableStateOf(vm.edits[tag] ?: original?.value ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Surface,
        titleContentColor = Text,
        textContentColor = Text,
        title = { Text(t.tagName(tag), fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (readOnly) {
                    Text(if (iptc) t.iptcReadOnly else if (structural) t.structural else t.readOnly, color = Muted, fontSize = 13.sp)
                    if (original?.value?.contains("FBMD") == true) Text(t.fbmd, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    if (original != null && !original.binary) Text(
                        original.value.take(5000),
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it; error = null },
                        label = { Text(t.value) },
                        placeholder = if (isDate) ({ Text(t.dateHint) }) else null,
                        isError = error != null,
                        supportingText = error?.let { e -> { Text(e) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isDate) TextButton(onClick = {
                        value = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
                    }) { Text(t.now, color = Accent) }
                }
            }
        },
        confirmButton = {
            if (!readOnly) TextButton(onClick = {
                val v = value.trim()
                if (isDate && v.isNotEmpty() && !Regex("""\d{4}:\d{2}:\d{2} \d{2}:\d{2}:\d{2}""").matches(v)) {
                    error = t.badDate
                } else {
                    vm.setTag(tag, v.ifEmpty { null })
                    onClose()
                }
            }) { Text(t.save, color = Accent) }
        },
        dismissButton = {
            Row {
                if (original != null && !structural && !iptc) TextButton(onClick = { vm.setTag(tag, null); onClose() }) {
                    Text(t.delete, color = Danger)
                }
                TextButton(onClick = onClose) { Text(t.cancel, color = Muted) }
            }
        },
    )
}

@Composable
private fun LocationDialog(vm: MetabotViewModel, onClose: () -> Unit) {
    val t = vm.text
    val current = vm.newLocation ?: vm.info?.latLong?.let { it[0] to it[1] }
    var lat by remember { mutableStateOf(current?.first?.let { "%.6f".format(Locale.US, it) } ?: "") }
    var lon by remember { mutableStateOf(current?.second?.let { "%.6f".format(Locale.US, it) } ?: "") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Surface,
        titleContentColor = Text,
        textContentColor = Text,
        title = { Text(t.location, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                val kb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                OutlinedTextField(lat, { lat = it; error = false }, label = { Text(t.latitude) }, singleLine = true, keyboardOptions = kb, isError = error)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(lon, { lon = it; error = false }, label = { Text(t.longitude) }, singleLine = true, keyboardOptions = kb, isError = error)
                if (error) Text(t.badLocation, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                if (current != null) TextButton(onClick = { vm.clearLocation(); onClose() }) { Text(t.removeLocation, color = Danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = lat.replace(',', '.').trim().toDoubleOrNull()
                val b = lon.replace(',', '.').trim().toDoubleOrNull()
                if (a == null || b == null || a !in -90.0..90.0 || b !in -180.0..180.0) error = true
                else { vm.setLocation(a, b); onClose() }
            }) { Text(t.save, color = Accent) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t.cancel, color = Muted) } },
    )
}

@Composable
private fun LinkDialog(vm: MetabotViewModel, onClose: () -> Unit) {
    val t = vm.text
    val context = LocalContext.current
    fun clip(): String {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cb.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    }
    var link by remember { mutableStateOf(clip().takeIf { it.startsWith("http", true) } ?: "") }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Surface,
        titleContentColor = Text,
        textContentColor = Text,
        title = { Text(t.linkTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    link, { link = it },
                    label = { Text(t.linkHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { link = clip() }) { Text(t.paste, color = Accent) }
                Text(t.socialNote, color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.openUrl(link); onClose() }, enabled = link.isNotBlank()) { Text(t.open, color = Accent) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t.cancel, color = Muted) } },
    )
}

// ---- Small building blocks

private fun Modifier.cardBg(border: Color? = null): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(12.dp))
    .background(Card)
    .border(1.dp, border ?: Line, RoundedCornerShape(12.dp))

@Composable
private fun Primary(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
        shape = RoundedCornerShape(12.dp),
    ) { Text(label, fontWeight = FontWeight.Bold, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp)) }
}

@Composable
private fun Secondary(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.height(44.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        border = BorderStroke(1.dp, Line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Card, contentColor = Text),
        shape = RoundedCornerShape(12.dp),
    ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp)) }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OnAccent else Muted,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent else Card)
            .border(1.dp, if (selected) Accent else Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun SectionHeader(title: String, trailing: String, edited: Int, open: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(if (open) 90f else 0f, label = "arrow")
    Row(
        Modifier
            .cardBg(if (edited > 0) Gold else null)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("▶", color = Accent, fontSize = 12.sp, modifier = Modifier.rotate(rotation))
        Spacer(Modifier.width(10.dp))
        Text(title, color = Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (edited > 0) Badge("$edited", Gold)
        Text(trailing, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Badge(label: String, color: Color) {
    Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, color = color, fontSize = 11.sp)
    }
}
