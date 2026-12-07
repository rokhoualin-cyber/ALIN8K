package com.alin8k.tv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView

class SplashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 25, 48)
        window.navigationBarColor = Color.rgb(9, 25, 48)

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(12, 31, 57), Color.rgb(21, 48, 78), Color.rgb(9, 25, 48))
            )
        }
        val emblem = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "ROKHOU CINEMA"
        }
        root.addView(
            emblem,
            FrameLayout.LayoutParams(dp(224), dp(224), Gravity.CENTER)
        )
        setContentView(root)

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 7_000L)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
