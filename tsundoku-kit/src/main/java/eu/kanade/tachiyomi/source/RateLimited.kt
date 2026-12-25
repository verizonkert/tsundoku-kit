package eu.kanade.tachiyomi.source

interface RateLimited {
    val minimumDelayMillis: Long
    val recommendedDelayMillis: Long get() = minimumDelayMillis
    val recommendedPermits: Int get() = 1
}
