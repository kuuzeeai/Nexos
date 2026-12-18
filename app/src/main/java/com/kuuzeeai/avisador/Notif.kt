package com.kuuzeeai.avisador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

object Notif {
    /** progress: 0-100 / -1 sin porcentaje = aviso en curso con barra; null = aviso final. Al tocarlo abre la ejecución en la app. */
    fun post(c: Context, id: Int, title: String, text: String, progress: Int?, repo: String, run: Long, instalar: Boolean = false, fin: String? = null) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("avisos", "Avisos", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(
            c, id,
            Intent(c, MainActivity::class.java).putExtra("repo", repo).putExtra("run", run)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(c, "avisos")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setColor(when (fin) { null -> 0xFF1E88E5.toInt(); "success" -> 0xFF2E7D32.toInt(); "cancelled" -> 0xFF757575.toInt(); else -> 0xFFC62828.toInt() })
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(if (progress != null) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_STATUS)
            .addExtras(android.os.Bundle().apply {
                putParcelable("miui.appIcon", Icon.createWithResource(c, R.drawable.ic_icono_github))
            })
        if (instalar) {
            val ai = PendingIntent.getActivity(
                c, id + 500000,
                Intent(c, MainActivity::class.java).putExtra("repo", repo).putExtra("run", run).putExtra("instalar", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            b.addAction(Notification.Action.Builder(null, "Instalar", ai).build())
        }
        if (progress != null) b.setProgress(100, progress.coerceIn(0, 100), progress < 0).setOngoing(true).setOnlyAlertOnce(true)
        m.notify(id, b.build())
    }
}
