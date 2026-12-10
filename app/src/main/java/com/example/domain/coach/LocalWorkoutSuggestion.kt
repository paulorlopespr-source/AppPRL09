package com.example.domain.coach

import com.example.data.model.AIWorkoutPlanResult
import com.example.data.model.Equipment
import com.example.data.model.Exercise
import com.example.data.model.ExerciseSetEntry
import com.example.data.model.WorkoutCategory
import com.example.data.model.WorkoutExercisePlan
import java.text.Normalizer
import java.util.Locale

internal object LocalWorkoutSuggestion {
    private fun clean(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).trim()

    fun build(
        catalog: List<Exercise>,
        availableMinutes: Int,
        equipmentNames: List<String>,
        focus: String?,
        lowerVolume: Boolean
    ): AIWorkoutPlanResult {
        require(availableMinutes in 10..240) { "Informe um tempo entre 10 e 240 minutos." }
        val available = equipmentNames.map(::clean).filter(String::isNotBlank).toSet()
        val known = Equipment.entries.filter {
            clean(it.displayName) in available || clean(it.name.replace('_', ' ')) in available
        }.toSet() + Equipment.PESO_CORPO
        val equipment = if (Equipment.SUPORTE_BARRA in known) known else known - Equipment.BARRA
        val compatible = catalog.filter { it.id > 0 && it.equipment in equipment }
        val filter = clean(focus.orEmpty())
        val matching = compatible.filter { filter.isBlank() ||
            clean(it.name).contains(filter) ||
            clean(it.muscleGroup.displayName).contains(filter) }
        val options = (if (matching.isNotEmpty()) matching else compatible)
            .sortedWith(compareBy<Exercise> { it.equipment == Equipment.PESO_CORPO }.thenBy { it.id })
        val maxExercises = if (lowerVolume) 3 else 5
        val sets = if (lowerVolume || availableMinutes < 25) 2 else 3
        val warmupSeconds = 180
        var estimate = warmupSeconds
        val plan = options.map { exercise ->
            val rest = exercise.defaultRestSeconds.coerceIn(45, 120)
            val reps = exercise.defaultReps.coerceIn(6, 15)
            val block = 45 + sets * (45 + rest)
            Triple(exercise, block, WorkoutExercisePlan(
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                muscleGroup = exercise.muscleGroup.displayName,
                sets = (1..sets).map { ExerciseSetEntry(it, 0.0, reps, restSeconds = rest) },
                targetRestSeconds = rest
            ))
        }.sortedBy { it.second }.fold(mutableListOf<Pair<Exercise, WorkoutExercisePlan>>()) { chosen, row ->
            if (chosen.size < maxExercises && estimate + row.second <= availableMinutes * 60 &&
                chosen.none { it.first.muscleGroup == row.first.muscleGroup }) {
                chosen.add(row.first to row.third)
                estimate += row.second
            }
            chosen
        }.map { it.second }
        require(plan.isNotEmpty()) { "Não encontrei exercício compatível com o tempo e os equipamentos informados." }
        return AIWorkoutPlanResult(
            title = "Sugestão de treino",
            subtitle = if (lowerVolume) "Volume reduzido" else "Montado neste aparelho",
            category = WorkoutCategory.FULLBODY,
            durationMinutes = (estimate + 59) / 60,
            description = if (filter.isNotBlank() && matching.isEmpty())
                "Não encontrei esse foco. Veja uma alternativa com os equipamentos informados."
            else "A carga fica em aberto para você ajustar.",
            exercises = plan
        )
    }
}
