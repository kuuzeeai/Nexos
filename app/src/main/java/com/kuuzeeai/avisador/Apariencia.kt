package com.kuuzeeai.avisador

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/** Una paleta de colores suaves; el tono (0-360) genera todos los colores. tono < 0 = colores del sistema. */
internal class Paleta(val nombre: String, val tono: Float)

internal val PALETAS = listOf(
    Paleta("Sistema", -1f),
    Paleta("Orion", 255f),
    Paleta("Océano", 205f),
    Paleta("Bosque", 140f),
    Paleta("Atardecer", 20f),
    Paleta("Rosa", 335f),
    Paleta("Lavanda", 282f),
    Paleta("Menta", 168f)
)

internal val MODOS = listOf("Sistema", "Claro", "Oscuro", "Negro", "Neumo")

/** Tema (0 sistema, 1 claro, 2 oscuro, 3 negro puro) y paleta elegidos, guardados en el teléfono. */
internal object Apariencia {
    private var estadoModo: MutableState<Int>? = null
    private var estadoPaleta: MutableState<Int>? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("apariencia", Context.MODE_PRIVATE)

    private fun modoEstado(ctx: Context): MutableState<Int> = estadoModo
        ?: mutableStateOf(prefs(ctx).getInt("tema_modo", 0).coerceIn(0, 4)).also { estadoModo = it }

    private fun paletaEstado(ctx: Context): MutableState<Int> = estadoPaleta
        ?: mutableStateOf(prefs(ctx).getInt("paleta", 0).coerceIn(0, PALETAS.size - 1)).also { estadoPaleta = it }

    fun modo(ctx: Context): Int = modoEstado(ctx).value
    fun fijarModo(ctx: Context, v: Int) { modoEstado(ctx).value = v; prefs(ctx).edit().putInt("tema_modo", v).apply() }
    fun paleta(ctx: Context): Int = paletaEstado(ctx).value
    fun fijarPaleta(ctx: Context, v: Int) { paletaEstado(ctx).value = v; prefs(ctx).edit().putInt("paleta", v).apply() }
}

internal fun ColorScheme.negroPuro() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF222222)
)

/** Neumorphism: todo del mismo blanco suave para que el relieve (sombras) haga la forma. */
internal val NEU_FONDO = Color(0xFFEDF0F6)
internal fun ColorScheme.neumorfo() = copy(
    background = NEU_FONDO, surface = NEU_FONDO, surfaceBright = NEU_FONDO, surfaceDim = NEU_FONDO,
    surfaceContainerLowest = NEU_FONDO, surfaceContainerLow = NEU_FONDO, surfaceContainer = NEU_FONDO,
    surfaceContainerHigh = NEU_FONDO, surfaceContainerHighest = NEU_FONDO,
    primaryContainer = NEU_FONDO, secondaryContainer = NEU_FONDO, tertiaryContainer = NEU_FONDO, errorContainer = NEU_FONDO,
    outline = Color(0xFFB4BCCD), outlineVariant = Color(0xFFD5DAE5)
)

private fun hsl(h: Float, s: Float, l: Float): Color = Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

/** Colores suaves a partir de un tono. */
internal fun esquemaPaleta(h: Float, oscuro: Boolean): ColorScheme =
    if (!oscuro) lightColorScheme(
        primary = hsl(h, .40f, .42f), onPrimary = hsl(h, .2f, .98f),
        primaryContainer = hsl(h, .75f, .90f), onPrimaryContainer = hsl(h, .55f, .16f),
        inversePrimary = hsl(h, .8f, .8f),
        secondary = hsl(h + 15, .22f, .42f), onSecondary = Color.White,
        secondaryContainer = hsl(h + 15, .38f, .89f), onSecondaryContainer = hsl(h + 15, .3f, .15f),
        tertiary = hsl(h + 70, .28f, .40f), onTertiary = Color.White,
        tertiaryContainer = hsl(h + 70, .55f, .88f), onTertiaryContainer = hsl(h + 70, .4f, .14f),
        background = hsl(h, .35f, .975f), onBackground = hsl(h, .2f, .1f),
        surface = hsl(h, .35f, .975f), onSurface = hsl(h, .2f, .1f),
        surfaceVariant = hsl(h, .25f, .90f), onSurfaceVariant = hsl(h, .12f, .30f),
        surfaceTint = hsl(h, .40f, .42f),
        outline = hsl(h, .08f, .46f), outlineVariant = hsl(h, .15f, .80f),
        surfaceBright = hsl(h, .35f, .975f), surfaceDim = hsl(h, .2f, .86f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = hsl(h, .4f, .965f),
        surfaceContainer = hsl(h, .3f, .94f), surfaceContainerHigh = hsl(h, .25f, .92f),
        surfaceContainerHighest = hsl(h, .22f, .90f)
    ) else darkColorScheme(
        primary = hsl(h, .85f, .80f), onPrimary = hsl(h, .5f, .20f),
        primaryContainer = hsl(h, .35f, .30f), onPrimaryContainer = hsl(h, .9f, .90f),
        inversePrimary = hsl(h, .4f, .42f),
        secondary = hsl(h + 15, .35f, .78f), onSecondary = hsl(h + 15, .3f, .20f),
        secondaryContainer = hsl(h + 15, .2f, .28f), onSecondaryContainer = hsl(h + 15, .4f, .90f),
        tertiary = hsl(h + 70, .4f, .78f), onTertiary = hsl(h + 70, .4f, .18f),
        tertiaryContainer = hsl(h + 70, .25f, .28f), onTertiaryContainer = hsl(h + 70, .5f, .90f),
        background = hsl(h, .25f, .08f), onBackground = hsl(h, .2f, .90f),
        surface = hsl(h, .25f, .08f), onSurface = hsl(h, .2f, .90f),
        surfaceVariant = hsl(h, .12f, .25f), onSurfaceVariant = hsl(h, .15f, .78f),
        surfaceTint = hsl(h, .85f, .80f),
        outline = hsl(h, .08f, .58f), outlineVariant = hsl(h, .1f, .30f),
        surfaceBright = hsl(h, .15f, .22f), surfaceDim = hsl(h, .25f, .08f),
        surfaceContainerLowest = hsl(h, .25f, .06f), surfaceContainerLow = hsl(h, .22f, .10f),
        surfaceContainer = hsl(h, .2f, .12f), surfaceContainerHigh = hsl(h, .18f, .16f),
        surfaceContainerHighest = hsl(h, .16f, .20f)
    )
