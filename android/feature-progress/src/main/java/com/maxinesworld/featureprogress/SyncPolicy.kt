package com.maxinesworld.featureprogress

/**
 * Single switch for progress sync.
 *
 * Off for daily-use builds: the sync backend and its trust model do not exist yet,
 * and an unattended pull can race the local ledger (see audit 01/F-01). The worker
 * and its scheduler both consult this flag so a queued or re-enqueued request is
 * inert until sync is deliberately turned on.
 */
object SyncPolicy {
    /** Set to true only together with a reviewed backend and merge contract. */
    @Volatile
    var syncEnabled: Boolean = false
}
