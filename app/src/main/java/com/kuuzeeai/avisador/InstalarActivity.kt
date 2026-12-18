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
            var err: String? = "No hay archivo para instalar"
            try {
                val a = JSONObject(Gh.get(this, "/repos/$repo/actions/runs/$run/artifacts")).getJSONArray("artifacts")
                for (k in 0 until a.length()) {
                    val o = a.getJSONObject(k)
                    if (!o.optBoolean("expired")) { err = Instalar.bajar(this, repo, o.getLong("id"), o.optString("name", "app"), run); break }
                }
            } catch (e: Exception) { err = e.message ?: "Error" }
            runOnUiThread {
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                finish()
            }
        }.start()
    }
}
