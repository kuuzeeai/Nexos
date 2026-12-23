package com.kuuzeeai.avisador

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/** Solo una vez por proceso: al volver a la app no se repite. */
private var arrancado = false

private val VERDE = Color(0xFF3FB950)

/** Tres pasos de una compilación, uno por pata; cada uno pasa de gris a verde con su check. */
@Composable
private fun Pasos(avance: (Int) -> Float) {
    val gris = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(132.dp, 28.dp)) {
        val r = 11.dp.toPx()
        val xs = listOf(r, size.width / 2, size.width - r)
        val y = size.height / 2
        for (i in 0..1) {
            drawLine(gris, Offset(xs[i] + r, y), Offset(xs[i + 1] - r, y), 3.dp.toPx())
            drawLine(VERDE, Offset(xs[i] + r, y), Offset(xs[i] + r + (xs[1] - xs[0] - 2 * r) * avance(i + 1), y), 3.dp.toPx())
        }
        xs.forEachIndexed { i, x ->
            val p = avance(i)
            drawCircle(gris, r * 0.7f, Offset(x, y))
            if (p > 0f) {
                drawCircle(VERDE, r * (p + sin(p * PI).toFloat() * 0.3f), Offset(x, y))
                val u = r * p / 10
                drawLine(Color.White, Offset(x - 5 * u, y), Offset(x - u, y + 4 * u), 2.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White, Offset(x - u, y + 4 * u), Offset(x + 5 * u, y - 3 * u), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** Entrada de 1,5 s: el pulpo baja nadando, rebota, los tres pasos se ponen en verde y aparece Nexos. */
@Composable
fun Arranque(saltar: Boolean) {
    var visto by remember { mutableStateOf(arrancado || saltar) }
    if (visto) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        arrancado = true
        t.animateTo(1500f, tween(1500, easing = LinearEasing))
        visto = true
    }
    val c = MaterialTheme.colorScheme
    fun tramo(de: Int, hasta: Int) = ((t.value - de) / (hasta - de)).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - tramo(1300, 1500) }.background(c.background).pointerInput(Unit) {},
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Image(painterResource(R.drawable.pulpo), null, Modifier.size(150.dp).graphicsLayer {
            val baja = FastOutSlowInEasing.transform(tramo(0, 500))
            val golpe = sin(tramo(500, 750) * PI).toFloat()
            val ola = sin(tramo(0, 1300) * 6 * PI).toFloat() * (1f - tramo(900, 1300))
            translationY = (1f - baja) * -340.dp.toPx() - tramo(1300, 1500) * 60.dp.toPx()
            translationX = ola * 14.dp.toPx()
            rotationZ = ola * 10f
            scaleX = 1f + golpe * 0.2f
            scaleY = 1f - golpe * 0.2f
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        })
        Spacer(Modifier.height(20.dp))
        Pasos { i -> tramo(600 + i * 200, 800 + i * 200) }
        Spacer(Modifier.height(16.dp))
        Text("Nexos", Modifier.graphicsLayer {
            alpha = tramo(850, 1100)
            translationY = (1f - tramo(850, 1100)) * 24.dp.toPx()
        }, color = c.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    }
}

/** Mientras carga: el pulpo nada y los pasos se van completando en bucle. */
@Composable
fun CargaPulpo(modifier: Modifier = Modifier) {
    val bucle = rememberInfiniteTransition(label = "pulpo")
    val t by bucle.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "nado")
    Column(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.pulpo), "Cargando", Modifier.size(84.dp).graphicsLayer {
            val impulso = sin(t * 2 * PI).toFloat()
            translationY = -impulso * 10.dp.toPx()
            rotationZ = sin(t * 4 * PI).toFloat() * 6f
            scaleX = 1f - impulso * 0.08f
            scaleY = 1f + impulso * 0.08f
        })
        Pasos { i -> ((t - i * 0.25f) / 0.2f).coerceIn(0f, 1f) }
    }
}
