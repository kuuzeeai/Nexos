package com.kuuzeeai.avisador

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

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
