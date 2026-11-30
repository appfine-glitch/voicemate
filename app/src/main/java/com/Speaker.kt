package com.voicemate

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/** Two TTS engines (English, Hindi) so English can be followed by Hindi. Uses the phone's installed voices. */
class Speaker(ctx: Context, private val prefs: Prefs) {
    private var en: TextToSpeech? = null
    private var hi: TextToSpeech? = null
    private var enOk = false
    @Volatile private var hiOk = false
    @Volatile private var gen = 0
    @Volatile private var pendingHi: Pair<String, Int>? = null
    val hindiAvailable get() = hiOk

    init {
        en = TextToSpeech(ctx) { s ->
            enOk = s == TextToSpeech.SUCCESS
            if (enOk) {
                en?.language = Locale.US
                en?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) {}
                    override fun onDone(id: String?) {
                        val p = pendingHi ?: return
                        if (id == "en${p.second}" && p.second == gen) { pendingHi = null; sayHi(p.first, p.second) }
                    }
                })
            }
        }
        hi = TextToSpeech(ctx) { s ->
            hiOk = s == TextToSpeech.SUCCESS &&
                (hi?.setLanguage(Locale("hi", "IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        }
    }

    fun voices(): List<Voice> = en?.voices?.filter { it.locale.language == "en" }?.sortedBy { it.name } ?: emptyList()

    private fun cfg() {
        val t = en ?: return
        t.setSpeechRate(prefs.rate); t.setPitch(prefs.pitch)
        val v = if (prefs.voice.isEmpty()) null else t.voices?.firstOrNull { it.name == prefs.voice }
        if (v != null) t.voice = v else t.language = Locale.US
    }

    /** Sentence by sentence with a short natural pause between them. The first sentence flushes older speech. */
    private fun queue(t: TextToSpeech, text: String, id: String) {
        val parts = text.split(Regex("(?<=[.!?।])\\s+")).filter { it.isNotBlank() }
        parts.forEachIndexed { i, p ->
            val last = i == parts.lastIndex
            t.speak(p, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, if (last) id else "$id-$i")
            if (!last) t.playSilentUtterance(220, TextToSpeech.QUEUE_ADD, "$id-s$i")
        }
    }

    private fun sayHi(text: String, g: Int) {
        if (!hiOk || g != gen) return
        hi?.setSpeechRate(prefs.rate)
        queue(hi!!, text, "hi$g")
    }

    /** enText and/or hiText; the latest call always replaces whatever was still being spoken. */
    fun speak(enText: String?, hiText: String?) {
        stop(); val g = gen
        if (enText != null && enOk) {
            if (hiText != null) pendingHi = hiText to g
            cfg(); queue(en!!, enText, "en$g")
        } else if (hiText != null) sayHi(hiText, g)
    }

    fun stop() { gen++; pendingHi = null; en?.stop(); hi?.stop() }
    fun shutdown() { stop(); en?.shutdown(); hi?.shutdown() }
}
