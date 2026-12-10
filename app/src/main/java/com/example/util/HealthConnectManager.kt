package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import com.example.data.model.CardioSession
import com.example.data.model.CardioType
import com.example.data.model.WorkoutSession
import com.example.data.model.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class HealthConnectAvailability {
    AVAILABLE,
    NOT_INSTALLED,
    NOT_SUPPORTED
}

enum class HealthMetricStatus { AVAILABLE, NO_DATA, NO_PERMISSION, UNAVAILABLE }

data class HealthConnectExternalWorkout(
    val sourcePackage: String,
    val activityLabel: String,
    val title: String?,
    val startedAt: Instant,
    val durationMinutes: Long
)

data class HealthConnectDailyMetrics(
    val steps: Long = 0,
    val totalCaloriesBurned: Double = 0.0,
    val activeCaloriesBurned: Double = 0.0,
    val averageHeartRateBpm: Int? = null,
    val latestWeightKg: Double? = null,
    val isConnected: Boolean = false,
    val lastSyncTimeMillis: Long = 0L,
    val statuses: Map<String, HealthMetricStatus> = emptyMap(),
    val externalWorkouts: List<HealthConnectExternalWorkout> = emptyList()
)

data class HeartRateSample(
    val timeMillis: Long,
    val bpm: Long
)

data class HealthSyncResult(
    val success: Boolean,
    val syncedWorkoutsCount: Int = 0,
    val syncedCardiosCount: Int = 0,
    val message: String = ""
)

class HealthConnectManager(private val context: Context) {

    companion object {
        private const val TAG = "HealthConnectManager"
        const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

        val READ_EXERCISE = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val READ_STEPS = HealthPermission.getReadPermission(StepsRecord::class)
        val READ_TOTAL_ENERGY = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        val READ_ACTIVE_ENERGY = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val READ_HEART_RATE = HealthPermission.getReadPermission(HeartRateRecord::class)
        val READ_WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        val WRITE_EXERCISE = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        val WRITE_ACTIVE_ENERGY = HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class)
        val WRITE_DISTANCE = HealthPermission.getWritePermission(DistanceRecord::class)
        val WRITE_WEIGHT = HealthPermission.getWritePermission(WeightRecord::class)

        val DASHBOARD_PERMISSIONS = setOf(READ_EXERCISE, READ_STEPS, READ_TOTAL_ENERGY, READ_ACTIVE_ENERGY, READ_HEART_RATE, READ_WEIGHT)
        val SUPPORTED_PERMISSIONS = DASHBOARD_PERMISSIONS + setOf(WRITE_EXERCISE, WRITE_ACTIVE_ENERGY, WRITE_DISTANCE, WRITE_WEIGHT)

