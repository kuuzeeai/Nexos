package com.kuuzeeai.avisador

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import org.json.JSONObject

/** Sin pantalla: baja el APK de la ejecución y abre el instalador. La usa el botón Instalar del aviso. */
class InstalarActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val repo = intent.getStringExtra("repo")
        val run = intent.getLongExtra("run", 0L)
        if (repo == null || run == 0L) { finish(); return }
        Toast.makeText(this, "Descargando…", Toast.LENGTH_SHORT).show()
        Thread {
            val err: String? = try { Instalar.ultima(this, repo, run) } catch (e: Exception) { e.message ?: "Error" }
            runOnUiThread {
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                finish()
            }
        }.start()
    }
}
