package ph.tundra.translate

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Watches one shopping app only. When its screen settles, it takes a screenshot in memory,
 * finds the Chinese text, translates it on the phone and draws English over it.
 */
class TranslateService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var worker: ExecutorService
    private lateinit var recognizer: TextRecognizer
    private lateinit var wm: WindowManager
    private lateinit var overlay: OverlayView
    private lateinit var button: TextView
    private var attached = false

    private var active = false      // the shop app is in front
    private var enabled = true      // the EN button
    private var busy = false
    private var generation = 0      // goes up when the screen moves, so late results are dropped
    private var dueAt = Long.MAX_VALUE
    private var lastRun = 0L
    private var warned = false

    // Android 14 can capture the app window without our own overlay in it.
    private val cleanCapture = Build.VERSION.SDK_INT >= 34
    private val refreshMs = if (cleanCapture) 1500L else 4000L

    private val run = Runnable { dueAt = Long.MAX_VALUE; scan() }
    private val watch = object : Runnable {
        override fun run() {
            if (!active) return
            if (!shopInFront()) deactivate() else main.postDelayed(this, 400)
        }
    }

    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply { packageNames = arrayOf(BuildConfig.TARGET_PACKAGE) }
        worker = Executors.newSingleThreadExecutor()
        recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        wm = getSystemService(WindowManager::class.java)
        addViews()
        if (shopInFront()) activate()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addViews() {
        overlay = OverlayView(this)
        wm.addView(overlay, params(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        ))
        val d = resources.displayMetrics.density
        val size = (40 * d).toInt()
        button = TextView(this).apply {
            text = "EN"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xE60F4C5C.toInt()) }
            contentDescription = "Turn translation on or off"
            visibility = View.GONE
        }
        val p = params(size, size, 0).apply { x = (6 * d).toInt(); y = (resources.displayMetrics.heightPixels * 0.4f).toInt() }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
        button.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) + abs(e.rawY - downY) > 12 * d) dragged = true
                    if (dragged) {
                        p.x = startX + (e.rawX - downX).toInt(); p.y = startY + (e.rawY - downY).toInt()
                        wm.updateViewLayout(button, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) toggle()
            }
            true
        }
        wm.addView(button, p)
        attached = true
    }

    private fun params(w: Int, h: Int, extra: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or extra,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }

    private fun toggle() {
        enabled = !enabled
        button.text = if (enabled) "EN" else "中"
        button.alpha = if (enabled) 1f else 0.6f
        moved()
        if (enabled) schedule(0)
    }

    private fun shopInFront() = rootInActiveWindow?.packageName?.toString() == BuildConfig.TARGET_PACKAGE

    private fun activate() {
        active = true
        button.visibility = View.VISIBLE
        main.removeCallbacks(watch)
        main.postDelayed(watch, 400)
        schedule(400)
    }

    private fun deactivate() {
        active = false
        moved()
        main.removeCallbacks(run)
        dueAt = Long.MAX_VALUE
        button.visibility = View.GONE
    }

    /** The screen changed under the labels: remove them and ignore any scan in progress. */
    private fun moved() {
        generation++
        overlay.clear()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!attached || event.packageName != BuildConfig.TARGET_PACKAGE) return
        if (!active) {
            if (shopInFront()) activate()
            return
        }
        if (!enabled) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> { moved(); reschedule(500) }
            AccessibilityEvent.TYPE_VIEW_SCROLLED ->
                if (isPageScroll(event)) { moved(); reschedule(350) } else refreshSoon()
            else -> refreshSoon()
        }
    }

    /** Small banners slide by themselves; only a large area moving counts as scrolling. */
    private fun isPageScroll(event: AccessibilityEvent): Boolean {
        val node = event.source ?: return true
        val r = Rect().also(node::getBoundsInScreen)
        return r.height() > resources.displayMetrics.heightPixels * 0.45f
    }

    private fun refreshSoon() =
        schedule((lastRun + refreshMs - SystemClock.uptimeMillis()).coerceAtLeast(300))

    /** Keeps an earlier planned scan, so constant small changes cannot delay it forever. */
    private fun schedule(delay: Long) {
        val at = SystemClock.uptimeMillis() + delay
        if (at < dueAt) reschedule(delay)
    }

    private fun reschedule(delay: Long) {
        main.removeCallbacks(run)
        dueAt = SystemClock.uptimeMillis() + delay
        main.postDelayed(run, delay)
    }

    private fun scan() {
        if (!active || !enabled) return
        if (busy) { schedule(200); return }
        val root = rootInActiveWindow
        if (root?.packageName?.toString() != BuildConfig.TARGET_PACKAGE) return
        busy = true
        lastRun = SystemClock.uptimeMillis()
        val gen = generation
        if (Build.VERSION.SDK_INT >= 34) {
            val bounds = Rect()
            root.window?.getBoundsInScreen(bounds)
            takeScreenshotOfWindow(root.windowId, worker, callback(gen, bounds.left, bounds.top))
        } else {
            // Hide our labels for a moment so they are not read back from the screenshot.
            val hide = overlay.isShowing
            if (hide) overlay.visibility = View.INVISIBLE
            main.postDelayed({
                takeScreenshot(Display.DEFAULT_DISPLAY, worker, callback(gen, 0, 0))
            }, if (hide) 90 else 0)
        }
    }

    private fun callback(gen: Int, dx: Int, dy: Int) = object : TakeScreenshotCallback {
        override fun onSuccess(result: ScreenshotResult) {
            main.post { overlay.visibility = View.VISIBLE }
            val bitmap = result.hardwareBuffer.use { buffer ->
                Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
            }
            if (bitmap == null) done(gen, null) else read(bitmap, gen, dx, dy)
        }

        override fun onFailure(code: Int) {
            main.post {
                overlay.visibility = View.VISIBLE
                busy = false
                // Asked too quickly: try again. Anything else (a protected screen) stays untranslated.
                if (code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) schedule(400)
                else if (gen == generation) overlay.clear()
            }
        }
    }

    private fun read(bitmap: Bitmap, gen: Int, dx: Int, dy: Int) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener(worker) { text ->
                val pieces = text.textBlocks.flatMap { block ->
                    TextRules.group(block.lines.mapNotNull { l ->
                        l.boundingBox?.let { Line(l.text, Box(it.left, it.top, it.right, it.bottom)) }
                    })
                }
                val waiting = pieces.map { it.text }.distinct()
                    .filter { ChineseToEnglish.cached(it) == null }
                    .map { ChineseToEnglish.translate(it) }
                Tasks.whenAllComplete(waiting).addOnCompleteListener(worker) {
                    val failed = waiting.isNotEmpty() && waiting.all { !it.isSuccessful }
                    val labels = pieces.mapNotNull { p ->
                        ChineseToEnglish.cached(p.text)?.let { label(bitmap, p, it, dx, dy) }
                    }
                    Log.i(TAG, "pieces=${pieces.size} labels=${labels.size}")
                    done(gen, labels)
                    if (failed) main.post(::warnNoLanguage)
                }
            }
            .addOnFailureListener(worker) { e -> Log.w(TAG, "Could not read the screen", e); done(gen, null) }
    }

    private fun label(src: Bitmap, p: Piece, english: String, dx: Int, dy: Int): Label? {
        val pad = (p.lineHeight * 0.12f).toInt()
        val l = (p.box.left - pad).coerceIn(0, src.width - 1)
        val t = (p.box.top - pad).coerceIn(0, src.height - 1)
        val r = (p.box.right + pad).coerceIn(l + 1, src.width)
        val b = (p.box.bottom + pad).coerceIn(t + 1, src.height)
        if (r - l < 4 || b - t < 4) return null
        // Shrinking the area to a few pixels and stretching it back gives the blur.
        val crop = Bitmap.createBitmap(src, l, t, r - l, b - t)
        val half = Bitmap.createScaledBitmap(crop, ((r - l) / 4).coerceAtLeast(1), ((b - t) / 4).coerceAtLeast(1), true)
        val small = Bitmap.createScaledBitmap(half, ((r - l) / 28).coerceAtLeast(2), ((b - t) / 28).coerceAtLeast(2), true)
        val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
        val color = Color.rgb(px.sumOf(Color::red) / px.size, px.sumOf(Color::green) / px.size, px.sumOf(Color::blue) / px.size)
        return Label(Box(l + dx, t + dy, r + dx, b + dy), small, color, p.lineHeight, english)
    }

    private fun done(gen: Int, labels: List<Label>?) {
        main.post {
            busy = false
            if (gen == generation && active && enabled && labels != null) overlay.show(labels)
        }
    }

    private fun warnNoLanguage() {
        if (warned) return
        warned = true
        Toast.makeText(this, "Open Tundra Translate once to download the language files", Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        if (attached) {
            attached = false
            wm.removeView(overlay)
            wm.removeView(button)
            recognizer.close()
            worker.shutdown()
        }
        super.onDestroy()
    }

    private companion object { const val TAG = "TundraTranslate" }
}
