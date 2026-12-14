package app.aurora.screens

import app.aurora.components.glassPanel
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.aurora.components.CoverCard
import app.aurora.components.formatTime
import app.aurora.components.surface
import app.aurora.domain.LibrarySort
import app.aurora.domain.groupFor
import app.aurora.domain.sortedFor
import app.aurora.domain.videos
import app.aurora.theme.label
import app.aurora.theme.title
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.components.Artwork
import app.aurora.components.AuroraIcon
import app.aurora.components.Chip
import app.aurora.components.FitText
import app.aurora.components.Icon
import app.aurora.components.IconButton
import app.aurora.components.LibraryBanner
import app.aurora.components.MixSwatch
import app.aurora.components.ScreenTitle
import app.aurora.components.SongRow
import app.aurora.components.pressable
import app.aurora.data.LibraryState
import app.aurora.domain.Playlist
import app.aurora.domain.SortOrder
import app.aurora.domain.Track
import app.aurora.domain.TrackGroup
import app.aurora.domain.albums
import app.aurora.domain.artists
import app.aurora.domain.genres
import app.aurora.domain.songs
import app.aurora.domain.sortedBy
import app.aurora.player.PlaybackState
import app.aurora.theme.Ui

enum class LibrarySection(val label: String) {
    Songs("Canciones"), Albums("Álbumes"), Artists("Artistas"), Genres("Géneros"), Playlists("Listas"),
}

/** Agrupa la biblioteca según la sección. */
fun groupsFor(tracks: List<Track>, section: LibrarySection, order: SortOrder): List<TrackGroup> = when (section) {
    LibrarySection.Albums -> tracks.albums(order)
    LibrarySection.Artists -> tracks.artists(order)
    LibrarySection.Genres -> tracks.genres(order)
    else -> emptyList()
}

fun groupDetail(g: TrackGroup, section: LibrarySection) = buildString {
    append("${g.tracks.size} ${if (g.tracks.size == 1) "canción" else "canciones"}")
    g.year?.let { append(" · $it") }
    if (section == LibrarySection.Albums) append(" · ${g.tracks.first().artist}")
}

/** Categorías de la Biblioteca móvil. Las listas y los videos tienen su propia pestaña. */
enum class MobileCategory(val label: String) {
    SONGS("Canciones"), ALBUMS("Álbumes"), ARTISTS("Artistas"),
    /** Ya no se muestra: existe para poder leer la categoría que guardó una versión anterior. */
    VIDEOS("Videos");

    companion object { val shown = listOf(SONGS, ALBUMS, ARTISTS) }
}

/**
 * Biblioteca móvil, ordenada para una mano: chips de categoría, menú "Ordenar" (7 criterios y dirección),
 * canciones agrupadas con índice lateral para saltar, vista de lista o cuadrícula.
 */
