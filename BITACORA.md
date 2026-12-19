# Bitácora de cambios

Registro de todo lo que cambia en el proyecto, **lo más nuevo arriba**.
Formato de cada entrada:

```
## AAAA-MM-DD — Título corto
**Qué:** lo que se hizo.
**Por qué:** la razón o el problema que resuelve.
**Archivos:** los principales afectados.
**Pendiente:** lo que queda abierto (opcional).
```

## 2026-12-19 — La tarjeta de la pantalla de bloqueo dura los 10 minutos de pausa
**Qué:** al encender la pantalla con la canción en pausa, Aurora vuelve a publicar su notificación.
**Por qué:** One UI quita de la pantalla de bloqueo cualquier música a los 60 s de pausa (`NowBarItemManager.startMediaPauseTimer`), aunque la notificación y el servicio sigan. No era un cierre de Aurora.
**Archivos:** `PlaybackService.kt` (`screenOn`).
**Ojo:** Android ignora una notificación idéntica; por eso se alterna un espacio al final del nombre del botón Aleatorio. Comprobado en el A35 a 84 s, 174 s y 9 min 30 s; a los 11 min ya no aparece.

## 2026-12-19 — Arreglados los fallos del informe de pruebas
**Qué:** ▶ tras terminar la cola, saltar archivos que fallan, temporizador "Al terminar la canción", aleatorio que mezcla la cola de verdad, Repetir recordado, índice "#", nombres para TalkBack; en PC, carpetas nuevas, duración y datos de más formatos, wav y saltos en ogg.
**Por qué:** los encontraron las pruebas automáticas. El detalle está en `docs/PRUEBAS.md`.
**Archivos:** `DefaultPlayerController.kt`, `QueueRules.kt`, `PlayerController.kt`, `AppState.kt`, `Library.kt`, `Dialogs.kt`, `NowPlaying.kt`, `PlaybackService.kt` (`setWakeMode`), `DesktopMediaSource.kt`, `MediaHeaders.kt` (nuevo), `VlcEngine.kt`.
**Ojo:** el aleatorio y Repetir se activan antes de que vuelva la cola guardada; al revés, la cola se mezclaba otra vez.

## 2026-12-19 — Pruebas automáticas de toda la app
**Qué:** un robot toca todos los controles en celular y escritorio, más pruebas de comportamiento y de archivos reales en los 19 formatos. Script `scripts/probar-todo.sh`; guía e informe de fallos en `docs/PRUEBAS.md`.
**Por qué:** saber qué no funciona o está a medias. Los fallos se arreglaron después (entrada de arriba).
**Archivos:** `composeApp/src/desktopTest/.../robot/` y `resources/formatos/` (nuevos), `scripts/probar-todo.sh`, `docs/PRUEBAS.md`.

## 2026-12-19 — Versión 0.5.5: la pausa ya no cierra la reproducción y corrección automática de canciones
**Qué:**
- **Pausa (Android):** el servicio sigue en primer plano 10 minutos después de pausar (el máximo de Media3). Estaba en 0 desde el 2026-10-06 para poder descartar la notificación enseguida; a cambio, ahora puede quedar fija ese tiempo.
- **Corregir automáticamente** (etapa 1, por nombre; apagado de fábrica): una canción por minuto en MusicBrainz. Se activa en la configuración inicial o en Ajustes › Biblioteca, y se deshace en Revisar.
  - Candidatas: las dudosas y las que tienen el artista deducido del nombre del archivo (`Track.artistFromName`, nuevo), que puede estar al revés.
  - Segura = mismo título, artista y tipo de versión, y duración a ±2 s. Se bajó de los ±5 s planeados porque una canción real con el nombre equivocado se aceptaba por 3 s de diferencia.
  - No usa grabaciones de discos en vivo (si el nombre no lo dice) ni el álbum, el año o la portada de un recopilatorio.
  - Nunca escribe en el archivo, conserva lo que puso el usuario y solo baja la portada si la canción no tiene.
  - Si MusicBrainz está saturado (503, frecuente), reintenta al minuto; tras 3 fallos seguidos, cada 10.
- **Letra plana de respaldo:** si LRCLIB no tiene la letra, se busca en lyrics.ovh (gratis, sin clave; solo título y artista). Toda letra sin sincronizar se ve ahora con la tipografía grande del tema (antes, texto pequeño), con A− / A+ y deslizando.
  - Si el servicio no responde, no se guarda como "no encontrada". Las "no encontradas" de antes se vuelven a buscar.
  - Una canción que suena sin letra la busca en cuanto se corrige sola.
- El User-Agent lleva la versión real de Aurora.

**Por qué:** sin primer plano, Android puede cerrar Aurora a los pocos segundos de pausar. La corrección a mano era una por una.

**Archivos:** `PlaybackService.kt`, `domain/AutoFix.kt` y `data/AutoFixRepository.kt` (nuevos), `AppState.kt`, `MetadataRepository.kt`, `EditsRepository.kt`, `LibraryRepository.kt`, `LibraryCache.kt`, `Models.kt`, `Prefs.kt`, `AndroidPlatform.kt`, `DesktopMediaSource.kt`, `Onboarding.kt`, `SettingsScreen.kt`, `Dialogs.kt`, `LyricsRepository.kt`, `LyricsScreen.kt`, `NowPlaying.kt`, `web/privacidad.html`, `docs/MANUAL.md`.
**Pruebas:** `desktopTest` pasa (189; `MobileGesturesTest.indexJumpsWhileDragging` falló una vez, al correr junto con el APK, y pasó en las 3 repeticiones) y `assembleRelease` compila. Contra MusicBrainz, con 64 canciones reales del PC tratadas como si no tuvieran etiquetas: 37 corregidas, 27 por revisar y ninguna con título o artista equivocado.
**Pendiente:** probar en el A35 la pausa (1, 5, 9 y 11 minutos con la pantalla apagada) y la corrección automática; publicar la Release. Etapa 2 (reconocer por sonido): ver `docs/PENDIENTES.md`.

## 2026-12-18 — Versión 0.5.4: Aurora ya no pide acceso a fotos y videos cada vez que se abre (reporte de un Xiaomi 14C)
**Qué:**
- Se declara `READ_MEDIA_VISUAL_USER_SELECTED` (Android 14+): Aurora reconoce el "acceso limitado" y no vuelve a preguntar.
- Cada permiso se pregunta una sola vez, también si se responde "No permitir" (ajuste `permisos_preguntados`). Si el diálogo se interrumpe sin respuesta, se pregunta la próxima vez.

**Por qué:** con "acceso limitado", Android retira `READ_MEDIA_VIDEO` al cerrar la app si no se declara el otro permiso. Aurora lo veía como faltante y lo pedía en cada apertura. No parece exclusivo de Xiaomi: aplica a Android 14+. Las carpetas elegidas se leen igual sin ese permiso.

**Archivos:** `MainActivity.kt`, `AndroidManifest.xml`, `gradle.properties`, `ARQUITECTURA.md`.
**Pruebas:** `desktopTest` pasa (171) y `assembleRelease` compila.
**Pendiente:** probar en un teléfono con Android 14+ (acceso limitado, permitir todo y no permitir) y confirmar en el Xiaomi 14C; publicar la Release.

## 2026-12-15 — Instalador de Windows de la 0.5.3 publicado
**Qué:** `Aurora-0.5.3.exe` (106 MB, con VLC adentro) compilado en Windows y subido a la Release v0.5.3, que ya tiene los cuatro archivos: APK, .deb, AppImage y .exe. `LEEME.md` enlaza a la 0.5.3 y el APK de `AURORA-APP/` pasa a ser el de esa versión.
**Pruebas:** las de escritorio pasan en Windows y la versión portable abre bien.
**Archivos:** `AURORA-APP/LEEME.md`, `AURORA-APP/Aurora-0.5.3-android.apk`, `docs/CONTINUAR.md`.
**Pendiente:** probar en Windows el instalador, la actualización desde la 0.5.2 y las novedades.

## 2026-12-14 — Tema Aurora Glass (cristal líquido); se quita Sereno
**Qué:**
- **Aurora Glass:** tema oscuro de cristal líquido.
  - Fondo azul noche (`#0B1220`) con cintas de luz en diagonal (blanco, celeste, ultramar e iris, del degradado "Ribbon Field"). Las cintas ondulan solo mientras suena la música y quedan quietas con "Reducir movimiento". Se dibujan en una imagen de 128×72 que se renueva hasta 24 veces por segundo.
  - Encima del fondo, una capa oscura para que el texto se lea.
  - Énfasis `#C4DEFF` y texto secundario blanco al 80 %: pasan el contraste AA sobre todas las bandas.
  - Letra: Manrope para títulos e Inter para el texto.
- **Cristal** (`components/Glass.kt`, Haze 2.2.0): receta de Pandora (relleno blanco al 8 %, brillo de 1 dp arriba, borde blanco al 16 % y sombra).
  - Las tarjetas y chips van sin desenfoque en vivo, por rendimiento.
  - Desenfocan el fondo y el contenido: el bloque de mini reproductor y pestañas (un solo panel), hojas y diálogos, el panel del reproductor y, en escritorio, el lateral, el panel derecho y la barra de reproducción.
  - En Android 11 o menos, relleno opaco.
  - Los demás temas no cambian: se comprobó con capturas de Alba y Aurora antes y después.
- **Sereno eliminado** (se parecía demasiado a Alba). Quien lo tenía abre en Alba. También se cambió en el widget, la web, el README, el manual y la arquitectura. Siguen siendo 16 temas.

**Cómo se hizo:**
- El diseño y el plan son de Claude.
- Antigravity hizo el tema, el fondo y el retiro de Sereno.
- Claude corrigió las cintas: usó las posiciones del degradado original, porque se veían como un degradado liso, y ajustó el contraste.
- El cristal en toda la interfaz lo hizo Claude: Antigravity se quedó sin cuota (se renueva en unos 7 días).

**Archivos:** `theme/AppTheme.kt`, `theme/Themes.kt`, `components/Backdrop.kt`, `components/Glass.kt` (nuevo, con sus versiones por plataforma), `components/Controls.kt`, `components/Rows.kt`, `components/Dialogs.kt`, `MobileApp.kt`, `desktop/DesktopApp.kt`, `desktop/Chrome.kt`, `screens/PlayerScreen.kt`, `screens/LibraryScreen.kt`, `screens/PlaylistSelector.kt`, `screens/SettingsScreen.kt`, `widget/WidgetTheme.kt`, `ThemesTest.kt`, `web/index.html` y la documentación.
**Pendiente:**
- probar en el A35;
- medir el consumo con `scripts/medir-android.sh cpu`, comparado con el tema Aurora;
- iOS no compila desde antes por usos de `replaceAll` y `merge` de Java; no tiene que ver con este cambio.

## 2026-12-14 — La onda de la barra de progreso sigue el BPM de la canción
**Qué:** la onda de la parte escuchada (reproductor del celular) avanza al tempo de la canción: una ola cada 2 pulsos. El BPM se lleva al rango 70–140 (el análisis a veces da el doble o la mitad del real). Sin BPM sigue como antes, una ola cada 1.6 s. La fase se acumula y la velocidad cambia suave (600 ms), así la onda no salta al cambiar de canción. El BPM sale de la biblioteca y se actualiza a medida que se analiza el tempo.
**Cómo se hizo:** lo hizo Antigravity (agy) en un worktree y Claude lo revisó sin cambios.
**Archivos:** `components/Controls.kt` (`waveCyclesPerSecond`, `ProgressBar(bpm)`), `screens/PlayerScreen.kt`, `WaveCyclesTest.kt` (nuevo), `WaveProgressTest.kt`.

## 2026-12-14 — Versión 0.5.3: eliminar archivos, velocidad del video y doble toque (experimento con agentes)
**Qué:**
- **Eliminar del dispositivo** al final del menú ⋯ de canciones y videos, con confirmación. En Android borra con SAF (solo en carpetas con permiso de escritura) y en el PC manda el archivo a la papelera. También borra el `.lrc` de al lado y quita la pista de la biblioteca guardada, las listas, Me gusta y la cola. Si estaba sonando, pasa a la siguiente.
- **Velocidad del video:** botón "1x" (1 → 1.25 → 1.5 → 2) en el cuadro de video y en pantalla completa. Solo aparece con video. Al sonar una canción vuelve a 1x. Media3 usa `setPlaybackSpeed` y VLC usa `setRate`, que se vuelve a aplicar con cada archivo.
- **Doble toque** a la izquierda o a la derecha para saltar ±10 s, ahora también en el cuadro de video normal (celular y PC). El aviso "±10 s" se comparte (`SkipBadge`).
**Cómo se hizo:** experimento con agentes externos, cada uno en su git worktree:
- Codex hizo la lógica de borrado y la parte de video.
- Antigravity hizo la opción del menú y la confirmación.
- Cursor no se pudo usar: aquí `cursor-agent` es Grok y no tenía sesión.

Claude revisó y corrigió: la prueba de biblioteca de Codex, imports que Codex borró y se usaban, el área táctil del botón de velocidad y el botón visible sin video.
**Archivos:** `Platform.kt`, `AndroidPlatform.kt`, `DesktopMediaSource.kt`, `LibraryRepository.kt`, `AppState.kt`, `Dialogs.kt`, `Video.kt`, `FullscreenVideo.kt`, `MediaEngine.kt`, `PlayerController.kt`, `DefaultPlayerController.kt`, `Media3Engine.kt`, `VlcEngine.kt`. Pruebas: `LibraryRemoveTrackTest`, `ContextMenuTest` (con capturas usando `AURORA_SHOTS`), `VideoSpeedTest` y `DefaultPlayerControllerTest`.
**Pendiente:** probar en el A35: borrar un audio y un video de prueba, las velocidades y el doble toque.

## 2026-12-03 — Versión 0.5.2 publicada: Linux, Android y paquete para compilar en Windows
**Qué:** `aurora.version=0.5.2`, `versionCode=6`. AppImage, .deb y APK en `AURORA-APP/`; el AppImage quedó como la Aurora de este PC. `dist/Aurora-0.5.2-codigo-windows.zip` trae el código para armar el .exe en Windows con `build-windows.bat`.
**Pruebas:** el código del paquete compila desde cero sin SDK de Android (en Linux). Enlace y huella de VLC 3.0.24 vigentes.
**Pendiente:** armar el .exe en Windows y subirlo a la Release.

## 2026-12-03 — Fase 2 del celular (etapa 5 de 5)
**Qué:**
- **Biblioteca:** ordenar, cuadrícula, aleatorio y reproducir en una fila. Los videos quedan solo en su pestaña.
- **Índice A–Z:** se desliza el dedo, con la letra en grande y zona táctil de 28 dp.
- **Reproductor:** bajar para cerrar, deslizar la portada para cambiar de canción y controles abajo, cerca del pulgar. Los botones siguen.
- **Buscar:** búsquedas recientes (solo en el equipo, se pueden borrar), artistas y géneros.
**Archivos:** `components/Gestures.kt` (nuevo), `LibraryScreen.kt`, `PlayerScreen.kt`, `SearchScreen.kt`, `MobileApp.kt`, `AppState.kt`, `MobileGesturesTest.kt` (nuevo).
**Actualizaciones (revisado):** el AppImage de Linux se actualiza solo (probado con la descarga real de la 0.5.0). La próxima versión debe llamarse **0.5.2 o más**: las de prueba ya dicen 0.5.1 y no la verían como nueva. No hay instalador .exe publicado.
**Pendiente:** probar las 5 etapas en el A35 (no estaba conectado).

## 2026-12-03 — Cuatro temas nuevos: Alba, Sereno, Lima y Boreal (etapa 4 de 5)
**Qué:** 16 temas en total, con las paletas que eligió el usuario. Alba y Sereno (claros) llevan una curva de luz; Lima y Boreal (oscuros), un degradado vertical. Fondos fijos: no gastan al redibujar. También en widgets, selector de temas, web y manual.
**Cómo:** los colores del fondo están en `AppTheme.backdropColors`; `ThemesTest` exige 4,5:1 de contraste sobre cada uno, también en tarjetas y lateral. Sin fuentes nuevas.
**Archivos:** `theme/AppTheme.kt`, `theme/Themes.kt`, `components/Backdrop.kt` (`LightCurve`), `components/Controls.kt`, `components/Cover.kt`, `SettingsScreen.kt`, `WidgetTheme.kt`, `ThemesTest.kt`, `web/index.html`, `README.md` y docs.
**Pendiente:** probar en el A35, también los widgets (no estaba conectado).

## 2026-12-03 — Tempo (BPM) correcto y guardado (etapa 3 de 5)
**Qué:**
- **Corregir datos** busca también el tempo en AcousticBrainz (gratis, sin clave, datos CC0) y lo guarda; también guarda "no está". Los dobles se corrigen según el género (192 → 96 en reggaetón).
- **Editar datos** tiene un campo BPM.
- **Cálculo propio** (`domain/Tempo.kt`): con 113 canciones que traen su BPM acierta 94; antes, 81. Los tempos guardados se recalculan una vez (archivo `tempos2`).
- **Android** lee el BPM que traen los MP3 (`readId3Bpm`).
**Por qué no Deezer (estaba en el plan):** sus condiciones prohíben guardar copias de sus datos. AcousticBrainz dejó de recibir canciones en 2022: las más nuevas usan el cálculo propio.
**Privacidad:** `web/privacidad.html`, `web/terminos.html` y `docs/MANUAL.md` ya mencionan AcousticBrainz y la consulta de género por artista (etapa 2). Publicar la web junto con la versión.
**Archivos:** `data/TempoRepository.kt` (nuevo), `domain/Tempo.kt`, `domain/Models.kt`, `data/EditsRepository.kt`, `data/LibraryRepository.kt`, `data/MetadataRepository.kt`, `AppState.kt`, `components/Dialogs.kt`, `DesktopMediaSource.kt`, `AndroidPlatform.kt`, `TempoRepositoryTest.kt` (nuevo).
**Pendiente:** probar en el A35 (no estaba conectado).

## 2026-12-03 — Base de géneros y mezclas que combinan (etapa 2 de 5)
**Qué:**
- **Catálogo** (`domain/Genres.kt`): más de 400 géneros en 38 familias y qué familias combinan. Va dentro de la app.
- **Género de cada canción:** lo corregido a mano, la etiqueta si es concreta, otras canciones del mismo artista, MusicBrainz (una vez por artista y se guarda; solo se envía el nombre) y, al final, la etiqueta amplia. Interruptor en Ajustes › Biblioteca › "Buscar el género de tus artistas", encendido de fábrica.
- **Mezclas:** "Tu mezcla de hoy" gira cada día alrededor de una familia y solo lleva lo que combina entre sí. "Descubrimientos" igual, y hay una mezcla por familia (Tropical, Boleros…). La de hoy se rehace una vez.
- **Android:** se lee el género de las canciones indexadas por el sistema (antes solo el de las que no lo estaban).
**Por qué:** las recomendaciones juntaban reggaetón con ranchera.
**Pruebas:** todas pasan. Con la biblioteca real, 156 de 157 canciones quedan con género.
**Archivos:** los citados, `data/ArtistGenreRepository.kt` (nuevo), `domain/DailyMix.kt`, `domain/Mixes.kt`, `data/MetadataRepository.kt`, `AppState.kt`, `AndroidPlatform.kt`, `GenresTest.kt` (nuevo).
**Pendiente:** probar en el A35 (no estaba conectado).

## 2026-12-03 — El mini reproductor se quita de verdad (etapa 1 de 5)
**Qué:** deslizar el mini reproductor en pausa cierra la reproducción: vacía la cola, detiene el motor y borra el punto guardado. Sale el aviso "Reproductor cerrado · Deshacer". La × del mini video hace lo mismo en pausa; si está sonando, el sonido sigue en el mini reproductor de audio. Los widgets conservan la última canción y la retoman sin esperar 7 s.
**Por qué:** solo se ocultaba en memoria, así que reaparecía al volver a la app, y con los videos había que deslizar dos veces.
**Archivos:** `AppState.kt` (`dismissMiniPlayers`, `closePip`, `resumePending`), `player/DefaultPlayerController.kt` (`close`), `MiniPlayers.kt`, `MobileApp.kt`, `widget/WidgetUi.kt`, `DismissPlayerTest.kt` (nuevo).
**Pendiente:** probar en el A35 (no estaba conectado). Siguen: 2 géneros y recomendaciones, 3 tempo, 4 temas nuevos, 5 fase 2 del celular.

## 2026-12-03 — Versión 0.5.1 (de prueba, sin publicar)
**Qué:** `aurora.version` 0.5.1 y `aurora.versionCode` 5. AppImage y .deb en `AURORA-APP/`; el AppImage quedó en el menú de este PC (antes abría la 0.3.1).
**Por qué:** el usuario quiere probar la fase 1 de la interfaz en el PC.
**Pendiente:** publicarla en GitHub si le gusta (con el APK compilado de nuevo, que ya lleva la versión).

