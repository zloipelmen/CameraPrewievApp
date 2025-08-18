package com.example.camerapreviewapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.widget.Button
import android.widget.Toast
import android.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MainActivity : AppCompatActivity(), ConnectChecker {

    private lateinit var openGlView: OpenGlView
    private lateinit var startStopButton: Button
    private lateinit var btnQuality: Button
    private lateinit var rtmpCamera2: RtmpCamera2

    private var isStreaming = false
    private var surfaceReady = false
    private val handler = Handler(Looper.getMainLooper())
    private var isChangingQuality = false

    private val rtmpUrl = "rtmp://192.168.77.226/live/stream" // замени IP при необходимости

    // Профили качества
    private enum class VideoQuality(val w: Int, val h: Int, val bitrate: Int) {
        P480(640, 480, 1_200_000),
        P720(1280, 720, 2_500_000),
        P1080(1920, 1080, 3_500_000)
    }
    private var currentQuality: VideoQuality = VideoQuality.P720

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        openGlView = findViewById(R.id.openGlView)
        startStopButton = findViewById(R.id.startStopButton)
        btnQuality = findViewById(R.id.btnQuality)

        // Ждём валидный Surface у OpenGlView
        openGlView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                surfaceReady = true
                if (hasCameraAudioPermissions()) startPreviewIfNeeded()
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) { surfaceReady = false }
        })

        rtmpCamera2 = RtmpCamera2(openGlView, this)

        ensurePermissionsThenStartPreview()

        startStopButton.setOnClickListener {
            if (isStreaming) stopStream() else startStream()
        }
        btnQuality.setOnClickListener { showQualityDialog() }
    }

    // ---------- Разрешения / превью ----------
    private fun hasCameraAudioPermissions(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun ensurePermissionsThenStartPreview() {
        if (!hasCameraAudioPermissions()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                101
            )
        } else {
            if (surfaceReady) startPreviewIfNeeded()
        }
    }

    private fun startPreviewIfNeeded() {
        if (!surfaceReady) return
        if (!rtmpCamera2.isOnPreview) {
            rtmpCamera2.startPreview()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            val granted = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (granted) {
                if (surfaceReady) startPreviewIfNeeded()
            } else {
                Toast.makeText(this, "Нужны CAMERA и RECORD_AUDIO", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Старт/стоп стрима ----------
    private fun startStream() {
        val okV = rtmpCamera2.prepareVideo(
            currentQuality.w, currentQuality.h,
            30, currentQuality.bitrate,
            2,  // I-кадр ~ каждые 2 сек
            90  // 90 = портрет
        )
        val okA = rtmpCamera2.prepareAudio(128 * 1024, 44100, true)
        if (!okV || !okA) {
            Toast.makeText(this, "Не удалось подготовить кодеки", Toast.LENGTH_LONG).show()
            return
        }
        if (!rtmpCamera2.isStreaming) {
            rtmpCamera2.startStream(rtmpUrl)
            isStreaming = true
            startStopButton.text = "Остановить трансляцию"
        }
    }

    private fun stopStream() {
        if (rtmpCamera2.isStreaming) rtmpCamera2.stopStream()
        isStreaming = false
        startStopButton.text = "Старт трансляции"
        Toast.makeText(this, "Трансляция остановлена", Toast.LENGTH_SHORT).show()
    }

    // ---------- Выбор и применение качества ----------
    private fun showQualityDialog() {
        val items = arrayOf("480p", "720p", "1080p")
        AlertDialog.Builder(this)
            .setTitle("Выберите качество")
            .setItems(items) { _, which ->
                val selected = when (which) {
                    0 -> VideoQuality.P480
                    1 -> VideoQuality.P720
                    else -> VideoQuality.P1080
                }
                applyQuality(selected)
            }
            .show()
    }

    private fun applyQuality(newQ: VideoQuality) {
        if (isChangingQuality) return
        if (currentQuality == newQ) return

        isChangingQuality = true
        btnQuality.isEnabled = false
        startStopButton.isEnabled = false

        val wasStreaming = isStreaming
        if (rtmpCamera2.isStreaming) {
            rtmpCamera2.stopStream()
            isStreaming = false
        }

        currentQuality = newQ

        val okV = rtmpCamera2.prepareVideo(
            currentQuality.w, currentQuality.h,
            30, currentQuality.bitrate,
            2, 90
        )
        val okA = rtmpCamera2.prepareAudio(128 * 1024, 44100, true)

        if (!okV || !okA) {
            Toast.makeText(this, "Не удалось подготовить ${currentQuality.w}x${currentQuality.h}", Toast.LENGTH_LONG).show()
            isChangingQuality = false
            btnQuality.isEnabled = true
            startStopButton.isEnabled = true
            return
        }

        // Небольшая пауза, чтобы GL/кодеки точно отстыковались, и стартуем заново при необходимости
        if (wasStreaming) {
            handler.postDelayed({
                if (!isFinishing && !isDestroyed && !isStreaming) {
                    rtmpCamera2.startStream(rtmpUrl)
                    isStreaming = true
                    startStopButton.text = "Остановить трансляцию"
                }
                isChangingQuality = false
                btnQuality.isEnabled = true
                startStopButton.isEnabled = true
                Toast.makeText(this, "Качество: ${currentQuality.w}x${currentQuality.h}", Toast.LENGTH_SHORT).show()
            }, 500)
        } else {
            isChangingQuality = false
            btnQuality.isEnabled = true
            startStopButton.isEnabled = true
            Toast.makeText(this, "Качество будет применено при старте: ${currentQuality.w}x${currentQuality.h}", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- ConnectChecker ----------
    override fun onConnectionStarted(url: String) {
        runOnUiThread { Toast.makeText(this, "Подключаюсь…", Toast.LENGTH_SHORT).show() }
    }

    override fun onConnectionSuccess() {
        runOnUiThread { Toast.makeText(this, "Стрим идёт", Toast.LENGTH_SHORT).show() }
    }

    override fun onConnectionFailed(reason: String) {
        runOnUiThread {
            Toast.makeText(this, "Ошибка RTMP: $reason", Toast.LENGTH_LONG).show()
            stopStream()
        }
    }

    override fun onDisconnect() {
        runOnUiThread { Toast.makeText(this, "Отключено", Toast.LENGTH_SHORT).show() }
    }

    override fun onAuthError() {
        runOnUiThread { Toast.makeText(this, "Ошибка авторизации RTMP", Toast.LENGTH_LONG).show() }
    }

    override fun onAuthSuccess() {
        runOnUiThread { Toast.makeText(this, "Авторизация RTMP OK", Toast.LENGTH_SHORT).show() }
    }

    override fun onNewBitrate(bitrate: Long) { /* можно обновлять UI */ }

    override fun onDestroy() {
        if (rtmpCamera2.isStreaming) rtmpCamera2.stopStream()
        rtmpCamera2.stopPreview()
        super.onDestroy()
    }
}
