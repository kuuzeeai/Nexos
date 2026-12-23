package com.kuuzeeai.avisador

import android.content.Intent
import com.kuuzeeai.avisador.nexos.Inicio
import org.json.JSONObject
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kuuzeeai.avisador.nexos.ConnectScreen
import com.kuuzeeai.avisador.nexos.FilesScreen
import com.kuuzeeai.avisador.nexos.FloatingBar
import com.kuuzeeai.avisador.nexos.KeepAlive
import com.kuuzeeai.avisador.nexos.Native
import com.kuuzeeai.avisador.nexos.Opciones
import com.kuuzeeai.avisador.nexos.Sesion
import com.kuuzeeai.avisador.nexos.Tamano
import com.kuuzeeai.avisador.nexos.Terminales
import com.kuuzeeai.avisador.nexos.TerminalScreen
import com.kuuzeeai.avisador.nexos.hasSaved
import com.kuuzeeai.avisador.nexos.reconnect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Pant
data object PIntro : Pant
data object PToken : Pant
data object PRepos : Pant
data object PAjustes : Pant
data object PApariencia : Pant
data object PIa : Pant
data object PTerminal : Pant
data class PProv(val id: String) : Pant
data class PRuns(val repo: String) : Pant
data class PRun(val repo: String, val id: Long) : Pant

private fun atras(p: Pant): Pant = when (p) {
    is PRun -> PRuns(p.repo); PIa -> PAjustes; PTerminal -> PAjustes; is PProv -> PIa; is PRuns -> PRepos; PApariencia -> PAjustes; PAjustes -> PRepos; PToken -> PAjustes; PRepos -> PRepos; PIntro -> PIntro
}

/** Pantallas desde la raíz hasta [p], para que "atrás" funcione aunque se abra directo (p. ej. desde un aviso). */
private fun cadena(p: Pant): List<Pant> {
    val l = ArrayList<Pant>()
    var x = p
    while (true) {
        l.add(0, x)
        if (x == PRepos || x == PToken || x == PIntro) break
        x = atras(x)
    }
    return l
}

/** Pantalla abierta directo desde Inicio: al volver de ella se regresa a Inicio. */
private var volverInicio: Pant? = null

class MainActivity : ComponentActivity() {
    private var nav by mutableStateOf<Pant>(PToken)
    private var reanudado by mutableIntStateOf(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        Opciones.cargar(this)
        Sesion.tab = 0
        route(intent)
        val conDestino = intent?.hasExtra("run") == true
        setContent { AvTheme { androidx.compose.foundation.layout.Box { Principal(nav, reanudado) { nav = it }; Arranque(conDestino) } } }
    }

    override fun onResume() { super.onResume(); reanudado++ }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); route(i) }

    private fun route(i: Intent?) {
        volverInicio = null
        if (!Intro.hecha(this)) { nav = PIntro; Sesion.tab = 1; return }
        if (Gh.token(this).isEmpty()) { nav = PToken; Sesion.tab = 1; return }
        try { startForegroundService(Intent(this, Watcher::class.java)) } catch (e: Exception) {}
        val r = i?.getStringExtra("repo")
        val id = i?.getLongExtra("run", 0L) ?: 0L
        if (r != null && id != 0L && i?.getBooleanExtra("instalar", false) == true) {
            i?.removeExtra("instalar")
            val app = applicationContext
            Thread {
                try {
                    val a = JSONObject(Gh.get(app, "/repos/$r/actions/runs/$id/artifacts")).getJSONArray("artifacts")
                    for (k in 0 until a.length()) {
                        val o = a.getJSONObject(k)
                        if (!o.optBoolean("expired")) { Instalar.bajar(app, r, o.getLong("id"), o.optString("name", "app"), id); break }
                    }
                } catch (e: Exception) {}
            }.start()
        }
        if (r != null && id != 0L) { nav = PRun(r, id); Sesion.tab = 1 } else if (nav is PToken) nav = PRepos
    }
}

/** Una pantalla de la pila: crece desde donde tocaste al abrirse y se encoge al cerrarse. */
@Composable
private fun Capa(visible: Boolean, inicial: Boolean, atras: Float, alIr: () -> Unit, contenido: @Composable () -> Unit) {
    val p = remember { Animatable(if (inicial) 1f else 0f) }
    var origen by remember { mutableStateOf(Offset.Unspecified) }
    val seFue by rememberUpdatedState(alIr)
    LaunchedEffect(visible) {
        if (visible) {
            if (p.value < 0.01f) origen = OrigenToque.tomar()
            p.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
        } else {
            p.animateTo(0f, tween(240))
            seFue()
        }
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                if (atras > 0f) { val e = 1f - 0.08f * atras; scaleX = e; scaleY = e }
            }
            .crecimiento({ p.value }, { origen })
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {}
    ) { contenido() }
}

