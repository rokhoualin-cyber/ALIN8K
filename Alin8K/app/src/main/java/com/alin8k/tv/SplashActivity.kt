package com.alin8k.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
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
        runCatching {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }.onFailure { error ->
            saveStartupError(error)
            showStartupError(error)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installStartupCrashDiagnostics()
        window.statusBarColor = Color.rgb(23, 10, 45)
        window.navigationBarColor = Color.rgb(11, 23, 32)

        try {
            val root = FrameLayout(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(23, 10, 45), Color.rgb(50, 22, 79), Color.rgb(11, 23, 32))
                )
            }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val emblem = ImageView(this).apply {
                // A missing or unreadable logo must never prevent the app from opening.
                runCatching { setImageResource(R.drawable.ic_launcher_foreground) }
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Emblème ROKHOU CINEMA"
                alpha = 0f
            }
            content.addView(emblem, LinearLayout.LayoutParams(dp(142), dp(142)))

            val brand = TextView(this).apply {
                text = "ROKHOU"
                setTextColor(Color.rgb(168, 240, 106))
                textSize = 30f
                letterSpacing = 0.17f
                gravity = Gravity.CENTER
                typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                alpha = 0f
            }
            val cinema = TextView(this).apply {
                text = "C I N E M A"
                setTextColor(Color.rgb(197, 164, 255))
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
        } catch (error: Throwable) {
            saveStartupError(error)
            // Minimal native fallback: keep a launch screen visible even if logo rendering fails.
            setContentView(TextView(this).apply {
                text = "ROKHOU CINEMA"
                textSize = 25f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(23, 10, 45))
            })
        }

        val previousCrash = getSharedPreferences("rokhou_crash_diagnostics", MODE_PRIVATE)
            .getString("last_crash_report", null)
        if (!previousCrash.isNullOrBlank()) {
            showPreviousCrash(previousCrash)
        } else {
            mainHandler.postDelayed(launchMain, 7_000L)
        }
    }

    private fun installStartupCrashDiagnostics() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            saveStartupError(error, thread.name)
            previous?.uncaughtException(thread, error)
                ?: android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun saveStartupError(error: Throwable, threadName: String = Thread.currentThread().name) {
        runCatching {
            val report = buildString {
                append("Thread: ").append(threadName).append('\n')
                append("Error: ").append(error.javaClass.name).append('\n')
                append(android.util.Log.getStackTraceString(error))
            }.take(12000)
            getSharedPreferences("rokhou_crash_diagnostics", MODE_PRIVATE)
                .edit().putString("last_crash_report", report).commit()
        }
    }

    private fun showPreviousCrash(report: String) {
        AlertDialog.Builder(this)
            .setTitle("ROKHOU CINEMA • Rapport de démarrage")
            .setMessage("Un plantage a été enregistré au lancement précédent. Copiez le rapport et envoyez-le pour identifier la cause.")
            .setPositiveButton("Copier le rapport") { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ROKHOU crash", report))
            }
            .setNegativeButton("Fermer", null)
            .setNeutralButton("Réessayer") { _, _ ->
                getSharedPreferences("rokhou_crash_diagnostics", MODE_PRIVATE)
                    .edit().remove("last_crash_report").apply()
                mainHandler.postDelayed(launchMain, 350L)
            }
            .setCancelable(false)
            .show()
    }

    private fun showStartupError(error: Throwable) {
        AlertDialog.Builder(this)
            .setTitle("ROKHOU CINEMA")
            .setMessage("Impossible de démarrer l'application. Le rapport d'erreur a été enregistré.")
            .setPositiveButton("Fermer", null)
            .show()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(launchMain)
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
