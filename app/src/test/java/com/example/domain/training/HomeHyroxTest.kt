package com.example.domain.training

import com.example.data.model.Equipment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeHyroxTest {
    @Test fun bothModelsAlternateMovementAndNoEquipmentStations() {
        for (model in HomeHyroxModel.entries) {
            val stations = HomeHyrox.stations(model, emptySet())
            assertEquals(6, stations.size)
            assertTrue(stations.filterIndexed { i, _ -> i % 2 == 0 }.all { it.name == "Marcha ou caminhada" })
            assertFalse(stations.any { "barra" in it.name || "Transporte de peso" == it.name })
        }
    }

    @Test fun requiresBothBarAndPlatesBeforeSuggestingBarbell() {
        assertFalse(HomeHyrox.stations(HomeHyroxModel.B, setOf(Equipment.BARRA)).any { "barra" in it.name })
        assertTrue(HomeHyrox.stations(HomeHyroxModel.B, setOf(Equipment.BARRA, Equipment.ANILHAS)).any { "barra e anilhas" in it.name })
        assertTrue(HomeHyrox.stations(HomeHyroxModel.A, setOf(Equipment.HALTERES)).any { it.name == "Transporte de peso" })
    }
}
