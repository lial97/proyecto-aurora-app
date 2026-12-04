package app.aurora.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.aurora.components.Artwork
import app.aurora.components.pressable
import app.aurora.domain.Genre
import app.aurora.domain.GenreFamily
import app.aurora.domain.Playlist
import app.aurora.domain.TrackGroup
import app.aurora.domain.UNKNOWN_ARTIST
import app.aurora.domain.artists
import app.aurora.domain.mixColors
import app.aurora.domain.songs
import app.aurora.theme.title
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.components.AuroraIcon
import app.aurora.components.Chip
import app.aurora.components.Icon
import app.aurora.components.IconButton
import app.aurora.components.ScreenTitle
import app.aurora.components.SongRow
import app.aurora.components.surface
import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.domain.folded
import app.aurora.components.typingField
import app.aurora.theme.Ui

/** Qué parte de la biblioteca busca un campo de búsqueda. */
enum class SearchScope { ALL, MUSIC_ONLY, VIDEO_ONLY }

/**
 * Busca en título, artista, álbum y género. En los buscadores separados (música o videos)
 * también mira el nombre del archivo, que es lo que se ve en la carpeta. No distingue mayúsculas ni tildes.
 */
fun searchTracks(tracks: List<Track>, query: String, scope: SearchScope = SearchScope.ALL): List<Track> {
    val q = query.trim().folded()
    if (q.isEmpty()) return emptyList()
    return tracks.filter { t ->
        val typeMatches = when (scope) {
            SearchScope.ALL -> true
            SearchScope.MUSIC_ONLY -> t.mediaType == MediaType.AUDIO
            SearchScope.VIDEO_ONLY -> t.mediaType == MediaType.VIDEO
        }
        if (!typeMatches) return@filter false
        val fields = listOfNotNull(t.title, t.artist, t.album, t.genre)
        val fileNames = if (scope == SearchScope.ALL) emptyList() else listOfNotNull(
            t.filePath?.substringAfterLast('/')?.substringAfterLast('\\'),
            t.filePath?.substringAfterLast('/')?.substringAfterLast('\\')?.substringBeforeLast('.', ""),
        )
        (fields + fileNames).any { q in it.folded() }
    }
}

@Composable
fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    placeholder: String = "Busca canciones, artistas o videos",
    /** Tecla Buscar del teclado (o Intro). */
    onSubmit: (() -> Unit)? = null,
) {
    Row(modifier.surface(Ui.shapes.chip).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AuroraIcon.Search, Ui.colors.mute, size = 18.dp)
        BasicTextField(
            query, onChange, singleLine = true, textStyle = Ui.type.body,
            cursorBrush = SolidColor(Ui.colors.accent),
            keyboardOptions = if (onSubmit == null) KeyboardOptions.Default else KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = if (onSubmit == null) KeyboardActions.Default else KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier.padding(start = 10.dp).weight(1f).then(fieldModifier).typingField(),
            decorationBox = { inner ->
                if (query.isEmpty()) BasicText(placeholder, style = Ui.type.body.copy(color = Ui.colors.mute))
                inner()
            },
        )
        if (query.isNotEmpty()) {
            IconButton(AuroraIcon.Close, "Borrar búsqueda", { onChange("") }, tint = Ui.colors.mute, size = 30.dp, iconSize = 16.dp)
        }
    }
}

/**
 * Pestaña Buscar. Sin nada escrito muestra las búsquedas recientes, tus artistas y tus géneros; al escribir, los resultados.
 * Una búsqueda se recuerda al pulsar Buscar en el teclado o al tocar un resultado.
 */
