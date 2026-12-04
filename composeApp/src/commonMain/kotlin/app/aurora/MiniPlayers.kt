package app.aurora

/** Qué mini reproductores se muestran en el móvil (además de que no haya una pantalla a pantalla completa). */
data class MiniPlayers(val audio: Boolean, val video: Boolean)

/**
 * Regla de los mini reproductores:
 * - Con un video que se ve, solo el mini video flotante (no los dos a la vez).
 * - Si el mini video se cerró con × mientras sonaba o el video está en "Solo audio", sale el de audio para no quedarse
 *   sin controles.
 * - Quitar cualquiera en pausa cierra la reproducción ([AppState.dismissMiniPlayers]): sin pista no sale ninguno.
 */
fun miniPlayers(currentId: String?, hasVideo: Boolean, videoEnabled: Boolean, pipClosedFor: String?): MiniPlayers {
    if (currentId == null) return MiniPlayers(audio = false, video = false)
    val video = hasVideo && videoEnabled && pipClosedFor != currentId
    return MiniPlayers(audio = !video, video = video)
}
