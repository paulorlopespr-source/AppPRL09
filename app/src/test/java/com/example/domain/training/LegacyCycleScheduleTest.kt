package com.example.domain.training

import com.example.data.model.SessionStatus
import com.example.data.model.WorkoutSession
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyCycleScheduleTest {
    private val original = WorkoutSession(
        title = "Treino", dateEpochDay = 1L, agendaAppointmentId = "planned_101",
        location = "Plano de 12 semanas", status = SessionStatus.SCHEDULED
    )

    @Test fun hidesOnlyAutomaticPendingSessions() {
        assertTrue(LegacyCycleSchedule.isPendingAutomatic(original))
        assertTrue(LegacyCycleSchedule.isPendingAutomatic(original.copy(location = "Plano avançado de 12 semanas")))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(status = SessionStatus.COMPLETED)))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(status = SessionStatus.IN_PROGRESS)))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(status = SessionStatus.SKIPPED)))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(location = "Em Casa")))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(agendaAppointmentId = null)))
        assertFalse(LegacyCycleSchedule.isPendingAutomatic(original.copy(agendaAppointmentId = "planned_custom")))
    }
}
