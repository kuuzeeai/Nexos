//! Núcleo de Nexos: SSH (terminal) y SFTP (archivos) expuestos a Kotlin por JNI.
use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jbyteArray, jint, jstring};
use jni::JNIEnv;
use russh::client::{self, Msg};
use russh::keys::{HashAlg, PublicKeyOrCertificate};
use russh::{ChannelMsg, ChannelWriteHalf, Disconnect};
use russh_sftp::client::SftpSession;
use std::fs::File;
use std::os::fd::FromRawFd;
use std::sync::atomic::{AtomicBool, AtomicU32, AtomicUsize, Ordering};
use std::sync::{Arc, Condvar, Mutex, OnceLock};
use std::time::Duration;
use tokio::io::AsyncWriteExt;
use tokio::runtime::Runtime;

type Res<T> = Result<T, String>;

fn err<E: std::fmt::Display>(e: E) -> String {
    e.to_string()
}

fn rt() -> &'static Runtime {
    static RT: OnceLock<Runtime> = OnceLock::new();
    RT.get_or_init(|| Runtime::new().expect("runtime"))
}

struct Verifier {
    expected: String,
    seen: Arc<Mutex<String>>,
}

impl client::Handler for Verifier {
    type Error = russh::Error;

    async fn check_server_key(&mut self, key: &PublicKeyOrCertificate) -> Result<bool, Self::Error> {
        let PublicKeyOrCertificate::PublicKey { key, .. } = key else {
            return Ok(false);
        };
        let fp = key.fingerprint(HashAlg::Sha256).to_string();
        *self.seen.lock().unwrap() = fp.clone();
        // Primera vez se acepta y se recuerda; después debe coincidir.
        Ok(self.expected.is_empty() || self.expected == fp)
    }
}

/// Bytes sin procesar que llegan del servidor, para el emulador de Termux (Kotlin).
type Raw = Arc<(Mutex<Vec<u8>>, Condvar)>;

static NEXT_ID: AtomicU32 = AtomicU32::new(1);

struct Shell {
    id: u32,
    raw: Raw,
    writer: ChannelWriteHalf<Msg>,
    term: Arc<Mutex<vt100::Parser>>,
    alive: Arc<AtomicBool>,
}

struct Session {
    handle: client::Handle<Verifier>,
    sftp: SftpSession,
    shells: Mutex<Vec<Arc<Shell>>>,
    current: AtomicUsize,
    size: Mutex<(u16, u16)>,
}

impl Session {
    fn shell(&self) -> Res<Arc<Shell>> {
        let shells = self.shells.lock().unwrap();
        shells.get(self.current.load(Ordering::Relaxed)).cloned().ok_or_else(|| "Sin sesión".to_string())
    }
}

static SESSION: Mutex<Option<Arc<Session>>> = Mutex::new(None);

fn session() -> Res<Arc<Session>> {
    SESSION.lock().unwrap().clone().ok_or_else(|| "Sin conexión".to_string())
}

async fn new_shell(handle: &client::Handle<Verifier>, cols: u16, rows: u16) -> Res<Shell> {
    let channel = handle.channel_open_session().await.map_err(err)?;
    channel
        .request_pty(false, "xterm-256color", cols as u32, rows as u32, 0, 0, &[])
        .await
        .map_err(err)?;
    channel.request_shell(false).await.map_err(err)?;
    let (mut reader, writer) = channel.split();

    let term = Arc::new(Mutex::new(vt100::Parser::new(rows, cols, 2000)));
    let alive = Arc::new(AtomicBool::new(true));
    let raw: Raw = Arc::new((Mutex::new(Vec::new()), Condvar::new()));
    let (t, a, r) = (term.clone(), alive.clone(), raw.clone());
    tokio::spawn(async move {
        while let Some(msg) = reader.wait().await {
            match msg {
                ChannelMsg::Data { data } | ChannelMsg::ExtendedData { data, .. } => {
                    t.lock().unwrap().process(&data);
                    r.0.lock().unwrap().extend_from_slice(&data);
                    r.1.notify_all();
                }
                ChannelMsg::Close | ChannelMsg::Eof => break,
                _ => {}
            }
        }
        a.store(false, Ordering::Relaxed);
        r.1.notify_all();
    });
    Ok(Shell { id: NEXT_ID.fetch_add(1, Ordering::Relaxed), raw, writer, term, alive })
}

