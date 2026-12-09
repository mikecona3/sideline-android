package com.michaelconaway.sideline.ui.effects

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Stadium Mode haptics: a building rumble for touchdowns, a double thud for turnovers, a heartbeat in the red zone. */
class StadiumHaptics(context: Context) {
    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator

    private fun play(effect: VibrationEffect) {
        val v = vibrator ?: return
        if (v.hasVibrator()) runCatching { v.vibrate(effect) }
    }

    fun touchdown() {
        val supported = vibrator?.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_THUD, VibrationEffect.Composition.PRIMITIVE_CLICK,
        ) == true
        if (supported) {
            val composition = VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f)
            for (step in 0 until 7) {
                composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, (1f - step * 0.12f).coerceAtLeast(0.2f), 90)
            }
            play(composition.compose())
        } else {
            play(VibrationEffect.createWaveform(longArrayOf(0, 120, 60, 90, 60, 70, 60, 50), intArrayOf(0, 255, 0, 220, 0, 170, 0, 120), -1))
        }
    }

    fun turnover() = play(VibrationEffect.createWaveform(longArrayOf(0, 60, 140, 60, 120, 120), intArrayOf(0, 255, 0, 255, 0, 160), -1))

    fun redZone() = play(VibrationEffect.createWaveform(longArrayOf(0, 40, 140, 60, 620, 40, 140, 60), intArrayOf(0, 160, 0, 255, 0, 160, 0, 255), -1))
}

/** The voice for Listen to the Game: reads plays with the phone's text-to-speech. One for the whole app (see [ReadAloud]). */
class Announcer(context: Context) {
    @Volatile private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) setLanguage()
    }

    private fun setLanguage() {
        tts.language = Locale.US
    }

    fun speak(line: String) {
        if (ready) tts.speak(line, TextToSpeech.QUEUE_ADD, null, line.hashCode().toString())
    }

    fun stop() {
        if (ready) tts.stop()
    }

    /** Nothing to do: creating the Announcer already starts the speech engine, so the first play isn't missed while it loads. */
    fun warmUp() = Unit
}
