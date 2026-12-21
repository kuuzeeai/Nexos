package com.kuuzeeai.avisador.nexos

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Item(val dir: Boolean, val size: Long, val name: String)

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }?.replace('/', '_') ?: "archivo"

private data class Kind(val icon: ImageVector, val tone: Tone)

private fun kind(item: Item): Kind {
    if (item.dir) return Kind(Icons.Filled.Folder, Blue)
    return when (item.name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "heic" -> Kind(Icons.Filled.Image, Green)
        "mp4", "mkv", "avi", "webm", "mov" -> Kind(Icons.Filled.Movie, Pink)
        "mp3", "m4a", "flac", "ogg", "opus", "wav" -> Kind(Icons.Filled.MusicNote, Purple)
        "zip", "rar", "7z", "tar", "gz", "xz" -> Kind(Icons.Filled.FolderZip, Sand)
        "apk" -> Kind(Icons.Filled.Android, Green)
        else -> Kind(Icons.AutoMirrored.Filled.InsertDriveFile, Cyan)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Shortcut(label: String, icon: ImageVector, tone: Tone, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick, modifier.height(128.dp), shape = RoundedCornerShape(32.dp), color = tone.back(), contentColor = tone.front()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            ShapeIcon(icon, tone, MaterialShapes.Clover4Leaf.toShape())
            Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FilesScreen(path: String, onPath: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(emptyList<Item>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf("") }

    LaunchedEffect(path, reload) {
        busy = true
        withContext(Dispatchers.IO) { runCatching { Native.list(path) } }
            .onSuccess { text ->
                val lines = text.split('\n')
                items = lines.drop(1).map { it.split('\t', limit = 3) }
                    .map { Item(it[0] == "d", it[1].toLong(), it[2]) }
                if (lines[0] != path) onPath(lines[0])
            }
            .onFailure {
                // Sin termux-setup-storage no existe storage/shared: se abre el HOME.
                if (path == "storage/shared") onPath(".") else message = it.message ?: "Error"
            }
        busy = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    uris.forEachIndexed { i, uri ->
                        message = "Enviando ${i + 1} de ${uris.size}…"
                        val fd = context.contentResolver.openFileDescriptor(uri, "r")!!.detachFd()
                        Native.upload(fd, path, displayName(context, uri))
                    }
                }
            }
            message = result.fold({ "Enviado" }, { it.message ?: "Error al enviar" })
            busy = false
            reload++
        }
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            message = "Descargando…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fd = context.contentResolver.openFileDescriptor(uri, "wt")!!.detachFd()
                    Native.download(pending, fd)
                }
            }
            message = result.fold({ "Descargado" }, { it.message ?: "Error al descargar" })
            busy = false
        }
    }

    val root = path == "/storage/emulated/0" || path.endsWith("storage/shared")
    fun up() = onPath(path.substringBeforeLast('/', "").ifEmpty { "/" })
    fun go(folder: String) = onPath("${path.trimEnd('/')}/$folder")
    BackHandler(enabled = !root && path != "/") { up() }
    val folderShape = MaterialShapes.Cookie9Sided.toShape()
    val fileShape = MaterialShapes.Sunny.toShape()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item {
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!root) {
                        FilledTonalIconButton(::up) { Icon(Icons.Filled.ArrowUpward, "Subir carpeta") }
                    }
                    Text(
                        if (root) "Archivos" else path.substringAfterLast('/').ifEmpty { "/" },
                        style = MaterialTheme.typography.displayMedium,
                    )
                    Text(path, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                    if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    if (message.isNotEmpty()) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(message, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                }
            }
            if (root) item {
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Shortcut("Descargas", Icons.Filled.Download, Blue, Modifier.weight(1f)) { go("Download") }
                        Shortcut("Cámara", Icons.Filled.PhotoCamera, Sand, Modifier.weight(1f)) { go("DCIM") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Shortcut("Música", Icons.Filled.MusicNote, Purple, Modifier.weight(1f)) { go("Music") }
                        Shortcut("Imágenes", Icons.Filled.Image, Cyan, Modifier.weight(1f)) { go("Pictures") }
                    }
                }
            }
            itemsIndexed(items, key = { _, it -> "$path/${it.name}" }) { i, item ->
                val top = if (i == 0) 28.dp else 6.dp
                val end = if (i == items.lastIndex) 28.dp else 6.dp
                val look = kind(item)
                Surface(
                    onClick = {
                        message = ""
                        if (item.dir) go(item.name) else {
                            pending = "${path.trimEnd('/')}/${item.name}"
                            saver.launch(item.name)
                        }
                    },
                    enabled = !busy,
                    modifier = (if (i < 9) Modifier.aparece(i) else Modifier).fillMaxWidth(),
                    shape = RoundedCornerShape(top, top, end, end),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShapeIcon(look.icon, look.tone, if (item.dir) folderShape else fileShape)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (item.dir) "Carpeta" else Formatter.formatShortFileSize(context, item.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (!busy) picker.launch(arrayOf("*/*")) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 100.dp),
            icon = { Icon(Icons.Filled.UploadFile, null) },
            text = { Text("Enviar") },
        )
    }
}
