package com.example.ui.screens

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Equipment
import com.example.data.model.Exercise
import com.example.data.model.ExerciseSetEntry
import com.example.data.model.MuscleGroup
import com.example.data.model.SetTag
import com.example.data.model.WorkoutCategory
import com.example.data.model.WorkoutExercisePlan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GradientAction
import com.example.ui.theme.LilacAccent
import com.example.ui.theme.PurpleDarkSurface
import com.example.ui.theme.PurpleDarkest
import com.example.ui.theme.PurpleDeepCard
import com.example.ui.theme.PurpleVibrant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

private data class WorkoutExerciseDraft(
    val exercise: Exercise,
    val sets: Int = 3,
    val repsMin: Int = 8,
    val repsMax: Int = 12,
    val restSeconds: Int = 90,
    val expanded: Boolean = false
)

private val WorkoutDraftSaver = listSaver<List<WorkoutExerciseDraft>, Bundle>(
    save = { drafts ->
        drafts.map { draft ->
            Bundle().apply {
                putLong("id", draft.exercise.id)
                putString("name", draft.exercise.name)
                putString("muscle", draft.exercise.muscleGroup.name)
                putString("equipment", draft.exercise.equipment.name)
                putString("tips", draft.exercise.executionTips)
                putInt("sets", draft.sets)
                putInt("min", draft.repsMin)
                putInt("max", draft.repsMax)
                putInt("rest", draft.restSeconds)
                putBoolean("expanded", draft.expanded)
            }
        }
    },
    restore = { rows ->
        rows.mapNotNull { row ->
            val name = row.getString("name") ?: return@mapNotNull null
            val muscle = MuscleGroup.entries.firstOrNull { it.name == row.getString("muscle") } ?: return@mapNotNull null
            val equipment = Equipment.entries.firstOrNull { it.name == row.getString("equipment") } ?: return@mapNotNull null
            WorkoutExerciseDraft(
                exercise = Exercise(id = row.getLong("id"), name = name, muscleGroup = muscle, equipment = equipment, executionTips = row.getString("tips").orEmpty()),
                sets = row.getInt("sets", 3),
                repsMin = row.getInt("min", 8),
                repsMax = row.getInt("max", 8),
                restSeconds = row.getInt("rest", 90),
                expanded = row.getBoolean("expanded")
            )
        }
    }
)

private enum class WorkoutFocusType(val label: String, val category: WorkoutCategory) {
    STRENGTH("Força", WorkoutCategory.FORCA),
    HYPERTROPHY("Hipertrofia", WorkoutCategory.HIPERTROFIA),
    ENDURANCE("Resistência", WorkoutCategory.RESISTENCIA)
}

