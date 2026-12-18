package com.kuuzeeai.avisador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * adb shell am broadcast -n com.kuuzeeai.avisador/.AvisoReceiver --es title T --es msg M [--ei nid N] [--ei progress P]
 * - nid: misma id = reemplaza el aviso anterior (para ir actualizando)
 * - progress: 0-100 con barra; -1 = barra sin porcentaje. Sin progress es un aviso normal y final.
 */
class AvisoReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("avisos", "Avisos", NotificationManager.IMPORTANCE_HIGH))
        val b = Notification.Builder(c, "avisos")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(i.getStringExtra("title") ?: "Aviso")
            .setContentText(i.getStringExtra("msg") ?: return)
            .setAutoCancel(true)
            .addExtras(android.os.Bundle().apply {
                putParcelable("miui.appIcon", android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_icono_github))
            })
        if (i.hasExtra("progress")) {
            val p = i.getIntExtra("progress", -1)
            b.setProgress(100, p.coerceIn(0, 100), p < 0).setOngoing(true).setOnlyAlertOnce(true)
        }
        m.notify(i.getIntExtra("nid", (System.currentTimeMillis() % 100000).toInt()), b.build())
    }
}
