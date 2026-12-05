package com.ansh.alya

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

class CameraVisionActivity : AppCompatActivity() {

    private var imageCapture: ImageCapture? = null
    private lateinit var previewView: PreviewView
    private lateinit var resultText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.parseColor("#0F172A"))
            setPadding(32, 48, 32, 32)
        }

        previewView = PreviewView(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        resultText = TextView(this).apply {
            text = "Camera ko kisi book, sawaal, ya cheez par rakho aur Capture dabao..."
            setTextColor(android.graphics.Color.WHITE)
            textSize = 15f
            setPadding(16, 24, 16, 24)
        }
        val captureBtn = Button(this).apply {
            text = "📸 Scan & Ask Alya"
            setOnClickListener { captureAndAnalyze() }
        }

        root.addView(previewView)
        root.addView(resultText)
        root.addView(captureBtn)
        setContentView(root)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 202)
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            imageCapture = ImageCapture.Builder().build()
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureAndAnalyze() {
        val capture = imageCapture ?: return
        resultText.text = "Alya dekh rahi hai..."
        val file = File(cacheDir, "scan_temp.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(opts, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                val scaled = Bitmap.createScaledBitmap(bmp, 768, 768, true)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

                lifecycleScope.launch {
                    val reply = AlyaBrain.askAlya(
                        this@CameraVisionActivity,
                        "Is image me jo dikh raha hai ya koi sawaal likha hai toh use Hinglish me clearly samjhao.",
                        imageBase64 = b64
                    )
                    resultText.text = reply.spokenText
                    MainActivity.pendingSpokenReply = reply.spokenText
                }
            }

            override fun onError(exc: ImageCaptureException) {
                Toast.makeText(this@CameraVisionActivity, "Capture error", Toast.LENGTH_SHORT).show()
            }
        })
    }
}
