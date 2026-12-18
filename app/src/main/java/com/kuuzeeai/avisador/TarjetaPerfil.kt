package com.kuuzeeai.avisador

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.FastOutSlowInEasing as Suave
import androidx.compose.foundation.layout.fillMaxWidth as ancho
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import kotlin.math.PI
import kotlin.math.sin

/** Datos de la cuenta de GitHub, guardados para no pedirlos cada vez que vuelve la pantalla. */
object CuentaGh {
    @Volatile var login = ""
    @Volatile var nombre = ""
    @Volatile var foto: Bitmap? = null
    fun cargar(c: android.content.Context) {
        val o = JSONObject(Gh.get(c, "/user"))
        login = o.str("login"); nombre = o.str("name")
        runCatching { URL(o.str("avatar_url") + "&s=200").openStream().use { foto = BitmapFactory.decodeStream(it) } }
    }
}

/**
 * Tarjeta de identidad metálica (la de Gallery): entra girando, flota despacio, brilla de vez en cuando y se
 * inclina con el dedo. Muestra la cuenta de GitHub, cuántos repos hay y cuántos están compilando.
 */
@Composable
fun TarjetaCuenta(repos: Int, compilando: Int, alAjustes: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var login by remember { mutableStateOf(CuentaGh.login) }
    var nombre by remember { mutableStateOf(CuentaGh.nombre) }
    var foto by remember { mutableStateOf(CuentaGh.foto) }
    LaunchedEffect(Unit) {
        if (CuentaGh.login.isEmpty()) withContext(Dispatchers.IO) { runCatching { CuentaGh.cargar(ctx) } }
        login = CuentaGh.login; nombre = CuentaGh.nombre; foto = CuentaGh.foto
    }
    val scope = rememberCoroutineScope()
    val entrada = remember { Animatable(0f) }
    val arrastre = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    LaunchedEffect(Unit) { entrada.animateTo(1f, spring(0.6f, Spring.StiffnessVeryLow)) }
    val inf = rememberInfiniteTransition(label = "tarjeta")
    val flota by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = Suave), RepeatMode.Reverse), label = "flota")
    val brillo by inf.animateFloat(-0.5f, 1.5f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "brillo")
    val forma = RoundedCornerShape(28.dp)
    Box(
        modifier.ancho().padding(horizontal = 4.dp, vertical = 10.dp).aspectRatio(1.75f)
            .graphicsLayer {
                val p = entrada.value
                cameraDistance = 14f * density
                rotationY = (1f - p) * -100f + (arrastre.value.x * 0.15f).coerceIn(-35f, 35f)
                rotationX = (-arrastre.value.y * 0.15f).coerceIn(-35f, 35f)
                translationX = arrastre.value.x * 0.25f
                translationY = (1f - p) * 500f + arrastre.value.y * 0.25f + (flota - 0.5f) * 12f
                val e = 0.8f + 0.2f * p
                scaleX = e
                scaleY = e
                alpha = (p * 2f).coerceIn(0f, 1f)
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { scope.launch { arrastre.animateTo(Offset.Zero, spring(0.4f, Spring.StiffnessLow)) } },
                    onDragCancel = { scope.launch { arrastre.animateTo(Offset.Zero, spring(0.4f, Spring.StiffnessLow)) } }
                ) { cambio, delta ->
                    cambio.consume()
                    scope.launch { arrastre.snapTo(arrastre.value + delta) }
                }
            }
            .clip(forma)
            .drawBehind {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFFD5D7DD), Color(0xFFF5F6F9), Color(0xFFC8CAD2)),
                        Offset.Zero, Offset(size.width, size.height)
                    )
                )
                val x = size.width * brillo
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                        startX = x - size.width * 0.25f, endX = x + size.width * 0.25f
                    )
                )
                val x0 = size.width * 0.86f
                val onda = size.width * 0.018f
                val tira = Path().apply {
                    moveTo(size.width, 0f)
                    var y = 0f
                    while (y <= size.height) {
                        lineTo(x0 + sin(y / size.height * 2f * PI.toFloat() * 3f) * onda, y)
                        y += 4f
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(tira, Color(0xFFA9ABB3))
                drawIntoCanvas { lienzo ->
                    val pincel = android.graphics.Paint().apply {
                        isAntiAlias = true
                        color = 0xFF6B6D75.toInt()
                        textSize = size.width * 0.05f
                        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                        letterSpacing = 0.12f
                    }
                    val nc = lienzo.nativeCanvas
                    nc.save()
                    nc.translate(size.width * 0.93f, 0f)
                    nc.rotate(90f)
                    nc.drawText("ACTIONS   ACTIONS   ACTIONS   ACTIONS", pincel.textSize * 0.8f, pincel.textSize * 0.35f, pincel)
                    nc.restore()
                }
            }
    ) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 58.dp).size(30.dp)
                .clip(CircleShape).background(Color.White.copy(alpha = 0.45f))
                .border(0.8.dp, Color(0xFF6B6D75).copy(alpha = 0.6f), CircleShape)
                .clickable { alAjustes() },
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_ajustes), "Ajustes", Modifier.size(16.dp), tint = Color(0xFF3B3D45))
        }
        Row(
            Modifier.fillMaxSize().padding(start = 20.dp, end = 54.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(Modifier.size(78.dp).clip(CircleShape).background(Color(0xFF4A4D57)), contentAlignment = Alignment.Center) {
                val f = foto
                if (f != null) Image(f.asImageBitmap(), "Foto de perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text(login.take(1).uppercase(), fontSize = 30.sp, color = Color.White)
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("TARJETA DE", fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, color = Color(0xFF3B3D45), maxLines = 1)
                    Text(
                        nombre.ifEmpty { login.ifEmpty { "…" } }, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF15161A),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (login.isNotEmpty()) Text("@$login", fontSize = 13.sp, color = Color(0xFF3B3D45), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (compilando > 0) "Repos $repos · $compilando compilando" else "Repositorios $repos",
                    fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    color = if (compilando > 0) Color(0xFF1565C0) else Color(0xFF3B3D45), maxLines = 1
                )
            }
        }
    }
}
