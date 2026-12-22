@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador

import com.kuuzeeai.avisador.NBoton as Button
import com.kuuzeeai.avisador.NBotonT as FilledTonalButton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

data class Ej(val id: Long, val titulo: String, val sub: String, val st: String, val co: String, val num: Int = 0, val rama: String = "", val hace: String = "", val sha: String = "", val dur: String = "")
data class Paso(val n: String, val st: String, val co: String, val dur: String, val ini: String = "", val fin: String = "")
data class Trabajo(val n: String, val st: String, val co: String, val dur: String, val pasos: List<Paso>, val id: Long = 0, val ini: String = "", val fin: String = "")
class Fallo(val paso: String, val resumen: String, val completo: String)
data class Art(val id: Long, val n: String, val tam: Long, val exp: Boolean)
object Memoria { val ejs = java.util.concurrent.ConcurrentHashMap<String, List<Ej>>(); val dets = java.util.concurrent.ConcurrentHashMap<Long, Detalle>() }
/** Baja en segundo plano las ejecuciones de los repos de arriba, para que abran al instante. */
suspend fun precargar(ctx: android.content.Context, repos: List<String>) {
    for (r in repos) {
        if (Memoria.ejs.containsKey(r)) continue
        withContext(Dispatchers.IO) { runCatching { Memoria.ejs[r] = parseRuns(Gh.get(ctx, "/repos/$r/actions/runs?per_page=30")) } }
    }
}
data class Detalle(val titulo: String, val sub: String, val st: String, val co: String, val prog: Int, val trabajos: List<Trabajo>, val arts: List<Art> = emptyList(), val dur: String = "")

private fun parseRuns(s: String): List<Ej> {
    val a = JSONObject(s).getJSONArray("workflow_runs")
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Ej(o.getLong("id"), o.str("display_title"),
            "${o.str("name")} #${o.optInt("run_number")} · ${o.str("head_branch")} · ${Gh.ago(o.str("created_at"))}",
            o.str("status"), o.str("conclusion"), o.optInt("run_number"), o.str("head_branch"), Gh.ago(o.str("created_at")), o.str("head_sha"), Gh.dur(o.str("run_started_at"), o.str("updated_at")))
    }
}

private fun parseArts(s: String): List<Art> {
    val a = JSONObject(s).getJSONArray("artifacts")
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Art(o.getLong("id"), o.str("name"), o.optLong("size_in_bytes"), o.optBoolean("expired"))
    }
}

/** APK de la release de esa ejecución (tag que termina en su número); id -1 la marca como release. */
private fun releaseArts(ctx: android.content.Context, repo: String, run: Long): List<Art> {
    val n = JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$run")).optInt("run_number")
    val rs = org.json.JSONArray(Gh.get(ctx, "/repos/$repo/releases?per_page=30"))
    for (k in 0 until rs.length()) {
        val r = rs.getJSONObject(k)
        if (!r.optString("tag_name").endsWith("-$n")) continue
        val aa = r.optJSONArray("assets") ?: continue
        return (0 until aa.length()).map { aa.getJSONObject(it) }.filter { it.optString("name").endsWith(".apk") }
            .map { Art(-1L, it.optString("name") + " (release)", it.optLong("size"), false) }
    }
    return emptyList()
}

private fun parseDetalle(run: JSONObject, jobs: JSONObject): Detalle {
    val js = jobs.getJSONArray("jobs")
    val ts = (0 until js.length()).map { i ->
        val j = js.getJSONObject(i)
        val ss = j.optJSONArray("steps")
        val ps = if (ss == null) emptyList() else (0 until ss.length()).map { k ->
            val p = ss.getJSONObject(k)
            Paso(p.str("name"), p.str("status"), p.str("conclusion"), Gh.dur(p.str("started_at"), p.str("completed_at")), p.str("started_at"), p.str("completed_at"))
        }
        Trabajo(j.str("name"), j.str("status"), j.str("conclusion"), Gh.dur(j.str("started_at"), j.str("completed_at")), ps, j.optLong("id"), j.str("started_at"), j.str("completed_at"))
    }
    return Detalle(run.str("display_title"), "${run.str("name")} #${run.optInt("run_number")} · ${run.str("head_branch")}",
        run.str("status"), run.str("conclusion"), Gh.progress(jobs), ts, dur = Gh.dur(run.str("run_started_at"), run.str("updated_at")))
}

