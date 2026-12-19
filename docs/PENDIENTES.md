# Pendientes

Ideas ya investigadas para hacer más adelante.

## Corregir los datos de las canciones automáticamente

**Estado (2026-12-19):** etapa 1 hecha en la 0.5.5 (detalle y cambios sobre este plan en `BITACORA.md`); falta probarla en el A35. La etapa 2, sin empezar. Antes de empezar, revisar de nuevo los límites y precios de los servicios: son de esta fecha.

### Contexto

Aurora ya corrige canciones a mano con MusicBrainz ("Corregir datos"), una por una. Se quiere que lo haga sola, en segundo plano y a 1 canción por minuto. Se activa al instalar (casilla) o en Ajustes › Biblioteca. La corrección a mano se queda igual.

**Decidido con el usuario:**
- Aplica sola las coincidencias seguras, con opción de deshacer. Las demás quedan para revisar.
- Solo revisa las canciones dudosas (sin artista o "00000.mp3").
- Primero por nombre. El reconocimiento por sonido va en una segunda etapa.

### ¿Funcionaría con 100 millones de usuarios?

**Así como está, no. Para empezar, sí.** Limitar a 1 por minuto protege a cada usuario, pero todos comparten el mismo servicio gratuito.

| Usuarios con la búsqueda activa a la vez | Peticiones por segundo | Qué hace falta |
|---|---|---|
| 1.000 | 17 | Nada: MusicBrainz directo |
| 18.000 | 300 | Es **todo** lo que MusicBrainz atiende en el mundo: hay que cambiar mucho antes |
| 1 millón (1 % de 100 millones) | 16.700 | Servidor propio |

- **Servidor propio (no se hace ahora):** copia de la base de MusicBrainz (datos principales CC0, descargables) y caché de respuestas. Una canción repetida entre usuarios se busca una sola vez.
- **Cuándo:** al acercarse a unos 1.000 usuarios activos a la vez conviene avisar a MusicBrainz y empezar a prepararlo.
- **Preparación:** la dirección del servicio ya está en una sola constante (`MetadataRepository.BASE`). Cambiarla en una actualización basta.
- **Si Aurora gana dinero:** AcoustID cuesta 50–500 €/mes (1 a 150 millones de búsquedas) y MetaBrainz pide un plan comercial, desde 100 USD/mes para apps populares.

### Qué se necesita

| | Etapa 1: por nombre | Etapa 2: por sonido |
|---|---|---|
| Servicio | MusicBrainz y Cover Art Archive | Además, AcoustID |
| Cuenta o clave | Ninguna | **El dueño de Aurora:** registrar Aurora en acoustid.org. **Cada usuario:** conectar su cuenta gratuita (obligatorio desde el 1-ene-2027) |
| Programas | Ninguno | `fpcalc` en el PC; en Android, compilar Chromaprint con el NDK (no está instalado) |
| Costo | 0 | 0 mientras no sea comercial |

### Etapa 1: automático por nombre (Android y escritorio)

**1. Decidir si una coincidencia es segura** — `domain/AutoFix.kt` (nuevo, función pura)
- Con artista deducido del archivo (`guessFromFileName`): mismo título y artista (`cleanTitle` + `folded`) y duración a ±5 s. También prueba el orden "Artista - Título".
- Sin artista: solo si el nombre del archivo contiene el título y el artista del resultado, y la duración coincide. El título solo no basta, por las versiones de otros cantantes.
- Si el nombre son solo números, no consulta: pasa directo a "por revisar".

**2. Cola en segundo plano** — `data/AutoFixRepository.kt` (nuevo)
- Reutiliza `tracksNeedingFix()`, `MetadataRepository.recordings()/rank()` y el patrón de `lookUpArtistGenres()` (reintento a los 10 min sin conexión).
- Una canción por minuto, con inicio al azar: MusicBrainz bloquea apps que consultan todas a la misma hora.
- Guarda el resultado por canción (corregida, por revisar, deshecha) y no la vuelve a consultar.
- Trabaja con Aurora abierta o sonando; sigue donde quedó al volver. No despierta el celular.

**3. Aplicar y deshacer** — `AppState.kt`, `EditsRepository.kt`
- Ruta callada nueva, sin `editTrack()` ni `applyMetadata()`: esas muestran avisos y cargan la letra, y cambiarían la de la canción que está sonando.
- Guarda datos y portada solo en la app; **nunca modifica el archivo**.
- Antes guarda la corrección anterior. "Deshacer" la restaura y hace `library.rescan(quiet = true)`.

**4. Pantallas**
- **Configuración inicial**, paso "Tu música" (`Onboarding.kt`, `FolderStep` de audio): casilla **"Corregir los datos de mis canciones automáticamente"**, sin marcar, con la nota "Se envían el título y el artista a MusicBrainz". No agrega pasos.
- **Ajustes › Biblioteca › Datos de las canciones** (`SettingsScreen.kt`): interruptor **"Corregir automáticamente"** con el avance ("12 corregidas · 3 por revisar"). "Revisar" sigue siendo la forma manual.
- **Diálogo "Revisar"** (`Dialogs.kt`, `TracksToFix`): se suma "Corregidas automáticamente", con "Deshacer" en cada una.
- Preferencia `autoFix` en `Prefs.kt`, apagada de fábrica. Quien ya tiene Aurora la activa en Ajustes.

**5. Textos y detalles**
- `web/privacidad.html`, `docs/MANUAL.md` (hoy dice "solo cuando tú lo pides") y `BITACORA.md`.
- El User-Agent dice "Aurora/0.3": pasa a usar `APP_VERSION`.

### Etapa 2: reconocer por sonido (después de que el usuario apruebe la 1)

1. **Conectar cuenta:** botón en Ajustes que abre acoustid.org con `openUrl`; el usuario aprueba y Aurora guarda su clave (`user/request_link` y `link_status`).
2. **Escritorio:** `fpcalc` 1.6.2 dentro de los instaladores de Linux y Windows.
3. **Android:** Chromaprint con el NDK, reutilizando la decodificación de `decodeForTempo` (hoy lee 20 s del medio; la huella usa los primeros 120 s).
4. Se usa solo en lo que la etapa 1 dejó por revisar. La huella da la grabación de MusicBrainz; el resto es el mismo camino. También habrá un botón en "Corregir datos".

### Verificación

- **Pruebas nuevas:** `AutoFixTest` (segura, versión de otro artista, orden invertido, duración distinta, solo números) y cola con `HttpClient` falso: ritmo de 1 por minuto, sin conexión, no repetir, deshacer, y que la letra de la canción que suena no cambie.
- `./gradlew :composeApp:desktopTest`, incluida `OnboardingFlowTest`.
- **En el PC, con una copia de canciones reales:** contar cuántas corrige bien, cuántas deja por revisar y que no haya ninguna mal. Comprobar que los archivos no cambian.
- **En el A35:** compilar e instalar el APK; probar la casilla, el interruptor y "Deshacer". Después, esperar la confirmación del usuario antes de la etapa 2.

### Fuentes

- AcoustID: https://acoustid.org/webservice y precios en https://acoustid.biz
- Límites de MusicBrainz: https://musicbrainz.org/doc/MusicBrainz_API/Rate_Limiting
- Copia de la base de MusicBrainz: https://musicbrainz.org/doc/MusicBrainz_Database
- Planes comerciales de MetaBrainz: https://metabrainz.org/supporters/account-type
- Chromaprint (`fpcalc`): https://acoustid.org/chromaprint