async fn open(host: String, port: u16, user: String, pass: String, expected: String, cols: u16, rows: u16) -> Res<(Session, String)> {
    let seen = Arc::new(Mutex::new(String::new()));
    let config = client::Config {
        keepalive_interval: Some(Duration::from_secs(20)),
        ..Default::default()
    };
    let verifier = Verifier { expected: expected.clone(), seen: seen.clone() };
    let mut handle = client::connect(Arc::new(config), (host.as_str(), port), verifier)
        .await
        .map_err(|e| {
            let fp = seen.lock().unwrap().clone();
            if !expected.is_empty() && !fp.is_empty() && fp != expected {
                format!("La huella del servidor cambió ({fp}). Conexión bloqueada.")
            } else {
                err(e)
            }
        })?;
    if !handle.authenticate_password(user, pass).await.map_err(err)?.success() {
        return Err("Usuario o contraseña incorrectos".into());
    }

    let shell = new_shell(&handle, cols, rows).await?;

    let files = handle.channel_open_session().await.map_err(err)?;
    files.request_subsystem(true, "sftp").await.map_err(err)?;
    let sftp = SftpSession::new(files.into_stream()).await.map_err(err)?;

    let fp = seen.lock().unwrap().clone();
    let session = Session {
        handle,
        sftp,
        shells: Mutex::new(vec![Arc::new(shell)]),
        current: AtomicUsize::new(0),
        size: Mutex::new((cols, rows)),
    };
    Ok((session, fp))
}

/// Color como 0xRRGGBB, o -1 si es el color por defecto.
fn rgb(c: vt100::Color) -> i64 {
    const BASE: [i64; 16] = [
        0x000000, 0xcd3131, 0x0dbc79, 0xe5e510, 0x3b78ff, 0xbc3fbc, 0x11a8cd, 0xe5e5e5,
        0x767676, 0xf14c4c, 0x23d18b, 0xf5f543, 0x6a9bff, 0xd670d6, 0x29b8db, 0xffffff,
    ];
    match c {
        vt100::Color::Default => -1,
        vt100::Color::Rgb(r, g, b) => ((r as i64) << 16) | ((g as i64) << 8) | b as i64,
        vt100::Color::Idx(i) => match i {
            0..=15 => BASE[i as usize],
            16..=231 => {
                let n = i as i64 - 16;
                let v = |x: i64| if x == 0 { 0 } else { 55 + x * 40 };
                (v(n / 36) << 16) | (v(n / 6 % 6) << 8) | v(n % 6)
            }
            _ => (8 + (i as i64 - 232) * 10) * 0x010101,
        },
    }
}

/// Cabecera "scroll\tcursorApp" y luego una línea por fila.
/// Cada fila son tramos "fg,bg,negrita,texto" separados por \u{1}.
fn render(s: &Session, scroll: usize) -> Res<String> {
    // Si una sesión terminó (exit) y quedan otras, se pasa a otra.
    {
        let mut shells = s.shells.lock().unwrap();
        let mut current = s.current.load(Ordering::Relaxed);
        if shells.len() > 1 && !shells[current].alive.load(Ordering::Relaxed) {
            shells.remove(current);
            current = current.min(shells.len() - 1);
            s.current.store(current, Ordering::Relaxed);
        }
    }
    let shell = s.shell()?;
    if !shell.alive.load(Ordering::Relaxed) {
        return Err("La sesión se cerró".into());
    }
    let count = s.shells.lock().unwrap().len();
    let mut parser = shell.term.lock().unwrap();
    parser.screen_mut().set_scrollback(scroll);
    let screen = parser.screen();
    let (rows, cols) = screen.size();
    let cursor = screen.cursor_position();
    let show_cursor = screen.scrollback() == 0 && !screen.hide_cursor();
    let mut out = format!(
        "{}\t{}\t{}\t{}\t{}",
        screen.scrollback(),
        screen.application_cursor() as u8,
        screen.bracketed_paste() as u8,
        s.current.load(Ordering::Relaxed),
        count,
    );
    for row in 0..rows {
        out.push('\n');
        let mut style = None;
        for col in 0..cols {
            let Some(cell) = screen.cell(row, col) else { continue };
            if cell.is_wide_continuation() {
                continue;
            }
            let (mut fg, mut bg) = (rgb(cell.fgcolor()), rgb(cell.bgcolor()));
            if cell.inverse() ^ (show_cursor && cursor == (row, col)) {
                let (f, b) = (if fg < 0 { 0xffffff } else { fg }, if bg < 0 { 0 } else { bg });
                fg = b;
                bg = f;
            }
            let now = (fg, bg, cell.bold() as u8);
            if style != Some(now) {
                if style.is_some() {
                    out.push('\u{1}');
                }
                out.push_str(&format!("{},{},{},", now.0, now.1, now.2));
                style = Some(now);
            }
            let c = cell.contents();
            out.push_str(if c.is_empty() { " " } else { c });
        }
    }
    parser.screen_mut().set_scrollback(0);
    Ok(out)
}

