package com.kuuzeeai.avisador

import com.kuuzeeai.avisador.NBoton as Button
import com.kuuzeeai.avisador.NBotonT as FilledTonalButton

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lista de proveedores de IA (como en Destino): elige uno, pega la clave y escoge el modelo. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PantallaIa(alVolver: () -> Unit, alProveedor: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val activo = Ia.activo(ctx)
    Column(Modifier.fillMaxSize()) {
        Barra("IA para arreglar", alVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                if (activo.isBlank()) "Elige un proveedor, pega tu clave y escoge el modelo." else "En uso: ${activo.substringAfter('/')} (${Provs.porId(activo.substringBefore('/'))?.nombre ?: ""})",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp)
            )
            Provs.lista.forEachIndexed { i, p ->
                val conectado = Ia.conectado(ctx, p)
                Entrada(i) {
                    Surface(onClick = { alProveedor(p.id) }, shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(28.dp))) {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).background(if (conectado) c.primaryContainer else c.surfaceContainerHighest, MaterialShapes.Cookie6Sided.toShape()), Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_ia), null, tint = if (conectado) c.onPrimaryContainer else c.onSurfaceVariant, modifier = Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text(p.nombre, style = MaterialTheme.typography.titleMediumEmphasized)
                                val sub = when {
                                    activo.startsWith(p.id + "/") -> "En uso · ${activo.substringAfter('/')}"
                                    conectado -> "Conectado"
                                    else -> p.ayuda
                                }
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PantallaProveedor(id: String, alVolver: () -> Unit) {
    val p = Provs.porId(id)
    if (p == null) { alVolver(); return }
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val clave = remember(id) { Ia.clave(ctx, id) }
    var hayClave by remember(id) { mutableStateOf(clave.tiene()) }
    var texto by remember(id) { mutableStateOf("") }
    var url by remember(id) { mutableStateOf(Ia.urlPropio(ctx)) }
    var cargando by remember { mutableStateOf(false) }
    var modelos by remember(id) { mutableStateOf(Ia.modelos(ctx, p)) }
    var busqueda by remember(id) { mutableStateOf("") }
    var aMano by remember(id) { mutableStateOf("") }
    var activo by remember(id) { mutableStateOf(Ia.activo(ctx)) }
    val conectado = if (p.propio) url.isNotBlank() else hayClave

    val cargar: () -> Unit = {
        if (!cargando) {
            cargando = true
            scope.launch {
                val e = withContext(Dispatchers.IO) { runCatching { Ia.listar(ctx, p) }.fold({ null }, { it.message ?: "No pude pedir los modelos" }) }
                if (e == null) { modelos = Ia.modelos(ctx, p); Toast.makeText(ctx, "${modelos.size} modelos de ${p.nombre}", Toast.LENGTH_SHORT).show() }
                else Toast.makeText(ctx, e, Toast.LENGTH_LONG).show()
                cargando = false
            }
        }
    }
    LaunchedEffect(id) { if (conectado && Ia.modelos(ctx, p).isEmpty()) cargar() }

    Column(Modifier.fillMaxSize()) {
        Barra(p.nombre, alVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (p.propio) {
                Text("Dirección", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 8.dp))
                OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth().neuH(RoundedCornerShape(20.dp)), singleLine = true, shape = RoundedCornerShape(20.dp),
                    placeholder = { Text("http://192.168.1.5:11434/v1") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Text("Ollama: …:11434/v1 · LM Studio: …:1234/v1", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                FilledTonalButton(enabled = url.isNotBlank() && url.trim() != Ia.urlPropio(ctx), onClick = {
                    Ia.fijarUrl(ctx, url.trim().trimEnd('/')); url = Ia.urlPropio(ctx); cargar()
                }) { Text("Guardar dirección") }
            }
            Text(if (p.propio) "Clave (opcional)" else "Clave API", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().neuH(RoundedCornerShape(20.dp)), singleLine = true, shape = RoundedCornerShape(20.dp),
                placeholder = { Text(if (hayClave) "Reemplazar clave" else "Pega tu clave") },
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = texto.isNotBlank(), onClick = {
                    clave.guardar(texto.trim()); texto = ""; hayClave = clave.tiene()
                    if (!p.propio || url.isNotBlank()) cargar()
                }) { Text("Guardar clave") }
                if (p.enlace != null) TextButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.enlace)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Conseguir clave") }
            }
            if (conectado) {
                Row(Modifier.padding(start = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Modelos", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                    TextButton(enabled = !cargando, onClick = cargar) { Text(if (cargando) "Cargando…" else "Actualizar") }
                }
                if (modelos.size > 8) OutlinedTextField(busqueda, { busqueda = it }, Modifier.fillMaxWidth().neuH(RoundedCornerShape(20.dp)), singleLine = true, shape = RoundedCornerShape(20.dp), placeholder = { Text("Buscar modelo") })
                val lista = modelos.filter { busqueda.isBlank() || it.contains(busqueda.trim(), ignoreCase = true) }
                if (lista.isEmpty()) Text(if (modelos.isEmpty()) "Sin modelos todavía. Toca «Actualizar» o agrégalo a mano." else "Ninguno coincide.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                for (m in lista.take(60)) {
                    val ref = "${p.id}/$m"
                    val sel = activo == ref
                    Surface(
                        onClick = { Ia.fijarActivo(ctx, ref); activo = ref }, shape = RoundedCornerShape(24.dp),
                        color = if (sel) c.primaryContainer else c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().neu(RoundedCornerShape(24.dp))
                    ) {
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(m, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (sel) c.onPrimaryContainer else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (sel) Icon(painterResource(R.drawable.ic_check), "En uso", tint = c.onPrimaryContainer, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                if (lista.size > 60) Text("Hay ${lista.size} modelos; busca para ver los demás.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                Text("Agregar a mano", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 8.dp, top = 10.dp))
                OutlinedTextField(aMano, { aMano = it }, Modifier.fillMaxWidth().neuH(RoundedCornerShape(20.dp)), singleLine = true, shape = RoundedCornerShape(20.dp), placeholder = { Text("nombre-del-modelo") })
                FilledTonalButton(enabled = aMano.isNotBlank(), onClick = {
                    val m = aMano.trim(); modelos = (listOf(m) + modelos).distinct(); Ia.guardarModelos(ctx, p.id, modelos)
                    Ia.fijarActivo(ctx, "${p.id}/$m"); activo = "${p.id}/$m"; aMano = ""
                }) { Text("Usar este modelo") }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp))
        }
    }
}
