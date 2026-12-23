package com.kuuzeeai.avisador

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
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

/** El pulpo del icono (sin el fondo blanco). Las patas ondean deformando la parte de abajo; en oscuro se invierte. */
private fun DrawScope.pulpo(bmp: Bitmap, centro: Offset, s: Float, fase: Float, oscuro: Boolean) {
    val n = 12
    val verts = FloatArray((n + 1) * (n + 1) * 2)
    var i = 0
    for (j in 0..n) for (k in 0..n) {
        val u = k / n.toFloat()
        val v = j / n.toFloat()
        val peso = ((v - 0.58f) / 0.42f).coerceIn(0f, 1f)
        verts[i++] = centro.x + (u - 0.5f) * s + sin(fase + u * 5f) * peso * s * 0.05f
        verts[i++] = centro.y + (v - 0.5f) * s + sin(fase + u * TAU) * peso * s * 0.06f
    }
    val pincel = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    if (oscuro) pincel.colorFilter = ColorMatrixColorFilter(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f,
    ))
    drawContext.canvas.nativeCanvas.drawBitmapMesh(bmp, n, n, verts, 0, null, 0, pincel)
}

/**
 * Entrada de 2,4 s: el pulpo sube nadando entre burbujas, cae, estira sus patas hasta tres nodos (los "nexos"),
 * las letras saltan y suelta una mancha de tinta que se abre mostrando la app.
 */
@Composable
fun Arranque(saltar: Boolean) {
    var visto by remember { mutableStateOf(arrancado || saltar) }
    if (visto) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        arrancado = true
        t.animateTo(1500f, tween(2400, easing = LinearEasing))
        visto = true
    }
    val c = MaterialTheme.colorScheme
    val bmp = ImageBitmap.imageResource(R.drawable.pulpo_solo).asAndroidBitmap()
    val oscuro = c.background.luminance() < 0.5f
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
            val x = sin(sube * TAU) * 36.dp.toPx()
            val y = (1f - sube) * size.height * 0.6f - salto * 20.dp.toPx()
            val pos = center + Offset(x, y - 30.dp.toPx())
            // Burbujas que va dejando al subir.
            for (k in 1..9) {
                val q = tramo(k * 45, k * 45 + 420)
                if (q <= 0f || q >= 1f) continue
                val pq = FastOutSlowInEasing.transform((k * 45 / 520f).coerceAtMost(1f))
                val bx = center.x + sin(pq * TAU) * 36.dp.toPx() + sin(k * 2.4f) * 36.dp.toPx()
                val by = center.y + (1f - pq) * size.height * 0.6f + 40.dp.toPx() - q * 90.dp.toPx()
                drawCircle(c.primary.copy(alpha = 1f - q), (4 + k % 3 * 3).dp.toPx() * (0.5f + q), Offset(bx, by), style = Stroke(2.dp.toPx()))
            }
            val estira = FastOutSlowInEasing.transform(tramo(620, 820)) * (1f - tramo(1040, 1160))
            val nodos = listOf(Offset(-80f, 62f), Offset(0f, 92f), Offset(80f, 62f))
                .map { center + Offset(it.x.dp.toPx(), it.y.dp.toPx()) }
            // Los "nexos": líneas que salen del pulpo hasta cada nodo.
            if (estira > 0f) nodos.forEach { n ->
                val desde = pos + Offset(0f, 22.dp.toPx())
                drawLine(c.onBackground.copy(alpha = 0.25f), desde, desde + (n - desde) * estira, 3.dp.toPx(), StrokeCap.Round)
            }
            rotate(cos(sube * TAU) * 12f * (1f - sube) + sin(tramo(700, 1040) * TAU) * 4f, pos) {
                scale(1f + golpe * 0.12f, 1f - golpe * 0.1f, pos) {
                    pulpo(bmp, pos, 64.dp.toPx(), t.value / 90f, oscuro)
                }
            }
            nodos.forEachIndexed { i, n ->
                val pop = tramo(780 + i * 70, 920 + i * 70) * (1f - tramo(1060, 1180))
                if (pop > 0f) {
                    val rebote = pop + sin(pop * PI).toFloat() * 0.5f
                    drawCircle(c.onBackground, 9.dp.toPx() * rebote, n)
                    drawCircle(c.onBackground.copy(alpha = 1f - pop), 9.dp.toPx() + 16.dp.toPx() * pop, n, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Row(Modifier.offset(y = 125.dp)) {
            "Nexos".forEachIndexed { i, letra ->
                Text(letra.toString(), Modifier.graphicsLayer {
                    val q = tramo(720 + i * 60, 900 + i * 60)
                    alpha = if (t.value < 1270f) q else 0f
                    translationY = ((1f - q) * 30f - sin(q * PI).toFloat() * 22f).dp.toPx()
                    rotationZ = (1f - q) * -40f
                }, color = c.onBackground, fontSize = 28.sp, fontWeight = FontWeight.Black)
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

/** Mientras carga: el pulpo flota despacio, mueve las patas y tres bloques de compilación giran a su alrededor. */
@Composable
fun CargaPulpo(modifier: Modifier = Modifier) {
    val bucle = rememberInfiniteTransition(label = "pulpo")
    val t by bucle.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "flota")
    val c = MaterialTheme.colorScheme
    val bmp = ImageBitmap.imageResource(R.drawable.pulpo_solo).asAndroidBitmap()
    val oscuro = c.background.luminance() < 0.5f
    Canvas(modifier.size(130.dp)) {
        val flota = sin(t * TAU) * 5.dp.toPx()
        val pos = center + Offset(0f, flota)
        drawOval(c.onBackground.copy(alpha = 0.1f), Offset(center.x - 22.dp.toPx() + flota, size.height - 18.dp.toPx()), Size(44.dp.toPx() - flota * 2, 6.dp.toPx()))
        // Los bloques orbitan; los de atrás se dibujan antes que el pulpo.
        fun bloques(delante: Boolean) = listOf(VERDE, c.primary, c.tertiary).forEachIndexed { i, color ->
            val a = (t + i / 3f) * TAU
            if ((sin(a) > 0f) != delante) return@forEachIndexed
            val p = center + Offset(cos(a) * 52.dp.toPx(), sin(a) * 16.dp.toPx())
            val l = (10 + sin(a) * 3).dp.toPx()
            rotate(t * 360f + i * 120f, p) {
                drawRoundRect(color, p - Offset(l / 2, l / 2), Size(l, l), CornerRadius(3.dp.toPx()))
            }
        }
        bloques(false)
        rotate(sin(t * TAU) * 4f, pos) { pulpo(bmp, pos, 64.dp.toPx(), t * TAU * 2, oscuro) }
        bloques(true)
    }
}
