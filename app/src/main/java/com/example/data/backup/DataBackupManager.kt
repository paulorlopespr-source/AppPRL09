package com.example.data.backup

import android.content.Context
import com.example.data.local.AppDatabase
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.DefaultFitnessData
import com.example.data.model.AgendaCustomAppointment
import com.example.data.model.CycleReassessment
import com.example.data.model.InitialAssessment
import com.example.data.model.JourneyUnlock
import com.example.data.model.PlannedWorkout
import com.example.data.model.TrainingCycle
import com.example.data.model.BodyMeasurement
import com.example.data.model.CardioSession
import com.example.data.model.Exercise
import com.example.data.model.ExercisePerformanceTarget
import com.example.data.model.MealLog
import com.example.data.model.ProgressPhoto
import com.example.data.model.UserMedal
import com.example.data.model.UserProfile
import com.example.data.model.SessionStatus
import com.example.data.model.WorkoutSession
import com.example.data.model.WorkoutTemplate
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import okio.Buffer
import okio.buffer
import okio.source
import com.squareup.moshi.JsonReader

@JsonClass(generateAdapter = true)
data class CompleteAppBackup(
    val appIdentifier: String = "FitPr09",
    val backupSchemaVersion: Int = 9,
    val backupTimestampMillis: Long = System.currentTimeMillis(),
    val totalWorkoutsCount: Int = 0,
    val totalCardiosCount: Int = 0,
    val userProfile: UserProfile? = null,
    val exercises: List<Exercise> = emptyList(),
    val workoutTemplates: List<WorkoutTemplate> = emptyList(),
    val workoutSessions: List<WorkoutSession> = emptyList(),
    val cardioSessions: List<CardioSession> = emptyList(),
    val bodyMeasurements: List<BodyMeasurement> = emptyList(),
    val progressPhotos: List<ProgressPhoto> = emptyList(),
    val exerciseTargets: List<ExercisePerformanceTarget> = emptyList(),
    val mealLogs: List<MealLog> = emptyList(),
    val userMedals: List<UserMedal> = emptyList(),
    val unlockedMedalIds: List<String> = emptyList(),
    val customAppointments: List<AgendaCustomAppointment> = emptyList(),
    val initialAssessments: List<InitialAssessment> = emptyList(),
    val trainingCycles: List<TrainingCycle> = emptyList(),
    val plannedWorkouts: List<PlannedWorkout> = emptyList(),
    val cycleReassessments: List<CycleReassessment> = emptyList(),
    val journeyUnlocks: List<JourneyUnlock> = emptyList(),
    val prefKeepScreenOn: Boolean = true
)

data class BackupImportResult(
    val isSuccess: Boolean,
    val summaryMessage: String,
    val workoutsRestored: Int = 0,
    val cardiosRestored: Int = 0,
    val templatesRestored: Int = 0,
    val measurementsRestored: Int = 0,
    val errorMessage: String? = null
)