@Composable
private fun Raiz(nav: Pant, reanudado: Int, ir: (Pant) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var repos by remember { mutableStateOf(UltimosRepos.leer(ctx)) }
    var error by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }
    var progresoAtras by remember { mutableFloatStateOf(0f) }

    suspend fun traer() {
        val r = withContext(Dispatchers.IO) { Core.repos(Gh.token(ctx)) }
        if (r.startsWith("ERR:")) error = r.drop(4) else { error = null; repos = parseRepos(r); UltimosRepos.guardar(ctx, r) }
    }
    LaunchedEffect(nav is PRepos) {
        if (nav is PRepos) while (true) { traer(); delay(30000) }
    }
    LaunchedEffect(repos != null) { repos?.let { precargar(ctx, it.take(5).map { r -> r.n }) } }
    val actual by rememberUpdatedState(nav)
    fun volver(destino: Pant) {
        if (actual == volverInicio) { volverInicio = null; Sesion.tab = 0 } else ir(destino)
    }

    val inicio = remember { cadena(nav) }
    val pila = remember { mutableStateListOf<Pant>().also { it.addAll(inicio) } }
    val vivas = remember { mutableStateListOf<Pant>().also { it.addAll(inicio) } }
    LaunchedEffect(nav) {
        if (pila.lastOrNull() == nav) return@LaunchedEffect
        val i = pila.indexOf(nav)
        if (i >= 0) {
            while (pila.size > i + 1) pila.removeAt(pila.size - 1)
            OrigenToque.tomar()
        } else {
            if (nav is PRepos || (nav is PToken && Gh.token(ctx).isEmpty())) pila.clear()
            pila.add(nav)
            if (nav !in vivas) vivas.add(nav)
        }
    }

    val puedeAtras = pila.size > 1 || (nav != PRepos && nav != PToken && nav != PIntro)
    PredictiveBackHandler(enabled = puedeAtras) { eventos ->
        try {
            eventos.collect { progresoAtras = it.progress }
            progresoAtras = 0f
            volver(if (pila.size > 1) pila[pila.size - 2] else atras(nav))
        } catch (e: CancellationException) {
            progresoAtras = 0f
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.registraToque()) {
        for (p in vivas.toList()) key(p) {
            Capa(
                visible = p in pila, inicial = p in inicio,
                atras = if (p == pila.lastOrNull()) progresoAtras else 0f,
                alIr = { vivas.remove(p) }
            ) {
                when (p) {
                    PIntro -> Presentacion(reanudado) {
                        if (Gh.token(ctx).isEmpty()) ir(PToken) else {
                            try { ctx.startForegroundService(Intent(ctx, Watcher::class.java)) } catch (e: Exception) {}
                            ir(PRepos)
                        }
                    }
                    PToken -> Conectar(
                        alConectar = { t ->
                            Gh.saveToken(ctx, t)
                            try { ctx.startForegroundService(Intent(ctx, Watcher::class.java)) } catch (e: Exception) {}
                            repos = null; error = null; UltimosRepos.guardar(ctx, null)
                            ir(PRepos)
                        },
                        alVolver = if (Gh.token(ctx).isNotEmpty()) ({ ir(PAjustes) }) else null
                    )
                    PRepos -> Repos(
                        repos, error, manual,
                        alRefrescar = { scope.launch { manual = true; traer(); delay(1600); manual = false } },
                        alAbrir = { ir(PRuns(it.n)) },
                        alAjustes = { ir(PAjustes) }
                    )
                    PAjustes -> Ajustes({ volver(PRepos) }, { ir(PApariencia) }, { ir(PToken) }, { ir(PIa) }, { ir(PTerminal) })
                    PTerminal -> PantallaTerminalAjustes { ir(PAjustes) }
                    PIa -> PantallaIa({ ir(PAjustes) }) { ir(PProv(it)) }
                    is PProv -> PantallaProveedor(p.id) { ir(PIa) }
                    PApariencia -> PantallaApariencia { ir(PAjustes) }
                    is PRuns -> Ejecuciones(p.repo, { ir(PRepos) }) { ir(PRun(p.repo, it)) }
                    is PRun -> Ejecucion(p.repo, p.id, { ir(PIa) }) { volver(PRuns(p.repo)) }
                }
            }
        }
    }
}