private val SELLO = Regex("^\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?")
private val MARCA = Regex("^(e: |error(\\[|:)|FAILURE: |\\* What went wrong|Process completed)", RegexOption.IGNORE_CASE)

/** Saca del registro de un trabajo la parte donde empieza el error: un resumen corto y el bloque completo. */
private fun extraerFallo(log: String, t: Trabajo): Fallo {
    val l = log.lines()
        .map { it.replace(SELLO, "").replace("##[error]", "").replace(Regex("(file://)?/home/runner/work/[^/]+/[^/]+/"), "") }
        .filterNot { it.startsWith("##[group]") || it.startsWith("##[endgroup]") }
    val i = l.indexOfFirst { MARCA.containsMatchIn(it) }
    val desde = if (i < 0) maxOf(0, l.size - 40) else maxOf(0, i - 1)
    val sec = l.subList(desde, minOf(l.size, desde + 120)).filter { it.isNotBlank() }
    val paso = t.pasos.firstOrNull { it.co == "failure" }?.n ?: t.n
    return Fallo(paso, sec.take(12).joinToString("\n"), sec.joinToString("\n"))
}

@Composable
private fun TarjetaFallo(repo: String, run: Long, titulo: String, f: Fallo, alIa: () -> Unit, corto: Boolean = false) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val sc = rememberCoroutineScope()
    var pensando by remember { mutableStateOf(false) }
    var subiendo by remember { mutableStateOf(false) }
    var prop by remember { mutableStateOf<Arreglo.Propuesta?>(null) }
    var motivo by remember { mutableStateOf<String?>(null) }
    val arreglar: (String) -> Unit = { previo ->
        if (Ia.activo(ctx).isBlank()) motivo = "Primero conecta una IA"
        else sc.launch {
            pensando = true; motivo = null
            val r = withContext(Dispatchers.IO) { runCatching { Arreglo.proponer(ctx, repo, run, f, previo) } }
            pensando = false
            r.onSuccess { prop = it }.onFailure { motivo = it.message ?: "Error desconocido" }
        }
    }
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
    val mt = motivo
    androidx.compose.animation.AnimatedVisibility(visible = mt != null) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.inverseSurface, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(24.dp))) {
            Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
                Text(mt.orEmpty(), color = c.inverseOnSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = alIa) { Text("Cambiar modelo", color = c.inversePrimary) }
                    androidx.compose.material3.IconButton(enabled = !pensando, onClick = {
                        val m = mt.orEmpty()
                        arreglar(if (m.startsWith("La IA") || m.startsWith("Un cambio")) m else "")
                    }) { Icon(painterResource(R.drawable.ic_reintentar), "Reintentar", tint = c.inversePrimary) }
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(28.dp), color = c.errorContainer, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(28.dp))) {
        Column(Modifier.padding(20.dp)) {
            Text("Dónde falló", style = MaterialTheme.typography.titleMediumEmphasized, color = c.onErrorContainer)
            Text(f.paso, style = MaterialTheme.typography.bodySmall, color = c.onErrorContainer.copy(alpha = 0.8f))
            Spacer(Modifier.height(10.dp))
            Text(
                f.resumen, color = c.onErrorContainer, maxLines = 5, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    val cb = ctx.getSystemService(ClipboardManager::class.java)
                    cb.setPrimaryClip(ClipData.newPlainText("error", "$repo · $titulo\nPaso: ${f.paso}\n\n${f.completo}"))
                    Toast.makeText(ctx, "Error copiado", Toast.LENGTH_SHORT).show()
                }) { Text("Copiar") }
                Button(enabled = !pensando, onClick = { arreglar("") }                ) { if (pensando) LoadingIndicator(Modifier.size(24.dp)) else Text("Arreglar con IA") }
            }
        }
    }
    }
    val p = prop
    if (p != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!subiendo) prop = null },
        title = { Text(if (p.cambios.isEmpty()) "La IA no pudo arreglarlo" else "Arreglo propuesto" + Arreglo.numero(ctx, repo).let { if (it > 1) " · intento $it" else "" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(p.resumen)
                for (x in p.cambios) {
                    Spacer(Modifier.height(10.dp))
                    Text(x.ruta, style = MaterialTheme.typography.labelMedium)
                    Text("− " + x.buscar.take(300) + "\n+ " + x.reemplazo.take(300), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp))
                }
            }
        },
        confirmButton = {
            if (p.cambios.isNotEmpty()) TextButton(enabled = !subiendo, onClick = {
                sc.launch {
                    subiendo = true
                    val e = withContext(Dispatchers.IO) { Arreglo.subir(ctx, repo, p).also { if (it == null) Arreglo.registrar(ctx, repo, p) } }
                    subiendo = false
                    prop = null
                    Toast.makeText(ctx, e ?: "Subido: compilando de nuevo", Toast.LENGTH_LONG).show()
                }
            }) { Text(if (subiendo) "Subiendo…" else "Aplicar y compilar") }
        },
        dismissButton = { TextButton(enabled = !subiendo, onClick = { prop = null }) { Text(if (p.cambios.isEmpty()) "Cerrar" else "Cancelar") } }
    )
}

