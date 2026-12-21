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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

private data class Tel(
    val modelo: String, val android: String, val bateria: Int, val cargando: Boolean,
    val usado: Long, val total: Long, val ramUsada: Long, val ramTotal: Long, val encendido: Long,
)

private data class Compi(val repo: String, val estado: String, val ok: Int, val cuando: String) // ok: 1 bien, 0 en curso, -1 falló

private data class GhInfo(
    val usuario: String, val nombre: String, val bio: String, val avatar: String,
    val repos: Int, val seguidores: Int, val siguiendo: Int,
    val recientes: List<Compi>, val enCurso: Int, val fallos: Int,
)

private object InicioCache { var gh: GhInfo? = null; var avatar: ImageBitmap? = null; var tel: Tel? = null }

/** Datos del teléfono al que está conectada la terminal (por SSH), no de este. */
private val GUION = """
echo "M:§(getprop ro.product.manufacturer)|§(getprop ro.product.model)|§(getprop ro.build.version.release)"
b=§(cat /sys/class/power_supply/battery/capacity 2>/dev/null); s=§(cat /sys/class/power_supply/battery/status 2>/dev/null)
if [ -z "§b" ]; then j=§(termux-battery-status 2>/dev/null); b=§(echo "§j" | grep -o '"percentage": *[0-9]*' | grep -o '[0-9]*§'); s=§(echo "§j" | grep -o '"status": *"[A-Za-z_]*"' | cut -d'"' -f4); fi
echo "B:§b|§s"
echo "D:§(df -k ~ | tail -1 | tr -s ' ' | cut -d' ' -f2,3)"
echo "R:§(awk '/MemTotal/{t=§2}/MemAvailable/{a=§2}END{print t" "a}' /proc/meminfo)"
echo "U:§(cut -d' ' -f1 /proc/uptime)"
""".replace("§", "$")

