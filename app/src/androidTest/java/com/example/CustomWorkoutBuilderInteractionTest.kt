package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.model.Equipment
import com.example.data.model.Exercise
import com.example.data.model.MuscleGroup
import com.example.data.model.WorkoutExercisePlan
import com.example.ui.screens.CreateWorkoutWizardScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomWorkoutBuilderInteractionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val exerciseA = Exercise(
        id = 101L, name = "Puxada acadêmica de teste",
        muscleGroup = MuscleGroup.COSTAS, equipment = Equipment.POLIA,
        defaultSets = 2, defaultReps = 8, defaultRestSeconds = 60
    )
    private val exerciseB = Exercise(
        id = 102L, name = "Agachamento escolar de teste",
        muscleGroup = MuscleGroup.QUADRICEPS, equipment = Equipment.PESO_CORPO
    )

    @Test
    fun twoStepsKeepImageLessExerciseAndSaveWithoutName() {
        var savedTitle = ""
        var savedPlans = emptyList<WorkoutExercisePlan>()
        var started = true
        val restorer = StateRestorationTester(composeRule)
        restorer.setContent {
            CreateWorkoutWizardScreen(listOf(exerciseA), onDismiss = {}) { title, _, _, plans, _, _, _, start ->
                savedTitle = title
                savedPlans = plans
                started = start
            }
        }
        composeRule.onNodeWithTag("btn_create_workout_next_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("input_exercise_search").performTextInput("academica")
        composeRule.onNodeWithTag("add_exercise_101").performClick()
        composeRule.onNodeWithTag("btn_create_workout_next_1").performClick()
        restorer.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag("btn_save_workout_later").performClick()
        composeRule.runOnIdle {
            assertEquals("Treino personalizado", savedTitle)
            assertEquals(listOf(101L), savedPlans.map { it.exerciseId })
            assertEquals(listOf(8, 8), savedPlans.single().sets.map { it.reps })
            assertEquals(60, savedPlans.single().targetRestSeconds)
            assertFalse(started)
        }
    }

    @Test
    fun editedRestAndRepRangeFollowExerciseWhenReordering() {
        var saved = emptyList<WorkoutExercisePlan>()
        var started = false
        composeRule.setContent {
            CreateWorkoutWizardScreen(listOf(exerciseA, exerciseB), onDismiss = {}) { _, _, _, plans, _, _, _, start ->
                saved = plans
                started = start
            }
        }
        composeRule.onNodeWithTag("add_exercise_101").performClick()
        composeRule.onNodeWithTag("add_exercise_102").performClick()
        composeRule.onNodeWithTag("btn_create_workout_next_1").performClick()
        composeRule.onNodeWithTag("custom_workout_review_list").performScrollToIndex(1)
        composeRule.onNodeWithTag("edit_draft_exercise_101").performClick()
        composeRule.onNodeWithContentDescription("Aumentar Séries").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Aumentar Rep. máx.").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Aumentar Descanso (s)").performScrollTo().performClick()
        composeRule.onNodeWithTag("move_down_101").performScrollTo().performClick()
        composeRule.onNodeWithTag("btn_save_and_start_custom_workout").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(102L, 101L), saved.map { it.exerciseId })
            val plan = saved[1]
            assertEquals(3, plan.sets.size)
            assertEquals(8, plan.targetRepMin)
            assertEquals(9, plan.targetRepMax)
            assertEquals(75, plan.targetRestSeconds)
            assertEquals(listOf(75, 75, 75), plan.sets.map { it.restSeconds })
            assertEquals(true, started)
        }
    }
}
