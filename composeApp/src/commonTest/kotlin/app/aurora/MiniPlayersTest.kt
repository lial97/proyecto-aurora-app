package app.aurora

import kotlin.test.Test
import kotlin.test.assertEquals

class MiniPlayersTest {
    private fun rule(hasVideo: Boolean, videoEnabled: Boolean = true, closed: String? = null) =
        miniPlayers("x", hasVideo, videoEnabled, closed)

    @Test fun songShowsOnlyTheAudioMiniPlayer() = assertEquals(MiniPlayers(audio = true, video = false), rule(hasVideo = false))

    @Test fun videoShowsOnlyTheFloatingVideo() = assertEquals(MiniPlayers(audio = false, video = true), rule(hasVideo = true))

    @Test fun closingTheVideoWithXBringsBackTheAudioMiniPlayer() =
        assertEquals(MiniPlayers(audio = true, video = false), rule(hasVideo = true, closed = "x"))

    @Test fun audioOnlyVideoUsesTheAudioMiniPlayer() =
        assertEquals(MiniPlayers(audio = true, video = false), rule(hasVideo = true, videoEnabled = false))

    @Test fun closedForAnotherTrackDoesNotApply() =
        assertEquals(MiniPlayers(audio = false, video = true), rule(hasVideo = true, closed = "y"))

    @Test fun nothingPlaying() = assertEquals(MiniPlayers(audio = false, video = false), miniPlayers(null, false, true, null))
}
