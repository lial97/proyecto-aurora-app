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

865 toques en 89 pantallas y ventanas: ninguna caída y ningún botón sin efecto. Los fallos que encontraron las pruebas están arreglados y cada uno tiene su prueba.

## Arreglado

| Fallo | Comprobado en el A35 |
|---|---|
| ▶ no sonaba después de terminar la cola | Sí |
| Un archivo que no se puede reproducir detenía la cola (ahora avisa y salta; tras 10 seguidos se detiene) | Sí |
| Temporizador "Al terminar la canción": con Siguiente, con Repetir y en la última de la cola | Sí (la última de la cola, solo con prueba automática) |
| Aleatorio repetía canciones y no terminaba; ignoraba "Reproducir a continuación"; "Anterior" iba a otra | Sí (el final de la cola y "Reproducir a continuación", solo con prueba automática) |
| "Repetir" no se recordaba | Solo con prueba automática |
| "#" salía dos veces en el índice de Biblioteca | Sí |
| Campos de texto sin nombre para TalkBack; el "%" cortado con letra grande | Solo con prueba automática los campos; el "%" no se volvió a capturar |
| PC: "Vigilar cambios" no veía las carpetas nuevas | No aplica |
| PC: sin duración en opus, aac, alac, mkv, webm, avi y ts; sin datos en opus y alac | No aplica |
| PC: los wav no guardaban los datos, o los perdían al guardarlos | No aplica |
| PC: en ogg, mover la barra caía varios segundos más adelante | No aplica |

**Cómo funciona ahora el aleatorio:** la cola se mezcla de verdad al activarlo (`QueueRules.shuffledFrom`), así que "A continuación" es lo que va a sonar. Al desactivarlo vuelve el orden original, que también se guarda al cerrar la app.

## Límites que quedan

- PC: en opus y aac los datos corregidos se guardan en Aurora, no dentro del archivo. WAV no admite el tempo.
- Android: si el sistema cerró Aurora, los auriculares y la tarjeta del sistema no pueden reanudar (falta `onPlaybackResumption`). Los widgets sí.
- iOS: solo hay un esqueleto y no compila.

## Lo que estas pruebas no cubren

Notificación, pantalla de bloqueo, widgets, ventanita de video, permisos y Windows. En el A35 se prueba a mano o por USB.
