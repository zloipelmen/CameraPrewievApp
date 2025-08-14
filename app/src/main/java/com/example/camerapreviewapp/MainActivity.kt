package com.example.camerapreviewapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MainActivity : AppCompatActivity(), ConnectChecker {

    private lateinit var openGlView: OpenGlView
    private lateinit var startStopButton: Button
    private lateinit var rtmpCamera2: RtmpCamera2
    private var isStreaming = false

    private val rtmpUrl = "rtmp://192.168.77.226/live/stream" // замени IP

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        openGlView = findViewById(R.id.openGlView)
        startStopButton = findViewById(R.id.startStopButton)

        rtmpCamera2 = RtmpCamera2(openGlView, this)

        ensurePermissionsThenStartPreview()

        startStopButton.setOnClickListener {
            if (isStreaming) stopStream() else startStream()
        }
    }

    private fun ensurePermissionsThenStartPreview() {
        val needCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        val needMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        if (needCamera || needMic) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                101
            )
        } else {
            if (!rtmpCamera2.isOnPreview) {
                rtmpCamera2.startPreview()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            if (!rtmpCamera2.isOnPreview) rtmpCamera2.startPreview()
        } else {
            Toast.makeText(this, "Нужны CAMERA и RECORD_AUDIO", Toast.LENGTH_LONG).show()
        }
    }

    private fun startStream() {
        val okV = rtmpCamera2.prepareVideo(1280, 720, 30, 2_500_000, 2, 90)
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

    override fun onDestroy() {
        if (rtmpCamera2.isStreaming) rtmpCamera2.stopStream()
        rtmpCamera2.stopPreview()
        super.onDestroy()
    }

    // ===== ConnectChecker =====
    override fun onConnectionStarted(url: String) { runOnUiThread { Toast.makeText(this, "Подключаюсь…", Toast.LENGTH_SHORT).show() } }
    override fun onConnectionSuccess() { runOnUiThread { Toast.makeText(this, "Стрим идёт", Toast.LENGTH_SHORT).show() } }
    override fun onConnectionFailed(reason: String) {
        runOnUiThread {
            Toast.makeText(this, "Ошибка RTMP: $reason", Toast.LENGTH_LONG).show()
            stopStream()
        }
    }
    override fun onDisconnect() { runOnUiThread { Toast.makeText(this, "Отключено", Toast.LENGTH_SHORT).show() } }
    override fun onAuthError() { runOnUiThread { Toast.makeText(this, "Ошибка авторизации RTMP", Toast.LENGTH_LONG).show() } }
    override fun onAuthSuccess() { runOnUiThread { Toast.makeText(this, "Авторизация RTMP OK", Toast.LENGTH_SHORT).show() } }
    override fun onNewBitrate(bitrate: Long) { }
}
