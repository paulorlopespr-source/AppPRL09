package com.example.domain.training

import com.example.data.model.CardioType
import com.example.data.model.Equipment

object HomeCardioOptions {
    const val HOME = "Em Casa"
    const val OUTDOOR = "Ao Ar Livre / Parque"

    fun options(atHome: Boolean, equipment: Set<Equipment>): List<CardioType> =
        if (atHome) buildList {
            add(CardioType.CARDIO_EM_CASA)
            if (Equipment.BICICLETA in equipment) add(CardioType.BICICLETA_INDOOR)
            if (Equipment.ESTEIRA in equipment) add(CardioType.CAMINHADA_ESTEIRA)
        } else listOf(CardioType.CAMINHADA_AR_LIVRE, CardioType.CORRIDA,
            CardioType.BICICLETA_AR_LIVRE, CardioType.TRILHA)

    fun resolve(requested: CardioType?, options: List<CardioType>): CardioType =
        requested?.takeIf { it in options } ?: options.first()
}
