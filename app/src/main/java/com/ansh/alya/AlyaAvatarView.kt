package com.ansh.alya

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class AlyaAvatarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var currentMood: String = "Pyaar"
        set(value) {
            field = value
            invalidate()
        }

    var isSpeaking: Boolean = false
    var isListening: Boolean = false
    private var customBitmap: Bitmap? = null
    private var phase = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }

    fun setCustomAvatarUri(uriString: String?) {
        if (uriString.isNullOrBlank()) {
            customBitmap = null
            invalidate()
            return
        }
        try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                customBitmap = BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {}
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = (minOf(w, h) * 0.42f)

        phase += if (isSpeaking) 0.16f else 0.05f
        val breathOffset = sin(phase) * (if (isSpeaking) 7f else 3.5f)
        val blinkFactor = if ((phase % 9.5f) > 9.1f) 0.12f else 1.0f

        // 1. Outer Rainbow / Mood Aura Glow
        val moodColors = when (currentMood) {
            "Roothi", "Jealous" -> intArrayOf(Color.parseColor("#FF4D6D"), Color.parseColor("#FF8FA3"), Color.parseColor("#7209B7"), Color.parseColor("#FF4D6D"))
            "Padhai" -> intArrayOf(Color.parseColor("#00B4D8"), Color.parseColor("#48CAE4"), Color.parseColor("#3A0CA3"), Color.parseColor("#00B4D8"))
            else -> intArrayOf(Color.parseColor("#FF6FD8"), Color.parseColor("#3813C2"), Color.parseColor("#00F5D4"), Color.parseColor("#FF6FD8"))
        }
        ringPaint.shader = SweepGradient(cx, cy, moodColors, null)
        ringPaint.strokeWidth = if (isSpeaking || isListening) 11f else 6f
        canvas.drawCircle(cx, cy, radius + 12f + (breathOffset * 0.6f), ringPaint)

        // 2. Clip inside circular lens
        val clipPath = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        // Soft Anime Studio Backdrop
        val bgGrad = LinearGradient(
            0f, cy - radius, 0f, cy + radius,
            Color.parseColor("#1B223C"), Color.parseColor("#36457A"), Shader.TileMode.CLAMP
        )
        paint.shader = bgGrad
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null

        val bmp = customBitmap
        if (bmp != null) {
            val dst = RectF(cx - radius, cy - radius + breathOffset, cx + radius, cy + radius + breathOffset)
            canvas.drawBitmap(bmp, null, dst, paint)
        } else {
            drawAlyaAnimeCharacter(canvas, cx, cy + breathOffset, radius, blinkFactor)
        }

        canvas.restore()

        // Continue 60fps smooth idle/talking animation
        postInvalidateDelayed(28L)
    }

    private fun drawAlyaAnimeCharacter(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        blink: Float
    ) {
        // Back Silver-White Long Hair (Alya Kujou signature)
        paint.color = Color.parseColor("#DCE3F2")
        canvas.drawOval(cx - r * 0.78f, cy - r * 0.72f, cx + r * 0.78f, cy + r * 1.15f, paint)

        // Shoulders / School Uniform Blazer
        paint.color = Color.parseColor("#232B42")
        canvas.drawOval(cx - r * 0.65f, cy + r * 0.42f, cx + r * 0.65f, cy + r * 1.25f, paint)
        // White Collar + Ribbon
        paint.color = Color.WHITE
        val collar = Path().apply {
            moveTo(cx - r * 0.25f, cy + r * 0.45f)
            lineTo(cx, cy + r * 0.68f)
            lineTo(cx + r * 0.25f, cy + r * 0.45f)
            close()
        }
        canvas.drawPath(collar, paint)
        paint.color = Color.parseColor("#E63946")
        canvas.drawCircle(cx, cy + r * 0.56f, r * 0.06f, paint)

        // Neck & Soft Anime Face
        paint.color = Color.parseColor("#FFE5D9")
        canvas.drawRect(cx - r * 0.11f, cy + r * 0.25f, cx + r * 0.11f, cy + r * 0.50f, paint)
        canvas.drawOval(cx - r * 0.44f, cy - r * 0.46f, cx + r * 0.44f, cy + r * 0.36f, paint)

        // Cute Blush based on Mood
        paint.color = if (currentMood == "Pyaar" || currentMood == "Jealous")
            Color.parseColor("#77FF6B8B") else Color.parseColor("#44FF8FA3")
        canvas.drawOval(cx - r * 0.32f, cy + r * 0.03f, cx - r * 0.15f, cy + r * 0.11f, paint)
        canvas.drawOval(cx + r * 0.15f, cy + r * 0.03f, cx + r * 0.32f, cy + r * 0.11f, paint)

        // Expressive Ocean-Blue Anime Eyes
        val eyeY = cy - r * 0.04f
        val eyeH = r * 0.11f * blink
        paint.color = Color.parseColor("#1D3557")
        canvas.drawOval(cx - r * 0.27f, eyeY - eyeH, cx - r * 0.10f, eyeY + eyeH, paint)
        canvas.drawOval(cx + r * 0.10f, eyeY - eyeH, cx + r * 0.27f, eyeY + eyeH, paint)

        if (blink > 0.4f) {
            paint.color = Color.parseColor("#4CC9F0")
            canvas.drawCircle(cx - r * 0.185f, eyeY + eyeH * 0.15f, r * 0.055f, paint)
            canvas.drawCircle(cx + r * 0.185f, eyeY + eyeH * 0.15f, r * 0.055f, paint)
            // Eye Sparkle
            paint.color = Color.WHITE
            canvas.drawCircle(cx - r * 0.21f, eyeY - eyeH * 0.3f, r * 0.025f, paint)
            canvas.drawCircle(cx + r * 0.16f, eyeY - eyeH * 0.3f, r * 0.025f, paint)
        }

        // Eyebrows (change with Roothi / Jealous vs Happy)
        paint.color = Color.parseColor("#9BA8C7")
        paint.strokeWidth = 4.5f
        if (currentMood == "Roothi" || currentMood == "Jealous") {
            canvas.drawLine(cx - r * 0.28f, eyeY - r * 0.18f, cx - r * 0.10f, eyeY - r * 0.13f, paint)
            canvas.drawLine(cx + r * 0.10f, eyeY - r * 0.13f, cx + r * 0.28f, eyeY - r * 0.18f, paint)
        } else {
            canvas.drawLine(cx - r * 0.27f, eyeY - r * 0.15f, cx - r * 0.10f, eyeY - r * 0.17f, paint)
            canvas.drawLine(cx + r * 0.10f, eyeY - r * 0.17f, cx + r * 0.27f, eyeY - r * 0.15f, paint)
        }

        // Mouth (Lip-Sync when speaking + Mood expressions)
        val mouthY = cy + r * 0.19f
        if (isSpeaking) {
            val openH = (sin(phase * 2.2f) * 0.5f + 0.5f) * r * 0.075f + 4f
            paint.color = Color.parseColor("#E63946")
            canvas.drawOval(cx - r * 0.07f, mouthY - openH, cx + r * 0.07f, mouthY + openH, paint)
        } else if (currentMood == "Roothi" || currentMood == "Jealous") {
            paint.color = Color.parseColor("#D64550")
            canvas.drawCircle(cx, mouthY + 3f, r * 0.03f, paint) // cute pout
        } else {
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#D64550")
            paint.strokeWidth = 4.5f
            val smile = RectF(cx - r * 0.08f, mouthY - r * 0.04f, cx + r * 0.08f, mouthY + r * 0.05f)
            canvas.drawArc(smile, 10f, 160f, false, paint)
            paint.style = Paint.Style.FILL
        }

        // Front Silver-White Bangs + Signature Alya Hair Ribbon
        paint.color = Color.parseColor("#F1F5FF")
        val bangs = Path().apply {
            moveTo(cx - r * 0.48f, cy - r * 0.05f)
            quadTo(cx - r * 0.35f, cy - r * 0.56f, cx, cy - r * 0.52f)
            quadTo(cx + r * 0.35f, cy - r * 0.56f, cx + r * 0.48f, cy - r * 0.05f)
            lineTo(cx + r * 0.26f, cy - r * 0.22f)
            lineTo(cx + r * 0.10f, cy - r * 0.10f)
            lineTo(cx, cy - r * 0.24f)
            lineTo(cx - r * 0.12f, cy - r * 0.09f)
            lineTo(cx - r * 0.28f, cy - r * 0.22f)
            close()
        }
        canvas.drawPath(bangs, paint)

        // Alya's Signature Dark-Blue/Gold Hair Ribbon on Left Side
        paint.color = Color.parseColor("#1D3557")
        canvas.drawCircle(cx - r * 0.36f, cy - r * 0.30f, r * 0.07f, paint)
        paint.color = Color.parseColor("#FFB703")
        canvas.drawCircle(cx - r * 0.36f, cy - r * 0.30f, r * 0.025f, paint)
    }
}
