package com.example.safeway

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class AppTheme(
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val navBg: Int,
    val stroke: Int,
    val primary: Int,
    val primaryDark: Int,
    val primaryBright: Int,
    val primarySoft: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val danger: Int,
    val dangerSoft: Int,
    val warning: Int,
    val isDark: Boolean
)

object Ui {

    // ===================== PALET =====================

    private val LIGHT = AppTheme(
        bg = Color.parseColor("#F2F8F4"),
        surface = Color.parseColor("#FFFFFF"),
        surfaceAlt = Color.parseColor("#EDF6F0"),
        navBg = Color.parseColor("#FFFFFF"),
        stroke = Color.parseColor("#DEEAE3"),
        primary = Color.parseColor("#1E7D54"),
        primaryDark = Color.parseColor("#12523A"),
        primaryBright = Color.parseColor("#3FB984"),
        primarySoft = Color.parseColor("#D9F2E4"),
        textPrimary = Color.parseColor("#0E2318"),
        textSecondary = Color.parseColor("#4B6659"),
        textMuted = Color.parseColor("#88A397"),
        danger = Color.parseColor("#D7483B"),
        dangerSoft = Color.parseColor("#FDE9E7"),
        warning = Color.parseColor("#C47F09"),
        isDark = false
    )

    private val DARK = AppTheme(
        bg = Color.parseColor("#091410"),
        surface = Color.parseColor("#10211A"),
        surfaceAlt = Color.parseColor("#172D24"),
        navBg = Color.parseColor("#0E1D17"),
        stroke = Color.parseColor("#223A30"),
        primary = Color.parseColor("#4FC38C"),
        primaryDark = Color.parseColor("#1E7D54"),
        primaryBright = Color.parseColor("#6FE0A8"),
        primarySoft = Color.parseColor("#163327"),
        textPrimary = Color.parseColor("#E9F6EF"),
        textSecondary = Color.parseColor("#A6C2B4"),
        textMuted = Color.parseColor("#6F8C7E"),
        danger = Color.parseColor("#F2675C"),
        dangerSoft = Color.parseColor("#3A1A18"),
        warning = Color.parseColor("#F0A742"),
        isDark = true
    )

    fun palette(isDark: Boolean): AppTheme = if (isDark) DARK else LIGHT

