package com.example.domain.coach

import com.example.data.model.AICoachMessage
import com.example.data.model.AIWorkoutPlanResult
import com.example.data.model.UserProfile
import com.example.data.repository.FitnessRepository
import kotlinx.coroutines.flow.first

/** Offline coach: reads the local catalog and uses recorded metrics, not a remote model. */
class CoachPRL09Service(private val repository: FitnessRepository) {

    suspend fun ask(question: String, profile: UserProfile, context: CoachPRL09Context): AICoachMessage {
        val grounded = """
            Você é o Coach PRL09. Responda em português claro e objetivo.
            REGRAS OBRIGATÓRIAS:
            1. Os números do CONTEXTO DO APP são a fonte de verdade. Não recalcule, estime ou invente métricas existentes.
            2. Se um dado não estiver no contexto, diga que ele não está disponível.
            3. Diferencie fato registrado no app de sugestão de treinamento.
            4. Explique tendências usando os períodos fornecidos; não crie sessões, PRs, pesos, distâncias ou readiness inexistentes.
            5. Recomendações de treino devem respeitar readiness e histórico, sem diagnóstico médico.

            ${context.asGroundedText()}
        """.trimIndent()
        return repository.askAICoach(question, profile, grounded)
    }

    suspend fun generateAdaptedWorkout(
        profile: UserProfile,
        context: CoachPRL09Context,
        availableMinutes: Int,
        availableEquipment: List<String>,
        focus: String?
    ): AIWorkoutPlanResult {
        return LocalWorkoutSuggestion.build(
            catalog = repository.allExercises.first(),
            availableMinutes = availableMinutes,
            equipmentNames = availableEquipment,
            focus = focus,
            lowerVolume = context.readinessScore?.let { it < 55 } ?: false
        )
    }
}
