# Actions (antes Avisador; repo kuuzeeai/Actions; applicationId com.kuuzeeai.avisador2 no cambia para conservar firma/instalación)
App = mini GitHub Actions: token -> repos (con estado de su última ejecución) -> ejecuciones -> pasos en vivo. Watcher (servicio) vigila 6 repos recientes y avisa con % y final; AvisoReceiver/adb sigue por compatibilidad. Icono GitHub listo.
Firma fija: secrets KEYSTORE_B64/KEYSTORE_PASSWORD; copia en ~/.claude-keys/avisador.p12 (no borrar). applicationId com.kuuzeeai.avisador2.

## Hecho (19 dic)
UI en Compose M3 Expressive (estilo Gallery/Jikai: LargeFlexibleTopAppBar, formas MaterialShapes que giran al compilar, tarjetas 28-32dp, entrada con resorte, AnimatedContent). Ui.kt (tema, Conectar, Repos), Acciones.kt (Ejecuciones, Ejecucion), MainActivity.kt (navegación).
Núcleo Rust (rust/, ureq, JNI Core.get / Core.repos): consulta GitHub; repos pide la última ejecución de 40 repos en paralelo. Workflow apk.yml compila con cargo-ndk (arm64).

## Hecho (19 dic, tarde)
Compiló y conecta (probado: token, ejecución con pasos). Repos ahora en cuadros (LazyVerticalStaggeredGrid, estilo Orion Store). Sección Archivos en la ejecución: Core.descargar (Rust) baja el artefacto, Instalar.kt saca el .apk y abre el instalador (FileProvider). Sin probar.

## Hecho (18 dic)
Ejecuciones de cada repo ahora en cuadros de 3 por fila (LazyVerticalGrid, CuadroEjecucion en Acciones.kt). APK bajado va a cacheDir/apk (se borra al bajar otro o al limpiar caché). Sin probar.

## Hecho (18 dic, noche)
Barra fija (Barra en AjustesUi.kt, sin colapsar) en todas las pantallas. Ejecución en curso = cuadro grande a todo el ancho. Ajustes (botón engranaje, reemplaza la llave): Apariencia (tema Sistema/Claro/Oscuro/Negro + paleta, portado de Gallery: Apariencia.kt) y Token. Navegación en pila con animación de Gallery (la pantalla crece desde el toque; Expansion.kt; atrás predictivo) en MainActivity.kt. Burbuja "N archivos · Toca para limpiar" al volver a la app si queda un APK en cache/apk. Sin probar.

Fix compilación: grid de ejecuciones usa itemsIndexed con span. Ajustes > "Avisos con la app cerrada" (quita restricción de batería + inicio automático Xiaomi) porque Watcher moría en segundo plano. Sin probar.

Presentación de primera vez (Presentacion.kt, estilo Gallery): pide avisos, batería, inicio automático y permiso de instalar, uno por uno; se quitó la fila de Ajustes. Ejecución fallida: tarjeta "Dónde falló" con extracto del registro (Core.log, Rust) y botón Copiar todo. Sin probar.

Watcher: Thread.sleep no avanza con la pantalla apagada (los avisos salían al tocar el teléfono). Ahora alarma (setAndAllowWhileIdle, 20 s) + wakelock mientras hay compilación en curso. Avisos públicos en pantalla de bloqueo. Sin probar.

## Hecho (21 dic)
Sin barra flotante: Inicio es el menú. Burbujas compactas Actions, Terminal (en fila) y Almacenamiento (ancho); se quitaron el panel de teléfono y Recientes. Atrás del sistema vuelve a Inicio. Sin probar.

Inicio: tarjeta "Compilando ahora" (repo, paso, n/total, tiempo, barra) bajo Almacenamiento, solo si hay una en curso (Ahora en Inicio.kt, se refresca cada 8 s). Archivos: tocar un archivo lo baja a cache/ver y lo muestra en la app (Visor.kt: imagen con zoom, video/audio, PDF, texto/código); se borra al cerrar). Visor al estilo Gallery (negro a pantalla completa, atrás tonal + nombre arriba, píldora de acciones y BarraVideo fina abajo, toque muestra/oculta, doble toque ±10 s o zoom, diálogo Información). Sin probar.

Inicio: "Compilando ahora" va justo bajo la tarjeta de cuenta; Almacenamiento suma batería y RAM del Samsung. Actions (repos): sin tarjeta de cuenta y cuadros del mismo tamaño (LazyVerticalGrid). Animaciones: las pestañas crecen desde el toque y se encogen al volver (Principal en MainActivity.kt), carpetas de Archivos crecen al entrar y se encogen al subir, filas seleccionadas crecen, el Visor crece y se encoge. Sin probar.

