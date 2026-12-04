package com.maxinesworld.featurelessonplayer

import kotlin.random.Random

/** Deterministic source so quiz-order tests never depend on the clock. */
class SeededQuizRandomSource(private val baseSeed: Long = 7L) : QuizRandomSource() {
    override fun randomFor(attemptNumber: Int): Random = Random(baseSeed + attemptNumber)
}
