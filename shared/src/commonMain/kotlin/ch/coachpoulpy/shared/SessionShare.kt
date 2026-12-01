package ch.coachpoulpy.shared

import ch.coachpoulpy.data.local.LocalStore

/**
 * The picture to share for a session of the history: the finished screen it had, rebuilt from the session's plan and
 * log (ADR 0035), so it looks like the picture shared straight after the session. Poulpy says what he said when the
 * session ended.
 */
internal class SessionShare(private val store: LocalStore, private val languageCode: String) {
    fun card(sessionId: String, units: UnitSystem): ShareCard? {
        val recorded = store.recordedSession(sessionId)
        val stored = (store.finishedSession(sessionId) ?: return null).named(recorded)
        val totals = recorded?.let(::sessionTotals) ?: stored.totals ?: return null
        val title = sessionRow(stored, totals, Labels(languageCode)).title
        val endedAt = stored.record.endedAt ?: recorded?.finishedAt ?: stored.record.startedAt
        // Only the sessions up to this one count for the tentacle it lit.
        val poulpy = PoulpyCoach(languageCode).status(store.finishedSessionEndsNow().filter { it <= endedAt }, endedAt)
        return ShareCard.of(FinishedScreens.of(title, recorded, poulpy, units, languageCode), languageCode)
    }
}
