package com.example.domain.training

import com.example.domain.readiness.ReadinessResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeHyroxPlanningTest {
    private val monday = LocalDate.of(2026, 12, 7)

    @Test fun tracksDistinctCompletedDaysAndRespectsSpacing() {
        val tuesday = monday.plusDays(1)
        val friday = monday.plusDays(4)
        val saturday = monday.plusDays(5)
        assertEquals(tuesday, HomeHyroxPlanning.week(monday, emptySet()).nextSuggestedDay)
        assertEquals(friday, HomeHyroxPlanning.week(monday.plusDays(2), setOf(tuesday)).nextSuggestedDay)
        assertEquals(saturday, HomeHyroxPlanning.week(friday, setOf(monday.plusDays(3))).nextSuggestedDay)
        assertNull(HomeHyroxPlanning.week(friday, setOf(tuesday, friday)).nextSuggestedDay)
    }

    @Test fun suggestsRecoveryNotAnIntenseWorkoutWhenCheckInIsLow() {
        fun scored(score: Int, deload: Boolean = false) = ReadinessResult(score, "", emptyList(), "", deload)
        assertEquals(HyroxRecovery.NOT_CHECKED, HomeHyroxPlanning.recovery(null))
        assertEquals(HyroxRecovery.NORMAL, HomeHyroxPlanning.recovery(scored(85)))
        assertEquals(HyroxRecovery.EASIER, HomeHyroxPlanning.recovery(scored(65)))
        assertEquals(HyroxRecovery.POSTPONE, HomeHyroxPlanning.recovery(scored(42)))
        assertEquals(HyroxRecovery.POSTPONE, HomeHyroxPlanning.recovery(scored(85, true)))
    }
}
