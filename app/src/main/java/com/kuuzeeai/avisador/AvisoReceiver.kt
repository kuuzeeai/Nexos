package com.kuuzeeai.avisador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** adb shell am broadcast -n com.kuuzeeai.avisador/.AvisoReceiver --es title T --es msg M */
class AvisoReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("avisos", "Avisos", NotificationManager.IMPORTANCE_HIGH))
        val n = Notification.Builder(c, "avisos")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(i.getStringExtra("title") ?: "Aviso")
            .setContentText(i.getStringExtra("msg") ?: return)
            .setAutoCancel(true).build()
        m.notify((System.currentTimeMillis() % 100000).toInt(), n)
    }
}
