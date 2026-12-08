package ch.coachpoulpy.core.model

import kotlinx.datetime.LocalDate

/** The steps the phone counted in one local hour ([hour] 0 to 23) of [day]. */
data class StepHour(val day: LocalDate, val hour: Int, val steps: Long)
