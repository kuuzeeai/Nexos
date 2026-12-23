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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Deslizar para actualizar: un tentáculo de tinta baja, se enrosca mientras carga y al recogerse jala la lista. */
@Composable
fun RecargaBox(refrescando: Boolean, alRefrescar: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val estado = rememberPullToRefreshState()
    val visible by remember { derivedStateOf { estado.distanceFraction > 0.01f } }
    PullToRefreshBox(
        isRefreshing = refrescando, onRefresh = alRefrescar, modifier = modifier, state = estado,
        indicator = {
            if (visible || refrescando) {
                val bucle = rememberInfiniteTransition(label = "recarga")
                val fase by bucle.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "fase")
                val color = MaterialTheme.colorScheme.onBackground
                val fondo = MaterialTheme.colorScheme.background
                Canvas(Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().height(90.dp)) {
                    val p = estado.distanceFraction.coerceIn(0f, 1.3f)
                    val largo = 66.dp.toPx() * p
                    val pasos = 40
                    val enrosque = if (refrescando) 4.6f + sin(fase * 2 * PI).toFloat() * 1.2f else 0.6f + p * 1.6f
                    var punto = Offset(size.width / 2, 0f)
                    for (i in 0..pasos) {
                        val s = i / pasos.toFloat()
                        val vaiven = sin(s * 4f - fase * 4 * PI.toFloat()) * 0.35f * s
                        val angulo = PI.toFloat() / 2 + enrosque * s * s * s + vaiven
                        punto += Offset(cos(angulo), sin(angulo)) * (largo / pasos)
                        val radio = (8f - 5.5f * s).dp.toPx() * p.coerceAtMost(1f)
                        drawCircle(color, radio, punto)
                        // Ventosas.
                        if (i % 6 == 3 && i < 34) drawCircle(fondo, radio * 0.32f, punto + Offset(radio * 0.4f, 0f))
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = estado.distanceFraction.coerceIn(0f, 1.3f) * 60.dp.toPx() }, content = content)
    }
}
