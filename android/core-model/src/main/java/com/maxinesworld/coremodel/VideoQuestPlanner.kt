package com.maxinesworld.coremodel

import kotlin.math.abs

/**
 * "Today's Video Quest" planner.
 *
 * Selects a small set of the child's next-unlocked videos drawn from different
 * subjects. Selection is deterministic per (childId, dayKey) and derived
 * entirely from the current frontier.
 */
object VideoQuestPlanner {

    /** Lower bound: quest must total at least 30 minutes (1800s). */
    const val MIN_SECONDS = 1800

    /** Upper bound: quest must not total more than 50 minutes (3000s). */
    const val MAX_SECONDS = 3000

    /** Prefer 2 subjects minimum, 3 maximum, always from different subjects. */
    const val MIN_SUBJECTS = 2
    const val MAX_SUBJECTS = 3

    /** A frontier video eligible to be part of the quest. */
    data class Candidate(
        val mediaId: String,
        val subjectId: String,
        val durationSeconds: Int,
    )

    /** Deterministic, stable rotation offset (mirrors DailyQuestPlanner). */
    internal fun startIndex(hash: Int, size: Int): Int {
        require(size > 0) { "Pool must not be empty" }
        val safe = if (hash == Int.MIN_VALUE) Int.MAX_VALUE else abs(hash)
        return safe % size
    }

    /**
     * Deterministically choose the quest's videos from the given frontier (the
     * unlocked video of each subject) so that the combined accredited duration
     * is within [MIN_SECONDS, MAX_SECONDS] and at least [MIN_SUBJECTS] different
     * subjects are represented. Returns an empty list when no valid quest can
     * be proposed; a partial or out-of-contract quest is never persisted.
     */
    fun select(childId: String, dayKey: String, frontier: List<Candidate>): List<String> {
        val eligibleFrontier = frontier.filter {
            it.mediaId.isNotBlank() && it.subjectId.isNotBlank() && it.durationSeconds > 0
        }
        if (eligibleFrontier.isEmpty()) return emptyList()
        val bySubject = eligibleFrontier.groupBy { it.subjectId }
        val subjects = bySubject.keys.toList()
        if (subjects.isEmpty()) return emptyList()

        val start = startIndex("$childId:$dayKey".hashCode(), subjects.size)
        val rotated = (0 until subjects.size).map { subjects[(start + it) % subjects.size] }

        // One eligible video per subject, in rotated order. Combinations are
        // searched smallest-first so a 2-subject quest wins over a 3-subject one
        // when both fit, and lexicographic order makes ties deterministic.
        val pool = rotated.map { bySubject.getValue(it).first() }
        val maxSubjects = minOf(MAX_SUBJECTS, pool.size)
        for (size in MIN_SUBJECTS..maxSubjects) {
            val combination = firstFeasibleCombination(pool, size) ?: continue
            return combination.map { it.mediaId }
        }
        return emptyList()
    }

    /**
     * First k-element combination (in lexicographic order over [pool]) whose
     * combined duration lies inside [MIN_SECONDS, MAX_SECONDS], or null.
     */
    private fun firstFeasibleCombination(pool: List<Candidate>, size: Int): List<Candidate>? {
        if (size > pool.size) return null
        val indices = IntArray(size) { it }
        while (true) {
            var total = 0
            for (i in indices) total += pool[i].durationSeconds
            if (total in MIN_SECONDS..MAX_SECONDS) return indices.map { pool[it] }

            var pivot = size - 1
            while (pivot >= 0 && indices[pivot] == pool.size - size + pivot) pivot--
            if (pivot < 0) return null
            indices[pivot]++
            for (j in pivot + 1 until size) indices[j] = indices[j - 1] + 1
        }
    }

    /** Quest is complete when every selected video has been passed. */
    fun isCompleted(selected: List<String>, passedMediaIds: Set<String>): Boolean =
        selected.isNotEmpty() && selected.all { it in passedMediaIds }

    /** Number of selected videos already passed (0..selected.size). */
    fun completedCount(selected: List<String>, passedMediaIds: Set<String>): Int =
        selected.count { it in passedMediaIds }

    /** Combined accredited seconds of the selected set (for display). */
    fun totalSeconds(selected: List<String>, byMediaId: Map<String, Int>): Int =
        selected.sumOf { byMediaId[it] ?: 0 }
}
