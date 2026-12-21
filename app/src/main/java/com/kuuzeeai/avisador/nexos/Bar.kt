package com.kuuzeeai.avisador.nexos

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

private val barIcons = listOf(Icons.Outlined.Home, Icons.Outlined.PlayCircle, Icons.Outlined.Folder, Icons.Outlined.Terminal)

// Barra flotante copiada de Jikai.
@Composable
fun Glass(
    backdrop: Backdrop, modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(3.dp.toPx())
                    lens(8.dp.toPx(), 16.dp.toPx())
                },
                onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.25f)) },
            )
            .padding(padding),
    ) { content() }
}

@Composable
fun FloatingBar(backdrop: Backdrop, tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Glass(backdrop, padding = PaddingValues(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0 to "Inicio", 1 to "Actions", 2 to "Archivos", 3 to "Terminal").forEach { (i, name) ->
                    val on = tab == i
                    Row(
                        Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.28f else 0f))
                            .clickable { onTab(i) }.animateContentSize(spring(dampingRatio = 0.7f, stiffness = 420f))
                            .height(44.dp).padding(horizontal = 18.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        Icon(barIcons[i], name, Modifier.size(22.dp), tint = Color.White)
                        if (on) Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

