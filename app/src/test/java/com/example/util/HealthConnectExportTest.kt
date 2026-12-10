package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConnectCompatibilityTest {
    @Test fun convertingEstimatedKilocaloriesPreservesTheirMagnitude() {
        val energy = healthConnectActiveEnergy(237.5)
        assertEquals(237.5, energy.inKilocalories, 0.00001)
        assertEquals(237500.0, energy.inCalories, 0.00001)
    }

    @Test fun repeatedExportUsesTheSameClientRecordIdAndVersion() {
        val first = healthExportMetadata("cardio", 7L, 123456L, "exercise")
        val again = healthExportMetadata("cardio", 7L, 123456L, "exercise")
        assertEquals(first.clientRecordId, again.clientRecordId)
        assertEquals(first.clientRecordVersion, again.clientRecordVersion)
        assertNotEquals(first.clientRecordId, healthExportMetadata("strength", 7L, 123456L, "exercise").clientRecordId)
        assertNotEquals(first.clientRecordId, healthExportMetadata("cardio", 7L, 123456L, "distance").clientRecordId)
        assertNotEquals(first.clientRecordId, healthExportMetadata("cardio", 7L, 654321L, "exercise").clientRecordId)
    }

    @Test fun optionalDistanceIsOnlyRequestedForExportsContainingDistance() {
        val minimal = HealthConnectManager.exportPermissions(hasEnergy = false, hasDistance = false)
        val withDistance = HealthConnectManager.exportPermissions(hasEnergy = false, hasDistance = true)
        val withEnergy = HealthConnectManager.exportPermissions(hasEnergy = true, hasDistance = false)
        assertEquals(setOf(HealthConnectManager.WRITE_EXERCISE), minimal)
        assertTrue(HealthConnectManager.WRITE_DISTANCE in withDistance)
        assertFalse(HealthConnectManager.WRITE_ACTIVE_ENERGY in withDistance)
        assertTrue(HealthConnectManager.WRITE_ACTIVE_ENERGY in withEnergy)
        assertFalse(HealthConnectManager.WRITE_DISTANCE in withEnergy)
        assertFalse(HealthConnectManager.WRITE_DISTANCE in HealthConnectManager.DASHBOARD_PERMISSIONS)
    }
}
