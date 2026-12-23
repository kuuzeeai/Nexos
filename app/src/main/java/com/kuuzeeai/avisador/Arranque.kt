package com.kuuzeeai.avisador

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Solo una vez por proceso: al volver a la app no se repite. */
private var arrancado = false

private val VERDE = Color(0xFF3FB950)
private val TAU = (2 * PI).toFloat()

/**
 * El pulpo dibujado a mano (sin imagen, sin cuadro de fondo): cabeza, ojos y tres patas que se mueven.
 * [punta] permite llevar cada pata a donde haga falta.
 */
private fun DrawScope.pulpo(
    centro: Offset, s: Float, fase: Float, color: Color, ojo: Color,
    abierto: Float = 1f, mirada: Offset = Offset.Zero, punta: (Int, Offset) -> Offset = { _, o -> o },
) {
    fun p(x: Float, y: Float) = centro + Offset(x * s, y * s)
    for (i in 0..2) {
        val d = i - 1f
        val ola = sin(fase + i * 2.1f) * 0.09f
        val ini = p(d * 0.19f, 0.06f)
        val fin = punta(i, p(d * 0.43f + ola, if (i == 1) 0.46f else 0.34f - ola * d))
        val a = ini + Offset((d * 0.04f - ola) * s, 0.26f * s)
        val b = fin + Offset((ola - d * 0.12f) * s, 0.12f * s)
        val camino = Path().apply {
            moveTo(ini.x, ini.y)
            cubicTo(a.x, a.y, b.x, b.y, fin.x, fin.y)
        }
        drawPath(camino, color, style = Stroke(s * 0.13f, cap = StrokeCap.Round))
    }
    drawOval(color, p(-0.31f, -0.46f), Size(0.62f * s, 0.62f * s))
    for (lado in listOf(-1f, 1f)) {
        val alto = 0.17f * s * abierto.coerceAtLeast(0.12f)
        val o = p(lado * 0.12f, -0.12f)
        drawOval(ojo, o - Offset(0.065f * s, alto / 2), Size(0.13f * s, alto))
        if (abierto > 0.5f) drawCircle(color, 0.032f * s, o + mirada * (0.03f * s))
    }
}

