package com.kuuzeeai.avisador

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Recibe los push del workflow (inicio, progreso y final) y los muestra al instante, sin vigilante. */
class Fcm : FirebaseMessagingService() {
    override fun onMessageReceived(m: RemoteMessage) {
        val d = m.data
        val repo = d["repo"] ?: return
        val run = d["run"]?.toLongOrNull() ?: return
        val corto = repo.substringAfter('/')
        val titulo = d["titulo"] ?: ""
        val id = 1000 + (run % 100000).toInt()
        when (val t = d["tipo"]) {
            "inicio", "progreso" -> {
                val p = d["pct"]?.toIntOrNull() ?: -1
                Notif.post(this, id, corto, "Compilando: ${if (p > 0) "$p%" else "…"} · $titulo", if (p > 0) p else -1, repo, run)
            }
            else -> {
                val txt = when (t) {
                    "success" -> "Compilación exitosa ✓ "
                    "cancelled" -> "Compilación cancelada ⊘ "
                    else -> "Falló la compilación ✕ "
                }
                Notif.post(this, id, corto, txt + titulo, null, repo, run, t == "success", t)
            }
        }
    }
}
