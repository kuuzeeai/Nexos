@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador

import com.kuuzeeai.avisador.NBoton as Button
import com.kuuzeeai.avisador.NBotonT as FilledTonalButton

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Si ya se vio la presentación de la primera vez. */
object Intro {
    private fun p(c: Context) = c.getSharedPreferences("intro", Context.MODE_PRIVATE)
    fun hecha(c: Context) = p(c).getBoolean("hecha", false)
    fun marcar(c: Context) { p(c).edit().putBoolean("hecha", true).apply() }
}

private fun notifOk(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
private fun bateriaOk(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
private fun instalarOk(c: Context) = c.packageManager.canRequestPackageInstalls()

/** Abre la primera pantalla que exista (por ejemplo la de Xiaomi y, si no, los datos de la app). */
private fun abrir(c: Context, vararg intents: Intent) {
    for (i in intents) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) {}
}

@Composable
private fun IconoGrande(icono: Int, forma: Shape) {
    val c = MaterialTheme.colorScheme
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(0.55f, Spring.StiffnessLow)) }
    Box(
        Modifier.size(132.dp)
            .graphicsLayer {
                val e = 0.3f + 0.7f * p.value
                scaleX = e; scaleY = e
                rotationZ = (1f - p.value) * 60f
            }
            .background(c.primary, forma),
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icono), null, Modifier.size(60.dp), tint = c.onPrimary) }
}

@Composable
private fun Pagina(icono: Int, forma: Shape, titulo: String, texto: String, contenido: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        IconoGrande(icono, forma)
        Spacer(Modifier.height(28.dp))
        Text(titulo, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.aparece(1))
        Spacer(Modifier.height(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.aparece(2))
        Spacer(Modifier.height(24.dp))
        contenido()
    }
}

/** Botón para dar el permiso, o la marca de que ya está dado. */
@Composable
private fun Permiso(listo: Boolean, boton: String, alPedir: () -> Unit) {
    val c = MaterialTheme.colorScheme
    if (listo) {
        Surface(shape = RoundedCornerShape(28.dp), color = c.tertiaryContainer, modifier = Modifier.aparece(3).neu(RoundedCornerShape(28.dp))) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = c.onTertiaryContainer)
                Text("Listo", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium, color = c.onTertiaryContainer)
            }
        }
    } else {
        FilledTonalButton(onClick = alPedir, modifier = Modifier.aparece(3).height(52.dp)) {
            Text(boton, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Presentación de la primera vez, como la de Gallery: una hoja por permiso, para pedirlos uno por uno.
 * [reanudado] cambia cada vez que se vuelve a la app, para releer qué permisos ya están dados.
 */
@Composable
fun Presentacion(reanudado: Int, alTerminar: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val paginas = 5
    val pager = rememberPagerState(pageCount = { paginas })
    var notif by remember(reanudado) { mutableStateOf(notifOk(ctx)) }
    val bateria = remember(reanudado) { bateriaOk(ctx) }
    val instalar = remember(reanudado) { instalarOk(ctx) }
    var auto by remember { mutableStateOf(false) }
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notif = it }
    val terminar = { Intro.marcar(ctx); alTerminar() }
    val app = Uri.parse("package:${ctx.packageName}")

    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (pager.currentPage < paginas - 1) TextButton(onClick = terminar) { Text("Omitir") }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { pagina ->
                when (pagina) {
                    0 -> Pagina(R.drawable.ic_github, MaterialShapes.Sunny.toShape(), "Tus compilaciones, en vivo", "Mira tus repositorios de GitHub, sigue cada compilación paso a paso y recibe un aviso cuando termine. Antes, unos permisos, uno por uno.")
                    1 -> Pagina(R.drawable.ic_campana, MaterialShapes.Cookie9Sided.toShape(), "Avisos", "Para decirte cuánto va cada compilación y cuándo terminó o falló.") {
                        Permiso(notif, "Permitir avisos") {
                            if (Build.VERSION.SDK_INT >= 33) lanzador.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    2 -> Pagina(R.drawable.ic_bateria, MaterialShapes.SoftBurst.toShape(), "Sin límite de batería", "Así el teléfono no duerme la app y los avisos llegan aunque la tengas cerrada.") {
                        Permiso(bateria, "Quitar restricción") {
                            abrir(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                    3 -> Pagina(R.drawable.ic_inicio, MaterialShapes.Cookie12Sided.toShape(), "Inicio automático", "En Xiaomi, activa «Inicio automático» para Nexos y que vuelva a vigilar tras reiniciar el teléfono.") {
                        Permiso(auto, "Abrir ajustes") {
                            auto = true
                            abrir(
                                ctx,
                                Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
                            )
                        }
                    }
                    else -> Pagina(R.drawable.ic_descargar, MaterialShapes.Cookie9Sided.toShape(), "Instalar tus APK", "Para bajar el APK de una compilación y abrir el instalador desde aquí.") {
                        Permiso(instalar, "Permitir instalar") {
                            abrir(ctx, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, app))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                repeat(paginas) { i ->
                    val ancho by animateDpAsState(if (i == pager.currentPage) 28.dp else 8.dp, label = "punto")
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(width = ancho, height = 8.dp)
                            .background(if (i == pager.currentPage) c.primary else c.outlineVariant, CircleShape)
                    )
                }
            }
            Button(
                onClick = {
                    if (pager.currentPage < paginas - 1) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    else terminar()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp).height(56.dp)
            ) {
                Text(if (pager.currentPage < paginas - 1) "Siguiente" else "Empezar", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