private fun leerTel(): Tel {
    val m = Native.exec(GUION).lines().filter { it.length > 2 && it[1] == ':' }.associate { it[0] to it.substring(2) }
    val (fab, mod, ver) = (m['M'] ?: "||").split('|').let { Triple(it.getOrElse(0) { "" }, it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }
    val bat = (m['B'] ?: "|").split('|')
    val d = (m['D'] ?: "0 0").trim().split(' ').map { it.toLongOrNull() ?: 0L }
    val r = (m['R'] ?: "0 0").trim().split(' ').map { it.toLongOrNull() ?: 0L }
    val total = r.getOrElse(0) { 0L } * 1024
    return Tel(
        "${fab.replaceFirstChar { it.uppercase() }} $mod".trim().ifEmpty { "Teléfono" }, if (ver.isEmpty()) "Android" else "Android $ver",
        bat.getOrElse(0) { "" }.trim().toIntOrNull() ?: -1, bat.getOrElse(1) { "" }.trim().uppercase().let { it == "CHARGING" || it == "FULL" },
        d.getOrElse(1) { 0L } * 1024, d.getOrElse(0) { 0L } * 1024,
        total - r.getOrElse(1) { 0L } * 1024, total, (m['U'] ?: "0").trim().substringBefore('.').toLongOrNull() ?: 0L,
    )
}

private fun leerGh(c: Context): GhInfo {
    val u = JSONObject(Gh.get(c, "/user"))
    val lista = runCatching { com.kuuzeeai.avisador.parseRepos(com.kuuzeeai.avisador.Core.repos(Gh.token(c))) }.getOrDefault(emptyList())
    val con = lista.filter { it.st.isNotBlank() }
    val recientes = con.sortedByDescending { it.creado }.take(4).map {
        Compi(it.n.substringAfter('/'), Gh.label(it.st, it.co, false) + " · " + Gh.ago(it.creado), if (it.st != "completed") 0 else if (it.co == "success") 1 else -1, it.creado)
    }
    return GhInfo(
        u.optString("login"), u.optString("name").takeIf { it != "null" } ?: "", u.optString("bio").takeIf { it != "null" } ?: "",
        u.optString("avatar_url"), lista.size.takeIf { it > 0 } ?: (u.optInt("public_repos") + u.optInt("owned_private_repos")),
        u.optInt("followers"), u.optInt("following"), recientes,
        con.count { it.st != "completed" }, con.count { it.st == "completed" && it.co !in listOf("success", "skipped", "cancelled", "neutral") },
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
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = contenido)
        }
    }
    val m = modifier.pulsa(src)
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
fun Inicio(ir: (Int) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var tel by remember { mutableStateOf(InicioCache.tel) }
    var gh by remember { mutableStateOf(InicioCache.gh) }
    var avatar by remember { mutableStateOf(InicioCache.avatar) }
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
                if (avatar == null && g.avatar.isNotEmpty()) {
                    avatar = withContext(Dispatchers.IO) { bajarAvatar(g.avatar) }; InicioCache.avatar = avatar
                }
            }
            delay(30000)
        }
    }
    val prefs = remember { ctx.getSharedPreferences("nexos", Context.MODE_PRIVATE) }
    val sunny = MaterialShapes.Sunny.toShape()
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val cookie6 = MaterialShapes.Cookie6Sided.toShape()
    val clover = MaterialShapes.Clover4Leaf.toShape()

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- Perfil ----
        Panel(c.primaryContainer, c.onPrimaryContainer, sunny, Modifier.fillMaxWidth().aparece(0), Alignment.TopEnd, { ir(1) }) {
            val g = gh
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                val vuelta = giro(18000)
                Box(Modifier.size(108.dp), Alignment.Center) {
                    Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = vuelta }.background(c.primary.copy(alpha = 0.85f), sunny))
                    val img = avatar
                    if (img != null) Image(img, null, Modifier.size(86.dp).clip(cookie12), contentScale = ContentScale.Crop)
                    else Box(Modifier.size(86.dp).background(c.primaryContainer, cookie12), Alignment.Center) {
                        Text((g?.usuario?.firstOrNull() ?: 'N').uppercase(), style = MaterialTheme.typography.displaySmallEmphasized)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (g == null) {
                        Text("Conectando con GitHub…", style = MaterialTheme.typography.titleLarge)
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    } else {
                        Text(g.nombre.ifEmpty { g.usuario }, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${g.usuario}", style = MaterialTheme.typography.titleMedium)
                        if (g.bio.isNotEmpty()) Text(g.bio, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (g != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val f = c.onPrimaryContainer.copy(alpha = 0.10f)
                Pildora(g.repos, "repos", f, c.onPrimaryContainer, Modifier.weight(1f))
                Pildora(g.seguidores, "seguidores", f, c.onPrimaryContainer, Modifier.weight(1f))
                Pildora(g.siguiendo, "siguiendo", f, c.onPrimaryContainer, Modifier.weight(1f))
            }
        }

        // ---- Teléfono conectado (el de la terminal) ----
        Panel(c.secondaryContainer, c.onSecondaryContainer, cookie9, Modifier.fillMaxWidth().aparece(1), onClick = if (Sesion.conectado) null else ({ ir(3) })) {
            val t = tel
            if (!Sesion.conectado) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Insignia(Icons.Filled.PhoneAndroid, clover, c.onSecondaryContainer.copy(alpha = 0.14f), c.onSecondaryContainer, 64)
                    Column {
                        Text("Teléfono conectado", style = MaterialTheme.typography.titleLargeEmphasized)
                        Text("Conecta la terminal para ver su batería, almacenamiento y RAM.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (t == null) {
                Text("Teléfono conectado", style = MaterialTheme.typography.labelLarge)
                LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.size(118.dp), Alignment.Center) {
                        val pb = animado(t.bateria.coerceAtLeast(0) / 100f)
                        CircularWavyProgressIndicator(
                            progress = { pb }, modifier = Modifier.fillMaxSize(),
                            color = c.secondary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (t.bateria < 0) "—" else "${cuenta(t.bateria)}%", style = MaterialTheme.typography.headlineMediumEmphasized)
                            if (t.cargando) Icon(Icons.Filled.Bolt, "Cargando", Modifier.size(20.dp), tint = c.secondary)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Teléfono conectado", style = MaterialTheme.typography.labelLarge)
                        Text(t.modelo, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(t.android + " · encendido " + tiempo(t.encendido), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Almacenamiento · ${Formatter.formatShortFileSize(ctx, t.usado)} de ${Formatter.formatShortFileSize(ctx, t.total)}", style = MaterialTheme.typography.labelLarge)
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

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // ---- Terminal ----
            Panel(c.tertiaryContainer, c.onTertiaryContainer, clover, Modifier.weight(1f).fillMaxHeight().aparece(2), onClick = { ir(3) }) {
                Insignia(Icons.Filled.Terminal, cookie6, c.onTertiaryContainer.copy(alpha = 0.14f), c.onTertiaryContainer)
                Spacer(Modifier.height(6.dp))
                Text("Terminal", style = MaterialTheme.typography.titleLargeEmphasized)
                val viva = Sesion.conectado
                val p = rememberInfiniteTransition(label = "punto")
                val pa by p.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pa")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).graphicsLayer { alpha = if (viva) pa else 1f }.background(if (viva) Color(0xFF2E9E57) else c.error, CircleShape))
                    Text(if (viva) "Conectada" else "Sin conexión", style = MaterialTheme.typography.bodyLarge)
                }
                val host = prefs.getString("host", "") ?: ""
                val user = prefs.getString("user", "") ?: ""
                if (host.isNotEmpty()) Text("$user@$host", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                val cur by p.animateFloat(0f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "cur")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$ ", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                    Box(Modifier.size(9.dp, 18.dp).graphicsLayer { alpha = if (cur > 0.5f) 1f else 0f }.background(c.onTertiaryContainer))
                    Spacer(Modifier.weight(1f))
                    if (viva) Text(if (Terminales.lista.size == 1) "1 sesión" else "${Terminales.lista.size} sesiones", style = MaterialTheme.typography.labelMedium)
                }
            }
            // ---- Compilaciones en curso ----
            Panel(c.inverseSurface, c.inverseOnSurface, cookie12, Modifier.weight(1f).fillMaxHeight().aparece(3), Alignment.TopEnd, { ir(1) }) {
                val g = gh
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Insignia(Icons.Filled.PlayCircle, cookie9, c.inverseOnSurface.copy(alpha = 0.14f), c.inverseOnSurface)
                    Icon(Icons.Filled.ArrowOutward, null, Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                if (g == null) Text("…", style = MaterialTheme.typography.displayMediumEmphasized) else {
                    Text("${cuenta(g.enCurso)}", style = MaterialTheme.typography.displayMediumEmphasized)
                    Text(if (g.enCurso == 1) "compilando ahora" else "compilando ahora", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(10.dp).background(if (g.fallos > 0) Color(0xFFFF6B6B) else Color(0xFF4CD27F), CircleShape))
                        Text(if (g.fallos == 0) "Sin fallos" else if (g.fallos == 1) "1 con error" else "${g.fallos} con error", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // ---- Recientes ----
        val rec = gh?.recientes.orEmpty()
        if (rec.isNotEmpty()) Panel(c.surfaceContainerHigh, c.onSurface, cookie6, Modifier.fillMaxWidth().aparece(4)) {
            Text("Compilaciones recientes", style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.padding(bottom = 6.dp))
            rec.forEachIndexed { i, r ->
                val dot = when (r.ok) { 1 -> Color(0xFF2E9E57); 0 -> Color(0xFFE0A100); else -> c.error }
                val pulso = rememberInfiniteTransition(label = "rec")
                val pa by pulso.animateFloat(0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pa")
                Surface(
                    { ir(1) }, Modifier.fillMaxWidth().aparece(5 + i), shape = RoundedCornerShape(24.dp),
                    color = c.surfaceContainerHighest,
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(14.dp).graphicsLayer { alpha = if (r.ok == 0) pa else 1f }.background(dot, CircleShape))
                        Column(Modifier.weight(1f)) {
                            Text(r.repo, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(r.estado, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.ArrowOutward, null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
