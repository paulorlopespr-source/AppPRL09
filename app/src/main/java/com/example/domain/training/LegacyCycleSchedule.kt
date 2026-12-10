package com.example.domain.training

import com.example.data.model.SessionStatus
import com.example.data.model.WorkoutSession

/** Display only: keep persisted sessions and backups untouched. */
object LegacyCycleSchedule {
    private val automaticId = Regex("planned_[0-9]+")
    private val automaticLocations = setOf("Plano de 12 semanas", "Plano avançado de 12 semanas")

    fun isPendingAutomatic(session: WorkoutSession): Boolean =
        session.status == SessionStatus.SCHEDULED &&
            session.agendaAppointmentId?.matches(automaticId) == true &&
            session.location in automaticLocations
}