@Composable
fun CreateWorkoutWizardScreen(
    allExercises: List<Exercise>,
    onDismiss: () -> Unit,
    onSave: (String, String, WorkoutCategory, List<WorkoutExercisePlan>, String, Int, Int, Boolean) -> Unit
) {
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var focusType by rememberSaveable { mutableStateOf(WorkoutFocusType.HYPERTROPHY) }
    var query by rememberSaveable { mutableStateOf("") }
    var groupFilter by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var draftExercises by rememberSaveable(stateSaver = WorkoutDraftSaver) { mutableStateOf(emptyList<WorkoutExerciseDraft>()) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }

    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isDirty = name.isNotBlank() || draftExercises.isNotEmpty()
    val selectedIds = remember(draftExercises) { draftExercises.mapTo(hashSetOf()) { it.exercise.id } }
    val availableExercises = remember(allExercises, query, groupFilter, selectedIds) {
        val search = query.trim().normalizeWorkoutSearch()
        allExercises.filter { exercise ->
            exercise.id !in selectedIds &&
                (groupFilter == null || exercise.muscleGroup == groupFilter) &&
                (search.isBlank() || exercise.name.normalizeWorkoutSearch().contains(search))
        }
    }
    val summaryGroups = draftExercises.map { it.exercise.muscleGroup.displayName }.distinct().joinToString(" • ")
    val estimatedSeconds = draftExercises.sumOf { it.sets * 45 + (it.sets - 1) * it.restSeconds }
    val totalDuration = ((estimatedSeconds + 59) / 60).coerceAtLeast(1)

    fun goBack() {
        if (reviewing) reviewing = false
        else if (isDirty) showDiscardConfirmation = true
        else onDismiss()
    }

    fun moveExercise(id: Long, direction: Int) {
        val index = draftExercises.indexOfFirst { it.exercise.id == id }
        if (index < 0) return
        val target = (index + direction).coerceIn(0, draftExercises.lastIndex)
        if (target == index) return
        draftExercises = draftExercises.toMutableList().apply { add(target, removeAt(index)) }
    }

    fun saveWorkout(startAfterSave: Boolean) {
        if (draftExercises.isEmpty()) return
        val plans = draftExercises.map { item ->
            WorkoutExercisePlan(
                exerciseId = item.exercise.id,
                exerciseName = item.exercise.name,
                muscleGroup = item.exercise.muscleGroup.displayName,
                sets = (1..item.sets).map { setIndex ->
                    ExerciseSetEntry(
                        setNumber = setIndex,
                        weightKg = 0.0,
                        reps = item.repsMin,
                        restSeconds = item.restSeconds,
                        setTag = SetTag.NORMAL
                    )
                },
                targetRestSeconds = item.restSeconds,
                notes = item.exercise.executionTips,
                targetRepMin = item.repsMin,
                targetRepMax = item.repsMax
            )
        }
        onSave(
            name.trim().ifBlank { "Treino personalizado" },
            summaryGroups,
            focusType.category,
            plans,
            "",
            totalDuration,
            draftExercises.first().restSeconds,
            startAfterSave
        )
    }

    BackHandler { goBack() }

    Column(modifier = Modifier.fillMaxSize().background(PurpleDarkest).imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = statusInset + 2.dp, start = 8.dp, end = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = ::goBack, modifier = Modifier.size(48.dp).testTag("btn_create_workout_back")) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Voltar", tint = LilacAccent)
            }
            Text("Montar treino", modifier = Modifier.weight(1f), color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text(if (reviewing) "2 de 2" else "1 de 2", color = LilacAccent)
        }

        Box(Modifier.weight(1f)) {
            if (reviewing) {
                ExerciseOrderStep(
                    name = name,
                    onNameChange = { name = it },
                    focusType = focusType,
                    onFocusTypeChange = { focusType = it },
                    exercises = draftExercises,
                    onExercisesChange = { draftExercises = it },
                    onMove = ::moveExercise,
                    onAddMore = { reviewing = false }
                )
            } else {
                ExerciseSelectionStep(
                    libraryCount = allExercises.size,
                    availableExercises = availableExercises,
                    query = query,
                    onQueryChange = { query = it },
                    groupFilter = groupFilter,
                    onGroupFilterChange = { groupFilter = it },
                    count = draftExercises.size,
                    onAdd = { exercise ->
                        if (draftExercises.none { it.exercise.id == exercise.id }) {
                            val reps = exercise.defaultReps.coerceIn(1, 50)
                            draftExercises = draftExercises + WorkoutExerciseDraft(
                                exercise = exercise,
                                sets = exercise.defaultSets.coerceIn(1, 10),
                                repsMin = reps,
                                repsMax = reps,
                                restSeconds = exercise.defaultRestSeconds.coerceIn(0, 300)
                            )
                        }
                    }
                )
            }
        }

        Column(
            Modifier.fillMaxWidth().background(PurpleDarkest)
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = navigationInset + 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!reviewing) {
                Button(
                    onClick = { reviewing = true },
                    enabled = draftExercises.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("btn_create_workout_next_1"),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleVibrant, disabledContainerColor = PurpleDeepCard)
                ) {
                    Text(
                        when (draftExercises.size) {
                            0 -> "Escolha pelo menos um exercício"
                            1 -> "Revisar 1 exercício"
                            else -> "Revisar ${draftExercises.size} exercícios"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = { saveWorkout(false) },
                    enabled = draftExercises.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_save_workout_later"),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleVibrant, disabledContainerColor = PurpleDeepCard)
                ) { Text("Salvar treino", fontWeight = FontWeight.Bold) }
                TextButton(
                    onClick = { saveWorkout(true) },
                    enabled = draftExercises.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_save_and_start_custom_workout")
                ) { Text("Salvar e iniciar agora", color = if (draftExercises.isNotEmpty()) LilacAccent else TextMuted) }
            }
        }
    }

    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("Descartar treino?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("O nome e os exercícios escolhidos serão perdidos.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { showDiscardConfirmation = false; onDismiss() }, modifier = Modifier.testTag("btn_confirm_discard_workout_draft")) {
                    Text("Descartar", color = Color(0xFFFF7A90), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirmation = false }) { Text("Continuar editando", color = LilacAccent) } },
            containerColor = PurpleDarkSurface
        )
    }
}

private val workoutDiacritics = Regex("\\p{M}+")
private fun String.normalizeWorkoutSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(workoutDiacritics, "").lowercase(Locale.ROOT)

