package com.alin8k.tv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.animation.ObjectAnimator
import android.animation.ValueAnimator

class SplashActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val launchMain = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 18, 30)
        window.navigationBarColor = Color.rgb(7, 13, 22)

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(7, 18, 30), Color.rgb(16, 27, 40), Color.rgb(7, 13, 22))
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val emblem = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Emblème ROKHOU CINEMA"
            alpha = 0f
        }
        content.addView(emblem, LinearLayout.LayoutParams(dp(142), dp(142)))

        val brand = TextView(this).apply {
            text = "ROKHOU"
            setTextColor(Color.rgb(226, 198, 137))
            textSize = 30f
            letterSpacing = 0.17f
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
            alpha = 0f
        }
        val cinema = TextView(this).apply {
            text = "C I N E M A"
            setTextColor(Color.rgb(214, 197, 164))
            textSize = 11f
            letterSpacing = 0.18f
            gravity = Gravity.CENTER
            alpha = 0f
        }
        content.addView(brand, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)
        ))
        content.addView(cinema, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)
        ))
        root.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        setContentView(root)

        content.scaleX = 0.88f
        content.scaleY = 0.88f
        content.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(1100L).setInterpolator(AccelerateDecelerateInterpolator()).start()
        listOf(emblem, brand, cinema).forEachIndexed { index, view ->
            view.animate().alpha(1f).setStartDelay((index * 260L) + 250L)
                .setDuration(900L).start()
        }
        ObjectAnimator.ofFloat(emblem, "rotation", -3f, 3f).apply {
            duration = 2600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(emblem, "alpha", 0.82f, 1f).apply {
            duration = 1800L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        mainHandler.postDelayed(launchMain, 7_000L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(launchMain)
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