## 2026-12-03 — Mejoras de interfaz, fase 1: correcciones
**Qué:**
- **Búsqueda sin tildes:** "abrazame" encuentra "Abrázame" en todos los buscadores (`String.folded()` en `domain/Library.kt`, también para ordenar).
- **Inicio de escritorio:** "Sigue escuchando" muestra lo que de verdad sonó (sin historial, no aparece) y la tabla de abajo se llama "Añadidas hace poco". Antes las dos mostraban lo añadido. Se quitó "Ver todo", que no hacía nada.
- **Contraste:** colores de Póster, Pétalo, Bruma y Estadio ajustados a 4,5:1 o más, también en los widgets. El círculo de Póster y la línea de Estadio quedan suaves al navegar (tapaban botones y títulos) y siguen intensos en el reproductor.
- **Teclado y lector de pantalla** (`components/Focus.kt`, nuevo): al usar Tab se ve qué elemento está enfocado; "Foco reforzado" lo hace más grueso. El progreso, el volumen y los deslizadores de Ajustes se leen y se cambian con el lector de pantalla y con ← →.
- **Textos cortados:** el título del reproductor se achica en vez de partir palabras; el saludo pasa a dos líneas solo si no cabe en una; botones completos en Detalles (móvil); el índice A–Z ya no se monta sobre los botones con texto grande; la pestaña Info usa la fuente del tema.
**Por qué:** revisión de diseño pedida por el usuario (escritorio y celular).
**Archivos:** los citados, `components/Common.kt`, `Controls.kt`, `Dialogs.kt`, `Backdrop.kt`, `desktop/DesktopViews.kt`, `theme/Themes.kt`, `widget/WidgetTheme.kt`.
**Pendiente:** probar en el A35 (no estaba conectado). Siguen la fase 2 (celular: Biblioteca compacta, gestos del reproductor, Buscar), la 3 (escritorio: Inicio sin repeticiones, tabla, lateral) y la 4 (deshacer, íconos, botones desactivados).

## 2026-12-01 — Versión 0.5.0
**Qué:** `aurora.version` 0.5.0 y `aurora.versionCode` 4. Es la primera versión con actualizaciones automáticas y la marca nueva. APK en `AURORA-APP/Aurora-0.5.0-android.apk`; Release v0.5.0 en GitHub con el APK, el .deb y el AppImage. La web se publica en GitHub Pages al fusionar en `main`.
**Por qué:** el usuario pidió publicar la versión con el ícono nuevo y el actualizador.
**Pendiente:** el .exe (se arma en Windows con `build-windows.bat` y se sube con `gh release upload v0.5.0 AURORA-APP/Aurora-0.5.0.exe --clobber`); instalar en el A35 una vez a mano (desde ahí se actualiza sola).

## 2026-12-01 — Marca nueva y funciones animadas en la web
**Qué:**
- **Marca nueva** (archivos de `~/Downloads/aurora/aurora-marca.zip`): ícono adaptativo de Android (`mipmap-anydpi-v26/ic_launcher.xml`, fondo `#0B1120`, ondas con degradado en `drawable/ic_launcher_frente.xml` y versión monocromática para los íconos temáticos de Android 13), PNG clásicos en cada densidad, ícono de PC (`composeApp/icons/aurora.png` y `.ico`), ícono de la ventana (`composeResources/drawable/aurora_icon.png`), logo de los widgets (`widget_ic_aurora.xml`), imagen por defecto de la notificación y el bloqueo (`AuroraRuntime.defaultArtwork`), y el logo de la barra lateral, la bienvenida y Acerca de (`components.AuroraLogo`).
- **Web:** colores, fuentes (Space Grotesk e Inter) y logos de la marca (`web/img/marca/`, `favicon.ico`). Funciones es ahora una sola caja por función con su dibujo animado; cada una dura 10 s, se desvanece y entra la siguiente. Hay pestañas con barra de progreso, un botón de pausa, y solo corre con la sección a la vista. Las 8 funciones: letra .lrc, corrección de datos, listas con canciones y videos, widgets y bloqueo, ecualizador, solo tus carpetas, mezcla del día y video en ventanita. `#feat=<id>` en la URL abre una.
**Por qué:** pedido del usuario: marca nueva en todas partes y una sección de funciones animada.
**Pruebas:** todas las pruebas de escritorio pasan; APK de release compilado (`aapt2` confirma el ícono adaptativo); chequeo de diseño de la web sin hallazgos en 5 tamaños, salvo el héroe más alto que una pantalla (a propósito). Falta ver el ícono en el A35 (no está conectado).

## 2026-12-01 — Página web para GitHub Pages
**Qué:** página de presentación en `web/` (HTML estático, hecha con la skill design-taste-frontend): héroe con la app dibujada en HTML y la letra sincronizada animada, funciones (letra, videos, ecualizador, widgets), 12 temas, "Tu música, sin internet" con letras que se arman al bajar, cómo está construida (diagrama Kotlin → Compose → Android, Linux, Windows), próximas versiones, descargas y preguntas. Los enlaces de descarga y los tamaños se leen de la última Release de GitHub al abrir la página. Se publica con `.github/workflows/pagina-web.yml` (GitHub Actions → Pages) al subir cambios de `web/` a `main`.
**Por qué:** pedido del usuario: una web profesional para presentar y descargar la app.
**Archivos:** `web/index.html`, `web/img/`, `web/assets/` (kit de la skill, recortado a lo que se usa), `.github/workflows/pagina-web.yml`.
**Pruebas:** chequeo de diseño sin hallazgos a 1440, 1024, 820, 768 y 390; puerta de la skill en PASS (3 excepciones anotadas en `web/.taste-skill/waivers.json`, que no se sube); rendimiento sin fallos (LCP 188 ms en CPU).
**Ajustes del usuario (mismo día):** tarjetas de los 12 temas con su paleta y un teléfono que cambia de tema al tocarlas (colores, fuentes y formas sacados de `Themes.kt`; `#tema=<id>` en la URL abre uno), ecualizador hecho en HTML con 6 ajustes reales que mueven las bandas, sin el fondo azul en los paneles, la ventana de la app completa en el héroe y Novedades sin el marco que se montaba sobre la línea de versiones. Después: la app de escritorio recreada entera en HTML (barra lateral, Inicio, Reproduciendo con letra y barra del reproductor, dibujada a 1280×800 y escalada), en Descargas un portátil y un Galaxy S24 Ultra con la app de PC y la del celular, y paneles de Funciones transparentes.
**Pendiente:** activar Pages en el repositorio (el flujo lo intenta solo con `enablement: true`); subir el .exe de la 0.4.0 para que el botón de Windows baje el instalador y no la página de versiones. Las capturas usan solo la biblioteca de ejemplo (sin portadas de artistas reales).

## 2026-12-01 — Actualizaciones automáticas (fase 1)
**Qué:**
- `data/UpdateRepository.kt` (nuevo): pide la última Release a la API de GitHub, compara versiones (`compareVersions`, las de prueba "-beta" van antes), limpia las notas de Markdown y recuerda la última búsqueda, el modo y la versión omitida. Busca cada 30 días (`CHECK_EVERY_MS`); si falla la conexión, lo intenta la próxima vez que se abra.
- `Updates.kt` (nuevo): estado de la actualización (buscar, disponible, descargando con progreso, lista, instalada, error) y los tres modos de Ajustes › Acerca de › Actualizaciones: "Avisarme" (por defecto), "Descargar e instalar" (la descarga sola y la instala cuando no suena nada) y "Nunca". La búsqueda automática espera 8 s tras abrir la app y solo corre con la interfaz a la vista (no desde el servicio ni los widgets). Al abrir una versión nueva por primera vez avisa "Aurora se actualizó a la versión X" y borra la descarga.
- Ventana "Aurora X ya está aquí" (`AppDialog.Update`) con novedades, progreso y botones Omitir esta versión, Más tarde y Actualizar.
- **Android** (`platform/AndroidUpdater.kt`): baja el APK al caché, revisa que sea Aurora y más nuevo, y lo instala con `PackageInstaller` encima de la versión instalada (se conservan datos). La primera vez Android pide "Instalar apps desconocidas" (botón "Dar permiso") y confirmar; desde Android 12 las siguientes pueden ser sin preguntar (`setRequireUserAction` + `UPDATE_PACKAGES_WITHOUT_USER_ACTION`). `UpdateInstallReceiver` abre la confirmación del sistema si hace falta. Permisos nuevos: `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`.
- **Escritorio** (`platform/DesktopUpdater.kt`): Windows baja el .exe, lo abre y cierra Aurora; Linux con AppImage reemplaza el archivo en su sitio y ofrece "Reiniciar ahora"; .deb y `gradlew run` abren la página de la versión.
- "Código fuente" y "Reportar un problema" de Acerca de ya abren el repositorio y los reportes (`PlatformServices.openUrl`).
**Por qué:** pedido del usuario: que no haya que bajar el APK nuevo y borrar el viejo a mano; que la app avise o se actualice sola.
**Archivos:** los de arriba, `platform/Platform.kt`, `AppState.kt`, `App.kt`, `components/Dialogs.kt`, `screens/SettingsScreen.kt`, `AndroidPlatform.kt`, `DesktopPlatform.kt`, `AndroidManifest.xml`; pruebas en `commonTest/data/UpdateRepositoryTest.kt`.
**Pruebas:** todas las pruebas de escritorio pasan (5 nuevas). Capturas de la ventana en escritorio y móvil con la respuesta real de GitHub (prueba temporal, borrada). Se encontró y arregló que "Buscar ahora" no hacía nada en los primeros 8 s. APK de release compilado.
**Pendiente:** probar en el A35 (no estaba conectado). Solo funciona desde la versión que la trae: hay que publicarla como 0.5.0 (subir `aurora.version` y `aurora.versionCode`) e instalar esa a mano una vez. El APK se firma con la clave de depuración de este PC: las actualizaciones solo se instalan si todas las versiones salen de aquí. El .exe y el AppImage no se probaron de punta a punta.

## 2026-11-14 — El selector de listas muestra toda la biblioteca
**Qué:** sin texto de búsqueda, el selector (crear lista o "Añadir canciones") mostraba solo 20 "Añadidas hace poco" y 20 "Más escuchadas". Ahora muestra todo lo del filtro, de la A a la Z y con el total: Todo (canciones y videos), Canciones (solo audio) y Videos (solo video). "Seleccionar todo lo visible" marca esa lista completa. Se quitó el parámetro `plays`, que ya no se usaba.
**Por qué:** reporte del usuario: al crear una lista no se podían elegir todas las canciones.
**Archivos:** `screens/PlaylistSelector.kt`, `MobileApp.kt`.
**Pruebas:** 135 pruebas pasan. En el A35: Todo muestra 525 elementos, Canciones 524 y Videos 1.

## 2026-11-14 — Mini reproductor con canción anterior y siguiente
**Qué:** el mini reproductor del móvil tiene botones ⏮ y ⏭ (40 dp) a los lados de reproducir/pausa (`MiniPlayer(onPrevious, onNext)`, conectados a `player.previous`/`player.next`). Deslizar sigue siendo para quitarlo en pausa.
**Por qué:** pedido del usuario: cambiar de canción sin abrir el reproductor.
**Archivos:** `components/Rows.kt`, `MobileApp.kt`.
**Pruebas:** 135 pruebas pasan. En el A35: ⏭ pasa de "Bones" a "En cambio no" y ⏮ vuelve a "Bones".

## 2026-11-14 — La música aparece al instante al abrir la app
**Qué:**
- **Biblioteca guardada** (`data/LibraryCache.kt`, nuevo):
  - al terminar cada escaneo completo, la lista se guarda en el `BlobStore` (clave `biblioteca`, JSON con versión de formato y carpetas);
  - `LibraryRepository` la lee al crearse y la muestra desde el primer cuadro (`LibraryState.fromCache`);
  - el escaneo de arranque (`startupScan`) es callado (sin "Buscando tu música…") y solo cambia la lista si algo cambió;
  - no se guardan las letras .lrc interpretadas: llegan con el escaneo;
  - con otras carpetas, o un archivo viejo o dañado, se escanea como antes.
- **`AppState`:**
  - la última canción (mini reproductor) y la mezcla del día salen con la biblioteca guardada, sin esperar al escaneo;
  - al terminar el escaneo, la cola restaurada toma los datos frescos y, si la canción actual ganó letra, se recarga.
- **Android (`MainActivity`):**
  - la interfaz se dibuja al instante (antes esperaba la respuesta del pedido de permisos, aunque ya estuvieran dados);
  - los permisos solo se piden si faltan, y al darlos se vuelve a buscar;
  - nuevo registro `AuroraArranque` y modo `scripts/medir-android.sh musica`.

**Por qué:** el usuario veía un par de segundos en blanco al abrir y la app parecía lenta.

**Resultado:**
- A35 (525 pistas): música en pantalla de ~3,2 s a ~0,11 s;
- interfaz de ~140 a ~60 ms;
- escritorio (157 pistas): de 919 a 43 ms. Detalle en `docs/RENDIMIENTO.md`.

**Archivos:** `data/{LibraryCache,LibraryRepository}.kt`, `AppState.kt`, `androidApp/.../MainActivity.kt`, `scripts/medir-android.sh`, pruebas `commonTest/data/LibraryCacheTest.kt` y `desktopTest/data/LibraryStartupTest.kt`.

**Pruebas:**
- 135 pruebas pasan.
- En el A35, a medio segundo de abrir ya se ven Inicio, la mezcla y el mini reproductor con la última canción ("Bones", tras cerrar la app a la fuerza).

## 2026-11-14 — Versión 0.4, fase 6: versión 0.4.0, medición final y documentación
**Qué:**
- **Versión 0.4.0 con una sola fuente:** `gradle.properties` (`aurora.version=0.4.0`, `aurora.versionCode=3`).
  - De ahí salen `packageVersion` y el .exe (`composeApp/build.gradle.kts`) y `versionName`/`versionCode` de Android.
  - Ajustes › Acerca de lee `APP_VERSION`, que genera la tarea `generateAppVersion`. Antes decía "Versión 0.3" en un lugar y "v0.3.1" en otro.
  - `scripts/linux/dentro.sh` lee la versión de `gradle.properties`.
- **Medición final** (`docs/RENDIMIENTO.md`), en el A35:
  - Inicio sonando: 82 % → 13 % de un núcleo;
  - reproductor sonando: 93 % → 30 %;
  - arranque: 448 → 348 ms.

  En escritorio hay poca diferencia (3 corridas, con ruido).
- **Documentación:**
  - `docs/MANUAL.md`: secciones del celular con Listas y el engranaje, videos de lista a pantalla completa, un solo mini reproductor, deslizar en pausa y video en segundo plano;
  - `docs/GUIA-RAPIDA.md`, `docs/CONTINUAR.md` (estado de la 0.4) y `AURORA-APP/LEEME.md` (enlaces a v0.4.0).
- **APK:** `AURORA-APP/Aurora-0.4.0-android.apk` reemplaza al de la 0.3.1.

**Pendiente:**
- ~~El .deb y el AppImage 0.4.0~~: hechos más tarde ese día, con el arranque rápido incluido (`AURORA-APP/aurora_0.4.0_amd64.deb`, `Aurora-0.4.0-x86_64.AppImage`).
- El .exe se arma en Windows (`build-windows.bat`).
- Fusionar `v0.4` en `main` y publicar la Release v0.4.0.

## 2026-11-14 — "Elegir carpeta de videos" abría la página de temas (reporte de un Xiaomi)
**Qué:** en el móvil, Ajustes guarda dos datos: la subpágina abierta (`open`) y la última sección visitada (`section`). La subpágina dibujaba siempre `section`. "Elegir carpeta de videos" (Videos sin carpeta) pedía Biblioteca cambiando solo `open`: si antes se había entrado en Apariencia, se abría la página de temas, sin el botón para añadir carpeta. Ahora `content` recibe la sección que debe dibujar (`open` en el móvil, `section` en escritorio) y la petición también fija `section`.
**Por qué:** reporte de un amigo del usuario con un Xiaomi. No depende del teléfono: pasa en cualquiera que haya visitado otra sección de Ajustes.
**Archivos:** `screens/SettingsScreen.kt`.
**Pruebas:** escena temporal a 400 dp (Ajustes › Apariencia › Atrás › cerrar › Videos vacío › "Elegir carpeta de videos") → abre Biblioteca con "Carpetas de videos". La prueba temporal se retiró. 131 pruebas pasan.

## 2026-11-14 — Versión 0.4, fase 5: video en segundo plano con la ventanita del sistema (Android)
**Qué:**
- **Imagen en imagen (PiP) del sistema, como YouTube:** al salir de la app con un video **sonando** (botón o gesto de Inicio, o Atrás en Inicio), el video sigue en una ventanita.
  - Con el video en pausa, o con una canción, la app se va normal y la música sigue.
  - Android 12+ entra solo (`setAutoEnterEnabled`, que se actualiza según el estado); en Android 8 a 11 se entra desde `onUserLeaveHint`.
  - La ventanita tiene la proporción del video y un botón propio de reproducir/pausa (`RemoteAction` → receptor `PIP_TOGGLE`, no exportado).
- **Cerrar la ventanita con su ×** pausa el video. Ampliarla vuelve a la app tal como estaba (pestaña, posición, mini video).
- **En la ventanita la interfaz muestra solo el video** (`AppState.inSystemPip`, capa negra encima de todo en `MobileApp`). El fondo no se anima.
- **Batería:** si la app pasa a segundo plano sin ventanita con un video sonando, se apaga la imagen (`VideoOutput.setEnabled(false)`) y solo se decodifica el audio. Al volver, se enciende.
- **Manifiesto:** `supportsPictureInPicture` y `resizeableActivity`. `configChanges` ya tenía `screenSize|smallestScreenSize|screenLayout|orientation`, así que la actividad no se recrea al entrar o salir.

**Por qué:** pedido del usuario: seguir viendo el video al salir de la app, solo si no está en pausa.

**Archivos:** `androidApp/.../MainActivity.kt`, `androidApp/src/main/AndroidManifest.xml`, `AppState.kt`, `MobileApp.kt`.

**Pruebas:** 131 pruebas pasan. En el A35 (Android 16), con el APK de release:
- video sonando + Inicio → ventanita con solo el video;
- su botón pausa y reanuda;
- × con el video sonando → queda en pausa;
- volver a la app conserva la pantalla;
- video en pausa + Inicio → sin ventanita;
- canción sonando + Inicio → sin ventanita y la música sigue;
- Atrás hasta salir con el video sonando → ventanita.

**Pendiente:** probar el ahorro de batería con la pantalla apagada (hay que bloquear el teléfono) y en Android 8 a 11.

## 2026-11-14 — Versión 0.4, fase 4: videos de una lista a pantalla completa y un solo mini reproductor
**Qué:**
- **Video de una lista → pantalla completa real** (barras ocultas y horizontal si el video lo es):
  - al tocarlo en una lista (`AppState.fullscreenRequests`);
  - cuando le toca dentro de la lista (canción → video y video → video), salvo que se haya elegido "Canción" o "Solo audio".
  - `MobileApp` abre la vista de video y luego la pantalla completa en cuanto conoce el tamaño del video (hasta 2,5 s). Si el tamaño cambia estando en pantalla completa, vuelve a decidir el giro.
  - Atrás sale a la vista de video con "A continuación en «lista»".
- **Un solo mini reproductor** (`MiniPlayers.kt`, función pura `miniPlayers` y `MiniPlayersTest`):
  - con un video que se ve, solo el mini video flotante;
  - con una canción, solo el mini reproductor de audio;
  - si el mini video se cierra con × o el video está en "Solo audio", vuelve el de audio.
- **Deslizar:** `dismissMiniPlayers()` devuelve si se pudo. Si empezó a sonar a mitad del gesto, la tarjeta vuelve a su sitio en lugar de quedar fuera de la pantalla.
- **Bug corregido (introducido en la fase 1):** al terminar una canción y empezar un video más corto, la cola se detenía y el video quedaba en negro en 0:00. Había dos causas:
  - `Media3Engine` avisaba la posición también al cargar la pista siguiente. `currentPosition` aún era la de la canción (3:54) y, con la duración del video (1:46), parecía su final. Ahora solo la avisa en una pausa real (`!playWhenReady && STATE_READY`).
  - `DefaultPlayerController` ignora, durante 2 s al empezar cada pista, las posiciones lejos del inicio (igual que tras un salto). Además, cada pista tiene un número (`generation`) y los avisos de fin de una pista anterior ya no cuentan.
  - Pruebas `twoEndNoticesAdvanceOnlyOnce` y `stalePositionOfThePreviousTrackIsIgnored` (la primera falla sin el arreglo).

**Por qué:** pedido del usuario. Los videos de una lista deben verse a pantalla completa, y no debe haber dos mini reproductores a la vez.

**Archivos:** `MobileApp.kt`, `AppState.kt`, `MiniPlayers.kt` (nuevo), `components/{Rows,Video}.kt`, `player/DefaultPlayerController.kt`, `androidMain/player/Media3Engine.kt`, `commonTest/MiniPlayersTest.kt` (nuevo), `commonTest/player/DefaultPlayerControllerTest.kt`.

**Pruebas:** 131 pruebas pasan. En el A35, con el APK de release y "Lista test" (una canción y un video):
- tocar el video → pantalla completa en horizontal, y Atrás → vista de video con «A continuación en «Lista test»»;
- canción adelantada al final → empieza el video a pantalla completa en horizontal, sonando;
- con la canción, solo el mini de audio; con el video, solo el mini video;
- deslizar con el video sonando no lo mueve, y en pausa se quitan los dos.