## Falta
Compilar y probar (push hecho, sin ver resultado). Pulir pantallas de ejecuciones y de pasos con el mismo diseño; Ajustes (token, intervalo, avisos) como los de Jikai; mover Watcher a Rust si hace falta.

## Probar
Instalar APK de Actions -> pegar token (fine-grained: Actions+Metadata lectura, o clásico repo) -> ver repos -> tocar uno.

## Hecho (18 dic, tarde)
Última ejecución de cada repo sale en cuadro grande. Watcher ya no avisa al empezar (solo al terminar). Aviso "Terminó ✓" tiene botón Instalar (abre la app, baja el APK y abre el instalador). Sin probar.
Idea pendiente: quitar el Watcher; avisar desde el workflow (FCM/ntfy) al terminar.
Firebase/FCM probado y descartado (llegaba igual de tarde): vuelve el Watcher. Secreto FCM_KEY sigue en el repo, sin uso. El botón Instalar del aviso abre InstalarActivity (translúcida): baja el APK y abre el instalador sin mostrar la app. Sin probar.
Puntos naranjas quitados (prueba).
Una sola notificación: la fija del Watcher muestra 'Vigilando' en reposo y repo+% al compilar. Watcher solo corre con la app abierta (se detiene al quitarla de recientes, no arranca con el teléfono), consulta cada 30 s y solo los repos activos mientras compila. Sin probar.
Tarjeta metálica de Gallery (TarjetaPerfil.kt, TarjetaCuenta) arriba de Repos: cuenta GitHub (/user), 'Repos N · M compilando'. Sin probar.
Repos: sin barra ni título; engranaje fino dentro de la tarjeta; texto 'Repositorios N' (y 'Repos N · M compilando' al compilar); orden por última ejecución o push (el cuadro grande es el más reciente). Sin probar.

## Hecho (18 dic, noche 2)
Extras.kt (Acc.post/codigo, Marcas). Ejecución: botón Cancelar compilación / Volver a compilar (POST cancel/rerun; el token necesita permiso de escritura en Actions). Repo: botón descarga en el cuadro (Instalar.ultima), mantener pulsado = menú Fijar / Ocultar / Descargar código (.zip a Descargas, con animación). Chips Todos/Fijados/Ocultos. Orden: el más reciente grande, luego fijados. Sin probar.
Falta: widget, tendencia/duración.

## Hecho (18 dic, noche 3)
Quitado fijar/ocultar/chips. Menú de mantener pulsado: solo Descargar código (estilo redondeado). Botón de descarga del cuadro: forma Cookie con tinta del cuadro. Ajustes > "IA para arreglar" (IaUi.kt: lista de proveedores como Destino, clave, modelos, usar). Tarjeta roja: botón "Arreglar con IA" -> diálogo con cambios -> "Aplicar y compilar" (Arreglo.subir, commit por GraphQL). Token necesita Contents: escritura. Sin probar.
Quitada la flecha de descarga del cuadro: "Instalar la última" va en el menú de mantener pulsado. Tarjeta de cuenta sin "TARJETA DE" y sin círculo en el engranaje; al compilar dice "Compilando · repo1, repo2". ERROR A PROPÓSITO en Core.kt (pruebaError) para probar "Arreglar con IA": si la IA no lo arregla, borrar esas 2 líneas.
Prueba 1 de la IA ok (Core.kt, arreglado). Prueba 2 a propósito: Gh.label ahora pide un 3er parámetro `corto` sin valor por defecto, y falla en Ui.kt y Acciones.kt; si la IA no lo arregla, quitar `, corto: Boolean`. Nombre/@usuario centrados en la tarjeta de cuenta.
Hilo de la IA por repo (Arreglo.kt: registrar/previos/cerrar, prefs "ia_hilo"): al aplicar un arreglo se guarda; si vuelve a fallar, "Arreglar con IA" manda los intentos previos y el diálogo dice "intento N". Se cierra solo cuando el último run del repo sale success. Sin probar.
Arreglar con IA: si la IA responde mal formado o con un texto que no coincide, reintenta hasta 3 veces avisándole del fallo; el motivo del error ahora sale escrito en la tarjeta roja (antes solo un Toast). Sin probar. El error de prueba 2 (corto) sigue puesto.
Fallos de la IA ahora salen en una burbuja oscura arriba de la tarjeta roja (ErrorIa en Ia.kt): si es de clave/saldo/modelo (4xx), sin texto, sin IA conectada o respuesta mala tras 3 intentos -> botón "Cambiar modelo" que abre Ajustes > IA; si no, "Cerrar". La tarjeta roja muestra 5 líneas. Sin probar.
Quitado el error de prueba 2 (Gh.label vuelve a 2 parámetros) y pruebaError de Core.kt: debe compilar bien. La IA ya no reintenta sola: en cualquier fallo sale la burbuja con "Cambiar modelo" + botón circular de reintentar (si la respuesta salió mal, se la pasa a la IA al reintentar). Sin probar.
Log del error: ahora quita también las rutas absolutas del runner (/home/runner/work/X/X/), para que errores de recursos (AAPT) tengan ruta relativa y la IA pueda abrir el archivo. Plan de prueba del hilo: error 1 en res/drawable/ic_reintentar.xml (fillColor="@color/noexiste", falla antes de compilar Kotlin) y error 2 en Gh.kt (label con 3er parámetro `corto`), para ver "intento 2".

