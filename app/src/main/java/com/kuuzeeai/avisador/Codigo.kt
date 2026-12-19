package com.kuuzeeai.avisador

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File

object Codigo {
    /** Baja el código de un commit y lo guarda en Descargas. Devuelve el error o null si todo bien. */
    fun bajar(ctx: Context, repo: String, sha: String): String? {
        if (sha.isEmpty()) return "Esta ejecución no trae commit"
        if (Build.VERSION.SDK_INT < 29) return "Necesita Android 10 o superior"
        val tmp = File(ctx.cacheDir, "codigo.zip")
        val r = Core.codigo(Gh.token(ctx), repo, sha, tmp.path)
        if (r.startsWith("ERR:")) return r.drop(4)
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "${repo.substringAfter('/')}-${sha.take(7)}.zip")
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return "No se pudo guardar"
        ctx.contentResolver.openOutputStream(uri)?.use { o -> tmp.inputStream().use { it.copyTo(o) } } ?: return "No se pudo guardar"
        tmp.delete()
        return null
    }
}
