package com.kuuzeeai.avisador.nexos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/** Servicio en primer plano: evita que Android congele la conexión al salir de la app. */
class KeepAlive : Service() {
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("conexion", "Conexión", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, com.kuuzeeai.avisador.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "conexion")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Nexos conectado")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(2, note)
        if (lock == null) {
            lock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nexos:conexion").apply { acquire(6 * 60 * 60 * 1000L) }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) { com.kuuzeeai.avisador.apagarTodo(this) }

    override fun onDestroy() {
        lock?.let { if (it.isHeld) it.release() }
        lock = null
    }

    companion object {
        fun start(c: Context) {
            runCatching { c.startForegroundService(Intent(c, KeepAlive::class.java)) }
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, KeepAlive::class.java))
        }
    }
}

/** Vuelve a conectar con el equipo guardado. Devuelve false si no hay contraseña guardada. */
fun hasSaved(c: Context): Boolean = Vault.open(c.getSharedPreferences("nexos", Context.MODE_PRIVATE).getString("pass", "") ?: "").isNotEmpty()

fun reconnect(c: Context, cols: Int, rows: Int): Result<String> {
    val prefs = c.getSharedPreferences("nexos", Context.MODE_PRIVATE)
    val host = prefs.getString("host", "") ?: ""
    val port = prefs.getString("port", "8022") ?: "8022"
    return runCatching {
        Native.connect(
            host, port.toIntOrNull() ?: 8022, prefs.getString("user", "") ?: "",
            Vault.open(prefs.getString("pass", "") ?: ""), prefs.getString("fp:$host:$port", "") ?: "", cols, rows,
        )
    }
}

/** Último tamaño de la terminal, para reconectar igual. */
object Tamano {
    @Volatile var cols = 50
    @Volatile var rows = 30
}