## 2026-11-14 — Versión 0.4, fase 3: Ajustes arriba y pestaña "Listas"
**Qué:**
- **Pestañas del móvil:** Inicio, Biblioteca, Videos, Buscar y **Listas** (`Tab.Playlists`, ícono nuevo `AuroraIcon.Playlist`). Ajustes ya no está abajo.
- **Ajustes:**
  - engranaje arriba a la derecha en las cinco pestañas (`SettingsButton` y `TabHeader` en `components/Common.kt`);
  - se abre como pantalla encima (`Overlay.Settings` en `MobileApp.kt`), con flecha y Atrás que vuelven a la pestaña donde estabas;
  - "Elegir carpeta de videos" abre Ajustes › Biblioteca igual que antes.
- **Pestaña Listas** (`screens/PlaylistsScreen.kt`, nueva):
  - cuadrícula de 2 columnas con "+ Crear lista", tus listas, la mezcla del día y las mezclas automáticas;
  - resumen "N listas tuyas y M automáticas";
  - pulsación larga en una lista propia → Renombrar / Eliminar;
  - reutiliza `CreatePlaylistCard` y `PlaylistCard` de Inicio, ahora con tamaño configurable.
- **Navegación entre Inicio y Biblioteca:**
  - "Ver todas" de Inicio abre la pestaña Listas;
  - la categoría Listas de Biblioteca se quitó (estaba repetida), igual que su petición de una sola vez (`requestLibraryPlaylists`);
  - el botón "+" de Biblioteca deja su lugar al engranaje (crear listas está en la pestaña Listas).
- **Cabeceras:** los títulos de pestaña van alineados a la izquierda (`FitText(alignment = …)`).
- **Atrás con una pestaña guardada que ya no existe** ("Settings" de la 0.3): vuelve a Inicio en lugar de fallar.
- El escritorio no cambia (Ajustes sigue en su lateral; Buscar sin engranaje).

**Por qué:** pedido del usuario. Ajustes se usa poco y ocupaba un lugar en la barra; las listas se usan a diario.

**Archivos:** `MobileApp.kt`, `AppState.kt`, `components/{Rows,Common,Icons}.kt`, `screens/{Home,Library,Videos,Search,Playlists}Screen.kt`.

**Pruebas:**
- 122 pruebas pasan.
- Capturas temporales a 400 dp en el tema Aurora: Inicio con el engranaje, Listas, Ajustes desde Listas y Atrás, Biblioteca, Videos y Buscar. La prueba temporal se retiró.
- APK de release instalado en el A35. El teléfono estaba bloqueado, así que falta mirarlo en él.

**Nota:** `OnboardingFlowTest.keyboardWalksTheStepsAndFinishes` falló una vez con un error interno de Compose ("LayoutNode not found in RectList"). Pasó 3 veces sola y en la corrida completa siguiente: es intermitente.

## 2026-11-14 — Versión 0.4, fase 2: menos redibujo (batería)
**Qué:**
- **`Backdrop.kt`:**
  - el reloj de animación solo corre en los temas cuyo fondo se mueve (`AnimatedBackdrops`);
  - el fondo se dibuja en su propia capa, detrás del contenido.
- **Posición fuera del estado:**
  - `App.kt` pasa a las pantallas un estado "lento", sin cambios de posición (`distinctUntilChanged`);
  - la posición va en `LocalPositionMs` (`components/FramePacing.kt`), con `currentPositionSec()` y `rememberProgress()`;
  - `ProgressBar`, `PositionText()`, `RemainingText()`, `MiniPlayer`, `PipVideo`, `VideoProgress`/`VideoTime`, `FullscreenProgress`, la cinta de Casete (`Hero(progress = () -> Float)`) y `rememberSmoothPositionMs` la leen por su cuenta, casi siempre al dibujar.
- **Barra de progreso:** siempre con `animatePacedFloat` (antes `animateFloatAsState`, que en Android y Linux iba a la frecuencia de la pantalla).
- **Capas propias** (`graphicsLayer`) en las piezas que cambian seguido.
- **Android:** `animationFrameIntervalMs = 33` (~30 fps, como en escritorio).
- Nuevo `PlaybackState.totalSec`.

**Por qué:** la línea base mostró que, mientras sonaba algo, la app gastaba 77–93 % de un núcleo en el A35, redibujando a 60–120 fps aunque no cambiara nada.

**Resultado** (detalle en `docs/RENDIMIENTO.md`):

| Pantalla (sonando) | Antes | Después |
|---|---|---|
| A35 · Inicio | 82 % | 19 % |
| A35 · Reproductor | 93 % | 57 % |
| A35 · Mini video | 92 % | 72 % |
| Escritorio · Inicio | 23,7 % | 19,8 % |

**Archivos:** `App.kt`, `MobileApp.kt`, `player/PlayerController.kt`, `components/{FramePacing,Backdrop,Controls,Rows,Video,FullscreenVideo,Cover}.kt`, `screens/{Player,Lyrics}Screen.kt`, `desktop/{Chrome,NowPlaying}.kt`, `androidApp/.../MainActivity.kt`, `desktopTest/WaveProgressTest.kt`.

**Pruebas:** 122 pruebas pasan. En el A35, con el APK de release: Inicio, reproductor, vista de video y mini video; las barras y los tiempos avanzan bien.

## 2026-11-14 — Versión 0.4, fase 1: arreglos de la revisión
**Qué:**
- **Videos:** el buscador cerraba el teclado con la primera letra (estaba dentro de `key(searching)` y se recreaba). Ahora la cabecera (título, buscador y contador) queda fija fuera de la lista, con `imePadding`. El estado vacío usa el ícono de video (`EmptyState(icon = …)`).
- **Selector de listas (`PlaylistSelector.kt`):**
  - el fondo recibe los toques (antes llegaban al mini reproductor y a las pestañas de debajo);
  - los chips Todo, Canciones y Videos también filtran "Añadidas hace poco" y "Más escuchadas";
  - "Más escuchadas" lee las reproducciones una vez por pista y deja fuera lo que nunca sonó;
  - `imePadding` en el contenido.
- **"Añadir canciones" a una lista:** abre con lo que ya está marcado y guarda los cambios con `AppState.syncPlaylist`: añade lo nuevo y quita lo desmarcado (aviso "N añadidos / N quitados / Sin cambios"). Lo que la lista guarda pero ya no está en la biblioteca no se cuenta ni se toca.
- **Mini video:**
  - cerrarlo con × ya no se deshace al pausar y reanudar: "cerrado con ×" (`pipClosedFor`) y "quitado al deslizar" (`pipHiddenFor`) van por separado;
  - en escritorio el ratón ya no lo cierra al arrastrar.
- **"A continuación" en el video de una lista** sigue la cola real; con aleatorio, el título lo indica.
- **Mezcla del día:** `MobileApp` recalcula las listas cuando cambia (antes se perdía el contexto de lista con una mezcla nueva).
- **Reproductor:** el selector Canción | Video solo aparece con un video (en una canción mostraba "Sin video" apagado).
- **Listas con videos:**
  - dicen "N elementos" también en su pantalla;
  - el conteo de Inicio usa lo que se puede mostrar;
  - con menos de 4 portadas se usa la primera entera, en lugar de un collage con huecos.
- **Android:**
  - el sondeo de posición de `Media3Engine` (cada 250 ms) solo corre mientras suena;
  - `configChanges` con `smallestScreenSize|uiMode|density` (cambiar a modo oscuro ya no recrea la actividad).

**Por qué:** bugs encontrados en la revisión de la 0.4.

**Descartado:**
- El video en negro al salir de pantalla completa no pasa: comprobado en el A35, gira a horizontal y al salir el video se ve.
- No se cambió la lectura inicial de DataStore (`runBlocking`): la app la necesita antes de dibujar y el archivo es pequeño (arranque en frío de 448 ms).

**Archivos:** `screens/{Videos,PlaylistSelector,Video,Player,Playlist,Home}Screen.kt`, `components/{Common,Video}.kt`, `AppState.kt`, `MobileApp.kt`, `androidMain/player/Media3Engine.kt`, `AndroidManifest.xml`.

**Pruebas:** 122 pruebas pasan. En el A35, con el APK de release:
- escribir "max" en Videos sin que se cierre el teclado;
- × del mini video, pausar y reanudar → sigue cerrado;
- pantalla completa y salir;
- el selector con "2 seleccionadas" correctas;
- un toque en su barra inferior no cambia de pestaña;
- el chip Videos sin búsqueda muestra solo videos.

## 2026-11-14 — Android: los videos de chats ya no entran en la biblioteca
**Qué:** nueva función `isChatVideo` (`domain/FileNames.kt`), con el mismo criterio que `isChatOrVoiceAudio`. Deja fuera los videos con nombre `VID-AAAAMMDD-WA…` y los de carpetas de WhatsApp o Telegram, también cuando están copiados en otra carpeta. `AndroidPlatform.listTree` la aplica a los videos. Prueba `ChatVideoTest`.
**Por qué:** el usuario agregó `Movies`, que tenía 1 video, pero la app mostraba 5. Los otros 4 estaban en la subcarpeta `Movies/WhatsApp` (uno repetido como `(1)`): el escaneo entra en las subcarpetas.
**Pruebas:** en el A35, la pestaña Videos muestra "1 video".
**Pendiente:** las listas que tenían esos videos de WhatsApp ("Lista test") ya no los muestran.

## 2026-11-14 — Versión 0.4, fase 0: línea base de rendimiento
**Qué:** rama `v0.4` con el trabajo del 2026-11-12 en un commit. La maqueta `menu-videos.html` pasa a `files/` y los `.zip` sueltos de la raíz quedan fuera de git. Script nuevo `scripts/medir-android.sh` (arranque, memoria, CPU y cuadros por adb) y `docs/RENDIMIENTO.md` con la línea base.
**Por qué:** la 0.4 debe medir el rendimiento antes y después de cada cambio.
**Resultado:** en el A35 la app gasta 77–93 % de un núcleo mientras suena (Inicio y reproductor), porque redibuja a 60–120 fps aunque no cambie nada. En pausa, 0 %. En escritorio, 18–24 %. Detalle en `docs/RENDIMIENTO.md`.
**Pendiente:** fases 1 a 6 del plan de la 0.4 (bugs, menos redibujo, pestaña Listas y Ajustes arriba, videos de listas a pantalla completa con un solo mini reproductor, PiP del sistema y versión 0.4.0).

## 2026-11-12 — Móvil: deslizar el mini reproductor y videos con contexto de lista
**Qué:**
- **Mini reproductor** (`components/Rows.kt`): se puede deslizar hacia la derecha para cerrarlo, pero solo con la reproducción **en pausa**. Mientras suena audio o video el arrastre horizontal se consume y la tarjeta no se mueve, así que el gesto tampoco abre el reproductor por accidente. Usa `Animatable`.
- **Mini video flotante (PiP)** (`components/Video.kt`): misma regla. Se desliza a la derecha para quitarlo solo en pausa; con el video sonando el gesto se consume sin mover la tarjeta ni abrir la vista de video.
- **En conjunto:** deslizar cualquiera de los dos mini reproductores en pausa oculta **ambos** (`AppState.dismissMiniPlayers`); al reanudar o cambiar de pista vuelven los dos (`revealMiniPlayers`).
- **Videos de una lista:** `AppState.playingPlaylistId` guarda la lista desde la que empezó la cola y `play(...)` acepta una `Playlist?`. La pantalla de video muestra «A continuación en «lista»» con los siguientes elementos de esa lista (canciones y videos), nunca videos sueltos; si el video no viene de una lista sigue mostrando «Más videos».
- **Transición canción → video:** al pasar automáticamente de una canción a un video dentro de una lista, el video se abre maximizado.
- **Minimizar:** cerrar la vista de video de una lista vuelve a esa lista, desplazada hasta el elemento actual, para ver los siguientes; el mini video (PiP) se mantiene cuando corresponde.
- La mezcla del día y las tarjetas de lista pasan su lista al reproducir.

**Por qué:** el mini reproductor no se podía quitar de encima y, al abrir un video de una lista, la pantalla mostraba videos ajenos en lugar de lo que venía en la lista.

**Archivos:** `AppState.kt`, `MobileApp.kt`, `components/{Rows,DailyMixCard,Video}.kt`, `screens/{VideoScreen,PlaylistScreen}.kt`.

**Pruebas:** `./gradlew :composeApp:desktopTest` y `:androidApp:assembleDebug` sin fallos. En el A35 (SM-A356E): deslizar con reproducción activa no cierra ni abre el reproductor, en pausa cierra los dos mini reproductores a la vez (audio y PiP, en ambos sentidos) y al reanudar vuelven ambos; «Lista test» con 4 elementos muestra solo sus siguientes en el video, el cambio canción→video abre el video y Atrás/minimizar vuelve a la lista con el elemento actual a la vista.

## 2026-11-12 — Videos móvil: lista compacta como la referencia
**Qué:** la pestaña Videos deja las tarjetas 16:9 a todo el ancho y pasa a filas compactas: miniatura 16:9 de 128 × 72 dp con su duración, título en hasta dos líneas, artista debajo y botón ⋮ de 36 dp. Se conservan el buscador, el contador, el × y el Atrás que limpia la consulta. `VideoCard` sigue usándose en "Más videos" del reproductor.
**Por qué:** con pocos videos solo se veía uno por pantalla; `menu-videos.html` propone una lista más densa y fácil de recorrer.
**Archivos:** `composeApp/src/commonMain/kotlin/app/aurora/screens/VideosScreen.kt`.
**Pruebas:** `./gradlew :composeApp:desktopTest` sin fallos; APK debug instalado en el A35 y lista revisada en el teléfono (`/tmp/opencode/videos-nuevo-2.png`).
**Pendiente:** valorar el selector Lista / Cuadrícula y el menú Ordenar de la referencia, que no forman parte de este ajuste.

## 2026-11-12 — Móvil: búsqueda con alcance, "Tus listas" y selector de canciones
**Qué:**
- **Búsqueda con alcance** (`screens/SearchScreen.kt`): `SearchScope { ALL, MUSIC_ONLY, VIDEO_ONLY }` y `searchTracks` con alcance opcional. Busca en título, artista, álbum y género; en los buscadores separados mira también el nombre del archivo. Sin alcance (escritorio) el comportamiento es el de antes.
- **Biblioteca:** la lupa ya no cambia a la pestaña Buscar. Abre un campo inline que filtra solo música según la categoría (Canciones, Álbumes, Artistas); si la categoría es Listas o Videos, pasa a Canciones. Los resultados tienen su propia posición de desplazamiento y Atrás limpia la búsqueda antes de salir. El título usa `FitText` para no partirse al 130 %.
- **Videos:** campo "Buscar en tus videos" siempre visible, contador "N resultados" / "N videos" (singular incluido), × para limpiar y Atrás que borra la consulta. Se quitó el engranaje; el estado vacío ofrece "Elegir carpeta de videos", que abre Ajustes › Biblioteca mediante una petición de una sola vez.
- **Pestaña Buscar:** chips Todo / Canciones / Videos, resultados mixtos con miniatura 16:9 y duración en los videos, y mensaje de vacío según el alcance.
- **Inicio:** se quitó la sección "Añadidas hace poco" (la lista automática sigue como tarjeta). Nueva sección "Tus listas" con "Ver todas" (abre Biblioteca › Listas): tarjeta fija "+ Crear lista", luego listas propias, mezcla del día y mezclas automáticas. Carátula de collage (o `MixSwatch`), nombre en una línea, "N canciones" / "N elementos" y menú al mantener pulsada solo en listas propias (Renombrar / Eliminar).
- **Crear o añadir a una lista** (`screens/PlaylistSelector.kt`): el diálogo de nombre pide "Nombre de la lista" con el menor "Lista N" libre y botones Cancelar / Continuar; después se abre un selector a pantalla completa (no es una pestaña). Búsqueda mixta con chips, casillas con rol y descripción "Marcar «título»", selección que se conserva al cambiar de filtro, bloques "Añadidas hace poco" (20) y "Más escuchadas" con la consulta vacía, contador con `liveRegion`, hasta 5 portadas + "+N" (tocar una desmarca), "Seleccionar todo lo visible" (resultados actuales o la unión de los dos bloques), "Limpiar" y "Listo (N)".
- **Confirmaciones y aviso:** Listo sin nada pregunta "¿Crear la lista vacía?"; cerrar con algo marcado pregunta "¿Descartar la lista?". Nada se guarda hasta Listo. Al crear aparece "Lista «X» creada con N elementos" con acción "Abrir"; `Toast` admite ahora una acción opcional y dura 5,2 s (2,2 s sin acción). El mismo selector se reutiliza en "Añadir canciones" dentro de una lista, sin crear nada nuevo.
- **Atrás:** primero cierra el selector (o su confirmación), luego limpia el campo de búsqueda y después navega. Las posiciones de desplazamiento de listas y resultados se conservan.
- **Escritorio intacto:** `DialogHost` sigue creando la lista directamente (sin selector) cuando no recibe el flujo móvil; `SectionTitle` y `Toast` mantienen sus valores por defecto.

**Por qué:** la búsqueda mezclaba música y videos en todos lados, la lupa de Biblioteca cambiaba de pestaña y crear una lista obligaba a añadir canciones de una en una. El flujo nuevo permite elegir todo de una vez y ver el resultado al instante.

**Archivos:** `AppState.kt`, `App.kt`, `MobileApp.kt`, `components/{Common,Controls,Dialogs,Rows}.kt`, `screens/{Home,Library,Playlist,PlaylistSelector,Search,Settings,Videos}Screen.kt` (el selector es nuevo), `commonTest/screens/SearchTracksTest.kt`.

**Pruebas:** `SearchTracksTest` (alcance, archivo y búsqueda vacía), `./gradlew :composeApp:desktopTest` completo y `./gradlew :androidApp:assembleDebug`, sin fallos. Capturas a 130 % de texto en Aurora, Póster, Estadio, Casete y Bruma: chips de Buscar, Inicio con "Tus listas", diálogo de nombre, selector vacío y con selección, aviso con "Abrir" y lista mixta creada. Las pruebas temporales de capturas se retiraron al terminar.

**Pendiente:** probar en un teléfono real con gestos y teclado (ver pasos en la respuesta): foco del campo, Atrás del sistema, pulsación larga en una lista y "Abrir" del aviso.

## 2026-10-08 — El teclado ya no tapa los diálogos en Android; Linux con el arreglo del panel
**Qué:** el contenedor de los diálogos (`components/Dialogs.kt`) lleva `imePadding()`: la hoja inferior ("¿Cómo te llamamos?", nueva lista, renombrar…) sube encima del teclado. Se recompilaron el APK, el .deb y el AppImage 0.3.1 con este cambio y con el del panel Cola/Info/Artista (`e0a8061`).
**Por qué:** con `enableEdgeToEdge()` el `adjustResize` ya no encoge la ventana; la hoja quedaba debajo del teclado y no se veía lo que se escribía.
**Archivos:** `composeApp/src/commonMain/kotlin/app/aurora/components/Dialogs.kt`.

## 2026-10-07 — Mezcla del día, vista de video primero, Inicio sin videos y menos botones repetidos (v0.3.1)
**Qué:**
- **Mezcla del día** (`domain/DailyMix.kt`, `data/DailyMixRepository.kt`, `components/DailyMixCard.kt`):
  - 25 canciones elegidas por afinidad con lo que más se escucha: veces que sonó cada canción con caída por antigüedad (vida media de 30 días) y Me gusta, sumadas por género y por artista.
  - Puntaje = 0,45 género + 0,35 artista + 0,20 novedad; deja fuera lo que sonó hoy y penaliza lo de la mezcla anterior. Como mucho 3 por artista, sin videos y con la fecha como semilla (el mismo día da la misma mezcla).
  - Nombre por géneros: los que tienen al menos el 10 % de las canciones, hasta 3 ("Rock/Pop" con 18 de rock y 3 de pop). Sin géneros (pasa en Android), los artistas que más aparecen.
  - Tarjeta arriba en Inicio (móvil y escritorio) con Reproducir y "¿Te gustó?" Sí / No. Tras 3 canciones de la mezcla aparece el diálogo `AppDialog.DailyMixFeedback`.
  - "Sí" la guarda como lista propia (con la fecha si el nombre ya existe). "No" o sin respuesta: al día siguiente se reemplaza.
