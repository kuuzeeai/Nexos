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
    external fun exec(cmd: String): String
    external fun disconnect(): String

    // Terminal de Termux: bytes sin procesar por shell (id estable).
    external fun shellFirst(): Int
    external fun shellNew(cols: Int, rows: Int): Int
    /** Espera hasta [timeoutMs]; vacío si no llegó nada, null si el shell se cerró. */
    external fun shellRead(id: Int, timeoutMs: Int): ByteArray?
    external fun shellWrite(id: Int, data: ByteArray): Int
    external fun shellResize(id: Int, cols: Int, rows: Int): Int
    external fun shellClose(id: Int): Int
    external fun vivo(): Int
}
