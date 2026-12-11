package com.example.safeway

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class WelcomeActivity : AppCompatActivity() {

    private var topInsetPx = 0
    private var bottomInsetPx = 0

    private val prefs by lazy { getSharedPreferences("safeway_data_v2", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = FrameLayout(this)
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            if (topInsetPx != bars.top || bottomInsetPx != bars.bottom) {
                topInsetPx = bars.top
                bottomInsetPx = bars.bottom
                renderWelcome(root)
            }
            insets
        }

        renderWelcome(root)
    }

    private fun d(v: Float) = Ui.dp(this, v)

    /** Mengikuti pilihan tema di Profil; kalau Otomatis, ikut mode gelap sistem. */
    private fun resolveDark(): Boolean = when (prefs.getString("theme_mode", "auto")) {
        "dark" -> true
        "light" -> false
        else -> (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    private fun renderWelcome(root: FrameLayout) {
        val dark = resolveDark()
        val theme = Ui.palette(dark)
        root.removeAllViews()
        root.setBackgroundColor(theme.bg)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark

        root.addView(
            Ui.AuroraBackground(this, dark),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val topPad = (topInsetPx.takeIf { it > 0 } ?: d(32f)) + d(14f)
            val botPad = (bottomInsetPx.takeIf { it > 0 } ?: d(20f)) + d(18f)
            setPadding(d(20f), topPad, d(20f), botPad)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // ---------- baris atas: lencana + tombol gelap/terang ----------
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glassChip(this@WelcomeActivity, dark, 18f, Ui.withAlpha(theme.primary, 80))
            setPadding(d(10f), d(7f), d(13f), d(7f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        badge.addView(
            Ui.iconView(this, "shield", theme.primary),
            LinearLayout.LayoutParams(d(14f), d(14f)).apply { marginEnd = d(7f) }
        )
        badge.addView(TextView(this).apply {
            text = "SMART CAMPUS SAFETY"
            textSize = 9.5f
            letterSpacing = 0.08f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primary)
        })
        topRow.addView(badge)

        topRow.addView(
            Ui.circleIconBadge(
                this,
                if (dark) "moon" else "sun",
                38,
                if (dark) theme.primarySoft else Ui.withAlpha(Color.WHITE, 220),
                theme.primary,
                0.5f
            ).apply {
                layoutParams = LinearLayout.LayoutParams(d(38f), d(38f)).apply { marginStart = d(10f) }
                setOnClickListener {
                    Fx.bounce(it)
                    prefs.edit().putString("theme_mode", if (dark) "light" else "dark").apply()
                    renderWelcome(root)
                }
            }
        )
        col.addView(topRow)

        // ---------- judul ----------
        col.addView(TextView(this).apply {
            text = "SafeWay"
            textSize = 38f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (dark) theme.primaryBright else theme.primaryDark)
            setPadding(0, d(16f), 0, 0)
        })
        // ---------- ilustrasi dalam panel kaca ----------
        val artPanel = FrameLayout(this).apply {
            background = Ui.liquidGlass(this@WelcomeActivity, dark, 28f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = d(16f)
                bottomMargin = d(16f)
            }
        }
        artPanel.addView(
            WelcomeArt(this),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        col.addView(artPanel)

        // ---------- kartu ajakan ----------
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.liquidGlass(this@WelcomeActivity, dark, 30f)
            setPadding(d(20f), d(20f), d(20f), d(20f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        card.addView(TextView(this).apply {
            text = "Smart Routes, Safer Nights"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.textPrimary)
        })
        card.addView(TextView(this).apply {
            text = "Cek skor keamanan rute, lihat titik rawan dari sesama mahasiswa, dan tanya AI sebelum berangkat."
            textSize = 13f
            setTextColor(theme.textSecondary)
            setLineSpacing(d(3f).toFloat(), 1f)
            setPadding(0, d(8f), 0, 0)
        })

        val featureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = d(16f) }
        }
        listOf(
            Triple("shield", "Skor Rute", "Aman / rawan"),
            Triple("alert", "Lapor Titik", "Bareng warga"),
            Triple("ask", "Tanya AI", "Cek foto jalan")
        ).forEachIndexed { idx, (icon, title, sub) ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = Ui.glassTile(this@WelcomeActivity, dark, 16f)
                setPadding(d(6f), d(12f), d(6f), d(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(8f)
                }
            }
            tile.addView(
                Ui.iconView(this, icon, theme.primary),
                LinearLayout.LayoutParams(d(19f), d(19f))
            )
            tile.addView(TextView(this).apply {
                text = title
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.textPrimary)
                gravity = Gravity.CENTER
                setPadding(0, d(6f), 0, 0)
            })
            tile.addView(TextView(this).apply {
                text = sub
                textSize = 9.5f
                setTextColor(theme.textMuted)
                gravity = Gravity.CENTER
            })
            featureRow.addView(tile)
        }
        card.addView(featureRow)

        val startBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.gradientPill(this@WelcomeActivity, theme.primaryBright, theme.primaryDark, 26f)
            elevation = d(6f).toFloat()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(54f)).apply {
                topMargin = d(18f)
            }
            setOnClickListener {
                startActivity(Intent(this@WelcomeActivity, MainActivity::class.java))
                finish()
            }
        }
        startBtn.addView(TextView(this).apply {
            text = "Mulai Cari Rute Aman"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        startBtn.addView(
            Ui.iconView(this, "chevron", Color.WHITE),
            LinearLayout.LayoutParams(d(15f), d(15f)).apply { marginStart = d(8f) }
        )
        card.addView(startBtn)
        col.addView(card)

        root.addView(col)
        Fx.fonts(col)
        Fx.enter(col)
    }
}