package com.ansh.alya

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat

class FloatingOrbService : Service() {

    companion object {
        private var instance: FloatingOrbService? = null
        fun setRainbowBorderActive(ctx: Context, active: Boolean) {
            instance?.toggleRainbowEdge(active)
        }
    }

    private lateinit var windowManager: WindowManager
    private var orbView: View? = null
    private var rainbowBorderView: RainbowEdgeView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        if (Settings.canDrawOverlays(this)) {
            setupRainbowEdgeOverlay()
            setupFloatingOrb()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "alya_live_service"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "Alya AI Active", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Alya AI Active hai, Ansh")
            .setContentText("Screen awareness & voice assistant ready")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(101, notif)
    }

    private fun setupRainbowEdgeOverlay() {
        rainbowBorderView = RainbowEdgeView(this).apply { visibility = View.GONE }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(rainbowBorderView, params)
    }

    fun toggleRainbowEdge(show: Boolean) {
        rainbowBorderView?.post {
            rainbowBorderView?.visibility = if (show) View.VISIBLE else View.GONE
        }
    }

    private fun setupFloatingOrb() {
        val sizePx = (54 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this)
        val badge = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val r = width / 2f
                p.shader = SweepGradient(
                    r, r,
                    intArrayOf(Color.parseColor("#FF6FD8"), Color.parseColor("#3813C2"), Color.parseColor("#00F5D4"), Color.parseColor("#FF6FD8")),
                    null
                )
                canvas.drawCircle(r, r, r, p)
                p.shader = null
                p.color = Color.parseColor("#14192D")
                canvas.drawCircle(r, r, r - 8f, p)
                p.color = Color.WHITE
                p.textSize = r * 0.85f
                p.textAlign = Paint.Align.CENTER
                p.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText("A", r, r + (p.textSize * 0.33f), p)
            }
        }
        container.addView(badge, FrameLayout.LayoutParams(sizePx, sizePx))

        val params = WindowManager.LayoutParams(
            sizePx, sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 340
        }

        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        container.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = ev.rawX; touchY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX - (ev.rawX - touchX).toInt()
                    params.y = initY + (ev.rawY - touchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(ev.rawX - touchX) < 12 && kotlin.math.abs(ev.rawY - touchY) < 12) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra("TRIGGER_LISTEN", true)
                        }
                        startActivity(openIntent)
                    }
                    true
                }
                else -> false
            }
        }

        orbView = container
        windowManager.addView(container, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        orbView?.let { runCatching { windowManager.removeView(it) } }
        rainbowBorderView?.let { runCatching { windowManager.removeView(it) } }
        instance = null
    }

    class RainbowEdgeView(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 22f
        }
        private var angle = 0f

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            angle = (angle + 6f) % 360f
            val matrix = Matrix().apply { postRotate(angle, w / 2f, h / 2f) }
            val shader = SweepGradient(
                w / 2f, h / 2f,
                intArrayOf(
                    Color.parseColor("#FF0080"),
                    Color.parseColor("#7928CA"),
                    Color.parseColor("#00DFD8"),
                    Color.parseColor("#FF4D4D"),
                    Color.parseColor("#FF0080")
                ),
                null
            ).apply { setLocalMatrix(matrix) }
            paint.shader = shader
            canvas.drawRoundRect(RectF(8f, 8f, w - 8f, h - 8f), 48f, 48f, paint)
            if (visibility == VISIBLE) postInvalidateDelayed(30L)
        }
    }
}
