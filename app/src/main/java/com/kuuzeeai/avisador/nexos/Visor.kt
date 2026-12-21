package com.kuuzeeai.avisador.nexos

import com.kuuzeeai.avisador.neu

import com.kuuzeeai.avisador.NBotonT as FilledTonalButton
import com.kuuzeeai.avisador.NIcono as FilledTonalIconButton

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.text.format.Formatter
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kuuzeeai.avisador.OrigenToque
import com.kuuzeeai.avisador.crecimiento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

private fun hms(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

/** Estado del video, compartido entre la imagen y la barra de abajo. */
private class Reproductor {
    var vv: VideoView? = null
    var mp: MediaPlayer? = null
    var reproduciendo by mutableStateOf(false)
    var posicion by mutableIntStateOf(0)
    var duracion by mutableIntStateOf(0)
    var silencio by mutableStateOf(false)
    var arrastrando by mutableStateOf(false)

    fun alternar() {
        val v = vv ?: return
        if (v.isPlaying) { v.pause(); reproduciendo = false } else {
            if (duracion > 0 && v.currentPosition >= duracion - 300) v.seekTo(0)
            v.start(); reproduciendo = true
        }
    }
    fun saltar(delta: Int) {
        val v = vv ?: return
        val n = (v.currentPosition + delta).coerceIn(0, maxOf(duracion, 0))
        v.seekTo(n); posicion = n
    }
    fun silenciar() {
        silencio = !silencio
        val vol = if (silencio) 0f else 1f
        runCatching { mp?.setVolume(vol, vol) }
    }
}

/**
 * Visor al estilo de Gallery: fondo negro, toque para mostrar u ocultar controles,
 * botón atrás tonal arriba, píldora de acciones abajo y línea fina de progreso en video.
 * El archivo está en caché temporal y se borra al cerrar.
 */
@Composable
fun Visor(f: File, remoto: String, alGuardar: () -> Unit, alCerrar: () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(com.kuuzeeai.avisador.LocalNeu provides false) { VisorBase(f, remoto, alGuardar, alCerrar) }
}

@Composable
private fun VisorBase(f: File, remoto: String, alGuardar: () -> Unit, alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    // Crece desde donde tocaste al abrirse y se encoge al cerrarse.
    val p = remember { Animatable(0f) }
    val origen = remember { OrigenToque.ultimo }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { p.animateTo(1f, spring(0.85f, 320f)) }
    val cerrar: () -> Unit = { scope.launch { p.animateTo(0f, tween(220)); alCerrar() } }
    BackHandler(onBack = cerrar)
    DisposableEffect(Unit) { Sesion.visor = true; onDispose { Sesion.visor = false } }

    val t = remember(f) { tipo(f) }
    val rep = remember(f) { Reproductor() }
    var controles by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf(false) }
    var indicador by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(indicador) { if (indicador != null) { delay(800); indicador = null } }
    val alTocar = { controles = !controles }

    Box(Modifier.fillMaxSize().crecimiento({ p.value }, { origen }).background(Color.Black)) {
        when (t) {
            Tipo.IMG -> VisorImagen(f, alTocar)
            Tipo.VID -> VisorVideo(f, rep, alTocar) { indicador = it }
            Tipo.PDF -> VisorPdf(f, alTocar)
            Tipo.TXT -> VisorTexto(f, alTocar)
            Tipo.NADA -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No se puede ver este tipo de archivo aquí", color = Color.White, style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(alGuardar) { Text("Guardar") }
            }
        }

        // Aviso al saltar con doble toque
        indicador?.let { txt ->
            Text(
                txt, color = Color.White, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 88.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }

        // Arriba: atrás y nombre
        AnimatedVisibility(
            visible = controles, modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = cerrar, modifier = Modifier.size(56.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
                Spacer(Modifier.width(12.dp))
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(f.name, Modifier.padding(horizontal = 20.dp, vertical = 14.dp).widthIn(max = 240.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                }
            }
        }

        // Abajo: línea de progreso (video) y píldora de acciones
        AnimatedVisibility(
            visible = controles, modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it },
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (t == Tipo.VID && rep.duracion > 0) {
                    BarraVideo(
                        progreso = rep.posicion.toFloat() / rep.duracion,
                        alMover = { fr -> rep.arrastrando = true; rep.posicion = (fr * rep.duracion).toInt() },
                        alSoltar = { fr -> rep.vv?.seekTo((fr * rep.duracion).toInt()); rep.arrastrando = false },
                    )
                }
                Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).neu(RoundedCornerShape(36.dp))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        if (t == Tipo.VID) {
                            IconButton({ rep.alternar() }, Modifier.size(40.dp)) {
                                Icon(if (rep.reproduciendo) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (rep.reproduciendo) "Pausar" else "Reproducir")
                            }
                            Text("${hms(rep.posicion)} / ${hms(rep.duracion)}", style = MaterialTheme.typography.labelMedium)
                            IconButton({ rep.silenciar() }, Modifier.size(40.dp)) {
                                Icon(if (rep.silencio) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, "Volumen")
                            }
                        }
                        IconButton(alGuardar, Modifier.size(40.dp)) { Icon(Icons.Filled.Download, "Guardar") }
                        IconButton({ info = true }, Modifier.size(40.dp)) { Icon(Icons.Filled.Info, "Información") }
                    }
                }
            }
        }
    }

    if (info) AlertDialog(
        onDismissRequest = { info = false },
        shape = RoundedCornerShape(36.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Información") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(f.name, style = MaterialTheme.typography.titleSmall)
                Text("Tamaño: " + Formatter.formatShortFileSize(ctx, f.length()))
                Text("Tipo: " + f.extension.uppercase().ifEmpty { "sin extensión" })
                if (t == Tipo.VID && rep.duracion > 0) Text("Duración: " + hms(rep.duracion))
                Text("Ruta en el teléfono: $remoto", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ info = false }) { Text("Cerrar") } },
    )
}

