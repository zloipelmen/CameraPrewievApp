package com.example.camerapreviewapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.View
import android.widget.Button
import android.widget.Toast
import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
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
    private lateinit var btnBitrate: Button
    private lateinit var btnTx: Button
    private lateinit var bitratePanel: LinearLayout
    private lateinit var txPanel: LinearLayout
    private lateinit var seekBitrate: SeekBar
    private lateinit var seekTxLimit: SeekBar
    private lateinit var txtBitrate: TextView
    private lateinit var txtTxLimit: TextView
    private lateinit var rtmpCamera2: RtmpCamera2

    private var isStreaming = false
    private var surfaceReady = false
    private val handler = Handler(Looper.getMainLooper())
    private var isChangingQuality = false
    private var isBitratePanelVisible = false
    private var isTxPanelVisible = false

    private val rtmpUrl = "rtmp://192.168.77.226:1935/live/stream" // замени IP при необходимости

    // Профили качества (только разрешение; битрейт общий и задаётся ползунком)
    private enum class VideoQuality(val w: Int, val h: Int) {
        P480(640, 480),
        P720(1280, 720),
        P1080(1920, 1080)
    }
    private var currentQuality: VideoQuality = VideoQuality.P720

    // Движок ограничения пропускной способности
    private val minBitrate = 300_000  // 300 Кбит/с
    private val maxBitrate = 5_000_000 // 5 Мбит/с
    private val DEFAULT_BITRATE = 2_500_000 // стартовое значение по умолчанию
    private var currentBitrate = DEFAULT_BITRATE

    // Шейпер передачи (ограничение скорости отправки)
    private val AUDIO_BITRATE = 128 * 1024 // 128 Кбит/с
    private val minTxLimit = 300_000
    private val maxTxLimit = 5_000_000
    private val DEFAULT_TX_LIMIT = DEFAULT_BITRATE + AUDIO_BITRATE
    private var currentTxLimit = DEFAULT_TX_LIMIT

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        openGlView = findViewById(R.id.openGlView)
        startStopButton = findViewById(R.id.startStopButton)
        btnQuality = findViewById(R.id.btnQuality)
        btnBitrate = findViewById(R.id.btnBitrate)
        btnTx = findViewById(R.id.btnTx)
        bitratePanel = findViewById(R.id.bitratePanel)
        txPanel = findViewById(R.id.txPanel)
        seekBitrate = findViewById(R.id.seekBitrate)
        seekTxLimit = findViewById(R.id.seekTxLimit)
        txtBitrate = findViewById(R.id.txtBitrate)
        txtTxLimit = findViewById(R.id.txtTxLimit)

        // Кнопка показа/скрытия панели битрейта
        bitratePanel.visibility = View.GONE
        btnBitrate.setOnClickListener { toggleBitratePanel() }

        // Кнопка показа/скрытия панели шейпера передачи
        txPanel.visibility = View.GONE
        btnTx.setOnClickListener { toggleTxPanel() }

        // Инициализация слайдера битрейта
        val maxProgress = (maxBitrate - minBitrate) / 1000 // шаг 1 Кбит/с
        seekBitrate.max = maxProgress
        seekBitrate.progress = ((currentBitrate - minBitrate).coerceAtLeast(0)) / 1000
        updateBitrateLabel(currentBitrate)
        seekBitrate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val bps = minBitrate + progress * 1000
                updateBitrateLabel(bps)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val progress = seekBar?.progress ?: 0
                val bps = minBitrate + progress * 1000
                applyBitrateLimit(bps)
            }
        })

        // Инициализация слайдера шейпера передачи
        val txMaxProgress = (maxTxLimit - minTxLimit) / 1000
        seekTxLimit.max = txMaxProgress
        seekTxLimit.progress = ((currentTxLimit - minTxLimit).coerceAtLeast(0)) / 1000
        updateTxLabel(currentTxLimit)
        seekTxLimit.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val bps = minTxLimit + progress * 1000
                updateTxLabel(bps)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val progress = seekBar?.progress ?: 0
                val bps = minTxLimit + progress * 1000
                applyTxLimit(bps)
            }
        })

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
    // ------------ БИТРЕЙТ ----------------
    private fun updateBitrateLabel(bps: Int) {
        val mbps = bps / 1_000_000.0
        val text = if (mbps >= 1) String.format("Битрейт: %.1f Мбит/с", mbps) else String.format("Битрейт: %d Кбит/с", bps / 1000)
        txtBitrate.text = text
    }

    private fun toggleBitratePanel() {
        if (isBitratePanelVisible) hideBitratePanel() else showBitratePanel()
    }

    private fun showBitratePanel() {
        isBitratePanelVisible = true
        bitratePanel.clearAnimation()
        bitratePanel.visibility = View.VISIBLE
        bitratePanel.alpha = 0f
        // Ждём измерения высоты и анимируем "выползание"
        bitratePanel.post {
            val h = bitratePanel.height.coerceAtLeast(1)
            bitratePanel.translationY = -h.toFloat()
            bitratePanel.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .start()
        }
    }

    private fun hideBitratePanel() {
        isBitratePanelVisible = false
        val h = bitratePanel.height.coerceAtLeast(1)
        bitratePanel.animate()
            .translationY(-h.toFloat())
            .alpha(0f)
            .setDuration(200)
            .withEndAction { bitratePanel.visibility = View.GONE }
            .start()
    }

    // ------------ ПЕРЕДАЧА (шейпер) ----------------
    private fun updateTxLabel(bps: Int) {
        val mbps = bps / 1_000_000.0
        val text = if (mbps >= 1) String.format("Передача: %.1f Мбит/с", mbps) else String.format("Передача: %d Кбит/с", bps / 1000)
        txtTxLimit.text = text
    }

    private fun toggleTxPanel() {
        if (isTxPanelVisible) hideTxPanel() else showTxPanel()
    }

    private fun showTxPanel() {
        isTxPanelVisible = true
        txPanel.clearAnimation()
        txPanel.visibility = View.VISIBLE
        txPanel.alpha = 0f
        txPanel.post {
            val h = txPanel.height.coerceAtLeast(1)
            txPanel.translationY = -h.toFloat()
            txPanel.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .start()
        }
    }

    private fun hideTxPanel() {
        isTxPanelVisible = false
        val h = txPanel.height.coerceAtLeast(1)
        txPanel.animate()
            .translationY(-h.toFloat())
            .alpha(0f)
            .setDuration(200)
            .withEndAction { txPanel.visibility = View.GONE }
            .start()
    }

    private fun applyBitrateLimit(newBitrate: Int) {
        val clamped = newBitrate.coerceIn(minBitrate, maxBitrate)
        // c учётом шейпера передачи
        val target = clampToTxLimit(clamped)
        currentBitrate = target
        if (isStreaming) {
            // Пытаемся изменить битрейт на лету через метод библиотеки, если он есть
            val method = rtmpCamera2.javaClass.methods.firstOrNull {
                it.name == "setVideoBitrateOnFly" && it.parameterTypes.size == 1
            }
            if (method != null) {
                try {
                    method.invoke(rtmpCamera2, effectiveVideoBitrate())
                    Toast.makeText(this, "Ограничение: ${effectiveVideoBitrate() / 1000} Кбит/с", Toast.LENGTH_SHORT).show()
                } catch (_: Throwable) {
                    reprepareWithNewBitrate()
                }
            } else {
                reprepareWithNewBitrate()
            }
        }
        updateBitrateLabel(currentBitrate)
    }

    private fun applyTxLimit(newLimit: Int) {
        val clamped = newLimit.coerceIn(minTxLimit, maxTxLimit)
        currentTxLimit = clamped
        if (isStreaming) {
            val method = rtmpCamera2.javaClass.methods.firstOrNull {
                it.name == "setVideoBitrateOnFly" && it.parameterTypes.size == 1
            }
            val targetVideo = effectiveVideoBitrate()
            if (method != null) {
                try {
                    method.invoke(rtmpCamera2, targetVideo)
                } catch (_: Throwable) {
                    reprepareWithNewBitrate()
                }
            } else {
                reprepareWithNewBitrate()
            }
        }
        updateTxLabel(currentTxLimit)
    }

    private fun effectiveVideoBitrate(): Int {
        val allowedVideo = (currentTxLimit - AUDIO_BITRATE).coerceAtLeast(minBitrate)
        return currentBitrate.coerceAtMost(allowedVideo)
    }

    private fun clampToTxLimit(videoBps: Int): Int {
        val allowedVideo = (currentTxLimit - AUDIO_BITRATE).coerceAtLeast(minBitrate)
        return videoBps.coerceAtMost(allowedVideo)
    }

    private fun reprepareWithNewBitrate() {
        Toast.makeText(this, "Перезапуск с новым битрейтом", Toast.LENGTH_SHORT).show()
        val wasStreaming = isStreaming
        if (rtmpCamera2.isStreaming) {
            rtmpCamera2.stopStream()
            isStreaming = false
        }
        val okV = rtmpCamera2.prepareVideo(
            currentQuality.w, currentQuality.h,
            30, effectiveVideoBitrate(),
            2, 90
        )
        val okA = rtmpCamera2.prepareAudio(128 * 1024, 44100, true)
        if (okV && okA && wasStreaming) {
            rtmpCamera2.startStream(rtmpUrl)
            isStreaming = true
            startStopButton.text = "Остановить трансляцию"
        }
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
            30, effectiveVideoBitrate(),
            2,  90  // 90 = портрет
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

    // ---------- Выбор и применение качества (разрешение) ----------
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
            30, effectiveVideoBitrate(),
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
