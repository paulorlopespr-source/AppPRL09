package com.example.domain.training

import com.example.domain.readiness.ReadinessResult
import java.time.DayOfWeek
import java.time.LocalDate

enum class HyroxRecovery { NOT_CHECKED, NORMAL, EASIER, POSTPONE }

data class HyroxWeek(val completedDays: Int, val nextSuggestedDay: LocalDate?)

object HomeHyroxPlanning {
    const val TRAINING_NOTE_PREFIX = "Circuito estilo HYROX · "

    fun recovery(result: ReadinessResult?): HyroxRecovery = when {
        result == null -> HyroxRecovery.NOT_CHECKED
        result.suggestDeload || result.score < 60 -> HyroxRecovery.POSTPONE
        result.score < 80 -> HyroxRecovery.EASIER
        else -> HyroxRecovery.NORMAL
    }

    fun week(today: LocalDate, completedDates: Set<LocalDate>): HyroxWeek {
        val monday = today.with(DayOfWeek.MONDAY)
        val completedDays = completedDates.count { it in monday..today }
        if (completedDays >= 2) return HyroxWeek(completedDays, null)
        val last = completedDates.filter { it <= today }.maxOrNull()
        val earliest = maxOf(today, last?.plusDays(2) ?: today)
        val tuesday = monday.plusDays(1)
        val friday = monday.plusDays(4)
        val sunday = monday.plusDays(6)
        val target = if (completedDays == 0) listOf(tuesday, friday) else listOf(friday)
        val suggested = target.firstOrNull { it >= earliest }
            ?: earliest.takeIf { it <= sunday }
        return HyroxWeek(completedDays, suggested)
    }
}
