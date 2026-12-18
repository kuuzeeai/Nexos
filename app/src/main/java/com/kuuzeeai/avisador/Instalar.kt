package com.kuuzeeai.avisador

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipInputStream

object Instalar {
    private fun carpeta(ctx: Context) = File(ctx.cacheDir, "apk")
    fun contar(ctx: Context): Int = carpeta(ctx).listFiles()?.size ?: 0
    fun bajado(ctx: Context, repo: String): Long = ctx.getSharedPreferences("bajados", Context.MODE_PRIVATE).getLong(repo, 0L)
    /** Instala el primer archivo vigente de una ejecución. */
    fun ultima(ctx: Context, repo: String, run: Long): String? {
        val a = org.json.JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$run/artifacts")).getJSONArray("artifacts")
        for (k in 0 until a.length()) {
            val o = a.getJSONObject(k)
            if (!o.optBoolean("expired")) return bajar(ctx, repo, o.getLong("id"), o.optString("name", "app"), run)
        }
        return "No hay archivo para instalar"
    }
    fun limpiar(ctx: Context) { carpeta(ctx).deleteRecursively() }

    /** Baja el artefacto, saca el .apk y abre el instalador. Devuelve el error o null si todo bien. */
    fun bajar(ctx: Context, repo: String, id: Long, nombre: String, run: Long = 0L): String? {
        val dir = File(ctx.cacheDir, "apk").apply { deleteRecursively(); mkdirs() }
        val zip = File(dir, "a.zip")
        val r = Core.descargar(Gh.token(ctx), repo, id.toString(), zip.path)
        if (r.startsWith("ERR:")) return r.drop(4)
        var apk: File? = null
        ZipInputStream(zip.inputStream()).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.endsWith(".apk")) {
                    val f = File(dir, nombre.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk")
                    f.outputStream().use { z.copyTo(it) }
                    apk = f
                    break
                }
                e = z.nextEntry
            }
        }
        zip.delete()
        val f = apk ?: return "El archivo no trae un .apk"
        if (run != 0L) ctx.getSharedPreferences("bajados", Context.MODE_PRIVATE).edit().putLong(repo, run).apply()
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fp", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return null
    }
}