class DataBackupManager(
    private val context: Context,
    private val database: AppDatabase
) {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val backupAdapter = moshi.adapter(CompleteAppBackup::class.java)
    private val appointmentAdapter = moshi.adapter<List<AgendaCustomAppointment>>(
        Types.newParameterizedType(List::class.java, AgendaCustomAppointment::class.java)
    )
    private val prefs get() = context.getSharedPreferences("fitpr09_prefs", Context.MODE_PRIVATE)

    suspend fun exportTo(uri: Uri) = withContext(Dispatchers.IO) {
        val bytes = generateCompleteBackupJson().toByteArray(Charsets.UTF_8)
        // Reject oversized exports before writing so they are not mistaken for restorable copies.
        require(bytes.size <= MAX_BYTES)
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    suspend fun restoreFrom(uri: Uri): BackupImportResult = withContext(Dispatchers.IO) {
        try {
            val input = requireNotNull(context.contentResolver.openInputStream(uri))
            val json = input.source().buffer().use { source ->
                require(!source.request(MAX_BYTES + 1L))
                source.readUtf8()
            }
            restoreCompleteBackup(json)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            BackupImportResult(false, "Não foi possível ler o arquivo (limite: 32 MB).")
        }
    }

    suspend fun generateCompleteBackupJson(): String = withContext(Dispatchers.IO) {
        val dao = database.fitnessDao()
        val snapshot = database.withTransaction {
            val sessions = dao.getAllWorkoutSessions().first().filter { it.status != SessionStatus.IN_PROGRESS }
            val cardios = dao.getAllCardioSessions().first()
            CompleteAppBackup(
                totalWorkoutsCount = sessions.size,
                totalCardiosCount = cardios.size,
                userProfile = dao.getUserProfile().first()?.copy(photoUri = null),
                exercises = dao.getAllExercises().first(),
                workoutTemplates = dao.getAllWorkoutTemplates().first(),
                workoutSessions = sessions,
                cardioSessions = cardios,
                bodyMeasurements = dao.getAllBodyMeasurements().first(),
                exerciseTargets = dao.getAllExerciseTargets().first(),
                mealLogs = dao.getAllMealLogs().first(),
                userMedals = dao.getAllMedals().first(),
                unlockedMedalIds = prefs.getStringSet("unlocked_medals_backup", null).orEmpty().toList(),
                customAppointments = readAppointments(),
                initialAssessments = dao.getInitialAssessments().first(),
                trainingCycles = dao.getBackupTrainingCycles().first(),
                plannedWorkouts = dao.getAllPlannedWorkouts().first(),
                cycleReassessments = dao.getBackupCycleReassessments().first(),
                journeyUnlocks = dao.getJourneyUnlocks().first(),
                prefKeepScreenOn = prefs.getBoolean("pref_keep_screen_on", true)
            )
        }
        backupAdapter.toJson(snapshot)
    }

    suspend fun restoreCompleteBackup(jsonString: String): BackupImportResult = withContext(Dispatchers.IO) {
        try {
            // Moshi defaults are convenient for optional fields, but are not validation.
            val header = JsonReader.of(Buffer().writeUtf8(jsonString)).use { reader ->
                var identifier: String? = null
                var version: Int? = null
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "appIdentifier" -> {
                            require(identifier == null)
                            identifier = reader.nextString()
                        }
                        "backupSchemaVersion" -> {
                            require(version == null)
                            version = reader.nextInt()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                identifier to version
            }
            if (header.first != "FitPr09" || header.second !in setOf(8, 9)) {
                return@withContext BackupImportResult(false, "Este arquivo não é uma cópia compatível do FitPr09.")
            }
            val backup = requireNotNull(backupAdapter.fromJson(jsonString))
            require(backup.totalWorkoutsCount == backup.workoutSessions.size)
            require(backup.totalCardiosCount == backup.cardioSessions.size)
            require(backup.userProfile == null || backup.userProfile.id == 1)
            val appointments = readAppointments()
            val mergedAppointments = appointments + newRows(
                appointments, backup.customAppointments, { it.id }
            )
            val appointmentJson = appointmentAdapter.toJson(mergedAppointments)
            val unlocked = prefs.getStringSet("unlocked_medals_backup", null).orEmpty() + backup.unlockedMedalIds
            val dao = database.fitnessDao()
            // Do not allow cancellation between a successful database commit and applying preferences.
            withContext(NonCancellable) {
                database.withTransaction {
                    val current = dao.getUserProfile().first()
                    val profile = backup.userProfile?.copy(photoUri = current?.photoUri)
                    val defaultProfile = DefaultFitnessData.getDefaultUserProfile()
                    val demoProfile = current?.copy(photoUri = null) == defaultProfile
                    if (profile != null && profile != current) {
                        if (current != null && !demoProfile) throw BackupConflict()
                        dao.insertUserProfile(profile)
                    }

                    val exercises = newRows(dao.getAllExercises().first(), backup.exercises, { it.id })
                    dao.insertExercises(exercises)
                    val templates = newRows(dao.getAllWorkoutTemplates().first(), backup.workoutTemplates, { it.id })
                    templates.forEach { dao.insertWorkoutTemplate(it) }

                    // Dated examples differ by install time. Allow replacement only for unchanged seed rows.
                    val demoWorkouts = if (demoProfile) DefaultFitnessData.getDefaultWorkoutSessions().associateBy { it.id } else emptyMap()
                    val importedWorkouts = newRows(dao.getAllWorkoutSessions().first(), backup.workoutSessions.filter { it.status != SessionStatus.IN_PROGRESS }, { it.id }) { local ->
                        val demo = demoWorkouts[local.id]
                        demo != null && local.copy(
                            dateEpochDay = demo.dateEpochDay, startTimeMillis = demo.startTimeMillis,
                            endTimeMillis = demo.endTimeMillis
                        ) == demo
                    }.sizeAlso { dao.insertWorkoutSession(it) }

                    val currentCardios = dao.getAllCardioSessions().first()
                    val cardioByUuid = currentCardios.associateBy { it.sessionUuid }
                    require(backup.cardioSessions.map { it.sessionUuid }.distinct().size == backup.cardioSessions.size)
                    val importedCardio = newRows(currentCardios, backup.cardioSessions.filter { incoming ->
                        val existing = cardioByUuid[incoming.sessionUuid]
                        if (existing != null && existing != incoming.copy(id = existing.id)) throw BackupConflict()
                        existing == null
                    }, { it.id }).sizeAlso { check(dao.insertCardioSession(it) != -1L) }

                    val importedMeasurements = newRows(dao.getAllBodyMeasurements().first(), backup.bodyMeasurements, { it.id })
                        .sizeAlso { dao.insertBodyMeasurement(it) }

                    val demoTargets = if (demoProfile) DefaultFitnessData.getDefaultExerciseTargets().associateBy { it.id } else emptyMap()
                    newRows(dao.getAllExerciseTargets().first(), backup.exerciseTargets, { it.id }) { local ->
                        val demo = demoTargets[local.id]
                        demo != null && local.copy(
                            createdAtEpochDay = demo.createdAtEpochDay, targetDateEpochDay = demo.targetDateEpochDay
                        ) == demo
                    }.forEach { dao.insertExerciseTarget(it) }

                    val demoMeals = if (demoProfile) DefaultFitnessData.getDefaultMealLogs().associateBy { it.id } else emptyMap()
                    newRows(dao.getAllMealLogs().first(), backup.mealLogs, { it.id }) { local ->
                        val demo = demoMeals[local.id]
                        demo != null && local.copy(dateEpochDay = demo.dateEpochDay, timestampMillis = demo.timestampMillis) == demo
                    }.forEach { dao.insertMealLog(it) }

                    newRows(dao.getInitialAssessments().first(), backup.initialAssessments, { it.id })
                        .forEach { dao.insertInitialAssessment(it) }
                    newRows(dao.getBackupTrainingCycles().first(), backup.trainingCycles, { it.id })
                        .forEach { dao.insertTrainingCycle(it) }
                    newRows(dao.getAllPlannedWorkouts().first(), backup.plannedWorkouts, { it.id })
                        .forEach { dao.insertPlannedWorkout(it) }
                    newRows(dao.getBackupCycleReassessments().first(), backup.cycleReassessments, { it.id })
                        .forEach { dao.insertCycleReassessment(it) }
                    val currentUnlocks = dao.getJourneyUnlocks().first()
                    val unlocksByLevel = currentUnlocks.associateBy { it.cardLevel }
                    val incomingUnlocks = backup.journeyUnlocks.map { it.copy(id = unlocksByLevel[it.cardLevel]?.id ?: 0) }
                    newRows(currentUnlocks, incomingUnlocks, { it.cardLevel })
                        .forEach { check(dao.insertJourneyUnlock(it) != -1L) }

                    val medals = dao.getAllMedals().first().associateBy { it.id }
                    require(backup.userMedals.map { it.id }.distinct().size == backup.userMedals.size)
                    backup.userMedals.forEach { incoming ->
                        val old = medals[incoming.id]
                        val merged = old?.copy(
                            isUnlocked = old.isUnlocked || incoming.isUnlocked,
                            progressCurrent = maxOf(old.progressCurrent, incoming.progressCurrent),
                            unlockedDateEpochDay = listOfNotNull(old.unlockedDateEpochDay, incoming.unlockedDateEpochDay).minOrNull()
                        ) ?: incoming
                        if (merged != old) dao.upsertBackupMedal(merged)
                    }

                    BackupImportResult(
                        isSuccess = true,
                        summaryMessage = "Cópia restaurada: $importedWorkouts treino(s) e $importedCardio cardio(s) adicionados ou atualizados. Fotos não foram importadas.",
                        workoutsRestored = importedWorkouts,
                        cardiosRestored = importedCardio,
                        templatesRestored = templates.size,
                        measurementsRestored = importedMeasurements
                    )
                }.also {
                    prefs.edit()
                        .putStringSet("unlocked_medals_backup", unlocked)
                        .putString(APPOINTMENTS_KEY, appointmentJson)
                        .putBoolean("pref_keep_screen_on", backup.prefKeepScreenOn)
                        .apply()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: BackupConflict) {
            BackupImportResult(false, "Há registros diferentes com o mesmo código. A cópia não foi aplicada; seus dados foram preservados.")
        } catch (_: Exception) {
            BackupImportResult(false, "Não foi possível restaurar esta cópia. Verifique se o arquivo está íntegro.")
        }
    }

    private fun readAppointments(): List<AgendaCustomAppointment> =
        prefs.getString(APPOINTMENTS_KEY, null)?.let { requireNotNull(appointmentAdapter.fromJson(it)) }.orEmpty()

    private inline fun <T, K> newRows(
        current: List<T>, incoming: List<T>, key: (T) -> K, canReplace: (T) -> Boolean = { false }
    ): List<T> {
        val local = current.associateBy(key)
        require(incoming.map(key).distinct().size == incoming.size)
        return incoming.filter { record ->
            val old = local[key(record)]
            when {
                old == null -> true
                old == record -> false
                canReplace(old) -> true
                else -> throw BackupConflict()
            }
        }
    }

    private inline fun <T> List<T>.sizeAlso(insert: (T) -> Unit): Int {
        forEach(insert)
        return size
    }

    private class BackupConflict : RuntimeException()

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
        const val APPOINTMENTS_KEY = "backup_custom_appointments_json"
    }
}