@Composable
private fun FilaArchivo(repo: String, a: Art, run: Long = 0L) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var estado by remember { mutableStateOf<String?>(null) }
    var bajando by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(28.dp))) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(c.tertiaryContainer, MaterialShapes.Cookie6Sided.toShape()), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_descargar), null, tint = c.onTertiaryContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(a.n, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    estado ?: if (a.exp) "Vencido" else String.format(java.util.Locale.US, "%.1f MB", a.tam / 1048576.0),
                    style = MaterialTheme.typography.bodySmall, color = if (estado != null) c.error else c.onSurfaceVariant
                )
            }
            if (!a.exp) FilledTonalButton(onClick = {
                if (!bajando) scope.launch {
                    bajando = true; estado = null
                    estado = withContext(Dispatchers.IO) { runCatching { if (a.id < 0) Instalar.release(ctx, repo, run) else Instalar.bajar(ctx, repo, a.id, a.n, run) }.getOrElse { it.message ?: "Error" } }
                    bajando = false
                }
            }) { if (bajando) LoadingIndicator(Modifier.size(24.dp)) else Text("Instalar") }
        }
    }
}

@Composable
private fun Cabecera(titulo: String, alVolver: () -> Unit) = Barra(titulo, alVolver)

@Composable
private fun pie(): Dp = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
private fun CuadroEjecucion(e: Ej, i: Int, grande: Boolean, alTocar: () -> Unit, alCodigo: () -> Unit, alBorrar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (fondo, tinta) = when {
        e.st != "completed" -> Pair(c.secondaryContainer, c.onSecondaryContainer)
        e.co == "success" -> Pair(c.primaryContainer, c.onPrimaryContainer)
        e.co == "failure" || e.co == "timed_out" -> Pair(c.errorContainer, c.onErrorContainer)
        else -> Pair(c.surfaceContainerHigh, c.onSurface)
    }
    val blob = remember(i % 3) { when (i % 3) { 0 -> MaterialShapes.Cookie9Sided; 1 -> MaterialShapes.SoftBurst; else -> MaterialShapes.Cookie12Sided } }.toShape()
    val tam = Modifier.fillMaxWidth().then(if (grande) Modifier.height(200.dp) else Modifier.aspectRatio(0.82f))
    val pad = if (grande) 20.dp else 12.dp
    var menu by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(if (grande) 36.dp else 24.dp)
    Box {
    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Descargar código") }, onClick = { menu = false; alCodigo() })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Eliminar") }, onClick = { menu = false; alBorrar() })
    }
    Surface(shape = forma, color = fondo, modifier = tam.neu(forma).clip(forma).combinedClickable(onClick = alTocar, onLongClick = { menu = true })) {
        Box(Modifier.fillMaxSize()) {
            val g = if (grande) 150.dp else 84.dp
            if (!LocalNeu.current) Box(Modifier.align(Alignment.BottomEnd).offset(x = g / 3, y = g / 3).size(g).background(tinta.copy(alpha = 0.08f), blob))
            Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.SpaceBetween) {
                Insignia(e.st, e.co, if (grande) 46.dp else 30.dp)
                Column {
                    Text(
                        e.titulo, color = tinta, overflow = TextOverflow.Ellipsis,
                        style = if (grande) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.labelLarge,
                        maxLines = if (grande) 2 else 2
                    )
                    val s2 = if (grande) "#${e.num} · ${e.rama} · ${e.hace}" else "#${e.num} · ${e.hace}"
                    Text(s2, style = if (grande) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall, color = tinta.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Gh.resumen(e.st, e.co, !grande, e.dur), style = if (grande) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall, color = tinta.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    }
}

/** Como entrar a Actions en GitHub: lista de ejecuciones del repositorio (se actualiza sola). */
@Composable
fun Ejecuciones(repo: String, alVolver: () -> Unit, alAbrir: (Long) -> Unit) {
    val ctx = LocalContext.current
    var lista by remember(repo) { mutableStateOf<List<Ej>?>(Memoria.ejs[repo]) }
    var error by remember(repo) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var porBorrar by remember { mutableStateOf<Ej?>(null) }
    porBorrar?.let { b ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text("¿Eliminar #${b.num}?") },
            text = { Text("Se borra esta ejecución de GitHub Actions y sus archivos. No se puede deshacer.") },
            confirmButton = { TextButton(onClick = {
                porBorrar = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) { Core.borrar(Gh.token(ctx), repo, b.id.toString()) }
                    if (r.startsWith("ERR:")) Toast.makeText(ctx, r.drop(4), Toast.LENGTH_LONG).show()
                    else { lista = lista?.filter { it.id != b.id }; Memoria.ejs[repo] = lista ?: emptyList(); Toast.makeText(ctx, "Eliminada", Toast.LENGTH_SHORT).show() }
                }
            }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { porBorrar = null }) { Text("Cancelar") } }
        )
    }
    LaunchedEffect(repo) {
        while (true) {
            val r = withContext(Dispatchers.IO) { runCatching { parseRuns(Gh.get(ctx, "/repos/$repo/actions/runs?per_page=30")) } }
            r.onSuccess { lista = it; Memoria.ejs[repo] = it; error = null }.onFailure { error = it.message ?: "Error" }
            delay(10000)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera(repo.substringAfter('/'), alVolver)
        val l = lista
        if (l == null && error == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
        else LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = pie()),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (error != null) item(span = { GridItemSpan(maxLineSpan) }) { Aviso(error ?: "", {}) }
            if (l != null && l.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Este repositorio no tiene ejecuciones de Actions.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
            if (l != null) gridItemsIndexed(
                l, key = { _, e -> e.id },
                span = { i, e -> if (i == 0 || e.st != "completed") GridItemSpan(maxLineSpan) else GridItemSpan(1) }
            ) { i, e ->
                Entrada(i, e.id) { CuadroEjecucion(e, i, i == 0 || e.st != "completed", { alAbrir(e.id) }, {
                    Toast.makeText(ctx, "Bajando código…", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Codigo.bajar(ctx, repo, e.sha) }.getOrElse { it.message ?: "Error" } }
                        Toast.makeText(ctx, r ?: "Guardado en Descargas", Toast.LENGTH_LONG).show()
                    }
                }, { porBorrar = e }) }
            }
        }
    }
}

