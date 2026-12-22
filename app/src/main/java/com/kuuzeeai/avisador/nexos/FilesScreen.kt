package com.kuuzeeai.avisador.nexos

import com.kuuzeeai.avisador.neu
import com.kuuzeeai.avisador.neuH
import com.kuuzeeai.avisador.LocalNeu

import com.kuuzeeai.avisador.NBoton as Button
import com.kuuzeeai.avisador.NBotonT as FilledTonalButton
import com.kuuzeeai.avisador.NIcono as FilledTonalIconButton
import com.kuuzeeai.avisador.NFabP as SmallFloatingActionButton
import com.kuuzeeai.avisador.NFabX as ExtendedFloatingActionButton

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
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
    Surface(onClick, modifier.height(128.dp).neu(RoundedCornerShape(32.dp)), shape = RoundedCornerShape(32.dp), color = tone.back(), contentColor = tone.front()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            ShapeIcon(icon, tone, MaterialShapes.Clover4Leaf.toShape())
            Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}


/** Abre la primera carpeta que exista de la lista y cae en la subcarpeta con el archivo más reciente (así no se ven solo carpetas). */
private const val BUSCAR = "for d in @@; do [ -d \"\$d\" ] && break; d=; done; [ -n \"\$d\" ] || exit 0; f=\$(find \"\$d\" -type f -not -path '*/.*' -printf '%T@ %h\\n' 2>/dev/null | sort -rn | head -1 | cut -d' ' -f2-); echo \"\${f:-\$d}\""

private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

