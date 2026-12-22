package app.recall.pods.play

/** Protect the loaded item, including while paused. Shared with background cleanup. */
object PlaybackFiles {
    @Volatile var episodeId: Long? = null
        private set

    @Synchronized fun protect(id: Long?) { episodeId = id }

    @Synchronized fun removeIfIdle(id: Long, remove: () -> Boolean): Boolean =
        if (id == episodeId) false else remove()
}

/**
 * Whether a controller may load audio into the player. Any controller (Bluetooth, lock screen, Android
 * Auto) may play, pause and seek, but only this app may choose what is loaded: the player saves
 * positions and played state under the loaded item's episode id, and played episodes can be cleaned up.
 */
internal fun mayLoadMedia(controllerPackage: String, ownPackage: String): Boolean =
    controllerPackage.isNotEmpty() && controllerPackage == ownPackage

/**
 * Where an episode should start next time: the beginning once it has been heard to the end, otherwise where it stopped.
 * [durationMs] must be the player's own length (zero or less when unknown). The length in a feed is often shorter than
 * the real audio, because hosts insert ads.
 */
internal fun positionToSave(positionMs: Long, durationMs: Long, ended: Boolean = false): Long =
    if (ended || (durationMs > 0 && positionMs >= durationMs - 5000)) 0L else positionMs.coerceAtLeast(0L)
