package io.github.openfiles

import android.os.Environment
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class Category(val glyph: Glyph, val extensions: Set<String>) {
    Recent(Glyph.File, emptySet()), // empty means every file
    Images(Glyph.Image, setOf("jpg", "jpeg", "png", "webp", "gif", "heic")),
    Videos(Glyph.Video, setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")),
    Audio(Glyph.Audio, setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus")),
    Documents(Glyph.Doc, setOf("pdf", "txt", "md", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "csv")),
    APKs(Glyph.Apk, setOf("apk"))
}

@Composable
fun Home(openFolder: (String) -> Unit, openCategory: (Category) -> Unit) {
    val context = LocalContext.current
    val root = Environment.getExternalStorageDirectory()
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("My files", style = MaterialTheme.typography.headlineMedium)
        OutlinedButton(onClick = { openFolder(root.path) }, Modifier.fillMaxWidth()) { Text("Search all files") }
        Card {
            val tiles = Category.entries.map { c -> Triple(c.name, c.glyph) { openCategory(c) } } +
                Triple("Downloads", Glyph.Download) { openFolder(downloads.path) }
            tiles.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (label, glyph, open) ->
                        Column(Modifier.weight(1f).clickable(onClick = open).padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            GlyphIcon(glyph)
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Card(onClick = { openFolder(root.path) }) {
            val total = root.totalSpace
            val used = total - root.usableSpace
            ListItem(
                leadingContent = { GlyphIcon(Glyph.Phone) },
                headlineContent = { Text("Internal storage") },
                supportingContent = {
                    Column {
                        Text("${Formatter.formatShortFileSize(context, used)} of ${Formatter.formatShortFileSize(context, total)} used")
                        LinearProgressIndicator(progress = { used.toFloat() / total.coerceAtLeast(1) }, Modifier.fillMaxWidth())
                    }
                }
            )
        }
    }
}