- **Vista de video primero:** entrar al reproductor con un video abre la vista de video (móvil: mini reproductor; escritorio: `DesktopNav.openPlayer()` desde la barra, la tecla L y la tarjeta de letra). Elegir "Canción" vale mientras se está en el reproductor: al salir, `videoInBackground` vuelve a `false`. La vista de audio de escritorio muestra también el selector Canción | Video.
- **Inicio sin videos** (móvil y escritorio): sin la sección "Videos musicales" ni el chip "Videos"; los videos quedan en su sección y en Buscar.
- **Escritorio:** sin el engranaje de la barra superior (Ajustes está en el lateral y con Ctrl+,). El botón de panel de la barra de reproducción solo aparece con el panel oculto.
- **Widgets, preventivo para el G84** (sin poder reproducirlo): el progreso no hace fila si hay un dibujo en curso, el tamaño horizontal solo se arma si es distinto, el trabajo con archivos va fuera del hilo principal y cada widget tiene 4 s como máximo. Si dibujar tarda más de 500 ms, el progreso pasa de cada 5 s a cada 15 s. El registro `AuroraWidget` muestra cuánto tarda cada dibujo (en el A35, 277–493 ms).
- Versión 0.3.1 también en Android (`versionName`, `versionCode` 2) y en los paquetes de Linux.
**Archivos:** los de arriba, `AppState.kt`, `MobileApp.kt`, `screens/HomeScreen.kt`, `desktop/DesktopApp.kt`, `desktop/DesktopViews.kt`, `desktop/Chrome.kt`, `desktop/NowPlaying.kt`, `components/Dialogs.kt`, `widget/WidgetUpdater.kt`; pruebas `commonTest/domain/DailyMixTest.kt` y capturas extra en `ReadmeShotsTest` (`AURORA_EXTRA=1`).
**Pruebas:** 116 pruebas pasan. Con la biblioteca real: Inicio con "Tu mezcla de hoy" (Pop/Latin Music/Christian), sin videos ni engranaje; con un video, "Canción" muestra el selector y al volver a entrar abre el video. En el A35: 3 toques seguidos en el widget sin que desaparezca y la tarjeta en Inicio.
**Pendiente:** confirmar el G84 con un registro (`adb logcat -s AuroraWidget` y `/data/anr`).

## 2026-10-07 — Bug conocido: los widgets traban la app en el Moto G84 (sin resolver)
**Qué:** reporte del usuario: en el Moto G84 (Android), si hay un widget de Aurora en la pantalla de inicio, la app se traba y no funciona. Sin widgets funciona.
**Por qué:** aún no se sabe; no se ha reproducido ni hay registro (`adb logcat`) del G84. En el A35 los widgets funcionan tras el arreglo del mismo día ("Widgets: desaparecían…"). Sospechas a revisar: el redibujo de los widgets (`WidgetUpdater.push`, con candado y `NonCancellable`) bloqueando o compitiendo con el hilo principal, la sesión de Glance/WorkManager y la frecuencia de actualización del progreso.
**Archivos:** `widget/WidgetUpdater.kt`, `widget/WidgetUi.kt`, `widget/PlayerWidget.kt`, `widget/BarWidget.kt`, `widget/CoverWidget.kt`.
**Pendiente:** conectar el G84, reproducir con un widget puesto y capturar `adb logcat` y un volcado de hilos (ANR en `/data/anr`). Mientras tanto: quitar los widgets de Aurora de la pantalla de inicio (anotado en el README).

## 2026-10-07 — Windows: menos CPU mientras suena (ritmo estricto de animaciones)
**Qué:** con música sonando la app gastaba ~88 % de un núcleo en la PC del usuario (Ryzen 5 7535HS, pantalla de **165 Hz**); casi todo era redibujar la ventana. Se midió con una prueba nueva (`desktopTest/CpuProbe.kt`: ventana real con Direct3D, VLC en silencio, sin análisis de tempo; `AURORA_FPS` cuenta fotogramas y `AURORA_TRACE` dice qué estados cambian y quién los escribe). Dos causas:
- **Barra de progreso:** `animateFloatAsState(tween(900))` por cada segundo de canción corre casi siempre que suena y va a la frecuencia del monitor, no a los 30 fps de `animationFrameIntervalMs`. Ahora avanza con `animatePacedFloat` (mismo movimiento lineal, al ritmo de `awaitAnimationFrame`) y el valor se lee al dibujar.
- **Animaciones "a 30 fps" desalineadas:** fondo, ecualizador, onda y karaoke esperaban cada una con su propio `delay`. En Windows los temporizadores tienen ~15 ms de precisión: despertaban en momentos distintos y cada una caía en su propio fotograma (116 cambios por segundo). Ahora comparten un único temporizador (`tick` en `FramePacing.kt`).
- Los relojes de animación cambian su estado **dentro** del fotograma (`awaitAnimationFrame { … }`): antes lo hacían al reanudarse, después de dibujar, y pedían un fotograma más.
- **Versión 0.3.1** (`build.gradle.kts` y Ajustes › Acerca de). Un instalador con la misma versión que la instalada no actualiza: Windows Installer lo toma como el mismo producto, intenta repararlo y falla sin avisar (error 1638); la ventana solo desaparece. Cada instalador nuevo necesita una versión mayor.
- Todo se activa con `strictPacing = true`, solo en Windows (`Main.kt`, `configureDesktop()`). En Linux, macOS y Android la barra sigue con `animateFloatAsState` y las esperas no cambian; lo único común es leer el progreso al dibujar y cambiar los relojes dentro del fotograma (se ve igual).
**Archivos:** `commonMain/components/FramePacing.kt`, `components/Controls.kt`, `components/Backdrop.kt`, `screens/LyricsScreen.kt`, `desktopMain/Main.kt`, `desktopTest/CpuProbe.kt` (nuevo).
**Pruebas (`CpuProbe`, 1280×800, tema Aurora, 15 s por pantalla):** Inicio 88 % → ~40 % de un núcleo; reproductor 87 % → ~30 %; dibujo (ventana + render) ~60 % → ~19 %; pausa sigue en ~0,5 %. Fotogramas: ~112 por segundo solo con el arreglo de la barra, ~58 con todo. `desktopTest`: 112 pruebas pasan.
**Pendiente:** queda ~1 fotograma extra por cada tick: las animaciones de opacidad de la mini-letra del panel derecho (`MiniKaraoke`, `animateFloatAsState` por línea) siguen activas casi todo el tiempo. Es código común: revisarlo también para Linux y Android.

## 2026-10-07 — Linux: la primera canción se cortaba unos 5 s
**Qué:** al abrir la app y reproducir la primera canción, el sonido se cortaba varias veces durante ~5 s. Se midió con una prueba de diagnóstico (`desktopTest/VlcStartupProbe.kt`) que usa el VLC del AppImage, PipeWire y una canción real:
- No era el tempo ni el índice de complementos: sin análisis de tempo pasaba igual y crear los VLC tarda 171 ms y 1 ms.
- Era el ahorro de energía del controlador de sonido (`snd_hda_intel power_save=10`): tras 10 s de silencio la tarjeta se apaga y tarda ~0,5 s en volver. VLC arrancaba con la tarjeta apagada, su audio llegaba tarde y vaciaba el búfer ("playback way too late: flushing buffers"). Tras 70 s de silencio: 3 vaciados en cada prueba con PulseAudio, 1 con ALSA.
- Arreglo: `desktopMain/player/SoundCardWake.kt` (solo Linux). Si no sonó nada en 8 s, manda 200 ms de silencio con Java Sound y espera a que suenen antes de que VLC empiece (~0,6 s). Resultado: 0 vaciados, también con 4 análisis de tempo a la vez.
- `VlcEngine`: cargar, reproducir, pausar y detener van en orden por el hilo de VLC (`onVlc`), así la espera no traba la ventana y una pausa no se adelanta a un "reproducir".
- AppImage: se monta en una carpeta distinta cada vez y es de solo lectura; ya no se pide `--reset-plugins-cache` en cada arranque ni se deja un `vlc-indice-*` nuevo por apertura (`BundledVlc`).
**Archivos:** `player/SoundCardWake.kt`, `player/VlcEngine.kt`, `player/BundledVlc.kt`, `desktopTest/VlcStartupProbe.kt`.

## 2026-10-07 — Widgets: desaparecían, cambiaban de forma y los botones no respondían
**Qué:** tres problemas, encontrados con el registro del A35:
- **R8** (APK de release) quitaba constructores que WorkManager crea por reflexión (`OverwritingInputMerger has no zero argument constructor`); Glance lo usa para dibujar y para los botones. Reglas nuevas en `androidApp/proguard-rules.pro` (InputMerger, ListenableWorker, ActionCallback, GlanceAppWidget y su receptor).
- **Dos dibujos compitiendo:** la sesión de Glance escuchaba el estado y se redibujaba sola, y `WidgetUpdater` también; además dos `push()` podían correr a la vez con temas distintos. Ahora `push()` va con candado, un dibujo empezado termina para todos los widgets (`NonCancellable`) y la sesión de Glance solo lee el estado cuando Android la pide (`WidgetStore.current`).
- **El launcher de Samsung oculta el widget al tocarlo** (prepara la animación de abrir una app aunque el botón no abre ninguna) hasta que recibe una vista; la nuestra tardaba 1–2 s y los toques en ese rato se perdían. `WidgetAction` reenvía al instante la última vista armada (`WidgetUpdater.reshow`). Probado: 3 toques seguidos en "Siguiente", 12 capturas, el widget nunca desaparece y cambian 3 canciones.
- "Continuar": en el 4×2 ocupa toda la fila (al lado de Me gusta no entraba) y usa la fuente del sistema.
**Archivos:** `androidApp/proguard-rules.pro`, `widget/WidgetUpdater.kt`, `widget/WidgetUi.kt`, `widget/PlayerWidget.kt`, `widget/BarWidget.kt`, `widget/CoverWidget.kt`.

## 2026-10-07 — 5 temas nuevos: Casete, Acuarela, Bosque, Grafito y Rockola (12 en total)
**Qué:** maquetas `files/Aurora · Tema Casete.html` y `files/Aurora · 4 temas nuevos.html`.
- **Modelo (paso 0):** opciones con nombre en `AppTheme` en lugar de `if (theme.id == …)`: `controlStyle`, `timeStyle`, `lyricUsesBody`, `smallCoverStyle`, `playDecoration` (Aurora GLOW, Pétalo SHADOW, Seda RING), `headingDecoration` (reemplaza `headingMarker`), `heroSizes`, `accentHeadings`; estilos nuevos de portada y fondo. Se comprobó que los 7 temas no cambiaron: 35 capturas idénticas píxel a píxel antes y después (y en cada tema siguiente).
- **Fuentes (OFL, Google Fonts):** Shrikhand, DM Serif Display, Quicksand, Zilla Slab 600/700, IBM Plex Sans, Figtree, Lobster y Rubik; DM Sans y Rubik con peso 800. Licencias en `docs/licencias`.
- **Grafito:** sombra profunda con reflejo azul, sin fondo.
- **Bosque:** marco de cobre, coordenadas bajo la portada (dibujadas, ocultas para lectores de pantalla), curvas de nivel con la fórmula de la maqueta (en caché, no se animan), línea de cobre tras los subtítulos y contorno en portadas pequeñas.
- **Acuarela:** `OrganicBlobShape(phase)` (el `border-radius` de la maqueta con curvas de Bézier), la portada cambia de forma en 12 s solo mientras suena, 3 manchas que flotan; la barra usa los 3 colores del degradado.
- **Casete:** teclas de grabadora (se hunden 3 dp en 80 ms) en reproductor, barra de escritorio, letra, mini reproductor, pestaña activa y lateral; carátula en su estuche con lomo y la cinta con carretes que giran y pasan la cinta según el progreso; "LADO A · álbum"; contador de cinta; letra en hoja rayada con subrayado mostaza; franja retro y grano de papel. En escritorio la franja va al final del panel derecho (en el fondo quedaba detrás del texto de la cola). La barra de 8 dp no se vuelve onda.
- **Rockola:** vinilo de 262 dp que gira (2,4 s por vuelta) con la portada como etiqueta, botón píldora con aros crema y cromo, portadas pequeñas con aro negro, subtítulos cereza, franja de cuadros en el borde de la barra de pestañas o de reproducción (nunca detrás de texto) y estrella menta en el móvil.
- **Selector:** las 12 tarjetas miden lo mismo; la configuración inicial se desplaza. **Widgets:** colores, recorte de portada (borde crema, gota, marco de cobre, disco) y fuente del sistema de cada tema.
- **Pruebas:** `ThemeShotsTest` (capturas por tema y del selector, con `AURORA_SHOTS`), `ThemesTest` para 12 temas. La prueba de contraste WCAG quedó para más adelante (fallan el texto secundario de Póster, Pétalo y Bruma y el ícono del botón de Pétalo y Estadio).
**Pendiente:** "Lado B" y "Tus cintas" en Casete (opcional).

## 2026-10-07 — Capturas del README
**Qué:** `escritorio-inicio` y `escritorio-video` con la biblioteca real (prueba `ReadmeShotsTest`: VLC real en silencio, ajustes en memoria), `escritorio-12-temas` y `movil-12-temas` (con `ThemeShotsTest`). Todas con el menú nuevo (Inicio, Biblioteca, Videos, Buscar, Ajustes).

## 2026-10-07 — Nuevo orden del menú: Inicio, Biblioteca, Videos, Buscar, Ajustes
**Qué:** a pedido del usuario, Biblioteca pasa al segundo lugar en el lateral de escritorio (`navItems`) y en la barra inferior del móvil (`Tab`). Las pestañas se guardan por nombre (`Tab.valueOf`), así que el historial de Atrás no se ve afectado.
**Archivos:** `desktop/Chrome.kt`, `components/Rows.kt`, `ARQUITECTURA.md`.
**Pruebas:** 107 pruebas pasan; APK instalado en el A35 y barra revisada con captura.

## 2026-10-07 — Linux y Android: cola instantánea, tempo en segundo plano, menos memoria y desinstalar limpio
**Qué:**
- **Cola lenta y fuga de memoria:** `QueueTab` (panel Cola en móvil y escritorio) componía todas las filas de la cola con `Column` + `forEach`. Al reproducir desde la biblioteca la cola tiene cientos de canciones: tardaba segundos en abrir y cada fila cargaba y retenía su portada. En el A35 había **1036 imágenes vivas (727 MB)** y 942 MB de PSS (casi todo en swap). Ahora es una `LazyColumn`: solo se componen las filas visibles.
- **Tempo en segundo plano y más rápido:** `LibraryRepository.startTempo` analiza varias canciones a la vez (`MediaSource.tempoParallelism`): escritorio la mitad de los núcleos entre 2 y 4 (VLC decodifica a ×3 al ritmo del reloj y casi no usa CPU), Android 2. Sigue guardando cada 20 y retomando donde quedó. "Todo listo" dice "Ya puedes entrar: el tempo se sigue calculando en segundo plano" y Ajustes › Biblioteca muestra "tempo N de M".
- **APK de release:** `assembleRelease` con R8 y `isShrinkResources`, firmado con la clave de depuración (se instala encima sin perder datos). 5,8 MB en lugar de 23 MB. `proguard-rules.pro` conserva el constructor de `WorkDatabase_Impl` (sin eso WorkManager, que usan los widgets, cerraba la app al abrir). Lint: se desactiva `Instantiatable` (no ve que los receptores de Glance de `:composeApp` son BroadcastReceiver).
- **Android:** animaciones continuas a ~60 fps (`animationFrameIntervalMs = 16`; en 120 Hz cuestan la mitad). `allowBackup="false"` y `dataExtractionRules` sin nada: al desinstalar y reinstalar ya no vuelve la configuración vieja desde el respaldo de Google.
- **Linux:** el .deb lleva `scripts/linux/postrm`: al desinstalar (`remove`/`purge`) borra `~/.config/aurora` y `~/.cache/aurora` de cada usuario; al actualizar no. `dentro.sh` abre el .deb, cambia el `postrm` y lo vuelve a armar. AppImage: `Aurora-x86_64.AppImage --desinstalar` borra configuración, caché y el acceso del menú. Lo de Windows de memoria (JVM, 30 fps, imágenes) ya aplicaba también a Linux.
**Archivos:** `desktop/NowPlaying.kt`, `data/LibraryRepository.kt`, `platform/Platform.kt`, `screens/Onboarding.kt`, `screens/SettingsScreen.kt`, `desktopMain/platform/DesktopMediaSource.kt`, `androidMain/platform/AndroidPlatform.kt`, `androidApp/build.gradle.kts`, `androidApp/proguard-rules.pro`, `androidApp/src/main/AndroidManifest.xml`, `res/xml/sin_respaldo.xml`, `MainActivity.kt`, `scripts/linux/postrm`, `scripts/linux/dentro.sh`, docs.
**Pruebas (A35):** cola de 508 canciones: abre en menos de 0,6 s ya con portadas; al desplazarse 2,4 % de fotogramas lentos (90 % bajo 15 ms). Memoria con la cola abierta: 196 MB de PSS y 32 imágenes (21 MB), antes 942 MB y 1036 (727 MB). Arranque en frío 658 ms. 107 pruebas de `desktopTest` pasan.
**Pendiente:** que el usuario lo pruebe en el celular y en Linux; probar la desinstalación del .deb en Ubuntu o Mint.

## 2026-10-06 — Windows: desinstalar borra la configuración
**Qué:** al desinstalar y volver a instalar, la app quedaba con la configuración anterior: el instalador no tocaba `%APPDATA%\Aurora` (ajustes, carpetas, portadas) ni `%LOCALAPPDATA%\Aurora\cache` (letras, miniaturas). Ahora:
- `composeApp/windows/main.wxs` es la plantilla de jpackage (JDK 21) con la acción `AuroraBorrarDatos`. Usa `WixQuietExec64`, así que no abre ninguna ventana. Corre después de `RemoveFiles` solo con `REMOVE="ALL" AND NOT UPGRADINGPRODUCTCODE`: borra al desinstalar y no al actualizar.
- Tarea nueva `packageWindowsExe` en `build.gradle.kts`: jpackage arma el .exe desde la versión portable (`--app-image`) con esa plantilla. `packageReleaseExe` de Compose no sirve: vacía su carpeta de recursos y la pasa al final, y jpackage usa la última `--resource-dir`. `build-windows.bat` usa la tarea nueva.
**Archivos:** `composeApp/windows/main.wxs`, `composeApp/build.gradle.kts`, `build-windows.bat`, `docs/COMPILAR.md`.
**Pruebas (instalación real con msiexec y un .msi de la misma plantilla):**
- Desinstalar la versión vieja: la configuración quedaba (el error).
- Instalar la nueva, abrirla y desinstalarla: se borran `%APPDATA%\Aurora` y `%LOCALAPPDATA%\Aurora`. El registro de MSI muestra `AuroraBorrarDatos`.
- Instalar 0.3.0, abrirla y actualizar a 0.3.1: la configuración se conserva y queda una sola entrada en Programas.
- Se respaldó y restauró la configuración del usuario.
**Ojo:** la versión 0.3.0 vieja (la de la Release actual) no tiene esta acción. Quien la tenga instalada debe borrar `%APPDATA%\Aurora` a mano una vez, o instalar la nueva y desinstalarla.

## 2026-10-06 — Windows: el audio se trababa al adelantar o atrasar
**Qué:** al saltar con la barra, la canción se entrecortaba solo en Windows. Con el VLC incluido y el registro detallado se vio que, tras cada salto, la salida WASAPI quedaba ~1,3 s atrasada ("playback way too late: flushing buffers" y decenas de "buffer too late: dropped" cada ~1,3 s). La tarjeta de este equipo trabaja a 192 kHz (búfer de 384 000 cuadros para 2 s) y VLC corrige el desfase remuestreando con speex. Comparación con 5 saltos por prueba:
- speex calidad 10: 351 avisos de "tarde" y 327 descartes.
- speex calidad 3: 552 avisos y 444 descartes.
- DirectSound y waveOut: también fallan.
- samplerate: 0 avisos y 0 descartes, con dos canciones distintas. Además, es el que VLC elige por defecto.
Ahora en Windows se usa `--audio-resampler=samplerate,any`; en Linux sigue speex (ahí no pasaba).
**Archivos:** `desktopMain/player/VlcEngine.kt`.
**Pruebas:** 107 pruebas pasan; instalador `AURORA-APP\Aurora-0.3.0.exe` rearmado.
**Pendiente:** que el usuario lo confirme de oído en Windows.

## 2026-10-06 — Compilación y prueba en Windows (commit 20c2484)
**Qué:**
- Arreglo en `build-windows.bat`: la comprobación de Java (`findstr /c:"version \"21" >nul`) fallaba siempre, incluso con Java 21. cmd no entiende `\"`, así que `>nul` quedaba dentro de las comillas y findstr lo tomaba como archivo. Ahora usa `findstr /r /c:"version .21\." >nul`.
- `build-windows.bat` llama a `"%~dp0gradlew.bat"` con la ruta completa. Así funciona aunque cmd no busque en la carpeta actual (`NoDefaultCurrentDirectoryInExePath`).
**Pruebas (Windows 11, 1920×1080 al 125 %, Temurin 21.0.12):**
- `desktopTest`: 107 pruebas, 0 fallos.
- `build-windows.bat` genera `AURORA-APP\Aurora-0.3.0.exe` (99,4 MB). La versión portable lleva VLC con `libvlc.dll`, `libvlccore.dll`, 241 complementos y `plugins.dat`.
- Primera vez (`APPDATA` vacío): la ventana abre en 1000×700 dp centrada, en el paso "Bienvenida", en 2,4 s.
- Ya configurada: la ventana abre en 1280×734 dp (85 % del alto útil) en 3,2 s y muestra la biblioteca y la letra.
- La app carga el `libvlc.dll` de `app\resources\vlc` aunque el equipo tenga VLC instalado en `Program Files`.
**Pendiente (lo prueba el usuario):** recorrer la configuración con el selector nativo de FileKit y ver "Todo listo" con el cálculo del tempo; arrastrar la barra de progreso sin que la app se trabe; reproducir audio y video.

