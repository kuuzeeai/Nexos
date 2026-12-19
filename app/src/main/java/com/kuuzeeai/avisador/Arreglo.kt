package com.kuuzeeai.avisador

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** «Arreglar con IA»: manda el error y los archivos señalados al modelo elegido y sube su cambio en un solo commit. */
object Arreglo {
    class Cambio(val ruta: String, val buscar: String, val reemplazo: String)
    class Propuesta(val resumen: String, val cambios: List<Cambio>, val nuevos: Map<String, String>, val rama: String, val sha: String)

    private val RES = Regex("""/?(drawable|mipmap|layout|menu|anim|color|xml|values)[A-Za-z0-9-]*/[A-Za-z0-9_.-]+\.xml""")
    private val RUTA = Regex("""([A-Za-z0-9_./-]+\.(?:kt|kts|rs|java|xml|yml|yaml|toml|gradle|json|py|js|ts)):(\d+)""")

    private const val SISTEMA = "Eres un ingeniero que arregla errores de compilación. Responde SOLO con un objeto JSON, sin texto extra ni bloques de código: " +
        "{\"resumen\":\"qué arreglas, en español, una o dos frases\",\"cambios\":[{\"ruta\":\"ruta exacta del archivo\",\"buscar\":\"texto EXACTO que existe una sola vez en el archivo\",\"reemplazo\":\"texto nuevo\"}]}. " +
        "De los archivos grandes solo ves un extracto alrededor del error. Si necesitas ver otro archivo o el archivo completo, responde {\"pedir\":[\"ruta\"]} (máximo 2 rutas) en vez de cambios. "+
        "Haz el cambio mínimo y no toques nada más. Si no puedes arreglarlo con seguridad, devuelve cambios vacío y explica por qué en resumen."

    // Hilo por repo: lo ya aplicado por la IA mientras la compilación siga fallando. Se cierra cuando compila bien.
    private fun sp(c: Context) = c.getSharedPreferences("ia_hilo", Context.MODE_PRIVATE)
    private fun hilo(c: Context, repo: String): JSONArray = runCatching { JSONArray(sp(c).getString(repo, "[]")) }.getOrDefault(JSONArray())
    fun numero(c: Context, repo: String): Int = hilo(c, repo).length() + 1
    fun cerrar(c: Context, repo: String) { if (sp(c).contains(repo)) sp(c).edit().remove(repo).apply() }
    /** Guarda lo que se acaba de subir para que el siguiente intento sepa qué se probó. */
    fun registrar(c: Context, repo: String, p: Propuesta) {
        val h = hilo(c, repo)
        val cs = JSONArray()
        for (x in p.cambios) cs.put(JSONObject().put("ruta", x.ruta).put("buscar", x.buscar.take(600)).put("reemplazo", x.reemplazo.take(600)))
        h.put(JSONObject().put("resumen", p.resumen).put("cambios", cs))
        val l = JSONArray(); for (i in maxOf(0, h.length() - 4) until h.length()) l.put(h.get(i))
        sp(c).edit().putString(repo, l.toString()).apply()
    }
    private fun previos(c: Context, repo: String): String {
        val h = hilo(c, repo)
        if (h.length() == 0) return ""
        return buildString {
            append("\n\nIntentos anteriores en este repo (YA están aplicados en los archivos de arriba y la compilación sigue fallando o falla distinto; no los repitas, mira si el error nuevo es consecuencia de ellos o prueba otra cosa):\n")
            for (i in 0 until h.length()) {
                val o = h.getJSONObject(i)
                append(i + 1).append(". ").append(o.optString("resumen")).append("\n")
                val cs = o.optJSONArray("cambios") ?: continue
                for (j in 0 until cs.length()) { val x = cs.getJSONObject(j); append("   ").append(x.optString("ruta")).append(": - ").append(x.optString("buscar")).append("  + ").append(x.optString("reemplazo")).append("\n") }
            }
        }
    }

    /** Bloqueante: llamar fuera del hilo principal. Lanza Exception con el motivo en español. */
    private fun analizar(txt: String): JSONObject {
        val a = txt.indexOf('{'); val b = txt.lastIndexOf('}')
        if (a < 0 || b <= a) throw Exception("La IA no devolvió un cambio válido")
        return try { JSONObject(txt.substring(a, b + 1)) } catch (e: Exception) { throw Exception("La IA no devolvió un cambio válido") }
    }

    private fun leer(ctx: Context, repo: String, p: String, sha: String): String? = try {
        val o = JSONObject(Gh.get(ctx, "/repos/$repo/contents/$p?ref=$sha"))
        if (o.optLong("size") > 80000) null else String(Base64.decode(o.getString("content"), Base64.DEFAULT), Charsets.UTF_8)
    } catch (e: Exception) { null }

    /** Archivos de hasta 120 líneas completos; los grandes, solo ~60 líneas alrededor de cada línea del error. */
    private fun extracto(p: String, c: String, errs: List<Int>): String {
        val ls = c.split("\n")
        if (ls.size <= 120 || errs.isEmpty()) return "\n=== $p ===\n$c\n"
        val rangos = ArrayList<IntRange>()
        for (n in errs.distinct().sorted().take(8)) {
            val a = maxOf(1, n - 30); val b = minOf(ls.size, n + 30)
            val u = rangos.lastOrNull()
            if (u != null && a <= u.last + 1) rangos[rangos.size - 1] = u.first..maxOf(u.last, b) else rangos.add(a..b)
        }
        val sb = StringBuilder("\n=== $p (extracto; el archivo tiene ${ls.size} líneas) ===\n")
        for (r in rangos) sb.append("[líneas ${r.first}-${r.last}]\n").append(ls.subList(r.first - 1, r.last).joinToString("\n")).append("\n")
        return sb.toString()
    }