/** Una ejecución: progreso en vivo y trabajos con sus pasos. */
@Composable
fun Ejecucion(repo: String, id: Long, alIa: () -> Unit, alVolver: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var d by remember(id) { mutableStateOf<Detalle?>(Memoria.dets[id]) }
    var fallo by remember(id) { mutableStateOf<Fallo?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var tick by remember(id) { mutableStateOf(0) }
    var accion by remember(id) { mutableStateOf(false) }
    val ahora by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { delay(1000); if (d?.st != "completed") value = System.currentTimeMillis() } }
    val sc = rememberCoroutineScope()
    LaunchedEffect(id, tick) {
        while (true) {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val det = parseDetalle(JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$id")), JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$id/jobs")))
                    if (det.st == "completed") det.copy(arts = runCatching { parseArts(Gh.get(ctx, "/repos/$repo/actions/runs/$id/artifacts")) }.getOrDefault(emptyList()) + runCatching { releaseArts(ctx, repo, id) }.getOrDefault(emptyList())) else det
                }
            }
            r.onSuccess { d = it; Memoria.dets[id] = it; error = null }.onFailure { error = it.message ?: "Error" }
            if (r.getOrNull()?.st == "completed") break
            delay(5000)
        }
    }
    LaunchedEffect(d?.st, d?.co) {
        val x = d
        if (x != null && x.st == "completed" && x.co == "failure" && fallo == null) {
            val t = x.trabajos.firstOrNull { it.co == "failure" }
            if (t != null && t.id != 0L) {
                val log = withContext(Dispatchers.IO) { Core.log(Gh.token(ctx), repo, t.id.toString()) }
                if (!log.startsWith("ERR:")) fallo = extraerFallo(log, t)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Ejecución", alVolver)
        val x = d
        if (x == null && error == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = pie()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (error != null) item { Aviso(error ?: "", {}) }
            if (x != null) {
                item {
                    Surface(shape = RoundedCornerShape(32.dp), color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(32.dp))) {
                        Column(Modifier.padding(24.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Insignia(x.st, x.co, 56.dp)
                                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                    Text(x.titulo, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(x.sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(Gh.resumen(x.st, x.co, false, x.dur), style = MaterialTheme.typography.titleMedium)
                            if (x.st != "completed") {
                                Spacer(Modifier.height(12.dp))
                                if (x.prog >= 0) LinearWavyProgressIndicator(progress = { x.prog / 100f }, modifier = Modifier.fillMaxWidth())
                                else LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(if (x.prog >= 0) "Compilando: ${x.prog}%" else "Compilando…", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                            }
                            Spacer(Modifier.height(12.dp))
                            FilledTonalButton(onClick = {
                                if (!accion) sc.launch {
                                    accion = true
                                    val e = withContext(Dispatchers.IO) {
                                        Acc.post(ctx, "/repos/$repo/actions/runs/$id/" + if (x.st != "completed") "cancel" else "rerun")
                                    }
                                    if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_LONG).show() else { delay(2500); tick++ }
                                    accion = false
                                }
                            }) { if (accion) LoadingIndicator(Modifier.size(24.dp)) else Text(if (x.st != "completed") "Cancelar compilación" else "Volver a compilar") }
                        }
                    }
                }
                val f = fallo
                if (f != null) item { TarjetaFallo(repo, id, x.titulo, f, alIa) }
                if (x.arts.isNotEmpty()) {
                    item { Text("Archivos", style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) }
                    items(x.arts, key = { "${it.id}${it.n}" }) { a -> FilaArchivo(repo, a, id) }
                }
                itemsIndexed(x.trabajos) { i, t ->
                    Entrada(i, "j${id}${t.n}") {
                        Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(28.dp)).animateContentSize()) {
                            Column(Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Insignia(t.st, t.co, 40.dp)
                                    Text(t.n, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (t.fin.isEmpty() && t.ini.isNotEmpty()) Gh.dur(t.ini, t.fin, ahora) else t.dur, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                                }
                                t.pasos.forEach { p ->
                                    val (sym, col) = Gh.state(p.st, p.co)
                                    Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(sym, color = Color(col), modifier = Modifier.padding(end = 12.dp))
                                        Text(p.n, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (p.fin.isEmpty() && p.ini.isNotEmpty()) Gh.dur(p.ini, p.fin, ahora) else p.dur, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
