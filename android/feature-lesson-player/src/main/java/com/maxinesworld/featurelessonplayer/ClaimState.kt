package com.maxinesworld.featurelessonplayer

/**
 * Lifecycle of a pass that earns something.
 *
 * [PENDING] is persisted with the quiz so a claim survives process death:
 * the UI shows "Saving…", earns nothing, and offers no retry until the
 * attempt either commits or fails. Rewards only become visible on
 * [COMMITTED]; a [FAILED] claim keeps the score on screen and can be retried.
 */
enum class ClaimState { NONE, PENDING, COMMITTED, FAILED }