@Composable
private fun ExerciseSelectionStep(
    libraryCount: Int,
    availableExercises: List<Exercise>,
    query: String,
    onQueryChange: (String) -> Unit,
    groupFilter: MuscleGroup?,
    onGroupFilterChange: (MuscleGroup?) -> Unit,
    count: Int,
    onAdd: (Exercise) -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Selecionar exercícios", modifier = Modifier.weight(1f), color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("$count adicionados", color = LilacAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = groupFilter == null, onClick = { onGroupFilterChange(null) }, label = { Text("Todos") })
            MuscleGroup.values().forEach { group ->
                FilterChip(selected = groupFilter == group, onClick = { onGroupFilterChange(group) }, label = { Text(group.shortMuscleLabel()) })
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("input_exercise_search"),
            placeholder = { Text("Buscar exercício...") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = LilacAccent) },
            singleLine = true,
            shape = RoundedCornerShape(13.dp),
            colors = workoutTextFieldColors()
        )
        if (availableExercises.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    when {
                        libraryCount == 0 -> "A biblioteca ainda está carregando."
                        count == libraryCount -> "Todos os exercícios já foram adicionados."
                        query.isBlank() && groupFilter == null -> "Não há mais exercícios disponíveis."
                        else -> "Nenhum outro exercício corresponde à busca."
                    },
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(availableExercises, key = { it.id }) { exercise ->
                    val asset = workoutExerciseAssetId(exercise.name, context)
                    Surface(
                        onClick = { onAdd(exercise) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp).testTag("add_exercise_${exercise.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0B111B),
                        border = BorderStroke(1.dp, GlassBorderSubtle)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (asset != null) Image(painterResource(asset), null, modifier = Modifier.size(58.dp).clip(RoundedCornerShape(10.dp)).background(PurpleDarkSurface), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(exercise.muscleGroup.displayName, color = LilacAccent, fontSize = 11.sp)
                                Text(exercise.equipment.displayName, color = TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(Modifier.size(38.dp).clip(CircleShape).background(brush = GradientAction), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, "Adicionar ${exercise.name}", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseOrderStep(
    name: String,
    onNameChange: (String) -> Unit,
    focusType: WorkoutFocusType,
    onFocusTypeChange: (WorkoutFocusType) -> Unit,
    exercises: List<WorkoutExerciseDraft>,
    onExercisesChange: (List<WorkoutExerciseDraft>) -> Unit,
    onMove: (Long, Int) -> Unit,
    onAddMore: () -> Unit
) {
    val context = LocalContext.current
    val moveExercise by rememberUpdatedState(onMove)
    var showType by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("custom_workout_review_list"),
        contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth().testTag("input_custom_title"),
                label = { Text("Nome do treino (opcional)") },
                placeholder = { Text("Treino personalizado") },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                colors = workoutTextFieldColors()
            )
            TextButton(onClick = { showType = !showType }) { Text("Objetivo: ${focusType.label}", color = LilacAccent) }
            if (showType) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkoutFocusType.entries.forEach { type ->
                        FilterChip(selected = focusType == type, onClick = { onFocusTypeChange(type); showType = false },
                            label = { Text(type.label) })
                    }
                }
            }
            Text("Exercícios (${exercises.size})", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Os valores sugeridos já funcionam. Toque em um exercício para ajustar.", color = TextSecondary, fontSize = 13.sp)
            if (exercises.isEmpty()) Text("Adicione pelo menos um exercício para salvar.", color = TextSecondary)
            TextButton(onClick = onAddMore, modifier = Modifier.testTag("btn_add_more_exercises")) {
                Text("+ Adicionar exercícios", color = LilacAccent)
            }
        }
        items(exercises, key = { it.exercise.id }) { draft ->
            val index = exercises.indexOfFirst { it.exercise.id == draft.exercise.id }
            val asset = workoutExerciseAssetId(draft.exercise.name, context)
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("draft_exercise_${draft.exercise.id}"),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0B111B),
                border = BorderStroke(1.dp, if (draft.expanded) LilacAccent.copy(alpha = .65f) else GlassBorderSubtle)
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Default.DragHandle,
                            contentDescription = "Segure para reordenar",
                            tint = LilacAccent,
                            modifier = Modifier.size(34.dp).pointerInput(draft.exercise.id) {
                                var accumulated = 0f
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { accumulated = 0f },
                                    onDragEnd = { accumulated = 0f },
                                    onDragCancel = { accumulated = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        accumulated += amount.y
                                        if (abs(accumulated) >= 72f) {
                                            moveExercise(draft.exercise.id, if (accumulated > 0) 1 else -1)
                                            accumulated = 0f
                                        }
                                    }
                                )
                            }
                        )
                        if (asset != null) Image(painterResource(asset), null, modifier = Modifier.size(54.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f).testTag("edit_draft_exercise_${draft.exercise.id}").clickable {
                            onExercisesChange(exercises.map { it.copy(expanded = it.exercise.id == draft.exercise.id && !draft.expanded) })
                        }) {
                            Text(draft.exercise.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val repsLabel = if (draft.repsMin == draft.repsMax) "${draft.repsMin}" else "${draft.repsMin} a ${draft.repsMax}"
                            Text("${draft.sets} séries · $repsLabel reps · ${draft.restSeconds}s", color = LilacAccent, fontSize = 11.sp)
                        }
                        IconButton(onClick = { onExercisesChange(exercises.filterNot { it.exercise.id == draft.exercise.id }) }, modifier = Modifier.size(48.dp).testTag("remove_draft_exercise_${draft.exercise.id}")) {
                            Icon(Icons.Default.Delete, "Remover ${draft.exercise.name}", tint = Color(0xFFFF7A90))
                        }
                    }
                    if (draft.expanded) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onMove(draft.exercise.id, -1) }, enabled = index > 0,
                                modifier = Modifier.weight(1f).testTag("move_up_${draft.exercise.id}")) { Text("Subir") }
                            TextButton(onClick = { onMove(draft.exercise.id, 1) }, enabled = index < exercises.lastIndex,
                                modifier = Modifier.weight(1f).testTag("move_down_${draft.exercise.id}")) { Text("Descer") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DraftStepper("Séries", draft.sets, 1, 10, Modifier.weight(1f)) { value -> onExercisesChange(exercises.map { if (it.exercise.id == draft.exercise.id) it.copy(sets = value) else it }) }
                            DraftStepper("Rep. mín.", draft.repsMin, 1, 50, Modifier.weight(1f)) { value -> onExercisesChange(exercises.map { if (it.exercise.id == draft.exercise.id) it.copy(repsMin = value, repsMax = maxOf(it.repsMax, value)) else it }) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DraftStepper("Rep. máx.", draft.repsMax, draft.repsMin, 50, Modifier.weight(1f)) { value -> onExercisesChange(exercises.map { if (it.exercise.id == draft.exercise.id) it.copy(repsMax = value) else it }) }
                            DraftStepper("Descanso (s)", draft.restSeconds, 0, 300, Modifier.weight(1f), step = 15) { value -> onExercisesChange(exercises.map { if (it.exercise.id == draft.exercise.id) it.copy(restSeconds = value) else it }) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftStepper(label: String, value: Int, minimum: Int, maximum: Int, modifier: Modifier = Modifier, step: Int = 1, onChange: (Int) -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(11.dp), color = PurpleDarkSurface, border = BorderStroke(1.dp, GlassBorderSubtle)) {
        Column(Modifier.padding(horizontal = 5.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = TextMuted, fontSize = 9.sp, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { onChange((value - step).coerceAtLeast(minimum)) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.Remove, "Diminuir $label", tint = LilacAccent, modifier = Modifier.size(16.dp)) }
                Text(value.toString(), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { onChange((value + step).coerceAtMost(maximum)) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.Add, "Aumentar $label", tint = LilacAccent, modifier = Modifier.size(16.dp)) }
            }
        }
    }
}

@Composable
private fun workoutTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = LilacAccent,
    unfocusedBorderColor = GlassBorder,
    focusedLabelColor = LilacAccent,
    unfocusedLabelColor = TextSecondary,
    cursorColor = LilacAccent
)

private fun workoutExerciseAssetId(name: String, context: android.content.Context): Int? {
    val slug = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
        .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
        .replace("[^a-z0-9]+".toRegex(), "_")
        .trim('_')
    context.resources.getIdentifier("exercise_$slug", "drawable", context.packageName).takeIf { it != 0 }?.let { return it }
    for (number in 1..12) {
        val indexed = context.resources.getIdentifier("exercise_${number.toString().padStart(2, '0')}_$slug", "drawable", context.packageName)
        if (indexed != 0) return indexed
    }
    return null
}

private fun MuscleGroup.shortMuscleLabel(): String = when (this) {
    MuscleGroup.QUADRICEPS -> "Pernas"
    MuscleGroup.POSTERIOR_GLUTEOS -> "Glúteos"
    else -> displayName
}
