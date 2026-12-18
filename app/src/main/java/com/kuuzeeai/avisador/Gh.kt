package com.kuuzeeai.avisador

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k)

object Gh {
    const val GREEN = 0xFF3FB950.toInt()
    const val RED = 0xFFF85149.toInt()
    const val YEL = 0xFFD29922.toInt()
    const val DIM = 0xFF8B949E.toInt()

    fun token(c: Context): String = c.getSharedPreferences("p", 0).getString("t", "") ?: ""
    fun saveToken(c: Context, t: String) = c.getSharedPreferences("p", 0).edit().putString("t", t.trim()).apply()

    /** GET a la API de GitHub; devuelve el JSON como texto o lanza Exception con el motivo. */
    fun get(c: Context, path: String): String {
        val cn = URL("https://api.github.com$path").openConnection() as HttpURLConnection
        cn.connectTimeout = 15000
        cn.readTimeout = 20000
        cn.setRequestProperty("Authorization", "Bearer ${token(c)}")
        cn.setRequestProperty("Accept", "application/vnd.github+json")
        cn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        val code = cn.responseCode
        val s = (if (code in 200..299) cn.inputStream else cn.errorStream)?.bufferedReader()?.readText() ?: ""
        cn.disconnect()
        if (code !in 200..299) throw Exception(if (code == 401) "Token inválido o vencido (401)" else "GitHub respondió $code")
        return s
    }

    /** Símbolo y color según estado, como en GitHub Actions. */
    fun state(st: String, co: String): Pair<String, Int> = when (st) {
        "completed" -> when (co) {
            "success" -> Pair("✓", GREEN)
            "failure", "timed_out", "startup_failure" -> Pair("✕", RED)
            "cancelled" -> Pair("⊘", DIM)
            else -> Pair("–", DIM)
        }
        "in_progress" -> Pair("●", YEL)
        else -> Pair("○", YEL)
    }

    fun label(st: String, co: String): String = when (st) {
        "completed" -> when (co) {
            "success" -> "Completado con éxito"
            "failure" -> "Falló"
            "cancelled" -> "Cancelado"
            "skipped" -> "Omitido"
            "timed_out" -> "Tiempo agotado"
            else -> co
        }
        "in_progress" -> "En progreso"
        else -> "En cola"
    }

    /** % de pasos completados entre todos los jobs; -1 si aún no hay pasos. */
    fun progress(j: JSONObject): Int {
        val a = j.getJSONArray("jobs")
        var t = 0
        var d = 0
        for (i in 0 until a.length()) {
            val s = a.getJSONObject(i).optJSONArray("steps") ?: continue
            for (k in 0 until s.length()) {
                t++
                if (s.getJSONObject(k).str("status") == "completed") d++
            }
        }
        return if (t == 0) -1 else d * 100 / t
    }

    fun time(s: String?): Long = try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(s!!)!!.time
    } catch (e: Exception) { 0L }

    fun ago(s: String): String {
        val t = (System.currentTimeMillis() - time(s)) / 1000
        return when {
            t < 60 -> "hace ${maxOf(t, 0)}s"
            t < 3600 -> "hace ${t / 60} min"
            t < 86400 -> "hace ${t / 3600} h"
            else -> "hace ${t / 86400} d"
        }
    }

    fun dur(a: String, b: String): String {
        if (a.isEmpty()) return ""
        val end = if (b.isEmpty()) System.currentTimeMillis() else time(b)
        val s = maxOf((end - time(a)) / 1000, 0)
        return if (s < 60) "${s}s" else "${s / 60}m ${s % 60}s"
    }
}
