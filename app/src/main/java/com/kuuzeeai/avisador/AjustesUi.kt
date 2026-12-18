@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Barra superior fija: siempre con el título arriba, sin colapsarse al bajar. */
@Composable
fun Barra(titulo: String, alVolver: (() -> Unit)? = null, acciones: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(start = if (alVolver == null) 24.dp else 0.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (alVolver != null) { BotonAtras(alVolver); Spacer(Modifier.width(12.dp)) }
        Text(
            titulo, style = MaterialTheme.typography.headlineMediumEmphasized,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        acciones()
    }
}

@Composable
private fun FilaAjuste(titulo: String, resumen: String, icono: Int, forma: Shape, alTocar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(onClick = alTocar, shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(c.primaryContainer, forma), Alignment.Center) {
                Icon(painterResource(icono), null, tint = c.onPrimaryContainer)
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(titulo, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(resumen, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun sinRestricciones(ctx: Context) =
    ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

/** Primero pide quitar la restricción de batería; después abre el "Inicio automático" de Xiaomi (o los datos de la app). */
private fun permitirSegundoPlano(ctx: Context) {
    val app = Uri.parse("package:${ctx.packageName}")
    val pasos = if (!sinRestricciones(ctx)) listOf(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app))
    else listOf(
        Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
    )
    for (i in pasos) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) {}
    }
}

@Composable
fun Ajustes(alVolver: () -> Unit, alApariencia: () -> Unit, alToken: () -> Unit) {
    val ctx = LocalContext.current
    val resumen = "${MODOS[Apariencia.modo(ctx)]} · ${PALETAS[Apariencia.paleta(ctx)].nombre}"
    Column(Modifier.fillMaxSize()) {
        Barra("Ajustes", alVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Entrada(0) { FilaAjuste("Apariencia", resumen, R.drawable.ic_paleta, MaterialShapes.Sunny.toShape(), alApariencia) }
            Entrada(1) { FilaAjuste("Token de GitHub", "Cambiar la cuenta o los permisos", R.drawable.ic_llave, MaterialShapes.Cookie9Sided.toShape(), alToken) }
            Entrada(2) {
                FilaAjuste(
                    "Avisos con la app cerrada",
                    if (sinRestricciones(ctx)) "Batería sin restricciones. Toca para revisar el inicio automático."
                    else "Toca para quitar la restricción de batería; si no, los avisos no llegan.",
                    R.drawable.ic_campana, MaterialShapes.SoftBurst.toShape()
                ) { permitirSegundoPlano(ctx) }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp))
        }
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMediumEmphasized)
            contenido()
        }
    }
}

@Composable
fun PantallaApariencia(alVolver: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val modo = Apariencia.modo(ctx)
    val paleta = Apariencia.paleta(ctx)
    Column(Modifier.fillMaxSize()) {
        Barra("Apariencia", alVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Entrada(0) {
                Seccion("Tema") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MODOS.forEachIndexed { i, nombre ->
                            VistaTema(Modifier.weight(1f), nombre, i, modo == i, paleta) { Apariencia.fijarModo(ctx, i) }
                        }
                    }
                    Text("Negro apaga los píxeles en pantallas OLED.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            Entrada(1) {
                Seccion("Paleta") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        PALETAS.forEachIndexed { i, p -> MuestraPaleta(p, paleta == i) { Apariencia.fijarPaleta(ctx, i) } }
                    }
                    Text("Colores suaves; «Sistema» usa los de tu fondo de pantalla.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp))
        }
    }
}

/** Miniatura de cómo se ve cada tema con la paleta elegida. */
@Composable
private fun VistaTema(modifier: Modifier, nombre: String, modo: Int, elegido: Boolean, paleta: Int, alTocar: () -> Unit) {
    val oscuro = modo >= 2
    val tono = PALETAS[paleta].tono.takeIf { it >= 0f } ?: 255f
    val e = esquemaPaleta(tono, oscuro).let { if (modo == 3) it.negroPuro() else it }
    val c = MaterialTheme.colorScheme
    Column(modifier.clickable(onClick = alTocar), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp), color = e.surface,
            border = BorderStroke(if (elegido) 3.dp else 1.dp, if (elegido) c.primary else c.outlineVariant),
            modifier = Modifier.fillMaxWidth().height(110.dp)
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(e.surfaceContainerHighest))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(8.dp)).background(e.primary))
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(8.dp)).background(e.tertiary))
                }
                Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape).background(e.outline))
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(e.primaryContainer))
            }
        }
        Text(nombre, style = MaterialTheme.typography.labelMedium, color = if (elegido) c.primary else c.onSurface, maxLines = 1)
    }
}

/** Círculo de tres colores de una paleta; la elegida lleva una marca. */
@Composable
private fun MuestraPaleta(p: Paleta, elegida: Boolean, alTocar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val e = if (p.tono < 0f) c else esquemaPaleta(p.tono, false)
    Column(Modifier.clickable(onClick = alTocar).padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            val a = e.primaryContainer
            val b = e.primary
            val d = e.tertiaryContainer
            Canvas(Modifier.fillMaxSize().clip(CircleShape)) {
                drawArc(a, 180f, 180f, true, Offset.Zero, Size(size.width, size.height))
                drawArc(b, 90f, 90f, true, Offset.Zero, Size(size.width, size.height))
                drawArc(d, 0f, 90f, true, Offset.Zero, Size(size.width, size.height))
            }
            if (elegida) {
                Box(Modifier.size(28.dp).background(Color.Black.copy(alpha = 0.75f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = Color.White)
                }
            }
        }
        Text(p.nombre, style = MaterialTheme.typography.labelMedium, color = if (elegida) c.primary else c.onSurface, maxLines = 1)
    }
}
