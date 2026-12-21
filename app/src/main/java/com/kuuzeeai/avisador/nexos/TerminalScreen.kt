package com.kuuzeeai.avisador.nexos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val keyStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
private val url = Regex("""https?://[^\s'"<>]+""")
private val filler = " ".repeat(100)
private fun blank() = TextFieldValue(filler, TextRange(filler.length))

/** Convierte los tramos "fg,bg,negrita,texto" del núcleo en texto con colores. */
private fun paint(lines: List<String>): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { i, line ->
        if (i > 0) append('\n')
        line.split('\u0001').forEach { run ->
            val p = run.split(',', limit = 4)
            if (p.size == 4) {
                val fg = p[0].toLong()
                val bg = p[1].toLong()
                withStyle(
                    SpanStyle(
                        color = if (fg < 0) Color.White else Color(0xFF000000 or fg),
                        background = if (bg < 0) Color.Unspecified else Color(0xFF000000 or bg),
                        fontWeight = if (p[2] == "1") FontWeight.Bold else null,
                    ),
                ) { append(p[3]) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TerminalScreen(modifier: Modifier) {
    val context = LocalContext.current
    val size = Opciones.letra
    val style = keyStyle.copy(fontSize = size.sp, lineHeight = (size * 4 / 3).sp)
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf<String?>(null) }
    var current by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(1) }
    var bracketed by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var frame by remember { mutableStateOf("") }
    var field by remember { mutableStateOf(blank()) }
    var scroll by remember { mutableIntStateOf(0) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var appCursor by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var anchor by remember { mutableIntStateOf(-1) }
    var head by remember { mutableIntStateOf(-1) }
    val outbox = remember { Channel<String>(Channel.UNLIMITED) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Un solo consumidor para que las teclas lleguen en orden.
    LaunchedEffect(Unit) {
        for (text in outbox) withContext(Dispatchers.IO) { runCatching { Native.send(text.toByteArray()) } }
    }
    LaunchedEffect(scroll) {
        while (true) {
            val result = withContext(Dispatchers.IO) { runCatching { Native.screen(scroll) } }
            // Con texto seleccionado la pantalla se congela.
            if (anchor < 0) frame = result.getOrElse { "0\t0\n-1,-1,0,${it.message}. Reconectando…" }
            val info = frame.substringBefore('\n').split('\t')
            appCursor = info.getOrNull(1) == "1"
            bracketed = info.getOrNull(2) == "1"
            current = info.getOrNull(3)?.toIntOrNull() ?: current
            count = info.getOrNull(4)?.toIntOrNull() ?: count
            val real = info[0].toIntOrNull() ?: 0
            if (real < scroll) scroll = real
            delay(80)
        }
    }

    fun send(text: String) {
        var out = text
        if (ctrl && out.isNotEmpty()) out = (out[0].uppercaseChar().code and 0x1f).toChar() + out.drop(1)
        if (alt) out = "\u001b$out"
        ctrl = false
        alt = false
        scroll = 0
        outbox.trySend(out)
    }

    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2.dp)) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val charWidth = remember(density, size) { measurer.measure("M".repeat(100), style).size.width / 100f }
            val lineHeight = with(density) { style.lineHeight.toPx() }
            val cols = (constraints.maxWidth / charWidth).toInt().coerceIn(10, 300)
            val rows = (constraints.maxHeight / lineHeight).toInt().coerceIn(4, 200)
            LaunchedEffect(cols, rows) { Tamano.cols = cols; Tamano.rows = rows; withContext(Dispatchers.IO) { runCatching { Native.resize(cols, rows) } } }

            val lines = remember(frame) { frame.split('\n').drop(1) }
            val plain = remember(lines) { lines.joinToString("\n") { line -> line.split('\u0001').joinToString("") { it.split(',', limit = 4).getOrElse(3) { "" } } } }
            val painted = remember(lines) { paint(lines) }
            val from = minOf(anchor, head).coerceIn(0, plain.length)
            val to = (maxOf(anchor, head) + 1).coerceIn(0, plain.length)
            val text = if (anchor < 0) painted else buildAnnotatedString {
                append(painted)
                addStyle(SpanStyle(color = Color.White, background = Color(0xFF3D6DB5)), from.coerceAtMost(painted.length), to.coerceAtMost(painted.length))
            }
            val latest by rememberUpdatedState(plain)

            // Posición del texto bajo el dedo.
            fun at(p: Offset): Int {
                val rowsText = latest.split('\n')
                val row = (p.y / lineHeight).toInt().coerceIn(0, rowsText.lastIndex)
                val start = rowsText.take(row).sumOf { it.length + 1 }
                return start + (p.x / charWidth).toInt().coerceIn(0, maxOf(0, rowsText[row].length - 1))
            }
            Text(
                text,
                Modifier.fillMaxSize()
                    .draggable(
                        rememberDraggableState { dy ->
                            drag += dy
                            anchor = -1
                            val lines = (drag / lineHeight).toInt()
                            if (lines != 0) {
                                scroll = (scroll + lines).coerceAtLeast(0)
                                drag -= lines * lineHeight
                            }
                        },
                        Orientation.Vertical,
                    )
                    .transformable(
                        rememberTransformableState { change, _, _ ->
                            zoom *= change
                            if (zoom > 1.1f || zoom < 0.9f) {
                                Opciones.letra(context, Opciones.letra + if (zoom > 1f) 1 else -1)
                                zoom = 1f
                            }
                        },
                        canPan = { false },
                    )
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (anchor >= 0) anchor = -1 else {
                                focus.requestFocus()
                                keyboard?.show()
                            }
                        }
                    }
                    // Mantener pulsado marca la palabra; arrastrar amplía la selección.
                    .pointerInput(charWidth, lineHeight) {
                        var first = 0
                        var last = 0
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p ->
                                val i = at(p)
                                val t = latest
                                first = i
                                last = i
                                while (first > 0 && !t[first - 1].isWhitespace()) first--
                                while (last < t.lastIndex && !t[last + 1].isWhitespace()) last++
                                anchor = first
                                head = last
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val i = at(change.position)
                                if (i < first) { anchor = last; head = i } else { anchor = first; head = maxOf(i, last) }
                            },
                        )
                    },
                style = style,
                softWrap = false,
            )
            if (anchor >= 0) {
                // Asas como en Termux: arrastra cada extremo para ajustar la selección.
                val filas = plain.split('\n')
                fun punto(i: Int, fin: Boolean): Offset {
                    var resto = i
                    var r = 0
                    while (r < filas.lastIndex && resto > filas[r].length) { resto -= filas[r].length + 1; r++ }
                    return Offset((resto + if (fin) 1 else 0) * charWidth, (r + 1) * lineHeight)
                }
                val fin = to - 1
                Asa(punto(from, false)) { p ->
                    anchor = at(Offset(p.x + charWidth / 2, p.y - lineHeight / 2)).coerceAtMost(fin).also { head = fin }
                }
                Asa(punto(fin, true)) { p ->
                    head = at(Offset(p.x - charWidth / 2, p.y - lineHeight / 2)).coerceAtLeast(from).also { anchor = from }
                }
            }
            if (anchor >= 0) {
                Surface(Modifier.align(Alignment.TopCenter).padding(4.dp), shape = CircleShape, shadowElevation = 6.dp) {
                    Row(Modifier.padding(horizontal = 4.dp)) {
                        TextButton({
                            val picked = plain.substring(from, to).split('\n').joinToString("\n") { it.trimEnd() }
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Nexos", picked))
                            anchor = -1
                        }) { Text("Copiar") }
                        TextButton({
                            anchor = -1
                            val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                            val pasted = clip?.getItemAt(0)?.coerceToText(context)?.toString()?.replace("\r\n", "\r")?.replace('\n', '\r')
                            if (!pasted.isNullOrEmpty()) outbox.trySend(if (bracketed) "\u001b[200~$pasted\u001b[201~" else pasted)
                        }) { Text("Pegar") }
                        TextButton({ anchor = -1; menu = true }) { Text("Más") }
                        TextButton({ anchor = -1 }) { Text("✕") }
                    }
                }
            }
        }
        // Campo invisible que recibe el teclado y manda cada tecla.
        BasicTextField(
            value = field,
            onValueChange = { new ->
                val old = field.text
                val same = old.commonPrefixWith(new.text).length
                val typed = "\u007f".repeat(old.length - same) + new.text.substring(same).replace('\n', '\r')
                field = if (new.text.length in 10..400) new else blank()
                if (typed.isNotEmpty()) send(typed)
            },
            modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { send("\r") }),
        )

        fun arrow(c: Char) = if (appCursor) "\u001bO$c" else "\u001b[$c"
        val top = listOf("ESC" to "\u001b", "/" to "/", "―" to "-", "HOME" to "\u001b[H", "↑" to arrow('A'), "END" to "\u001b[F", "PGUP" to "\u001b[5~")
        val bottom = listOf("TAB" to "\t", "CTRL" to "", "ALT" to "", "←" to arrow('D'), "↓" to arrow('B'), "→" to arrow('C'), "PGDN" to "\u001b[6~")
        listOf(top, bottom).forEach { keys ->
            Row(Modifier.fillMaxWidth()) {
                keys.forEach { (label, code) ->
                    val active = (label == "CTRL" && ctrl) || (label == "ALT" && alt)
                    Box(
                        Modifier.weight(1f).height(38.dp).background(if (active) Color(0xFF555555) else Color.Black)
                            .clickable {
                                when (label) {
                                    "CTRL" -> ctrl = !ctrl
                                    "ALT" -> alt = !alt
                                    else -> send(code)
                                }
                            },
                        Alignment.Center,
                    ) { Text(label, style = keyStyle, textAlign = TextAlign.Center) }
                }
            }
        }
    }

    fun paste() {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.getItemAt(0)?.coerceToText(context)?.toString()?.replace("\r\n", "\r")?.replace('\n', '\r')
        if (!text.isNullOrEmpty()) {
            scroll = 0
            outbox.trySend(if (bracketed) "\u001b[200~$text\u001b[201~" else text)
        }
    }
    fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Nexos", text))
        Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
    }
    fun session(action: Int, index: Int = 0) {
        menu = false
        scroll = 0
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Native.sessions(action, index) } }
                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
        }
    }
    fun history(then: (String) -> Unit) {
        menu = false
        scope.launch { then(withContext(Dispatchers.IO) { runCatching { Native.history() }.getOrDefault("") }) }
    }

    if (menu) {
        ModalBottomSheet(onDismissRequest = { menu = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(count) { i -> FilterChip(i == current, { session(2, i) }, { Text("Sesión ${i + 1}") }) }
                }
                Action("Seleccionar en todo el historial") { history { copying = it } }
                Action("Copiar todo") { history { copy(it) } }
                Action("Pegar") { menu = false; paste() }
                Action("Abrir último enlace") {
                    history { text ->
                        val link = url.findAll(text).lastOrNull()?.value
                        if (link != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                        else Toast.makeText(context, "No hay enlaces", Toast.LENGTH_SHORT).show()
                    }
                }
                Action("Limpiar pantalla") { menu = false; send("\u000c") }
                Action("Nueva sesión") { session(1) }
                Action("Cerrar esta sesión") { session(3) }
            }
        }
    }

    copying?.let { text ->
        Dialog(onDismissRequest = { copying = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.Black).padding(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ copy(text); copying = null }) { Text("Copiar todo") }
                    FilledTonalButton({ copying = null }) { Text("Cerrar") }
                }
                val vertical = rememberScrollState()
                LaunchedEffect(vertical.maxValue) { vertical.scrollTo(vertical.maxValue) }
                SelectionContainer(Modifier.weight(1f).fillMaxWidth().verticalScroll(vertical)) {
                    Text(text, style = style)
                }
            }
        }
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), style = MaterialTheme.typography.titleMedium)
}

/** Asa redonda de selección: [donde] es el borde inferior del carácter; [alMover] recibe el punto arrastrado. */
@Composable
private fun Asa(donde: Offset, alMover: (Offset) -> Unit) {
    val base by rememberUpdatedState(donde)
    val mover by rememberUpdatedState(alMover)
    Box(
        Modifier.offset { androidx.compose.ui.unit.IntOffset((donde.x - 22.dp.toPx()).toInt(), donde.y.toInt()) }
            .size(44.dp)
            .pointerInput(Unit) {
                var inicio = Offset.Zero
                var acum = Offset.Zero
                androidx.compose.foundation.gestures.detectDragGestures(
                    onDragStart = { inicio = base; acum = Offset.Zero },
                    onDrag = { c, d -> c.consume(); acum += d; mover(inicio + acum) },
                )
            },
        Alignment.TopCenter,
    ) {
        Box(Modifier.padding(top = 2.dp).size(18.dp).background(Color(0xFF3D6DB5), CircleShape))
    }
}