## 2026-10-06 — Configuración inicial nueva (fase 6: pulido, accesibilidad y pruebas)
**Qué:**
- Foco al título de cada paso al llegar (`FocusRequester` + `focusable` + `heading`): los lectores de pantalla lo anuncian y en escritorio el teclado funciona sin hacer clic antes.
- Teclado: Esc y Alt+← vuelven antes que el elemento enfocado; Enter avanza solo si el elemento enfocado no lo usó (`onKeyEvent`), así Enter sobre una tarjeta de tema la elige y en el campo del nombre avanza un solo paso.
- Tarjetas de tema como grupo de opciones navegable: Tab entra, las flechas mueven el foco entre tarjetas y Enter elige.
- Ya estaban de fases anteriores: animación de entrada de 300 ms (sin animación con "Reducir movimiento"), "Paso 2 de 4", `liveRegion` en conteos y etapas, `progressBarRangeInfo`.
**Archivos:** `commonMain/screens/Onboarding.kt`; prueba nueva `desktopTest/OnboardingFlowTest.kt` (recorrido completo con el teclado, Continuar desactivado sin carpetas, tarjetas de tema con flechas, "Todo listo" sin volver atrás, retomar con lo elegido).
**Pruebas:** 107 pruebas de `desktopTest` pasan. Capturas temporales con texto al 130 % en 360 dp (Estadio, Aurora, Póster, Pétalo, Seda) y en escritorio 1000×700: nada se corta ni se superpone y el botón queda visible. APK instalado en el A35.

## 2026-10-06 — Configuración inicial nueva (fase 5: escritorio)
**Qué:**
- Ventana (`desktopMain/Main.kt`): 1000×700 durante la configuración (mínimo 900×620, centrada); al terminar vuelve al tamaño normal (1280×800 o el 85 % de la pantalla, mínimo 800×540) y se centra. La primera vez la ventana ya abre en 1000×700 (`Main.kt` crea los servicios y mira `onboardingDone` antes de abrir). "Repetir configuración inicial" la vuelve a achicar.
- Dos columnas (`DesktopOnboarding`): a la izquierda 330 dp con el logo "Aurora", los 4 pasos (Tu nombre / Cómo te llamamos, Tu música / Carpetas de canciones, Tus videos / Videos musicales, Tu estilo / Elige un tema) con número, el actual resaltado y los hechos con ✓ del color de énfasis, y las portadas en abanico abajo. A la derecha el paso con 56 dp de margen y abajo "Atrás" a la izquierda y el botón principal con "→" a la derecha ("Lo haré después" junto a él). En escritorio el texto va alineado a la izquierda y el resumen final es una fila de 4 tarjetas.
- Móvil y escritorio comparten el contenido de cada paso (`StepBody`); el placeholder del nombre ahora es "Escribe tu nombre", como en la maqueta.
- Selector de carpetas nativo con FileKit 0.16 (`filekit-dialogs`, solo escritorio, ~2 MB): xdg-desktop-portal en Linux (respeta GNOME/KDE) y el diálogo de Windows. Si falla, zenity y por último JFileChooser; si el usuario cancela, no se abre otro.
- Arreglo: en escritorio, elegir una carpeta y cerrar la app a mitad de la configuración hacía que se saltara al volver (la regla de "usuario de versión anterior" veía `carpetas` guardadas). Ahora al abrirse la configuración se guarda `bienvenida_lista=0` (`markOnboardingStarted`).
**Archivos:** `desktopMain/Main.kt`, `desktopMain/platform/DesktopMediaSource.kt`, `commonMain/screens/Onboarding.kt`, `data/SettingsRepository.kt`, `AppState.kt`, `gradle/libs.versions.toml`, `composeApp/build.gradle.kts`, `commonTest/data/OnboardingTest.kt`.
**Pruebas:** `desktopTest` pasa; capturas temporales a 1000×700 de los pasos 0–5 en Aurora, Póster, Carbono y Pétalo. `ScrollMemoryTest` falló una vez con un error interno de Compose ("LayoutNode not found in RectList") al correr junto a la prueba de capturas; sola pasa. APK instalado en el A35.
**Pendiente:** probar en el PC real el cambio de tamaño de la ventana y el selector de FileKit (portal) en Linux y en Windows.

## 2026-10-06 — Configuración inicial nueva (fase 4: progreso real del escaneo y tempo)
**Qué:**
- `LibraryState.stage` (`ScanStage`: READING, SORTING, TEMPO; `null` = listo) con `stageDone`/`stageTotal`. La lectura suma el avance de todas las carpetas que se están escaneando (también `scanFolder`, que antes no avisaba); al terminar todas se ordena y empieza el tempo.
- "Todo listo": barra real (lectura 5–50 %, orden 55 %, tempo 60–100 %) con "Leyendo portadas y letras…", "Ordenando por artista y álbum…", "Calculando el tempo de cada canción…" y "Listo.", más "12 de 146" debajo. El mensaje se anuncia con `liveRegion` y la barra tiene `progressBarRangeInfo`.
- Tempo (`domain/Tempo.kt`, `estimateBpm`): flujo espectral cada 10 ms (FFT propia de 512), sin tendencia, autocorrelación 50–220 BPM con preferencia suave por 120 y resultado en 70–180. Solo para canciones sin BPM en la etiqueta, de a una (`limitedParallelism(1)`), y guardado en un solo archivo `tempos` del `BlobStore` (0 = no se pudo, no se reintenta). Se aplica a las pistas al publicar cada escaneo.
- Fragmento para el tempo (`MediaSource.decodeForTempo`, ~20 s del medio, mono):
  - Android: `MediaExtractor` + `MediaCodec`, reducido a ~11 kHz, tope de 6 s por canción.
  - Escritorio (`TempoDecoder`): VLC con el audio a memoria (`amem`, no suena) a ×3 sin conservar el tono; ~6,3 s por canción. Usa el mismo VLC empaquetado (el complemento amem viene con audio_output).
- Primera versión (energía) descartada: con música real daba "sin pulso" o valores lejanos. Comparada en Python contra el BPM de las etiquetas de 8 canciones del PC: el flujo espectral acierta 136, 173 y 146 y da el mismo resultado a ×1 y a ×3; a veces sale la mitad (72 en vez de 144).
**Archivos:** `commonMain/domain/Tempo.kt`, `data/LibraryRepository.kt`, `platform/Platform.kt`, `screens/Onboarding.kt`, `AppState.kt`, `androidMain/platform/AndroidPlatform.kt`, `desktopMain/platform/TempoDecoder.kt`, `desktopMain/platform/DesktopMediaSource.kt`; pruebas `commonTest/domain/TempoTest.kt`, `desktopTest/data/TempoStageTest.kt`.
**Pruebas:** `desktopTest` pasa (pulsos sintéticos a 90/100/120/128 BPM, silencio, etapas y caché). APK instalado en el A35.
**Pendiente:** la primera vez, el tempo de una biblioteca grande tarda (escritorio ~6 s por canción en segundo plano); revisarlo en la fase de app ligera.

## 2026-10-06 — Configuración inicial nueva (fase 3: carpetas, conteo y sugerencias)
**Qué:**
- Pasos 2 y 3: filas con ícono, nombre, ruta monoespaciada con "…", conteo en vivo o "Buscando…" (anunciado con `liveRegion`) y ×; botón grande con borde punteado "Elegir carpeta"/"Añadir otra carpeta" con "Se abre el selector de carpetas del teléfono/del sistema"; nota con el ícono nuevo `AuroraIcon.Shield`.
- Sugerencias "Encontramos música aquí:" / "Encontramos videos aquí:" (`MediaSource.suggestFolders`, `FolderSuggestion`):
  - Escritorio: ~/Música, ~/Music, ~/Descargas, ~/Downloads, ~/Vídeos, ~/Videos (y las de `xdg-user-dir`) y discos en /run/media/<usuario>, /media/<usuario> y /media. Se cuentan todas a la vez con un tope de 2 s en total y solo se muestran las que tienen archivos, con su número. Los conteos completos quedan en memoria. Tocar una la añade directamente.
  - Android: Music y Podcasts (Download solo antes de Android 11, porque desde el 11 el sistema no deja elegir Download entera) para música; Movies para videos. Sin número; al tocarla se abre el selector del sistema ya ubicado ahí (`EXTRA_INITIAL_URI` vía `pickFolder(initial)`).
  - Nunca: `isSuggestibleFolder` ahora también bloquea Pictures/Imágenes y Documents/Documentos (ya bloqueaba DCIM, cámara, capturas, WhatsApp y Telegram).
- Usuarios nuevos de escritorio ya no empiezan con ~/Música y ~/Vídeos elegidas por defecto: aparecen como sugerencias.
- `pickFolder(initial)`: zenity con `--filename` y `JFileChooser` en esa carpeta en escritorio.
**Archivos:** `commonMain/screens/Onboarding.kt`, `platform/Platform.kt`, `components/Icons.kt`, `domain/FileNames.kt`, `AppState.kt`, `desktopMain/platform/DesktopMediaSource.kt`, `androidMain/platform/AndroidPlatform.kt`, `androidApp/.../MainActivity.kt`.
**Pruebas:** `desktopTest` pasa. Sugerencias reales en el PC de desarrollo: Music (157) y Downloads (1) en 0,16 s. Capturas temporales del paso 2 en Aurora, Póster y Carbono. APK instalado en el A35.

## 2026-10-06 — Configuración inicial nueva (fase 2: nombre y estilo con el tema en vivo)
**Qué:**
- Cambio de tema en vivo: se quitó el `Crossfade` de `App.kt` que dibujaba la pantalla dos veces durante 600 ms. Ahora hay una sola copia: los colores pasan en 600 ms (`AppThemeProvider(fadeMs = 600)` mientras dura la configuración, también en Aurora) y las fuentes y formas cambian al instante. `AppThemeProvider` respeta "Reducir movimiento" (0 ms) en toda la app.
- Fondo propio de la configuración: color del tema con dos manchas difuminadas (énfasis y segunda luz), estático. Las decoraciones de Póster y Estadio tapaban el texto.
- Tarjetas de tema (`ThemePreview`, la misma de Ajustes › Apariencia): descripción en 1 línea con "…", alto fijo 120 → 104 dp, grupo de opciones (`selectableGroup`, rol de radio y "elegido").
- Detalles por tema de la maqueta: botón principal con la forma de los chips del tema (Póster recto, Estadio paralelogramo) y esquinas cortadas en Carbono; cuadrito de énfasis antes de la etiqueta en Carbono; portadas del abanico con marco blanco en Pétalo y anillo fino en Seda. El campo del nombre usa la forma de tarjeta.
**Archivos:** `commonMain/App.kt`, `theme/Theme.kt`, `screens/Onboarding.kt`, `screens/SettingsScreen.kt`.
**Pruebas:** `desktopTest` pasa; capturas temporales de los pasos 0, 1 y 4 en Aurora, Póster, Carbono, Estadio, Pétalo y Seda a 360 dp. APK instalado en el A35.

## 2026-10-06 — Configuración inicial nueva (fase 1: estructura, navegación y retomar)
**Qué:**
- `screens/Onboarding.kt` reescrito con 6 pasos (0 Bienvenida, 1 Nombre, 2 Música, 3 Videos, 4 Estilo, 5 Todo listo) y los textos de la maqueta (`files/Aurora · Configuración inicial.html`).
- Móvil: arriba Atrás, barra de 4 tramos y "2/4" (pasos 1–4, anunciado como "Paso 2 de 4"); contenido desplazable; botón principal fijo de 52 dp y secundario debajo ("Lo haré después" en música sin carpetas). Portadas en abanico en bienvenida y final. El contenido aparece subiendo 8 dp con fundido (sin animación con "Reducir movimiento").
- Botones según el paso: "Continuar sin nombre", "Continuar" desactivado hasta tener carpeta y terminar de contar, "Saltar este paso", "Empezar, Lila", "Vamos, Lila"/"Ir a Aurora".
- Retomar: el paso se guarda (`bienvenida_paso`, ahora 0–5). "Empezar" del paso 4 marca la configuración como completada; "Todo listo" no permite volver atrás. Atrás del sistema, Esc y Alt+← vuelven; en la bienvenida Android sale de la app. Enter avanza si el botón está activo.
- Sin carpetas ("Lo haré después"): Inicio y Biblioteca ya no muestran canciones de ejemplo sino "Aún no hay música" con el botón "Elegir carpetas de música" (`LibraryState.noFolders`, `LocalPickFolders`).
- "Repetir configuración inicial" en Ajustes › Acerca de, solo en depuración (`PlatformServices.isDebug`: APK debug en Android; `./gradlew :composeApp:run` en escritorio).
**Archivos:** `commonMain/screens/Onboarding.kt`, `AppState.kt`, `App.kt`, `data/SettingsRepository.kt`, `data/LibraryRepository.kt`, `components/Common.kt`, `screens/SettingsScreen.kt`, `platform/Platform.kt`, `androidMain/platform/AndroidPlatform.kt`, `desktopMain/platform/DesktopPlatform.kt`, `composeApp/build.gradle.kts`, `commonTest/data/OnboardingTest.kt`, `desktopTest/ContextMenuTest.kt` (ahora con una carpeta, porque sin carpetas ya no hay canciones de ejemplo).
**Pruebas:** `desktopTest` pasa; capturas temporales a 360 dp de los 6 pasos y con texto al 130 %. APK compilado; falta probar en el celular (no estaba conectado).
**Pendiente:** fase 2 (vista previa del nombre, cambio de tema en vivo, tarjetas con descripción en 1 línea), fase 3 (sugerencias, escudo, borde punteado), fase 4 (progreso real por etapas), fase 5 (escritorio de dos columnas).

## 2026-10-06 — Barra de progreso: un solo salto al soltar (bug de Windows)
**Qué:**
- `ProgressBar` (`components/Controls.kt`) y `VideoProgress` (`components/Video.kt`): mientras se arrastra, la barra sigue al cursor/dedo con una posición local (sin la animación de 900 ms) y `onSeek` se llama una sola vez al soltar (o al tocar). Mismo patrón que `FullscreenProgress`.
- `VlcEngine.seekTo`: `setTime` va al hilo de VLC (`submit`) y, si llegan varios saltos seguidos, solo se ejecuta el último.
- `DefaultPlayerController`: después de un salto ignora durante 2 s como máximo las posiciones que el motor aún avisa lejos del destino (la barra ya no vuelve atrás un instante).
**Por qué:** en Windows la app se trababa al usar la barra: cada movimiento del arrastre (60–120 por segundo) hacía un `setTime` nativo de VLC en el hilo de la ventana, y con decodificación por CPU cada salto vacía los búferes.
**Archivos:** `commonMain/components/Controls.kt`, `commonMain/components/Video.kt`, `commonMain/player/DefaultPlayerController.kt`, `desktopMain/player/VlcEngine.kt`.
**Pruebas:** `desktopTest` pasa y el APK compila. Falta que el usuario lo pruebe en Windows y en el celular (no estaba conectado).

## 2026-10-06 — Arranque rápido en Windows (VLC en segundo plano e índice de complementos)
**Qué:**
- `VlcEngine` arranca VLC en su propio hilo (`aurora-vlc-arranque`): la ventana ya no espera a VLC. Las órdenes que llegan antes (cargar, reproducir, volumen, ecualizador…) quedan en fila y se ejecutan en orden al terminar. `VlcVideoOutput` existe desde el principio y se conecta con `bind`.
- Índice de complementos de VLC (`plugins.dat`): `preparar-vlc.ps1` lo generaba vacío (24 bytes; `vlc-cache-gen` con ruta relativa no encuentra nada). Ahora usa la ruta completa, pone a los complementos una fecha fija (2020-01-01 UTC) antes de generarlo y falla si sale vacío.
- Gradle (y el instalador) cambian las fechas al copiar: `BundledVlc` restaura la fecha fija al arrancar (solo metadatos, instantáneo). Si no puede, VLC rehace el índice una vez (`--reset-plugins-cache`) con una marca por ubicación en la carpeta de ajustes.
- Las miniaturas de video esperan a que el reproductor deje el índice listo (`BundledVlc.awaitCache`).
**Por qué:** el primer arranque tardaba más de un minuto: `libvlc_new`, en el hilo de la interfaz, abría los 241 complementos (sin índice válido) y Windows Defender revisaba cada uno.
**Archivos:** `desktopMain/player/VlcEngine.kt`, `desktopMain/player/BundledVlc.kt`, `desktopMain/platform/VideoThumbnailer.kt`, `scripts/windows/preparar-vlc.ps1`.
**Pruebas (PC del usuario, copia nueva de la app):** antes, ventana a los 63 s; ahora la ventana sale a los 4–9 s aunque VLC tarde. Con el índice válido `libvlc_new` tarda 33 ms (antes ~57 s en frío) y el arranque en frío con índice válido fue de 4,7 s (ventana) y 5,9 s (VLC). `desktopTest` pasa.

## 2026-10-06 — Escritorio más compacto (fase 2)
**Qué:**
- Escritorio (Windows y Linux) un 10 % más chico de base; "Compacta" quita otro 10 % encima (antes solo existía esta). El tipo de interfaz (escritorio o teléfono) se decide con el ancho que queda después de escalar.
- Ventana inicial: 1280×800 o, si no cabe, el 85 % del área útil de la pantalla. Tamaño mínimo 800×540 (antes 960×600).
- Ajustes: el contenido no pasaba de 760 dp porque `widthIn` iba después de `weight` (que fija el ancho) y se estiraba a toda la ventana. Ahora el desplazamiento ocupa todo el ancho y el contenido como mucho 760 dp. Menú de secciones 220 → 200 dp, separación 28 → 24 dp.
**Por qué:** en la pantalla del usuario (1920×1080 al 125 % = 1536×864 dp) la ventana de 1280×800 la llenaba casi entera y Ajustes tenía mucho espacio vacío.
**Archivos:** `commonMain/App.kt`, `commonMain/screens/SettingsScreen.kt`, `desktopMain/Main.kt`, `ARQUITECTURA.md`.
**Pruebas:** capturas temporales con `ImageComposeScene` a 1920×1032 y 1600×866 px con densidad 1,25 (Inicio, Ajustes › Biblioteca y Apariencia): tres columnas completas y Ajustes en 760 dp. `desktopTest` pasa. Falta compilar y probar en Android (aquí no hay SDK): allí la escala no cambia, solo la decisión del tipo de interfaz con "Compacta".

## 2026-10-06 — Escritorio en Windows: audio del video y CPU en reposo (fase 1)
**Qué:**
- VLC decodifica el video por CPU (`--avcodec-hw=none`, también en las miniaturas). Con la decodificación de la tarjeta gráfica (D3D11 en Windows) VLC no podía pasar los fotogramas a memoria ("Failed to create video converter"), reintentaba, se atrasaba y el audio se entrecortaba ("buffer too late: dropped", "playback too late: upsampling", "flushing buffers").
- Animaciones infinitas que redibujaban la ventana sin parar aunque no sonara nada: ahora solo existen mientras se mueven. Barras de `Equalizer` (en pausa), "respiro" de `heroScale` (en pausa o en temas sin él) y fase de la onda de la barra de progreso (con amplitud 0).
**Por qué:** primera prueba del instalador en Windows (Ryzen 5 7535HS, pantalla 1920×1080 al 125 %): el audio del video se trababa y la app se sentía pesada.
**Archivos:** `desktopMain/player/VlcEngine.kt`, `desktopMain/platform/VideoThumbnailer.kt`, `commonMain/components/Controls.kt`, `commonMain/screens/PlayerScreen.kt`.
**Pruebas:** video 720p30 de 25 s con el VLC empaquetado: antes 754 bloques descartados y 15 "upsampling"; ahora ninguno, 740 fotogramas. CPU en reposo: 1,73 s → 0,14 s cada 10 s; memoria 909 MB → 212 MB. `desktopTest` pasa.
**Pendiente:** que el usuario pruebe el video en Windows. Fase 2: escritorio más compacto.

