package com.tulipeni.examoverlay

import android.content.Intent
import android.content.SharedPreferences
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var projectionManager: MediaProjectionManager
    private var resultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenCaptureService::class.java)
            intent.putExtra("resultCode", result.resultCode)
            intent.putExtra("data", result.data)
            startForegroundService(intent)
            
            startService(Intent(this, FloatingService::class.java))
        } else {
            Toast.makeText(this, "Izin Screen Capture ditolak.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("examoverlay", MODE_PRIVATE)
        projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val apiKeyInput = findViewById<EditText>(R.id.apiKeyInput)
        val apiBaseInput = findViewById<EditText>(R.id.apiBaseInput)
        val modelInput = findViewById<EditText>(R.id.modelInput)

        apiKeyInput.setText(prefs.getString("apiKey", ""))
        apiBaseInput.setText(prefs.getString("apiBase", "https://api.openai.com/v1"))
        modelInput.setText(prefs.getString("model", "gpt-4o-mini"))

        findViewById<Button>(R.id.startBtn).setOnClickListener {
            prefs.edit()
                .putString("apiKey", apiKeyInput.text.toString())
                .putString("apiBase", apiBaseInput.text.toString())
                .putString("model", modelInput.text.toString())
                .apply()

            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ))
                Toast.makeText(this, "Izinkan overlay dulu, lalu tekan Aktifkan AI lagi", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val captureIntent = projectionManager.createScreenCaptureIntent()
            resultLauncher.launch(captureIntent)
        }

        findViewById<Button>(R.id.stopBtn).setOnClickListener {
            stopService(Intent(this, ScreenCaptureService::class.java))
            stopService(Intent(this, FloatingService::class.java))
            Toast.makeText(this, "AI Dimatikan", Toast.LENGTH_SHORT).show()
        }
    }
}