@file:OptIn(ExperimentalMaterial3Api::class)

package com.kuuzeeai.avisador

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Deslizar para actualizar, líquido: una gota de tinta con ojos se estira, salta y se abre en un aro con el pulpo dentro. */
@Composable
fun RecargaBox(refrescando: Boolean, alRefrescar: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val estado = rememberPullToRefreshState()
    val visible by remember { derivedStateOf { estado.distanceFraction > 0.01f } }
    val pulpo = ImageBitmap.imageResource(R.drawable.pulpo_solo)
    // 0 = gota colgando, 1 = ya se soltó y está cargando (con rebote).
    val suelta = animateFloatAsState(if (refrescando) 1f else 0f, spring(0.45f, 260f), label = "suelta")
    // Al terminar, la lista cae con un rebote.
    val rebote = remember { Animatable(0f) }
    var cargo by remember { mutableStateOf(false) }
    LaunchedEffect(refrescando) {
        if (refrescando) cargo = true
        else if (cargo) {
            cargo = false
            rebote.animateTo(1f, tween(160))
            rebote.animateTo(0f, spring(0.35f, 300f))
        }
    }
    PullToRefreshBox(
        isRefreshing = refrescando, onRefresh = alRefrescar, modifier = modifier, state = estado,
        indicator = {
            if (visible || refrescando) {
                val bucle = rememberInfiniteTransition(label = "recarga")
                val fase by bucle.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "fase")
                val color = MaterialTheme.colorScheme.onBackground
                val fondo = MaterialTheme.colorScheme.background
                Canvas(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(96.dp)) {
                    val p = estado.distanceFraction.coerceIn(0f, 1.4f)
                    val q = p.coerceAtMost(1f)
                    val s = suelta.value
                    val x = size.width / 2
                    val centro = Offset(x, 42.dp.toPx())
                    fun DrawScope.cabeza(gota: Offset, r: Float) {
                        drawCircle(color, r, gota)
                        for (l in listOf(-1f, 1f)) drawCircle(fondo, r * 0.17f, gota + Offset(l * r * 0.34f, r * 0.1f))
                    }
                    if (!refrescando && s < 0.05f) {
                        // Estirando: gota pegada arriba y un cuello cada vez más fino.
                        val arriba = Offset(x, 2.dp.toPx())
                        val gota = Offset(x, (6f + 48f * q + 14f * (p - q)).dp.toPx())
                        val ra = (12f - 7f * q).dp.toPx() * (q * 4f).coerceAtMost(1f)
                        val r = (7f + 7f * q).dp.toPx() * (q * 3f).coerceAtMost(1f)
                        val cintura = (9f - 7.5f * q).dp.toPx()
                        val medio = (arriba.y + gota.y) / 2
                        drawPath(Path().apply {
                            moveTo(x - ra, arriba.y)
                            quadraticTo(x - cintura, medio, x - r * 0.8f, gota.y)
                            lineTo(x + r * 0.8f, gota.y)
                            quadraticTo(x + cintura, medio, x + ra, arriba.y)
                            close()
                        }, color)
                        drawCircle(color, ra, arriba)
                        cabeza(gota, r)
                    } else {
                        // Se suelta: onda que se abre y el resto de la gota vuelve arriba.
                        val onda = s.coerceIn(0f, 1f)
                        drawCircle(color.copy(alpha = 0.25f * (1f - onda)), (14f + 34f * onda).dp.toPx(), centro, style = Stroke(1.5f.dp.toPx()))
                        drawCircle(color, 5.dp.toPx() * (1f - onda), Offset(x, 2.dp.toPx()))
                        // La gota se abre en un aro de tinta que gira, con el pulpo flotando dentro.
                        val r = 21.dp.toPx() * s
                        val largo = 90f + 180f * (0.5f - 0.5f * cos(fase * 4 * PI.toFloat()))
                        val inicio = fase * 720f
                        drawArc(color.copy(alpha = 0.1f), 0f, 360f, false, centro - Offset(r, r), Size(r * 2, r * 2), style = Stroke(3.dp.toPx()))
                        drawArc(color, inicio, largo, false, centro - Offset(r, r), Size(r * 2, r * 2), style = Stroke(3.5f.dp.toPx(), cap = StrokeCap.Round))
                        val punta = (inicio + largo) * PI.toFloat() / 180f
                        drawCircle(color, 4.dp.toPx() * s, centro + Offset(cos(punta), sin(punta)) * r)
                        val lado = (26.dp.toPx() * s).toInt()
                        rotate(sin(fase * 4 * PI).toFloat() * 12f, centro) {
                            drawImage(
                                pulpo, dstOffset = IntOffset(centro.x.toInt() - lado / 2, centro.y.toInt() - lado / 2),
                                dstSize = IntSize(lado, lado),
                                // En oscuro se invierte; así los ojos no se pierden.
                                colorFilter = if (fondo.luminance() < 0.5f) ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                                    -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f,
                                ))) else null,
                            )
                        }
                    }
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = (estado.distanceFraction.coerceIn(0f, 1.4f) * 80f + rebote.value * 16f).dp.toPx()
            },
            content = content,
        )
    }
}
