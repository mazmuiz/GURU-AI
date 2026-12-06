package com.tulipeni.examoverlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.*
import android.widget.*
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.*

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var menuLayout: LinearLayout
    private lateinit var robotLogo: ImageView
    private lateinit var tinyDot: View
    private lateinit var answerText: TextView
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private var isMenuOpen = false
    private var isHidden = false
    private var autoScanJob: Job? = null
    private var isScanning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("examoverlay", MODE_PRIVATE)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_layout, null)
        
        menuLayout = floatingView.findViewById(R.id.menuLayout)
        robotLogo = floatingView.findViewById(R.id.robotLogo)
        tinyDot = floatingView.findViewById(R.id.tinyDot)
        answerText = floatingView.findViewById(R.id.answerText)
        
        val btnScan = floatingView.findViewById<MaterialButton>(R.id.btnScan)
        val btnClose = floatingView.findViewById<MaterialButton>(R.id.btnClose)
        val opacitySlider = floatingView.findViewById<SeekBar>(R.id.opacitySlider)
        val autoScanSwitch = floatingView.findViewById<SwitchCompat>(R.id.autoScanSwitch)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        windowManager.addView(floatingView, params)

        // Gestur Geser & Double Tap buat Logo Utama
        var lastTapTime = 0L
        robotLogo.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            @SuppressLint("ClickableViewAccessibility")
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isDragging = true
                        
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(floatingView, params)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isDragging) {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastTapTime < 300) {
                                toggleHideShow()
                            } else {
                                toggleMenu()
                            }
                            lastTapTime = currentTime
                        }
                        return true
                    }
                }
                return false
            }
        })

        // Gestur Geser & Double Tap buat Titik Kecil (pas sembunyi)
        var lastTapTimeDot = 0L
        tinyDot.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            @SuppressLint("ClickableViewAccessibility")
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                 when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isDragging = true
                        
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(floatingView, params)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isDragging) {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastTapTimeDot < 300) {
                                toggleHideShow()
                            }
                            lastTapTimeDot = currentTime
                        }
                        return true
                    }
                }
                return false
            }
        })

        // Slider Transparansi
        opacitySlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                params.alpha = progress / 100f
                windowManager.updateViewLayout(floatingView, params)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Auto-Scan Switch
        autoScanSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                autoScanJob = scope.launch {
                    while (isActive) {
                        delay(5000)
                        if (!isScanning) runScan()
                    }
                }
            } else {
                autoScanJob?.cancel()
            }
        }

        btnScan.setOnClickListener { runScan() }
        btnClose.setOnClickListener { stopSelf() }
    }

    private fun toggleHideShow() {
        isHidden = !isHidden
        if (isHidden) {
            robotLogo.visibility = View.GONE
            menuLayout.visibility = View.GONE
            tinyDot.visibility = View.VISIBLE
            isMenuOpen = false
        } else {
            robotLogo.visibility = View.VISIBLE
            tinyDot.visibility = View.GONE
        }
    }

    private fun runScan() {
        if (isScanning) return
        isScanning = true
        
        answerText.text = "Memproses soal..."
        scope.launch {
            floatingView.visibility = View.INVISIBLE
            delay(200)
            val bitmap: Bitmap? = withContext(Dispatchers.IO) {
                ScreenCaptureService.instance?.captureScreen()
            }
            floatingView.visibility = View.VISIBLE

            if (bitmap == null) {
                answerText.text = "Gagal capture layar."
                isScanning = false
                return@launch
            }

            val text = OcrHelper.extractText(bitmap)
            if (text.isBlank()) {
                answerText.text = "Teks tidak ditemukan."
                isScanning = false
                return@launch
            }

            answerText.text = "AI sedang berpikir..."
            val answer = AiClient.answer(
                prefs.getString("apiKey", "") ?: "",
                prefs.getString("apiBase", "https://api.openai.com/v1") ?: "",
                prefs.getString("model", "gpt-4o-mini") ?: "",
                text
            )
            answerText.text = answer
            isScanning = false
        }
    }

    private fun toggleMenu() {
        isMenuOpen = !isMenuOpen
        menuLayout.visibility = if (isMenuOpen) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        scope.cancel()
        if (::floatingView.isInitialized) {
            windowManager.removeView(floatingView)
        }
        super.onDestroy()
    }
}