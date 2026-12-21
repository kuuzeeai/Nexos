@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador

import com.kuuzeeai.avisador.NBoton as Button
import com.kuuzeeai.avisador.NBotonT as FilledTonalButton

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kuuzeeai.avisador.nexos.Opciones
import com.kuuzeeai.avisador.nexos.Sesion

/** Ajustes de la terminal remota (lo que antes era Nexos): letra, equipo guardado y cerrar sesión. */
@Composable
fun PantallaTerminalAjustes(alVolver: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("nexos", Context.MODE_PRIVATE) }
    var olvidado by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Barra("Terminal", alVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Entrada(0) {
                Seccion("Tamaño de letra: ${Opciones.letra}") {
                    Slider(Opciones.letra.toFloat(), { Opciones.letra(ctx, it.toInt()) }, valueRange = 8f..24f, steps = 15)
                    Text("También puedes pellizcar la terminal. Mantén pulsado para copiar, pegar o abrir sesiones.")
                }
            }
            Entrada(1) {
                Seccion("Equipo") {
                    val host = prefs.getString("host", "") ?: ""
                    Text(if (host.isEmpty()) "Sin equipo guardado" else "${prefs.getString("user", "")} @ $host:${prefs.getString("port", "")}")
                    Button({
                        prefs.edit().remove("pass").remove("fp:$host:${prefs.getString("port", "")}").apply()
                        olvidado = true
                    }, enabled = !olvidado && host.isNotEmpty()) { Text(if (olvidado) "Contraseña olvidada" else "Olvidar contraseña") }
                }
            }
            Entrada(2) {
                FilledTonalButton({ Sesion.cerrar(); alVolver() }, Modifier.fillMaxWidth().height(64.dp), enabled = Sesion.conectado) {
                    Text("Cerrar sesión", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp))
        }
    }
}
