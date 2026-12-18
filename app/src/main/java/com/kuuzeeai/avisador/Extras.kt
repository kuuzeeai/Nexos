package com.kuuzeeai.avisador

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.net.HttpURLConnection
import java.net.URL

/** Acciones de escritura sobre GitHub (cancelar, volver a compilar) y descarga del código. */
object Acc {
    private fun abrir(c: Context, url: String, metodo: String): HttpURLConnection {
        val h = URL(url).openConnection() as HttpURLConnection
        h.requestMethod = metodo
        h.setRequestProperty("Authorization", "Bearer " + Gh.token(c))
        h.setRequestProperty("Accept", "application/vnd.github+json")
        h.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        h.connectTimeout = 15000
        h.readTimeout = 60000
        return h
    }

    /** POST sin cuerpo. Devuelve null si salió bien o el motivo del error. */
    fun post(c: Context, path: String): String? = try {
        val h = abrir(c, "https://api.github.com$path", "POST")
        h.doOutput = true
        h.setFixedLengthStreamingMode(0)
        h.outputStream.close()
        when (val code = h.responseCode) {
            in 200..299 -> null
            403, 404 -> "Tu token necesita permiso de escritura en Actions (o la ejecución ya terminó)"
            409 -> "GitHub no deja hacerlo en este estado"
            else -> "Error $code"
        }
    } catch (e: Exception) { e.message ?: "Error" }

    /** POST con cuerpo JSON; devuelve la respuesta o lanza Exception con el motivo. */
    fun enviar(c: Context, path: String, cuerpo: String): String {
        val h = abrir(c, "https://api.github.com$path", "POST")
        h.doOutput = true
        h.setRequestProperty("Content-Type", "application/json")
        h.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }
        val code = h.responseCode
        val txt = (if (code in 200..299) h.inputStream else h.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw Exception(if (code == 401 || code == 403 || code == 404) "Tu token necesita permiso de escritura en el contenido del repo" else "Error $code")
        return txt
    }

    /** Baja el código del repo (zip) a la carpeta Descargas. Devuelve null si salió bien o el error. */
    fun codigo(ctx: Context, repo: String): String? {
        if (Build.VERSION.SDK_INT < 29) return "Necesita Android 10 o superior"
        return try {
            val h = abrir(ctx, "https://api.github.com/repos/$repo/zipball", "GET")
            h.instanceFollowRedirects = true
            if (h.responseCode !in 200..299) return "Error ${h.responseCode}"
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, repo.substringAfter('/') + ".zip")
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return "No se pudo crear el archivo"
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> h.inputStream.use { it.copyTo(o) } }
            null
        } catch (e: Exception) { e.message ?: "Error" }
    }
}

/** Repos fijados y ocultos (se guardan en el teléfono). */
object Marcas {
    fun cargar(c: Context, k: String): Set<String> = c.getSharedPreferences("marcas", Context.MODE_PRIVATE).getStringSet(k, emptySet()) ?: emptySet()
    fun guardar(c: Context, k: String, v: Set<String>) { c.getSharedPreferences("marcas", Context.MODE_PRIVATE).edit().putStringSet(k, v).apply() }
}