/// Primera línea: ruta real. Luego: tipo \t tamaño \t nombre.
async fn list(s: &Session, path: String) -> Res<String> {
    let real = s.sftp.canonicalize(path).await.map_err(err)?;
    let mut items = Vec::new();
    for entry in s.sftp.read_dir(real.clone()).await.map_err(err)? {
        let name = entry.file_name();
        let meta = entry.metadata();
        let mut dir = entry.file_type().is_dir();
        // Los accesos de ~/storage son enlaces: hay que seguirlos.
        if entry.file_type().is_symlink() {
            if let Ok(m) = s.sftp.metadata(format!("{real}/{name}")).await {
                dir = m.is_dir();
            }
        }
        items.push((!dir, name.to_lowercase(), format!("{}\t{}\t{}", if dir { "d" } else { "f" }, meta.len(), name)));
    }
    items.sort();
    let mut out = real;
    for (_, _, line) in items {
        out.push('\n');
        out.push_str(&line);
    }
    Ok(out)
}

async fn upload(s: &Session, local: File, dir: String, name: String) -> Res<String> {
    // No sobrescribe: si ya existe, agrega (1), (2)...
    let (stem, ext) = match name.rfind('.') {
        Some(i) if i > 0 => name.split_at(i),
        _ => (name.as_str(), ""),
    };
    let mut target = format!("{dir}/{name}");
    let mut n = 1;
    while s.sftp.try_exists(target.clone()).await.map_err(err)? {
        target = format!("{dir}/{stem} ({n}){ext}");
        n += 1;
    }
    let mut src = tokio::fs::File::from_std(local);
    let mut dst = s.sftp.create(target.clone()).await.map_err(err)?;
    tokio::io::copy(&mut src, &mut dst).await.map_err(err)?;
    dst.shutdown().await.map_err(err)?;
    Ok(target)
}

async fn download(s: &Session, remote: String, local: File) -> Res<String> {
    let mut src = s.sftp.open(remote).await.map_err(err)?;
    let mut dst = tokio::fs::File::from_std(local);
    tokio::io::copy(&mut src, &mut dst).await.map_err(err)?;
    dst.flush().await.map_err(err)?;
    Ok(String::new())
}

async fn exec(s: &Session, cmd: String) -> Res<String> {
    let mut ch = s.handle.channel_open_session().await.map_err(err)?;
    ch.exec(true, cmd).await.map_err(err)?;
    let mut out = String::new();
    let mut code: Option<u32> = None;
    while let Some(msg) = ch.wait().await {
        match msg {
            ChannelMsg::Data { data } | ChannelMsg::ExtendedData { data, .. } => out.push_str(&String::from_utf8_lossy(&data)),
            ChannelMsg::ExitStatus { exit_status } => code = Some(exit_status),
            _ => {}
        }
    }
    match code {
        Some(c) if c != 0 => Err(if out.trim().is_empty() { format!("Error {c}") } else { out.trim().to_string() }),
        _ => Ok(out),
    }
}

fn text(env: &mut JNIEnv, s: &JString) -> Res<String> {
    env.get_string(s).map(Into::into).map_err(err)
}

