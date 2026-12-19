package app.aurora.robot

import androidx.compose.ui.input.key.Key
import app.aurora.AppDialog
import app.aurora.PlaylistSelectorState
import app.aurora.domain.MediaType

/** Una pantalla o ventana de la app y cómo llegar a ella. */
class Scenario(val name: String, val robot: (Float) -> Robot, val open: Robot.() -> Unit)

private val sections = listOf("Biblioteca", "Apariencia", "Sonido", "Reproducción", "Letras", "Accesibilidad", "Acerca de")

private fun Robot.songs() = app.library.state.value.tracks.filter { it.mediaType == MediaType.AUDIO }
private fun Robot.videos() = app.library.state.value.tracks.filter { it.mediaType == MediaType.VIDEO }
private fun Robot.ownList() = app.createPlaylist("Mi lista", songs().take(6)).also { frames(30) }

/** Ventanas emergentes: iguales en celular y escritorio. */
private val dialogs: List<Pair<String, Robot.() -> Unit>> = listOf(
    "menú de canción" to { app.dialog = AppDialog.TrackMenu(songs()[7]) },
    "menú de video" to { app.dialog = AppDialog.TrackMenu(videos()[1]) },
    "menú en lista propia" to { val l = ownList(); app.dialog = AppDialog.TrackMenu(songs()[2], l) },
    "detalles" to { app.dialog = AppDialog.TrackDetails(songs()[0]) },
    "eliminar canción" to { app.dialog = AppDialog.DeleteTrack(songs()[7]) },
    "editar datos" to { app.dialog = AppDialog.EditTrack(songs()[7]) },
    "corregir datos" to { app.dialog = AppDialog.FixMetadata(songs()[4]) },
    "por corregir" to { app.dialog = AppDialog.TracksToFix },
    "añadir a lista" to { ownList(); app.dialog = AppDialog.AddToPlaylist(songs().take(2)) },
    "lista nueva" to { app.dialog = AppDialog.NewPlaylist() },
    "renombrar lista" to { app.dialog = AppDialog.RenamePlaylist(ownList()) },
    "borrar lista" to { app.dialog = AppDialog.DeletePlaylist(ownList()) },
    "menú de lista" to { app.dialog = AppDialog.PlaylistMenu(ownList()) },
    "editar nombre" to { app.dialog = AppDialog.EditName },
    "¿te gustó la mezcla?" to { app.dialog = AppDialog.DailyMixFeedback },
)

fun scenarios(desktop: Boolean, w: Int = if (desktop) 1440 else 400, h: Int = if (desktop) 900 else 860, theme: String = "AURORA"): List<Scenario> = buildList {
    val at = if (desktop) "escritorio" else "celular"
    fun add(name: String, extra: Map<String, String> = emptyMap(), onboarding: Int? = null, folders: Boolean = true, count: Int = 40, open: Robot.() -> Unit) =
        add(Scenario("$at · $name", { f -> Robot(w, h, desktop, f, theme, onboarding, folders, RobotMedia(count), extra) }, open))

    (0..4).forEach { step -> add("bienvenida $step", onboarding = step) {} }
    add("inicio") {}
    add("sin carpetas", folders = false) {}
    add("biblioteca") { tap("Biblioteca") }
    add("biblioteca sin carpetas", folders = false) { tap("Biblioteca") }
    add("videos") { tap("Videos") }
    add("buscar") { tap("Buscar") }
    sections.forEach { s -> add("ajustes $s") { tap("Ajustes"); if (!(desktop && s == "Biblioteca")) tap(clickables().first { label(it) == s }) } }
    add("lista automática") { tap("Añadidas hace poco") }
    add("lista propia") { ownList(); frames(30); scrollTo("Mi lista"); tap("Mi lista"); frames(60) }
    add("reproductor") { app.play(songs(), 7); frames(40); if (desktop) key(Key.L) else app.requestPlayer(); frames(60) }
    add("video") { app.play(videos(), 1); frames(80) }
    add("video completo") { app.play(videos(), 1); frames(60); app.setFullscreen(true); frames(60) }
    add("mini reproductor") { app.play(songs(), 7); frames(60) }
    add("mini video") { app.play(videos(), 1); frames(60); if (desktop) tap("Inicio") else find("Minimizar")?.let { tap(it) } ?: tap(clickables().first()); frames(60) }
    add("elegir canciones") { app.playlistSelector = PlaylistSelectorState("Nueva"); frames(60) }
    if (!desktop) {
        add("listas") { tap("Listas") }
        listOf("Letra", "Cola", "Info").forEach { p -> add("reproductor $p") { app.play(songs(), 7); app.requestPlayer(); frames(80); tap(p); frames(40) } }
        add("reproductor, más opciones") { app.play(songs(), 7); app.requestPlayer(); frames(80); tap("Más opciones"); frames(40) }
    } else {
        listOf("Info", "Artista").forEach { p -> add("reproductor $p") { app.play(songs(), 7); frames(40); key(Key.L); frames(40); tap(p); frames(40) } }
    }
    dialogs.forEach { (n, f) -> add("ventana: $n") { f(); frames(60) } }
}
