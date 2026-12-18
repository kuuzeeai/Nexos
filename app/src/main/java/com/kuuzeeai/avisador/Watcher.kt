package com.kuuzeeai.avisador

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/**
 * Servicio en segundo plano: vigila los repos más recientes y avisa el progreso y el final de cada compilación.
 * Con la pantalla apagada Thread.sleep no avanza (no cuenta el tiempo dormido), así que entre consulta y consulta
 * lo despierta una alarma; mientras hay una compilación en curso mantiene el procesador despierto.
 */
class Watcher : Service() {
    @Volatile private var activo = false
    private val visto = HashMap<Long, String>()
    private var iniciado = false
    private var repos = listOf<String>()
    private var tRepos = 0L
    private val corriendo = AtomicBoolean(false)

    private val tic = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { ciclo() }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("vigilar", "Vigilando compilaciones", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "vigilar")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Actions")
            .setContentText("Vigilando tus compilaciones")
            .setOngoing(true).build()
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (!activo) {
            activo = true
            ContextCompat.registerReceiver(this, tic, IntentFilter(ACCION), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        ciclo()
        return START_STICKY
    }

    override fun onDestroy() {
        activo = false
        try { unregisterReceiver(tic) } catch (e: Exception) {}
        getSystemService(AlarmManager::class.java).cancel(pendiente())
    }

    private fun pendiente(): PendingIntent = PendingIntent.getBroadcast(
        this, 0, Intent(ACCION).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun programar(ms: Long) {
        getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, pendiente())
    }

    /** Una vuelta de vigilancia: con el procesador despierto; si hay compilación sigue cada 8 s y si no, deja una alarma. */
    private fun ciclo() {
        if (!corriendo.compareAndSet(false, true)) return
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "actions:vigilar")
        lock.setReferenceCounted(false)
        lock.acquire(60000L)
        Thread {
            try {
                while (activo) {
                    val enCurso = sondear()
                    if (!enCurso) break
                    lock.acquire(60000L)
                    try { Thread.sleep(8000) } catch (e: InterruptedException) { break }
                }
            } finally {
                if (lock.isHeld) lock.release()
                corriendo.set(false)
                if (activo) programar(20000)
            }
        }.start()
    }

    private fun nid(id: Long) = 1000 + (id % 100000).toInt()

    /** Consulta GitHub y avisa lo que cambió. Devuelve true si hay alguna compilación en curso. */
    private fun sondear(): Boolean {
        var enCurso = false
        try {
            if (Gh.token(this).isEmpty()) return false
            val ahora = System.currentTimeMillis()
            if (repos.isEmpty() || ahora - tRepos > 120000) {
                val a = JSONArray(Gh.get(this, "/user/repos?sort=pushed&per_page=6&affiliation=owner,collaborator,organization_member"))
                repos = (0 until a.length()).map { a.getJSONObject(it).getString("full_name") }
                tRepos = ahora
            }
            for (r in repos) {
                val rs = JSONObject(Gh.get(this, "/repos/$r/actions/runs?per_page=3")).getJSONArray("workflow_runs")
                for (k in 0 until rs.length()) {
                    val o = rs.getJSONObject(k)
                    val id = o.getLong("id")
                    val st = o.str("status")
                    val prev = visto[id]
                    val titulo = o.str("display_title")
                    val repoCorto = r.substringAfter('/')
                    if (st != "completed") {
                        enCurso = true
                        var p = -1
                        try { p = Gh.progress(JSONObject(Gh.get(this, "/repos/$r/actions/runs/$id/jobs"))) } catch (e: Exception) {}
                        Notif.post(this, nid(id), repoCorto, "Compilando: ${if (p >= 0) "$p%" else "…"} · $titulo", p, r, id)
                    } else if (prev != "completed" && (prev != null || ahora - Gh.time(o.str("created_at")) < 300000)) {
                        val t = when (o.str("conclusion")) {
                            "success" -> "Compilación exitosa ✓ "
                            "cancelled" -> "Compilación cancelada ⊘ "
                            else -> "Falló la compilación ✕ "
                        }
                        Notif.post(this, nid(id), repoCorto, t + titulo, null, r, id, o.str("conclusion") == "success", o.str("conclusion"))
                    }
                    visto[id] = st
                }
            }
            iniciado = true
        } catch (e: Exception) {}
        return enCurso
    }

    companion object { const val ACCION = "com.kuuzeeai.avisador.TIC" }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Gh.token(c).isNotEmpty()) try { c.startForegroundService(Intent(c, Watcher::class.java)) } catch (e: Exception) {}
    }
}
