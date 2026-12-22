package com.kuuzeeai.avisador.nexos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kuuzeeai.avisador.NIcono
import com.kuuzeeai.avisador.neu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

private val IMG = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp")
private val VIDEO = listOf("mp4", "mkv", "webm", "mov", "3gp", "avi")
private val AUDIO = listOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")
private const val CAMARA = "\\( -path '*/DCIM/*' -o -path '*/Camera/*' \\)"

private data class Archivo(val ruta: String, val tam: Long)

private fun comillas(s: String) = "'" + s.replace("'", "'\\''") + "'"

/** Todos los archivos de esos tipos en el otro teléfono, del más nuevo al más viejo (sin carpetas ocultas ni Android/). */
private fun buscar(base: String, exts: List<String>, filtro: String = ""): List<Archivo> {
    val nombres = exts.joinToString(" -o ") { "-iname '*.$it'" }
    val cmd = "find ${comillas(base)} -type f -not -path '*/.*' -not -path '*/Android/*' $filtro \\( $nombres \\) " +
        "-printf '%T@\\t%s\\t%p\\n' 2>/dev/null | sort -rn | head -800"
    return Native.exec(cmd).lines().mapNotNull { l ->
        val p = l.split('\t', limit = 3)
        if (p.size == 3 && p[2].startsWith("/")) Archivo(p[2], p[1].toLongOrNull() ?: 0L) else null
    }
}

private fun tamano(b: Long) = when {
    b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.1f MB".format(b / 1e6)
    b >= 1_000 -> "%.0f kB".format(b / 1e3)
    else -> "$b B"
}

/** Pantalla de colección: "Imágenes", "Cámara" o "Música" con todo lo que hay en el teléfono, como una galería. */
@Composable
fun ColeccionUi(tipo: String, base: String, ocupado: Boolean, alAbrir: (String) -> Unit, alCerrar: () -> Unit) {
    var lista by remember { mutableStateOf<List<Archivo>?>(null) }
    var error by remember { mutableStateOf("") }
    BackHandler(onBack = alCerrar)
    LaunchedEffect(tipo) {
        withContext(Dispatchers.IO) {
            runCatching {
                when (tipo) {
                    "mus" -> buscar(base, AUDIO)
                    "cam" -> buscar(base, IMG + VIDEO, CAMARA).ifEmpty { buscar(base, IMG + VIDEO) }
                    else -> buscar(base, IMG)
                }
            }
        }.onSuccess { lista = it }.onFailure { error = it.message ?: "Error"; lista = emptyList() }
    }
    val c = MaterialTheme.colorScheme
    val titulo = when (tipo) { "mus" -> "Música"; "cam" -> "Cámara"; else -> "Imágenes" }
    Surface(Modifier.fillMaxSize(), color = c.background) {
        Column(Modifier.statusBarsPadding()) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NIcono(alCerrar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                Text(titulo, style = MaterialTheme.typography.displayMedium)
                Text(
                    lista?.let { if (it.isEmpty()) "" else "${it.size} archivos" } ?: "Buscando…",
                    color = c.onSurfaceVariant,
                )
            }
            if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            val l = lista
            when {
                l == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                l.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(error.ifEmpty { "No encontré archivos" }, color = c.onSurfaceVariant)
                }
                tipo == "mus" -> LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(l, key = { it.ruta }) { a ->
                        val forma = RoundedCornerShape(24.dp)
                        Surface({ alAbrir(a.ruta) }, Modifier.fillMaxWidth().neu(forma), shape = forma, color = c.surfaceContainerHigh) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Box(Modifier.size(44.dp).background(c.primary.copy(alpha = 0.12f), CircleShape), Alignment.Center) {
                                    Icon(Icons.Filled.MusicNote, null, tint = c.primary)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(a.ruta.substringAfterLast('/').substringBeforeLast('.'), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        a.ruta.substringBeforeLast('/').substringAfterLast('/') + " · " + tamano(a.tam),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
                else -> LazyVerticalGrid(
                    GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(l, key = { it.ruta }) { a ->
                        val forma = RoundedCornerShape(20.dp)
                        Surface({ alAbrir(a.ruta) }, Modifier.aspectRatio(1f).neu(forma), shape = forma, color = c.surfaceContainerHigh) {
                            Mini(a, Modifier.fillMaxSize().clip(forma))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Mini(a: Archivo, modifier: Modifier) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val esVideo = a.ruta.substringAfterLast('.', "").lowercase() in VIDEO
    var bmp by remember(a.ruta) { mutableStateOf<ImageBitmap?>(null) }
    var fallo by remember(a.ruta) { mutableStateOf(esVideo) }
    LaunchedEffect(a.ruta) {
        if (esVideo) return@LaunchedEffect
        val b = runCatching { miniatura(ctx, a.ruta) }.getOrNull()
        if (b != null) bmp = b.asImageBitmap() else fallo = true
    }
    Box(modifier, Alignment.Center) {
        val m = bmp
        if (m != null) Image(m, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (fallo) Icon(if (esVideo) Icons.Filled.Movie else Icons.Filled.Image, null, tint = c.onSurfaceVariant)
        else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        if (esVideo) Icon(Icons.Filled.Movie, null, Modifier.align(Alignment.BottomStart).padding(6.dp).size(16.dp), tint = c.onSurfaceVariant)
    }
}

/** Una descarga a la vez; las miniaturas ya vistas salen de la caché y no vuelven a bajar. */
private val candado = Semaphore(1)

private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

private suspend fun miniatura(ctx: Context, remoto: String): Bitmap? {
    val dir = File(ctx.cacheDir, "mini").apply { mkdirs() }
    val h = md5(remoto)
    val cache = File(dir, "$h.jpg")
    if (cache.exists()) return withContext(Dispatchers.IO) { BitmapFactory.decodeFile(cache.path) }
    return candado.withPermit {
        withContext(Dispatchers.IO) {
            if (cache.exists()) return@withContext BitmapFactory.decodeFile(cache.path)
            val tmp = File(dir, "$h.tmp")
            try {
                val fd = ParcelFileDescriptor.open(
                    tmp, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
                ).detachFd()
                Native.download(remoto, fd)
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, o)
                var s = 1
                while (o.outWidth / (s * 2) >= 360 && o.outHeight / (s * 2) >= 360) s *= 2
                val b = BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inSampleSize = s })
                    ?: return@withContext null
                cache.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 78, it) }
                b
            } finally {
                tmp.delete()
            }
        }
    }
}