@Composable
fun LibraryScreen(
    lib: LibraryState,
    playback: PlaybackState,
    bottomPadding: Dp,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenSettings: () -> Unit,
    onMore: (Track) -> Unit = {},
    plays: (Track) -> Int = { 0 },
) {
    val c = Ui.colors
    var savedCategory by rememberSaveable { mutableStateOf(MobileCategory.SONGS) }
    val category = if (savedCategory in MobileCategory.shown) savedCategory else MobileCategory.SONGS
    var sort by rememberSaveable { mutableStateOf(LibrarySort.TITLE) }
    var reversed by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // Álbum o artista abierto (por nombre, para sobrevivir a girar o a que Android cierre la app).
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    // Buscador inline de música: la lupa ya no cambia a la pestaña Buscar (que es mixta).
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searching = searchOpen && searchQuery.isNotBlank()
    val now = remember { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    val allSongs = remember(lib.tracks, sort, reversed) { lib.tracks.songs().sortedFor(sort, reversed, plays) }
    val allAlbums = remember(lib.tracks) { lib.tracks.albums() }
    val allArtists = remember(lib.tracks) { lib.tracks.artists() }
    // El buscador de Biblioteca filtra solo música, según la categoría activa. Nunca muestra videos.
    val songs = remember(allSongs, searching, searchQuery) {
        if (searching) searchTracks(allSongs, searchQuery, SearchScope.MUSIC_ONLY) else allSongs
    }
    val albums = remember(allAlbums, songs, searching) { if (searching) songs.albums() else allAlbums }
    val artists = remember(allArtists, songs, searching) { if (searching) songs.artists() else allArtists }
    // Filas: encabezados de grupo y canciones (para poder saltar al grupo desde el índice).
    val rows = remember(songs, sort) {
        buildList<Any> {
            var last: String? = null
            songs.forEach { t -> val g = t.groupFor(sort, now); if (g != null && g != last) { add(g); last = g }; add(t) }
        }
    }
    val groups = remember(rows) { rows.filterIsInstance<String>() }
    val indexed = groups.size > 3 && sort in setOf(LibrarySort.TITLE, LibrarySort.YEAR, LibrarySort.ARTIST)
    val openGroup: TrackGroup? = openName?.let { n -> (if (category == MobileCategory.ALBUMS) albums else artists).firstOrNull { it.name == n } }
    // Cada categoría recuerda su propia posición; el álbum o artista abierto, la suya.
    val songsState = rememberLazyListState()
    val albumsState = rememberLazyListState()
    val artistsState = rememberLazyListState()
    // Posiciones propias de los resultados de búsqueda: limpiar el campo devuelve la lista donde estaba.
    val searchSongsState = rememberLazyListState()
    val searchAlbumsState = rememberLazyListState()
    val searchArtistsState = rememberLazyListState()
    val groupState = rememberSaveable(openName, saver = androidx.compose.foundation.lazy.LazyListState.Saver) { androidx.compose.foundation.lazy.LazyListState() }
    val listState = when {
        openGroup != null -> groupState
        searching && category == MobileCategory.SONGS -> searchSongsState
        searching && category == MobileCategory.ALBUMS -> searchAlbumsState
        searching && category == MobileCategory.ARTISTS -> searchArtistsState
        category == MobileCategory.SONGS -> songsState
        category == MobileCategory.ALBUMS -> albumsState
        else -> artistsState
    }
    val scope = rememberCoroutineScope()
    // El índice lateral deja el grupo justo debajo de las categorías fijas.
    val chipsPx = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.roundToPx() }
    // Cambiar el orden (o la dirección) sí vuelve arriba; volver a la pantalla no.
    var sortSeen by rememberSaveable { mutableStateOf("${sort.name}/$reversed") }
    LaunchedEffect(sort, reversed) {
        val now = "${sort.name}/$reversed"
        if (now != sortSeen) { sortSeen = now; songsState.scrollToItem(0) }
    }
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    androidx.compose.ui.backhandler.BackHandler(enabled = searchOpen || openName != null) {
        // Primero la búsqueda; después, el álbum o artista abierto.
        if (searchOpen) { searchOpen = false; searchQuery = "" } else openName = null
    }

    val counts = mapOf(
        MobileCategory.SONGS to allSongs.size, MobileCategory.ALBUMS to allAlbums.size, MobileCategory.ARTISTS to allArtists.size,
    )
    val chips: @Composable (Modifier) -> Unit = { m ->
        Row(m.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MobileCategory.shown.forEach { cat ->
                Chip("${cat.label}  ${counts[cat]}", category == cat, {
                    savedCategory = cat; openName = null
                })
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Una lista por categoría (y por álbum o artista): así cada una conserva su posición sin mezclarse.
        // Cada lista lee una copia fija de su categoría: si leyera la actual, al cambiar de categoría
        // la lista vieja se mediría una vez con los datos nuevos y perdería su posición.
        val shown = category
        val shownGroup = openGroup
        androidx.compose.runtime.key(openName ?: shown.name) {
        LazyColumn(Modifier.statusBarsPadding(), state = listState, contentPadding = mobilePadding(bottomPadding)) {
            item {
                val g = shownGroup
                if (g != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(AuroraIcon.Back, "Volver", { openName = null })
                        Column(Modifier.padding(start = 6.dp).weight(1f)) {
                            ScreenTitle(g.name, style = Ui.type.h1.copy(fontSize = Ui.type.h2.fontSize * 1.4f))
                            BasicText(groupDetail(g, if (shown == MobileCategory.ALBUMS) LibrarySection.Albums else LibrarySection.Artists), style = Ui.type.rowSubtitle)
                        }
                    }
                    PlayAllRow({ onPlay(g.tracks, 0) }, { onPlay(g.tracks.shuffled(), 0) })
                    return@item
                }
                app.aurora.components.TabHeader("Biblioteca", onOpenSettings) {
                    IconButton(
                        AuroraIcon.Search,
                        if (searchOpen) "Cerrar búsqueda" else "Buscar en tu música",
                        {
                            if (searchOpen) { searchOpen = false; searchQuery = "" }
                            else {
                                openName = null
                                searchOpen = true
                            }
                        },
                    )
                }
                if (searchOpen) {
                    SearchField(
                        searchQuery, { searchQuery = it }, Modifier.padding(top = 12.dp).fillMaxWidth(),
                        placeholder = "Buscar en tu música",
                    )
                }
                LibraryBanner(lib, onOpenSettings)
            }
            if (shownGroup == null) item(key = "categorias") { chips(Modifier) }
            if (shownGroup == null) item(key = "herramientas") {
                if (shown == MobileCategory.SONGS) {
                    // Todo en una fila: ordenar (con su dirección), cuadrícula, aleatorio y reproducir.
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Row(
                                Modifier.pressable("Ordenar por ${sort.label}, ${if (reversed) sort.descLabel else sort.ascLabel}", .97f) { menuOpen = true }
                                    .surface(Ui.shapes.chip).padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AuroraIcon.Sort, c.mute, size = 16.dp)
                                BasicText(
                                    sort.label, style = Ui.type.label.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).padding(horizontal = 6.dp),
                                )
                                Icon(if (reversed) AuroraIcon.ArrowUp else AuroraIcon.ArrowDown, c.mute, size = 14.dp)
                            }
                            if (menuOpen) SortMenu(sort, reversed, { sort = it }, { reversed = it }, { menuOpen = false })
                        }
                        IconButton(if (grid) AuroraIcon.Queue else AuroraIcon.Panel, if (grid) "Ver como lista" else "Ver como cuadrícula", { grid = !grid }, size = 44.dp)
                        IconButton(AuroraIcon.Shuffle, "Reproducir en aleatorio", { if (songs.isNotEmpty()) onPlay(songs.shuffled(), 0) }, size = 44.dp)
                        app.aurora.components.PlayButton(false, 44.dp, { if (songs.isNotEmpty()) onPlay(songs, 0) }, Modifier.padding(start = 4.dp))
                    }
                }
            }
            if (searching && shownGroup == null) {
                val n = when (shown) {
                    MobileCategory.SONGS -> songs.size
                    MobileCategory.ALBUMS -> albums.size
                    MobileCategory.ARTISTS -> artists.size
                    else -> 0
                }
                if (n == 0) item(key = "sin-resultados") {
                    BasicText(
                        "No encontramos música con «$searchQuery»",
                        style = Ui.type.rowSubtitle, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            val g = shownGroup
            when {
                g != null -> items(g.tracks, key = { it.id }) { t ->
                    SongRow(t, { onPlay(g.tracks, g.tracks.indexOf(t)) }, isCurrent = playback.current?.id == t.id, playing = playback.isPlaying,
                        subtitle = if (shown == MobileCategory.ALBUMS) t.artist else t.album, onMore = { onMore(t) })
                }
                shown == MobileCategory.SONGS && grid -> items(songs.chunked(2)) { pair ->
                    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { t ->
                            BoxWithConstraints(Modifier.weight(1f)) {
                                CoverCard(t, t.title, t.artist, { onPlay(songs, songs.indexOf(t)) }, size = maxWidth, menuTrack = t)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                shown == MobileCategory.SONGS -> items(rows, key = { r -> if (r is Track) r.id else "g:$r" }) { r ->
                    if (r is String) {
                        BasicText(r, style = Ui.type.h2.copy(fontSize = 15.sp, color = c.accent), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 6.dp))
                    } else {
                        val t = r as Track
                        SongRow(
                            t, { onPlay(songs, songs.indexOf(t)) }, isCurrent = playback.current?.id == t.id, playing = playback.isPlaying,
                            subtitle = t.artist, trailing = metaFor(t, sort, plays), onMore = { onMore(t) },
                            modifier = Modifier.padding(end = if (indexed) app.aurora.components.FastIndexWidth - 6.dp else 0.dp),
                        )
                    }
                }
                shown == MobileCategory.ALBUMS -> items(albums.chunked(2)) { pair ->
                    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { a ->
                            BoxWithConstraints(Modifier.weight(1f)) {
                                CoverCard(a.tracks.first(), a.name, "${a.tracks.first().artist}${a.year?.let { " · $it" } ?: ""}", { openName = a.name }, size = maxWidth)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                else -> items(artists, key = { it.name }) { a ->
                    GroupRow(a.name, "${a.tracks.size} ${if (a.tracks.size == 1) "canción" else "canciones"}", a.tracks.first(), round = true) { openName = a.name }
                }
            }
        }
        }
        // Al bajar, las categorías quedan fijas arriba (fuera de la lista: tocarlas no la mueve).
        val pinned by remember(listState) { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex >= 2 } }
        if (openGroup == null && pinned) {
            // El color de arriba del fondo del tema, para que no se vea como una franja aparte.
            val top = Ui.theme.backdropColors.takeIf { Ui.prefs.backgroundLights && it.isNotEmpty() }
            val fill = when {
                top == null || Ui.theme.backdrop == app.aurora.theme.BackdropStyle.RIBBON_FIELD -> Modifier.background(c.background)
                Ui.theme.backdrop == app.aurora.theme.BackdropStyle.LIGHT_CURVE -> Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(top.take(2)))
                else -> Modifier.background(top.first())
            }
            Box(Modifier.fillMaxWidth().then(fill).statusBarsPadding().padding(horizontal = app.aurora.theme.AuroraDimens.ScreenPadding)) { chips(Modifier) }
        }
        // Índice lateral: tocar o deslizar el dedo salta al grupo (A, B, C… o años).
        if (openGroup == null && category == MobileCategory.SONGS && !grid && indexed) {
            var jump by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            app.aurora.components.FastIndex(
                groups, { g -> if (sort == LibrarySort.YEAR) "'" + g.takeLast(2) else g.take(1) },
                onGroup = { g ->
                    val idx = rows.indexOf(g)
                    jump?.cancel()
                    if (idx >= 0) jump = scope.launch { listState.scrollToItem(idx + HEADER_ITEMS, -chipsPx) }
                },
                Modifier.align(Alignment.CenterEnd).statusBarsPadding().padding(top = 120.dp, bottom = bottomPadding),
            )
        }
    }
}

/** Elementos antes de las canciones: título, categorías y herramientas. */
private const val HEADER_ITEMS = 3

/** Dato a la derecha de cada fila según el orden (duración, año, veces o pista). */
private fun metaFor(t: Track, sort: LibrarySort, plays: (Track) -> Int): String? = when (sort) {
    LibrarySort.YEAR -> t.year?.toString() ?: "—"
    LibrarySort.MOST_PLAYED -> "${plays(t)} ${if (plays(t) == 1) "vez" else "veces"}"
    LibrarySort.ALBUM -> t.trackNumber?.let { "Pista $it" } ?: formatTime(t.durationSec)
    else -> formatTime(t.durationSec).takeIf { t.durationSec > 0 }
}

@Composable
private fun PlayAllRow(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { WideButton("Reproducir", AuroraIcon.Play, true, onPlay) }
        Box(Modifier.weight(1f)) { WideButton("Aleatorio", AuroraIcon.Shuffle, false, onShuffle) }
    }
}

@Composable
private fun WideButton(label: String, icon: AuroraIcon, primary: Boolean, onClick: () -> Unit) {
    val c = Ui.colors
    Row(
        Modifier.fillMaxWidth().pressable(label, .97f, onClick = onClick).clip(Ui.shapes.chip)
            .background(if (primary) c.playBg else c.surface).border(1.dp, if (primary) c.playBg else c.surfaceBorder, Ui.shapes.chip)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, if (primary) c.playInk else c.ink, size = 18.dp)
        BasicText(Ui.theme.label(label), style = Ui.type.label.copy(color = if (primary) c.playInk else c.ink, fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 8.dp))
    }
}

/** Menú desplegable "Ordenar por" con la dirección abajo. Esc o tocar fuera lo cierra. */
@Composable
private fun SortMenu(sort: LibrarySort, reversed: Boolean, onSort: (LibrarySort) -> Unit, onReverse: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = Ui.colors
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopStart, offset = androidx.compose.ui.unit.IntOffset(0, 110),
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(250.dp)
                // Es una ventana emergente aparte: el cristal no puede desenfocar lo de abajo, va con relleno opaco.
                .then(if (Ui.theme.glass != null) Modifier.glassPanel(Ui.shapes.card, blur = false, fill = c.background.copy(alpha = .94f))
                    else Modifier.shadow(20.dp, Ui.shapes.card).background(c.background, Ui.shapes.card).background(c.raised, Ui.shapes.card).border(1.dp, c.surfaceBorder, Ui.shapes.card))
                .padding(vertical = 8.dp),
        ) {
            BasicText(Ui.theme.label("Ordenar por").uppercase(), style = Ui.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            LibrarySort.entries.forEach { o ->
                val on = o == sort
                Row(
                    Modifier.fillMaxWidth().pressable(o.label, .98f, hoverBg = true) { onSort(o); onDismiss() }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(o.label, style = Ui.type.body.copy(color = if (on) c.accent else c.ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal), modifier = Modifier.weight(1f))
                    if (on) Icon(AuroraIcon.Check, c.accent, size = 16.dp)
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(c.ink.copy(alpha = .1f)))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(sort.ascLabel, !reversed, { onReverse(false) })
                Chip(sort.descLabel, reversed, { onReverse(true) })
            }
        }
    }
}

@Composable
private fun GroupRow(title: String, detail: String, cover: Track?, colors: List<Long> = emptyList(), round: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(title, .98f, hoverBg = true, onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            cover != null && round -> Artwork(cover, 52.dp, shape = androidx.compose.foundation.shape.RoundedCornerShape(50))
            cover != null || colors.isEmpty() -> Artwork(cover, 52.dp)
            else -> MixSwatch(colors, 52.dp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            BasicText(title, style = Ui.type.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = Ui.type.rowSubtitle, maxLines = 1)
        }
        Icon(AuroraIcon.Forward, Ui.colors.mute, size = 16.dp)
    }
}
