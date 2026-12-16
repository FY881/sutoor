package app.sutoor.reader

/**
 * v1.1 startup rules (Omar rc3 tablet recording 2026-12-14). Pure, JVM-tested in StartupRulesTest.
 */
object StartupRules {
    /** An automatic storage rescan is skipped when a scan started less than this long ago. */
    const val RESCAN_MIN_INTERVAL_MS = 60_000L
    /** The auto-backup WorkManager schedule waits this long after process start (off the launch path). */
    const val BACKUP_DELAY_MS = 5_000L

    /**
     * Whether MainActivity.onResume should start an automatic rescan.
     * [lastScanAt] is SystemClock.elapsedRealtime() of the last scan start (0 = never this process).
     */
    fun shouldAutoRescan(now: Long, lastScanAt: Long, returningFromReader: Boolean): Boolean {
        if (returningFromReader) return false
        if (lastScanAt > 0L && now - lastScanAt in 0 until RESCAN_MIN_INTERVAL_MS) return false
        return true
    }
}
