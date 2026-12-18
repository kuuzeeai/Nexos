package com.kuuzeeai.avisador

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Pant
data object PToken : Pant
data object PRepos : Pant
data class PRuns(val repo: String) : Pant
data class PRun(val repo: String, val id: Long) : Pant

private fun prof(p: Pant) = when (p) { PToken -> 0; PRepos -> 1; is PRuns -> 2; is PRun -> 3 }
private fun atras(p: Pant): Pant = when (p) { is PRun -> PRuns(p.repo); is PRuns -> PRepos; else -> PRepos }

class MainActivity : ComponentActivity() {
    private var nav by mutableStateOf<Pant>(PToken)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        route(intent)
        setContent { AvTheme { Raiz(nav) { nav = it } } }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); route(i) }

    private fun route(i: Intent?) {
        if (Gh.token(this).isEmpty()) { nav = PToken; return }
        try { startForegroundService(Intent(this, Watcher::class.java)) } catch (e: Exception) {}
        val r = i?.getStringExtra("repo")
        val id = i?.getLongExtra("run", 0L) ?: 0L
        if (r != null && id != 0L) nav = PRun(r, id) else if (nav is PToken) nav = PRepos
    }
}

@Composable
private fun Raiz(nav: Pant, ir: (Pant) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var repos by remember { mutableStateOf<List<Repo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }

    suspend fun traer() {
        val r = withContext(Dispatchers.IO) { Core.repos(Gh.token(ctx)) }
        if (r.startsWith("ERR:")) error = r.drop(4) else { error = null; repos = parseRepos(r) }
    }
    LaunchedEffect(nav is PRepos) {
        if (nav is PRepos) while (true) { traer(); delay(30000) }
    }
    BackHandler(enabled = nav != PRepos && !(nav == PToken && Gh.token(ctx).isEmpty())) { ir(atras(nav)) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(
            targetState = nav, label = "nav",
            transitionSpec = {
                val ad = prof(targetState) > prof(initialState)
                val sp = spring<androidx.compose.ui.unit.IntOffset>(0.85f, Spring.StiffnessMediumLow)
                (slideInHorizontally(sp) { if (ad) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally(sp) { if (ad) -it / 4 else it / 4 } + fadeOut())
            }
        ) { p ->
            when (p) {
                PToken -> Conectar(
                    alConectar = { t ->
                        Gh.saveToken(ctx, t)
                        try { ctx.startForegroundService(Intent(ctx, Watcher::class.java)) } catch (e: Exception) {}
                        repos = null; error = null
                        ir(PRepos)
                    },
                    alVolver = if (Gh.token(ctx).isNotEmpty()) ({ ir(PRepos) }) else null
                )
                PRepos -> Repos(
                    repos, error, manual,
                    alRefrescar = { scope.launch { manual = true; traer(); manual = false } },
                    alAbrir = { ir(PRuns(it.n)) },
                    alToken = { ir(PToken) }
                )
                is PRuns -> Ejecuciones(p.repo, { ir(PRepos) }) { ir(PRun(p.repo, it)) }
                is PRun -> Ejecucion(p.repo, p.id) { ir(PRuns(p.repo)) }
            }
        }
    }
}
