package com.kuuzeeai.avisador

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable

/** True cuando el tema elegido es Neumorphism. */
internal val LocalNeu = compositionLocalOf { false }

/** Relieve suave: sombra clara arriba-izquierda y sombra oscura abajo-derecha. No hace nada si el tema no es Neumorphism. */
internal fun Modifier.neu(forma: Shape): Modifier = composed {
    if (!LocalNeu.current) Modifier else Modifier.drawBehind {
        val o = forma.createOutline(size, layoutDirection, this)
        val p = when (o) {
            is Outline.Generic -> o.path
            is Outline.Rounded -> Path().apply { addRoundRect(o.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(o.rect) }
        }.asAndroidPath()
        val d = 6.dp.toPx()
        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(d * 2f, BlurMaskFilter.Blur.NORMAL)
        }
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save(); n.translate(d, d); pintura.color = 0xAAA9B3C8.toInt(); n.drawPath(p, pintura); n.restore()
            n.save(); n.translate(-d, -d); pintura.color = 0xFFFFFFFF.toInt(); n.drawPath(p, pintura); n.restore()
        }
    }
}

// ---- Botones: en Neumorphism quedan blancos con relieve; en los otros temas son los de Material ----

@Composable
private fun neuColores(): ButtonColors {
    val c = MaterialTheme.colorScheme
    return ButtonDefaults.buttonColors(
        containerColor = NEU_FONDO, contentColor = c.primary,
        disabledContainerColor = NEU_FONDO, disabledContentColor = c.onSurface.copy(alpha = 0.38f)
    )
}

@Composable
internal fun NBoton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonDefaults.shape, content: @Composable RowScope.() -> Unit) {
    if (LocalNeu.current) Button(onClick = onClick, modifier = modifier.neu(shape), enabled = enabled, shape = shape, colors = neuColores(), content = content)
    else Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, content = content)
}

@Composable
internal fun NBotonT(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonDefaults.shape, content: @Composable RowScope.() -> Unit) {
    if (LocalNeu.current) FilledTonalButton(onClick = onClick, modifier = modifier.neu(shape), enabled = enabled, shape = shape, colors = neuColores(), content = content)
    else FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, content = content)
}

@Composable
internal fun NIcono(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (LocalNeu.current) FilledTonalIconButton(
        onClick = onClick, modifier = modifier.neu(CircleShape),
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = NEU_FONDO, contentColor = MaterialTheme.colorScheme.primary),
        content = content
    ) else FilledTonalIconButton(onClick = onClick, modifier = modifier, content = content)
}

@Composable
internal fun NIconoF(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (LocalNeu.current) FilledIconButton(
        onClick = onClick, modifier = modifier.neu(CircleShape),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = NEU_FONDO, contentColor = MaterialTheme.colorScheme.primary),
        content = content
    ) else FilledIconButton(onClick = onClick, modifier = modifier, content = content)
}

@Composable
internal fun NFab(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = FloatingActionButtonDefaults.shape, content: @Composable () -> Unit) {
    if (LocalNeu.current) FloatingActionButton(
        onClick = onClick, modifier = modifier.neu(shape), shape = shape,
        containerColor = NEU_FONDO, contentColor = MaterialTheme.colorScheme.primary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        content = content
    ) else FloatingActionButton(onClick = onClick, modifier = modifier, shape = shape, content = content)
}

@Composable
internal fun NFabP(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (LocalNeu.current) SmallFloatingActionButton(
        onClick = onClick, modifier = modifier.neu(RoundedCornerShape(12.dp)), shape = RoundedCornerShape(12.dp),
        containerColor = NEU_FONDO, contentColor = MaterialTheme.colorScheme.primary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        content = content
    ) else SmallFloatingActionButton(onClick = onClick, modifier = modifier, content = content)
}

@Composable
internal fun NFabX(onClick: () -> Unit, icon: @Composable () -> Unit, text: @Composable () -> Unit, modifier: Modifier = Modifier) {
    if (LocalNeu.current) ExtendedFloatingActionButton(
        onClick = onClick, modifier = modifier.neu(RoundedCornerShape(16.dp)), icon = icon, text = text, shape = RoundedCornerShape(16.dp),
        containerColor = NEU_FONDO, contentColor = MaterialTheme.colorScheme.primary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) else ExtendedFloatingActionButton(onClick = onClick, modifier = modifier, icon = icon, text = text)
}

/** Relieve hundido (campos de texto): sombra oscura adentro arriba-izquierda y clara abajo-derecha. */
internal fun Modifier.neuH(forma: Shape): Modifier = composed {
    if (!LocalNeu.current) Modifier else Modifier.drawWithContent {
        drawContent()
        val o = forma.createOutline(size, layoutDirection, this)
        val p = when (o) {
            is Outline.Generic -> o.path
            is Outline.Rounded -> Path().apply { addRoundRect(o.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(o.rect) }
        }.asAndroidPath()
        val d = 3.dp.toPx()
        val m = d * 8f
        val marco = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
            addRect(-m, -m, size.width + m, size.height + m, android.graphics.Path.Direction.CW)
            addPath(p)
        }
        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(d * 1.6f, BlurMaskFilter.Blur.NORMAL)
        }
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save(); n.clipPath(p)
            n.save(); n.translate(d, d); pintura.color = 0x99A9B3C8.toInt(); n.drawPath(marco, pintura); n.restore()
            n.save(); n.translate(-d, -d); pintura.color = 0xFFFFFFFF.toInt(); n.drawPath(marco, pintura); n.restore()
            n.restore()
        }
    }
}
