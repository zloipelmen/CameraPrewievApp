// 📄 MainActivity.kt — для Android 4.4.2 с использованием устаревшего Camera API

package com.example.camerapreviewapp

import android.app.Activity
import android.hardware.Camera
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast

@Suppress("DEPRECATION") // Подавляем предупреждения об устаревшем API
class MainActivity : Activity(), SurfaceHolder.Callback {

    private lateinit var surfaceView: SurfaceView
    private lateinit var surfaceHolder: SurfaceHolder
    private var camera: Camera? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        surfaceView = findViewById(R.id.surfaceView)
        surfaceHolder = surfaceView.holder
        surfaceHolder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        try {
            camera = Camera.open() // Открываем камеру
            camera?.setPreviewDisplay(holder) // Устанавливаем отображение на SurfaceView
            camera?.startPreview() // Запускаем предварительный просмотр
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка камеры: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // При изменении экрана можно настроить параметры камеры, если нужно
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        camera?.stopPreview()
        camera?.release()
        camera = null
    }

    override fun onPause() {
        super.onPause()
        camera?.stopPreview()
        camera?.release()
        camera = null
    }
}
