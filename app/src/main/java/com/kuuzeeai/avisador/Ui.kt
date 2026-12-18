@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class Repo(
    val n: String, val priv: Boolean, val desc: String, val lang: String, val pushed: String,
    val st: String, val co: String, val branch: String, val titulo: String, val creado: String, val id: Long = 0L
)

fun parseRepos(s: String): List<Repo> {
    val a = JSONArray(s)
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Repo(o.str("n"), o.optBoolean("p"), o.str("d"), o.str("l"), o.str("t"),
            o.str("s"), o.str("c"), o.str("b"), o.str("h"), o.str("u"), o.optLong("i"))
    }.sortedByDescending { maxOf(it.creado, it.pushed) }
}

@Composable
fun AvTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val modo = Apariencia.modo(ctx)
    val pal = Apariencia.paleta(ctx)
    val dark = when (modo) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
    val base = if (pal > 0) esquemaPaleta(PALETAS[pal].tono, dark)
    else if (Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx) }
    else if (dark) darkColorScheme() else lightColorScheme()
    val colors = if (modo == 3) base.negroPuro() else base
    val view = LocalView.current
    SideEffect {
        val w = (ctx as? Activity)?.window
        if (w != null) {
            val ic = WindowCompat.getInsetsController(w, view)
            ic.isAppearanceLightStatusBars = !dark
            ic.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), content = content)
}

/** Aparece subiendo con un resorte; solo las primeras tarjetas, en cascada. */
@Composable
fun Entrada(i: Int, content: @Composable () -> Unit) {
    if (i >= 10) { content(); return }
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(i * 45L)
        p.animateTo(1f, spring(0.75f, Spring.StiffnessLow))
    }
    Box(Modifier.graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = (1f - p.value) * 56f }) { content() }
}

/** Estado de una ejecución como forma Material: gira mientras compila. */
@Composable
fun Insignia(st: String, co: String, tam: Dp = 48.dp) {
    val vacio = st.isEmpty()
    val (sym, argb) = if (vacio) Pair("–", Gh.DIM) else Gh.state(st, co)
    val col = Color(argb)
    val activo = !vacio && st != "completed"
    val forma = when {
        vacio -> MaterialShapes.Circle
        activo -> MaterialShapes.Sunny
        co == "success" -> MaterialShapes.Cookie9Sided
        co == "failure" || co == "timed_out" || co == "startup_failure" -> MaterialShapes.SoftBurst
        else -> MaterialShapes.Circle
    }.toShape()
    val rot by rememberInfiniteTransition(label = "giro").animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "g")
    Box(Modifier.size(tam), Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = if (activo) rot else 0f }.background(col.copy(alpha = 0.22f), forma))
        Text(sym, color = col, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun Fila(st: String, co: String, t1: String, t2: String, modifier: Modifier = Modifier, alTocar: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme
    val cont: @Composable () -> Unit = {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Insignia(st, co)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(t1, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t2.isNotEmpty()) Text(t2, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val forma = RoundedCornerShape(28.dp)
    if (alTocar != null) Surface(onClick = alTocar, shape = forma, color = c.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) { cont() }
    else Surface(shape = forma, color = c.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) { cont() }
}

@Composable
fun BotonAtras(alVolver: () -> Unit) {
    FilledTonalIconButton(onClick = alVolver, modifier = Modifier.padding(start = 8.dp).size(52.dp)) {
        Icon(painterResource(R.drawable.ic_atras), contentDescription = "Atrás")
    }
}

@Composable
fun Aviso(msg: String, alReintentar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = c.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(msg, color = c.onErrorContainer, style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = alReintentar) { Text("Reintentar") }
        }
    }
}

/** Pantalla para pegar el token y conectar con GitHub. */
@Composable
fun Conectar(alConectar: (String) -> Unit, alVolver: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var t by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var cargando by remember { mutableStateOf(false) }
    val rot by rememberInfiniteTransition(label = "giro").animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "g")
    val entra = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entra.animateTo(1f, spring(0.55f, Spring.StiffnessLow)) }
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), Alignment.Center) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp).graphicsLayer { scaleX = entra.value; scaleY = entra.value }, Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = rot }.background(c.primaryContainer, MaterialShapes.Cookie12Sided.toShape()))
                Icon(painterResource(R.drawable.ic_llave), null, Modifier.size(52.dp), tint = c.onPrimaryContainer)
            }
            Spacer(Modifier.height(24.dp))
            Text("Conecta con GitHub", style = MaterialTheme.typography.headlineLargeEmphasized, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Pega un token (GitHub → Settings → Developer settings → Personal access tokens). Fine-grained: todos los repositorios, solo lectura en Actions y Metadata. Clásico: scope repo.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            val e = err
            OutlinedTextField(
                value = t, onValueChange = { t = it; err = null }, singleLine = true,
                label = { Text("Token") }, visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(20.dp), isError = err != null,
                supportingText = if (e != null) { { Text(e) } } else null,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (t.isNotBlank() && !cargando) scope.launch {
                        cargando = true; err = null
                        val r = withContext(Dispatchers.IO) { Core.get(t.trim(), "/user") }
                        cargando = false
                        if (r.startsWith("ERR:")) err = r.drop(4) else alConectar(t.trim())
                    }
                },
                shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                if (cargando) LoadingIndicator(Modifier.size(32.dp), color = c.onPrimary)
                else Text("Conectar", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (alVolver != null) Box(Modifier.align(Alignment.TopStart).padding(top = 8.dp)) { BotonAtras(alVolver) }
    }
}