    fun proponer(ctx: Context, repo: String, run: Long, f: Fallo, falloPrevio: String = ""): Propuesta {
        val ref = Ia.activo(ctx)
        if (ref.isBlank()) throw ErrorIa("Primero conecta una IA", true)
        val r = JSONObject(Gh.get(ctx, "/repos/$repo/actions/runs/$run"))
        val sha = r.str("head_sha")
        val rama = r.str("head_branch")
        val rutas = RUTA.findAll(f.completo).map { it.groupValues[1] }
            .map { if (RES.matches(it)) "app/src/main/res/" + it.trimStart('/') else it }
            .filter { !it.startsWith("/") && !it.startsWith("..") }.distinct().take(3).toList()
        val archivos = LinkedHashMap<String, String>()
        val lineas = HashMap<String, MutableList<Int>>()
        for (m in RUTA.findAll(f.completo)) {
            var p = m.groupValues[1]; if (RES.matches(p)) p = "app/src/main/res/" + p.trimStart('/')
            val n = m.groupValues[2].toIntOrNull() ?: continue
            lineas.getOrPut(p) { ArrayList() }.add(n)
        }
        for (p in rutas) leer(ctx, repo, p, sha)?.let { archivos[p] = it }
        if (archivos.isEmpty()) throw Exception("No pude ubicar los archivos del error; este no se arregla solo")
        val usuario = buildString {
            append("Error de compilación del repo $repo:\n").append(f.completo.take(6000)).append("\n\nArchivos:\n")
            for ((p, c) in archivos) append(extracto(p, c, lineas[p].orEmpty()))
        }.let { it + previos(ctx, repo) }
        var aviso = if (falloPrevio.isBlank()) "" else "\n\nTu respuesta anterior falló: $falloPrevio. Responde de nuevo SOLO con el JSON válido; en \"buscar\" copia el texto EXACTO del archivo y que aparezca una sola vez."
        var ultimo: Exception? = null
        repeat(1) {  // sin reintentos automáticos: el usuario reintenta o cambia de modelo
            try {
            var j = analizar(Ia.chat(ctx, ref, SISTEMA, usuario + aviso))
            val pid = j.optJSONArray("pedir")
            if (pid != null && pid.length() > 0 && (j.optJSONArray("cambios")?.length() ?: 0) == 0) {
                val extra = StringBuilder()
                for (k in 0 until minOf(pid.length(), 2)) {
                    val p = pid.optString(k)
                    if (p.isBlank() || p.startsWith("/") || p.startsWith("..")) continue
                    val c = archivos[p] ?: leer(ctx, repo, p, sha) ?: continue
                    archivos[p] = c
                    extra.append("\n=== ").append(p).append(" (completo) ===\n").append(c).append("\n")
                }
                j = analizar(Ia.chat(ctx, ref, SISTEMA, usuario + extra + aviso + "\n\nYa tienes lo que pediste; responde con los cambios."))
            }
            val arr = j.optJSONArray("cambios") ?: JSONArray()
            val cambios = ArrayList<Cambio>()
            val nuevos = LinkedHashMap(archivos)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ruta = o.str("ruta"); val buscar = o.str("buscar"); val nuevo = o.str("reemplazo")
                val base = nuevos[ruta] ?: throw Exception("La IA tocó un archivo que no le mostré ($ruta)")
                if (buscar.isEmpty() || base.split(buscar).size != 2) throw Exception("Un cambio propuesto no coincide con el archivo; intenta de nuevo")
                nuevos[ruta] = base.replace(buscar, nuevo)
                cambios.add(Cambio(ruta, buscar, nuevo))
            }
            return Propuesta(j.str("resumen"), cambios, nuevos, rama, sha)
            } catch (e: Exception) {
                // Solo se reintentan respuestas mal formadas; los errores de red, clave o saldo salen directo.
                val m = e.message.orEmpty()
                if (!m.startsWith("La IA") && !m.startsWith("Un cambio")) throw e
                ultimo = e
                aviso = "\n\nTu respuesta anterior falló: $m. Responde de nuevo SOLO con el JSON válido; en \"buscar\" copia el texto EXACTO del archivo y que aparezca una sola vez."
            }
        }
        throw ErrorIa(ultimo?.message ?: "La IA no devolvió un cambio válido", true)
    }

    /** Sube los cambios como un solo commit en la misma rama (lanza la compilación). Devuelve null si salió bien o el error. */
    fun subir(ctx: Context, repo: String, p: Propuesta): String? = try {
        val rutas = p.cambios.map { it.ruta }.toSet()
        val adds = JSONArray()
        for ((k, v) in p.nuevos) if (k in rutas) adds.put(JSONObject().put("path", k).put("contents", Base64.encodeToString(v.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)))
        val input = JSONObject()
            .put("branch", JSONObject().put("repositoryNameWithOwner", repo).put("branchName", p.rama))
            .put("message", JSONObject().put("headline", "Arregla error de compilación (IA)").put("body", p.resumen))
            .put("fileChanges", JSONObject().put("additions", adds))
            .put("expectedHeadOid", p.sha)
        val q = JSONObject()
            .put("query", "mutation(\$input: CreateCommitOnBranchInput!){createCommitOnBranch(input:\$input){commit{oid}}}")
            .put("variables", JSONObject().put("input", input))
        val r = JSONObject(Acc.enviar(ctx, "/graphql", q.toString()))
        val e = r.optJSONArray("errors")
        if (e != null && e.length() > 0) e.getJSONObject(0).optString("message", "Error al subir") else null
    } catch (e: Exception) { e.message ?: "Error" }
}
