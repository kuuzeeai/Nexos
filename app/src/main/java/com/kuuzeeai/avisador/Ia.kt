package com.kuuzeeai.avisador

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Un proveedor de modelos con formato OpenAI (el que usan casi todos). [base] no lleva «/chat/completions». */
/** Error de la IA; [cambiarModelo] = conviene probar otro modelo o proveedor (clave, saldo, modelo inexistente, respuesta vacía). */
class ErrorIa(mensaje: String, val cambiarModelo: Boolean) : Exception(mensaje)

class Prov(val id: String, val nombre: String, val base: String, val ayuda: String, val enlace: String? = null, val sugeridos: List<String> = emptyList()) {
    val propio: Boolean get() = id == "propio"
}

object Provs {
    val lista: List<Prov> = listOf(
        Prov("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "Gratis", "https://aistudio.google.com/apikey", listOf("gemini-2.5-flash", "gemini-2.5-pro")),
        Prov("openai", "OpenAI", "https://api.openai.com/v1", "platform.openai.com", "https://platform.openai.com/api-keys"),
        Prov("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "Tiene modelos gratis (:free)", "https://openrouter.ai/keys"),
        Prov("groq", "Groq", "https://api.groq.com/openai/v1", "Gratis · muy rápido", "https://console.groq.com/keys"),
        Prov("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "platform.deepseek.com", "https://platform.deepseek.com/api_keys", listOf("deepseek-chat", "deepseek-reasoner")),
        Prov("mistral", "Mistral", "https://api.mistral.ai/v1", "console.mistral.ai", "https://console.mistral.ai/api-keys"),
        Prov("xai", "xAI (Grok)", "https://api.x.ai/v1", "console.x.ai", "https://console.x.ai"),
        Prov("together", "Together AI", "https://api.together.xyz/v1", "api.together.ai", "https://api.together.ai/settings/api-keys"),
        Prov("fireworks", "Fireworks AI", "https://api.fireworks.ai/inference/v1", "fireworks.ai", "https://fireworks.ai/account/api-keys"),
        Prov("cerebras", "Cerebras", "https://api.cerebras.ai/v1", "Gratis · muy rápido", "https://cloud.cerebras.ai"),
        Prov("moonshot", "Moonshot (Kimi)", "https://api.moonshot.ai/v1", "platform.moonshot.ai", "https://platform.moonshot.ai"),
        Prov("zai", "Z.ai (GLM)", "https://api.z.ai/api/paas/v4", "z.ai", "https://z.ai/manage-apikey/apikey-list"),
        Prov("nvidia", "NVIDIA", "https://integrate.api.nvidia.com/v1", "build.nvidia.com · modelos gratis", "https://build.nvidia.com/settings/api-keys"),
        Prov("propio", "Tu propio servidor", "", "Ollama, LM Studio o cualquier URL tipo OpenAI"),
    )
    fun porId(id: String): Prov? = lista.firstOrNull { it.id == id }
}

/** Guarda una clave cifrada con el Android Keystore (AES-GCM). Nunca va en el código ni en texto plano. */
class ClaveSegura(context: Context, private val campo: String) {
    private val sp = context.getSharedPreferences("actions_secretos", Context.MODE_PRIVATE)

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return g.generateKey()
    }

    fun tiene(): Boolean = sp.contains(campo)

    /** Un valor vacío borra la clave. */
    fun guardar(valor: String) {
        if (valor.isBlank()) { sp.edit().remove(campo).apply(); return }
        val ci = Cipher.getInstance("AES/GCM/NoPadding")
        ci.init(Cipher.ENCRYPT_MODE, llave())
        val datos = ci.iv + ci.doFinal(valor.toByteArray(Charsets.UTF_8))
        sp.edit().putString(campo, Base64.encodeToString(datos, Base64.NO_WRAP)).apply()
    }

    fun leer(): String {
        val b64 = sp.getString(campo, null) ?: return ""
        return try {
            val d = Base64.decode(b64, Base64.NO_WRAP)
            val ci = Cipher.getInstance("AES/GCM/NoPadding")
            ci.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, d.copyOfRange(0, 12)))
            String(ci.doFinal(d, 12, d.size - 12), Charsets.UTF_8)
        } catch (e: Exception) { "" }
    }

