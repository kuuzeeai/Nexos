package com.kuuzeeai.avisador

/** Núcleo Rust (rust/): llamadas a la API de GitHub. Devuelve JSON o "ERR:motivo". */
object Core {
    init { System.loadLibrary("avisador_core") }
    external fun get(token: String, path: String): String
    external fun repos(token: String): String
    external fun log(token: String, repo: String, job: String): String
    external fun descargar(token: String, repo: String, id: String, dest: String): String
}

// PRUEBA: error a propósito para probar "Arreglar con IA"
val pruebaError: Int = "esto no es un número"
