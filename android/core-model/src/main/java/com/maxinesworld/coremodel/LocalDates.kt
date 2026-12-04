package com.maxinesworld.coremodel

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

/** Milliseconds from [now] until the next midnight in [zone], never zero. */
fun millisUntilNextLocalMidnight(now: Instant, zone: ZoneId): Long {
    val today = now.atZone(zone).toLocalDate()
    val nextMidnight = today.plusDays(1).atStartOfDay(zone).toInstant()
    return Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1L)
}

/** Emits the current local date, then wakes at each following local midnight. */
fun localDateChanges(
    zone: ZoneId,
    clock: Clock = Clock.system(zone),
    delayUntilNextMidnight: suspend (Long) -> Unit = { millis -> delay(millis) },
): Flow<LocalDate> = flow {
    var emittedDate: LocalDate? = null
    while (currentCoroutineContext().isActive) {
        val now = Instant.now(clock)
        val today = now.atZone(zone).toLocalDate()
        if (today != emittedDate) {
            emit(today)
            emittedDate = today
        }
        delayUntilNextMidnight(millisUntilNextLocalMidnight(now, zone))
    }
}

/**
 * Single injectable clock for "today" on every dashboard. A long-lived `LocalDate.now()`
 * captured when a screen opens goes stale at midnight; collectors of [observe] get a fresh
 * emission at every local date boundary instead.
 */
class LocalDateChangeSource @Inject constructor() {
    fun observe(zone: ZoneId): Flow<LocalDate> = localDateChanges(zone)
}
