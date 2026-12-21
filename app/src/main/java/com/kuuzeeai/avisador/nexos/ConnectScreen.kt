@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuuzeeai.avisador.nexos

import com.kuuzeeai.avisador.neu
import com.kuuzeeai.avisador.neuH

import com.kuuzeeai.avisador.NBoton as Button

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ConnectScreen(auto: Boolean, onConnected: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexos", Context.MODE_PRIVATE) }
    var host by remember { mutableStateOf(prefs.getString("host", "") ?: "") }
    var port by remember { mutableStateOf(prefs.getString("port", "8022") ?: "8022") }
    var user by remember { mutableStateOf(prefs.getString("user", "") ?: "") }
    var pass by remember { mutableStateOf(Vault.open(prefs.getString("pass", "") ?: "")) }
    var saved by remember { mutableStateOf(pass.isNotEmpty()) }
    var keep by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun connect() {
        busy = true
        error = ""
        scope.launch {
            val key = "fp:$host:$port"
            val known = prefs.getString(key, "") ?: ""
            val result = withContext(Dispatchers.IO) {
                runCatching { Native.connect(host, port.toIntOrNull() ?: 8022, user, pass, known, 50, 30) }
            }
            busy = false
            result.onSuccess {
                prefs.edit().putString("host", host).putString("port", port).putString("user", user)
                    .putString("pass", if (keep) Vault.seal(pass) else "").putString(key, it).apply()
                onConnected()
            }.onFailure { error = it.message ?: "No se pudo conectar" }
        }
    }

    LaunchedEffect(Unit) { if (auto && saved) connect() }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Nexos", style = MaterialTheme.typography.displayLarge)
            Text("Tu otro equipo, aquí.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Card(modifier = Modifier.neu(RoundedCornerShape(32.dp)), shape = RoundedCornerShape(32.dp), colors = CardDefaults.cardColors(containerColor = Blue.back(), contentColor = Blue.front())) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ShapeIcon(Icons.Filled.PhoneAndroid, Blue, MaterialShapes.Cookie9Sided.toShape(), 64.dp)
                    if (saved) {
                        Text("Equipo guardado", style = MaterialTheme.typography.headlineSmall)
                        Text("$user @ $host:$port", style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Text("Nuevo equipo", style = MaterialTheme.typography.headlineSmall)
                        val field = Modifier.fillMaxWidth().neuH(RoundedCornerShape(20.dp))
                        val round = RoundedCornerShape(20.dp)
                        OutlinedTextField(host, { host = it.trim() }, field, shape = round, label = { Text("IP (WiFi o Tailscale)") }, singleLine = true)
                        OutlinedTextField(port, { port = it.filter(Char::isDigit) }, field, shape = round, label = { Text("Puerto") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(user, { user = it.trim() }, field, shape = round, label = { Text("Usuario (whoami)") }, singleLine = true)
                        OutlinedTextField(pass, { pass = it }, field, shape = round, label = { Text("Contraseña") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recordar y conectar solo", Modifier.weight(1f))
                            Switch(keep, { keep = it })
                        }
                    }
                }
            }

            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (busy) {
                LoadingIndicator(Modifier.size(72.dp).align(Alignment.CenterHorizontally))
            } else {
                Button(
                    onClick = ::connect,
                    enabled = host.isNotEmpty() && user.isNotEmpty() && port.toIntOrNull() in 1..65535,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) { Text("Conectar", style = MaterialTheme.typography.titleLarge) }
                if (saved) {
                    TextButton(
                        onClick = {
                            prefs.edit().remove("pass").remove("fp:$host:$port").apply()
                            pass = ""
                            saved = false
                            error = ""
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("Olvidar equipo") }
                }
            }
        }
    }
}
