# Avisador
Mini app: muestra avisos emergentes enviados por adb (am broadcast -n com.kuuzeeai.avisador/.AvisoReceiver --es title T --es msg M). Compilar: push -> Actions APK. Falta: instalar en el celular y pm grant POST_NOTIFICATIONS.
Firma fija: secrets KEYSTORE_B64/KEYSTORE_PASSWORD; copia en ~/.claude-keys/avisador.p12 (no borrar). Aviso con progreso: --ei nid N --ei progress P.
19 dic: icono GitHub (ic_github, ic_launcher) y aviso "Compilando: N%" con titulo = nombre de la app. Sin probar.
19 dic: setLargeIcon ic_github_dark (HyperOS mostraba robot). Sin probar.
18 dic: icono launcher ahora PNG (mipmap, logo GitHub real generado con rsvg-convert desde ic_github); manifest usa @mipmap/ic_launcher. HyperOS mostraba robot con el icono XML. Sin probar.
18 dic: icono adaptativo (mipmap-anydpi-v26 con foreground+monochrome) porque HyperOS seguia mostrando robot con el PNG plano. vigilar.sh: titulo 'Compilacion NOM'. Sin probar.
18 dic: icono igual que Gallery: github.png (del usuario) como fondo del adaptativo (mipmap-anydpi, foreground transparente, sin PNG por densidad) y como setLargeIcon. Sin probar.
18 dic: no es adb (Gallery tambien por adb). Prueba: setSmallIcon framework como Gallery y sin setLargeIcon. Sin probar.
18 dic: icono = imagen original completa (fondo blanco + foreground inset 17%) para que app y aviso se vean igual. Sin probar.
18 dic: tras reinstalar limpio seguia mal (aviso: gato grande, sin fondo blanco; no era cache). Icono ya NO adaptativo: mipmap-nodpi/ic_launcher.xml = bitmap de github.png. Sin probar.
18 dic: icono bitmap tampoco cambio el aviso (HyperOS agranda ~1.45x el icono en el aviso). Prueba: extra miui.appIcon = ic_aviso_app (imagen con 15% de margen, fondo blanco). Sin probar.
18 dic: PRUEBA DIAGNOSTICA (revertir despues): launcher = rojo solido; ic_aviso_app = negro con borde 8%, verde, cuadro blanco centro. Si aviso sale ROJO -> usa icono launcher del sistema; VERDE con borde cortado -> zoom/recorte; VERDE con borde visible -> no hay zoom; gato -> cache. Sin probar.
18 dic: PRUEBA: applicationId = com.kuuzeeai.avisador2 (namespace igual) para descartar cache de icono de HyperOS. Aviso: adb -n com.kuuzeeai.avisador2/com.kuuzeeai.avisador.AvisoReceiver. vigilar.sh sigue con el id viejo. Sin probar.
18 dic: avisador2 mostro aviso con cuadro BLANCO (formas sin tamano). Prueba: size 192dp en ic_aviso_app. El icono de la app si cambia (rojo); la app vieja avisador sigue con gato en aviso (cache por paquete). Sin probar.
18 dic: PRUEBA: launcher = adaptativo (mipmap-anydpi-v26) con fondo PNG ic_launcher_bg (rojo, borde negro, cuadro blanco centro), como Gallery. Blanco en instalador/aviso venia de la forma XML. Sin probar.
18 dic: aviso seguia blanco: miui.appIcon usaba ic_aviso_app (forma XML). Ahora usa el PNG R.mipmap.ic_launcher_bg. Sin probar.
18 dic: PNG de prueba funciono (aviso rojo con borde, escritorio recortado). Ahora logo real: launcher adaptativo = fondo blanco + ic_icono_github inset 17%; miui.appIcon = ic_icono_github. Sin probar.
18 dic: ICONO LISTO (logo GitHub en aviso y escritorio, probado). Siguiente: la app consulta la API de GitHub Actions (polling) y muestra progreso/fin sin adb. Falta decidir token y repos.
18 dic: APP = mini GitHub Actions (MainActivity: token -> repos -> ejecuciones -> pasos en vivo, tema oscuro) + Watcher (servicio, vigila 6 repos recientes, aviso con % y final, toca = abre la ejecucion) + BootReceiver. Gh.kt API, Notif.kt avisos. Token en SharedPreferences. AvisoReceiver/adb sigue por compatibilidad. Falta: instalar, pegar token (fine-grained Actions+Metadata lectura, o clasico scope repo), probar. Sin probar (sin compilar).
