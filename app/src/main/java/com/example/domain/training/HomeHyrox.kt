package com.example.domain.training

import com.example.data.model.Equipment

enum class HomeHyroxModel(val label: String) {
    A("A · Pernas e transporte"),
    B("B · Puxada e controle")
}

data class HomeHyroxStation(val name: String, val cue: String)

object HomeHyrox {
    private val move = HomeHyroxStation(
        "Marcha ou caminhada",
        "Até 1 minuto no seu ritmo. Use o lado livre de até 20 m, vire andando ou marche no lugar."
    )

    fun stations(model: HomeHyroxModel, equipment: Set<Equipment>): List<HomeHyroxStation> {
        val handWeights = Equipment.HALTERES in equipment || Equipment.KETTLEBELL in equipment
        val barbell = Equipment.BARRA in equipment && Equipment.ANILHAS in equipment
        val work = when (model) {
            HomeHyroxModel.A -> listOf(
                if (handWeights) HomeHyroxStation("Agachamento com peso à frente", "6 a 8 repetições com carga que você já controla.")
                else HomeHyroxStation("Agachamento sem carga", "6 a 8 repetições, na amplitude confortável."),
                if (handWeights) HomeHyroxStation("Transporte de peso", "Caminhe até 20 m com carga leve. Volte sem pressa.")
                else HomeHyroxStation("Marcha controlada", "Marche no lugar por até 30 segundos."),
                HomeHyroxStation("Avanço para trás com apoio", "4 a 6 por lado, sem carga.")
            )
            HomeHyroxModel.B -> listOf(
                when {
                    barbell -> HomeHyroxStation("Remada com barra e anilhas", "6 a 8 repetições com carga que você já controla.")
                    handWeights -> HomeHyroxStation("Remada unilateral com peso", "6 a 8 por lado, com apoio estável.")
                    Equipment.ELASTICO in equipment -> HomeHyroxStation("Remada com elástico", "6 a 8 repetições. Use fixação firme própria para elástico.")
                    else -> HomeHyroxStation("Retração das escápulas", "8 repetições em pé, sem carga e sem pressa.")
                },
                HomeHyroxStation("Flexão na parede", "6 a 8 repetições controladas."),
                HomeHyroxStation("Elevação de panturrilhas", "8 repetições, com apoio firme.")
            )
        }
        return work.flatMap { listOf(move, it) }
    }
}
