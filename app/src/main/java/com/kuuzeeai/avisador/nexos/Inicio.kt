@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kuuzeeai.avisador.Gh
import com.kuuzeeai.avisador.TarjetaCuenta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

private data class Tel(
    val modelo: String, val android: String,
    val usado: Long, val total: Long, val ramUsada: Long, val ramTotal: Long, val encendido: Long,
)

private data class Compi(val repo: String, val estado: String, val ok: Int, val cuando: String) // ok: 1 bien, 0 en curso, -1 falló

private data class Ahora(val repo: String, val pct: Int, val hecho: Int, val total: Int, val paso: String, val inicio: Long, val full: String, val id: Long)

private data class GhInfo(
    val usuario: String, val nombre: String, val bio: String, val avatar: String,
    val repos: Int, val seguidores: Int, val siguiendo: Int,
    val recientes: List<Compi>, val enCurso: Int, val fallos: Int, val compilando: List<String>,
    val ahora: Ahora? = null,
)

private object InicioCache { var gh: GhInfo? = null; var avatar: ImageBitmap? = null; var tel: Tel? = null }

/** Datos del teléfono al que está conectada la terminal (por SSH), no de este. */
private val GUION = """
echo "M:§(getprop ro.product.manufacturer)|§(getprop ro.product.model)|§(getprop ro.build.version.release)"
echo "D:§(df -k ~ | tail -1 | tr -s ' ' | cut -d' ' -f2,3)"
echo "R:§(awk '/MemTotal/{t=§2}/MemAvailable/{a=§2}END{print t" "a}' /proc/meminfo)"
echo "U:§(cut -d' ' -f1 /proc/uptime)"
""".replace("§", "$")

