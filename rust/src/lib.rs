mod nexos;
use jni::{objects::{JClass, JString}, sys::jstring, JNIEnv};
use serde_json::{json, Value};
use std::time::Duration;

fn fetch(token: &str, path: &str) -> Result<String, String> {
    let r = ureq::get(&format!("https://api.github.com{}", path))
        .set("Authorization", &format!("Bearer {}", token))
        .set("Accept", "application/vnd.github+json")
        .set("X-GitHub-Api-Version", "2022-11-28")
        .set("User-Agent", "avisador")
        .timeout(Duration::from_secs(20))
        .call();
    match r {
        Ok(x) => x.into_string().map_err(|e| e.to_string()),
        Err(ureq::Error::Status(401, _)) => Err("Token inválido o vencido (401)".into()),
        Err(ureq::Error::Status(c, _)) => Err(format!("GitHub respondió {}", c)),
        Err(e) => Err(format!("Sin conexión ({})", e)),
    }
}

fn fetch_json(token: &str, path: &str) -> Result<Value, String> {
    serde_json::from_str(&fetch(token, path)?).map_err(|e| e.to_string())
}

/// Repos recientes + última ejecución de Actions de cada uno (en paralelo).
fn repos(token: &str) -> Result<String, String> {
    let lista = fetch_json(token, "/user/repos?per_page=100&sort=pushed&affiliation=owner,collaborator,organization_member")?;
    let arr = lista.as_array().ok_or("Respuesta inesperada de GitHub")?;
    let hilos: Vec<_> = arr.iter().take(40).map(|r| {
        let t = token.to_string();
        let r = r.clone();
        std::thread::spawn(move || {
            let n = r["full_name"].as_str().unwrap_or("").to_string();
            let run = fetch_json(&t, &format!("/repos/{}/actions/runs?per_page=1", n))
                .ok()
                .and_then(|v| v["workflow_runs"].get(0).cloned());
            let g = |k: &str| run.as_ref().map(|x| x[k].clone()).unwrap_or(Value::Null);
            json!({
                "n": n, "p": r["private"], "d": r["description"], "l": r["language"], "t": r["pushed_at"],
                "s": g("status"), "c": g("conclusion"), "b": g("head_branch"),
                "h": g("display_title"), "i": g("id"), "u": g("created_at"),
                "a": g("run_started_at"), "e": g("updated_at")
            })
        })
    }).collect();
    let out: Vec<Value> = hilos.into_iter().filter_map(|h| h.join().ok()).collect();
    Ok(Value::Array(out).to_string())
}

/// Baja un artefacto (zip) a `dest`. La redirección se sigue sin el token.
fn descargar(token: &str, repo: &str, id: &str, dest: &str) -> Result<String, String> {
    bajar_ruta(token, &format!("/repos/{}/actions/artifacts/{}/zip", repo, id), dest)
}

/// Baja el código (zip) de un commit a `dest`.
fn codigo(token: &str, repo: &str, sha: &str, dest: &str) -> Result<String, String> {
    bajar_ruta(token, &format!("/repos/{}/zipball/{}", repo, sha), dest)
}

/// Elimina una ejecución de Actions.
fn borrar(token: &str, repo: &str, run: &str) -> Result<String, String> {
    let r = ureq::delete(&format!("https://api.github.com/repos/{}/actions/runs/{}", repo, run))
        .set("Authorization", &format!("Bearer {}", token))
        .set("Accept", "application/vnd.github+json")
        .set("X-GitHub-Api-Version", "2022-11-28")
        .set("User-Agent", "avisador")
        .timeout(Duration::from_secs(20))
        .call();
    match r {
        Ok(_) => Ok("OK".into()),
        Err(ureq::Error::Status(403, _)) => Err("Sin permiso: el token necesita Actions en escritura".into()),
        Err(ureq::Error::Status(409, _)) => Err("La ejecución sigue en curso".into()),
        Err(ureq::Error::Status(404, _)) => Err("La ejecución ya no existe".into()),
        Err(ureq::Error::Status(c, _)) => Err(format!("GitHub respondió {}", c)),
        Err(_) => Err("Sin conexión".into()),
    }
}

