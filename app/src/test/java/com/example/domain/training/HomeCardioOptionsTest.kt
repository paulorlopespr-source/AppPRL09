package com.example.domain.training

import com.example.data.model.CardioType
import com.example.data.model.Equipment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardioOptionsTest {
    @Test fun homeWithoutEquipmentStillHasCardio() {
        assertEquals(listOf(CardioType.CARDIO_EM_CASA), HomeCardioOptions.options(true, emptySet()))
    }

    @Test fun machinesRequireTheirOwnEquipmentAndNeverOfferOutdoorBike() {
        val home = HomeCardioOptions.options(true, setOf(Equipment.BICICLETA, Equipment.ESTEIRA, Equipment.BARRA))
        assertEquals(listOf(CardioType.CARDIO_EM_CASA, CardioType.BICICLETA_INDOOR, CardioType.CAMINHADA_ESTEIRA), home)
        assertEquals(CardioType.CARDIO_EM_CASA, HomeCardioOptions.resolve(CardioType.BICICLETA_AR_LIVRE, home))
        assertTrue(CardioType.BICICLETA_AR_LIVRE in HomeCardioOptions.options(false, emptySet()))
    }
}
