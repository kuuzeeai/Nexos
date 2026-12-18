package com.kuuzeeai.avisador

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** Mini GitHub Actions: repos -> ejecuciones -> pasos en vivo. El aviso en segundo plano lo hace Watcher. */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private val BG = 0xFF0D1117.toInt()
    private val CARD = 0xFF161B22.toInt()
    private val FG = 0xFFE6EDF3.toInt()
    private val DIM = Gh.DIM
    private val LINE = 0xFF30363D.toInt()
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT

    private lateinit var title: TextView
    private lateinit var back: TextView
    private lateinit var sv: ScrollView
    private var body: LinearLayout? = null
    private var onBack: (() -> Unit)? = null
    private var tick: Runnable? = null
    private var gen = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG) }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, i ->
                val s = i.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(s.left, s.top, s.right, s.bottom)
                WindowInsets.CONSUMED
            }
        } else root.fitsSystemWindows = true
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(CARD); setPadding(dp(4), dp(10), dp(16), dp(10))
        }
        back = tv("‹", 30f, FG).apply { setPadding(dp(14), 0, dp(14), 0); setOnClickListener { goBack() } }
        title = tv("Avisador", 18f, FG).apply { typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        bar.addView(back)
        bar.addView(title, LinearLayout.LayoutParams(0, W, 1f))
        sv = ScrollView(this)
        root.addView(bar, LinearLayout.LayoutParams(M, W))
        root.addView(sv, LinearLayout.LayoutParams(M, 0, 1f))
        setContentView(root)
        route(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); route(i) }

    @Deprecated("atrás propio")
    override fun onBackPressed() { goBack() }

    override fun onDestroy() { tick?.let { h.removeCallbacks(it) }; gen++; super.onDestroy() }

    private fun goBack() { val f = onBack; if (f != null) f() else finish() }

    private fun route(i: Intent?) {
        if (Gh.token(this).isEmpty()) return showToken()
        try { startForegroundService(Intent(this, Watcher::class.java)) } catch (e: Exception) {}
        val r = i?.getStringExtra("repo")
        val id = i?.getLongExtra("run", 0L) ?: 0L
        if (r != null && id != 0L) showRun(r, id) else showRepos()
    }

    // ---------- pantallas ----------

    private fun showToken() {
        screen("Conectar con GitHub", null)
        fill { b ->
            b.addView(note("Pega un token de GitHub (Settings → Developer settings → Personal access tokens). Fine-grained: todos los repositorios con permisos de solo lectura en Actions y Metadata. Clásico: scope repo."))
            val e = EditText(this).apply {
                hint = "github_pat_…"; setTextColor(FG); setHintTextColor(DIM); setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            b.addView(e, LinearLayout.LayoutParams(M, W).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
            b.addView(btn("Guardar") { Gh.saveToken(this, e.text.toString()); route(null) })
        }
    }

    private fun showRepos() {
        screen("Repositorios", null)
        val g = gen
        fill { it.addView(note("Cargando…")) }
        load(g, { JSONArray(Gh.get(this, "/user/repos?per_page=100&sort=pushed&affiliation=owner,collaborator,organization_member")) },
            { a ->
                fill { b ->
                    for (i in 0 until a.length()) {
                        val o = a.getJSONObject(i)
                        val n = o.getString("full_name")
                        b.addView(row("▸", DIM, n, (if (o.optBoolean("private")) "Privado" else "Público") + " · " + Gh.ago(o.str("pushed_at"))) { showRuns(n) })
                    }
                    b.addView(btn("Cambiar token") { showToken() })
                }
            }, { showRepos() })
    }

    private fun showRuns(repo: String) {
        screen(repo.substringAfter('/'), { showRepos() })
        fill { it.addView(note("Cargando…")) }
        var primera = true
        fun poll() {
            val g = gen
            load(g, { JSONObject(Gh.get(this, "/repos/$repo/actions/runs?per_page=30")).getJSONArray("workflow_runs") },
                { a ->
                    primera = false
                    fill { b ->
                        if (a.length() == 0) b.addView(note("Este repositorio no tiene ejecuciones de Actions."))
                        for (i in 0 until a.length()) {
                            val o = a.getJSONObject(i)
                            val (s, c) = Gh.state(o.str("status"), o.str("conclusion"))
                            b.addView(row(s, c, o.str("display_title"),
                                "${o.str("name")} #${o.optInt("run_number")} · ${o.str("head_branch")} · ${Gh.ago(o.str("created_at"))}") { showRun(repo, o.getLong("id")) })
                        }
                    }
                    agendar(10000) { poll() }
                },
                { if (primera) showRuns(repo) else agendar(10000) { poll() } })
        }
        poll()
    }

    private fun showRun(repo: String, id: Long) {
        screen("Ejecución", { showRuns(repo) })
        fill { it.addView(note("Cargando…")) }
        var primera = true
        fun poll() {
            val g = gen
            load(g, { Pair(JSONObject(Gh.get(this, "/repos/$repo/actions/runs/$id")), JSONObject(Gh.get(this, "/repos/$repo/actions/runs/$id/jobs"))) },
                { (run, jobs) ->
                    primera = false
                    val st = run.str("status")
                    val co = run.str("conclusion")
                    val (sym, col) = Gh.state(st, co)
                    fill { b ->
                        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(CARD); setPadding(dp(16), dp(14), dp(16), dp(14)) }
                        card.addView(tv(run.str("display_title"), 18f, FG).apply { typeface = Typeface.DEFAULT_BOLD })
                        card.addView(tv("${run.str("name")} #${run.optInt("run_number")} · ${run.str("head_branch")}", 13f, DIM))
                        card.addView(tv("$sym ${Gh.label(st, co)}", 16f, col).apply { setPadding(0, dp(8), 0, 0) })
                        if (st != "completed") {
                            val p = Gh.progress(jobs)
                            card.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                                max = 100; progress = maxOf(p, 0); isIndeterminate = p < 0
                                progressTintList = ColorStateList.valueOf(Gh.YEL); indeterminateTintList = ColorStateList.valueOf(Gh.YEL)
                            }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
                            card.addView(tv(if (p >= 0) "Compilando: $p%" else "Compilando…", 13f, DIM))
                        }
                        b.addView(card, LinearLayout.LayoutParams(M, W))
                        val js = jobs.getJSONArray("jobs")
                        for (i in 0 until js.length()) {
                            val j = js.getJSONObject(i)
                            val (js2, jc) = Gh.state(j.str("status"), j.str("conclusion"))
                            b.addView(row(js2, jc, j.str("name"), Gh.dur(j.str("started_at"), j.str("completed_at")), null))
                            val ss = j.optJSONArray("steps") ?: continue
                            for (k in 0 until ss.length()) {
                                val s = ss.getJSONObject(k)
                                val (ss2, sc) = Gh.state(s.str("status"), s.str("conclusion"))
                                b.addView(row(ss2, sc, s.str("name"), Gh.dur(s.str("started_at"), s.str("completed_at")), null).apply { setPadding(dp(28), 0, 0, 0) })
                            }
                        }
                    }
                    if (st != "completed") agendar(5000) { poll() }
                },
                { if (primera) showRun(repo, id) else agendar(5000) { poll() } })
        }
        poll()
    }

    // ---------- utilidades ----------

    private fun screen(t: String, bk: (() -> Unit)?) {
        gen++
        tick?.let { h.removeCallbacks(it) }; tick = null
        title.text = t; onBack = bk
        back.visibility = if (bk != null) View.VISIBLE else View.GONE
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.removeAllViews(); sv.addView(body)
    }

    /** Rehace el contenido conservando la posición del scroll. */
    private fun fill(build: (LinearLayout) -> Unit) {
        val nb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        build(nb)
        val y = sv.scrollY
        sv.removeAllViews(); sv.addView(nb); body = nb
        sv.post { sv.scrollTo(0, y) }
    }

    private fun agendar(ms: Long, f: () -> Unit) {
        val r = Runnable { f() }
        tick = r
        h.postDelayed(r, ms)
    }

    /** Trabajo de red en hilo aparte; si la pantalla cambió mientras tanto, se descarta. */
    private fun <T> load(g: Int, work: () -> T, done: (T) -> Unit, retry: () -> Unit) {
        Thread {
            try {
                val r = work()
                runOnUiThread { if (g == gen) done(r) }
            } catch (e: Exception) {
                runOnUiThread {
                    if (g == gen) {
                        val tokenMal = (e.message ?: "").contains("401")
                        fill { b ->
                            b.addView(note("Error: ${e.message ?: "sin conexión"}"))
                            b.addView(btn("Reintentar") { retry() })
                            if (tokenMal) b.addView(btn("Cambiar token") { showToken() })
                        }
                    }
                }
            }
        }.start()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun tv(t: String, size: Float, color: Int) = TextView(this).apply { text = t; textSize = size; setTextColor(color) }

    private fun note(t: String) = tv(t, 15f, DIM).apply { setPadding(dp(16), dp(16), dp(16), dp(12)) }

    private fun btn(t: String, f: () -> Unit) = TextView(this).apply {
        text = t; textSize = 16f; setTextColor(FG); gravity = Gravity.CENTER
        setBackgroundColor(0xFF238636.toInt()); setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = LinearLayout.LayoutParams(M, W).apply { setMargins(dp(16), dp(8), dp(16), dp(8)) }
        setOnClickListener { f() }
    }

    private fun row(sym: String, col: Int, t1: String, t2: String, click: (() -> Unit)?): View {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            if (click != null) { isClickable = true; setOnClickListener { click() } }
        }
        r.addView(tv(sym, 20f, col).apply { gravity = Gravity.CENTER; minWidth = dp(32) })
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0) }
        c.addView(tv(t1, 16f, FG))
        if (t2.isNotEmpty()) c.addView(tv(t2, 13f, DIM))
        r.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(r, LinearLayout.LayoutParams(M, W))
            addView(View(context).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(M, 1))
        }
    }
}
