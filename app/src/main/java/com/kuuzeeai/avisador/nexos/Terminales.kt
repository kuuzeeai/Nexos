package com.kuuzeeai.avisador.nexos

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Canal SSH de una sesión: el emulador y la vista son los de Termux, solo cambia de dónde vienen los bytes. */
class SshTransport(private val id: Int) : TerminalSession.Transport {
    override fun read(): ByteArray? = Native.shellRead(id, 200)
    override fun send(data: ByteArray, length: Int) { Native.shellWrite(id, data.copyOf(length)) }
    override fun resize(columns: Int, rows: Int) {
        Tamano.cols = columns; Tamano.rows = rows
        Terminales.io.execute { Native.shellResize(id, columns, rows) }
    }
    override fun close() { Terminales.io.execute { Native.shellClose(id) } }
}

/** Sesiones de terminal abiertas (como las de Termux) y los clientes que las conectan con la vista. */
object Terminales {
    val lista = mutableStateListOf<TerminalSession>()
    var actual by mutableIntStateOf(0)
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)
    @Volatile var vista: TerminalView? = null
    val io = Executors.newSingleThreadExecutor()
    private val alcance = CoroutineScope(Dispatchers.Main)
    private lateinit var app: Context
    private var contador = 0

    private fun portapapeles() = app.getSystemService(ClipboardManager::class.java)

    fun sesionActual(): TerminalSession? = lista.getOrNull(actual)

    private fun agregar(id: Int) {
        val s = TerminalSession(SshTransport(id), 2000, clienteSesion)
        s.mSessionName = "Sesión ${++contador}"
        lista.add(s)
        actual = lista.lastIndex
    }

    /** Abre la primera sesión (la que se crea al conectar). */
    fun iniciar(ctx: Context) {
        app = ctx.applicationContext
        limpiar()
        val id = Native.shellFirst()
        if (id >= 0) agregar(id)
    }

    /** Nueva sesión, como "New session" de Termux. */
    fun nueva() {
        alcance.launch {
            val id = withContext(Dispatchers.IO) { Native.shellNew(Tamano.cols, Tamano.rows) }
            if (id >= 0) agregar(id)
        }
    }

    fun quitar(s: TerminalSession) {
        val i = lista.indexOf(s)
        if (i < 0) return
        s.finishIfRunning()
        lista.removeAt(i)
        actual = actual.coerceIn(0, maxOf(0, lista.lastIndex))
        if (lista.isEmpty()) nueva()
    }

    /** Cierra todo (al cerrar sesión o antes de reconectar). */
    fun limpiar() {
        lista.toList().forEach { it.finishIfRunning() }
        lista.clear()
        actual = 0
        ctrl = false; alt = false
    }

    fun pegar(s: TerminalSession) {
        val t = portapapeles().primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()
        if (!t.isNullOrEmpty()) s.emulator?.paste(t)
    }

    private fun mostrarTeclado(v: View) {
        v.requestFocus()
        v.context.getSystemService(InputMethodManager::class.java).showSoftInput(v, 0)
    }

    private fun cambiarLetra(subir: Boolean) {
        Opciones.letra(app, Opciones.letra + if (subir) 1 else -1)
        vista?.let { aplicarLetra(it) }
    }

    fun aplicarLetra(v: TerminalView) {
        val px = (Opciones.letra * v.resources.displayMetrics.density).roundToInt()
        if (v.tag != px) { v.tag = px; v.setTextSize(px) }
    }

    val clienteSesion = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            vista?.takeIf { it.currentSession === changedSession }?.onScreenUpdated()
        }
        override fun onTitleChanged(changedSession: TerminalSession) {}
        override fun onSessionFinished(finishedSession: TerminalSession) {}
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            portapapeles().setPrimaryClip(ClipData.newPlainText("Nexos", text))
        }
        override fun onPasteTextFromClipboard(session: TerminalSession) { pegar(session) }
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) { vista?.onScreenUpdated() }
        override fun onTerminalCursorStateChange(state: Boolean) {}
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String?, message: String?) { Log.e(tag, message ?: "") }
        override fun logWarn(tag: String?, message: String?) { Log.w(tag, message ?: "") }
        override fun logInfo(tag: String?, message: String?) {}
        override fun logDebug(tag: String?, message: String?) {}
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { Log.e(tag, message ?: "", e) }
        override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag, "", e) }
    }

    val clienteVista = object : TerminalViewClient {
        override fun onScale(scale: Float): Float {
            if (scale < 0.9f || scale > 1.1f) { cambiarLetra(scale > 1f); return 1f }
            return scale
        }
        override fun onSingleTapUp(e: MotionEvent) { vista?.let { mostrarTeclado(it) } }
        override fun shouldBackButtonBeMappedToEscape() = false
        override fun shouldEnforceCharBasedInput() = false
        override fun shouldUseCtrlSpaceWorkaround() = false
        override fun isTerminalViewSelected() = true
        override fun copyModeChanged(copyMode: Boolean) {}
        override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean {
            // Como en Termux: con la sesión terminada, Enter la cierra.
            if (!session.isRunning && keyCode == KeyEvent.KEYCODE_ENTER) { quitar(session); return true }
            return false
        }
        override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
        override fun onLongPress(event: MotionEvent) = false
        override fun readControlKey(): Boolean { val v = ctrl; ctrl = false; return v }
        override fun readAltKey(): Boolean { val v = alt; alt = false; return v }
        override fun readShiftKey() = false
        override fun readFnKey() = false
        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession) = false
        override fun onEmulatorSet() {}
        override fun logError(tag: String?, message: String?) { Log.e(tag, message ?: "") }
        override fun logWarn(tag: String?, message: String?) { Log.w(tag, message ?: "") }
        override fun logInfo(tag: String?, message: String?) {}
        override fun logDebug(tag: String?, message: String?) {}
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { Log.e(tag, message ?: "", e) }
        override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag, "", e) }
    }

    /** Configura una vista nueva igual que Termux. */
    fun preparar(v: TerminalView) {
        v.setTerminalViewClient(clienteVista)
        v.isFocusable = true
        v.isFocusableInTouchMode = true
        v.keepScreenOn = false
        aplicarLetra(v)
        // "Más…" de la selección de texto abre este menú.
        v.setOnCreateContextMenuListener { menu, _, _ ->
            menu.add("Nueva sesión").setOnMenuItemClickListener { nueva(); true }
            lista.forEachIndexed { i, s ->
                menu.add((if (i == actual) "✓ " else "") + (s.mSessionName ?: "Sesión")).setOnMenuItemClickListener { actual = i; true }
            }
            val s = sesionActual() ?: return@setOnCreateContextMenuListener
            menu.add("Cerrar esta sesión").setOnMenuItemClickListener { quitar(s); true }
            menu.add("Pegar").setOnMenuItemClickListener { pegar(s); true }
            menu.add("Copiar todo").setOnMenuItemClickListener {
                s.emulator?.screen?.transcriptText?.let { t -> portapapeles().setPrimaryClip(ClipData.newPlainText("Nexos", t.trimEnd())) }
                true
            }
            menu.add("Reiniciar terminal").setOnMenuItemClickListener { s.reset(); true }
            menu.add("Letra más grande").setOnMenuItemClickListener { cambiarLetra(true); true }
            menu.add("Letra más chica").setOnMenuItemClickListener { cambiarLetra(false); true }
        }
    }

    fun mostrar(v: TerminalView, s: TerminalSession?) {
        vista = v
        aplicarLetra(v)
        if (s != null && v.currentSession !== s) {
            v.attachSession(s)
            v.onScreenUpdated()
            v.requestFocus()
        }
    }

    /** Tecla de la barra extra: manda lo mismo que mandaría Termux. */
    fun tecla(k: String) {
        when (k) {
            "CTRL" -> { ctrl = !ctrl; return }
            "ALT" -> { alt = !alt; return }
        }
        val s = sesionActual() ?: return
        val e = s.emulator ?: return
        val mod = (if (ctrl) KeyHandler.KEYMOD_CTRL else 0) or (if (alt) KeyHandler.KEYMOD_ALT else 0)
        val code = when (k) {
            "HOME" -> KeyEvent.KEYCODE_MOVE_HOME
            "END" -> KeyEvent.KEYCODE_MOVE_END
            "PGUP" -> KeyEvent.KEYCODE_PAGE_UP
            "PGDN" -> KeyEvent.KEYCODE_PAGE_DOWN
            "↑" -> KeyEvent.KEYCODE_DPAD_UP
            "↓" -> KeyEvent.KEYCODE_DPAD_DOWN
            "←" -> KeyEvent.KEYCODE_DPAD_LEFT
            "→" -> KeyEvent.KEYCODE_DPAD_RIGHT
            else -> 0
        }
        if (code != 0) {
            KeyHandler.getCode(code, mod, e.isCursorKeysApplicationMode, e.isKeypadApplicationMode)?.let { s.write(it) }
        } else {
            val t = when (k) { "ESC" -> "\u001b"; "TAB" -> "\t"; "—" -> "-"; else -> k }
            s.write(if (alt) "\u001b$t" else t)
        }
        ctrl = false; alt = false
    }
}

