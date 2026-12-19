# Pruebas automáticas de Aurora

```bash
bash scripts/probar-todo.sh            # rápidas, para cada cambio
bash scripts/probar-todo.sh completo   # antes de publicar
bash scripts/probar-todo.sh robot      # toca todos los botones de la app
```

El código está en `composeApp/src/desktopTest/kotlin/app/aurora/robot/`:

- `RobotTest`: abre las pantallas y ventanas, en celular y escritorio, y toca cada control con la app recién abierta.
- `BehaviorTest`: lo que el usuario espera (cola, aleatorio, temporizador, ajustes que se recuerdan), con un motor falso que sigue las reglas del de Android.
- `RealFilesTest`: archivos de verdad en los 19 formatos admitidos y, en `completo`, VLC sonando en silencio.

**Fallos conocidos:** cada uno tiene su prueba con `knownBug(...)`. No rompe la suite; cuando se arregla, la prueba pide quitar la marca. Para verlos fallar: `AURORA_FALLOS=1 ./gradlew :composeApp:desktopTest`.

# Informe del 2026-12-19 (0.5.5)

865 toques en 89 pantallas y ventanas: ninguna caída y ningún botón sin efecto (los 14 avisos eran tocar el fondo de una ventana, un campo que ya tenía el cursor o una sección ya abierta). Se recuerdan todos los ajustes, la cola y la posición.

## Fallos comprobados (con una prueba; el 9 se midió con VLC y el 14 se ve en una captura)

**Graves**
1. ▶ después de terminar la cola no suena en Android: la pantalla dice que suena, pero al terminar se descargó la canción (`Media3Engine.stop`). En escritorio sí funciona.
2. Un archivo dañado detiene toda la cola en vez de pasar a la siguiente.
3. Temporizador "Al terminar la canción":
   - con Siguiente avisa "Pausado" y sigue sonando;
   - con Repetir no pausa nunca;
   - si era la última de la cola, queda activo y pausa la próxima que se ponga.

**Medios**
4. Aleatorio elige al azar cada vez: repite canciones, no respeta "Detener" al acabar la cola y una sola canción se repite sin fin.
5. "Reproducir a continuación" no se cumple en aleatorio, aunque el aviso lo promete.
6. "Anterior" en aleatorio va a otra canción, no a la que sonaba.
7. Escritorio: "Vigilar cambios" no ve las canciones copiadas en una carpeta creada después de abrir Aurora.
8. Escritorio: en opus y aac no se leen ni se guardan los datos; en wav no se guardan y se leen con un símbolo de más.
9. Escritorio: en ogg, mover la barra cae varios segundos más adelante (pedir 40 s dio 49 s).

**Menores**
10. "Repetir" no se recuerda al cerrar la app (Aleatorio sí).
11. Escritorio: opus, aac, mkv, webm, avi y ts salen sin duración hasta reproducirlos.
12. El índice de Biblioteca muestra "#" dos veces si hay títulos en otros alfabetos o con símbolos.
13. Los campos de texto de las ventanas no tienen nombre para lectores de pantalla (TalkBack).
14. Con letra al 150 %, el tamaño de la letra de la canción pierde el "%".

## A medias o en riesgo (leído en el código, sin comprobar en un teléfono)

- ExoPlayer no usa `setWakeMode`: con la pantalla apagada, algún teléfono podría cortar la música.
- Tras un cierre de Android, los auriculares y la tarjeta del sistema no pueden reanudar (falta `onPlaybackResumption`).
- iOS: solo hay un esqueleto y no compila.

## Lo que estas pruebas no cubren

Notificación, pantalla de bloqueo, widgets, ventanita de video, permisos, Media3 real y Windows. Hace falta un teléfono por USB o un emulador de Android (no está instalado).