@Composable
fun SearchScreen(
    tracks: List<Track>, bottomPadding: Dp, onPlay: (List<Track>, Int) -> Unit, onMore: (Track) -> Unit = {}, onOpenSettings: (() -> Unit)? = null,
    recent: List<String> = emptyList(), onRemember: (String) -> Unit = {}, onForget: (String?) -> Unit = {},
    genres: Map<String, Genre> = emptyMap(), plays: (Track) -> Int = { 0 }, onOpenPlaylist: (Playlist) -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.ALL) }
    val results = remember(tracks, query, scope) { searchTracks(tracks, query, scope) }
    val focus = LocalFocusManager.current
    val artists = remember(tracks) { topArtists(tracks, plays) }
    val families = remember(tracks, genres) { genreLists(tracks, genres) }
    LazyColumn(Modifier.statusBarsPadding(), contentPadding = mobilePadding(bottomPadding)) {
        item {
            // En el móvil, con el engranaje de Ajustes; en escritorio (sin `onOpenSettings`), solo el título.
            if (onOpenSettings != null) app.aurora.components.TabHeader("Buscar", onOpenSettings) else ScreenTitle("Buscar")
            SearchField(query, { query = it }, Modifier.padding(vertical = 14.dp).fillMaxWidth(), onSubmit = { onRemember(query); focus.clearFocus() })
            if (query.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Todo", scope == SearchScope.ALL, { scope = SearchScope.ALL })
                Chip("Canciones", scope == SearchScope.MUSIC_ONLY, { scope = SearchScope.MUSIC_ONLY })
                Chip("Videos", scope == SearchScope.VIDEO_ONLY, { scope = SearchScope.VIDEO_ONLY })
            }
            if (query.isNotBlank() && results.isEmpty()) {
                val what = when (scope) {
                    SearchScope.ALL -> "resultados"
                    SearchScope.MUSIC_ONLY -> "canciones"
                    SearchScope.VIDEO_ONLY -> "videos"
                }
                BasicText(
                    "No encontramos $what con «$query»",
                    style = Ui.type.rowSubtitle, modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
        if (query.isBlank()) {
            if (recent.isNotEmpty()) {
                item(key = "recientes") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(Ui.theme.title("Búsquedas recientes"), style = Ui.type.h2, modifier = Modifier.weight(1f))
                        BasicText("Borrar todo", style = Ui.type.label.copy(color = Ui.colors.mute), modifier = Modifier.pressable("Borrar las búsquedas recientes") { onForget(null) }.padding(vertical = 12.dp))
                    }
                }
                items(recent, key = { "r:$it" }) { q ->
                    Row(Modifier.fillMaxWidth().pressable("Buscar $q", .98f, hoverBg = true) { query = q; onRemember(q) }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(AuroraIcon.Search, Ui.colors.mute, size = 16.dp)
                        BasicText(q, style = Ui.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        IconButton(AuroraIcon.Close, "Quitar $q", { onForget(q) }, tint = Ui.colors.mute, size = 44.dp, iconSize = 15.dp)
                    }
                }
            }
            if (artists.isNotEmpty()) item(key = "artistas") {
                BasicText(Ui.theme.title("Tus artistas"), style = Ui.type.h2, modifier = Modifier.padding(top = 18.dp, bottom = 12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(artists, key = { it.name }) { a ->
                        Column(
                            Modifier.width(84.dp).pressable(a.name, .96f) {
                                onOpenPlaylist(Playlist("artista-${a.name}", a.name, a.tracks.map { it.id }, mixColors[0], "Canciones de tu biblioteca"))
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Artwork(a.tracks.first(), 84.dp, shape = CircleShape)
                            BasicText(a.name, style = Ui.type.caption.copy(color = Ui.colors.ink, textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            if (families.isNotEmpty()) item(key = "generos") {
                BasicText(Ui.theme.title("Géneros"), style = Ui.type.h2, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    families.forEach { p -> Chip("${p.name}  ${p.trackIds.size}", false, { onOpenPlaylist(p) }) }
                }
            }
        }
        items(results, key = { it.id }) { t -> SongRow(t, { onRemember(query); onPlay(results, results.indexOf(t)) }, onMore = { onMore(t) }) }
    }
}

/** Los 12 artistas que más se escuchan (o, sin historial, los que tienen más canciones). */
internal fun topArtists(tracks: List<Track>, plays: (Track) -> Int): List<TrackGroup> =
    tracks.songs().artists().filter { it.name != UNKNOWN_ARTIST }
        .map { g -> g to g.tracks.sumOf(plays) }
        .sortedWith(compareByDescending<Pair<TrackGroup, Int>> { it.second }.thenByDescending { it.first.tracks.size })
        .take(12).map { it.first }

/** Una lista por familia de géneros, de la que tiene más canciones a la que menos. */
internal fun genreLists(tracks: List<Track>, genres: Map<String, Genre>): List<Playlist> =
    tracks.songs().filter { it.id in genres }.groupBy { genres.getValue(it.id).family }.entries
        .sortedWith(compareByDescending<Map.Entry<GenreFamily, List<Track>>> { it.value.size }.thenBy { it.key.ordinal })
        .map { (f, l) -> Playlist("genero-${f.name}", f.label, l.map { it.id }, mixColors[f.ordinal % mixColors.size], "Canciones de tu biblioteca") }