private val FILAS = listOf(
    listOf("ESC", "/", "—", "HOME", "↑", "END", "PGUP"),
    listOf("TAB", "CTRL", "ALT", "←", "↓", "→", "PGDN"),
)
private val REPETIBLES = setOf("↑", "↓", "←", "→", "PGUP", "PGDN")

/** Terminal: la vista y el emulador reales de Termux, más su barra de teclas extra. */
@Composable
fun TerminalScreen(modifier: Modifier) {
    val sesion = Terminales.lista.getOrNull(Terminales.actual)
    DisposableEffect(Unit) { onDispose { Terminales.vista = null } }
    Column(modifier.fillMaxWidth().background(Color.Black)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { c -> TerminalView(c, null).also { Terminales.preparar(it) } },
                update = { v -> Terminales.mostrar(v, sesion) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        FILAS.forEach { fila ->
            Row(Modifier.fillMaxWidth().height(46.dp)) { fila.forEach { k -> Tecla(k, Modifier.weight(1f)) } }
        }
    }
}

@Composable
private fun Tecla(k: String, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val activa = (k == "CTRL" && Terminales.ctrl) || (k == "ALT" && Terminales.alt)
    Box(
        modifier.fillMaxSize().pointerInput(k) {
            detectTapGestures(onPress = {
                Terminales.tecla(k)
                if (k in REPETIBLES) {
                    val job = scope.launch { delay(400); while (true) { Terminales.tecla(k); delay(60) } }
                    tryAwaitRelease()
                    job.cancel()
                } else tryAwaitRelease()
            })
        },
        Alignment.Center,
    ) {
        Text(k, color = if (activa) Color(0xFF80DEEA) else Color.White, fontSize = 15.sp, fontFamily = FontFamily.Default)
    }
}
