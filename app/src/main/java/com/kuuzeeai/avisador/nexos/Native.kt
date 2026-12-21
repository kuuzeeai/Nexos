package com.kuuzeeai.avisador.nexos

/** Funciones del núcleo Rust. Todas bloquean: llamarlas fuera del hilo principal. */
object Native {
    init { System.loadLibrary("avisador_core") }

    external fun connect(host: String, port: Int, user: String, pass: String, fingerprint: String, cols: Int, rows: Int): String
    external fun screen(scroll: Int): String
    external fun resize(cols: Int, rows: Int): String
    external fun history(): String
    external fun sessions(action: Int, index: Int): String
    external fun send(data: ByteArray): String
    external fun list(path: String): String
    external fun upload(fd: Int, dir: String, name: String): String
    external fun download(remote: String, fd: Int): String
    external fun disconnect(): String
}
