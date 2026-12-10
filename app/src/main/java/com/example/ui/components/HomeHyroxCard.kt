package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.HomeEquipmentProfile
import com.example.domain.training.HomeHyrox
import com.example.domain.training.HomeHyroxModel
import com.example.domain.training.HyroxRecovery
import com.example.domain.training.HyroxWeek
import com.example.domain.readiness.ReadinessResult
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeHyroxCard(
    profile: HomeEquipmentProfile,
    onSaveEquipment: (HomeEquipmentProfile) -> Unit,
    week: HyroxWeek,
    readiness: ReadinessResult?,
    recovery: HyroxRecovery,
    onCheckIn: () -> Unit,
    onComplete: (HomeHyroxModel, Long, Long) -> Unit
) {
    var selected by rememberSaveable { mutableStateOf<HomeHyroxModel?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var stationIndex by rememberSaveable { mutableIntStateOf(-1) }
    var startMillis by rememberSaveable { mutableStateOf(0L) }
    var startElapsed by rememberSaveable { mutableStateOf(0L) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Estilo HYROX em casa", fontWeight = FontWeight.Bold)
            Text("20 × 10 m · segunda e quinta sugeridas")
            Text("${week.completedDays.coerceAtMost(2)}/2 dias nesta semana")
            val next = week.nextSuggestedDay?.format(DateTimeFormatter.ofPattern("EEEE, dd/MM", Locale.forLanguageTag("pt-BR")))
            Text(when {
                week.completedDays >= 2 -> "Meta da semana concluída."
                recovery == HyroxRecovery.POSTPONE -> "Sugestão: adie e refaça o check-in."
                next != null -> "Próximo dia sugerido: $next."
                else -> "Sem dia sugerido restante com intervalo nesta semana."
            })
            readiness?.let { value ->
                Text("Recuperação · ${value.score}/100")
                LinearProgressIndicator(progress = { value.score / 100f }, modifier = Modifier.fillMaxWidth())
                value.reasons.firstOrNull()?.let { Text(it) }
            }
            if (recovery == HyroxRecovery.NOT_CHECKED) Text("Faça o check-in para ver sua recuperação.")
            TextButton(onClick = onCheckIn) { Text(if (readiness == null) "Fazer check-in" else "Atualizar check-in") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeHyroxModel.entries.forEach { model ->
                    Button(onClick = { selected = model; stationIndex = -1 }, modifier = Modifier.weight(1f)) {
                        Text("Treino ${model.name}")
                    }
                }
            }
            TextButton(onClick = { editing = true }) { Text("Meus equipamentos") }
        }
    }

    if (editing) {
        HomeEquipmentDialog(
            initialProfile = profile,
            onDismiss = { editing = false },
            onSave = { onSaveEquipment(it); editing = false },
            confirmLabel = "Salvar equipamentos"
        )
    } else selected?.let { model ->
        val stations = HomeHyrox.stations(model, if (recovery == HyroxRecovery.EASIER) emptySet() else profile.availableEquipment)
        val station = stations.getOrNull(stationIndex)
        val completed = stationIndex == stations.size
        val dismiss = { selected = null; stationIndex = -1 }
        AlertDialog(
            onDismissRequest = { if (stationIndex < 0 || completed) dismiss() },
            title = { Text(model.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        completed -> Text("Circuito concluído. Salve para registrar o treino no histórico.")
                        station != null -> {
                            Text("Etapa ${stationIndex + 1} de ${stations.size}")
                            Text(station.name, fontWeight = FontWeight.Bold)
                            Text(if (recovery == HyroxRecovery.EASIER) "Versão leve: sem carga, em ritmo confortável. Pode encurtar esta etapa." else station.cue)
                            Text("Descanse antes de avançar, se precisar.")
                        }
                        else -> {
                            Text("Alterne caminhada e estações. Use uma faixa livre, plana e sem obstáculos.")
                            when (recovery) {
                                HyroxRecovery.POSTPONE -> Text("Recuperação baixa hoje. Adie o circuito e atualize o check-in quando estiver melhor.")
                                HyroxRecovery.EASIER -> Text("Hoje a sugestão é fazer o circuito leve, sem cargas.")
                                HyroxRecovery.NOT_CHECKED -> Text("Sem check-in de hoje; a recuperação ainda não foi estimada.")
                                HyroxRecovery.NORMAL -> Unit
                            }
                            stations.filterIndexed { index, _ -> index % 2 == 1 }.forEach { Text("• ${it.name}") }
                            TextButton(onClick = { editing = true }) { Text("Ajustar equipamentos") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = stationIndex >= 0 || recovery != HyroxRecovery.POSTPONE, onClick = {
                    when {
                        completed -> {
                            dismiss()
                            onComplete(model, startMillis, ((SystemClock.elapsedRealtime() - startElapsed) / 1_000L).coerceAtLeast(1L))
                        }
                        stationIndex < 0 -> {
                            startMillis = System.currentTimeMillis()
                            startElapsed = SystemClock.elapsedRealtime()
                            stationIndex = 0
                        }
                        else -> stationIndex += 1
                    }
                }) { Text(if (completed) "Salvar treino" else if (station == null) "Começar" else "Concluir etapa") }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(if (stationIndex < 0) "Voltar" else "Sair sem salvar") } }
        )
    }
}
