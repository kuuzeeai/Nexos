package com.kuuzeeai.avisador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject

/** Servicio en segundo plano: vigila los repos más recientes y avisa el progreso y el final de cada compilación. */
class Watcher : Service() {
    @Volatile private var activo = false
    private val visto = HashMap<Long, String>()
    private var iniciado = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("vigilar", "Vigilando compilaciones", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "vigilar")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Avisador")
            .setContentText("Vigilando tus compilaciones")
            .setOngoing(true).build()
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (!activo) {
            activo = true
            Thread { bucle() }.start()
        }
        return START_STICKY
    }

    override fun onDestroy() { activo = false }

    private fun nid(id: Long) = 1000 + (id % 100000).toInt()

    private fun bucle() {
        var repos = listOf<String>()
        var tRepos = 0L
        while (activo) {
            var enCurso = false
            try {
                if (Gh.token(this).isEmpty()) { Thread.sleep(30000); continue }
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
                        } else if (prev != "completed" && (prev != null || (iniciado && ahora - Gh.time(o.str("created_at")) < 300000))) {
                            val t = when (o.str("conclusion")) {
                                "success" -> "Terminó ✓ "
                                "cancelled" -> "Cancelado ⊘ "
                                else -> "Falló ✕ "
                            }
                            Notif.post(this, nid(id), repoCorto, t + titulo, null, r, id)
                        }
                        visto[id] = st
                    }
                }
                iniciado = true
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {}
            try { Thread.sleep(if (enCurso) 8000 else 20000) } catch (e: InterruptedException) { return }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Gh.token(c).isNotEmpty()) try { c.startForegroundService(Intent(c, Watcher::class.java)) } catch (e: Exception) {}
    }
}
