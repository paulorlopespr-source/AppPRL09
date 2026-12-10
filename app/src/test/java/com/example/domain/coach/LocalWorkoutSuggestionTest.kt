package com.example.domain.coach

import com.example.data.model.Equipment
import com.example.data.model.Exercise
import com.example.data.model.MuscleGroup
import org.junit.Assert.*
import org.junit.Test

class LocalWorkoutSuggestionTest {
    private val catalog = listOf(
        Exercise(id = 10, name = "Agachamento", muscleGroup = MuscleGroup.QUADRICEPS, equipment = Equipment.PESO_CORPO),
        Exercise(id = 11, name = "Supino", muscleGroup = MuscleGroup.PEITO, equipment = Equipment.BARRA),
        Exercise(id = 12, name = "Remada", muscleGroup = MuscleGroup.COSTAS, equipment = Equipment.HALTERES)
    )

    @Test fun fitsTheTimeAndDoesNotInventEquipmentOrLoad() {
        val plan = LocalWorkoutSuggestion.build(catalog, 10, listOf("halteres", "barra"), "Costas", lowerVolume = false)
        assertTrue(plan.durationMinutes <= 10)
        assertEquals(listOf(12L), plan.exercises.map { it.exerciseId })
        assertTrue(plan.exercises.flatMap { it.sets }.all { it.weightKg == 0.0 })
    }

    @Test fun defaultsToBodyWeightForUnrecognizedEquipment() {
        val plan = LocalWorkoutSuggestion.build(catalog, 30, listOf("desconhecido"), null, lowerVolume = true)
        assertEquals(listOf(10L), plan.exercises.map { it.exerciseId })
        assertEquals(2, plan.exercises.first().sets.size)
    }
}
