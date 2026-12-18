package com.kuuzeeai.avisador

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Solo pide el permiso de notificaciones; el trabajo lo hace AvisoReceiver. */
class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContentView(TextView(this).apply { text = "Avisador listo.\nMuestra los avisos de compilación enviados por adb."; textSize = 18f; setPadding(48, 160, 48, 48) })
    }
}
