package io.github.openfiles

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)

    var clip by mutableStateOf<Pair<File, Boolean>?>(null) // file, isMove

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding()) {
                        if (granted) App()
                        else Column(Modifier.padding(24.dp)) {
                            Text("Open Files needs storage access to show your files.")
                            Button(onClick = ::askAccess) { Text("Grant access") }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        granted = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun askAccess() {
        if (Build.VERSION.SDK_INT >= 30) startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        ) else requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
    }

    fun send(file: File, action: String) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val type = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            val intent = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (action == Intent.ACTION_SEND) intent.setType(type).putExtra(Intent.EXTRA_STREAM, uri)
            else intent.setDataAndType(uri, type)
            startActivity(Intent.createChooser(intent, file.name))
        } catch (e: Exception) {
            Toast.makeText(this, "Can't open this file", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun MainActivity.App() {
    var start by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    val folder = start
    if (folder == null && category == null) Home({ start = it }, { category = it })
    else Browser(folder ?: Environment.getExternalStorageDirectory().path, category) { start = null; category = null }
}

@Composable
fun MainActivity.Browser(start: String, category: Category?, goHome: () -> Unit) {
    val root = Environment.getExternalStorageDirectory()
    var path by rememberSaveable { mutableStateOf(start) }
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val dir = File(path)
    var hidden by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf<List<File>?>(emptyList()) }
    var naming by remember { mutableStateOf<Pair<Boolean, File?>?>(null) } // open, file to rename
    var deleting by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(path, hidden, version, query) {
        loading = true
        if (query.isNotBlank()) delay(300)
        files = withContext(Dispatchers.IO) {
            if (category == null && query.isBlank()) list(dir, hidden)
            else {
                val found = walk(if (category == null) dir else root, hidden)
                    .onEach { ensureActive() }
                    .filter { it.name.contains(query.trim(), ignoreCase = true) }
                if (category == null) found.take(LIMIT).toList()
                else found.filter { it.isFile && (category.extensions.isEmpty() || it.extension.lowercase() in category.extensions) }
                    .sortedByDescending { it.lastModified() }.take(LIMIT).toList()
            }
        }
        loading = false
    }
    fun back() {
        if (query.isNotEmpty()) query = ""
        else if (category != null || path == root.path) goHome()
        else path = dir.parent ?: root.path
    }
    fun run(block: () -> Unit) {
        busy = true
        scope.launch {
            try { withContext(Dispatchers.IO) { block() } }
            catch (e: Exception) { Toast.makeText(context, e.message ?: "Failed", Toast.LENGTH_LONG).show() }
            busy = false
            version++
        }
    }
    BackHandler { back() }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::back) { Text("Back") }
            Text(category?.name ?: if (path == root.path) "Internal storage" else dir.name, Modifier.weight(1f), maxLines = 1)
            TextButton(onClick = { hidden = !hidden }) { Text(if (hidden) "Hide dotfiles" else "Show all") }
            if (category == null) TextButton(onClick = { naming = true to null }, enabled = !busy) { Text("New folder") }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            placeholder = { Text(if (category == null) "Search this folder and subfolders" else "Search ${category.name}") },
            singleLine = true)
        if (busy || loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f)) {
            if (!loading && files.isNullOrEmpty()) item {
                Text(if (files == null) "Android won't let apps read this folder." else "Nothing found.", Modifier.padding(16.dp))
            }
            if ((category != null || query.isNotBlank()) && files?.size == LIMIT) item {
                Text("Showing $LIMIT results. Search to narrow them down.", Modifier.padding(16.dp))
            }
            items(files.orEmpty(), key = { it.path }) { file ->
                var menu by remember { mutableStateOf(false) }
                ListItem(
                    modifier = Modifier.clickable {
                        if (file.isDirectory) { path = file.path; query = "" } else send(file, Intent.ACTION_VIEW)
                    },
                    leadingContent = { FileIcon(file) },
                    headlineContent = { Text(file.name) },
                    supportingContent = {
                        val size = if (file.isFile) Formatter.formatShortFileSize(context, file.length()) else ""
                        val place = if (category != null || query.isNotBlank()) file.parent?.removePrefix(root.path) else null
                        Text(listOfNotNull(size, place).filter { it.isNotEmpty() }.joinToString("  "))
                    },
                    trailingContent = {
                        Box {
                            TextButton(onClick = { menu = true }, enabled = !busy) { Text("⋮") }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                @Composable fun option(label: String, action: () -> Unit) =
                                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                                option("Copy") { clip = file to false }
                                option("Move") { clip = file to true }
                                option("Rename") { naming = true to file }
                                if (file.isFile) option("Share") { send(file, Intent.ACTION_SEND) }
                                option("Delete") { deleting = file }
                            }
                        }
                    }
                )
            }
        }
        if (category == null && query.isBlank()) clip?.let { (source, move) ->
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(source.name, Modifier.weight(1f), maxLines = 1)
                TextButton(onClick = { clip = null }) { Text("Cancel") }
                Button(enabled = !busy, onClick = {
                    clip = null
                    run { transfer(source, dir, move) }
                }) { Text(if (move) "Move here" else "Copy here") }
            }
        }
    }

    naming?.let { (_, old) ->
        var name by remember { mutableStateOf(old?.name ?: "") }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (old == null) "New folder" else "Rename") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    naming = null
                    run {
                        val target = child(old?.parentFile ?: dir, name)
                        check(old?.renameTo(target) ?: target.mkdir()) { "Couldn't save $name" }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } }
        )
    }
    deleting?.let { file ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${file.name}?") },
            text = { Text("This permanently deletes it" + if (file.isDirectory) " and everything inside." else ".") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    run { check(file.deleteRecursively()) { "Couldn't delete everything" } }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
