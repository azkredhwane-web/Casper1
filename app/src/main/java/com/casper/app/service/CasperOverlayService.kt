package com.casper.app.service

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.casper.app.MainActivity

class CasperOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var icon: TextView? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        icon = TextView(this).apply {
            text = "C"
            textSize = 19f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#087BAF"))
            gravity = Gravity.CENTER
            elevation = 12f
            setPadding(28, 18, 28, 18)
            setOnClickListener {
                startActivity(
                    Intent(this@CasperOverlayService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                )
            }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 180
        }
        windowManager?.addView(icon, params)
    }

    override fun onDestroy() {
        icon?.let { windowManager?.removeView(it) }
        icon = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
