@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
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
    val libre: Long, val total: Long, val ramLibre: Long, val ramTotal: Long,
)

private data class GhInfo(
    val usuario: String, val nombre: String, val bio: String, val avatar: String,
    val repos: Int, val seguidores: Int, val siguiendo: Int,
    val ultimo: String, val estado: String, val ok: Int, // ok: 1 bien, 0 en curso, -1 falló
)

private object InicioCache { var gh: GhInfo? = null; var avatar: ImageBitmap? = null }

private fun leerTel(c: Context): Tel {
    val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val nivel = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
    val escala = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val st = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val sf = StatFs(Environment.getDataDirectory().path)
    val mi = ActivityManager.MemoryInfo()
    c.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
    return Tel(
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", "Android ${Build.VERSION.RELEASE}",
        nivel * 100 / escala.coerceAtLeast(1), st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
        sf.availableBytes, sf.totalBytes, mi.availMem, mi.totalMem,
    )
}

private fun leerGh(c: Context): GhInfo {
    val u = JSONObject(Gh.get(c, "/user"))
    var ultimo = ""; var estado = ""; var ok = 0
    val r = org.json.JSONArray(Gh.get(c, "/user/repos?sort=pushed&per_page=1"))
    if (r.length() > 0) {
        val full = r.getJSONObject(0).getString("full_name")
        ultimo = full.substringAfter('/')
        val runs = JSONObject(Gh.get(c, "/repos/$full/actions/runs?per_page=1")).getJSONArray("workflow_runs")
        if (runs.length() > 0) {
            val o = runs.getJSONObject(0)
            val st = o.optString("status"); val co = o.optString("conclusion")
            estado = Gh.label(st, co, false) + " · " + Gh.ago(o.optString("updated_at"))
            ok = if (st != "completed") 0 else if (co == "success") 1 else -1
        }
    }
    return GhInfo(
        u.optString("login"), u.optString("name").takeIf { it != "null" } ?: "", u.optString("bio").takeIf { it != "null" } ?: "",
        u.optString("avatar_url"), u.optInt("public_repos") + u.optInt("owned_private_repos"),
        u.optInt("followers"), u.optInt("following"), ultimo, estado, ok,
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

private fun saludo(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches"
}

@Composable
fun Inicio(ir: (Int) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var tel by remember { mutableStateOf<Tel?>(null) }
    var gh by remember { mutableStateOf(InicioCache.gh) }
    var avatar by remember { mutableStateOf(InicioCache.avatar) }
    LaunchedEffect(Unit) { while (true) { tel = withContext(Dispatchers.IO) { runCatching { leerTel(ctx) }.getOrNull() }; delay(5000) } }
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
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).aparece(0)) {
            Text(saludo(), style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant)
            Text("Nexus", style = MaterialTheme.typography.displaySmallEmphasized)
        }

        // ---- Perfil ----
        Panel(c.primaryContainer, c.onPrimaryContainer, sunny, Modifier.fillMaxWidth().aparece(1), Alignment.TopEnd, { ir(1) }) {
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

        // ---- Teléfono ----
        Panel(c.secondaryContainer, c.onSecondaryContainer, cookie9, Modifier.fillMaxWidth().aparece(2)) {
            val t = tel
            if (t == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth()) else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.size(118.dp), Alignment.Center) {
                        val pb = animado(t.bateria / 100f)
                        CircularWavyProgressIndicator(
                            progress = { pb }, modifier = Modifier.fillMaxSize(),
                            color = c.secondary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${cuenta(t.bateria)}%", style = MaterialTheme.typography.headlineMediumEmphasized)
                            if (t.cargando) Icon(Icons.Filled.Bolt, "Cargando", Modifier.size(20.dp), tint = c.secondary)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Teléfono", style = MaterialTheme.typography.labelLarge)
                        Text(t.modelo, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(t.android + if (t.cargando) " · cargando" else "", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val usado = t.total - t.libre
                Text("Almacenamiento · ${Formatter.formatShortFileSize(ctx, usado)} de ${Formatter.formatShortFileSize(ctx, t.total)}", style = MaterialTheme.typography.labelLarge)
                val pu = animado(usado.toFloat() / t.total.coerceAtLeast(1))
                LinearWavyProgressIndicator(
                    progress = { pu }, modifier = Modifier.fillMaxWidth(),
                    color = c.secondary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                )
                Spacer(Modifier.height(4.dp))
                val ram = t.ramTotal - t.ramLibre
                Text("RAM · ${Formatter.formatShortFileSize(ctx, ram)} de ${Formatter.formatShortFileSize(ctx, t.ramTotal)}", style = MaterialTheme.typography.labelLarge)
                val pr = animado(ram.toFloat() / t.ramTotal.coerceAtLeast(1))
                LinearWavyProgressIndicator(
                    progress = { pr }, modifier = Modifier.fillMaxWidth(),
                    color = c.tertiary, trackColor = c.onSecondaryContainer.copy(alpha = 0.12f),
                )
            }
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // ---- Terminal ----
            Panel(c.tertiaryContainer, c.onTertiaryContainer, clover, Modifier.weight(1f).fillMaxHeight().aparece(3), onClick = { ir(3) }) {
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
            // ---- Última compilación ----
            Panel(c.inverseSurface, c.inverseOnSurface, cookie12, Modifier.weight(1f).fillMaxHeight().aparece(4), Alignment.TopEnd, { ir(1) }) {
                val g = gh
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Insignia(Icons.Filled.Code, cookie9, c.inverseOnSurface.copy(alpha = 0.14f), c.inverseOnSurface)
                    Icon(Icons.Filled.ArrowOutward, null, Modifier.size(22.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Última compilación", style = MaterialTheme.typography.labelLarge)
                if (g == null || g.ultimo.isEmpty()) Text("Sin datos", style = MaterialTheme.typography.titleLargeEmphasized) else {
                    Text(g.ultimo, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.weight(1f))
                    val dot = when (g.ok) { 1 -> Color(0xFF4CD27F); 0 -> Color(0xFFFFC145); else -> Color(0xFFFF6B6B) }
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(top = 6.dp).size(10.dp).background(dot, CircleShape))
                        Text(g.estado, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // ---- Accesos ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Acceso("Actions", Icons.Filled.PlayCircle, clover, c.primary, c.onPrimary, Modifier.weight(1f).aparece(5)) { ir(1) }
            Acceso("Archivos", Icons.Filled.Folder, cookie6, c.tertiary, c.onTertiary, Modifier.weight(1f).aparece(6)) { ir(2) }
        }
    }
}

@Composable
private fun Acceso(nombre: String, icono: ImageVector, forma: Shape, fondo: Color, frente: Color, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Surface(
        onClick, modifier.pulsa(src), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        interactionSource = src,
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Insignia(icono, forma, fondo, frente, 52)
            Text(nombre, style = MaterialTheme.typography.titleMediumEmphasized)
        }
    }
}
