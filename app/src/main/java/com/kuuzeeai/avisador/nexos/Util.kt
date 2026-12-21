@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import com.kuuzeeai.avisador.LocalNeu
import com.kuuzeeai.avisador.NEU_FONDO

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Par de colores pastel (fondo, contenido) que se invierte en tema oscuro (según el tema de Actions). */
data class Tone(private val light: Long, private val strong: Long) {
    @Composable fun back() = if (LocalNeu.current) NEU_FONDO else if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(strong) else Color(light)
    @Composable fun front() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(light) else Color(strong)
}

val Blue = Tone(0xFFD3DEF8, 0xFF153E82)
val Purple = Tone(0xFFE8D5F5, 0xFF4E1A87)
val Cyan = Tone(0xFFD0ECF4, 0xFF0D5C78)
val Sand = Tone(0xFFF8E0CC, 0xFF7C3A0C)
val Pink = Tone(0xFFF8D2D4, 0xFF8C1D24)
val Green = Tone(0xFFD8EEDC, 0xFF1E6134)

/** Icono sobre una forma expresiva. */
@Composable
fun ShapeIcon(icon: ImageVector, tone: Tone, shape: Shape, size: Dp = 48.dp) {
    Box(Modifier.size(size).background(tone.front().copy(alpha = 0.14f), shape), Alignment.Center) {
        Icon(icon, null, Modifier.size(size / 2), tint = tone.front())
    }
}

/** Tamaño de letra de la terminal (se cambia pellizcando o en Ajustes). */
object Opciones {
    var letra by mutableIntStateOf(14)
        private set

    fun cargar(c: Context) {
        letra = c.getSharedPreferences("nexos", Context.MODE_PRIVATE).getInt("letra", 14)
    }

    fun letra(c: Context, v: Int) {
        letra = v.coerceIn(8, 24)
        c.getSharedPreferences("nexos", Context.MODE_PRIVATE).edit().putInt("letra", letra).apply()
    }
}

/** Estado de la conexión SSH, compartido entre la barra, la terminal y Ajustes. */
object Sesion {
    var conectado by mutableStateOf(false)
    var auto by mutableStateOf(true)
    /** Pestaña abierta: 0 Inicio, 1 Actions, 2 Archivos, 3 Terminal. */
    var tab by mutableIntStateOf(0)
    /** El visor de archivos está abierto (barras del sistema claras sobre negro). */
    var visor by mutableStateOf(false)
    /** Lo pone la pantalla principal: corta la sesión y vuelve a pedir datos. */
    var cerrar: () -> Unit = {}
}

/** Cada bloque sube y se agranda con un pequeño retraso entre uno y otro. */
internal fun Modifier.aparece(indice: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(indice * 70L)
        p.animateTo(1f, spring(0.75f, Spring.StiffnessLow))
    }
    graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * 60f
        val e = 0.92f + 0.08f * p.value
        scaleX = e; scaleY = e
    }
}