fn bajar_ruta(token: &str, ruta: &str, dest: &str) -> Result<String, String> {
    let agente = ureq::AgentBuilder::new().redirects(0).build();
    let r = agente.get(&format!("https://api.github.com{}", ruta))
        .set("Authorization", &format!("Bearer {}", token))
        .set("Accept", "application/vnd.github+json")
        .set("X-GitHub-Api-Version", "2022-11-28")
        .set("User-Agent", "avisador")
        .timeout(Duration::from_secs(30))
        .call();
    let resp = match r {
        Ok(x) => x,
        Err(ureq::Error::Status(c, x)) if (300..400).contains(&c) => x,
        Err(ureq::Error::Status(404, _)) => return Err("Archivo no encontrado o vencido".into()),
        Err(ureq::Error::Status(c, _)) => return Err(format!("GitHub respondió {}", c)),
        Err(_) => return Err("Sin conexión".into()),
    };
    let url = resp.header("location").ok_or("Sin enlace de descarga")?.to_string();
    let r2 = ureq::get(&url).timeout(Duration::from_secs(300)).call().map_err(|_| "La descarga falló".to_string())?;
    let mut f = std::fs::File::create(dest).map_err(|e| e.to_string())?;
    std::io::copy(&mut r2.into_reader(), &mut f).map_err(|e| e.to_string())?;
    Ok("OK".into())
}

/// Texto del registro de un trabajo. La redirección se sigue sin el token.
fn log_trabajo(token: &str, repo: &str, job: &str) -> Result<String, String> {
    let agente = ureq::AgentBuilder::new().redirects(0).build();
    let r = agente.get(&format!("https://api.github.com/repos/{}/actions/jobs/{}/logs", repo, job))
        .set("Authorization", &format!("Bearer {}", token))
        .set("Accept", "application/vnd.github+json")
        .set("X-GitHub-Api-Version", "2022-11-28")
        .set("User-Agent", "avisador")
        .timeout(Duration::from_secs(30))
        .call();
    let resp = match r {
        Ok(x) => x,
        Err(ureq::Error::Status(c, x)) if (300..400).contains(&c) => x,
        Err(ureq::Error::Status(404, _)) => return Err("Registro no disponible".into()),
        Err(ureq::Error::Status(c, _)) => return Err(format!("GitHub respondió {}", c)),
        Err(_) => return Err("Sin conexión".into()),
    };
    let url = resp.header("location").ok_or("Sin enlace del registro")?.to_string();
    let r2 = ureq::get(&url).timeout(Duration::from_secs(60)).call().map_err(|_| "No se pudo bajar el registro".to_string())?;
    r2.into_string().map_err(|e| e.to_string())
}

fn salida(env: &mut JNIEnv, r: Result<String, String>) -> jstring {
    let s = match r { Ok(s) => s, Err(e) => format!("ERR:{}", e) };
    env.new_string(s).unwrap().into_raw()
}

fn texto(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(|x| x.into()).unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_get(mut env: JNIEnv, _c: JClass, token: JString, path: JString) -> jstring {
    let t = texto(&mut env, &token);
    let p = texto(&mut env, &path);
    let r = fetch(&t, &p);
    salida(&mut env, r)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_repos(mut env: JNIEnv, _c: JClass, token: JString) -> jstring {
    let t = texto(&mut env, &token);
    let r = repos(&t);
    salida(&mut env, r)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_descargar(mut env: JNIEnv, _c: JClass, token: JString, repo: JString, id: JString, dest: JString) -> jstring {
    let t = texto(&mut env, &token);
    let r = texto(&mut env, &repo);
    let i = texto(&mut env, &id);
    let d = texto(&mut env, &dest);
    let res = descargar(&t, &r, &i, &d);
    salida(&mut env, res)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_codigo(mut env: JNIEnv, _c: JClass, token: JString, repo: JString, sha: JString, dest: JString) -> jstring {
    let t = texto(&mut env, &token);
    let r = texto(&mut env, &repo);
    let i = texto(&mut env, &sha);
    let d = texto(&mut env, &dest);
    let res = codigo(&t, &r, &i, &d);
    salida(&mut env, res)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_borrar(mut env: JNIEnv, _c: JClass, token: JString, repo: JString, run: JString) -> jstring {
    let t = texto(&mut env, &token);
    let r = texto(&mut env, &repo);
    let i = texto(&mut env, &run);
    let res = borrar(&t, &r, &i);
    salida(&mut env, res)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_Core_log(mut env: JNIEnv, _c: JClass, token: JString, repo: JString, job: JString) -> jstring {
    let t = texto(&mut env, &token);
    let r = texto(&mut env, &repo);
    let j = texto(&mut env, &job);
    let res = log_trabajo(&t, &r, &j);
    salida(&mut env, res)
}
