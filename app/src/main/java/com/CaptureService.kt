package com.voicemate

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Foreground service: screen capture -> on-device OCR -> Reader, plus the floating overlay. */
class CaptureService : Service() {
    companion object { @Volatile var running = false }

    private val ui = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("voicemate-capture").also { it.start() }
    private val bg = Handler(thread.looper)
    private val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private lateinit var prefs: Prefs
    private lateinit var speaker: Speaker
    private lateinit var reader: Reader
    private var proj: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var ir: ImageReader? = null
    private var wm: WindowManager? = null
    private var box: LinearLayout? = null
    private var tvEn: TextView? = null
    private var tvHi: TextView? = null
    private var tvSt: TextView? = null
    @Volatile private var busy = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            "start" -> if (!running) begin(i)
            "pause" -> if (running) togglePause()
            "stop" -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun pi(a: String) = PendingIntent.getService(this, a.hashCode(),
        Intent(this, CaptureService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    @Suppress("DEPRECATION")
    private fun begin(i: Intent) {
        prefs = Prefs(this)
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("vm", "VoiceMate", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "vm").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("VoiceMate is reading your screen").setContentText("Screen capture is active")
            .setOngoing(true).addAction(0, "Pause / resume", pi("pause")).addAction(0, "Stop", pi("stop")).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, n)
        val data = i.getParcelableExtra<Intent>("data") ?: return stopSelf()
        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data)
        mp.registerCallback(object : MediaProjection.Callback() { override fun onStop() { ui.post { stopSelf() } } }, bg)
        proj = mp
        speaker = Speaker(this, prefs)
        reader = Reader(prefs, speaker) { en, hi -> tvEn?.text = en; tvHi?.text = hi ?: "" }
        buildOverlay(); setupDisplay()
        running = true
        bg.post(tick)
    }

    private fun setupDisplay() {
        val dm = resources.displayMetrics
        val s = minOf(1f, 1600f / maxOf(dm.widthPixels, dm.heightPixels))
        val w = (dm.widthPixels * s).toInt(); val h = (dm.heightPixels * s).toInt()
        val old = ir
        ir = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        if (vd == null) vd = proj!!.createVirtualDisplay("voicemate", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir!!.surface, null, bg)
        else { vd!!.resize(w, h, dm.densityDpi); vd!!.surface = ir!!.surface }
        old?.close()
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        if (proj != null) setupDisplay()           // game rotated: resize the capture
    }

    private val tick = object : Runnable {
        override fun run() { if (!reader.paused) grab(); bg.postDelayed(this, prefs.interval.toLong()) }
    }

    private fun grab() {
        if (busy) return
        val img = ir?.acquireLatestImage() ?: return
        try {
            val pl = img.planes[0]
            val full = Bitmap.createBitmap(pl.rowStride / pl.pixelStride, img.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(pl.buffer)
            val top = if (prefs.bottomOnly) (img.height * 0.45f).toInt() else 0
            val crop = Bitmap.createBitmap(full, 0, top, img.width, img.height - top)
            if (crop !== full) full.recycle()
            busy = true
            rec.process(InputImage.fromBitmap(crop, 0))
                .addOnSuccessListener { reader.onOcr(it.text) }
                .addOnCompleteListener { busy = false; crop.recycle() }
        } finally { img.close() }
    }

    private fun togglePause() {
        reader.paused = !reader.paused
        if (reader.paused) speaker.stop()
        tvSt?.text = if (reader.paused) "Paused" else "Listening…"
    }

    private fun buildOverlay() {
        wm = getSystemService(WindowManager::class.java)
        val d = resources.displayMetrics.density; val p = (10 * d).toInt()
        fun tv(sz: Float, c: Int) = TextView(this).apply { textSize = sz; setTextColor(c) }
        tvEn = tv(15f, Color.WHITE); tvHi = tv(15f, Color.rgb(255, 224, 130)); tvSt = tv(11f, Color.LTGRAY).apply { text = "Listening…" }
        fun btn(t: String, a: () -> Unit) = TextView(this).apply {
            text = t; textSize = 18f; setTextColor(Color.WHITE); setPadding(p, 0, p, 0); setOnClickListener { a() }
        }
        val row = LinearLayout(this).apply {
            addView(tvSt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(btn("⏯") { togglePause() }); addView(btn("↺") { reader.replay() }); addView(btn("✕") { stopSelf() })
        }
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.argb(190, 15, 18, 28)); setPadding(p, p, p, p)
            addView(row); addView(tvEn); addView(tvHi)
        }
        val sw = resources.displayMetrics.widthPixels
        val lp = WindowManager.LayoutParams((sw * 0.9f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = (sw * 0.05f).toInt(); y = (24 * d).toInt() }
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
        b.setOnTouchListener { _, e ->                      // drag the window anywhere
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y }
                MotionEvent.ACTION_MOVE -> { lp.x = ox + (e.rawX - sx).toInt(); lp.y = oy + (e.rawY - sy).toInt(); wm?.updateViewLayout(b, lp) }
            }
            true
        }
        wm!!.addView(b, lp); box = b
    }

    override fun onDestroy() {
        running = false
        bg.removeCallbacksAndMessages(null)
        box?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        vd?.release(); ir?.close(); proj?.stop(); rec.close()
        if (::speaker.isInitialized) speaker.shutdown()
        thread.quitSafely()
        super.onDestroy()
    }
}
