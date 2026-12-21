package com.kuuzeeai.avisador.nexos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import com.kuuzeeai.avisador.OrigenToque
import com.kuuzeeai.avisador.crecimiento
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val IMG = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
private val VID = setOf("mp4", "mkv", "webm", "mov", "3gp", "avi", "mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")
private val TXT = setOf(
    "txt", "md", "log", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "kts", "java", "py", "sh", "csv", "tsv", "yml", "yaml",
    "toml", "ini", "conf", "cfg", "properties", "gradle", "rs", "c", "h", "cpp", "sql", "srt", "gitignore", "env", "bashrc",
)

private enum class Tipo { IMG, VID, PDF, TXT, NADA }

private fun tipo(f: File): Tipo {
    val e = f.extension.lowercase()
    return when {
        e in IMG -> Tipo.IMG
        e in VID -> Tipo.VID
        e == "pdf" -> Tipo.PDF
        e in TXT -> Tipo.TXT
        e.isEmpty() || f.length() < 512_000 -> if (parecePlano(f)) Tipo.TXT else Tipo.NADA
        else -> Tipo.NADA
    }
}

/** Sin bytes nulos en el arranque = texto. */
private fun parecePlano(f: File): Boolean = runCatching {
    f.inputStream().use { i -> val b = ByteArray(4096); val n = i.read(b); n > 0 && (0 until n).none { b[it] == 0.toByte() } }
}.getOrDefault(false)

/** Visor dentro de la app para un archivo bajado a caché temporal; al cerrar, FilesScreen lo borra. */
@Composable
fun Visor(f: File, alGuardar: () -> Unit, alCerrar: () -> Unit) {
    // Crece desde donde tocaste al abrirse y se encoge al cerrarse.
    val p = remember { Animatable(0f) }
    val origen = remember { OrigenToque.ultimo }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { p.animateTo(1f, spring(0.85f, 320f)) }
    val cerrar: () -> Unit = { scope.launch { p.animateTo(0f, tween(220)); alCerrar() } }
    BackHandler(onBack = cerrar)
    val t = remember(f) { tipo(f) }
    Surface(Modifier.fillMaxSize().crecimiento({ p.value }, { origen }), color = Color.Black) {
        Box(Modifier.fillMaxSize()) {
            when (t) {
                Tipo.IMG -> VisorImagen(f)
                Tipo.VID -> VisorVideo(f)
                Tipo.PDF -> VisorPdf(f)
                Tipo.TXT -> VisorTexto(f)
                Tipo.NADA -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("No se puede ver este tipo de archivo aquí", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Button(alGuardar) { Text("Guardar") }
                }
            }
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(cerrar) { Icon(Icons.Filled.Close, "Cerrar", tint = Color.White) }
                Text(f.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                IconButton(alGuardar) { Icon(Icons.Filled.Download, "Guardar", tint = Color.White) }
            }
        }
    }
}

private fun cargar(f: File, max: Int): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    var s = 1
    while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
    return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
}

@Composable
private fun VisorImagen(f: File) {
    var bmp by remember(f) { mutableStateOf<Bitmap?>(null) }
    var fallo by remember(f) { mutableStateOf(false) }
    LaunchedEffect(f) {
        val b = withContext(Dispatchers.IO) { runCatching { cargar(f, 2048) }.getOrNull() }
        bmp = b; fallo = b == null
    }
    var esc by remember(f) { mutableFloatStateOf(1f) }
    var off by remember(f) { mutableStateOf(Offset.Zero) }
    val b = bmp
    if (b == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            if (fallo) Text("No se pudo abrir la imagen", color = Color.White) else CircularProgressIndicator()
        }
    } else {
        Image(
            b.asImageBitmap(), null,
            Modifier.fillMaxSize()
                .pointerInput(f) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        esc = (esc * zoom).coerceIn(1f, 8f)
                        off = if (esc == 1f) Offset.Zero else off + pan
                    }
                }
                .graphicsLayer { scaleX = esc; scaleY = esc; translationX = off.x; translationY = off.y },
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun VisorVideo(f: File) {
    AndroidView(
        factory = { ctx ->
            val marco = FrameLayout(ctx)
            val vv = VideoView(ctx)
            val mc = MediaController(ctx)
            mc.setAnchorView(vv)
            vv.setMediaController(mc)
            vv.setVideoPath(f.path)
            vv.setOnPreparedListener { vv.start() }
            marco.addView(vv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
            marco.tag = Pair(vv, mc)
            marco
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = {
            @Suppress("UNCHECKED_CAST")
            val p = it.tag as? Pair<VideoView, MediaController>
            p?.second?.hide(); p?.first?.stopPlayback()
        },
    )
}

@Composable
private fun VisorPdf(f: File) {
    val paginas = remember(f) { mutableStateListOf<Bitmap>() }
    var fallo by remember(f) { mutableStateOf(false) }
    LaunchedEffect(f) {
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val r = PdfRenderer(pfd)
                    try {
                        for (i in 0 until minOf(r.pageCount, 80)) {
                            val p = r.openPage(i)
                            try {
                                val w = 1080
                                val h = (w.toLong() * p.height / p.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                b.eraseColor(android.graphics.Color.WHITE)
                                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                withContext(Dispatchers.Main) { paginas.add(b) }
                            } finally { p.close() }
                        }
                    } finally { r.close() }
                }
            }.onFailure { fallo = true }
        }
    }
    if (fallo && paginas.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("No se pudo abrir el PDF", color = Color.White) }
    else LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 64.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(paginas) { _, b ->
            Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().background(Color.White), contentScale = ContentScale.FillWidth)
        }
    }
}

@Composable
private fun VisorTexto(f: File) {
    var lineas by remember(f) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(f) {
        lineas = withContext(Dispatchers.IO) {
            runCatching {
                f.bufferedReader().use { r ->
                    val cb = CharArray(400_000)
                    val n = r.read(cb)
                    val l = if (n <= 0) emptyList() else String(cb, 0, n).lines().take(8000)
                    if (n == cb.size) l + "… (se muestra solo el inicio del archivo)" else l
                }
            }.getOrDefault(listOf("No se pudo leer el archivo"))
        }
    }
    val l = lineas
    if (l == null) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 64.dp, bottom = 16.dp)) {
        items(l) { Text(it.ifEmpty { " " }, color = Color(0xFFE6E6E6), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp) }
    }
}