/**
 * Entrada de 1,5 s: el pulpo sube nadando entre burbujas, cae, estira sus patas hasta tres nodos (los "nexos"),
 * las letras saltan y suelta una mancha de tinta que se abre mostrando la app.
 */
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
    Box(
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.pointerInput(Unit) {},
        Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(c.background)
            val sube = FastOutSlowInEasing.transform(tramo(0, 520))
            val golpe = sin(tramo(500, 700) * PI).toFloat()
            val salto = sin(tramo(1040, 1200) * PI).toFloat()
            val x = sin(sube * TAU) * 90.dp.toPx()
            val y = (1f - sube) * size.height * 0.6f - salto * 40.dp.toPx()
            val pos = center + Offset(x, y - 30.dp.toPx())
            // Burbujas que va dejando al subir.
            for (k in 1..9) {
                val q = tramo(k * 45, k * 45 + 420)
                if (q <= 0f || q >= 1f) continue
                val pq = FastOutSlowInEasing.transform((k * 45 / 520f).coerceAtMost(1f))
                val bx = center.x + sin(pq * TAU) * 90.dp.toPx() + sin(k * 2.4f) * 36.dp.toPx()
                val by = center.y + (1f - pq) * size.height * 0.6f + 40.dp.toPx() - q * 90.dp.toPx()
                drawCircle(c.primary.copy(alpha = 1f - q), (4 + k % 3 * 3).dp.toPx() * (0.5f + q), Offset(bx, by), style = Stroke(2.dp.toPx()))
            }
            val estira = FastOutSlowInEasing.transform(tramo(620, 820)) * (1f - tramo(1040, 1160))
            val nodos = listOf(Offset(-118f, 70f), Offset(0f, 122f), Offset(118f, 70f))
                .map { center + Offset(it.x.dp.toPx(), it.y.dp.toPx()) }
            val parpadeo = 1f - sin(tramo(880, 1010) * PI).toFloat()
            rotate(cos(sube * TAU) * 26f * (1f - sube) + sin(tramo(700, 1040) * TAU * 2) * 8f, pos) {
                scale(1f + golpe * 0.28f, 1f - golpe * 0.24f, pos) {
                    pulpo(pos, 170.dp.toPx(), t.value / 45f, c.onBackground, c.background, parpadeo, Offset(0f, estira)) { i, o ->
                        o + (nodos[i] - o) * estira
                    }
                }
            }
            nodos.forEachIndexed { i, n ->
                val pop = tramo(780 + i * 70, 920 + i * 70) * (1f - tramo(1060, 1180))
                if (pop > 0f) {
                    val rebote = pop + sin(pop * PI).toFloat() * 0.5f
                    drawCircle(VERDE, 13.dp.toPx() * rebote, n)
                    drawCircle(VERDE.copy(alpha = 1f - pop), 13.dp.toPx() + 22.dp.toPx() * pop, n, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Row(Modifier.offset(y = 190.dp)) {
            "Nexos".forEachIndexed { i, letra ->
                Text(letra.toString(), Modifier.graphicsLayer {
                    val q = tramo(720 + i * 60, 900 + i * 60)
                    alpha = if (t.value < 1270f) q else 0f
                    translationY = ((1f - q) * 30f - sin(q * PI).toFloat() * 22f).dp.toPx()
                    rotationZ = (1f - q) * -40f
                }, color = c.onBackground, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val todo = hypot(size.width, size.height) * 0.6f
            val tinta = FastOutSlowInEasing.transform(tramo(1110, 1300))
            val abre = FastOutSlowInEasing.transform(tramo(1300, 1500))
            if (tinta > 0f) {
                drawCircle(c.primary, todo * tinta)
                // Gotas alrededor de la mancha.
                for (k in 0..7) {
                    val a = k * TAU / 8 + 0.4f
                    drawCircle(c.primary, 18.dp.toPx() * (1f - abre), center + Offset(cos(a), sin(a)) * (todo * tinta * 1.12f))
                }
            }
            if (abre > 0f) drawCircle(Color.Transparent, todo * abre, blendMode = BlendMode.Clear)
        }
    }
}

/** Mientras carga: el pulpo hace malabares con tres bloques de compilación y los sigue con la mirada. */
@Composable
fun CargaPulpo(modifier: Modifier = Modifier) {
    val bucle = rememberInfiniteTransition(label = "pulpo")
    val t by bucle.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "malabar")
    val c = MaterialTheme.colorScheme
    Canvas(modifier.size(180.dp)) {
        val brinco = sin(t * TAU * 3) * 4.dp.toPx()
        val pos = center + Offset(0f, 28.dp.toPx() + brinco)
        val s = 108.dp.toPx()
        fun bloque(i: Int): Offset {
            val a = (t + i / 3f) * TAU
            return center + Offset(cos(a) * 58.dp.toPx(), -30.dp.toPx() + sin(a) * 36.dp.toPx())
        }
        drawOval(c.onBackground.copy(alpha = 0.12f), Offset(center.x - 40.dp.toPx() + brinco, size.height - 16.dp.toPx()), Size(80.dp.toPx() - brinco * 2, 9.dp.toPx()))
        rotate(sin(t * TAU) * 7f, pos) {
            pulpo(pos, s, t * TAU * 2, c.onBackground, c.background, mirada = (bloque(0) - pos) / hypot(bloque(0).x - pos.x, bloque(0).y - pos.y)) { i, o ->
                if (i == 1) o else {
                    val golpe = sin(t * TAU * 3 + i * PI.toFloat() / 2)
                    pos + Offset((i - 1) * 0.52f * s, (-0.14f - golpe * 0.14f) * s)
                }
            }
        }
        listOf(VERDE, c.primary, c.tertiary).forEachIndexed { i, color ->
            val p = bloque(i)
            val l = 20.dp.toPx()
            rotate(t * 360f + i * 120f, p) {
                drawRoundRect(color, p - Offset(l / 2, l / 2), Size(l, l), CornerRadius(6.dp.toPx()))
            }
        }
    }
}