@Composable
class AccRepo(val oculto: Boolean, val fijar: () -> Unit, val ocultar: () -> Unit, val codigo: () -> Unit, val instalar: () -> Unit)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CuadroRepo(r: Repo, i: Int, fijo: Boolean, estado: Int, instalando: Boolean, acc: AccRepo, alTocar: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val (fondo, tinta) = when (i % 3) {
        0 -> Pair(c.primaryContainer, c.onPrimaryContainer)
        1 -> Pair(c.secondaryContainer, c.onSecondaryContainer)
        else -> Pair(c.tertiaryContainer, c.onTertiaryContainer)
    }
    val blob = when (i % 4) {
        0 -> MaterialShapes.Cookie12Sided
        1 -> MaterialShapes.Cookie9Sided
        2 -> MaterialShapes.SoftBurst
        else -> MaterialShapes.Sunny
    }.toShape()
    val alto = if (i == 0) 200.dp else listOf(176, 224, 192, 240)[(i - 1) % 4].dp
    val sub = (if (r.st.isEmpty()) "Sin ejecuciones" else "${Gh.label(r.st, r.co)} · ${Gh.ago(r.creado)}") +
        "\n" + listOf(if (r.priv) "Privado" else "Público", r.lang).filter { it.isNotEmpty() }.joinToString(" · ")
    Surface(shape = RoundedCornerShape(36.dp), color = fondo, modifier = Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(36.dp)).combinedClickable(onClick = alTocar, onLongClick = { menu = true })) {
        Box(Modifier.fillMaxSize()) {
            if (r.co == "success" && r.id != 0L) {
                FilledTonalIconButton(onClick = acc.instalar, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(40.dp).zIndex(1f)) {
                    if (instalando) LoadingIndicator(Modifier.size(24.dp)) else Icon(painterResource(R.drawable.ic_descargar), "Instalar la última", Modifier.size(20.dp))
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (fijo) "Quitar de fijados" else "Fijar arriba") }, onClick = { menu = false; acc.fijar() })
                DropdownMenuItem(text = { Text(if (acc.oculto) "Mostrar de nuevo" else "Ocultar") }, onClick = { menu = false; acc.ocultar() })
                DropdownMenuItem(text = { Text("Descargar código (.zip)") }, onClick = { menu = false; acc.codigo() })
            }
            AnimatedVisibility(visible = estado != 0, enter = fadeIn() + scaleIn(spring(0.6f)), exit = fadeOut(), modifier = Modifier.zIndex(2f)) {
                Box(Modifier.fillMaxSize().background(fondo.copy(alpha = 0.94f)), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (estado == 1) LoadingIndicator(Modifier.size(64.dp))
                        else Icon(painterResource(R.drawable.ic_check), null, Modifier.size(64.dp), tint = tinta)
                        Text(if (estado == 1) "Descargando código…" else "Guardado en Descargas", color = tinta, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).offset(x = 48.dp, y = 48.dp).size(150.dp).background(tinta.copy(alpha = 0.08f), blob))
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Insignia(r.st, r.co, 52.dp)
                Column {
                    Text((if (fijo) "📌 " else "") + r.n.substringAfter('/'), style = MaterialTheme.typography.titleLargeEmphasized, color = tinta, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = tinta.copy(alpha = 0.75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Pantalla principal: repositorios como cuadros, con el estado de su última ejecución. */
@Composable
fun Repos(
    repos: List<Repo>?, error: String?, refrescando: Boolean,
    alRefrescar: () -> Unit, alAbrir: (Repo) -> Unit, alAjustes: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var fijos by remember { mutableStateOf(Marcas.cargar(ctx, "fijos")) }
    var ocultos by remember { mutableStateOf(Marcas.cargar(ctx, "ocultos")) }
    var filtro by remember { mutableStateOf(0) }
    var descargas by remember { mutableStateOf(mapOf<String, Int>()) }
    var instalando by remember { mutableStateOf(setOf<String>()) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.statusBarsPadding())
        PullToRefreshBox(isRefreshing = refrescando, onRefresh = alRefrescar, modifier = Modifier.weight(1f)) {
            if (repos == null && error == null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                    verticalItemSpacing = 12.dp,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (error != null) item(span = StaggeredGridItemSpan.FullLine) { Aviso(error, alRefrescar) }
                    if (repos != null) {
                        val m = repos.count { it.st.isNotEmpty() && it.st != "completed" }
                        val visibles = repos.filter { it.n !in ocultos }
                        val lista = when (filtro) {
                            1 -> visibles.filter { it.n in fijos }
                            2 -> repos.filter { it.n in ocultos }
                            else -> visibles.firstOrNull()?.let { g -> listOf(g) + visibles.drop(1).sortedByDescending { it.n in fijos } } ?: visibles
                        }
                        item(span = StaggeredGridItemSpan.FullLine) { TarjetaCuenta(visibles.size, m, alAjustes) }
                        if (fijos.isNotEmpty() || ocultos.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(filtro == 0, { filtro = 0 }, { Text("Todos") })
                                if (fijos.isNotEmpty()) FilterChip(filtro == 1, { filtro = 1 }, { Text("Fijados") })
                                if (ocultos.isNotEmpty()) FilterChip(filtro == 2, { filtro = 2 }, { Text("Ocultos ${ocultos.size}") })
                            }
                        }
                        items(
                            count = lista.size, key = { lista[it].n },
                            span = { if (it == 0 && filtro == 0) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }
                        ) { i ->
                            val r = lista[i]
                            val acc = AccRepo(
                                oculto = r.n in ocultos,
                                fijar = { fijos = if (r.n in fijos) fijos - r.n else fijos + r.n; Marcas.guardar(ctx, "fijos", fijos) },
                                ocultar = {
                                    ocultos = if (r.n in ocultos) ocultos - r.n else ocultos + r.n; Marcas.guardar(ctx, "ocultos", ocultos)
                                    if (ocultos.isEmpty() && filtro == 2) filtro = 0
                                },
                                codigo = {
                                    if (descargas[r.n] == null) scope.launch {
                                        descargas = descargas + (r.n to 1)
                                        val e = withContext(Dispatchers.IO) { Acc.codigo(ctx, r.n) }
                                        if (e == null) { descargas = descargas + (r.n to 2); delay(2200) } else Toast.makeText(ctx, e, Toast.LENGTH_LONG).show()
                                        descargas = descargas - r.n
                                    }
                                },
                                instalar = {
                                    if (r.n !in instalando) scope.launch {
                                        instalando = instalando + r.n
                                        val e = withContext(Dispatchers.IO) { runCatching { Instalar.ultima(ctx, r.n, r.id) }.getOrElse { it.message ?: "Error" } }
                                        instalando = instalando - r.n
                                        if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                            Entrada(i) { CuadroRepo(r, if (filtro == 0) i else i + 1, r.n in fijos, descargas[r.n] ?: 0, r.n in instalando, acc) { alAbrir(r) } }
                        }
                    }
                }
            }
        }
    }
}
