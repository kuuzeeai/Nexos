@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import kotlin.math.roundToInt

import androidx.compose.foundation.border

import com.kuuzeeai.avisador.neu
import com.kuuzeeai.avisador.LocalNeu
import com.kuuzeeai.avisador.NEU_FONDO

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

class Burbuja(
    val id: String, val icono: ImageVector, val titulo: String, val lineas: List<String>,
    val barras: List<Pair<String?, Float>> = emptyList(), val alTocar: () -> Unit,
)

/** tam = columnas*10 + filas (1-2 columnas, 1-3 filas). Valores viejos: 0 chica, 1 ancha, 2 grande. */
private data class Ajuste(val id: String, val tam: Int, val color: Int)

private const val UNIDAD = 88
private fun dims(t: Int): Pair<Int, Int> = when {
    t >= 10 -> (t / 10).coerceIn(1, 2) to (t % 10).coerceIn(1, 3)
    t == 0 -> 1 to 2
    t == 1 -> 2 to 2
    else -> 2 to 3
}

private const val DEFECTO = "ahora,1,0;actions,0,0;terminal,0,2;almacen,1,1;notas,1,2"

private fun prefs(c: Context) = c.getSharedPreferences("mosaico", Context.MODE_PRIVATE)
private fun leer(c: Context) = prefs(c).getString("m", DEFECTO)!!.split(';')
    .map { it.split(',').let { p -> Ajuste(p[0], p[1].toInt(), p[2].toInt()) } }
private fun guardar(c: Context, l: List<Ajuste>) =
    prefs(c).edit().putString("m", l.joinToString(";") { "${it.id},${it.tam},${it.color}" }).apply()

@Composable
private fun colores(i: Int): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    val oscuro = Color(0xFF1C1B1F)
    if (LocalNeu.current) return NEU_FONDO to c.onSurface
    return when (i) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        2 -> c.tertiaryContainer to c.onTertiaryContainer
        3 -> Color(0xFFD4EDD9) to oscuro
        4 -> Color(0xFFFFE9B8) to oscuro
        else -> Color(0xFFFADADD) to oscuro
    }
}

