package com.voicemate

import android.os.Handler
import android.os.Looper

/** OCR text in -> clean -> skip repeats -> wait until the subtitle stops changing -> (translate) -> speak. Main thread only. */
class Reader(private val prefs: Prefs, private val speaker: Speaker, private val show: (String, String?) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile var paused = false
    private var lastWords = emptySet<String>()
    private var timer: Runnable? = null
    private var lastEn = ""
    private var lastHi: String? = null
    private var gen = 0

    fun onOcr(raw: String) {
        val t = TextCleaner.clean(raw)
        if (!TextCleaner.looksLikeSpeech(t)) return
        val w = TextCleaner.words(t)
        if (TextCleaner.similar(w, lastWords)) return          // same subtitle still on screen
        lastWords = w
        timer?.let { ui.removeCallbacks(it) }                   // subtitle changed: latest one wins
        val r = Runnable { deliver(t) }
        timer = r; ui.postDelayed(r, prefs.delayMs.toLong())
    }

    fun readNow(text: String) {
        val t = TextCleaner.clean(text)
        if (t.isNotBlank()) { lastWords = TextCleaner.words(t); deliver(t) }
    }

    fun replay() {
        if (lastEn.isBlank() || paused || prefs.mode == 1) return
        speaker.speak(if (prefs.mode == 2 && lastHi != null) null else lastEn, lastHi)
    }

    private fun deliver(en: String) {
        val g = ++gen; lastEn = en; lastHi = null
        show(en, null)
        val mode = prefs.mode
        if (mode == 0) { if (!paused) speaker.speak(en, null); return }
        Thread {
            val key = prefs.apiKey
            val hi = if (key.isBlank()) null else Translator.toHindi(en, key, prefs.model)
            ui.post {
                if (g != gen) return@post
                lastHi = hi
                show(en, hi ?: if (key.isBlank()) "Add your API key in VoiceMate to translate." else "Translation failed.")
                if (paused || mode == 1) return@post
                speaker.speak(if (mode == 2 && hi != null) null else en, hi)
            }
        }.start()
    }
}
