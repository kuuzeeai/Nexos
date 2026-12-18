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
                "h": g("display_title"), "i": g("id"), "u": g("created_at")
            })
        })
    }).collect();
    let out: Vec<Value> = hilos.into_iter().filter_map(|h| h.join().ok()).collect();
    Ok(Value::Array(out).to_string())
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
