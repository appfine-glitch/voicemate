package com.voicemate

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var speaker: Speaker
    private lateinit var reader: Reader
    private lateinit var root: LinearLayout
    private lateinit var startBtn: Button
    private lateinit var voiceSp: Spinner
    private lateinit var out: TextView
    private val ui = Handler(Looper.getMainLooper())

    private fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()
    private fun lbl(t: String) = TextView(this).apply { text = t; setPadding(0, dp(14), 0, dp(4)) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this); speaker = Speaker(this, prefs)
        out = TextView(this).apply { textSize = 16f }
        reader = Reader(prefs, speaker) { en, hi -> out.text = en + (hi?.let { "\n$it" } ?: "") }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(30), dp(18), dp(40)) }
        setContentView(ScrollView(this).apply { addView(root) })

        root.addView(TextView(this).apply { text = "VoiceMate"; textSize = 26f })
        startBtn = Button(this).apply { setOnClickListener { if (CaptureService.running) stopService(Intent(this@MainActivity, CaptureService::class.java)).also { ui.postDelayed(::refresh, 400) } else begin() } }
        root.addView(startBtn)

        root.addView(lbl("Reading mode"))
        spinner(listOf("English voice only", "Hindi text only", "Hindi text + Hindi voice", "English voice, then Hindi voice"), prefs.mode) { prefs.mode = it }
        root.addView(lbl("English voice"))
        voiceSp = Spinner(this); root.addView(voiceSp); fillVoices(10)
        root.addView(Button(this).apply { text = "Download / change voices (system settings)"; setOnClickListener {
            try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (e: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } } })

        slider("Speech speed", 0.5f, 2f, prefs.rate, "%.2f", "x") { prefs.rate = it }
        slider("Pitch", 0.5f, 2f, prefs.pitch, "%.2f", "") { prefs.pitch = it }
        slider("Scan every", 500f, 3000f, prefs.interval, "%.0f", " ms") { prefs.interval = it }
        slider("Reading delay (wait for subtitle to settle)", 0f, 2000f, prefs.delayMs, "%.0f", " ms") { prefs.delayMs = it }
        root.addView(CheckBox(this).apply { text = "Scan only the lower 55% of the screen (recommended)"; isChecked = prefs.bottomOnly
            setOnCheckedChangeListener { _, c -> prefs.bottomOnly = c } })

        root.addView(lbl("Hindi translation: API key (needed for Hindi modes)"))
        root.addView(EditText(this).apply { hint = "Anthropic API key"; setText(prefs.apiKey); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; watch { prefs.apiKey = it } })
        root.addView(EditText(this).apply { hint = "Model"; setText(prefs.model); watch { prefs.model = it } })

        root.addView(lbl("Paste English text and listen"))
        val box = EditText(this).apply { hint = "Paste text here"; minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        root.addView(box)
        root.addView(LinearLayout(this).apply {
            addView(Button(this@MainActivity).apply { text = "Speak"; setOnClickListener { reader.readNow(box.text.toString()) } })
            addView(Button(this@MainActivity).apply { text = "Stop"; setOnClickListener { speaker.stop() } })
            addView(Button(this@MainActivity).apply { text = "Replay"; setOnClickListener { reader.replay() } })
        })
        root.addView(out)
    }

    private fun EditText.watch(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) { f(s.toString()) }
    })

    private fun spinner(items: List<String>, sel: Int, on: (Int) -> Unit) {
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items); setSelection(sel)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = on(pos)
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
    }

    private fun fillVoices(tries: Int) {
        val v = speaker.voices()
        if (v.isEmpty()) { if (tries > 0) ui.postDelayed({ fillVoices(tries - 1) }, 700); return }
        val names = listOf("System default") + v.map { "${it.locale.displayName} · ${it.name}" + if (it.isNetworkConnectionRequired) " (online)" else "" }
        voiceSp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        voiceSp.setSelection(v.indexOfFirst { it.name == prefs.voice } + 1)
        voiceSp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, view: View?, pos: Int, id: Long) { prefs.voice = if (pos == 0) "" else v[pos - 1].name }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun slider(name: String, min: Float, max: Float, cur: Float, fmt: String, unit: String, set: (Float) -> Unit) {
        val tv = lbl("")
        fun upd(v: Float) { tv.text = "$name: ${fmt.format(v)}$unit" }
        upd(cur); root.addView(tv)
        root.addView(SeekBar(this).apply {
            this.max = 100; progress = ((cur - min) / (max - min) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { val v = min + (max - min) * p / 100f; upd(v); if (user) set(v) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
    }

    private fun begin() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow “Display over other apps”, then tap Start again", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2); return
        }
        startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 1)
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (rc == 2) begin()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 1 && res == RESULT_OK && data != null) {
            startForegroundService(Intent(this, CaptureService::class.java).setAction("start").putExtra("code", res).putExtra("data", data))
            Toast.makeText(this, "Reading started. Open your game.", Toast.LENGTH_LONG).show()
            ui.postDelayed(::refresh, 600); moveTaskToBack(true)
        }
    }

    private fun refresh() { startBtn.text = if (CaptureService.running) "Stop reading screen" else "Start reading screen" }
    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { speaker.shutdown(); super.onDestroy() }
}
