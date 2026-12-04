package com.maxinesworld.engineassessment

data class ActivityResult(
    val activityId: String,
    val correct: Boolean,
    val attempts: Int,
    val hintsUsed: Int,
    val responseTimeMs: Long,
    val scored: Boolean = true  // false for unscored intro/explanation steps
)
