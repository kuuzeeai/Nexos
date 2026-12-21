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
        return release(ctx, repo, run)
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
        abrir(ctx, f)
        return null
    }

    private fun abrir(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fp", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Baja el .apk de la release de esa ejecución (tag que termina en su número) o, si no hay, la última. */
    fun release(ctx: Context, repo: String, run: Long = 0L): String? = try {
        val sufijo = if (run != 0L) "-" + org.json.JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$run")).optInt("run_number") else ""
        val rs = org.json.JSONArray(Gh.get(ctx, "/repos/$repo/releases?per_page=30"))
        var o: org.json.JSONObject? = null
        for (k in 0 until rs.length()) {
            val x = rs.getJSONObject(k)
            if (sufijo.isNotEmpty() && x.optString("tag_name").endsWith(sufijo)) { o = x; break }
        }
        if (o == null && rs.length() > 0) o = rs.getJSONObject(0)
        var asset: org.json.JSONObject? = null
        val aa = o?.optJSONArray("assets")
        if (aa != null) for (k in 0 until aa.length()) if (aa.getJSONObject(k).optString("name").endsWith(".apk")) { asset = aa.getJSONObject(k); break }
        if (asset == null) "No hay archivo para instalar" else {
            val dir = File(ctx.cacheDir, "apk").apply { deleteRecursively(); mkdirs() }
            val f = File(dir, asset.optString("name", "app.apk"))
            var c = java.net.URL("https://api.github.com/repos/$repo/releases/assets/${asset.getLong("id")}").openConnection() as java.net.HttpURLConnection
            c.setRequestProperty("Authorization", "Bearer " + Gh.token(ctx))
            c.setRequestProperty("Accept", "application/octet-stream")
            c.instanceFollowRedirects = false
            if (c.responseCode in 300..399) {
                val loc = c.getHeaderField("Location"); c.disconnect()
                c = java.net.URL(loc).openConnection() as java.net.HttpURLConnection
            }
            if (c.responseCode !in 200..299) "Error ${c.responseCode} al bajar la release" else {
                c.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }
                if (run != 0L) ctx.getSharedPreferences("bajados", Context.MODE_PRIVATE).edit().putLong(repo, run).apply()
                abrir(ctx, f)
                null
            }
        }
    } catch (e: Exception) { e.message ?: "Error al bajar la release" }
}
