# Nexos (en pantalla: 絆 Kizuna)
Mini GitHub Actions + Inicio + Archivos + Terminal de Termux por SSH (Samsung). Repo kuuzeeai/Nexos.
## No romper
- applicationId com.kuuzeeai.avisador2 y firma fija (secrets KEYSTORE_B64/KEYSTORE_PASSWORD; copia ~/.claude-keys/avisador.p12, no borrar).
- Release en cada push: nexos.apk. Rust en rust/ (cargo-ndk, arm64); SSH en rust/src/nexos.rs.
- :terminal-emulator y :terminal-view = termux-app v0.118.3; solo TerminalSession.java es propia (SshTransport).
- Watcher solo con la app abierta; deslizar la app apaga todo. No depender de Termux:API (FCM descartado).
- Token: Actions y Contents con escritura (cancelar, borrar, "Arreglar con IA").
## Código
Ui.kt, Acciones.kt, MainActivity.kt; nexos/ (Inicio, Mosaico, Notas, Terminales, FilesScreen); Arreglo.kt (IA); Arranque.kt, Recarga.kt, Neumorfismo.kt.
## Pendiente
- Probar en el celular casi todo lo posterior al 19 dic (entrada/carga, recarga, Nexos, Neumo, burbujas).
- Ideas: Notas (carpetas, fondo, ocultar, recordatorio, deshacer), notas de proyectos en Inicio, widget, tendencia/duración.