/** Pantalla principal: barra de cristal con Inicio, Actions, Archivos y Terminal. */
@Composable
private fun Principal(nav: Pant, reanudado: Int, ir: (Pant) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tab = Sesion.tab
    var ruta by remember { mutableStateOf("storage/shared") }
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val backdrop = rememberLayerBackdrop()
    val pantalla = ctx.resources.displayMetrics
    val origenTab = remember { arrayOf(TransformOrigin(0.5f, 0.4f)) }

    SideEffect {
        Sesion.cerrar = {
            KeepAlive.stop(ctx)
            Sesion.auto = false
            Terminales.limpiar()
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { Native.disconnect() } }
                Sesion.conectado = false
            }
        }
    }
    // Al abrir en Inicio, conecta sola si hay contraseña guardada.
    LaunchedEffect(Unit) {
        if (Sesion.conectado || !Sesion.auto || !hasSaved(ctx)) return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { reconnect(ctx, Tamano.cols, Tamano.rows) }
        if (r.isSuccess) { Sesion.auto = false; Sesion.conectado = true }
    }
    // Mantiene viva la conexión y, si se cae, vuelve a entrar sola.
    LaunchedEffect(Sesion.conectado) {
        if (!Sesion.conectado) return@LaunchedEffect
        KeepAlive.start(ctx)
        Terminales.iniciar(ctx)
        while (true) {
            delay(1500)
            val viva = withContext(Dispatchers.IO) { runCatching { Native.vivo() == 1 }.getOrDefault(false) }
            if (!viva) {
                if (!hasSaved(ctx)) {
                    KeepAlive.stop(ctx)
                    Sesion.conectado = false
                    break
                }
                val r = withContext(Dispatchers.IO) { reconnect(ctx, Tamano.cols, Tamano.rows) }
                if (r.isSuccess) Terminales.iniciar(ctx)
                delay(1500)
            }
        }
    }
    BackHandler(enabled = tab != 0) { Sesion.tab = 0 }
    // APK bajados: botón para limpiar en Inicio y Actions.
    var archivos by remember { mutableIntStateOf(0) }
    LaunchedEffect(reanudado, tab) { archivos = Instalar.contar(ctx) }

    Box(Modifier.fillMaxSize().registraToque()) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(MaterialTheme.colorScheme.background)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val ct = if (targetState != 0) {
                        // Entrar a un lugar: crece desde donde tocaste.
                        val t = OrigenToque.ultimo
                        val o = if (t.isSpecified) TransformOrigin((t.x / pantalla.widthPixels).coerceIn(0f, 1f), (t.y / pantalla.heightPixels).coerceIn(0f, 1f)) else TransformOrigin(0.5f, 0.4f)
                        origenTab[0] = o
                        (scaleIn(spring(0.8f, 380f), initialScale = 0.5f, transformOrigin = o) + fadeIn(tween(180))) togetherWith
                            fadeOut(tween(260))
                    } else {
                        // Salir: la pantalla se encoge hacia donde se abrió.
                        (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.94f)) togetherWith
                            (scaleOut(tween(260, easing = FastOutSlowInEasing), targetScale = 0.5f, transformOrigin = origenTab[0]) + fadeOut(tween(240)))
                    }
                    ct.targetContentZIndex = if (targetState != 0) 1f else -1f
                    ct
                },
                label = "pestana"
            ) { t ->
                if (t in 2..3 && !Sesion.conectado) {
                    Box(Modifier.fillMaxSize()) {
                        ConnectScreen(Sesion.auto) { ruta = "storage/shared"; Sesion.auto = false; Sesion.conectado = true }
                    }
                } else when (t) {
                    3 -> Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().imePadding()) {
                        TerminalScreen(Modifier.weight(1f))
                    }
                    2 -> Box(Modifier.fillMaxSize()) { FilesScreen(ruta) { ruta = it } }
                    1 -> Raiz(nav, reanudado, ir)
                    4 -> com.kuuzeeai.avisador.nexos.PantallaNotas()
                    else -> Inicio(
                        ir = {
                            if (it == 1) { volverInicio = null; ir(if (Gh.token(ctx).isEmpty()) PToken else PRepos) }
                            Sesion.tab = it
                        },
                        alAjustes = { volverInicio = PAjustes; ir(PAjustes); Sesion.tab = 1 },
                        alCorrida = { r, id -> volverInicio = PRun(r, id); ir(PRun(r, id)); Sesion.tab = 1 },
                    )
                }
            }
        }
        val c = MaterialTheme.colorScheme
        AnimatedVisibility(
            visible = archivos > 0 && tab <= 1,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
        ) {
            Surface(
                onClick = { Instalar.limpiar(ctx); archivos = 0 },
                modifier = Modifier.neu(RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp), color = c.tertiaryContainer, shadowElevation = if (LocalNeu.current) 0.dp else 8.dp
            ) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_limpiar), null, Modifier.size(26.dp), tint = c.onTertiaryContainer)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(if (archivos == 1) "1 archivo" else "$archivos archivos", style = MaterialTheme.typography.titleSmall, color = c.onTertiaryContainer)
                        Text("Toca para limpiar", style = MaterialTheme.typography.bodySmall, color = c.onTertiaryContainer.copy(alpha = 0.8f))
                    }
                }
            }
        }
    }
}