/// Devuelve el texto a Java o lanza RuntimeException con el error.
fn reply(env: &mut JNIEnv, result: Res<String>) -> jstring {
    match result.and_then(|v| env.new_string(v).map_err(err)) {
        Ok(v) => v.into_raw(),
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", e);
            std::ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_connect(
    mut env: JNIEnv, _c: JClass, host: JString, port: jint, user: JString, pass: JString, expected: JString, cols: jint, rows: jint,
) -> jstring {
    let result = (|| {
        let (host, user) = (text(&mut env, &host)?, text(&mut env, &user)?);
        let (pass, expected) = (text(&mut env, &pass)?, text(&mut env, &expected)?);
        let opening = open(host, port as u16, user, pass, expected, cols as u16, rows as u16);
        let (session, fp) = rt().block_on(async {
            tokio::time::timeout(Duration::from_secs(20), opening)
                .await
                .map_err(|_| "Tiempo de espera agotado".to_string())?
        })?;
        *SESSION.lock().unwrap() = Some(Arc::new(session));
        Ok(fp)
    })();
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_screen(mut env: JNIEnv, _c: JClass, scroll: jint) -> jstring {
    let result = session().and_then(|s| render(&s, scroll.max(0) as usize));
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_send(mut env: JNIEnv, _c: JClass, data: JByteArray) -> jstring {
    let result = (|| {
        let bytes = env.convert_byte_array(&data).map_err(err)?;
        let s = session()?;
        rt().block_on(s.shell()?.writer.data_bytes(bytes)).map_err(err)?;
        Ok(String::new())
    })();
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_list(mut env: JNIEnv, _c: JClass, path: JString) -> jstring {
    let result = (|| {
        let path = text(&mut env, &path)?;
        let s = session()?;
        rt().block_on(list(&s, path))
    })();
    reply(&mut env, result)
}

/// `fd` viene de Android (detachFd); Rust queda como dueño y lo cierra.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_upload(mut env: JNIEnv, _c: JClass, fd: jint, dir: JString, name: JString) -> jstring {
    let file = unsafe { File::from_raw_fd(fd) };
    let result = (|| {
        let (dir, name) = (text(&mut env, &dir)?, text(&mut env, &name)?);
        let s = session()?;
        rt().block_on(upload(&s, file, dir, name))
    })();
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_download(mut env: JNIEnv, _c: JClass, remote: JString, fd: jint) -> jstring {
    let file = unsafe { File::from_raw_fd(fd) };
    let result = (|| {
        let remote = text(&mut env, &remote)?;
        let s = session()?;
        rt().block_on(download(&s, remote, file))
    })();
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_exec(mut env: JNIEnv, _c: JClass, cmd: JString) -> jstring {
    let result = (|| {
        let cmd = text(&mut env, &cmd)?;
        let s = session()?;
        rt().block_on(exec(&s, cmd))
    })();
    reply(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_disconnect(mut env: JNIEnv, _c: JClass) -> jstring {
    let old = SESSION.lock().unwrap().take();
    if let Some(s) = old {
        let _ = rt().block_on(s.handle.disconnect(Disconnect::ByApplication, "", "es"));
    }
    reply(&mut env, Ok(String::new()))
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_resize(mut env: JNIEnv, _c: JClass, cols: jint, rows: jint) -> jstring {
    let result = (|| {
        let s = session()?;
        *s.size.lock().unwrap() = (cols as u16, rows as u16);
        let shells = s.shells.lock().unwrap().clone();
        for shell in shells {
            shell.term.lock().unwrap().screen_mut().set_size(rows as u16, cols as u16);
            let _ = rt().block_on(shell.writer.window_change(cols as u32, rows as u32, 0, 0));
        }
        Ok(String::new())
    })();
    reply(&mut env, result)
}

/// Todo el historial más la pantalla, como texto plano para copiar.
fn full_text(shell: &Shell) -> String {
    let mut parser = shell.term.lock().unwrap();
    parser.screen_mut().set_scrollback(usize::MAX);
    let total = parser.screen().scrollback();
    let (_, cols) = parser.screen().size();
    let mut lines = Vec::new();
    for offset in (1..=total).rev() {
        parser.screen_mut().set_scrollback(offset);
        lines.extend(parser.screen().rows(0, cols).next());
    }
    parser.screen_mut().set_scrollback(0);
    lines.extend(parser.screen().rows(0, cols));
    lines.join("\n").trim_end().to_string()
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_history(mut env: JNIEnv, _c: JClass) -> jstring {
    let result = session().and_then(|s| Ok(full_text(&*s.shell()?)));
    reply(&mut env, result)
}

/// action: 1 nueva, 2 cambiar a `index`, 3 cerrar la actual.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_sessions(mut env: JNIEnv, _c: JClass, action: jint, index: jint) -> jstring {
    let result = (|| {
        let s = session()?;
        match action {
            1 => {
                let (cols, rows) = *s.size.lock().unwrap();
                let shell = rt().block_on(new_shell(&s.handle, cols, rows))?;
                let mut shells = s.shells.lock().unwrap();
                shells.push(Arc::new(shell));
                s.current.store(shells.len() - 1, Ordering::Relaxed);
            }
            2 => {
                let len = s.shells.lock().unwrap().len();
                s.current.store((index.max(0) as usize).min(len - 1), Ordering::Relaxed);
            }
            3 => {
                let old = {
                    let mut shells = s.shells.lock().unwrap();
                    if shells.len() < 2 {
                        return Err("Es la única sesión".into());
                    }
                    let current = s.current.load(Ordering::Relaxed);
                    let old = shells.remove(current);
                    s.current.store(current.min(shells.len() - 1), Ordering::Relaxed);
                    old
                };
                let _ = rt().block_on(old.writer.close());
            }
            _ => {}
        }
        Ok(String::new())
    })();
    reply(&mut env, result)
}

// ---- Terminal de Termux (Kotlin): flujo de bytes sin procesar por shell ----

fn find_shell(id: jint) -> Res<Arc<Shell>> {
    let s = session()?;
    let shells = s.shells.lock().unwrap();
    shells.iter().find(|x| x.id == id as u32).cloned().ok_or_else(|| "Sin sesión".to_string())
}

/// Id del primer shell (el que se abre al conectar), o -1.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellFirst(_env: JNIEnv, _c: JClass) -> jint {
    session().ok().and_then(|s| s.shells.lock().unwrap().first().map(|x| x.id as jint)).unwrap_or(-1)
}

/// Abre otro shell y devuelve su id, o -1.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellNew(_env: JNIEnv, _c: JClass, cols: jint, rows: jint) -> jint {
    (|| -> Res<jint> {
        let s = session()?;
        let shell = rt().block_on(new_shell(&s.handle, cols as u16, rows as u16))?;
        let id = shell.id as jint;
        s.shells.lock().unwrap().push(Arc::new(shell));
        Ok(id)
    })()
    .unwrap_or(-1)
}

/// Espera hasta `timeout_ms` y devuelve lo que llegó (vacío si nada); null si el shell se cerró.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellRead(env: JNIEnv, _c: JClass, id: jint, timeout_ms: jint) -> jbyteArray {
    let shell = match find_shell(id) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    let data = {
        let (lock, cv) = &*shell.raw;
        let mut buf = lock.lock().unwrap();
        if buf.is_empty() && shell.alive.load(Ordering::Relaxed) {
            buf = cv.wait_timeout(buf, Duration::from_millis(timeout_ms.max(1) as u64)).unwrap().0;
        }
        if buf.is_empty() && !shell.alive.load(Ordering::Relaxed) {
            return std::ptr::null_mut();
        }
        std::mem::take(&mut *buf)
    };
    env.byte_array_from_slice(&data).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellWrite(env: JNIEnv, _c: JClass, id: jint, data: JByteArray) -> jint {
    (|| -> Res<jint> {
        let bytes = env.convert_byte_array(&data).map_err(err)?;
        let shell = find_shell(id)?;
        rt().block_on(shell.writer.data_bytes(bytes)).map_err(err)?;
        Ok(0)
    })()
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellResize(_env: JNIEnv, _c: JClass, id: jint, cols: jint, rows: jint) -> jint {
    (|| -> Res<jint> {
        let s = session()?;
        *s.size.lock().unwrap() = (cols as u16, rows as u16);
        let shell = find_shell(id)?;
        let _ = rt().block_on(shell.writer.window_change(cols as u32, rows as u32, 0, 0));
        Ok(0)
    })()
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_shellClose(_env: JNIEnv, _c: JClass, id: jint) -> jint {
    (|| -> Res<jint> {
        let s = session()?;
        let old = {
            let mut shells = s.shells.lock().unwrap();
            let i = shells.iter().position(|x| x.id == id as u32).ok_or("Sin sesión")?;
            shells.remove(i)
        };
        old.alive.store(false, Ordering::Relaxed);
        old.raw.1.notify_all();
        let _ = rt().block_on(old.writer.close());
        Ok(0)
    })()
    .unwrap_or(-1)
}

/// 1 si hay conexión y al menos un shell abierto; 0 si no.
#[no_mangle]
pub extern "system" fn Java_com_kuuzeeai_avisador_nexos_Native_vivo(_env: JNIEnv, _c: JClass) -> jint {
    match session() {
        Ok(s) => {
            let shells = s.shells.lock().unwrap();
            if shells.is_empty() || shells.iter().any(|x| x.alive.load(Ordering::Relaxed)) { 1 } else { 0 }
        }
        Err(_) => 0,
    }
}