    private companion object { const val ALIAS = "actions_clave" }
}

object Ia {
    private fun sp(c: Context) = c.getSharedPreferences("ia", Context.MODE_PRIVATE)

    fun activo(c: Context): String = sp(c).getString("activo", "") ?: ""
    fun fijarActivo(c: Context, v: String) { sp(c).edit().putString("activo", v).apply() }
    fun urlPropio(c: Context): String = sp(c).getString("url", "") ?: ""
    fun fijarUrl(c: Context, v: String) { sp(c).edit().putString("url", v).apply() }
    fun clave(c: Context, id: String) = ClaveSegura(c, "prov_$id")
    fun base(c: Context, p: Prov): String = if (p.propio) urlPropio(c) else p.base
    fun conectado(c: Context, p: Prov): Boolean = if (p.propio) urlPropio(c).isNotBlank() else clave(c, p.id).tiene()

    fun modelos(c: Context, p: Prov): List<String> {
        val s = sp(c).getString("mod_" + p.id, null)
        val l = if (s == null) emptyList() else runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
        return l.ifEmpty { p.sugeridos }
    }
    fun guardarModelos(c: Context, id: String, l: List<String>) { sp(c).edit().putString("mod_$id", JSONArray(l).toString()).apply() }

    private fun error(nombre: String, codigo: Int, cuerpo: String): String {
        val msg = runCatching { JSONObject(cuerpo).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        return when (codigo) {
            401, 403 -> "$nombre rechazó la clave"
            404 -> "$nombre: modelo o dirección no encontrada"
            429 -> "$nombre: demasiadas peticiones o sin saldo"
            else -> "$nombre: " + msg.ifBlank { "error $codigo" }
        }
    }

    /** Pide la lista de modelos (GET /models) y la guarda. Bloqueante: llamar fuera del hilo principal. */
    fun listar(c: Context, p: Prov): List<String> {
        val h = URL(base(c, p).trimEnd('/') + "/models").openConnection() as HttpURLConnection
        try {
            h.connectTimeout = 15000; h.readTimeout = 30000
            val k = clave(c, p.id).leer()
            if (k.isNotBlank()) h.setRequestProperty("Authorization", "Bearer " + k.trim())
            val code = h.responseCode
            if (code !in 200..299) throw ErrorIa(error(p.nombre, code, h.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()), code in 400..499)
            val t = h.inputStream.bufferedReader().use { it.readText() }.trim()
            val a = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("data") ?: JSONArray()
            val l = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id")?.removePrefix("models/")?.takeIf { s -> s.isNotBlank() } }.distinct().sorted()
            guardarModelos(c, p.id, l)
            return l
        } finally { h.disconnect() }
    }

    /** Una pregunta, una respuesta (sin streaming). [ref] = «proveedor/modelo». Bloqueante. */
    fun chat(c: Context, ref: String, sistema: String, usuario: String): String {
        val id = ref.substringBefore('/'); val modelo = ref.substringAfter('/')
        val p = Provs.porId(id) ?: throw Exception("Proveedor desconocido")
        val h = URL(base(c, p).trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection
        try {
            h.requestMethod = "POST"; h.doOutput = true
            h.connectTimeout = 15000; h.readTimeout = 180000
            h.setRequestProperty("Content-Type", "application/json")
            val k = clave(c, p.id).leer()
            if (k.isNotBlank()) h.setRequestProperty("Authorization", "Bearer " + k.trim())
            val cuerpo = JSONObject().put("model", modelo).put("temperature", 0.2).put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", sistema))
                    .put(JSONObject().put("role", "user").put("content", usuario))
            )
            h.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }
            val code = h.responseCode
            if (code !in 200..299) throw ErrorIa(error(p.nombre, code, h.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()), code in 400..499)
            val t = h.inputStream.bufferedReader().use { it.readText() }
            val m = JSONObject(t).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val r = m?.optString("content").orEmpty()
            if (r.isBlank()) throw ErrorIa("${p.nombre} no devolvió texto", true)
            return r
        } finally { h.disconnect() }
    }
}