private fun leerTel(): Tel {
    val m = Native.exec(GUION).lines().filter { it.length > 2 && it[1] == ':' }.associate { it[0] to it.substring(2) }
    val (fab, mod, ver) = (m['M'] ?: "||").split('|').let { Triple(it.getOrElse(0) { "" }, it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }
    val d = (m['D'] ?: "0 0").trim().split(' ').map { it.toLongOrNull() ?: 0L }
    val r = (m['R'] ?: "0 0").trim().split(' ').map { it.toLongOrNull() ?: 0L }
    val total = r.getOrElse(0) { 0L } * 1024
    return Tel(
        "${fab.replaceFirstChar { it.uppercase() }} $mod".trim().ifEmpty { "Teléfono" }, if (ver.isEmpty()) "Android" else "Android $ver",
        d.getOrElse(1) { 0L } * 1024, d.getOrElse(0) { 0L } * 1024,
        total - r.getOrElse(1) { 0L } * 1024, total, (m['U'] ?: "0").trim().substringBefore('.').toLongOrNull() ?: 0L,
    )
}

private fun leerGh(c: Context): GhInfo {
    val u = JSONObject(Gh.get(c, "/user"))
    val lista = runCatching {
        val s = com.kuuzeeai.avisador.Core.repos(Gh.token(c))
        com.kuuzeeai.avisador.parseRepos(s).also { com.kuuzeeai.avisador.UltimosRepos.guardar(c, s) }
    }.getOrDefault(emptyList())
    val con = lista.filter { it.st.isNotBlank() }
    val recientes = con.sortedByDescending { it.creado }.take(4).map {
        Compi(it.n.substringAfter('/'), Gh.label(it.st, it.co, false) + " · " + Gh.ago(it.creado), if (it.st != "completed") 0 else if (it.co == "success") 1 else -1, it.creado)
    }
    val ahora = con.firstOrNull { it.st != "completed" && it.id > 0 }?.let { r ->
        runCatching {
            val j = JSONObject(Gh.get(c, "/repos/${r.n}/actions/runs/${r.id}/jobs"))
            var t = 0; var d = 0; var paso = ""
            val js = j.getJSONArray("jobs")
            for (i in 0 until js.length()) {
                val ss = js.getJSONObject(i).optJSONArray("steps") ?: continue
                for (k in 0 until ss.length()) {
                    val p = ss.getJSONObject(k); t++
                    if (p.optString("status") == "completed") d++ else if (paso.isEmpty() && p.optString("status") == "in_progress") paso = p.optString("name")
                }
            }
            Ahora(r.n.substringAfter('/'), Gh.progress(j), d, t, paso, Gh.time(r.creado), r.n, r.id)
        }.getOrNull()
    }
    return GhInfo(
        u.optString("login"), u.optString("name").takeIf { it != "null" } ?: "", u.optString("bio").takeIf { it != "null" } ?: "",
        u.optString("avatar_url"), lista.size.takeIf { it > 0 } ?: (u.optInt("public_repos") + u.optInt("owned_private_repos")),
        u.optInt("followers"), u.optInt("following"), recientes,
        con.count { it.st != "completed" }, con.count { it.st == "completed" && it.co !in listOf("success", "skipped", "cancelled", "neutral") },
        con.filter { it.st != "completed" }.map { it.n.substringAfter('/') }, ahora,
    )
}

private fun bajarAvatar(url: String): ImageBitmap? = runCatching {
    val c = URL("$url&s=240").openConnection() as HttpURLConnection
    c.inputStream.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
}.getOrNull()

// ---------- piezas ----------

/** Rebota al tocar. */
private fun Modifier.pulsa(src: MutableInteractionSource): Modifier = composed {
    val p by src.collectIsPressedAsState()
    val e by animateFloatAsState(if (p) 0.93f else 1f, spring(0.45f, 520f), label = "pulsa")
    graphicsLayer { scaleX = e; scaleY = e }
}

/** Valor que sube desde cero hasta [n]. */
@Composable
private fun cuenta(n: Int): Int {
    var t by remember { mutableIntStateOf(0) }
    LaunchedEffect(n) { t = n }
    return animateIntAsState(t, tween(1100, easing = FastOutSlowInEasing), label = "cuenta").value
}

@Composable
private fun animado(v: Float): Float {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(v) { t = v }
    return animateFloatAsState(t, tween(1300, easing = FastOutSlowInEasing), label = "barra").value
}

@Composable
private fun giro(ms: Int, reversa: Boolean = false): Float {
    val t = rememberInfiniteTransition(label = "giro")
    return t.animateFloat(if (reversa) 360f else 0f, if (reversa) 0f else 360f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "g").value
}

private val rodar = ScrollState(0)

/** Se inclina y sigue al dedo, como la tarjeta de perfil. Si la pantalla tiene scroll, el arrastre empieza de lado. */
private fun Modifier.movible(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val d = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    pointerInput(Unit) {
        awaitEachGesture {
            val abajo = awaitFirstDown(requireUnconsumed = false)
            val inicio = if (rodar.maxValue == 0) awaitTouchSlopOrCancellation(abajo.id) { c, _ -> c.consume() }
            else awaitHorizontalTouchSlopOrCancellation(abajo.id) { c, _ -> c.consume() }
            if (inicio != null) {
                drag(inicio.id) { c ->
                    val paso = c.positionChange()
                    c.consume()
                    scope.launch { d.snapTo(d.value + paso) }
                }
                scope.launch { d.animateTo(Offset.Zero, spring(0.4f, Spring.StiffnessLow)) }
            }
        }
    }.graphicsLayer {
        cameraDistance = 14f * density
        rotationY = (d.value.x * 0.15f).coerceIn(-35f, 35f)
        rotationX = (-d.value.y * 0.15f).coerceIn(-35f, 35f)
        translationX = d.value.x * 0.25f
        translationY = d.value.y * 0.25f
    }
}

/** Tarjeta con forma grande, mancha decorativa que gira despacio y rebote al tocar. */
@Composable
private fun Panel(
    color: Color, sobre: Color, forma: Shape, modifier: Modifier = Modifier, esquina: Alignment = Alignment.BottomEnd,
    onClick: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val r = giro(60000, esquina == Alignment.TopEnd)
    val mancha = lerp(color, sobre, 0.10f)
    val cuerpo: @Composable () -> Unit = {
        Box {
            Box(
                Modifier.align(esquina).offset(x = 56.dp, y = if (esquina == Alignment.BottomEnd) 56.dp else (-56).dp).size(190.dp)
                    .graphicsLayer { rotationZ = r }.background(mancha, forma)
            )
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = contenido)
        }
    }
    val m = modifier.movible().pulsa(src)
    val f = RoundedCornerShape(40.dp)
    if (onClick != null) Surface(onClick, m, shape = f, color = color, contentColor = sobre, interactionSource = src, content = cuerpo)
    else Surface(m, shape = f, color = color, contentColor = sobre, content = cuerpo)
}

