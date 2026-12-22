package ir.subra.helper

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_MODE = "mode"
        private const val CHANNEL_ID = "subra_helper_channel"
        private const val NOTIF_ID = 1001
        private const val POLL_INTERVAL_MS = 80L
        private const val ANIMATION_WAIT_MS = 140L
        private const val MARGIN_RATIO = 0.20f
    }

    private lateinit var windowManager: WindowManager
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var lastScreenBitmap: Bitmap? = null

    private var screenWidth = 1080
    private var screenHeight = 1920
    private var screenDensity = 320

    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var minimized = false

    private var currentMode = 18
    private var gridBox: RectF? = null

    private val backSignatures = mutableMapOf<Int, CardSignature>()
    private val seenSignatures = mutableMapOf<Int, CardSignature>()
    private val pendingSince = mutableMapOf<Int, Long>()
    private var colorIndex = 0

    private var overlayView: LinearLayout? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var selectorView: AreaSelectorView? = null

    private lateinit var gridView: FloatingGridView
    private lateinit var contentContainer: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var startBtn: Button
    private lateinit var minBtn: Button
    private lateinit var sizeBtn: Button
    private val modeButtons = mutableMapOf<Int, Button>()

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            processLatestFrame()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        readScreenMetrics()
    }

    @Suppress("DEPRECATION")
    private fun readScreenMetrics() {
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundServiceNotification()

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        currentMode = intent?.getIntExtra(EXTRA_MODE, 18) ?: 18

        if (resultCode == Activity.RESULT_OK && resultData != null) {
            setupMediaProjection(resultCode, resultData)
            if (overlayView == null) {
                createFloatingOverlay()
            } else {
                setMode(currentMode)
            }
        } else {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun startForegroundServiceNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "دستیار بازی تصاویر سوبرا",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)

        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("دستیار سوبرا فعال است")
            .setContentText("پنجره شناور آماده پایش جدول بازی است")
            .setSmallIcon(R.drawable.ic_launcher)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun setupMediaProjection(resultCode: Int, data: Intent) {
        releaseProjection()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(resultCode, data) ?: return
        mediaProjection = mp

        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                handler.post {
                    running = false
                    stopSelf()
                }
            }
        }, handler)

        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 3)
        virtualDisplay = mp.createVirtualDisplay(
            "SubraHelperCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            handler
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun makeSmallButton(text: String, bgHex: String, textHex: String = "#FFFFFF"): Button {
        return Button(this).apply {
            this.text = text
            textSize = 9.5f
            setTextColor(Color.parseColor(textHex))
            isAllCaps = false
            setPadding(dp(5), dp(2), dp(5), dp(2))
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(5).toFloat()
            }
        }
    }

    private fun createFloatingOverlay() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(230, 24, 24, 37))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#45475A"))
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(1), dp(2), dp(3))
        }

        val title = TextView(this).apply {
            text = "سوبرا"
            textSize = 10f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        sizeBtn = makeSmallButton("سایز", "#585B70").apply {
            setOnClickListener {
                gridView.compactMode = !gridView.compactMode
            }
        }

        minBtn = makeSmallButton("جمع", "#45475A").apply {
            setOnClickListener { toggleMinimize() }
        }

        val closeBtn = makeSmallButton("×", "#E53935").apply {
            setOnClickListener { stopSelf() }
        }

        header.addView(title)
        header.addView(sizeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(3) })
        header.addView(minBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(3) })
        header.addView(closeBtn)

        root.addView(header)

        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(2))
        }

        for (mode in listOf(18, 24, 30)) {
            val btn = makeSmallButton("$mode", "#313244", "#CDD6F4").apply {
                setOnClickListener { setMode(mode) }
            }
            modeButtons[mode] = btn
            modeRow.addView(btn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        contentContainer.addView(modeRow)

        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(2))
        }

        val areaBtn = makeSmallButton("کادر", "#2196F3").apply {
            setOnClickListener { openAreaSelector() }
        }

        startBtn = makeSmallButton("شروع", "#4CAF50").apply {
            setOnClickListener { toggleMonitoring() }
        }

        val resetBtn = makeSmallButton("ریست", "#FF9800").apply {
            setOnClickListener { resetRound() }
        }

        for (b in listOf(areaBtn, startBtn, resetBtn)) {
            ctrlRow.addView(b, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        contentContainer.addView(ctrlRow)

        statusText = TextView(this).apply {
            text = "«کادر» را تنظیم کنید"
            textSize = 8.5f
            setTextColor(Color.parseColor("#A6ADC8"))
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), dp(2))
        }
        contentContainer.addView(statusText)

        gridView = FloatingGridView(this)
        contentContainer.addView(gridView)

        root.addView(contentContainer)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(24)
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }

        overlayView = root
        overlayParams = params
        windowManager.addView(root, params)
        setMode(currentMode)
    }

    private fun toggleMinimize() {
        minimized = !minimized
        contentContainer.visibility = if (minimized) View.GONE else View.VISIBLE
        minBtn.text = if (minimized) "باز" else "جمع"
    }

    private fun setMode(mode: Int) {
        currentMode = mode
        stopMonitoring()
        gridView.layoutSpec = GridLayouts.getLayout(mode)
        gridView.clearCards()
        seenSignatures.clear()
        pendingSince.clear()
        colorIndex = 0

        for ((m, btn) in modeButtons) {
            val gd = btn.background as GradientDrawable
            if (m == mode) {
                gd.setColor(Color.parseColor("#00BCD4"))
                btn.setTextColor(Color.parseColor("#11111B"))
            } else {
                gd.setColor(Color.parseColor("#313244"))
                btn.setTextColor(Color.parseColor("#CDD6F4"))
            }
        }
        statusText.text = "حالت $mode تایی | «کادر» بزنید"
    }

    private fun openAreaSelector() {
        stopMonitoring()
        overlayView?.visibility = View.GONE

        val selParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val selector = AreaSelectorView(
            context = this,
            layoutSpec = GridLayouts.getLayout(currentMode),
            initialRawRect = gridBox,
            onSelected = { rect ->
                gridBox = rect
                removeSelector()
                overlayView?.visibility = View.VISIBLE
                statusText.text = "کادر ثبت شد | «شروع» بزنید"
            },
            onCancel = {
                removeSelector()
                overlayView?.visibility = View.VISIBLE
            }
        )
        selectorView = selector
        windowManager.addView(selector, selParams)
    }

    private fun removeSelector() {
        selectorView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        selectorView = null
    }

    private fun toggleMonitoring() {
        if (running) {
            stopMonitoring()
            statusText.text = "متوقف شد"
            return
        }

        val box = gridBox
        if (box == null) {
            Toast.makeText(this, "ابتدا دکمه «کادر» را بزنید و جدول را تنظیم کنید", Toast.LENGTH_SHORT).show()
            return
        }

        val frame = captureOrLastBitmap()
        if (frame == null) {
            statusText.text = "دوباره «شروع» بزنید"
            return
        }

        gridView.clearCards()
        seenSignatures.clear()
        pendingSince.clear()
        backSignatures.clear()
        colorIndex = 0

        val spec = GridLayouts.getLayout(currentMode)
        for (cell in spec.cells) {
            val crop = cropCell(frame, box, spec, cell)
            if (crop != null) {
                backSignatures[cell.index] = GridLayouts.computeSignature(crop)
                crop.recycle()
            }
        }

        running = true
        startBtn.text = "توقف"
        (startBtn.background as GradientDrawable).setColor(Color.parseColor("#E53935"))
        statusText.text = "در حال پایش سریع..."
        handler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
    }

    private fun stopMonitoring() {
        running = false
        handler.removeCallbacks(pollRunnable)
        if (::startBtn.isInitialized) {
            startBtn.text = "شروع"
            (startBtn.background as GradientDrawable).setColor(Color.parseColor("#4CAF50"))
        }
    }

    private fun resetRound() {
        stopMonitoring()
        gridView.clearCards()
        seenSignatures.clear()
        pendingSince.clear()
        colorIndex = 0
        statusText.text = "پاک شد | «شروع» بزنید"
    }

    private fun captureOrLastBitmap(): Bitmap? {
        val reader = imageReader ?: return lastScreenBitmap
        val image = reader.acquireLatestImage()
        if (image != null) {
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * screenWidth

                val full = Bitmap.createBitmap(
                    screenWidth + rowPadding / pixelStride,
                    screenHeight,
                    Bitmap.Config.ARGB_8888
                )
                full.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(full, 0, 0, screenWidth, screenHeight)
                if (cropped != full) full.recycle()

                lastScreenBitmap?.let { if (!it.isRecycled) it.recycle() }
                lastScreenBitmap = cropped
            } catch (_: Exception) {
            } finally {
                image.close()
            }
        }
        return lastScreenBitmap
    }

    private fun cropCell(screen: Bitmap, box: RectF, spec: GridLayoutSpec, cell: CellPos): Bitmap? {
        val cellW = box.width() / spec.cols
        val cellH = box.height() / spec.rows
        val mx = cellW * MARGIN_RATIO
        val my = cellH * MARGIN_RATIO

        val x = (box.left + cell.colPos * cellW + mx).toInt().coerceIn(0, screen.width - 2)
        val y = (box.top + cell.row * cellH + my).toInt().coerceIn(0, screen.height - 2)
        val w = (cellW - 2 * mx).toInt().coerceIn(1, screen.width - x)
        val h = (cellH - 2 * my).toInt().coerceIn(1, screen.height - y)

        if (w < 8 || h < 8) return null
        return Bitmap.createBitmap(screen, x, y, w, h)
    }

    private fun processLatestFrame() {
        val box = gridBox ?: return
        val frame = captureOrLastBitmap() ?: return
        if (frame.isRecycled) return

        val now = System.currentTimeMillis()
        val spec = GridLayouts.getLayout(currentMode)
        var changed = false

        for (cell in spec.cells) {
            if (seenSignatures.containsKey(cell.index)) continue
            val backSig = backSignatures[cell.index] ?: continue

            val crop = cropCell(frame, box, spec, cell) ?: continue
            val currSig = GridLayouts.computeSignature(crop)

            if (GridLayouts.isCardOpened(currSig, backSig)) {
                val firstSeen = pendingSince[cell.index]
                if (firstSeen == null) {
                    pendingSince[cell.index] = now
                    crop.recycle()
                } else if (now - firstSeen >= ANIMATION_WAIT_MS) {
                    registerCard(cell.index, crop, currSig)
                    pendingSince.remove(cell.index)
                    changed = true
                } else {
                    crop.recycle()
                }
            } else {
                pendingSince.remove(cell.index)
                crop.recycle()
            }
        }

        if (changed) {
            gridView.invalidate()
        }
    }

    private fun registerCard(idx: Int, cellBmp: Bitmap, sig: CardSignature) {
        seenSignatures[idx] = sig
        val thumb = Bitmap.createScaledBitmap(cellBmp, 64, 64, true)
        if (thumb != cellBmp) cellBmp.recycle()
        gridView.thumbnails[idx] = thumb

        for ((prevIdx, prevSig) in seenSignatures) {
            if (prevIdx == idx) continue
            if (GridLayouts.isSamePair(sig, prevSig)) {
                val existingColor = gridView.pairColors[prevIdx]
                val color = existingColor ?: GridLayouts.PAIR_COLORS[colorIndex++ % GridLayouts.PAIR_COLORS.size]
                gridView.pairColors[prevIdx] = color
                gridView.pairColors[idx] = color
                break
            }
        }
    }

    private fun releaseProjection() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
        lastScreenBitmap?.let { if (!it.isRecycled) it.recycle() }
        lastScreenBitmap = null
    }

    override fun onDestroy() {
        stopMonitoring()
        removeSelector()
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        gridView.clearCards()
        releaseProjection()
        super.onDestroy()
    }
}
