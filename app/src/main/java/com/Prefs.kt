package com.voicemate

import android.content.Context

/** All user settings. Read live, so changes apply while reading is running. */
class Prefs(c: Context) {
    private val p = c.getSharedPreferences("voicemate", 0)
    /** 0 English voice, 1 Hindi text only, 2 Hindi text + Hindi voice, 3 English voice then Hindi voice */
    var mode: Int get() = p.getInt("mode", 0); set(v) { p.edit().putInt("mode", v).apply() }
    var rate: Float get() = p.getFloat("rate", 1f); set(v) { p.edit().putFloat("rate", v).apply() }
    var pitch: Float get() = p.getFloat("pitch", 1f); set(v) { p.edit().putFloat("pitch", v).apply() }
    var interval: Float get() = p.getFloat("interval", 1200f); set(v) { p.edit().putFloat("interval", v).apply() }
    var delayMs: Float get() = p.getFloat("delay", 600f); set(v) { p.edit().putFloat("delay", v).apply() }
    var bottomOnly: Boolean get() = p.getBoolean("bottom", true); set(v) { p.edit().putBoolean("bottom", v).apply() }
    var voice: String get() = p.getString("voice", "")!!; set(v) { p.edit().putString("voice", v).apply() }
    var apiKey: String get() = p.getString("key", "")!!; set(v) { p.edit().putString("key", v.trim()).apply() }
    var model: String get() = p.getString("model", "claude-haiku-5-5")!!; set(v) { p.edit().putString("model", v.trim()).apply() }
}