/** Texto corto (nombre nuevo / carpeta nueva). */
@Composable
private fun Pregunta(titulo: String, inicial: String, ok: String, onOk: (String) -> Unit, onCerrar: () -> Unit) {
    var t by remember { mutableStateOf(inicial) }
    AlertDialog(
        shape = RoundedCornerShape(36.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = { OutlinedTextField(t, { t = it }, Modifier.neuH(RoundedCornerShape(20.dp)), singleLine = true, shape = RoundedCornerShape(20.dp)) },
        confirmButton = { TextButton({ if (t.isNotBlank()) onOk(t.trim().replace('/', '_')) }) { Text(ok) } },
        dismissButton = { TextButton(onCerrar) { Text("Cancelar") } },
    )
}

/** Explorador de carpetas del teléfono (hoja inferior con el estilo de la app) para elegir el destino. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Destino(inicio: String, titulo: String, accion: String, onElegir: (String) -> Unit, onCerrar: () -> Unit) {
    var ruta by remember { mutableStateOf(inicio) }
    var carpetas by remember { mutableStateOf(emptyList<String>()) }
    var error by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(true) }
    var nueva by remember { mutableStateOf(false) }
    var recarga by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    LaunchedEffect(ruta, recarga) {
        cargando = true
        withContext(Dispatchers.IO) { runCatching { Native.list(ruta) } }
            .onSuccess { t ->
                val l = t.split('\n')
                if (l[0] != ruta) { ruta = l[0]; return@onSuccess }
                carpetas = l.drop(1).map { it.split('\t', limit = 3) }.filter { it[0] == "d" }.map { it[2] }
                error = ""
            }
            .onFailure { error = it.message ?: "Error" }
        cargando = false
    }
    val hoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onCerrar, sheetState = hoja,
        shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp), containerColor = c.surface,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Row(Modifier.padding(start = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ShapeIcon(Icons.Filled.Folder, Blue, MaterialShapes.Cookie9Sided.toShape(), 56.dp)
                Column {
                    Text(titulo, style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(ruta, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                }
            }
            if (cargando) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
            if (error.isNotEmpty()) Text(error, color = c.error, modifier = Modifier.padding(bottom = 8.dp))
            val filas = (if (ruta != "/") listOf("..") else emptyList()) + carpetas
            if (!cargando && carpetas.isEmpty() && error.isEmpty()) Text("No hay carpetas aquí", color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(filas, key = { _, n -> "$ruta/$n" }) { i, n ->
                    val sube = n == ".."
                    val top = if (i == 0) 28.dp else 6.dp
                    val end = if (i == filas.lastIndex) 28.dp else 6.dp
                    Surface(
                        onClick = { ruta = if (sube) ruta.substringBeforeLast('/', "").ifEmpty { "/" } else "${ruta.trimEnd('/')}/$n" },
                        modifier = (if (i < 9) Modifier.aparece(i) else Modifier).fillMaxWidth(),
                        shape = RoundedCornerShape(top, top, end, end), color = c.surfaceContainer,
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (sube) ShapeIcon(Icons.Filled.ArrowUpward, Sand, MaterialShapes.Sunny.toShape(), 44.dp)
                            else ShapeIcon(Icons.Filled.Folder, Blue, MaterialShapes.Cookie9Sided.toShape(), 44.dp)
                            Text(
                                if (sube) "Subir una carpeta" else n, Modifier.padding(start = 14.dp),
                                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton({ nueva = true }, Modifier.height(56.dp), shape = CircleShape) {
                    Icon(Icons.Filled.CreateNewFolder, null); Spacer(Modifier.width(8.dp)); Text("Nueva")
                }
                Button({ onElegir(ruta) }, Modifier.weight(1f).height(56.dp), shape = CircleShape) {
                    Text(accion, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (nueva) Pregunta("Nueva carpeta", "", "Crear", { n ->
        nueva = false
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Native.exec("mkdir -p -- " + q("${ruta.trimEnd('/')}/$n")) } }
            recarga++
        }
    }, { nueva = false })
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(path: String, onPath: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(emptyList<Item>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var subir by remember { mutableStateOf(emptyList<Uri>()) }
    var destino by remember { mutableStateOf("") } // "copiar" | "mover" | "subir" | ""
    var borrar by remember { mutableStateOf(false) }
    var renombrar by remember { mutableStateOf(false) }
    var nueva by remember { mutableStateOf(false) }
    var visor by remember { mutableStateOf<java.io.File?>(null) }
    var coleccion by remember { mutableStateOf<String?>(null) }
    val pop = remember { Animatable(1f) }
    var profPrev by remember { mutableIntStateOf(path.count { it == '/' }) }
    LaunchedEffect(path) {
        val prof = path.count { it == '/' }
        pop.snapTo(if (prof >= profPrev) 0.9f else 1.08f) // entrar: crece; subir: se encoge
        profPrev = prof
        pop.animateTo(1f, spring(0.75f, 320f))
    }
    var visorRemoto by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { java.io.File(context.cacheDir, "ver").deleteRecursively() } }
    fun ruta(n: String) = "${path.trimEnd('/')}/$n"
    fun correr(texto: String, cmd: (String) -> String) {
        val lista = sel.toList()
        scope.launch {
            busy = true; message = texto
            val r = withContext(Dispatchers.IO) { runCatching { lista.forEach { Native.exec(cmd(ruta(it))) } } }
            message = r.fold({ "Listo" }, { it.message ?: "Error" })
            sel = emptySet(); busy = false; reload++
        }
    }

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
        subir = uris; destino = "subir"
    }
    fun enviar(dir: String) {
        val uris = subir
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    uris.forEachIndexed { i, uri ->
                        message = "Enviando ${i + 1} de ${uris.size}…"
                        val fd = context.contentResolver.openFileDescriptor(uri, "r")!!.detachFd()
                        Native.upload(fd, dir, displayName(context, uri))
                    }
                }
            }
            message = result.fold({ "Enviado a $dir" }, { it.message ?: "Error al enviar" })
            subir = emptyList(); busy = false; reload++
        }
    }

    /** Muestra un archivo del otro teléfono dentro de la app, sin guardarlo: baja a caché temporal y se borra al cerrar. */
    fun verRemoto(remoto: String, name: String) {
        scope.launch {
            busy = true; message = "Abriendo…"
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(context.cacheDir, "ver").apply { deleteRecursively(); mkdirs() }
                    val f = java.io.File(dir, name.replace('/', '_'))
                    val fd = android.os.ParcelFileDescriptor.open(
                        f, android.os.ParcelFileDescriptor.MODE_WRITE_ONLY or android.os.ParcelFileDescriptor.MODE_CREATE or android.os.ParcelFileDescriptor.MODE_TRUNCATE,
                    ).detachFd()
                    Native.download(remoto, fd)
                    f
                }
            }
            message = r.fold({ f -> visorRemoto = remoto; visor = f; "" }, { it.message ?: "Error al abrir" })
            busy = false
        }
    }
    fun ver(name: String) = verRemoto(ruta(name), name)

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
    fun atajo(vararg carpetas: String) {
        val base = path.trimEnd('/')
        scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) {
                runCatching { Native.exec(BUSCAR.replace("@@", carpetas.joinToString(" ") { q("$base/$it") })) }
            }
            busy = false
            val destino = r.getOrNull().orEmpty().lines().map { it.trim() }.lastOrNull { it.startsWith("/") }
            if (destino != null) onPath(destino) else message = "No encontré esa carpeta en este teléfono"
        }
    }
    BackHandler(enabled = sel.isNotEmpty()) { sel = emptySet() }
    BackHandler(enabled = sel.isEmpty() && !root && path != "/") { up() }
    val folderShape = MaterialShapes.Cookie9Sided.toShape()
    val fileShape = MaterialShapes.Sunny.toShape()

    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        LazyColumn(
            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = (1f - kotlin.math.abs(pop.value - 1f) * 4f).coerceIn(0.3f, 1f) },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item {
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!root) FilledTonalIconButton(::up) { Icon(Icons.Filled.ArrowUpward, "Subir carpeta") }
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
                        Shortcut("Cámara", Icons.Filled.PhotoCamera, Sand, Modifier.weight(1f)) { coleccion = "cam" }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Shortcut("Música", Icons.Filled.MusicNote, Purple, Modifier.weight(1f)) { coleccion = "mus" }
                        Shortcut("Imágenes", Icons.Filled.Image, Cyan, Modifier.weight(1f)) { coleccion = "img" }
                    }
                }
            }
            itemsIndexed(items, key = { _, it -> "$path/${it.name}" }) { i, item ->
                val top = if (i == 0) 28.dp else 6.dp
                val end = if (i == items.lastIndex) 28.dp else 6.dp
                val look = kind(item)
                val marcado = item.name in sel
                val crece by animateFloatAsState(if (marcado) 1.04f else 1f, spring(0.55f, 450f), label = "crece")
                Surface(
                    modifier = (if (i < 9) Modifier.aparece(i) else Modifier).fillMaxWidth().neu(RoundedCornerShape(top, top, end, end)).graphicsLayer { scaleX = crece; scaleY = crece }.combinedClickable(
                        enabled = !busy,
                        onLongClick = { sel = if (marcado) sel - item.name else sel + item.name },
                        onClick = {
                            message = ""
                            if (sel.isNotEmpty()) sel = if (marcado) sel - item.name else sel + item.name
                            else if (item.dir) go(item.name) else ver(item.name)
                        },
                    ),
                    shape = RoundedCornerShape(top, top, end, end),
                    color = if (marcado) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShapeIcon(look.icon, look.tone, if (item.dir) folderShape else fileShape)
                        Column(Modifier.padding(start = 16.dp).weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (item.dir) "Carpeta" else Formatter.formatShortFileSize(context, item.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (marcado) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = sel.isNotEmpty(),
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp),
            enter = androidx.compose.animation.slideInVertically { -it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut(),
        ) {
                        Surface(Modifier.neu(RoundedCornerShape(28.dp)), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = if (LocalNeu.current) 0.dp else 8.dp) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton({ sel = emptySet() }) { Icon(Icons.Filled.Close, "Cancelar") }
                                Text("${sel.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                val unico = sel.singleOrNull()?.let { n -> items.firstOrNull { it.name == n } }
                                if (unico != null && !unico.dir) IconButton({ pending = ruta(unico.name); saver.launch(unico.name) }) { Icon(Icons.Filled.Download, "Descargar") }
                                if (sel.size == 1) IconButton({ renombrar = true }) { Icon(Icons.Filled.Edit, "Renombrar") }
                                IconButton({ destino = "copiar" }) { Icon(Icons.Filled.ContentCopy, "Copiar") }
                                IconButton({ destino = "mover" }) { Icon(Icons.Filled.ContentCut, "Mover") }
                                IconButton({ borrar = true }) { Icon(Icons.Filled.Delete, "Eliminar") }
                            }
                        }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallFloatingActionButton({ if (!busy) nueva = true }) { Icon(Icons.Filled.CreateNewFolder, "Nueva carpeta") }
            ExtendedFloatingActionButton(
                onClick = { if (!busy) picker.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Filled.UploadFile, null) },
                text = { Text("Enviar") },
            )
        }
    }

    coleccion?.let { t ->
        ColeccionUi(t, if (path.startsWith("/")) "/storage/emulated/0" else "/storage/emulated/0", busy, { verRemoto(it, it.substringAfterLast('/')) }, { coleccion = null })
    }

    visor?.let { f ->
        Visor(f, visorRemoto, { pending = visorRemoto; saver.launch(f.name) }, { visor = null; java.io.File(context.cacheDir, "ver").deleteRecursively() })
    }

    if (destino.isNotEmpty()) {
        val (t, a) = when (destino) { "copiar" -> "Copiar a…" to "Copiar aquí"; "mover" -> "Mover a…" to "Mover aquí"; else -> "Enviar a…" to "Enviar aquí" }
        Destino(path, t, a, { d ->
            val modo = destino; destino = ""
            when (modo) {
                "subir" -> enviar(d)
                "copiar" -> correr("Copiando…") { "cp -rn -- ${q(it)} ${q(d.trimEnd('/') + "/")}" }
                else -> correr("Moviendo…") { "mv -n -- ${q(it)} ${q(d.trimEnd('/') + "/")}" }
            }
        }, { destino = ""; subir = emptyList() })
    }
    if (borrar) AlertDialog(
        shape = RoundedCornerShape(36.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = { borrar = false },
        title = { Text("¿Eliminar?") },
        text = { Text(if (sel.size == 1) "Se borrará ${sel.first()} para siempre." else "Se borrarán ${sel.size} elementos para siempre.") },
        confirmButton = { TextButton({ borrar = false; correr("Eliminando…") { "rm -rf -- ${q(it)}" } }) { Text("Eliminar") } },
        dismissButton = { TextButton({ borrar = false }) { Text("Cancelar") } },
    )
    if (renombrar) Pregunta("Renombrar", sel.firstOrNull() ?: "", "Guardar", { n ->
        renombrar = false
        correr("Renombrando…") { "mv -n -- ${q(it)} ${q(ruta(n))}" }
    }, { renombrar = false })
    if (nueva) Pregunta("Nueva carpeta", "", "Crear", { n ->
        nueva = false
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Native.exec("mkdir -p -- " + q(ruta(n))) } }
            reload++
        }
    }, { nueva = false })
}