/** Línea fina de progreso del video: toque o arrastre para adelantar o atrasar. Igual a la de Gallery. */
@Composable
private fun BarraVideo(progreso: Float, alMover: (Float) -> Unit, alSoltar: (Float) -> Unit) {
    val mover by rememberUpdatedState(alMover)
    val soltar by rememberUpdatedState(alSoltar)
    var activa by remember { mutableStateOf(false) }
    val grosor by animateDpAsState(if (activa) 6.dp else 3.dp, label = "grosorBarra")
    val pr by animateFloatAsState(
        progreso.coerceIn(0f, 1f),
        animationSpec = if (activa) snap() else tween(250, easing = LinearEasing),
        label = "progresoBarra",
    )
    Box(
        Modifier.fillMaxWidth().height(44.dp).pointerInput(Unit) {
            awaitEachGesture {
                val abajo = awaitFirstDown(requireUnconsumed = false)
                abajo.consume()
                activa = true
                val margen = 20.dp.toPx()
                val ancho = (size.width.toFloat() - 2 * margen).coerceAtLeast(1f)
                var fr = ((abajo.position.x - margen) / ancho).coerceIn(0f, 1f)
                mover(fr)
                try {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                        if (!c.pressed) break
                        fr = ((c.position.x - margen) / ancho).coerceIn(0f, 1f)
                        mover(fr)
                        c.consume()
                    }
                } finally {
                    activa = false
                    soltar(fr)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(grosor).background(Color.White.copy(alpha = 0.3f)))
            Box(Modifier.fillMaxWidth(pr).height(grosor).background(MaterialTheme.colorScheme.primary))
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
private fun VisorImagen(f: File, alTocar: () -> Unit) {
    var bmp by remember(f) { mutableStateOf<Bitmap?>(null) }
    var fallo by remember(f) { mutableStateOf(false) }
    LaunchedEffect(f) {
        val b = withContext(Dispatchers.IO) { runCatching { cargar(f, 2048) }.getOrNull() }
        bmp = b; fallo = b == null
    }
    var esc by remember(f) { mutableFloatStateOf(1f) }
    var off by remember(f) { mutableStateOf(Offset.Zero) }
    val ea by animateFloatAsState(esc, spring(0.85f, 500f), label = "zoom")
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
                    detectTapGestures(
                        onTap = { alTocar() },
                        onDoubleTap = { if (esc > 1.01f) { esc = 1f; off = Offset.Zero } else esc = 2.5f },
                    )
                }
                .pointerInput(f) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        esc = (esc * zoom).coerceIn(1f, 8f)
                        val mx = size.width * (esc - 1f) / 2f
                        val my = size.height * (esc - 1f) / 2f
                        off = if (esc <= 1f) Offset.Zero else Offset((off.x + pan.x).coerceIn(-mx, mx), (off.y + pan.y).coerceIn(-my, my))
                    }
                }
                .graphicsLayer { scaleX = ea; scaleY = ea; translationX = off.x; translationY = off.y },
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun VisorVideo(f: File, rep: Reproductor, alTocar: () -> Unit, indicar: (String) -> Unit) {
    LaunchedEffect(f) {
        while (true) {
            delay(250)
            val v = rep.vv
            if (v != null && !rep.arrastrando) runCatching { rep.posicion = v.currentPosition; rep.reproduciendo = v.isPlaying }
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val marco = FrameLayout(ctx)
                val vv = VideoView(ctx)
                vv.setVideoPath(f.path)
                vv.setOnPreparedListener { mp ->
                    rep.mp = mp; rep.duracion = mp.duration
                    val vol = if (rep.silencio) 0f else 1f
                    mp.setVolume(vol, vol)
                    vv.start(); rep.reproduciendo = true
                }
                vv.setOnCompletionListener { rep.reproduciendo = false }
                marco.addView(vv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                rep.vv = vv
                marco
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { rep.vv?.stopPlayback(); rep.vv = null; rep.mp = null },
        )
        // Capa de gestos: un toque muestra u oculta controles; doble toque salta 10 s.
        Box(
            Modifier.fillMaxSize().pointerInput(f) {
                detectTapGestures(
                    onTap = { alTocar() },
                    onDoubleTap = { o ->
                        val izq = o.x < size.width / 2f
                        rep.saltar(if (izq) -10_000 else 10_000)
                        indicar(if (izq) "‹‹ 10 s" else "10 s ››")
                    },
                )
            }
        )
    }
}

@Composable
private fun VisorPdf(f: File, alTocar: () -> Unit) {
    val paginas = remember(f) { mutableStateListOf<Bitmap>() }
    var fallo by remember(f) { mutableStateOf(false) }
    LaunchedEffect(f) {
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val r = PdfRenderer(pfd)
                    try {
                        for (i in 0 until minOf(r.pageCount, 80)) {
                            val pg = r.openPage(i)
                            try {
                                val w = 1080
                                val h = (w.toLong() * pg.height / pg.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                b.eraseColor(android.graphics.Color.WHITE)
                                pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                withContext(Dispatchers.Main) { paginas.add(b) }
                            } finally { pg.close() }
                        }
                    } finally { r.close() }
                }
            }.onFailure { fallo = true }
        }
    }
    if (fallo && paginas.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("No se pudo abrir el PDF", color = Color.White) }
    else LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().pointerInput(f) { detectTapGestures(onTap = { alTocar() }) },
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 84.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(paginas) { _, b ->
            Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White), contentScale = ContentScale.FillWidth)
        }
    }
}

@Composable
private fun VisorTexto(f: File, alTocar: () -> Unit) {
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
    else LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().pointerInput(f) { detectTapGestures(onTap = { alTocar() }) },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 120.dp),
    ) {
        items(l) { Text(it.ifEmpty { " " }, color = Color(0xFFE6E6E6), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp) }
    }
}