## 2026-10-06 — Instaladores de escritorio con VLC adentro (fase 2: Windows)
**Qué:**
- `scripts/windows/preparar-vlc.ps1`: descarga VLC 3.0.24 portable de 64 bits (ZIP oficial, comprobado con la huella SHA-256 de VideoLAN y guardado en `%LOCALAPPDATA%\Aurora-compilar` para la próxima vez), copia libvlc.dll, libvlccore.dll y solo los complementos que usa Aurora (sin interfaz, Lua, red, Blu-ray ni grabación) a `composeApp/resources/windows/vlc`, y genera `plugins.dat` con vlc-cache-gen.exe. 140 MB → 63 MB.
- `build-windows.bat`: [1/3] prepara VLC, [2/3] versión portable (`createReleaseDistributable`), [3/3] instalador (`packageReleaseExe`) y lo copia a `dist\`. Ya no pide instalar VLC.
- `.gitattributes`: `.bat` y `.ps1` con fin de línea de Windows (cmd falla en los `goto` con LF), `.sh` y `gradlew` con LF. El `.ps1` lleva marca UTF-8 (PowerShell 5.1).
**Archivos:** `scripts/windows/preparar-vlc.ps1` (nuevo), `build-windows.bat`, `.gitattributes`.
**Pruebas:** el ZIP coincide con la SHA-256 publicada; el script probado con PowerShell en Docker (63 MB, 241 complementos). Falta: compilar y probar el instalador en Windows (jpackage solo arma el .exe en Windows).

## 2026-10-06 — Instaladores de escritorio con VLC adentro (fase 1: Linux)
**Qué:**
- La app busca primero el VLC que viene dentro del instalador (`BundledVlc`: carpeta `vlc` de los recursos de la app, `compose.application.resources.dir`) y, si no está, el del sistema. Fija `VLC_PLUGIN_PATH` en el propio proceso (setenv/_putenv con JNA). Lo usan `VlcEngine` y `VideoThumbnailer`.
- `appResourcesRootDir = composeApp/resources` (`linux/vlc` y `windows/vlc`, fuera de git).
- `scripts/empaquetar-linux.sh` (Docker, Ubuntu 22.04 / glibc 2.35): copia libvlc, los complementos necesarios (sin interfaz Qt, Lua, codificadores, hardware ni red) y todas sus dependencias, menos glibc, gráficos, X11, sonido del sistema y D-Bus; ajusta RUNPATH (`$ORIGIN`) con patchelf, genera `plugins.dat` y arma `dist/aurora_<versión>_amd64.deb` y `dist/Aurora-<versión>-x86_64.AppImage`.
**Archivos:** `desktopMain/player/BundledVlc.kt` (nuevo), `desktopMain/player/VlcEngine.kt`, `desktopMain/platform/VideoThumbnailer.kt`, `composeApp/build.gradle.kts`, `.gitignore`, `scripts/empaquetar-linux.sh`, `scripts/linux/Dockerfile`, `scripts/linux/copiar-vlc.sh`, `scripts/linux/dentro.sh` (nuevos).
**Pruebas:** AppImage (126 MB) y .deb (112 MB) armados; en un contenedor Debian 12 sin VLC, Aurora arranca y carga libvlccore, libavcodec, libFLAC… desde la carpeta de la app.
- El AppImage se agrega solo al menú de aplicaciones al abrirlo (AppRun escribe `~/.local/share/applications/aurora.desktop` con la ruta del AppImage y el ícono en `~/.local/share/aurora/`; se actualiza si el archivo cambia de lugar). `StartupWMClass=app-aurora-MainKt` (comprobado con hyprctl).
**Pruebas en el PC del usuario (Arch + Hyprland):** el AppImage usa el VLC de adentro (`/tmp/.mount_Aurora…/vlc/libvlc.so`, `libvlccore.so.9`, `libvlc_pulse.so.0`) y aparece en el lanzador.
**Pendiente:** probar reproducción real en el escritorio del usuario; fase 2 (Windows: VLC portable dentro del .exe); se puede achicar VLC (163 MB) quitando más complementos.

## 2026-10-06 — Corregir datos: portadas de Cover Art Archive (F5, fase 2 de 3)
**Qué:**
- Los resultados de "Corregir datos" muestran la miniatura del disco (Cover Art Archive, 250 px). Si el elegido tiene portada, aparece "Usar la portada del disco" (activado): al aplicar se descarga a 500 px, se guarda para esa canción y se ve en la app, los widgets y la notificación.
- Portadas guardadas en `BlobStore` (Android: `filesDir/portadas`; escritorio: `~/.config/aurora/portadas`), marcadas con `TrackEdit.customCover` y `Track.coverUri = "aurora:portada"`; `CoverCache` las usa antes que la del archivo. `CoverCache.invalidate()` + `version`: las portadas en pantalla se vuelven a cargar.
- `HttpClient.getBytes` (Android sigue a mano las redirecciones a archive.org; escritorio con `java.net.http`).
- La canción que suena se actualiza al corregirla (`PlayerController.updateTrack`, `MediaEngine.updateMeta`): título, artista, álbum y portada cambian en el reproductor, la notificación y el bloqueo sin cortar el sonido. Los widgets se redibujan al cambiar una portada o el título.
- Arreglo: una corrección nueva borraba la anterior al volver a escanear (`edits.set` reemplazaba todo); ahora se suman (`TrackEdit.mergedOnto`).
**Archivos:** `platform/Platform.kt` (`getBytes`, `BlobStore`, `files`), `data/MetadataRepository.kt` (`cover`), `data/EditsRepository.kt`, `domain/Models.kt` (`TrackEdit`), `components/Cover.kt`, `components/Dialogs.kt`, `AppState.kt`, `player/*` (`updateTrack`, `updateMeta`), `androidMain/platform/AndroidPlatform.kt`, `androidMain/player/Media3Engine.kt`, `androidMain/widget/WidgetUpdater.kt`, `desktopMain/platform/DesktopPlatform.kt`, `desktopTest/CustomCoverTest.kt` (nueva).
**Pruebas:** `CustomCoverTest` (las correcciones se suman y recuerdan la portada; aplicar descarga `front-500`, la guarda y la caché la devuelve); descarga real de Cover Art Archive (redirección a archive.org, JPEG 250×250); APK instalado.

## 2026-10-06 — Corregir datos con MusicBrainz (F5, fase 1 de 3)
**Qué:**
- Diálogo "Corregir datos" (`AppDialog.FixMetadata`): título y artista con la sugerencia del nombre del archivo si los datos son dudosos ("Título - Artista (320).mp3"), búsqueda en MusicBrainz al abrir y con "Buscar", hasta 8 resultados (título, artista · álbum · año, duración; la duración se atenúa si no se parece a la del archivo) y "Aplicar" → título, artista, álbum, año y género con `editTrack` (se guardan aunque se vuelva a escanear y se vuelve a buscar la letra). En escritorio, opción de guardarlo también en el archivo. "Editar a mano" abre "Editar datos".
- `MetadataRepository`: búsqueda `recording:"…" AND artist:"…"` (sin "(320)", "(En Vivo)", etc.), User-Agent propio, como mucho 1 petición por segundo y reintentos si el servicio está ocupado. Elige el disco más "original" (oficial, álbum, no recopilatorio ni en vivo, el más antiguo) y ordena por coincidencia y por duración parecida (±5 s).
- Menú de cada canción: "Corregir datos…" (resaltado si los datos son dudosos) y "Editar datos…" (antes solo estaba en el escritorio).
- Ajustes › Biblioteca › "Datos de las canciones": cuántas tienen datos dudosos y "Revisar" (lista para corregirlas una por una).
**Notas:** la búsqueda de MusicBrainz casi nunca trae el género: en ese caso no se cambia.
**Archivos:** `data/MetadataRepository.kt` (nuevo), `AppState.kt` (`metadata`, `applyMetadata`, `tracksNeedingFix`, `FixMetadata`, `TracksToFix`), `components/Dialogs.kt`, `screens/SettingsScreen.kt`, `commonTest/MetadataRepositoryTest.kt` (nueva).
**Pruebas:** `MetadataRepositoryTest` (5: lectura de una respuesta real, disco original, orden por duración, sin conexión ≠ sin resultados, la búsqueda no envía "(320)"); consulta real a MusicBrainz; captura del diálogo a 400 dp.
**Pendiente:** fase 2 (portadas de Cover Art Archive) y fase 3 (escribir en el archivo en Android y corregir en lote).

## 2026-10-06 — Letras: descarga automática al sonar, guardado como .lrc y arreglos en Android
**Qué:**
- La letra se busca al empezar cada canción desde `AppState` (antes desde la pantalla, `App.kt`): también con la app cerrada (widgets, notificación).
- Opción nueva en Ajustes › Letras: "Guardar como archivo .lrc" (activada por defecto, `autoSaveLrc`, clave `pref.guardar_lrc`): la letra sincronizada descargada de LRCLIB se guarda como "canción.lrc" junto a la canción. "Descargar letras" pasa a llamarse "Descargar letras automáticamente".
- Android, error del .lrc: no existía `saveLyricsFile` (el botón "Guardar .lrc" siempre fallaba) y no se leían los .lrc junto a las canciones. Ahora el escaneo lee el .lrc con el mismo nombre (DocumentsContract) y se guarda con el permiso de la carpeta (crea o reemplaza el archivo).
- Las carpetas se guardaban con permiso solo de lectura (`persisted=0x1` en el celular, aunque el sistema ofrecía lectura y escritura). Ahora se pide lectura y escritura; para las carpetas ya elegidas aparece "Permiso para guardar" › "Dar permiso" (volver a elegir la carpeta) y, si falla un guardado, un aviso una sola vez.
- Las letras descargadas se guardan en `filesDir/letras` (antes `cacheDir`, que Android puede borrar cuando falta espacio); las que había se mudan solas.
**Archivos:** `platform/Platform.kt` (`foldersWithoutWrite`), `androidMain/platform/AndroidPlatform.kt`, `AppState.kt` (`autoSaveLrc`, `grantLyricsWrite`), `App.kt`, `data/Prefs.kt`, `screens/SettingsScreen.kt`.
**Pruebas:** `desktopTest` pasa; en el celular, tras "Dar permiso" (Music/Telegram queda con `persisted=0x3`), al sonar "Arbol Sin Hojas" se creó "Arbol Sin Hojas - Dread Mar I (320).lrc" junto al .mp3 (39 líneas sincronizadas).

## 2026-10-06 — Reproductor: barra de progreso con onda (como la de Android 13+)
**Qué:** en el reproductor del móvil, la parte ya escuchada de la barra es una onda (≈28 dp de largo, 3 dp de alto, como en la maqueta) que avanza mientras suena, con una marca vertical en la posición; el resto sigue recto. Al pausar, la onda se aplana en 450 ms y vuelve la barra recta con la bolita. Usa el degradado de relleno de cada tema; en Carbono las puntas son rectas. No se usa en Póster (su barra es un bloque de 12 dp) ni con Accesibilidad › "Reducir movimiento".
**Por qué:** el usuario preguntó por qué la tarjeta de One UI no se ve como la maqueta: esa tarjeta la dibuja Samsung y ninguna app puede cambiarla; la onda se agregó dentro de la app, donde sí se controla el dibujo.
**Archivos:** `components/Controls.kt` (`ProgressBar(wavePlaying)`, `drawWave`), `screens/PlayerScreen.kt`, `desktopTest/WaveProgressTest.kt` (nueva).
**Pruebas:** `WaveProgressTest` (capturas en los 7 temas, sonando y en pausa); el usuario confirmó en el celular que funciona.

## 2026-10-06 — Widgets: barra de progreso más fluida y sin trabar la app
**Qué:**
- El tiempo transcurrido es un `Chronometer` de Android (`AndroidRemoteViews`, `layout/widget_tiempo.xml`): avanza solo cada segundo sin redibujar el widget. Tiempos en formato 01:18.
- La barra de progreso se mueve cada 5 s mientras suena y la pantalla está encendida (antes cada 15 s).
- Los widgets se arman fuera del hilo principal (`Dispatchers.Default`).
- Caché de imágenes (`cached`, LruCache de 12 MB): la portada se lee, se escala al tamaño real en pantalla y se recorta una sola vez por canción, tema y tamaño (antes, en cada actualización y a 512 px).
**Por qué:** medido con logcat: el primer dibujo llegaba a los 0,5 s de empezar la canción, pero después la barra no se movía hasta 15–17 s más tarde. Además cada actualización tardaba 1,5 s en el hilo principal ("Skipped 99 frames"): la app se trababa.
**Archivos:** `androidMain/widget/WidgetUi.kt`, `WidgetUpdater.kt`, `PlayerWidget.kt`, `CoverWidget.kt`, `res/layout/widget_tiempo.xml` (nuevo).
**Pruebas:** `desktopTest` pasa; APK instalado.

## 2026-10-06 — Arreglo: la app se congelaba ("no responde") al usar el widget con la app cerrada
**Qué:** las órdenes del MediaController de la propia app (`Media3Engine`) llevan la señal de conexión `APP_CONTROLLER`; `AuroraSessionPlayer` ya no reenvía esas órdenes (reproducir/pausa, saltos, aleatorio) al controlador de la app, solo las de fuera (notificación, bloqueo, auriculares) (`fromApp`, con `controllerForCurrentRequest`).
**Por qué:** 5 ANR en el Samsung (14:03, 14:04, 14:28, 14:29, 14:32). Las pilas (`adb bugreport`, `/data/anr`) mostraron un bucle sin fin en el hilo principal: `togglePlay` → `Media3Engine.play` → sesión → `AuroraSessionPlayer.handleSetPlayWhenReady` → `togglePlay`… Con la app cerrada, los toques del widget dejaban órdenes en cola mientras el controlador se conectaba; al llegar, el estado de la app y el de ExoPlayer no coincidían y cada orden de la app volvía a la app como si fuera de fuera, invirtiendo reproducir/pausa sin parar.
**Archivos:** `androidMain/player/AuroraSessionPlayer.kt`, `Media3Engine.kt`, `PlaybackService.kt`.
**Pruebas:** `desktopTest` pasa; el usuario confirmó en el celular que ya no se congela.

## 2026-10-06 — Android: pulido de los widgets (widgets, fase 5)
**Qué:**
- Estado vacío: con nada cargado (app cerrada, recién abierta o tras reiniciar) los widgets muestran la última canción con el botón "Continuar" (en 4×2/4×3 y 4×1 en lugar de los controles; en 2×2 el botón principal dice "Continuar" a TalkBack). Continuar retoma la cola guardada (o la última canción) sin abrir la app. Si nunca sonó nada: "Elige música en Aurora", que abre la app.
- Accesibilidad: descripción en todos los botones ("Reproducir", "Pausar", "Continuar", "Canción anterior", "Siguiente canción", "Me gusta"/"Quitar de Me gusta", "Aleatorio", "Portada de <título>") y en las filas de "A continuación" ("Reproducir <título>, de <artista>").
- Selector de widgets: nombre y descripción corta; en Android 15+ vista previa generada con el widget real y una canción de ejemplo (`providePreview` + `setWidgetPreviews`, una vez por versión: `PREVIEWS_VERSION`); en Android 12–14 `previewLayout` (plantillas XML con el estilo Aurora); en Android 11 o anterior `previewImage`. Tamaños: Reproductor 4×2 (mín. 250×110 dp, se agranda a 4×3), Barra 4×1 (mín. 250×40, solo a lo ancho), Portada 2×2 (mín. 110×110).
**Archivos:** `androidMain/widget/WidgetUi.kt` (`ContinueButton`, `restingNow`), `WidgetState.kt` (`resting`, `preview()`), `WidgetUpdater.kt` (`publishPreviews`), `PlayerWidget.kt`, `BarWidget.kt`, `CoverWidget.kt`, `res/layout/widget_preview_*.xml` y `res/drawable/widget_preview_*.xml` (nuevos), `res/xml/widget_*.xml`.
**Pruebas:** `desktopTest` pasa; APK instalado; tras instalar, los 3 widgets se redibujan sin errores en logcat.
**Pendiente:** pruebas finales del usuario (temas claro/oscuro y Material You, 4×2 ↔ 4×3, reinicio, Me gusta y Aleatorio iguales en todos lados); la barra de progreso que tarda en aparecer.

## 2026-10-06 — Android: widgets con los temas, formas y Material You (widgets, fase 4)
**Qué:**
- Los 3 widgets siguen el tema de la app con los colores, radios y bordes de la maqueta (`WidgetStyle` en `WidgetTheme.kt`): Aurora (degradado y énfasis de la portada), Póster (borde de 2,5 dp), Pétalo, Seda (borde fino), Carbono, Estadio y Bruma.
- Forma de la portada recortada en el bitmap (`shapeCover`): Pétalo arco, Seda círculo, Carbono esquinas cortadas, Póster recta y los demás redondeada (Estadio 6 dp, Aurora/Bruma 14 dp). Las de "A continuación" usan la mitad del radio. En 2×2 la portada ocupa todo, sin forma propia.
- Botón principal: círculo por defecto, cuadrado en Póster, esquinas cortadas en Carbono y paralelogramo (más ancho) en Estadio (`widget_play_*`).
- Fuentes del sistema: Aurora y Bruma sans-serif negrita; Póster sans-serif-black en minúsculas; Pétalo y Seda serif cursiva; Carbono y Estadio sans-serif-condensed en mayúsculas (el título).
- Ajustes › Apariencia › Widgets › "Estilo de los widgets": "Igual que la app" o "Colores del fondo de pantalla" (`widgetsWallpaper`, clave `pref.widgets_fondo`). Material You con `GlanceTheme.colors` en Android 12+ (claro y oscuro solos); en versiones anteriores se ve como Aurora.
- Cambiar el tema o el estilo vuelve a dibujar todos los widgets al instante.
**Archivos:** `androidMain/widget/WidgetTheme.kt` (nuevo), `WidgetUi.kt`, `PlayerWidget.kt`, `BarWidget.kt`, `CoverWidget.kt`, `WidgetState.kt`, `WidgetUpdater.kt`, `res/drawable/widget_play_square.xml`, `widget_play_cut.xml`, `widget_play_parallelogram.xml` (nuevos), `data/Prefs.kt`, `screens/SettingsScreen.kt`.
**Pruebas:** `desktopTest` pasa; APK instalado; captura en el celular con el tema Póster (los 3 widgets bien).
**Notas:** One UI redondea las esquinas de los widgets con su propio radio, así que en Póster (4 dp) se ven más redondeadas que en la maqueta.
**Pendiente:** ver los demás temas y Material You en el celular.

## 2026-10-06 — Android: widgets 4×3, Barra 4×1 y Portada 2×2 (widgets, fase 3)
**Qué:**
- "Aurora · Reproductor" al agrandarlo (desde 260 dp de alto; en Samsung 4×2 mide 206 dp y 4×3 unos 310 dp): portada de 84 dp con título, artista y progreso arriba; Aleatorio, anterior, reproducir/pausa, siguiente y Me gusta en medio; abajo "A CONTINUACIÓN" con las 2 siguientes (portada pequeña, título · artista), que al tocarlas se reproducen (`play(cola, índice)` dentro de la misma cola). Sin más canciones: "No hay más canciones en la cola".
- "Aurora · Barra" (4×1): portada, título, artista, anterior, reproducir/pausa y siguiente.
- "Aurora · Portada" (2×2): la portada ocupa todo, degradado oscuro abajo, título, artista y reproducir/pausa abajo a la derecha.
- Piezas comunes en `WidgetUi.kt` (colores, botones, portadas redondeadas, fondos, estado vacío, receptores y acciones). Portadas de las 2 siguientes guardadas a 128 px (`widget_siguiente_*.jpg`; se borran las que ya no hacen falta).
- Se usa `SizeMode.Exact` (no `Responsive`): el widget se arma en el proceso con el tamaño real que da el lanzador. Al cambiar el tamaño se vuelve a dibujar enseguida (`onAppWidgetOptionsChanged`).
**Archivos:** `androidMain/widget/WidgetUi.kt`, `BarWidget.kt`, `CoverWidget.kt` (nuevos), `PlayerWidget.kt`, `WidgetUpdater.kt`, `WidgetState.kt`, `res/xml/widget_barra.xml` y `widget_portada.xml` (nuevos), `res/values/widget_strings.xml`, `androidApp/.../AndroidManifest.xml`, `androidApp/.../MainActivity.kt`.
**Pruebas:** `desktopTest` pasa; APK compilado.
**Pendiente:** la barra de progreso del widget sigue tardando en aparecer (el usuario lo deja para después); probar los 3 widgets en el celular.

## 2026-10-06 — Android: widget "Aurora · Reproductor" 4×2, tema Aurora (widgets, fase 2)
**Qué:**
- Widget con Jetpack Glance 1.2.0: portada grande redondeada a la izquierda (abre el reproductor), título y artista (también abren el reproductor), barra de progreso con tiempos, Me gusta, anterior, reproducir/pausa (círculo claro) y siguiente; logo pequeño de Aurora arriba a la derecha. Fondo en degradado a 140° desde el color oscuro de la portada; la barra y el Me gusta activo usan el énfasis de la portada (`accentOf`).
- Los botones actúan sin abrir la app (`ActionCallback` → `AuroraRuntime.get(context).player`). Si la app estaba cerrada, se crea el estado, se esperan hasta 7 s a que vuelva la cola y, si no vuelve, se usa la última canción.
- Lo que muestra se guarda (`WidgetStore`: SharedPreferences `aurora_widgets` y la portada en `widget_portada.jpg`, 512 px). Con el proceso muerto (p. ej. tras reiniciar) se muestra en pausa. Si nunca sonó nada: "Elige música en Aurora" (abre la app).
- Solo se dibuja al cambiar de canción, reproducir/pausar, Me gusta, Aleatorio, la cola, el tema o cuando se conoce la duración real; mientras suena y la pantalla está encendida, el progreso cada 15 s (con la pantalla apagada, nada) (`WidgetUpdater`). Si no hay widgets puestos no hace nada.
- **Arreglo de lentitud:** la primera actualización tardaba 20 s (en los registros: la canción sonó a las 13:59:02 y el widget cambió a las 13:59:22) porque la sesión de Glance va por WorkManager, que Android retrasa con la app en segundo plano. Ahora el widget se arma en el proceso (`GlanceAppWidget.compose`, vertical y horizontal) y se entrega con `AppWidgetManager.updateAppWidget`; si falla, se usa la sesión normal.
- Abrir el reproductor desde fuera: `AppState.requestPlayer()` (espera hasta 10 s a la cola) → `MobileApp` abre la capa del reproductor (o del video).
**Archivos:** `gradle/libs.versions.toml`, `composeApp/build.gradle.kts`, `androidMain/widget/PlayerWidget.kt`, `WidgetState.kt`, `WidgetUpdater.kt` (nuevos), `androidMain/res/` (íconos `widget_ic_*`, `widget_circle`, `xml/widget_reproductor.xml`, `values/widget_strings.xml`, nuevos), `androidMain/AuroraRuntime.kt` (`peek`, arranca el actualizador), `AppState.kt`, `MobileApp.kt`, `androidApp/.../AndroidManifest.xml`, `androidApp/.../MainActivity.kt`.
**Pruebas:** `desktopTest` pasa; APK instalado en el Samsung A35 y Android registra el widget.
**Pendiente:** que el usuario lo ponga en la pantalla de inicio y pruebe los botones (también con la app cerrada desde Recientes); fases 3–5.

## 2026-10-06 — Android: notificación y pantalla de bloqueo (fases 0 y 1)
**Qué:**
- Fase 0: el estado de la app (cola, Me gusta, aleatorio, ajustes) vive con el proceso (`AuroraRuntime`), no con la pantalla; la actividad solo lo muestra (`App(external = …)`). Contar reproducciones, guardar el punto para retomar y restaurar la cola pasaron de la pantalla a `AppState`. Se guardan el aleatorio (`aleatorio`) y la última canción (`ultima_cancion`).
- La sesión ve la cola de Aurora: `AuroraSessionPlayer` (`ForwardingSimpleBasePlayer` sobre ExoPlayer) reenvía siguiente, anterior (reinicia si van más de 3 s), aleatorio, reproducir/pausa y mover la barra al controlador de la app. Si Android pausa por su cuenta (llamada, otra app, auriculares), la app se entera (`setOnPlayingChanged`).
- Notificación de Media3 (`DefaultMediaNotificationProvider`) con Me gusta (izquierda) y Aleatorio (derecha): `SessionCommand` propios y `setMediaButtonPreferences`; el sistema solo los toma si admiten `SLOT_OVERFLOW`. Cambian al instante.
- Metadatos: título, artista, álbum, duración y portada JPEG de 512×512 (o la de Aurora), que se agrega sin cortar el sonido (`replaceMediaItem`). Video sin artista: solo el nombre.
- Ajustes › Reproducción › "Mostrar controles en la pantalla de bloqueo" (activado): apagado, la notificación es privada y su versión pública dice "Aurora · Reproduciendo".
- En pausa la notificación se puede descartar enseguida (`setForegroundServiceTimeoutMs(0)`). Ya no se pide POST_NOTIFICATIONS (comprobado: con el permiso negado la tarjeta aparece igual en Android 16).
**Archivos:** `AppState.kt`, `App.kt`, `data/Prefs.kt`, `screens/SettingsScreen.kt`, `components/Icons.kt`, `player/MediaEngine.kt`, `player/DefaultPlayerController.kt`, `androidMain/AuroraRuntime.kt` (nuevo), `androidMain/player/AuroraSessionPlayer.kt` (nuevo), `androidMain/player/PlaybackService.kt`, `androidMain/player/Media3Engine.kt`, `androidApp/.../MainActivity.kt`.
**Pruebas (Samsung A35, Android 16):** teclas multimedia (reproducir, siguiente, anterior con reinicio, pausa); Me gusta y Aleatorio desde la tarjeta; cerrar la app desde Recientes y seguir controlando; descartar en pausa; modo privado; notificación sin POST_NOTIFICATIONS.
**Pendiente:** ver la tarjeta con el teléfono bloqueado (lo prueba el usuario); widgets (fases 2–5).

## 2026-10-06 — Chips y textos en una línea, decoraciones detrás, sugerencias de carpetas (arreglo 6 de 6)
**Qué:**
- Los chips nunca parten su texto (`softWrap = false`); las filas de chips pasan a la línea siguiente (`FlowRow`): formatos, presets del ecualizador, opciones (Densidad, Al terminar la cola), botones de carpetas, Acerca de (chips y etiquetas) y Detalles de una pista.
- En el móvil los controles anchos (deslizadores y opciones) van debajo del nombre del ajuste ("Fundido" ya no se parte).
- Las etiquetas de las pestañas van en una línea y se achican un poco con texto grande (`FitText`).
- Tarjetas y chips con fondo transparente (Póster, Seda) pintan antes el fondo del tema: las decoraciones quedan siempre detrás y no se ven a través del texto (en Aurora no: su vidrio es a propósito).
- Las sugerencias de carpetas nunca incluyen WhatsApp, Telegram, capturas, cámara (DCIM), GIF ni grabaciones (`isSuggestibleFolder`). En Android no hay sugerencias (solo el selector del sistema) y el contador cuenta las carpetas reales (arreglos anteriores).
- Texto de "Evitar saturación": "Baja el volumen general lo justo si una banda sube".
**Archivos:** `components/Controls.kt` (`surface`, `opaqueBase`, `Chip`), `components/Common.kt` (`FitText`), `components/Rows.kt`, `components/Dialogs.kt`, `screens/SettingsScreen.kt`, `domain/FileNames.kt`.
**Pruebas:** `SuggestedFoldersTest`; capturas a 360 dp y 130 % en Póster y Carbono (Biblioteca, Sonido, Reproducción, Acerca de).

## 2026-10-06 — Ecualizador: se ve bien en el móvil y suena de verdad en Android (arreglo 5 de 6)
**Qué:**
- Editor: las 11 columnas (Pre + 10 bandas) se reparten el ancho con `weight`, Pre un poco separado; la curva usa los mismos centros y la misma altura útil que las perillas (con todo en 0 es una línea recta). Valores y frecuencias en una línea (10,5 sp, enteros en el móvil, tamaño de texto limitado a +15 % ahí), perillas de 22 dp y toda la columna responde al dedo. "Activado/Desactivado" en una línea.
- El aviso de saturación dice "el volumen general baja X dB" (no "el preamplificador", cuyo control va de −20 a +8) y solo aparece si alguna banda sube.
- Sin la línea naranja de la decoración de Carbono en el móvil. Textos de Sonido y Reproducción sin "VLC" en Android ("Audio con Media3").
- Elegir un preset en Ajustes › Sonido enciende el ecualizador (como en el reproductor).
- **Sonido real en Android:** `TenBandEq` (código común, 10 filtros peaking RBJ de una octava en las frecuencias de VLC + ganancia con la misma protección) dentro de un `AudioProcessor` de Media3 (`EqAudioProcessor`, PCM 16 bits y float) en el `DefaultAudioSink` del servicio. Nunca deja pasar muestras fuera de −1…1. Apagado no toca el audio.
**Por qué:** cada banda medía 44 dp fijos (484 dp en total, no cabían en 360 dp) y la curva calculaba sus posiciones con otro ancho; en Android el motor de Media3 no tenía ecualizador. El "32 dB" era real (VLC baja hasta 32 dB desde su +12) pero se leía como si el preamplificador saliera de su rango.
**Archivos:** `components/EqualizerEditor.kt`, `components/Backdrop.kt`, `screens/SettingsScreen.kt`, `audio/EqDsp.kt` (nuevo), `androidMain/player/EqAudioProcessor.kt` (nuevo), `androidMain/player/PlaybackService.kt`, `androidMain/player/Media3Engine.kt`.
**Pruebas:** `EqDspTest` (apagado/plano no cambia nada, +6 dB en 1 kHz sube 6 dB y no toca 62 Hz, cortes, sin recorte con todo al máximo, la protección evita el recorte del preset más grave); capturas a 360 dp y 130 %; en el celular: el procesador se configura con el audio real (44,1 kHz, 2 canales), recibe el preset y queda activo al encender el ecualizador.

## 2026-10-06 — Tarjetas de tema iguales (arreglo 4 de 6)
**Qué:** las tarjetas del selector de tema (Ajustes › Apariencia y bienvenida, mismo componente) miden siempre 120 dp de alto, en cualquier pantalla y tamaño de texto: cada tema usa su fuente pero con tamaño y alto de línea fijos (`LineHeightStyle` centrado y recortado), el nombre en 1 línea y la descripción en 2 como mucho, con "…". El tamaño de texto de Accesibilidad no cambia la tarjeta. Todas usan la forma de la app (la de cada tema se ve en la portada de muestra). Descripciones cortas nuevas. El título "TEMA" ya no aparece cortado (cada sección de Ajustes tiene su propio desplazamiento, arreglo 1).
**Por qué:** cada fuente (Fraunces, Cormorant, Bebas Neue…) tiene alturas distintas y la tarjeta no tenía alto fijo; el fondo interior de Póster usaba su forma cuadrada y se salía del borde redondeado.
**Archivos:** `screens/SettingsScreen.kt` (`ThemePreview`), `theme/Themes.kt`.
**Pruebas:** capturas a 360 dp con texto al 100 % y 130 % (Ajustes y bienvenida, temas Aurora, Bruma y Seda).

## 2026-10-06 — Móvil: el final de las listas ya no queda tapado (arreglo 3 de 6)
**Qué:** el relleno inferior de todas las listas se mide en vez de ser fijo: alto real del bloque de abajo (mini reproductor + pestañas + barra de navegación del sistema, de gestos o de 3 botones) + 16 dp. Cambia solo si el mini reproductor aparece o desaparece. Todo el bloque tiene fondo sólido, también el hueco entre el mini reproductor y las pestañas. El mini video flotante usa el mismo valor.
**Por qué:** el relleno era 160/96 dp fijo y no incluía la barra de navegación del sistema (≈48 dp con 3 botones); además el hueco de 10 dp sobre las pestañas era transparente.
**Archivos:** `MobileApp.kt`.
**Pruebas:** capturas a 360 dp y texto al 130 % (Canciones, Álbumes, Inicio, Ajustes › Biblioteca); en el celular (3 botones) Canciones, Álbumes y Artistas llegan al final con el último elemento completo.

## 2026-10-06 — Móvil: video en pantalla completa (arreglo 2 de 6)
**Qué:** pantalla completa nueva en el móvil (`FullscreenVideo`): arriba salir y título; al centro anterior, reproducir/pausa y siguiente; abajo progreso con tiempo actual y total y botón de salir; degradados oscuros; todo dentro de `safeDrawing` (barras del sistema y recorte de la cámara). Los controles se ocultan a los 3 s con fundido de 250 ms, tocar los muestra u oculta, no se ocultan en pausa ni mientras se arrastra la barra, y al pausar (también desde la notificación) reaparecen. Doble toque izquierda/derecha: −10 s / +10 s. Atrás sale de pantalla completa. En Android: modo inmersivo (`WindowInsetsControllerCompat`, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) y giro a horizontal si el video es horizontal (tamaño leído de Media3). Si pasa a sonar una canción, sale solo de pantalla completa. Sin artista, el título es solo el nombre del archivo.
**Por qué:** en Android la acción "pantalla completa" no estaba conectada (solo en escritorio), así que las barras del sistema tapaban la barra de progreso y no había forma de salir. El mini video "fantasma" era el SurfaceView de Media3, que no respeta la transparencia ni el recorte de Compose: ahora se usa `ContentFrame` con TextureView (media3-ui-compose).
**Archivos:** `components/FullscreenVideo.kt` (nuevo), `components/Video.kt`, `domain/FileNames.kt` (`videoCaption`), `player/MediaEngine.kt` (`videoSize`), `MobileApp.kt`, `androidMain/player/Media3Engine.kt`, `androidMain/NativeVideo.android.kt`, `androidApp/.../MainActivity.kt`, `gradle/libs.versions.toml`, `composeApp/build.gradle.kts`.
**Pruebas:** `VideoCaptionTest`; capturas en vertical y horizontal (en pausa, sonando y ocultos a los 3 s).

## 2026-10-06 — Móvil: botón Atrás y recordar la posición (arreglo 1 de 6)
**Qué:** Atrás ya no cierra la app: cierra diálogo/hoja → pantalla completa → panel Letra/Cola/Info → subpágina (Ajustes, álbum, artista) → reproductor o video → lista abierta → pestaña anterior → Inicio; en Inicio la app pasa a segundo plano (`moveTaskToBack`, la música sigue). El reproductor y el video son una capa encima: la pantalla de abajo no se destruye. Cada pestaña guarda su estado (`SaveableStateHolder`), cada categoría de la Biblioteca y cada álbum/artista tienen su propia lista y posición, cada sección de Ajustes su desplazamiento; cambiar el orden vuelve arriba. Las categorías quedan fijas arriba al bajar.
**Por qué:** el contenido se recreaba al abrir el reproductor (`None` → `null` en el estado de la animación), las listas guardaban la posición dentro de la pantalla y morían al cambiar de pestaña, y las categorías compartían una sola lista. Además, tocar un chip dentro de un encabezado fijo de la lista hacía que la lista se desplazara para "mostrarlo".
**Archivos:** `MobileApp.kt`, `AppState.kt`, `screens/LibraryScreen.kt`, `screens/SettingsScreen.kt`, `screens/PlayerScreen.kt`, `platform/Platform.kt`, `androidMain/platform/AndroidPlatform.kt`, `androidApp/.../MainActivity.kt`, `composeApp/build.gradle.kts`, `desktopTest/ScrollMemoryTest.kt` (nueva).
**Pruebas:** `ScrollMemoryTest` con 2.000 canciones (reproductor, pestañas, categorías); Atrás probado en el celular con adb.

## 2026-10-05 — Bienvenida y nombre del usuario
**Qué:** bienvenida de 4 pasos (nombre, carpetas de música, carpetas de videos, tema con transición de 600 ms), retoma el paso si se cierra la app y Atrás del sistema vuelve al paso anterior. Carpetas de música y de videos separadas: de las de música solo se toma audio y de las de videos solo video; cada carpeta se busca por separado en segundo plano y muestra cuántos archivos encontró. Saludo con nombre ("Buenas noches, Lila") en una línea que se achica o corta con "…"; tocarlo cambia el nombre. Fila "Tu nombre" en Ajustes. Se quitó el círculo "AL" en móvil y escritorio.
**Archivos:** `screens/Onboarding.kt`, `App.kt`, `data/SettingsRepository.kt`, `data/LibraryRepository.kt`, `AppState.kt`, `screens/SettingsScreen.kt`, `screens/HomeScreen.kt`, `screens/Greeting.kt`, `components/Common.kt`, `components/Dialogs.kt`, `desktop/Chrome.kt`, `desktop/DesktopViews.kt`.
**Android:** selector de carpetas del sistema (ACTION_OPEN_DOCUMENT_TREE) con el permiso guardado (takePersistableUriPermission); se recorren solo esas carpetas y sus subcarpetas con DocumentsContract, ya no todo el almacenamiento. Los datos se toman del índice de Android si el archivo está en él; si no, del propio archivo (MediaMetadataRetriever, con portada incrustada). Ajustes guardados con DataStore (migra lo que había en SharedPreferences). Las carpetas se muestran como "Almacenamiento interno/Music/Rock".
**Pruebas:** `OnboardingTest` (nombre de 20 caracteres, retomar paso, usuarios anteriores, carpetas separadas, saludo por hora).
**Pendiente:** probar en el celular; "Vigilar cambios" no funciona aún con carpetas del sistema en Android.

## 2026-10-05 — Móvil más ordenado (diseño "Aurora móvil")
**Qué:**
- Biblioteca: chips Canciones/Álbumes/Artistas/Listas/Videos con conteo, menú "Ordenar" (Título, Artista, Álbum, Año, Añadidas, Más escuchadas, Duración) con dirección, grupos A/B/C… o por año con índice lateral para saltar, lista o cuadrícula, Reproducir/Aleatorio. Álbumes y artistas abren su detalle.
- Inicio simplificado: Sigue escuchando (lo último que sonó), Videos musicales, Añadidas hace poco.
- Reproductor: Canción | Video arriba, tarjeta con "Desde…", título, me gusta y etiquetas (ánimo·BPM, formato, tonalidad, EQ activo, temporizador); Letra · Cola · Info abren un panel que sube desde abajo (letra karaoke con sincronía ±0,5 s y tamaño; cola reordenable con ⋮⋮; info con ecualizador rápido y "Apagar en"). Se arrastra hacia abajo o se toca fuera para cerrar.
- Ajustes es una pestaña: lista de las 7 secciones (3 + 4) con buscador y resumen; cada sección abre su subpágina.
- Barra inferior con 5 pestañas: Inicio, Videos, Buscar, Biblioteca, Ajustes.
- Android: fuera los audios de WhatsApp/Telegram, notas de voz, grabaciones, tonos y alarmas; miniaturas y cuadros de vista previa de los videos (MediaMetadataRetriever / loadThumbnail).
- La onda con marcas de letra NO se usa (decisión del usuario); se mantiene la barra de progreso.
**Por qué:** pedido del usuario: "que se vea todo más ordenado" en el móvil.
**Archivos:** `domain/Library.kt` (LibrarySort, sortedFor, groupFor), `domain/FileNames.kt` (isChatOrVoiceAudio), `screens/LibraryScreen.kt`, `HomeScreen.kt`, `PlayerScreen.kt`, `SettingsScreen.kt`, `VideoScreen.kt`, `components/Rows.kt`, `MobileApp.kt`, `desktop/NowPlaying.kt` (cola e info reutilizadas), `androidMain/platform/AndroidPlatform.kt`.
**Pendiente:** probar en el celular (APK instalado), ecualizador en Android, F5 corrección inteligente de datos.

---

## 2026-10-05 — Media3 en Android, primer APK e instalador de Windows

**Qué:**
- **Android con Media3**: `PlaybackService` (MediaSessionService + ExoPlayer: segundo plano, notificación, pantalla de
  bloqueo, foco de audio, pausa al desconectar auriculares) y `Media3Engine` (MediaController); video con `PlayerView`
  nativo (`NativeVideoView`). Permisos de servicio en primer plano y notificaciones.
- **Primer APK**: `dist/Aurora-0.3.0-debug.apk` (17 MB, `app.aurora.music`, minSdk 26, target 36).
- **Windows**: configuración de `.exe` y `.msi` (ícono, accesos directos, menú Inicio, actualización sobre la versión
  anterior), `build-windows.bat`, `docs/COMPILAR.md` y `dist/aurora-codigo.zip` para copiar a la PC.
- Ícono propio de la app (Android, Windows, Linux y ventana).

**Correcciones para compilar Android:** Gradle 9.5.1 → **9.8.0** (lo exige AGP 9.4); `compileSdk` 36 → **37**
(lo exige Compose 1.12; plataforma `android-37.0`); `ContextCompat` no estaba disponible → ejecutor propio.
jaudiotagger volvía a escribir en el registro en la versión empaquetada → referencia fija al Logger.

**Verificado:** `assembleDebug` correcto; el APK declara permisos, servicio `mediaPlayback` y fuentes; el paquete de
escritorio (`createDistributable`) arranca y escanea la música; 72 pruebas de escritorio en verde.

**Sin verificar todavía:** la app en un celular real (no hay dispositivo conectado) y el `.exe` (se genera en Windows).
Ecualizador en Android pendiente (VLC no se usa allí).

---

## 2026-10-05 — Ajustes por secciones, ecualizador sin saturación y Reproduciendo en tres columnas

Implementación de `files/Ajustes · Aurora.html` y `files/Reproduciendo · Aurora.html`, **sin la onda con marcas**
(pedido del usuario).

**Ajustes**
- 7 secciones en una lista vertical (↑ ↓), buscador que salta a la sección y resalta la fila, panel derecho oculto.
- Etiquetas cortas con pista de una línea y "?" para la explicación larga; formatos como chips.
- Biblioteca: carpetas, contadores, **Vigilar cambios** (detecta archivos nuevos con WatchService y vuelve a buscar),
  **Incluir videos**.
- Apariencia: 7 temas, **Color según la canción** (solo Aurora), **Luces de fondo**, **Densidad** cómoda/compacta.
- Sonido: **ecualizador de 10 bandas + preamplificador** (VLC) con curva en vivo, arrastre y teclado
  (flechas ±0,5, RePág/AvPág ±3, Inicio/Fin, 0), **18 presets** de VLC, **Evitar saturación** y **Normalizar volumen**.
- Reproducción: estado de VLC, **Fundido** 0–12 s, **Sin pausas**, **Recordar dónde quedé**, **Al terminar la cola**.
- Letras: descargar, **preferir .lrc**, letras guardadas (cantidad, tamaño, borrar).
- Accesibilidad: **tamaño del texto** 90–150 %, **letra más grande**, **alto contraste**, **reducir movimiento**,
  **foco reforzado**, **anunciar canciones** (región en vivo para lectores de pantalla) y lista de atajos.
- Acerca de: versión, licencia y licencias de terceros.
- Atajos nuevos: Ctrl+, (Ajustes) y Ctrl+K (buscar).

**Ecualizador: medición de saturación** (VLC escribe la salida a WAV y se cuentan muestras recortadas)
- Los presets de VLC tal cual recortan mucho: Rock 21,8 %, Graves 30 %, Auriculares 33 %.
- En VLC el preamplificador +12 = volumen original; en la app se muestra 0 dB = original.
- "Evitar saturación" baja el preamplificador según: 2,5 × banda grave más alta, 1,5 × aguda más alta y
  1,6 × las 3 bandas vecinas más subidas. Medido con 2 canciones reales: **0 % de recorte** en los presets probados.
  Costo: los presets fuertes suenan más bajos (se avisa cuánto); se puede desactivar.
- Las bandas son las reales de VLC 3: 31, 62, 125, 250, 500 Hz, 1, 2, 4, 8, 16 kHz.

**Reproduciendo (escritorio)**
- Ficha: portada, enlaces a artista/álbum, Me gusta, Lista, Video, Compartir; "Esta canción" (ánimo, BPM, tonalidad,
  formato, kHz, bits, kbps), **veces reproducida y última vez** (se cuentan a los 30 s), ecualizador con curva en
  miniatura y preset ◀ ▶, **Apagar en** 15 / 30 min / 1 h / al terminar la canción.
- Letra: origen, **sincronía ±0,5 s guardada por canción**, **A− / A+**, **Enfoque**, Guardar .lrc; girar la rueda deja
  de seguir la canción y aparece **Volver a la línea actual**.
- Panel derecho: **Cola** (desde qué lista, limpiar, arrastrar el asa para reordenar, quitar con ×),
  **Info** (pista n de m, formato, tamaño, ruta, añadida, veces) con **Abrir carpeta** y **Editar datos**,
  **Artista** (sus canciones y álbumes en la biblioteca y "Mezcla de este artista").
- **Editar datos**: título, artista, álbum, año y género; se guarda en la app y opcionalmente en las etiquetas del
  archivo (jaudiotagger); vuelve a buscar la letra con los datos nuevos.
- Ventana ≥ 1440: tres columnas; 1200–1439: el panel derecho pasa a un botón; < 1200: ficha reducida encima de la letra.

**Correcciones:** `ConcurrentModificationException` en la caché de portadas (podía congelar la interfaz) → cachés
con candado; curva del ecualizador desalineada; cifra de protección que no contaba el límite de VLC; chip cortado.

**Verificado:** 72 pruebas, 0 fallos (ecualizador, preferencias, estadísticas, desfase, cola editable, fin de cola,
reanudar, concurrencia de la caché). Capturas de Ajustes y Reproduciendo a 1920, 1440 y 1100 en `docs/capturas/`.

**Pendiente:** las preferencias de accesibilidad no se aplican todavía a cada animación del móvil; "Normalizar"
empieza a regir desde la siguiente canción (limitación de VLC).

---

## 2026-10-05 — Menú contextual: clic derecho sobre otra pista lo vuelve a abrir

**Qué:** con el menú de clic derecho abierto, otro clic derecho sobre otra canción o video no hacía nada (una capa
invisible tapaba la ventana y solo se cerraba con clic izquierdo). Ahora el menú contextual no lleva capa: la ventana
detecta los clics fuera del menú (`DesktopApp`, pase inicial de puntero) y lo cierra. Con clic derecho el evento sigue
hasta la pista de debajo, que abre su menú en la nueva posición; con clic izquierdo solo se cierra (no activa lo de
abajo, como en el sistema). Esc también lo cierra.

**Verificado:** prueba automática `ContextMenuTest` (clic derecho en una canción → menú; clic derecho en otra → menú de
esa otra; clic izquierdo fuera → cerrado y nada se reproduce; Esc → cerrado). 62 pruebas, 0 fallos.

---

## 2026-10-05 — Clic derecho, ventana de detalles y letra grande en el panel

**Qué:**
- **Menú contextual (clic derecho)** sobre cualquier canción o video: tarjetas de Inicio, tarjetas de video,
  filas y tablas de Biblioteca/Listas/Búsqueda, "A continuación", "Más videos" y la barra de reproducción.
  Aparece junto al cursor (sin salirse de la ventana). Opciones: Reproducir, Reproducir a continuación,
  Añadir a la cola, Me gusta, Añadir a una lista, (en listas propias) mover/quitar, **Ver detalles** y
  Mostrar en la carpeta. El botón ⋯ y el móvil usan la misma lista de opciones en hoja.
- **Ventana de detalles**: portada (o video con su tira de fotogramas), Reproducir / Me gusta / Añadir a una lista,
  y tipo, duración, álbum, artista, año, género, tempo, tonalidad, formato, calidad, tamaño, fecha en que se añadió,
  compositores, origen de la información y ubicación (seleccionable) con "Mostrar en la carpeta".
- **Cola**: "Reproducir a continuación" y "Añadir a la cola" (`PlayerController.enqueue`).
- **Letra grande en el panel "Reproduciendo"**: recuadro alto con la línea anterior, la actual con el relleno del
  karaoke y 3–5 siguientes, que suben con suavidad. El panel crece en pantallas grandes (300 → 350 → 400 dp desde
  1440 y 1700 dp) y la letra con él.

**Correcciones:** el recuadro de letra mezclaba el texto viejo y el nuevo al cambiar de línea → ahora es una lista
que se desplaza; el "♪" activo ahora se resalta.

**Verificado:** clic derecho sobre tarjeta de canción, video y fila de tabla; detalles de una canción y de un video
reales; panel de letra a 1920×1080 y 1280×800. 61 pruebas, 0 fallos.

---

## 2026-10-05 — Letras automáticas en modo karaoke (LRC + LRCLIB)

**Qué:**
- **Descarga automática** de la letra al empezar cada canción. Orden: archivo `.lrc` junto a la canción o etiqueta
  del archivo → caché local → **LRCLIB** (https://lrclib.net, libre y gratuito).
  En LRCLIB: búsqueda exacta (título, artista, álbum, duración) y, si falla, búsqueda por título y artista
  eligiendo la versión **sincronizada** con la duración más parecida (±8 s). Se limpian adornos del título
  ("(Versão Remasterizada)", "(En Vivo…)", "feat."). Reintentos cuando LRCLIB está ocupado (503/429).
- **Formato LRC completo**: varias marcas por línea, milisegundos, `[offset:]` y **LRC mejorado** con tiempos por palabra.
- **Karaoke en movimiento**: la línea activa se rellena con el color del tema mientras se canta (palabra por
  palabra si hay tiempos por palabra; si no, repartido a lo largo de la línea). La posición se interpola por fotograma.
- Estado visible ("Letra sincronizada de LRCLIB", "Buscando la letra…", "Sin letra") y botones **Buscar de nuevo**
  y **Guardar .lrc** (escribe el archivo junto a la canción para usarlo en otros reproductores).
- Caché en `~/.cache/aurora/letras/` (funciona sin conexión). "No encontrada" se reintenta a los 3 días;
  un fallo de red no se guarda como "no encontrada".
- Ajustes → Letras: activar o desactivar la descarga automática (privacidad).

**Verificado:** 15 de 15 canciones reales del usuario con letra sincronizada (0,4–6 s cada una, luego desde caché);
karaoke capturado en dos momentos mostrando el avance del relleno. 60 pruebas, 0 fallos.

**Pendiente:** corrección de título/artista (F5) para archivos sin etiquetas, que hoy no encuentran letra.

---

## 2026-10-05 — Cambio Canción/Video automático y video en segundo plano

**Qué:**
- **Selector "Canción | Video"** en el reproductor (móvil), en "Reproduciendo" y en la vista de video (escritorio).
  "Video" muestra la imagen; "Canción" muestra portada y letra mientras el video **sigue sonando en segundo plano**.
  En canciones sin video aparece "Sin video" deshabilitado.
- **Cambio automático**: con el reproductor abierto, si la cola pasa de una canción a un video se muestra el video,
  y si pasa a una canción se vuelve a portada y letra. Si el usuario eligió "Canción" para un video, los
  siguientes videos no se abren solos (se respeta el segundo plano).
- **Mini video flotante** (picture-in-picture dentro de la app): al navegar por otras secciones con un video sonando
  aparece en la esquina con imagen en vivo, progreso, pausa, ampliar y cerrar (al cerrarlo, el sonido sigue).
  En escritorio solo aparece si el panel derecho está oculto (si no, el video se ve en el panel).

**Verificado (motor VLC real, archivos del usuario):** cola canción → video con el reproductor abierto cambia sola
a video; "Canción" deja el video sonando (posición 11 s → 17 s); en Inicio aparece el mini video; en móvil, cerrar el
video deja el mini video sobre el mini reproductor con el sonido activo. 51 pruebas, 0 fallos.

**Pendiente:** en Android el segundo plano con la pantalla apagada necesita Media3 + MediaSessionService (próxima fase).
En escritorio el sonido sigue con la ventana minimizada (VLC no se detiene).

---

## 2026-10-05 — Listas mixtas (canciones y videos) y vista previa de videos

**Qué:**
- **Listas mixtas**: una lista puede tener canciones y videos en el orden que el usuario quiera.
  Los videos se añaden igual que las canciones (⋯ en la tarjeta del video, en "Más videos", y "Añadir a una lista"
  en la vista del video). En las filas, los videos muestran miniatura 16:9 y la etiqueta VIDEO.
  Al reproducir la lista, la cola pasa de canción a video y viceversa (el video se ve en el panel derecho o con V).
- **Miniaturas reales**: VLC (sin sonido) toma fotogramas al 15, 35, 55 y 75 % de cada video; se reducen a 480 px
  y se guardan en `~/.cache/aurora/miniaturas/` (se regeneran si el archivo cambia).
- **Vista previa**: en escritorio, al pasar el cursor por un video se recorren esos momentos con una barra de
  segmentos; en móvil, cada video de la sección Videos muestra una tira de 4 fotogramas.

**Por qué:** pedido del usuario: combinar audio y video en una lista y reconocer cada video sin abrirlo.

**Archivos:** `desktopMain/.../VideoThumbnailer.kt`, `DesktopMediaSource.kt` (miniatura como portada del video),
`platform/Platform.kt` (`loadPreviewFrames`), `components/Cover.kt` (`PreviewCache`), `components/Common.kt`
(`VideoThumb`, `VideoStoryboard`, `VideoCard`, `VideoBadge`, `RowArt`).

**Verificado:**
- Miniaturas de los videos reales: 4 fotogramas distintos por video, ~1,3 s la primera vez y 6 ms desde la caché.
- Lista mixta creada con 3 canciones y 2 videos: orden respetado y etiquetas VIDEO visibles.
- 51 pruebas, 0 fallos. Capturas en `docs/capturas/`.

---

## 2026-10-05 — Reproductor de video, listas propias y audio sin saturación

**Qué:**
- **Audio sin saturación.** Causa encontrada: el sistema de sonido (WirePlumber) reconocía a Aurora como "VLC"
  y le aplicaba el volumen guardado de la app VLC (195 %); el flujo sonaba al 125 % (+5,8 dB) y recortaba.
  Arreglo: identidad propia ante PulseAudio/PipeWire (`application.name = Aurora`, `application.id = app.aurora`),
  volumen tope 100 % (0 dB, sin ganancia) reaplicado al arrancar cada pista aunque el sistema restaure otro,
  remuestreo speex calidad 10 y sin estiramiento de tiempo. Medido: flujo de Aurora a 100 % / 0,00 dB.
- **Reproductor de video** (escritorio, VLC): los fotogramas se reciben en memoria y se dibujan con Compose,
  así el video toma la forma del tema y lleva controles propios encima (reproducir, progreso, tiempo, HD,
  pantalla completa). Modo cine con panel "Más videos"; pantalla completa real de la ventana (F / Esc);
  "Solo audio" desactiva la imagen sin cortar el sonido; video en miniatura en el panel derecho.
  Móvil: pantalla de video con "Más videos" y botón de video en el mini reproductor.
- Si VLC no puede decodificar un video, la app avisa con el comando para instalar el complemento.
- **Listas propias**: crear (lateral "+", Biblioteca → Listas → "Nueva lista", o desde una canción),
  añadir canciones (⋯ en cualquier fila, botón en la barra de reproducción y en el reproductor),
  quitar, mover arriba/abajo, renombrar, borrar y "guardar como lista propia" una mezcla automática.
  Se guardan junto con **Me gusta** (ya no se pierden al cerrar).
- **Hoja de opciones** de canción (spec §2.6): Me gusta, Añadir a una lista, mover/quitar en listas, Compartir.
- Atajos: no se activan mientras se escribe en un campo; un clic fuera del campo los recupera.

**Por qué:** pedido del usuario: video, crear listas y que el audio dejara de oírse saturado.

**Archivos principales:** `player/MediaEngine.kt` (antes AudioEngine), `VlcEngine.kt`, `DefaultPlayerController.kt`,
`components/Video.kt`, `components/Dialogs.kt`, `data/PlaylistRepository.kt`, `AppState.kt`,
`desktop/DesktopViews.kt` (`DesktopVideo`), `desktop/Chrome.kt` (Más videos), `screens/VideoScreen.kt`.

**Correcciones durante la fase:**
- El VLC del equipo no tenía decodificador H.264 → se instaló `vlc-plugin-ffmpeg` (y la app ahora lo detecta).
- La imagen llegaba con relleno (1920×1090) → se recorta al tamaño real (1920×1080).
- En "Solo audio" se colaba un fotograma tardío → se descarta.
- Enter en el diálogo de nombre llegaba dos veces → solo se procesa al bajar la tecla.
- Espacio dentro del buscador pausaba la música → los atajos se ignoran mientras se escribe.
- Las listas nuevas no aparecían hasta reiniciar la vista → se recalculan al cambiar.

**Verificado:**
- 50 pruebas, 0 fallos (incluye listas, Me gusta, codificación, y reproductor con motor falso).
- Con archivos reales: MP3 a 100 % / 0 dB con identidad "Aurora"; MP4 1080p con fotogramas 1920×1080;
  "Solo audio" sin imagen y sin cortar el sonido; reactivar recupera la imagen.
- Capturas fuera de pantalla de modo cine, pantalla completa, listas, diálogos y móvil → `docs/capturas/`.

**Pendiente:**
- Video y audio real en Android (Media3) e iOS.
- Subtítulos .srt y elegir calidad/pista de audio del video.
- Reordenar listas arrastrando (hoy: "Mover arriba/abajo").

---

## 2026-10-05 — Música real, ajustes de carpetas, 7 temas y versión de escritorio

**Qué:**
- **Ajustes** (avatar o engranaje en móvil; "Ajustes" en el lateral de escritorio):
  carpetas de música y videos (añadir con el selector del sistema o escribiendo la ruta, quitar, volver a buscar),
  selector de **tema** con vista previa real, estado del audio y "Acerca de".
- **Escaneo real**: carpetas y subcarpetas, etiquetas con jaudiotagger (título, artista, álbum, año, género, BPM,
  letra, formato, kbps, portada incrustada), respaldo por nombre de archivo ("Título - Artista (320).mp3"),
  `.lrc` junto a la canción, duración de MP4. Portadas reducidas a 512 px en caché.
- **Audio real en escritorio con VLC** (vlcj): reproducir, pausar, saltar, volumen guardado, siguiente al terminar.
- **7 temas**: Aurora, Póster, Pétalo, Seda, Carbono, Estadio y Bruma, con sus colores, formas (arco, círculo,
  esquinas cortadas, paralelogramo), 13 fuentes OFL, decoraciones de portada y de fondo. Se guarda el tema elegido.
- **Interfaz según el dispositivo** (`FormFactorRules`): en PC, diseño de escritorio de 3 columnas (lateral 232,
  panel 300, barra 86) con tamaños de letra de escritorio; en móvil, diseño de teléfono. Ventana 1280×800,
  mínimo 960×600; panel flotante entre 1024 y 1279 dp; lateral de íconos bajo 1024 dp. Atajos de teclado.
- **Mezclas automáticas** para la biblioteca real: Añadidas hace poco, Descubrimientos, Lo mejor de (artistas), Me gusta.
- Android: escaneo con MediaStore, ajustes con SharedPreferences y petición de permisos (sin compilar: falta SDK).

**Por qué:** pedido del usuario: encontrar su música, elegir carpetas, corregir que en PC todo se veía grande
y desproporcionado (antes se usaba el diseño de teléfono estirado) y añadir los 7 temas de `files/`.

**Archivos principales:** `App.kt`, `AppState.kt`, `MobileApp.kt`, `desktop/*`, `theme/*`, `platform/*`,
`data/SettingsRepository.kt`, `data/LibraryRepository.kt`, `player/DefaultPlayerController.kt`,
`desktopMain/.../DesktopMediaSource.kt`, `VlcAudioEngine.kt`, `Mp4.kt`, `screens/SettingsScreen.kt`.

**Correcciones durante la fase:**
- Portadas incrustadas de 1200×1200 llenaban la memoria → se reducen a 512 px.
- Videos con duración 0 → lector de la caja `mvhd` de MP4.
- Barra de pestañas transparente dejaba ver el contenido → fondo opaco.
- Chips de orden cortados en escritorio → fila desplazable.

**Verificado:**
- 43 pruebas, 0 fallos (`./gradlew :composeApp:desktopTest`).
- Escaneo de `~/Music` y `~/Videos` de este equipo: 156 canciones con etiquetas y portada + 10 videos en < 1 s.
- VLC reproduce un MP3 real (posición avanza, el salto funciona).
- Capturas fuera de pantalla de los 7 temas en escritorio (Inicio y Reproduciendo) y móvil (Inicio y Reproductor),
  y de la biblioteca real a 1280, 1100 y 980 px → `docs/capturas/`.

**Pendiente / sin verificar:**
- Reproducción de **video** (se listan, pero al tocarlos se avisa que llega en la próxima fase).
- Android sin compilar (sin SDK); audio real en Android (Media3) e iOS pendientes.
- Las listas propias (crear/añadir) y "Me gusta" aún no se guardan al cerrar.

---

## 2026-10-05 — Fase 1: documentación y esqueleto del proyecto

**Qué:**
- Se eligió **Kotlin Multiplatform + Compose Multiplatform** (Android, escritorio, iOS) y licencia **GPL-3.0**.
- Se crearon `ARQUITECTURA.md`, `BITACORA.md`, `README.md` y `LICENSE`.
- Proyecto Gradle: Kotlin 2.4.20, Compose Multiplatform 1.12.1, AGP 9.4.1, Gradle 9.5.1, JDK 21.
- Tema Aurora (spec §4–6): paleta, medidas, curvas de animación, fuentes Syne y DM Sans (OFL, incluidas en el proyecto).
- Sistema de color (spec §3): `moodFromBpm`, `extractAccent`, `buildPalette`; colores animados 1,2 s.
- Componentes: fondo con 3 luces animadas por tempo (se detienen en pausa), vidrio, portadas, botones con
  escala de pulsación, barra de progreso táctil, ecualizador, filas, mini reproductor, pestañas, avisos, íconos propios.
- Pantallas: Inicio, Buscar, Biblioteca (Canciones / Álbumes / Artistas / Géneros / Listas, orden por título, año
  y fecha de añadido), **Videos (sección aparte)**, Lista, Reproductor y **Letra karaoke** sincronizada.
- Dominio: modelos, `MediaType.fromFileName` (separa audio de video), agrupación/orden de biblioteca,
  lector de letras LRC (`parseLrc`), reglas de cola (`QueueRules`).
- Reproductor: interfaz `PlayerController` con `expect/actual`; por ahora un reproductor **simulado** en todas las plataformas.
- 26 pruebas unitarias (color, biblioteca, LRC, cola).

**Por qué:** dejar la base y el diseño listos antes de conectar la reproducción real.

**Decisiones:**
- PixelPlayer se usa solo como inspiración: su licencia es propietaria desde 2026-05-12 (ADR-2).
- Sin Material Design para una estética única (ADR-4).
- El objetivo Android se activa solo si hay SDK, para poder compilar el escritorio sin él (ADR-5).
- Navegación con estado simple en `App.kt`; se migrará a `navigation-compose` en F3.

**Correcciones durante la fase:**
- La letra no se desplazaba a la línea activa: ahora el relleno superior es el 36 % del alto y se desplaza al ítem activo.
- El chip seleccionado perdía el fondo tras tocarlo: la escala de pulsación ahora va por fuera del recorte y del fondo.

**Verificado:**
- `./gradlew :composeApp:desktopTest` → 26 pruebas, 0 fallos.
- Interfaz renderizada fuera de pantalla (Inicio, Reproductor, Letra, Biblioteca, Videos) → capturas en `docs/capturas/`.

**Pendiente / sin verificar:**
- **Android no se compiló**: esta máquina no tiene SDK de Android. Instalar Android Studio (o el SDK) y
  ejecutar `./gradlew :androidApp:assembleDebug`.
- **iOS no se compiló**: requiere una Mac con Xcode (ver `iosApp/README.md`).
- Fase 2: escaneo real y reproducción nativa de audio y video.
