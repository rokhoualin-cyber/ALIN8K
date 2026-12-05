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
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {
    private val gold = Color.rgb(240, 189, 97)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 10, 18)
        window.navigationBarColor = Color.rgb(7, 10, 18)

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(5, 9, 19), Color.rgb(22, 25, 39), Color.rgb(5, 8, 16))
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }

        val emblem = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(12, 17, 29))
                setStroke(dp(3), gold)
            }
            elevation = dp(18).toFloat()
        }
        val crown = TextView(this).apply {
            text = "♛"
            textSize = 43f
            setTextColor(gold)
            gravity = Gravity.CENTER
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        emblem.addView(crown, FrameLayout.LayoutParams(-1, -1).apply {
            bottomMargin = dp(36)
        })
        val play = TextView(this).apply {
            text = "▶"
            textSize = 43f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        emblem.addView(play, FrameLayout.LayoutParams(-1, -1).apply {
            topMargin = dp(35)
        })
        content.addView(emblem, LinearLayout.LayoutParams(dp(154), dp(154)).apply {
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