Prueba 3 a propósito (19 dic): Gh.label pide 3er parámetro `corto` sin valor por defecto; falla en Ui.kt y Acciones.kt. Si la IA no lo arregla, quitar `, corto: Boolean` de Gh.kt:39.

Probado (19 dic): burbuja de fallo (503/400) con Cambiar modelo + reintentar, propuesta de la IA, "intento 2" del hilo y commit de la IA que compila OK. Sin probar: error de recurso (ic_reintentar.xml), que el hilo se cierre tras éxito, aviso Terminó+Instalar, vigilante, .zip, cancelar, instalar última.

Prueba 4 a propósito (19 dic): ic_reintentar.xml fillColor="@color/noexiste" (error de recurso). Si la IA no lo arregla, volver a #000000.

Fix (19 dic): errores de recurso salen como "com.kuuzeeai.avisador.app-main-35:/drawable/x.xml:2"; Arreglo.proponer ahora lo mapea a app/src/main/res/... (antes decía "No pude ubicar los archivos"). Error de prueba del recurso quitado para poder compilar el APK nuevo; falta reponerlo y probar.

Prueba 5 + fluidez (19 dic): repuesto error de recurso en ic_reintentar.xml (fillColor="@color/noexiste"; si la IA no lo arregla, volver a #000000). Fluidez: Memoria (caché en RAM de lista de ejecuciones y detalle, abre al instante y refresca), cronómetro de trabajos/pasos corre cada 1 s (Gh.dur con ahora; Paso/Trabajo guardan ini/fin), animateContentSize en el cuadro de trabajo. Sin probar.

Fluidez 2 (19 dic): Entrada(i, clave) anima solo la primera vez (EntradasVistas; antes se repetía al subir/bajar y volver); precargar() baja en segundo plano las ejecuciones de los 5 repos de arriba al cargar la lista, para que abran sin círculo de carga (~2 s medidos en el video). Sin probar.

IA con menos tokens (19 dic): Arreglo.extracto manda archivos >120 líneas solo con ~60 líneas alrededor de cada línea del error; si necesita más responde {"pedir":["ruta"]} (máx 2) y se la manda completa en una segunda llamada. Sin probar.

Scroll lento (19 dic): medido en video ~30 act/s con pausas de 100-150 ms. Causa: cada tarjeta creaba su propia animación infinita (Insignia) y recalculaba las formas toShape() en cada composición. Ahora solo gira la que compila y las formas van en remember (Insignia, CuadroRepo, CuadroEjecucion). Sin probar.

## Hecho (19 dic, noche)
CuadroEjecucion: cuadros chicos con aspectRatio 0.82 (tamaño original) para que no se corte la info de abajo; título máx. 2 líneas; label corto (Completado/Agotado) en chicos; insignia más chica (30dp / 46dp grande). Sin probar.

## Hecho (19 dic, noche 2)
Mantener presionada una ejecución -> menú Descargar código (zipball del commit a Descargas, Codigo.kt + Core.codigo) o Eliminar (confirmación; Core.borrar, DELETE run; necesita token con Actions en escritura). Scroll: forma .toShape() ahora dentro de remember (Acciones/Insignia) y build en release con R8 (como Jikai; apk.yml usa assembleRelease). Sin probar.

## Hecho (21 dic) — Nexos unido a Actions (v1.1)
Todo Nexos entró a esta app: paquete .../avisador/nexos/ (Terminal, Archivos, Conectar SSH, KeepAlive, Vault, Bar de cristal). Núcleo Rust: rust/src/nexos.rs (JNI Java_com_kuuzeeai_avisador_nexos_Native_*), cargado desde la misma lib avisador_core. Barra de Nexos con 3 pestañas: Terminal, Archivos, Actions (la barra se oculta en pantallas hondas de Actions). Estado compartido en nexos/Util.kt (Sesion: conectado/auto/tab/cerrar). MainActivity.Principal arma pestañas + mantiene viva la conexión. Ajustes de Actions tiene fila "Terminal" (TerminalAjustes.kt: letra, olvidar contraseña, cerrar sesión). Tema/colores = los de Actions. applicationId y firma NO cambian. Workflow ahora publica Release (v1.1-N, actions.apk) porque la cuota de artifacts está llena. Sin probar. Repo/app Nexos vieja intactos.

## Hecho (21 dic, 2) — Terminal = la de Termux de verdad
Módulos :terminal-emulator y :terminal-view = código de termux-app v0.118.3 (copiado, ~/ref-termux es el clon de referencia). Única diferencia: TerminalSession.java propia (sin proceso local ni JNI): usa un Transport (SshTransport en nexos/Terminales.kt) que lee/escribe bytes del canal SSH. Rust (nexos.rs): shellFirst/shellNew/shellRead/shellWrite/shellResize/shellClose/vivo (bytes crudos por shell, ids estables). nexos/Terminales.kt: sesiones (lista), clientes de vista/sesión, barra de teclas extra (ESC / — HOME ↑ END PGUP / TAB CTRL ALT ← ↓ → PGDN), menú "Más…" (nueva sesión, cambiar, cerrar, pegar, copiar todo, reiniciar, letra). Selección/asas/zoom/teclado = los de Termux. Viejo TerminalScreen (vt100 en Rust) eliminado; Native.screen/send/history/sessions quedan sin uso. Pestañas: Actions, Archivos, Terminal. Sin probar.

## Hecho (21 dic, 3) — App renombrada Nexus + Inicio
Label y notificaciones "Nexus"; el release sale como nexus.apk (v1.1-N). Pestañas: 0 Inicio (nexos/Inicio.kt: teléfono, terminal, GitHub, accesos), 1 Actions, 2 Archivos, 3 Terminal; abre en Inicio y conecta SSH sola si hay clave guardada. Archivos: mantener pulsado = selección (descargar, renombrar, copiar, mover, eliminar con confirmación), nueva carpeta, y "Enviar" abre explorador de destino; todo vía Native.exec (rust nexos.rs, comandos cp/mv/rm por SSH). Actions: la pantalla de ejecución lista también el APK de la release de ese run (Art id -1 → Instalar.release). Sin probar.

## Hecho (21 dic, 4) — Inicio v2 y destino de archivos
Inicio: sin título/saludo, perfil pegado arriba; tarjeta "Teléfono conectado" lee el teléfono de la terminal por SSH (Native.exec: getprop, batería sysfs o termux-battery-status, df, meminfo, uptime), no el de la app; repos = Core.repos (los mismos que Actions); tarjeta oscura = compilaciones en curso/fallos; lista de recientes. Archivos: el selector de destino (copiar/mover/enviar) es ahora hoja inferior con filas animadas y botones redondos; diálogos con esquinas 36dp. Sin probar.

## Hecho (21 dic, 5)
Inicio sin flechas ni puntos; burbuja Actions en primaryContainer; "Compilando ahora" abre esa ejecución; volver desde Ajustes/ejecución abierta desde Inicio regresa a Inicio (volverInicio en MainActivity); botón de limpiar APK en Inicio y Actions; barra de selección de Archivos fija arriba; repos en burbujas como Inicio (ancha + 2). Batería es la del Samsung (SSH): requiere app Termux:API + pkg termux-api. Sin probar.
Batería del Samsung quitada de Inicio (no se quiere depender de Termux:API). Pendiente para después: burbuja "Notas del proyecto" (NOTAS.md de cada uno) en Inicio.

## Hecho (21 dic, 6)
Repos se guardan (UltimosRepos) y Actions abre sin cargar; repos más altos con patrón grande, 1 fila de 2, grande, 2 filas de 2; tarjetas de Inicio se arrastran como la de perfil (movible en Inicio.kt). Sin probar.

## Hecho (21 dic, 7)
Repo renombrado kuuzeeai/Actions -> kuuzeeai/Nexus (carpeta local sigue en ~/claude-work/Actions). Burbuja Notas en Inicio (pestaña 4, nexos/Notas.kt): lista con buscar, editor, compartir, eliminar; se guardan solo en el teléfono. Falta: carpetas, fondo, ocultar, recordatorio, deshacer. Sin probar.
Ajuste 21 dic: burbujas anchas de repos 204dp, cuadros otra vez 180dp. Sin probar.

## Hecho (21 dic, 8)
Inicio: burbujas en nexos/Mosaico.kt (mantener pulsado y arrastrar reordena; soltar sin mover = tamaño y color; guardado en prefs 'mosaico'); Notas bajo Almacenamiento; botón de nota chico abajo a la derecha. Sin probar.

## Hecho (21 dic, tarde)
Tema Neumorphism blanco: 5.º modo "Neumo" en Ajustes > Apariencia (Neumorfismo.kt: Modifier.neu + LocalNeu; fondo NEU_FONDO en Apariencia.kt). Aplicado a Tarjeta, CuadroRepo, CuadroEjecucion, Burbuja (Mosaico), Pildora (Inicio) y tarjetas de Acciones. Botones y FAB con envoltorios N* (Neumorfismo.kt, import con alias): blancos con relieve en Neumo. Contenedores primary/secondary/tertiary/error = blanco en Neumo. Fila de temas deslizante. Sin probar.
- (21 dic) apk.yml: caché de Cargo (cargo-ndk, registry, rust/target); Gradle ya lo cachea setup-gradle. Solo acelera, no cambia el APK.
- (21 dic) Neumo completo: relieve en tarjetas de Ajustes/IA/Presentacion/errores/Archivos/Notas/Visor/Conectar; campos de texto hundidos (Modifier.neuH, Neumorfismo.kt); Tone.back() blanco en Neumo; bordes suaves. Diálogos y hojas solo blancos (sin relieve). Sin probar.
- (21 dic) Inicio: burbujas redimensionables arrastrando la asa de la esquina (mantener pulsado sin mover = modo edición; asa abajo-der, paleta arriba-der, tocar fuera sale). tam = columnas*10+filas (1-2 x 1-3; viejos 0/1/2 siguen valiendo). Visor sin relieve Neumo (fondo negro). Sin probar.
- (21 dic) Neumo: sin figuras decorativas de fondo en burbujas de Inicio, Repos y Ejecuciones (if !LocalNeu). Arreglado import detectDragGestures en Mosaico.kt.
- (21 dic) Edición de burbujas más fina: asa de esquina delgada, puntos de color abajo-izq (solo fuera de Neumo, donde el color no aplica), sin diálogo. Archivos: atajos Cámara/Música/Imágenes caen en la subcarpeta con el archivo más reciente (script BUSCAR en FilesScreen.kt; DCIM no existe en el teléfono, prueba DCIM/Camera, DCIM, Pictures/Camera, Pictures). Sin probar.
- (21 dic) Archivos: atajos Videos/Música/Imágenes (Cámara se cambió por Videos) abren ColeccionUi (Coleccion.kt): galería de todo el teléfono vía find por SSH; miniaturas bajan 1 a 1 y se guardan en cache/mini. Descargas sigue siendo carpeta. Sin probar.
- (22 dic) Repo y app renombrados a Nexos (paquete igual). Tarjetas con exito muestran duracion. La carpeta vieja Nexos (proyecto SSH, sin repo) se borró el 22 dic. Sin probar.
- (22 dic) Todo al día con GitHub hasta ahora. Esperando nuevos cambios.
- 22 dic: icono nuevo del pulpo de 3 patas (drawable-nodpi/pulpo.png). Sin probar.
- 23 dic: animación de entrada (pulpo + 3 pasos en verde, 1,5 s) y carga con pulpo (Arranque.kt). Sin probar.
- 23 dic: animaciones nuevas en Arranque.kt (pulpo dibujado en Canvas: entrada con tinta; carga con malabares). Deslizar la app apaga todo (apagarTodo en Watcher.kt). Sin probar.
- 23 dic: el pulpo usa la imagen del icono sin fondo (pulpo_solo.png), más pequeño y lento. Sin probar.
- 23 dic: pulpo de 64dp en entrada y carga; nodos de la entrada del color del pulpo. Sin probar.
- 23 dic: entrada sin líneas ni nodos; solo una onda fina al aterrizar. Sin probar.
- 23 dic: quitada la mancha de tinta; la entrada termina desvaneciéndose. Sin probar.
- 23 dic: la app se llama 絆 (Kizuna) en pantalla; repo, carpeta, paquete y nexos.apk no cambian. Sin probar.
- 23 dic: deslizar para actualizar propio en Recarga.kt (tentáculo de tinta, en Repos). Sin probar.
- 23 dic: recarga rehecha estilo líquido (gota que se estira, se suelta y gira; rebote al final). Sin probar.
- 23 dic: recarga solo con la mascota (sin aro, gotas ni onda). Sin probar.