/** Icono sobre una forma que respira. */
@Composable
private fun Insignia(icono: ImageVector, forma: Shape, fondo: Color, frente: Color, tam: Int = 56) {
    val t = rememberInfiniteTransition(label = "resp")
    val e by t.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "e")
    val r by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "r")
    Box(Modifier.size(tam.dp).graphicsLayer { scaleX = e; scaleY = e; rotationZ = r }.background(fondo, forma), Alignment.Center) {
        Icon(icono, null, Modifier.size((tam / 2).dp), tint = frente)
    }
}

@Composable
private fun Pildora(valor: Int, etiqueta: String, fondo: Color, frente: Color, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(26.dp), color = fondo, contentColor = frente) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${cuenta(valor)}", style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(etiqueta, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun tiempo(seg: Long): String = when {
    seg >= 86400 -> "${seg / 86400} d ${seg % 86400 / 3600} h"
    seg >= 3600 -> "${seg / 3600} h ${seg % 3600 / 60} min"
    else -> "${seg / 60} min"
}

@Composable
fun Inicio(ir: (Int) -> Unit, alAjustes: () -> Unit, alCorrida: (String, Long) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var tel by remember { mutableStateOf(InicioCache.tel) }
    var gh by remember { mutableStateOf(InicioCache.gh) }
    LaunchedEffect(Sesion.conectado) {
        if (!Sesion.conectado) { tel = null; return@LaunchedEffect }
        while (true) {
            val t = withContext(Dispatchers.IO) { runCatching { leerTel() }.getOrNull() }
            if (t != null) { tel = t; InicioCache.tel = t }
            delay(5000)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val g = withContext(Dispatchers.IO) { runCatching { leerGh(ctx) }.getOrNull() }
            if (g != null) {
                gh = g; InicioCache.gh = g
            }
            delay(if (g?.ahora != null) 8000 else 30000)
        }
    }
    val prefs = remember { ctx.getSharedPreferences("nexos", Context.MODE_PRIVATE) }
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val cookie6 = MaterialShapes.Cookie6Sided.toShape()
    val clover = MaterialShapes.Clover4Leaf.toShape()

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rodar)
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- Tarjeta de cuenta (la misma de Actions) ----
        TarjetaCuenta(gh?.repos ?: 0, gh?.compilando.orEmpty(), alAjustes)

        // ---- Compilación en curso (solo si hay una) ----
        val ah = gh?.ahora
        if (ah != null) Panel(c.primaryContainer, c.onPrimaryContainer, cookie12, Modifier.fillMaxWidth().aparece(4), onClick = { alCorrida(ah.full, ah.id) }) {
            val ms by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { delay(1000); value = System.currentTimeMillis() } }
            val seg = maxOf((ms - ah.inicio) / 1000, 0L)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Insignia(Icons.Filled.PlayCircle, cookie9, c.onPrimaryContainer.copy(alpha = 0.14f), c.onPrimaryContainer, 48)
                Column(Modifier.weight(1f)) {
                    Text("Compilando ahora", style = MaterialTheme.typography.labelLarge)
                    Text(ah.repo, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (ah.paso.isEmpty()) "En cola" else ah.paso, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (ah.total > 0) "${ah.hecho}/${ah.total}" else "—", style = MaterialTheme.typography.titleMedium)
                    Text(if (seg < 60) "${seg}s" else "${seg / 60}m ${seg % 60}s", style = MaterialTheme.typography.labelMedium)
                }
            }
            val pa = animado(ah.pct.coerceIn(0, 100) / 100f)
            LinearWavyProgressIndicator(
                progress = { pa }, modifier = Modifier.fillMaxWidth(),
                color = c.primary, trackColor = c.onPrimaryContainer.copy(alpha = 0.12f),
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // ---- Actions (compilaciones) ----
            Panel(c.primaryContainer, c.onPrimaryContainer, cookie12, Modifier.weight(1f).fillMaxHeight().aparece(1), Alignment.TopEnd, { ir(1) }) {
                val g = gh
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Insignia(Icons.Filled.PlayCircle, cookie9, c.onPrimaryContainer.copy(alpha = 0.14f), c.onPrimaryContainer, 48)
                }
                Text("Actions", style = MaterialTheme.typography.titleLargeEmphasized)
                if (g == null) Text("…", style = MaterialTheme.typography.bodyLarge) else {
                    Text(if (g.enCurso == 0) "Nada compilando" else "${cuenta(g.enCurso)} compilando", style = MaterialTheme.typography.bodyLarge)
                    Text(if (g.fallos == 0) "Sin fallos" else if (g.fallos == 1) "1 con error" else "${g.fallos} con error", style = MaterialTheme.typography.bodyMedium)
                }
            }
            // ---- Terminal ----
            Panel(c.tertiaryContainer, c.onTertiaryContainer, clover, Modifier.weight(1f).fillMaxHeight().aparece(2), onClick = { ir(3) }) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Insignia(Icons.Filled.Terminal, cookie6, c.onTertiaryContainer.copy(alpha = 0.14f), c.onTertiaryContainer, 48)
                }
                Text("Terminal", style = MaterialTheme.typography.titleLargeEmphasized)
                val viva = Sesion.conectado
                Text(if (viva) "Conectada" else "Sin conexión", style = MaterialTheme.typography.bodyLarge)
                if (viva) Text(if (Terminales.lista.size == 1) "1 sesión" else "${Terminales.lista.size} sesiones", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // ---- Notas ----
        val nNotas = remember { Notas.leer(ctx).size }
        Panel(c.tertiaryContainer, c.onTertiaryContainer, cookie12, Modifier.fillMaxWidth().aparece(3), onClick = { ir(4) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Insignia(Icons.Filled.EditNote, cookie9, c.onTertiaryContainer.copy(alpha = 0.14f), c.onTertiaryContainer, 48)
                Column {
                    Text("Notas", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(if (nNotas == 1) "1 nota" else "$nNotas notas", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // ---- Almacenamiento ----
        Panel(c.secondaryContainer, c.onSecondaryContainer, cookie9, Modifier.fillMaxWidth().aparece(3), onClick = { ir(2) }) {
            val t = tel
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Insignia(Icons.Filled.Folder, cookie6, c.onSecondaryContainer.copy(alpha = 0.14f), c.onSecondaryContainer, 48)
                Column(Modifier.weight(1f)) {
                    Text("Almacenamiento", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        if (t != null) "${Formatter.formatShortFileSize(ctx, t.usado)} de ${Formatter.formatShortFileSize(ctx, t.total)}" else "Archivos del teléfono",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (t != null) {
                val pu = animado(t.usado.toFloat() / t.total.coerceAtLeast(1))
                LinearWavyProgressIndicator(
                    progress = { pu }, modifier = Modifier.fillMaxWidth(),
                    color = c.secondary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                )
                Spacer(Modifier.height(4.dp))
                Text("RAM · ${Formatter.formatShortFileSize(ctx, t.ramUsada)} de ${Formatter.formatShortFileSize(ctx, t.ramTotal)}", style = MaterialTheme.typography.labelLarge)
                val pr = animado(t.ramUsada.toFloat() / t.ramTotal.coerceAtLeast(1))
                LinearWavyProgressIndicator(
                    progress = { pr }, modifier = Modifier.fillMaxWidth(),
                    color = c.tertiary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                )
            }
        }

    }
}
