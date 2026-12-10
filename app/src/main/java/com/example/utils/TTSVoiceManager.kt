package com.example.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

/** Workout speech uses an installed, offline Portuguese voice only. */
class TTSVoiceManager(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var systemTts: TextToSpeech? = null
    private var isSystemTtsReady = false

    var isEnabled: Boolean = true
    var selectedVoiceName: String = "Puck" // Keep compatibility with saved preferences.

    init {
        try {
            systemTts = TextToSpeech(context.applicationContext) { status ->
                // Run after the constructor has assigned systemTts, even for synchronous failure.
                scope.launch {
                    if (status != TextToSpeech.SUCCESS) return@launch
                    val engine = systemTts ?: return@launch
                    val voice = engine.voices.orEmpty().filter { candidate: Voice ->
                        !candidate.isNetworkConnectionRequired &&
                            candidate.locale.language.equals("pt", ignoreCase = true) &&
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in candidate.features.orEmpty()
                    }.sortedWith(compareByDescending<Voice> { it.locale.country == "BR" }
                        .thenByDescending { it.quality }.thenBy { it.name }).firstOrNull()
                    if (voice != null) isSystemTtsReady = engine.setVoice(voice) == TextToSpeech.SUCCESS
                }
            }
        } catch (e: Exception) {
            Log.w("TTSVoiceManager", "Installed speech engine unavailable", e)
        }
    }

    fun speak(text: String, voiceName: String = selectedVoiceName) {
        if (!isEnabled || text.isBlank()) return
        scope.launch {
            val engine = systemTts ?: return@launch
            if (!isSystemTtsReady) return@launch
            val pitch = when (voiceName.lowercase(Locale.ROOT)) {
                "fenrir" -> 0.88f
                "charon" -> 0.95f
                else -> 1f
            }
            engine.setPitch(pitch)
            engine.setSpeechRate(if (voiceName.equals("orus", ignoreCase = true)) 1.05f else 1f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fitpr09_${System.nanoTime()}")
        }
    }

    fun speakCountdown(secondsRemaining: Int) {
        if (!isEnabled) return
        when (secondsRemaining) {
            5 -> {
                val phrases = listOf(
                    "Cinco segundos guerreiro, prepara a pegada!",
                    "Cinco segundos! Respira fundo e concentra.",
                    "Atenção, cinco segundos pra próxima série!"
                )
                speak(phrases[Random.nextInt(phrases.size)])
            }
            3 -> speak("Três")
            2 -> speak("Dois")
            1 -> speak("Um! Vai com tudo!")
        }
    }

    fun speakRestFinished(
        exerciseName: String? = null,
        weightKg: Double? = null,
        reps: Int? = null
    ) {
        if (!isEnabled) return

        val weightStr = if (weightKg != null && weightKg > 0.0) {
            if (weightKg % 1.0 == 0.0) "${weightKg.toInt()} quilos" else "$weightKg quilos"
        } else null

        val repsStr = if (reps != null && reps > 0) "$reps repetições" else null

        val targetInfo = when {
            exerciseName != null && weightStr != null && repsStr != null ->
                "Próxima série de $exerciseName, $weightStr com $repsStr."
            exerciseName != null && weightStr != null ->
                "Próxima série de $exerciseName com $weightStr."
            exerciseName != null ->
                "Próxima série de $exerciseName."
            else -> ""
        }

        val motivationalIntros = listOf(
            "Descanso encerrado!",
            "Bora guerreiro, tempo esgotado!",
            "Hora do show!",
            "Descanso finalizado!"
        )

        val motivationalClosers = listOf(
            "Foco total na contração, vamos buscar o resultado!",
            "Carga na barra e mente blindada. Arrebenta!",
            "Cada repetição constrói o seu objetivo. Bora pra cima!",
            "Postura impecável e intensidade máxima hoje!",
            "Vamos com tudo! Não deixa a barra vencer!"
        )

        val intro = motivationalIntros[Random.nextInt(motivationalIntros.size)]
        val closer = motivationalClosers[Random.nextInt(motivationalClosers.size)]

        val fullMessage = if (targetInfo.isNotBlank()) {
            "$intro $targetInfo $closer"
        } else {
            "$intro $closer"
        }

        speak(fullMessage)
    }

    fun speakPersonalRecord(exerciseName: String, weightKg: Double) {
        if (!isEnabled) return
        val weightStr = if (weightKg % 1.0 == 0.0) weightKg.toInt().toString() else weightKg.toString()
        val prPhrases = listOf(
            "Sensacional, guerreiro! Novo recorde pessoal destruído no $exerciseName com $weightStr quilos! Você tá imparável!",
            "Que orgulho! Novo recorde pessoal no $exerciseName com $weightStr quilos! Disciplina e força de verdade!",
            "Monstro! Novo recorde batido no $exerciseName com $weightStr quilos! O trabalho duro compensa!"
        )
        speak(prPhrases[Random.nextInt(prPhrases.size)])
    }

    fun speakStartWorkout(workoutTitle: String) {
        if (!isEnabled) return
        val phrases = listOf(
            "Treino iniciado! Bora pra cima com foco total e postura perfeita hoje.",
            "Bora guerreiro! Treino de $workoutTitle valendo. Sangue nos olhos e boa execução!",
            "Hora de buscar a melhor versão. Treino iniciado, vamos com tudo!"
        )
        speak(phrases[Random.nextInt(phrases.size)])
    }

    fun speakWorkoutCompleted(durationMinutes: Int, totalWeightKg: Double) {
        if (!isEnabled) return
        val tonnage = (totalWeightKg / 1000.0)
        val weightText = if (tonnage >= 1.0) {
            String.format(Locale("pt", "BR"), "%.1f toneladas", tonnage)
        } else {
            "${totalWeightKg.toInt()} quilos"
        }

        val phrases = listOf(
            "Missão cumprida, guerreiro! Treino finalizado com maestria e $weightText levantados. Excelente trabalho!",
            "Treino finalizado com sucesso! Mais uma vitória pra sua conta. Descanse e recupere bem!",
            "Sensacional! Treino concluído com honra e dedicação. O shape agradece, até a próxima!"
        )
        speak(phrases[Random.nextInt(phrases.size)])
    }

    fun speakMotivation() {
        if (!isEnabled) return
        val motivationalQuotes = listOf(
            "A dor é temporária, o resultado é pra sempre. Bora!",
            "Mente firme, corpo forte. Não desiste agora!",
            "Você é mais forte do que qualquer desculpa!",
            "Foco no processo. A consistência sempre vence!"
        )
        speak(motivationalQuotes[Random.nextInt(motivationalQuotes.size)])
    }

    fun shutdown() {
        scope.cancel()
        systemTts?.stop()
        systemTts?.shutdown()
        systemTts = null
        isSystemTtsReady = false
    }
}
