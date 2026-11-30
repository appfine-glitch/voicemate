package com.voicemate

/** Cleans OCR text so only speakable dialogue remains. Never touches words, hyphens or sentence punctuation. */
object TextCleaner {
    private val drop = listOf(Regex("\\([^)]*\\)"), Regex("\\[[^\\]]*]"), Regex("\\{[^}]*}"), Regex("<[^>]*>"))
    private val junk = Regex("[\"“”«»*_#~^|\\\\@=+•♪♫►■□◆●▶◀]")
    private val fixes = listOf(
        Regex("(?<![A-Za-z])[|lI]'(m|ll|ve|d)\\b") to "I'\$1",   // OCR reads I'm as l'm or |'m
        Regex("\\b(?:OK|Ok)\\b") to "okay",                        // so it is not spelled O-K
        Regex("\\bDr\\.(?=\\s+[A-Z])") to "Doctor",
        Regex("\\bMr\\.(?=\\s+[A-Z])") to "Mister",
        Regex("\\bMrs\\.(?=\\s+[A-Z])") to "Missus",
        Regex("\\bMs\\.(?=\\s+[A-Z])") to "Miss"
    )

    fun clean(raw: String): String {
        var t = raw.replace('’', '\'').replace('‘', '\'').replace('\n', ' ')
        fixes.forEach { (r, to) -> t = t.replace(r, to) }
        drop.forEach { t = t.replace(it, " ") }
        t = t.replace(junk, " ")
        t = t.replace(Regex("([!?.,;:-])\\1+"), "\$1")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    fun looksLikeSpeech(t: String): Boolean {
        val letters = t.count { it.isLetter() }
        return letters >= 3 && letters.toFloat() / t.length >= 0.6f
    }

    fun words(t: String): Set<String> = t.lowercase().split(Regex("[^a-z0-9']+")).filter { it.isNotEmpty() }.toSet()

    fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a.intersect(b).size.toFloat() / a.union(b).size >= 0.75f
    }
}
