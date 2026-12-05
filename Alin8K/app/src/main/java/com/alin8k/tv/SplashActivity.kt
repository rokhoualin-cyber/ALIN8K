package com.alin8k.tv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {
    private val gold = Color.rgb(240, 189, 97)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 10, 22)
        window.navigationBarColor = Color.rgb(5, 10, 22)

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(4, 12, 28), Color.rgb(10, 27, 48), Color.rgb(3, 8, 20))
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }

        val emblem = ImageView(this).apply {
            setImageResource(com.alin8k.tv.R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = dp(18).toFloat()
        }
        content.addView(emblem, LinearLayout.LayoutParams(dp(164), dp(164)).apply {
            bottomMargin = dp(28)
        })

        content.addView(label("ROKHOU", 39f, gold, true, 0.16f))
        content.addView(label("C I N E M A", 25f, Color.WHITE, true, 0.20f).apply {
            setPadding(0, dp(2), 0, dp(8))
        })
        content.addView(label("IPTV  •  PREMIUM 4K", 12f, gold, true, 0.18f))
        content.addView(label("VOTRE MONDE DE DIVERTISSEMENT", 10f, Color.rgb(190, 194, 207), false, 0.12f).apply {
            setPadding(0, dp(20), 0, 0)
        })
        val status = label("PRÉPARATION DE VOTRE CINÉMA  •  7s", 10f, Color.rgb(218, 185, 125), true, 0.08f)
        content.addView(status.apply { setPadding(0, dp(54), 0, 0) })

        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        val isHomeLaunch = intent?.categories?.contains(Intent.CATEGORY_HOME) == true
        val launchDelay = if (isHomeLaunch) 900L else 7_000L
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, launchDelay)
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean, spacing: Float): TextView =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            letterSpacing = spacing
            typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
