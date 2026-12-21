@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kuuzeeai.avisador.Gh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class Tel(
    val modelo: String, val android: String, val bateria: Int, val cargando: Boolean,
    val libre: Long, val total: Long, val ramLibre: Long, val ramTotal: Long,
)

private data class GhInfo(val usuario: String, val repos: Int, val ultimo: String, val estado: String)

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
    val repos = u.optInt("public_repos") + u.optInt("owned_private_repos")
    var ultimo = ""
    var estado = ""
    val r = org.json.JSONArray(Gh.get(c, "/user/repos?sort=pushed&per_page=1"))
    if (r.length() > 0) {
        val full = r.getJSONObject(0).getString("full_name")
        ultimo = full.substringAfter('/')
        val runs = JSONObject(Gh.get(c, "/repos/$full/actions/runs?per_page=1")).getJSONArray("workflow_runs")
        if (runs.length() > 0) {
            val o = runs.getJSONObject(0)
            estado = Gh.label(o.optString("status"), o.optString("conclusion"), false) + " · " + Gh.ago(o.optString("updated_at"))
        }
    }
    return GhInfo(u.optString("login"), repos, ultimo, estado)
}

@Composable
private fun Tarjeta(titulo: String, icono: ImageVector, tone: Tone, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) {
    val cuerpo: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ShapeIcon(icono, tone, MaterialShapes.Cookie9Sided.toShape())
            Spacer(Modifier.height(10.dp))
            Text(titulo, style = MaterialTheme.typography.headlineSmall)
            contenido()
        }
    }
    if (onClick != null) Surface(onClick, modifier, shape = RoundedCornerShape(32.dp), color = tone.back(), contentColor = tone.front(), content = cuerpo)
    else Surface(modifier, shape = RoundedCornerShape(32.dp), color = tone.back(), contentColor = tone.front(), content = cuerpo)
}

@Composable
fun Inicio(ir: (Int) -> Unit) {
    val ctx = LocalContext.current
    var tel by remember { mutableStateOf<Tel?>(null) }
    var gh by remember { mutableStateOf<GhInfo?>(null) }
    LaunchedEffect(Unit) { while (true) { tel = withContext(Dispatchers.IO) { runCatching { leerTel(ctx) }.getOrNull() }; delay(5000) } }
    LaunchedEffect(Unit) { while (true) { gh = withContext(Dispatchers.IO) { runCatching { leerGh(ctx) }.getOrNull() } ?: gh; delay(30000) } }
    val prefs = remember { ctx.getSharedPreferences("nexos", Context.MODE_PRIVATE) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Nexus", style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(bottom = 4.dp))

        Tarjeta("Teléfono", Icons.Filled.PhoneAndroid, Blue, Modifier.fillMaxWidth().aparece(0)) {
            val t = tel
            if (t == null) Text("Leyendo…") else {
                Text("${t.modelo} · ${t.android}", style = MaterialTheme.typography.bodyLarge)
                Text("Batería ${t.bateria}%" + if (t.cargando) " · cargando" else "")
                LinearProgressIndicator({ t.bateria / 100f }, Modifier.fillMaxWidth())
                val usado = t.total - t.libre
                Text("Almacenamiento ${Formatter.formatShortFileSize(ctx, usado)} de ${Formatter.formatShortFileSize(ctx, t.total)}")
                LinearProgressIndicator({ usado.toFloat() / t.total.coerceAtLeast(1) }, Modifier.fillMaxWidth())
                val ram = t.ramTotal - t.ramLibre
                Text("RAM ${Formatter.formatShortFileSize(ctx, ram)} de ${Formatter.formatShortFileSize(ctx, t.ramTotal)}")
                LinearProgressIndicator({ ram.toFloat() / t.ramTotal.coerceAtLeast(1) }, Modifier.fillMaxWidth())
            }
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tarjeta("Terminal", Icons.Filled.Terminal, Green, Modifier.weight(1f).fillMaxHeight().aparece(1), { ir(3) }) {
                Text(if (Sesion.conectado) "Conectada" else "Sin conexión", style = MaterialTheme.typography.bodyLarge)
                val host = prefs.getString("host", "") ?: ""
                val user = prefs.getString("user", "") ?: ""
                if (host.isNotEmpty()) Text("$user@$host")
                if (Sesion.conectado) Text(if (Terminales.lista.size == 1) "1 sesión" else "${Terminales.lista.size} sesiones")
            }
            Tarjeta("GitHub", Icons.Filled.Code, Purple, Modifier.weight(1f).fillMaxHeight().aparece(2), { ir(1) }) {
                val g = gh
                if (g == null) Text("Leyendo…") else {
                    Text("@${g.usuario}", style = MaterialTheme.typography.bodyLarge)
                    Text(if (g.repos == 1) "1 repositorio" else "${g.repos} repositorios")
                    if (g.ultimo.isNotEmpty()) Text("Último: ${g.ultimo}")
                    if (g.estado.isNotEmpty()) Text(g.estado)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tarjeta("Actions", Icons.Filled.PlayCircle, Sand, Modifier.weight(1f).aparece(3), { ir(1) }) { Text("Compilaciones y APK") }
            Tarjeta("Archivos", Icons.Filled.Folder, Cyan, Modifier.weight(1f).aparece(4), { ir(2) }) { Text("Explorar y mover") }
        }
    }
}