/** Burbujas que se reordenan manteniendo pulsado y arrastrando; si se suelta sin mover, se elige tamaño y color. */
@Composable
fun Mosaico(burbujas: List<Burbuja>) {
    val ctx = LocalContext.current
    val vibra = LocalHapticFeedback.current
    var orden by remember { mutableStateOf(leer(ctx)) }
    var arrastrada by remember { mutableStateOf<String?>(null) }
    var editar by remember { mutableStateOf<String?>(null) }
    var dedo by remember { mutableStateOf(Offset.Zero) }
    var agarre by remember { mutableStateOf(Offset.Zero) }
    val sitios = remember { mutableStateMapOf<String, Rect>() }
    val visibles = orden.filter { a -> burbujas.any { it.id == a.id } }
    val hay by rememberUpdatedState(visibles.map { it.id })
    var paleta by remember { mutableStateOf<String?>(null) }
    val anchoRef = remember { IntArray(1) }
    fun cambiar(n: Ajuste) { orden = orden.map { if (it.id == n.id) n else it }; guardar(ctx, orden) }

    Layout(modifier = Modifier.fillMaxWidth(), content = {
        visibles.forEach { a ->
            key(a.id) {
                val b = burbujas.first { it.id == a.id }
                val tocar by rememberUpdatedState(b.alTocar)
                val actual by rememberUpdatedState(a)
                val mia = arrastrada == a.id
                Box(
                    Modifier.zIndex(if (mia) 1f else 0f)
                        .onGloballyPositioned { sitios[a.id] = it.boundsInParent() }
                        .graphicsLayer {
                            if (mia) {
                                val s = sitios[a.id]?.topLeft ?: Offset.Zero
                                translationX = dedo.x - agarre.x - s.x
                                translationY = dedo.y - agarre.y - s.y
                                scaleX = 1.05f; scaleY = 1.05f
                            }
                        }
                        .movible()
                        .pointerInput(a.id) { detectTapGestures(onTap = { if (editar != null) editar = null else tocar() }) }
                        .pointerInput(a.id) {
                            var movido = 0f
                            var ultimo: String? = null
                            detectDragGesturesAfterLongPress(
                                onDragStart = { o ->
                                    vibra.performHapticFeedback(HapticFeedbackType.LongPress)
                                    agarre = o; dedo = (sitios[a.id]?.topLeft ?: Offset.Zero) + o
                                    movido = 0f; ultimo = null; arrastrada = a.id; editar = null
                                },
                                onDragEnd = { arrastrada = null; if (movido < 20.dp.toPx()) editar = a.id else guardar(ctx, orden) },
                                onDragCancel = { arrastrada = null; guardar(ctx, orden) },
                            ) { cambio, paso ->
                                cambio.consume()
                                dedo += paso; movido += paso.getDistance()
                                val sobre = hay.firstOrNull { it != a.id && sitios[it]?.contains(dedo) == true }
                                if (sobre != null && sobre != ultimo) {
                                    val l = orden.toMutableList()
                                    val para = l.indexOfFirst { it.id == sobre }
                                    l.add(para, l.removeAt(l.indexOfFirst { it.id == a.id }))
                                    orden = l
                                }
                                ultimo = sobre
                            }
                        },
                    propagateMinConstraints = true,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Cara(b, a)
                        if (editar == a.id && arrastrada == null) {
                            val p = MaterialTheme.colorScheme.primary
                            Box(Modifier.fillMaxSize().border(2.dp, p, RoundedCornerShape(40.dp)))
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).background(p, CircleShape)
                                    .pointerInput(a.id) { detectTapGestures(onTap = { paleta = a.id }) },
                                contentAlignment = Alignment.Center,
                            ) { Text("🎨") }
                            Box(
                                Modifier.align(Alignment.BottomEnd).padding(12.dp).size(44.dp).background(p, CircleShape)
                                    .pointerInput(a.id) {
                                        var w0 = 0f; var h0 = 0f; var dx = 0f; var dy = 0f
                                        detectDragGestures(
                                            onDragStart = { val r = sitios[a.id]; w0 = r?.width ?: 0f; h0 = r?.height ?: 0f; dx = 0f; dy = 0f },
                                            onDragEnd = { guardar(ctx, orden) },
                                            onDragCancel = { guardar(ctx, orden) },
                                        ) { cambio, paso ->
                                            cambio.consume(); dx += paso.x; dy += paso.y
                                            val u = UNIDAD.dp.toPx(); val hu = 12.dp.toPx()
                                            val cols = if (w0 + dx > anchoRef[0] * 0.75f) 2 else 1
                                            val filas = ((h0 + dy + hu) / (u + hu)).roundToInt().coerceIn(1, 3)
                                            val nuevo = cols * 10 + filas
                                            if (nuevo != actual.tam) {
                                                vibra.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                cambiar(actual.copy(tam = nuevo))
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val c = MaterialTheme.colorScheme.onPrimary
                                androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                                    val w = 3.dp.toPx()
                                    drawLine(c, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                                    drawLine(c, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }) { hijos, limites ->
        val hueco = 12.dp.roundToPx()
        val ancho = limites.maxWidth
        anchoRef[0] = ancho
        var x = 0; var y = 0; var fila = 0
        val puestos = hijos.mapIndexed { i, m ->
            val (cols, filas) = dims(visibles[i].tam)
            val an = if (cols == 1) (ancho - hueco) / 2 else ancho
            val al = filas * UNIDAD.dp.roundToPx() + (filas - 1) * hueco
            if (x + an > ancho) { x = 0; y += fila + hueco; fila = 0 }
            val puesto = Triple(m.measure(Constraints.fixed(an, al)), x, y)
            x += an + hueco; fila = maxOf(fila, al)
            puesto
        }
        layout(ancho, y + fila) { puestos.forEach { (p, px, py) -> p.place(px, py) } }
    }

    val e = orden.firstOrNull { it.id == paleta }
    if (e != null) {
        AlertDialog(
            onDismissRequest = { paleta = null }, shape = RoundedCornerShape(36.dp),
            title = { Text("Color") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(6) { i ->
                            Surface({ cambiar(e.copy(color = i)) }, Modifier.size(36.dp), shape = CircleShape, color = colores(i).first) {
                                if (e.color == i) Box(contentAlignment = Alignment.Center) { Text("✓", color = colores(i).second) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ paleta = null }) { Text("Listo") } },
        )
    }
}

@Composable
private fun Cara(b: Burbuja, a: Ajuste) {
    val (fondo, tinta) = colores(a.color)
    val (cols, filas) = dims(a.tam)
    val compacta = filas == 1
    val chica = cols == 1 && !compacta
    val forma = MaterialShapes.Cookie9Sided.toShape()
    val r = giro(60000)
    val texto: @Composable () -> Unit = {
        Text(b.titulo, style = if (chica) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        b.lineas.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Surface(Modifier.fillMaxSize().neu(RoundedCornerShape(40.dp)), shape = RoundedCornerShape(40.dp), color = fondo, contentColor = tinta) {
        Box(Modifier.fillMaxSize()) {
            if (!LocalNeu.current) Box(Modifier.align(Alignment.BottomEnd).offset(56.dp, 56.dp).size(170.dp).graphicsLayer { rotationZ = r }.background(lerp(fondo, tinta, 0.10f), forma))
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(if (chica) 4.dp else 12.dp, Alignment.CenterVertically)) {
                if (compacta) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Insignia(b.icono, forma, tinta.copy(alpha = 0.14f), tinta, 40)
                    Text(b.titulo, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (chica) {
                    Insignia(b.icono, forma, tinta.copy(alpha = 0.14f), tinta, 48)
                    texto()
                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Insignia(b.icono, forma, tinta.copy(alpha = 0.14f), tinta, if (filas == 3) 72 else 52)
                    Column(Modifier.weight(1f)) { texto() }
                }
                (if (compacta) emptyList() else if (chica) b.barras.take(1) else b.barras).forEach { (nombre, v) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (nombre != null && !chica) Text(nombre, style = MaterialTheme.typography.labelLarge)
                        LinearWavyProgressIndicator(progress = { v.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = tinta.copy(alpha = 0.7f), trackColor = tinta.copy(alpha = 0.12f))
                    }
                }
            }
        }
    }
}
