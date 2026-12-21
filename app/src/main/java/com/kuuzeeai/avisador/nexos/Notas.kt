@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import com.kuuzeeai.avisador.neu
import com.kuuzeeai.avisador.neuH

import com.kuuzeeai.avisador.NIcono as FilledTonalIconButton
import com.kuuzeeai.avisador.NIconoF as FilledIconButton
import com.kuuzeeai.avisador.NFab as FloatingActionButton

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Nota(val id: Long, val titulo: String, val texto: String, val mod: Long)

/** Notas guardadas solo en este teléfono. */
object Notas {
    private fun p(c: Context) = c.getSharedPreferences("notas", Context.MODE_PRIVATE)
    fun leer(c: Context): List<Nota> = runCatching {
        val a = JSONArray(p(c).getString("l", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).run { Nota(getLong("i"), getString("t"), getString("x"), getLong("m")) } }
    }.getOrDefault(emptyList())
    fun guardar(c: Context, l: List<Nota>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("i", it.id).put("t", it.titulo).put("x", it.texto).put("m", it.mod)) }
        p(c).edit().putString("l", a.toString()).apply()
    }
}

private fun fecha(t: Long) = SimpleDateFormat("d MMM h:mm a", Locale("es")).format(Date(t))

@Composable
fun PantallaNotas() {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var notas by remember { mutableStateOf(Notas.leer(ctx)) }
    var abierta by remember { mutableStateOf<Nota?>(null) }
    var buscar by remember { mutableStateOf("") }
    fun cambiar(l: List<Nota>) { notas = l; Notas.guardar(ctx, l) }
    val n = abierta
    if (n != null) {
        Editor(
            n,
            alCambiar = { x -> abierta = x; cambiar(listOf(x) + notas.filter { it.id != x.id }) },
            alCerrar = {
                if (n.titulo.isBlank() && n.texto.isBlank()) cambiar(notas.filter { it.id != n.id })
                abierta = null
            },
            alBorrar = { cambiar(notas.filter { it.id != n.id }); abierta = null },
        )
        return
    }
    Box(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) {
        val lista = notas.filter { it.titulo.contains(buscar, true) || it.texto.contains(buscar, true) }
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Notas", Modifier.padding(start = 10.dp, bottom = 14.dp), style = MaterialTheme.typography.displayMedium)
                TextField(
                    buscar, { buscar = it }, Modifier.fillMaxWidth().neuH(CircleShape), singleLine = true, shape = CircleShape,
                    placeholder = { Text("Buscar") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                )
            }
            itemsIndexed(lista, key = { _, x -> x.id }) { i, x ->
                val (fondo, tinta) = when (i % 3) {
                    0 -> c.primaryContainer to c.onPrimaryContainer
                    1 -> c.secondaryContainer to c.onSecondaryContainer
                    else -> c.tertiaryContainer to c.onTertiaryContainer
                }
                Surface({ abierta = x }, Modifier.fillMaxWidth().neu(RoundedCornerShape(32.dp)), shape = RoundedCornerShape(32.dp), color = fondo, contentColor = tinta) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(x.titulo.ifBlank { x.texto.trim().substringBefore('\n') }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (x.titulo.isNotBlank() && x.texto.isNotBlank()) Text(x.texto.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fecha(x.mod), style = MaterialTheme.typography.labelMedium, color = tinta.copy(alpha = 0.7f))
                    }
                }
            }
        }
        FloatingActionButton(
            { val t = System.currentTimeMillis(); abierta = Nota(t, "", "", t) },
            Modifier.align(Alignment.BottomEnd).padding(16.dp), shape = CircleShape,
        ) { Icon(Icons.Filled.Add, "Nueva nota") }
    }
}

@Composable
private fun Campo(valor: String, pista: String, estilo: TextStyle, modifier: Modifier, alCambiar: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    BasicTextField(
        valor, alCambiar, modifier, textStyle = estilo.copy(color = c.onBackground), cursorBrush = SolidColor(c.primary),
        decorationBox = { campo -> Box { if (valor.isEmpty()) Text(pista, style = estilo, color = c.outline); campo() } },
    )
}

@Composable
private fun Editor(n: Nota, alCambiar: (Nota) -> Unit, alCerrar: () -> Unit, alBorrar: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var borrar by remember { mutableStateOf(false) }
    BackHandler(onBack = alCerrar)
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalIconButton(alCerrar) { Icon(Icons.Filled.ArrowBack, "Atrás") }
            Spacer(Modifier.weight(1f))
            IconButton({
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${n.titulo}\n${n.texto}".trim())
                ctx.startActivity(Intent.createChooser(i, "Compartir"))
            }) { Icon(Icons.Filled.Share, "Compartir") }
            IconButton({ borrar = true }) { Icon(Icons.Filled.Delete, "Eliminar") }
            FilledIconButton(alCerrar) { Icon(Icons.Filled.Check, "Listo") }
        }
        Campo(n.titulo, "Título", MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth()) { alCambiar(n.copy(titulo = it, mod = System.currentTimeMillis())) }
        Text("${fecha(n.mod)}  |  ${n.texto.length} caracteres", Modifier.padding(top = 8.dp, bottom = 18.dp), style = MaterialTheme.typography.bodySmall, color = c.outline)
        Campo(n.texto, "Escribe aquí", MaterialTheme.typography.bodyLarge, Modifier.fillMaxWidth().weight(1f)) { alCambiar(n.copy(texto = it, mod = System.currentTimeMillis())) }
    }
    if (borrar) AlertDialog(
        onDismissRequest = { borrar = false }, shape = RoundedCornerShape(36.dp),
        title = { Text("¿Eliminar nota?") },
        confirmButton = { TextButton({ borrar = false; alBorrar() }) { Text("Eliminar") } },
        dismissButton = { TextButton({ borrar = false }) { Text("Cancelar") } },
    )
}