        fun exportPermissions(hasEnergy: Boolean, hasDistance: Boolean): Set<String> = buildSet {
            add(WRITE_EXERCISE)
            if (hasEnergy) add(WRITE_ACTIVE_ENERGY)
            if (hasDistance) add(WRITE_DISTANCE)
        }
    }

    private val healthConnectClient: HealthConnectClient?
        get() = if (checkAvailability() == HealthConnectAvailability.AVAILABLE) {
            // Recheck after users install/update Health Connect without killing FitPr09.
            HealthConnectClient.getOrCreate(context)
        } else null

    fun checkAvailability(): HealthConnectAvailability {
        return try {
            val status = HealthConnectClient.getSdkStatus(context)
            when (status) {
                HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.NOT_INSTALLED
                else -> HealthConnectAvailability.NOT_SUPPORTED
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Health Connect availability", e)
            HealthConnectAvailability.NOT_SUPPORTED
        }
    }

    fun createPermissionResultContract(): ActivityResultContract<Set<String>, Set<String>> {
        return PermissionController.createRequestPermissionResultContract()
    }

    /** Legacy name retained for callers. An individually granted capability is usable. */
    suspend fun hasAllPermissions(): Boolean = getGrantedPermissions().any { it in SUPPORTED_PERMISSIONS }

    suspend fun getGrantedPermissions(): Set<String> = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext emptySet()
        try {
            client.permissionController.getGrantedPermissions()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e(TAG, "Error retrieving granted permissions", e)
            emptySet()
        }
    }

    fun getOpenHealthConnectIntent(): Intent {
        return Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
    }

    fun getInstallHealthConnectIntent(): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://play.google.com/store/apps/details?id=$HEALTH_CONNECT_PACKAGE")
            setPackage("com.android.vending")
        }
    }

    suspend fun writeStrengthWorkoutSession(session: WorkoutSession): Result<String> = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext Result.failure(IllegalStateException("Health Connect não disponível"))
        val grants = getGrantedPermissions()
        if (session.status != SessionStatus.COMPLETED) return@withContext Result.failure(IllegalArgumentException("Treino não concluído"))
        if (WRITE_EXERCISE !in grants) return@withContext Result.failure(SecurityException("Autorize o envio de treinos."))
        try {
            val start = Instant.ofEpochMilli(session.startTimeMillis)
            val end = if (session.endTimeMillis > session.startTimeMillis) {
                Instant.ofEpochMilli(session.endTimeMillis)
            } else start.plusSeconds(session.durationSeconds.coerceAtLeast(1).toLong())
            exportSession(
                client, grants, "strength", session.id, start, end,
                ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                session.title, session.estimatedCalories.toDouble(), null
            )
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.w(TAG, "Unable to export strength workout", e)
            Result.failure(e)
        }
    }

    suspend fun writeCardioSession(session: CardioSession): Result<String> = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext Result.failure(IllegalStateException("Health Connect não disponível"))
        val grants = getGrantedPermissions()
        if (WRITE_EXERCISE !in grants) return@withContext Result.failure(SecurityException("Autorize o envio de treinos."))
        try {
            val start = Instant.ofEpochMilli(session.timestampMillis)
            val end = start.plusSeconds(session.durationMinutes.coerceAtLeast(1) * 60L)
            val exerciseType = when (session.type) {
                CardioType.CORRIDA -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
                CardioType.TRILHA -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
                CardioType.BICICLETA_INDOOR -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY
                CardioType.CAMINHADA_ESTEIRA, CardioType.CAMINHADA_AR_LIVRE -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                CardioType.FUTEBOL -> ExerciseSessionRecord.EXERCISE_TYPE_SOCCER
                CardioType.BICICLETA_AR_LIVRE -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
                CardioType.ELIPTICO -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
                CardioType.CARDIO_EM_CASA -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
                CardioType.HIIT -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
            }
            exportSession(
                client, grants, "cardio", session.id, start, end, exerciseType, session.type.title,
                session.caloriesBurned.toDouble(), session.distanceKm
            )
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.w(TAG, "Unable to export cardio workout", e)
            Result.failure(e)
        }
    }

    private suspend fun exportSession(
        client: HealthConnectClient,
        grants: Set<String>,
        kind: String,
        id: Long,
        start: Instant,
        end: Instant,
        exerciseType: Int,
        title: String,
        activeEnergyKcal: Double,
        distanceKm: Double?
    ): Result<String> {
        val rules = ZoneId.systemDefault().rules
        val startOffset = rules.getOffset(start)
        val endOffset = rules.getOffset(end)
        val metadata = { metric: String ->
            healthExportMetadata(kind, id, start.toEpochMilli(), metric)
        }
        val records = mutableListOf<androidx.health.connect.client.records.Record>(
            ExerciseSessionRecord(
                startTime = start, startZoneOffset = startOffset,
                endTime = end, endZoneOffset = endOffset,
                exerciseType = exerciseType, title = title,
                metadata = metadata("exercise")
            )
        )
        if (WRITE_ACTIVE_ENERGY in grants && activeEnergyKcal.isFinite() && activeEnergyKcal > 0) {
            records.add(ActiveCaloriesBurnedRecord(
                startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
                energy = healthConnectActiveEnergy(activeEnergyKcal), metadata = metadata("active-energy")
            ))
        }
        // An exercise estimate is not a total-energy record; writing both can mislead daily totals.
        if (WRITE_DISTANCE in grants && distanceKm != null && distanceKm.isFinite() && distanceKm > 0) {
            records.add(DistanceRecord(
                startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
                distance = Length.meters(distanceKm * 1000.0), metadata = metadata("distance")
            ))
        }
        val response = client.insertRecords(records)
        return Result.success(response.recordIdsList.firstOrNull() ?: "synced")
    }

    suspend fun writeWeight(weightKg: Double, timestampMillis: Long = System.currentTimeMillis()): Result<Boolean> = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext Result.failure(IllegalStateException("Health Connect não disponível"))
        if (WRITE_WEIGHT !in getGrantedPermissions()) return@withContext Result.failure(SecurityException("Autorize o envio de peso."))
        try {
            val instant = Instant.ofEpochMilli(timestampMillis)
            client.insertRecords(listOf(WeightRecord(
                time = instant,
                zoneOffset = ZoneId.systemDefault().rules.getOffset(instant),
                weight = Mass.kilograms(weightKg),
                metadata = healthExportMetadata("body", 0L, timestampMillis, "weight")
            )))
            Result.success(true)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.w(TAG, "Unable to export weight", e)
            Result.failure(e)
        }
    }

    /** Read each metric independently so a declined permission does not mask other data. */
    suspend fun readTodayHealthMetrics(): HealthConnectDailyMetrics = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext HealthConnectDailyMetrics()
        val grants = getGrantedPermissions()
        val statuses = mutableMapOf<String, HealthMetricStatus>()
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val startOfDay = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
        val todayRange = TimeRangeFilter.between(startOfDay, now.coerceAtLeast(startOfDay.plusMillis(1)))

        suspend fun <T> read(permission: String, action: suspend () -> T?): T? {
            if (permission !in grants) {
                statuses[permission] = HealthMetricStatus.NO_PERMISSION
                return null
            }
            return try {
                action().also {
                    statuses[permission] = if (it == null) HealthMetricStatus.NO_DATA else HealthMetricStatus.AVAILABLE
                }
            } catch (e: CancellationException) { throw e }
            catch (e: SecurityException) {
                statuses[permission] = HealthMetricStatus.NO_PERMISSION
                null
            } catch (e: Exception) {
                statuses[permission] = HealthMetricStatus.UNAVAILABLE
                Log.w(TAG, "Unable to read authorized health metric", e)
                null
            }
        }
        val steps = read(READ_STEPS) {
            client.aggregate(AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL), timeRangeFilter = todayRange
            ))[StepsRecord.COUNT_TOTAL]
        }
        val total = read(READ_TOTAL_ENERGY) {
            client.aggregate(AggregateRequest(
                metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), timeRangeFilter = todayRange
            ))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories
        }
        val active = read(READ_ACTIVE_ENERGY) {
            client.aggregate(AggregateRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), timeRangeFilter = todayRange
            ))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
        }
        val weight = read(READ_WEIGHT) {
            client.readRecords(ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.between(now.minus(30, ChronoUnit.DAYS), now),
                ascendingOrder = false, pageSize = 1
            )).records.firstOrNull()?.weight?.inKilograms
        }
        val heart = read(READ_HEART_RATE) {
            client.readRecords(ReadRecordsRequest(
                recordType = HeartRateRecord::class, timeRangeFilter = todayRange,
                ascendingOrder = false, pageSize = 5
            )).records.flatMap { it.samples }
                .filter { it.time >= startOfDay && it.time <= now && it.beatsPerMinute > 0 }
                .takeIf { it.isNotEmpty() }?.map { it.beatsPerMinute }?.average()?.toInt()
        }
        val externalWorkouts = read(READ_EXERCISE) {
            client.readRecords(ReadRecordsRequest(
                recordType = ExerciseSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(now.minus(7, ChronoUnit.DAYS), now),
                ascendingOrder = false, pageSize = 50
            )).records
                .filter { it.metadata.dataOrigin.packageName != context.packageName }
                .take(8)
                .map {
                    HealthConnectExternalWorkout(
                        sourcePackage = it.metadata.dataOrigin.packageName,
                        activityLabel = healthActivityLabel(it.exerciseType),
                        title = it.title,
                        startedAt = it.startTime,
                        durationMinutes = java.time.Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0)
                    )
                }.takeIf { it.isNotEmpty() }
        }
        HealthConnectDailyMetrics(
            steps = steps ?: 0, totalCaloriesBurned = total ?: 0.0, activeCaloriesBurned = active ?: 0.0,
            averageHeartRateBpm = heart, latestWeightKg = weight,
            isConnected = grants.any { it in SUPPORTED_PERMISSIONS },
            lastSyncTimeMillis = if (statuses.values.any {
                it == HealthMetricStatus.AVAILABLE || it == HealthMetricStatus.NO_DATA
            }) System.currentTimeMillis() else 0L,
            statuses = statuses, externalWorkouts = externalWorkouts.orEmpty()
        )
    }

    /** Historical samples already synced to Health Connect, never a live watch feed. */
    suspend fun readHeartRateForInterval(startMillis: Long, endMillis: Long): List<HeartRateSample> = withContext(Dispatchers.IO) {
        val client = healthConnectClient ?: return@withContext emptyList()
        if (endMillis <= startMillis || READ_HEART_RATE !in getGrantedPermissions()) return@withContext emptyList()
        try {
            val response = client.readRecords(ReadRecordsRequest(
                recordType = HeartRateRecord::class,
                timeRangeFilter = TimeRangeFilter.between(Instant.ofEpochMilli(startMillis), Instant.ofEpochMilli(endMillis)),
                ascendingOrder = true
            ))
            response.records.flatMap { record ->
                record.samples.map { sample ->
                    HeartRateSample(timeMillis = sample.time.toEpochMilli(), bpm = sample.beatsPerMinute)
                }.filter { it.timeMillis in startMillis until endMillis }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.w(TAG, "Unable to read heart rate interval", e)
            emptyList()
        }
    }

    suspend fun syncAllHistory(
        workouts: List<WorkoutSession>,
        cardios: List<CardioSession>
    ): HealthSyncResult = withContext(Dispatchers.IO) {
        if (healthConnectClient == null) return@withContext HealthSyncResult(false, message = "Health Connect não está disponível.")
        val grants = getGrantedPermissions()
        if (WRITE_EXERCISE !in grants) return@withContext HealthSyncResult(false, message = "Autorize o envio de treinos no Health Connect.")
        val completed = workouts.filter { it.status == SessionStatus.COMPLETED }
        if (completed.isEmpty() && cardios.isEmpty()) {
            return@withContext HealthSyncResult(false, message = "Nenhum treino concluído para enviar.")
        }

        var syncedWorkouts = 0
        var syncedCardios = 0
        for (workout in completed) if (writeStrengthWorkoutSession(workout).isSuccess) syncedWorkouts++
        for (cardio in cardios) if (writeCardioSession(cardio).isSuccess) syncedCardios++
        val failures = completed.size + cardios.size - syncedWorkouts - syncedCardios
        val omitted = buildList {
            if (WRITE_ACTIVE_ENERGY !in grants && (completed.any { it.estimatedCalories > 0 } || cardios.any { it.caloriesBurned > 0 })) add("calorias ativas")
            if (WRITE_DISTANCE !in grants && cardios.any { (it.distanceKm ?: 0.0) > 0 }) add("distância")
        }
        val details = buildString {
            append("$syncedWorkouts treinos de força e $syncedCardios cardios enviados ao Health Connect.")
            if (failures > 0) append(" Falha em $failures registros; você pode tentar novamente.")
            if (omitted.isNotEmpty()) append(" Sem autorização para " + omitted.joinToString(" e ") + ".")
        }
        HealthSyncResult(
            success = failures == 0, syncedWorkoutsCount = syncedWorkouts,
            syncedCardiosCount = syncedCardios, message = details
        )
    }
}

internal fun healthExportMetadata(kind: String, id: Long, startMillis: Long, metric: String): Metadata =
    Metadata(clientRecordId = "fitpr09-v1:$kind:$id:$startMillis:$metric", clientRecordVersion = 0L)

internal fun healthConnectActiveEnergy(kcal: Double): Energy = Energy.kilocalories(kcal)

private fun healthActivityLabel(type: Int): String = when (type) {
    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Musculação"
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Corrida"
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Trilha"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Bicicleta ergométrica"
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Caminhada"
    ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Futebol"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Ciclismo"
    ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elíptico"
    ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
    else -> "Treino"
}
