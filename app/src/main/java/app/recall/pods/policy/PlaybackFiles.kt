package app.recall.pods.policy

/** Protect the loaded item, including while paused. Shared with background cleanup. */
object PlaybackFiles {
    @Volatile var episodeId: Long? = null
        private set

    @Synchronized fun protect(id: Long?) { episodeId = id }

    @Synchronized fun removeIfIdle(id: Long, remove: () -> Boolean): Boolean =
        if (id == episodeId) false else remove()
}
