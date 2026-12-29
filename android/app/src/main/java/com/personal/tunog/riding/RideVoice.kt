package com.personal.tunog.riding

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Driving mode's ears and voice.
 *
 * Listening goes through the helmet headset's microphone when one is connected: the phone
 * switches the headset to its call link (Bluetooth SCO) for a few seconds, beeps in the
 * helmet, hears the command, and switches back. Without a headset it uses the phone's mic.
 * Replies are spoken over the music like a navigation voice (the music dips under it).
 */
class RideVoice(context: Context) {
    private val ctx = context.applicationContext
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(ctx) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts.language = Locale.US
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
    }

    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(ctx)

    /** Is a headset with a microphone (like a helmet intercom) connected? */
    val headset: Boolean
        get() = audio.availableCommunicationDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }

    /**
     * Listens for one command. Returns what was heard (best guesses first), or null when
     * nothing was understood. [onReady] is called when it's time to speak (the headset's link
     * is open and it has beeped), [onPartial] gets the words as they're recognised, and
     * [onLevel] how loud you are, 0 to 1.
     */
    suspend fun listen(onReady: () -> Unit, onLevel: (Float) -> Unit, onPartial: (String) -> Unit): List<String>? = withContext(Dispatchers.Main) {
        val sco = useHeadsetMic()
        try {
            if (sco) delay(900) // the headset's call link takes a moment to open
            beep(sco)
            delay(220)
            onReady()
            recognise(onLevel, onPartial)
        } finally {
            if (sco) releaseHeadsetMic()
        }
    }

    private fun useHeadsetMic(): Boolean {
        val dev = audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO } ?: return false
        return runCatching {
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            audio.setCommunicationDevice(dev)
        }.getOrDefault(false).also { if (!it) audio.mode = AudioManager.MODE_NORMAL }
    }

    private fun releaseHeadsetMic() {
        runCatching { audio.clearCommunicationDevice() }
        runCatching { audio.mode = AudioManager.MODE_NORMAL }
    }

    private suspend fun beep(sco: Boolean) {
        val tone = runCatching { ToneGenerator(if (sco) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC, 90) }.getOrNull() ?: return
        tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
        delay(260)
        tone.release()
    }

    /**
     * Android's recogniser waits for silence, which never comes over an engine, so [DoneTalking]
     * tells it when to stop. If it then has no answer of its own, the words heard so far are used.
     */
    private suspend fun recognise(onLevel: (Float) -> Unit, onPartial: (String) -> Unit): List<String>? {
        val sr = SpeechRecognizer.createSpeechRecognizer(ctx)
        val answer = CompletableDeferred<List<String>?>()
        val talk = DoneTalking(SystemClock.elapsedRealtime())
        fun words(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() }?.ifEmpty { null }
        try {
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) { answer.complete(words(b)) }
                override fun onPartialResults(b: Bundle?) {
                    val w = words(b)?.first() ?: return
                    talk.heard(w, SystemClock.elapsedRealtime())
                    onPartial(w)
                }
                override fun onError(error: Int) { answer.complete(null) }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) = onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) // about -2 to 10
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            sr.startListening(intent)
            while (!answer.isCompleted && !talk.isDone(SystemClock.elapsedRealtime())) withTimeoutOrNull(100) { answer.await() }
            if (!answer.isCompleted && talk.words != null) sr.stopListening() // it answers with its best guesses
            val best = if (answer.isCompleted || talk.words != null) withTimeoutOrNull(2_500) { answer.await() } else null
            return best ?: talk.words?.let { listOf(it) }
        } finally {
            runCatching { sr.destroy() }
        }
    }

    /** Says [text] and returns when it's finished (or after a few seconds at most). */
    suspend fun say(text: String) {
        if (!ttsReady || text.isBlank()) return
        withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { cont ->
                val id = "u${System.nanoTime()}"
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                })
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                cont.invokeOnCancellation { tts.stop() }
            }
        }
    }

    /** Says [text] without waiting (turn directions). */
    fun announce(text: String) {
        if (ttsReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav${System.nanoTime()}")
    }

    fun close() {
        releaseHeadsetMic()
        tts.stop()
        tts.shutdown()
    }
}