    fun dp(ctx: Context, dp: Float): Int = (dp * ctx.resources.displayMetrics.density).roundToInt()

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun blend(from: Int, to: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(from) + (Color.red(to) - Color.red(from)) * k).roundToInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * k).roundToInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * k).roundToInt()
        )
    }

    /** Hijau -> kuning -> merah sesuai skor keamanan 0..100. */
    fun scoreColor(theme: AppTheme, score: Int): Int = when {
        score >= 80 -> theme.primary
        score >= 60 -> theme.warning
        else -> theme.danger
    }

    // ===================== BENTUK DASAR =====================

    fun pill(
        fillColor: Int,
        radiusDp: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Float = 0f,
        ctx: Context
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp * ctx.resources.displayMetrics.density
        setColor(fillColor)
        if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
            setStroke(dp(ctx, strokeWidthDp), strokeColor)
        }
    }

    fun topRounded(fillColor: Int, radiusDp: Float, ctx: Context): GradientDrawable {
        val r = radiusDp * ctx.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(fillColor)
        }
    }

    fun circle(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun gradientPill(ctx: Context, from: Int, to: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(from, to)).apply {
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
        }

    fun gradientCircle(from: Int, to: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(from, to)).apply {
            shape = GradientDrawable.OVAL
        }

    // ===================== LIQUID GLASS =====================

    /**
     * Panel kaca: lapisan translusen + garis tepi terang + kilau tipis di atas.
     * Dipakai untuk semua kartu utama supaya warna latar aurora tembus halus.
     */
    fun liquidGlass(ctx: Context, dark: Boolean, radiusDp: Float = 26f): Drawable {
        val r = radiusDp * ctx.resources.displayMetrics.density
        val base = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (dark) intArrayOf(Color.argb(0xD4, 0x15, 0x29, 0x20), Color.argb(0xAE, 0x0D, 0x1C, 0x15))
            else intArrayOf(Color.argb(0xE8, 0xFF, 0xFF, 0xFF), Color.argb(0xBF, 0xEC, 0xF8, 0xF1))
        ).apply {
            cornerRadius = r
            setStroke(
                dp(ctx, 1.2f),
                if (dark) Color.argb(0x5C, 0x8F, 0xDC, 0xB6) else Color.argb(0xFF, 0xFF, 0xFF, 0xFF)
            )
        }
        val gloss = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.argb(if (dark) 0x22 else 0x66, 0xFF, 0xFF, 0xFF),
                Color.argb(0x00, 0xFF, 0xFF, 0xFF)
            )
        ).apply { cornerRadius = r }
        return LayerDrawable(arrayOf<Drawable>(base, gloss))
    }

    /** Kotak kecil di dalam kartu kaca. */
    fun glassTile(ctx: Context, dark: Boolean, radiusDp: Float = 18f, accent: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(if (dark) Color.argb(0x1F, 0xFF, 0xFF, 0xFF) else Color.argb(0xB8, 0xFF, 0xFF, 0xFF))
            setStroke(
                dp(ctx, 1f),
                accent ?: if (dark) Color.argb(0x30, 0xFF, 0xFF, 0xFF) else Color.argb(0xCC, 0xFF, 0xFF, 0xFF)
            )
        }

    /** Chip kaca kecil (filter, badge, tombol sekunder). */
    fun glassChip(ctx: Context, dark: Boolean, radiusDp: Float = 16f, accent: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(if (dark) Color.argb(0x1A, 0xFF, 0xFF, 0xFF) else Color.argb(0xCC, 0xFF, 0xFF, 0xFF))
            setStroke(dp(ctx, 1f), accent ?: if (dark) Color.argb(0x2E, 0xFF, 0xFF, 0xFF) else Color.argb(0xFF, 0xFF, 0xFF, 0xFF))
        }

    /** Kartu cuaca mengikuti tema hijau SafeWay. */
    fun weatherCard(ctx: Context, theme: AppTheme, dark: Boolean): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (dark) intArrayOf(Color.parseColor("#13291F"), Color.parseColor("#1B3A2C"))
            else intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#DFF3E7"))
        ).apply {
            cornerRadius = 22f * ctx.resources.displayMetrics.density
            setStroke(dp(ctx, 1f), theme.stroke)
        }

    // ===================== LATAR AURORA =====================

    /**
     * Latar bergerak: beberapa bola cahaya lembut yang mengambang pelan.
     * Membuat panel kaca di atasnya terlihat seperti liquid glass.
     */
    class AuroraBackground(ctx: Context, private val dark: Boolean) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private var animator: ValueAnimator? = null

        private fun blobColors(): List<Int> = if (dark) listOf(
            Color.parseColor("#1C5C40"), Color.parseColor("#124C56"), Color.parseColor("#2A5C2A")
        ) else listOf(
            Color.parseColor("#9FE3C0"), Color.parseColor("#BFEBDC"), Color.parseColor("#E6F3B8")
        )

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
                duration = 26000L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = if (dark) Color.parseColor("#091410") else Color.parseColor("#F3F9F5")
            canvas.drawRect(0f, 0f, w, h, paint)

            val colors = blobColors()
            val spots = listOf(
                Triple(0.18f, 0.12f, 0.75f),
                Triple(0.92f, 0.30f, 0.62f),
                Triple(0.50f, 0.92f, 0.85f)
            )
            spots.forEachIndexed { i, (bx, by, rr) ->
                val drift = 0.035f
                val cx = w * (bx + drift * cos(phase + i * 2.1f))
                val cy = h * (by + drift * sin(phase + i * 1.4f))
                val radius = w * rr
                if (radius <= 0f) return@forEachIndexed
                val c = colors[i % colors.size]
                paint.shader = RadialGradient(
                    cx, cy, radius,
                    intArrayOf(withAlpha(c, if (dark) 150 else 190), withAlpha(c, 0)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, radius, paint)
            }
            paint.shader = null
        }
    }

    // ===================== CINCIN SKOR =====================

    /** Cincin skor keamanan beranimasi (0..100). */
    class ScoreRing(ctx: Context, private val theme: AppTheme) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var shown = 0f
        private var target = 0f
        private var animator: ValueAnimator? = null

        fun setScore(value: Int, animate: Boolean) {
            target = value.coerceIn(0, 100).toFloat()
            animator?.cancel()
            if (!animate) {
                shown = target
                invalidate()
                return
            }
            animator = ValueAnimator.ofFloat(0f, target).apply {
                duration = 900L
                addUpdateListener {
                    shown = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val size = min(w, h)
            val strokeW = size * 0.11f
            val pad = strokeW / 2f + size * 0.02f
            rect.set((w - size) / 2f + pad, (h - size) / 2f + pad, (w + size) / 2f - pad, (h + size) / 2f - pad)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokeW
            paint.strokeCap = Paint.Cap.ROUND
            paint.shader = null

            paint.color = withAlpha(theme.textMuted, if (theme.isDark) 70 else 60)
            canvas.drawArc(rect, 135f, 270f, false, paint)

            val sweep = 270f * (shown / 100f)
            if (sweep > 0.5f) {
                val c = scoreColor(theme, shown.roundToInt())
                paint.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(blend(c, Color.WHITE, if (theme.isDark) 0.25f else 0.30f), c),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawArc(rect, 135f, sweep, false, paint)
                paint.shader = null
            }
        }
    }

    // ===================== KATEGORI LAPORAN =====================

    val reportCategories = listOf("Gelap", "Sepi", "Rawan", "Jalan Rusak")

    fun categoryIconType(category: String): String = when (category) {
        "Gelap" -> "cat_gelap"
        "Sepi" -> "cat_sepi"
        "Rawan" -> "cat_rawan"
        "Jalan Rusak" -> "cat_rusak"
        else -> "alert"
    }

    fun categoryColor(category: String, dark: Boolean): Int = Color.parseColor(
        when (category) {
            "Gelap" -> if (dark) "#F6C453" else "#B9820A"
            "Sepi" -> if (dark) "#9FA8F5" else "#5B63D6"
            "Rawan" -> if (dark) "#F2675C" else "#D7483B"
            "Jalan Rusak" -> if (dark) "#F4A261" else "#C2571A"
            else -> if (dark) "#4FC38C" else "#1E7D54"
        }
    )

    fun categoryLabel(category: String): String = when (category) {
        "Gelap" -> "Jalan gelap"
        "Sepi" -> "Area sepi"
        "Rawan" -> "Rawan kejahatan"
        "Jalan Rusak" -> "Jalan rusak"
        else -> category
    }

    fun safeHavenColor(dark: Boolean): Int = Color.parseColor(if (dark) "#5AB0E8" else "#1D6FA3")

    fun destinationColor(dark: Boolean): Int = Color.parseColor(if (dark) "#B794F4" else "#6A4C93")

    fun routeColor(selected: Boolean, dark: Boolean): Int = Color.parseColor(
        when {
            selected && dark -> "#4FC38C"
            selected -> "#1E7D54"
            dark -> "#55705F"
            else -> "#9FB7A9"
        }
    )

    // ===================== IKON =====================

    /** Ikon vektor sebagai View, ukuran bebas. */
    fun iconView(ctx: Context, type: String, tint: Int): View = VectorIconView(ctx, type, tint)

    /** Lingkaran berisi ikon (badge). */
    fun circleIconBadge(
        ctx: Context,
        type: String,
        sizeDp: Int,
        bgColor: Int,
        iconColor: Int,
        iconScale: Float = 0.52f
    ): FrameLayout {
        val sizePx = dp(ctx, sizeDp.toFloat())
        val iconPx = (sizePx * iconScale).roundToInt().coerceAtLeast(10)
        return FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = circle(bgColor)
            addView(
                VectorIconView(ctx, type, iconColor),
                FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
            )
        }
    }

    /** Kotak membulat berisi ikon (gaya kartu referensi). */
    fun squareIconBadge(
        ctx: Context,
        type: String,
        sizeDp: Int,
        bgColor: Int,
        iconColor: Int,
        radiusDp: Float = 14f,
        iconScale: Float = 0.52f
    ): FrameLayout {
        val sizePx = dp(ctx, sizeDp.toFloat())
        val iconPx = (sizePx * iconScale).roundToInt().coerceAtLeast(10)
        return FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = pill(bgColor, radiusDp, ctx = ctx)
            addView(
                VectorIconView(ctx, type, iconColor),
                FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
            )
        }
    }

    /**
     * Semua ikon digambar di sini supaya bentuknya konsisten.
     * Koordinat dinormalkan terhadap w/h, tebal garis proporsional.
     */
    internal fun drawGlyph(canvas: Canvas, type: String, w: Float, h: Float, stroke: Paint, fill: Paint): Boolean {
        if (w <= 0f || h <= 0f) return true
        val cx = w / 2f
        val cy = h / 2f
        stroke.strokeWidth = min(w, h) * 0.088f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.style = Paint.Style.STROKE
        fill.style = Paint.Style.FILL

        fun l(a: Float, b: Float, c: Float, d: Float) = canvas.drawLine(w * a, h * b, w * c, h * d, stroke)
        fun dot(x: Float, y: Float, r: Float) = canvas.drawCircle(w * x, h * y, min(w, h) * r, fill)
        fun ring(x: Float, y: Float, r: Float) = canvas.drawCircle(w * x, h * y, min(w, h) * r, stroke)
        fun box(x1: Float, y1: Float, x2: Float, y2: Float, r: Float, p: Paint) =
            canvas.drawRoundRect(RectF(w * x1, h * y1, w * x2, h * y2), min(w, h) * r, min(w, h) * r, p)
        fun poly(points: List<Pair<Float, Float>>, close: Boolean, p: Paint) {
            if (points.isEmpty()) return
            val path = Path()
            path.moveTo(w * points[0].first, h * points[0].second)
            for (i in 1 until points.size) path.lineTo(w * points[i].first, h * points[i].second)
            if (close) path.close()
            canvas.drawPath(path, p)
        }

        when (type) {

            // ---------- navigasi bawah ----------
            "home" -> {
                poly(listOf(0.10f to 0.46f, 0.50f to 0.13f, 0.90f to 0.46f), false, stroke)
                poly(listOf(0.21f to 0.40f, 0.21f to 0.88f, 0.79f to 0.88f, 0.79f to 0.40f), false, stroke)
                l(0.41f, 0.88f, 0.41f, 0.63f)
                l(0.59f, 0.88f, 0.59f, 0.63f)
                l(0.41f, 0.63f, 0.59f, 0.63f)
            }

            "map" -> {
                poly(
                    listOf(
                        0.10f to 0.24f, 0.36f to 0.13f, 0.64f to 0.26f,
                        0.90f to 0.15f, 0.90f to 0.76f, 0.64f to 0.87f,
                        0.36f to 0.74f, 0.10f to 0.85f
                    ), true, stroke
                )
                l(0.36f, 0.13f, 0.36f, 0.74f)
                l(0.64f, 0.26f, 0.64f, 0.87f)
            }

            "ask", "ai", "spark" -> {
                val p = Path()
                p.moveTo(cx, h * 0.06f)
                p.quadTo(cx + w * 0.07f, cy - h * 0.07f, w * 0.94f, cy)
                p.quadTo(cx + w * 0.07f, cy + h * 0.07f, cx, h * 0.94f)
                p.quadTo(cx - w * 0.07f, cy + h * 0.07f, w * 0.06f, cy)
                p.quadTo(cx - w * 0.07f, cy - h * 0.07f, cx, h * 0.06f)
                p.close()
                canvas.drawPath(p, fill)
            }

            "alert", "flag" -> {
                poly(listOf(0.50f to 0.12f, 0.91f to 0.84f, 0.09f to 0.84f), true, stroke)
                l(0.50f, 0.40f, 0.50f, 0.60f)
                dot(0.50f, 0.72f, 0.045f)
            }

            "user" -> {
                ring(0.50f, 0.32f, 0.175f)
                canvas.drawArc(RectF(w * 0.18f, h * 0.56f, w * 0.82f, h * 1.02f), 180f, 180f, false, stroke)
            }

            // ---------- aksi ----------
            "camera" -> {
                box(0.08f, 0.28f, 0.92f, 0.84f, 0.12f, stroke)
                ring(0.50f, 0.56f, 0.145f)
                poly(listOf(0.32f to 0.28f, 0.39f to 0.16f, 0.61f to 0.16f, 0.68f to 0.28f), false, stroke)
            }

            "send" -> poly(listOf(0.10f to 0.18f, 0.92f to 0.50f, 0.10f to 0.82f, 0.26f to 0.50f), true, fill)

            "locate" -> {
                ring(0.50f, 0.50f, 0.26f)
                dot(0.50f, 0.50f, 0.085f)
                l(0.50f, 0.06f, 0.50f, 0.20f)
                l(0.50f, 0.80f, 0.50f, 0.94f)
                l(0.06f, 0.50f, 0.20f, 0.50f)
                l(0.80f, 0.50f, 0.94f, 0.50f)
            }

            "plus" -> {
                l(0.50f, 0.16f, 0.50f, 0.84f)
                l(0.16f, 0.50f, 0.84f, 0.50f)
            }

            "close" -> {
                l(0.22f, 0.22f, 0.78f, 0.78f)
                l(0.78f, 0.22f, 0.22f, 0.78f)
            }

            "check" -> poly(listOf(0.16f to 0.52f, 0.40f to 0.76f, 0.84f to 0.26f), false, stroke)

            "back" -> poly(listOf(0.62f to 0.16f, 0.32f to 0.50f, 0.62f to 0.84f), false, stroke)

            "chevron" -> poly(listOf(0.40f to 0.16f, 0.70f to 0.50f, 0.40f to 0.84f), false, stroke)

            "share" -> {
                ring(0.76f, 0.20f, 0.12f)
                ring(0.24f, 0.50f, 0.12f)
                ring(0.76f, 0.80f, 0.12f)
                l(0.35f, 0.44f, 0.65f, 0.26f)
                l(0.35f, 0.56f, 0.65f, 0.74f)
            }

            "sos", "phone" -> {
                val p = Path()
                p.moveTo(w * 0.22f, h * 0.14f)
                p.lineTo(w * 0.38f, h * 0.14f)
                p.lineTo(w * 0.46f, h * 0.38f)
                p.lineTo(w * 0.34f, h * 0.48f)
                p.quadTo(w * 0.50f, h * 0.76f, w * 0.60f, h * 0.70f)
                p.lineTo(w * 0.70f, h * 0.58f)
                p.lineTo(w * 0.90f, h * 0.68f)
                p.lineTo(w * 0.90f, h * 0.84f)
                p.quadTo(w * 0.50f, h * 0.96f, w * 0.22f, h * 0.14f)
                p.close()
                canvas.drawPath(p, stroke)
            }

            "edit" -> {
                poly(listOf(0.14f to 0.86f, 0.18f to 0.66f, 0.68f to 0.16f, 0.86f to 0.34f, 0.36f to 0.84f), true, stroke)
                l(0.58f, 0.26f, 0.76f, 0.44f)
            }

            "trash" -> {
                l(0.12f, 0.26f, 0.88f, 0.26f)
                poly(listOf(0.22f to 0.26f, 0.28f to 0.88f, 0.72f to 0.88f, 0.78f to 0.26f), false, stroke)
                poly(listOf(0.36f to 0.26f, 0.38f to 0.12f, 0.62f to 0.12f, 0.64f to 0.26f), false, stroke)
            }

            "clock", "history" -> {
                ring(0.50f, 0.50f, 0.36f)
                l(0.50f, 0.28f, 0.50f, 0.52f)
                l(0.50f, 0.52f, 0.68f, 0.62f)
            }

            "refresh" -> {
                canvas.drawArc(RectF(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.84f), 60f, 250f, false, stroke)
                poly(listOf(0.66f to 0.08f, 0.86f to 0.26f, 0.62f to 0.34f), true, fill)
            }

            "search" -> {
                ring(0.44f, 0.44f, 0.27f)
                l(0.66f, 0.66f, 0.88f, 0.88f)
            }

            "swap" -> {
                l(0.30f, 0.18f, 0.30f, 0.80f)
                poly(listOf(0.18f to 0.68f, 0.30f to 0.86f, 0.42f to 0.68f), true, fill)
                l(0.70f, 0.82f, 0.70f, 0.20f)
                poly(listOf(0.58f to 0.32f, 0.70f to 0.14f, 0.82f to 0.32f), true, fill)
            }

            "filter" -> {
                l(0.12f, 0.26f, 0.88f, 0.26f)
                l(0.26f, 0.50f, 0.74f, 0.50f)
                l(0.40f, 0.74f, 0.60f, 0.74f)
            }

            "people" -> {
                ring(0.38f, 0.32f, 0.155f)
                canvas.drawArc(RectF(w * 0.12f, h * 0.54f, w * 0.64f, h * 0.98f), 180f, 180f, false, stroke)
                ring(0.72f, 0.36f, 0.115f)
                canvas.drawArc(RectF(w * 0.56f, h * 0.58f, w * 0.94f, h * 0.96f), 200f, 140f, false, stroke)
            }

            "star" -> {
                val pts = mutableListOf<Pair<Float, Float>>()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 0.42f else 0.18f
                    val a = Math.toRadians((-90 + i * 36).toDouble())
                    pts.add((0.5f + r * cos(a).toFloat()) to (0.5f + r * sin(a).toFloat()))
                }
                poly(pts, true, fill)
            }

            "route" -> {
                ring(0.22f, 0.76f, 0.11f)
                ring(0.78f, 0.24f, 0.11f)
                val p = Path()
                p.moveTo(w * 0.22f, h * 0.63f)
                p.cubicTo(w * 0.22f, h * 0.36f, w * 0.78f, h * 0.64f, w * 0.78f, h * 0.37f)
                canvas.drawPath(p, stroke)
            }

            // ---------- moda ----------
            "motor" -> {
                ring(0.20f, 0.70f, 0.165f)
                ring(0.80f, 0.70f, 0.165f)
                box(0.22f, 0.44f, 0.60f, 0.62f, 0.09f, fill)
                l(0.18f, 0.38f, 0.44f, 0.38f)
                l(0.80f, 0.70f, 0.66f, 0.30f)
                l(0.66f, 0.30f, 0.54f, 0.30f)
            }

            "bike" -> {
                ring(0.20f, 0.70f, 0.165f)
                ring(0.80f, 0.70f, 0.165f)
                l(0.20f, 0.70f, 0.40f, 0.42f)
                l(0.40f, 0.42f, 0.66f, 0.42f)
                l(0.66f, 0.42f, 0.50f, 0.70f)
                l(0.50f, 0.70f, 0.20f, 0.70f)
                l(0.50f, 0.70f, 0.36f, 0.30f)
                l(0.30f, 0.30f, 0.46f, 0.30f)
                l(0.80f, 0.70f, 0.64f, 0.26f)
            }

            "walk" -> {
                dot(0.54f, 0.14f, 0.095f)
                l(0.52f, 0.30f, 0.44f, 0.56f)
                l(0.44f, 0.56f, 0.60f, 0.72f)
                l(0.60f, 0.72f, 0.64f, 0.92f)
                l(0.44f, 0.56f, 0.28f, 0.90f)
                l(0.52f, 0.32f, 0.30f, 0.44f)
                l(0.52f, 0.32f, 0.72f, 0.50f)
            }

            // ---------- tujuan cepat ----------
            "keputih" -> {
                poly(listOf(0.10f to 0.46f, 0.50f to 0.13f, 0.90f to 0.46f), false, stroke)
                poly(listOf(0.21f to 0.40f, 0.21f to 0.88f, 0.79f to 0.88f, 0.79f to 0.40f), false, stroke)
            }

            "gebang" -> {
                canvas.drawArc(RectF(w * 0.16f, h * 0.14f, w * 0.84f, h * 0.72f), 180f, 180f, false, stroke)
                l(0.16f, 0.43f, 0.16f, 0.88f)
                l(0.84f, 0.43f, 0.84f, 0.88f)
                l(0.06f, 0.88f, 0.94f, 0.88f)
            }

            "mulyosari" -> {
                val p = Path()
                p.moveTo(w * 0.08f, h * 0.62f)
                p.quadTo(w * 0.25f, h * 0.48f, w * 0.42f, h * 0.62f)
                p.quadTo(w * 0.59f, h * 0.76f, w * 0.76f, h * 0.62f)
                p.quadTo(w * 0.86f, h * 0.54f, w * 0.94f, h * 0.60f)
                canvas.drawPath(p, stroke)
                val p2 = Path()
                p2.moveTo(w * 0.08f, h * 0.84f)
                p2.quadTo(w * 0.25f, h * 0.70f, w * 0.42f, h * 0.84f)
                p2.quadTo(w * 0.59f, h * 0.98f, w * 0.76f, h * 0.84f)
                p2.quadTo(w * 0.86f, h * 0.76f, w * 0.94f, h * 0.82f)
                canvas.drawPath(p2, stroke)
                ring(0.70f, 0.26f, 0.13f)
            }

            "mall" -> {
                box(0.16f, 0.34f, 0.84f, 0.88f, 0.08f, stroke)
                canvas.drawArc(RectF(w * 0.34f, h * 0.12f, w * 0.66f, h * 0.44f), 180f, 180f, false, stroke)
            }

            // ---------- cuaca ----------
            "sun" -> {
                ring(0.50f, 0.50f, 0.22f)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    val ca = cos(a).toFloat()
                    val sa = sin(a).toFloat()
                    l(0.5f + ca * 0.32f, 0.5f + sa * 0.32f, 0.5f + ca * 0.44f, 0.5f + sa * 0.44f)
                }
            }

            "moon" -> {
                val p = Path()
                p.addCircle(w * 0.56f, h * 0.48f, min(w, h) * 0.30f, Path.Direction.CW)
                p.addCircle(w * 0.72f, h * 0.34f, min(w, h) * 0.27f, Path.Direction.CCW)
                canvas.drawPath(p, fill)
            }

            "cloud" -> {
                val p = Path()
                p.addCircle(w * 0.36f, h * 0.52f, min(w, h) * 0.18f, Path.Direction.CW)
                p.addCircle(w * 0.56f, h * 0.42f, min(w, h) * 0.24f, Path.Direction.CW)
                p.addRoundRect(RectF(w * 0.24f, h * 0.52f, w * 0.80f, h * 0.70f), min(w, h) * 0.09f, min(w, h) * 0.09f, Path.Direction.CW)
                p.addCircle(w * 0.74f, h * 0.56f, min(w, h) * 0.14f, Path.Direction.CW)
                canvas.drawPath(p, fill)
            }

            "rain" -> {
                drawGlyph(canvas, "cloud", w, h, stroke, fill)
                l(0.34f, 0.76f, 0.29f, 0.92f)
                l(0.52f, 0.76f, 0.47f, 0.92f)
                l(0.70f, 0.76f, 0.65f, 0.92f)
            }

            "storm" -> {
                drawGlyph(canvas, "cloud", w, h, stroke, fill)
                poly(listOf(0.54f to 0.70f, 0.38f to 0.90f, 0.50f to 0.90f, 0.42f to 1.00f, 0.66f to 0.82f, 0.54f to 0.82f), true, fill)
            }

            "fog" -> {
                drawGlyph(canvas, "cloud", w, h, stroke, fill)
                l(0.22f, 0.82f, 0.68f, 0.82f)
                l(0.34f, 0.94f, 0.80f, 0.94f)
            }

            // ---------- kategori laporan ----------
            // Gelap = lampu mati
            "cat_gelap" -> {
                val p = Path()
                p.moveTo(w * 0.50f, h * 0.10f)
                p.cubicTo(w * 0.80f, h * 0.10f, w * 0.86f, h * 0.48f, w * 0.63f, h * 0.60f)
                p.lineTo(w * 0.63f, h * 0.70f)
                p.lineTo(w * 0.37f, h * 0.70f)
                p.lineTo(w * 0.37f, h * 0.60f)
                p.cubicTo(w * 0.14f, h * 0.48f, w * 0.20f, h * 0.10f, w * 0.50f, h * 0.10f)
                p.close()
                canvas.drawPath(p, stroke)
                l(0.40f, 0.80f, 0.60f, 0.80f)
                l(0.43f, 0.90f, 0.57f, 0.90f)
                l(0.12f, 0.12f, 0.88f, 0.88f)
            }

            // Sepi = sunyi (speaker dibisukan)
            "cat_sepi" -> {
                poly(
                    listOf(
                        0.08f to 0.38f, 0.26f to 0.38f, 0.46f to 0.18f,
                        0.46f to 0.82f, 0.26f to 0.62f, 0.08f to 0.62f
                    ), true, stroke
                )
                l(0.62f, 0.36f, 0.90f, 0.64f)
                l(0.90f, 0.36f, 0.62f, 0.64f)
            }

            // Rawan = bahaya
            "cat_rawan" -> {
                poly(listOf(0.50f to 0.10f, 0.92f to 0.86f, 0.08f to 0.86f), true, stroke)
                l(0.50f, 0.40f, 0.50f, 0.60f)
                dot(0.50f, 0.73f, 0.048f)
            }

            // Jalan Rusak = jalan retak
            "cat_rusak" -> {
                l(0.18f, 0.94f, 0.38f, 0.08f)
                l(0.82f, 0.94f, 0.62f, 0.08f)
                val crack = Path()
                crack.moveTo(w * 0.50f, h * 0.10f)
                crack.lineTo(w * 0.43f, h * 0.30f)
                crack.lineTo(w * 0.57f, h * 0.48f)
                crack.lineTo(w * 0.42f, h * 0.66f)
                crack.lineTo(w * 0.56f, h * 0.80f)
                crack.lineTo(w * 0.48f, h * 0.94f)
                canvas.drawPath(crack, stroke)
            }

            // ---------- lain-lain ----------
            "shield" -> {
                poly(
                    listOf(
                        0.50f to 0.08f, 0.86f to 0.24f, 0.86f to 0.52f,
                        0.50f to 0.92f, 0.14f to 0.52f, 0.14f to 0.24f
                    ), true, stroke
                )
                poly(listOf(0.33f to 0.50f, 0.45f to 0.62f, 0.67f to 0.38f), false, stroke)
            }

            "pin" -> {
                val p = Path()
                p.moveTo(cx, h * 0.92f)
                p.cubicTo(w * 0.12f, h * 0.58f, w * 0.16f, h * 0.10f, cx, h * 0.10f)
                p.cubicTo(w * 0.84f, h * 0.10f, w * 0.88f, h * 0.58f, cx, h * 0.92f)
                p.close()
                canvas.drawPath(p, stroke)
                dot(0.50f, 0.40f, 0.085f)
            }

            "safehouse" -> {
                poly(listOf(0.12f to 0.44f, 0.50f to 0.14f, 0.88f to 0.44f), false, stroke)
                poly(listOf(0.22f to 0.40f, 0.22f to 0.88f, 0.78f to 0.88f, 0.78f to 0.40f), false, stroke)
                l(0.50f, 0.54f, 0.50f, 0.76f)
                l(0.39f, 0.65f, 0.61f, 0.65f)
            }

            "bulb" -> {
                val p = Path()
                p.moveTo(w * 0.50f, h * 0.10f)
                p.cubicTo(w * 0.80f, h * 0.10f, w * 0.86f, h * 0.48f, w * 0.63f, h * 0.62f)
                p.lineTo(w * 0.37f, h * 0.62f)
                p.cubicTo(w * 0.14f, h * 0.48f, w * 0.20f, h * 0.10f, w * 0.50f, h * 0.10f)
                p.close()
                canvas.drawPath(p, stroke)
                l(0.40f, 0.76f, 0.60f, 0.76f)
                l(0.43f, 0.88f, 0.57f, 0.88f)
            }

            else -> return false
        }
        return true
    }

    /** Pin peta: teardrop berwarna dengan glyph putih di tengah. */
    fun markerBitmap(ctx: Context, glyph: String, color: Int, widthDp: Float = 34f): Bitmap {
        val w = dp(ctx, widthDp).coerceAtLeast(12)
        val h = (w * 1.30f).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val r = w * 0.40f
        val cy = r + w * 0.08f

        val pin = Path().apply {
            addCircle(cx, cy, r, Path.Direction.CW)
            moveTo(cx - r * 0.78f, cy + r * 0.62f)
            lineTo(cx, h - w * 0.08f)
            lineTo(cx + r * 0.78f, cy + r * 0.62f)
            close()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(60, 0, 0, 0)
        c.save()
        c.translate(0f, dp(ctx, 1.5f).toFloat())
        c.drawPath(pin, paint)
        c.restore()

        paint.color = color
        c.drawPath(pin, paint)

        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = dp(ctx, 2f).toFloat()
        paint.strokeJoin = Paint.Join.ROUND
        c.drawPath(pin, paint)

        val gs = r * 1.22f
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.FILL
        }
        c.save()
        c.translate(cx - gs / 2f, cy - gs / 2f)
        drawGlyph(c, glyph, gs, gs, sp, fp)
        c.restore()
        return bmp
    }

    /** Pin khusus titik awal (Origin Pin): Pin hijau sage yang agak besar dengan lingkaran alas bumi di bawahnya. */
    fun originPinBitmap(ctx: Context, widthDp: Float = 46f): Bitmap {
        val w = dp(ctx, widthDp).coerceAtLeast(20)
        val h = (w * 1.35f).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val cx = w / 2f
        val pinR = w * 0.38f
        val pinCy = pinR + w * 0.05f

        val greenColor = Color.parseColor("#87A980")
        val strokeColor = Color.parseColor("#6B8D64")

        // 1. Lingkaran alas bumi di bawah pin (Ground Ring)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = dp(ctx, 2.5f).toFloat()
        }
        val ringRect = RectF(cx - w * 0.42f, h - dp(ctx, 8f).toFloat(), cx + w * 0.42f, h - dp(ctx, 2f).toFloat())
        c.drawOval(ringRect, ringPaint)

        // 2. Body Pin Teardrop
        val pinPath = Path().apply {
            addCircle(cx, pinCy, pinR, Path.Direction.CW)
            moveTo(cx - pinR * 0.82f, pinCy + pinR * 0.58f)
            lineTo(cx, h - dp(ctx, 5f).toFloat())
            lineTo(cx + pinR * 0.82f, pinCy + pinR * 0.58f)
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = greenColor
            style = Paint.Style.FILL
        }
        c.drawPath(pinPath, fillPaint)

        // 3. Inner White Dot
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        c.drawCircle(cx, pinCy, pinR * 0.36f, dotPaint)

        return bmp
    }

    /** Titik lokasi pengguna. */
    fun myLocationBitmap(ctx: Context, color: Int): Bitmap {
        val s = dp(ctx, 26f).coerceAtLeast(10)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = s / 2f
        p.color = withAlpha(color, 55)
        c.drawCircle(cx, cx, cx, p)
        p.color = Color.WHITE
        c.drawCircle(cx, cx, cx * 0.58f, p)
        p.color = color
        c.drawCircle(cx, cx, cx * 0.42f, p)
        bmp.prepareToDraw()
        return bmp
    }

    // ===================== AVATAR PEREMPUAN =====================

    fun femaleAvatar(theme: AppTheme): Drawable = FemaleAvatarDrawable(
        bg = theme.primarySoft,
        hair = theme.primaryDark,
        body = theme.primary,
        face = blend(theme.primary, Color.WHITE, if (theme.isDark) 0.40f else 0.62f)
    )

    private class FemaleAvatarDrawable(
        private val bg: Int,
        private val hair: Int,
        private val body: Int,
        private val face: Int
    ) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            if (w <= 0f || h <= 0f) return

            val saved = canvas.save()
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            val cx = w / 2f
            canvas.clipPath(Path().apply { addCircle(cx, h / 2f, min(w, h) / 2f, Path.Direction.CW) })

            p.style = Paint.Style.FILL
            p.color = bg
            canvas.drawRect(0f, 0f, w, h, p)

            val r = w * 0.185f
            val cy = h * 0.40f

            p.color = hair
            canvas.drawRoundRect(
                RectF(cx - r * 1.30f, cy - r * 1.20f, cx + r * 1.30f, cy + r * 2.35f),
                r * 1.2f, r * 1.2f, p
            )

            p.color = body
            canvas.drawPath(Path().apply {
                moveTo(w * 0.10f, h * 1.02f)
                quadTo(w * 0.10f, h * 0.70f, cx, h * 0.675f)
                quadTo(w * 0.90f, h * 0.70f, w * 0.90f, h * 1.02f)
                close()
            }, p)

            p.color = face
            canvas.drawRect(cx - r * 0.38f, cy + r * 0.70f, cx + r * 0.38f, h * 0.72f, p)
            canvas.drawCircle(cx, cy, r, p)

            p.color = hair
            canvas.drawArc(
                RectF(cx - r * 1.12f, cy - r * 1.14f, cx + r * 1.12f, cy + r * 0.32f),
                180f, 180f, true, p
            )

            canvas.restoreToCount(saved)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    // ===================== BANNER CUACA (TEMA HIJAU) =====================

    /**
     * Ilustrasi cuaca kecil yang warnanya mengikuti tema hijau SafeWay,
     * bukan biru, supaya menyatu dengan kartu lain.
     */
    class WeatherBannerView(
        ctx: Context,
        private val kind: String,
        private val dark: Boolean,
        private val night: Boolean
    ) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val radiusPx = dp(ctx, 18f).toFloat()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            rect.set(0f, 0f, w, h)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                if (dark) intArrayOf(Color.parseColor("#133527"), Color.parseColor("#1F5540"))
                else intArrayOf(Color.parseColor("#E4F7EB"), Color.parseColor("#9FDFBD")),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            paint.shader = null

            val saved = canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW) })

            // bukit hijau
            paint.color = Color.parseColor(if (dark) "#235C42" else "#8FD7B0")
            canvas.drawOval(RectF(-w * 0.20f, h * 0.62f, w * 0.62f, h * 1.70f), paint)
            paint.color = Color.parseColor(if (dark) "#194634" else "#56BD8C")
            canvas.drawOval(RectF(w * 0.32f, h * 0.70f, w * 1.28f, h * 1.80f), paint)

            // matahari / bulan
            val sx = w * 0.74f
            val sy = h * 0.32f
            if (night) {
                paint.color = Color.argb(60, 255, 244, 214)
                canvas.drawCircle(sx, sy, h * 0.26f, paint)
                paint.color = Color.parseColor("#FFF1C9")
                val moon = Path()
                moon.addCircle(sx, sy, h * 0.15f, Path.Direction.CW)
                moon.addCircle(sx + h * 0.08f, sy - h * 0.07f, h * 0.135f, Path.Direction.CCW)
                canvas.drawPath(moon, paint)
            } else {
                paint.color = Color.argb(70, 255, 226, 150)
                canvas.drawCircle(sx, sy, h * 0.28f, paint)
                paint.color = Color.parseColor(if (dark) "#FFE08A" else "#FFC94D")
                canvas.drawCircle(sx, sy, h * 0.15f, paint)
            }

            // awan
            if (kind != "sun") {
                paint.color = if (dark) Color.parseColor("#9FC4B2") else Color.argb(240, 255, 255, 255)
                canvas.drawCircle(w * 0.36f, h * 0.42f, h * 0.15f, paint)
                canvas.drawCircle(w * 0.48f, h * 0.33f, h * 0.19f, paint)
                canvas.drawCircle(w * 0.60f, h * 0.43f, h * 0.14f, paint)
                canvas.drawRoundRect(
                    RectF(w * 0.30f, h * 0.42f, w * 0.64f, h * 0.56f),
                    h * 0.07f, h * 0.07f, paint
                )
            }

            // hujan / petir / kabut
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = dp(context, 2f).toFloat()
            paint.color = Color.parseColor(if (dark) "#B7E4C7" else "#2D6A4F")
            when (kind) {
                "rain" -> for (i in 0..2) {
                    val x = w * (0.36f + i * 0.09f)
                    canvas.drawLine(x, h * 0.62f, x - w * 0.02f, h * 0.78f, paint)
                }
                "storm" -> {
                    paint.style = Paint.Style.FILL
                    paint.color = Color.parseColor("#FFC94D")
                    val bolt = Path()
                    bolt.moveTo(w * 0.50f, h * 0.58f)
                    bolt.lineTo(w * 0.42f, h * 0.80f)
                    bolt.lineTo(w * 0.49f, h * 0.80f)
                    bolt.lineTo(w * 0.44f, h * 0.96f)
                    bolt.lineTo(w * 0.60f, h * 0.72f)
                    bolt.lineTo(w * 0.52f, h * 0.72f)
                    bolt.close()
                    canvas.drawPath(bolt, paint)
                }
                "fog" -> {
                    canvas.drawLine(w * 0.26f, h * 0.68f, w * 0.62f, h * 0.68f, paint)
                    canvas.drawLine(w * 0.32f, h * 0.80f, w * 0.70f, h * 0.80f, paint)
                }
            }
            paint.style = Paint.Style.FILL
            canvas.restoreToCount(saved)
        }
    }

    /** Dipertahankan untuk kompatibilitas layar lama. */
    class HeroBannerView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val radiusPx = dp(ctx, 24f).toFloat()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            bgPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.parseColor("#12523A"),
                    Color.parseColor("#1E7D54"),
                    Color.parseColor("#3FB984")
                ),
                null, Shader.TileMode.CLAMP
            )
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, bgPaint)
            bgPaint.shader = null

            val saved = canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW) })
            fun fill(c: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(c) }
            canvas.drawCircle(w * .86f, h * .17f, h * .09f, fill("#FFE8A3"))
            canvas.drawOval(RectF(-w * .25f, h * .66f, w * .65f, h * 1.5f), fill("#52B788"))
            canvas.drawOval(RectF(w * .35f, h * .58f, w * 1.3f, h * 1.5f), fill("#2D6A4F"))
            canvas.restoreToCount(saved)
        }
    }

    // ===================== VIEW IKON =====================

    private class VectorIconView(
        ctx: Context,
        private val type: String,
        private val tint: Int
    ) : View(ctx) {
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            if (!drawGlyph(canvas, type, w, h, strokePaint, fillPaint)) {
                canvas.drawCircle(w / 2f, h / 2f, min(w, h) * 0.24f, fillPaint)
            }
        }
    }
}