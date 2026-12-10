package com.example.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AgendaCustomAppointment
import com.example.data.model.UserProfile
import com.example.data.model.WorkoutSession
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataBackupManagerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("fitpr09_prefs", Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(CompleteAppBackup::class.java)
    private val agendaAdapter = moshi.adapter<List<AgendaCustomAppointment>>(
        Types.newParameterizedType(List::class.java, AgendaCustomAppointment::class.java)
    )

    private fun database(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    private inline fun <T> withDb(action: (AppDatabase) -> T): T {
        val db = database()
        try {
            return action(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun copiesHistoryAndAppointmentsWithoutPhotoReferences() = runBlocking {
        prefs.edit().clear().commit()
        withDb { before ->
            val appointment = AgendaCustomAppointment("personal", 20000L, "STRENGTH", "07:00", title = "Agenda", subtitle = "")
            prefs.edit().putString("backup_custom_appointments_json", agendaAdapter.toJson(listOf(appointment))).commit()
            before.fitnessDao().insertUserProfile(UserProfile(name = "Teste", photoUri = "content://synthetic/profile"))
            val workout = WorkoutSession(id = 19, dateEpochDay = 20000L, title = "Treino")
            before.fitnessDao().insertWorkoutSession(workout)
            val json = DataBackupManager(context, before).generateCompleteBackupJson()
            assertFalse(json.contains("content://synthetic/profile"))
            prefs.edit().clear().commit()
            withDb { after ->
                val manager = DataBackupManager(context, after)
                assertTrue(manager.restoreCompleteBackup(json).isSuccess)
                assertTrue(manager.restoreCompleteBackup(json).isSuccess)
                assertEquals(workout, after.fitnessDao().getAllWorkoutSessions().first().single())
                assertEquals("Teste", after.fitnessDao().getUserProfile().first()?.name)
                assertNull(after.fitnessDao().getUserProfile().first()?.photoUri)
                assertEquals(listOf(appointment), agendaAdapter.fromJson(prefs.getString("backup_custom_appointments_json", "")!!))
            }
        }
    }

    @Test
    fun conflictRollsBackEarlierProfileWrite() = runBlocking {
        prefs.edit().clear().commit()
        withDb { db ->
            val existing = WorkoutSession(id = 4, dateEpochDay = 20000L, title = "Manter")
            db.fitnessDao().insertWorkoutSession(existing)
            val json = adapter.toJson(CompleteAppBackup(
                userProfile = UserProfile(name = "Cópia"),
                totalWorkoutsCount = 1,
                workoutSessions = listOf(existing.copy(title = "Não sobrescrever"))
            ))
            assertFalse(DataBackupManager(context, db).restoreCompleteBackup(json).isSuccess)
            assertNull(db.fitnessDao().getUserProfile().first())
            assertEquals(existing, db.fitnessDao().getAllWorkoutSessions().first().single())
        }
    }

    @Test
    fun rejectsOldSummaryAndAcceptsRealVersionEight() = runBlocking {
        prefs.edit().clear().commit()
        withDb { db ->
            val manager = DataBackupManager(context, db)
            assertFalse(manager.restoreCompleteBackup("""{"workoutCount":1,"user":{"name":"Exemplo"}}""").isSuccess)
            assertFalse(manager.restoreCompleteBackup("""{"appIdentifier":"Outro","backupSchemaVersion":8}""").isSuccess)
            assertTrue(manager.restoreCompleteBackup("""{"appIdentifier":"FitPr09","backupSchemaVersion":8,"userProfile":{"name":"Legado"}}""").isSuccess)
            assertEquals("Legado", db.fitnessDao().getUserProfile().first()?.name)
        }
    }
}
