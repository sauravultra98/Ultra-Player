package com.sauravultra.ultramx.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.theme.ClearLensCardDrawable

/** Shared building blocks for the Clear Lens screens. */
internal object ClearLensKit {
    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    val INK = Color.parseColor("#10203F")
    val COVER_BASE = Color.parseColor("#1B2130")

    fun px(context: Context, dp: Float) = (dp * context.resources.displayMetrics.density).toInt()

    fun rounded(radius: Float, color: Int) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(color)
    }

    fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun label(context: Context, sizeSp: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(context).apply {
        textSize = sizeSp
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    fun thumb(context: Context, radiusDp: Float) = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        val r = radiusDp * resources.displayMetrics.density
        background = rounded(r, Color.parseColor("#232938"))
        clipToOutline = r > 0f
    }

    /** Keeps a card as one finished picture, so scrolling moves it instead of drawing all its glass again. */
    fun keepDrawn(card: View) = card.setLayerType(View.LAYER_TYPE_HARDWARE, null)

    fun menuIcon(context: Context, color: Int, padDp: Float) = ImageView(context).apply {
        setImageResource(R.drawable.ic_more)
        setColorFilter(color)
        contentDescription = "More options"
        val p = px(context, padDp)
        setPadding(p, p, p, p)
    }

    /** One tap opens the menu; three quick taps collapse or expand the card. */
    fun menuTaps(view: View, onMenu: () -> Unit, onCollapse: () -> Unit) {
        (view.getTag(R.id.btnMore) as? Runnable)?.let { view.removeCallbacks(it) }
        var taps = 0
        var last = 0L
        val open = Runnable {
            if (taps == 1) onMenu()
            taps = 0
        }
        view.setTag(R.id.btnMore, open)
        view.setOnClickListener {
            val now = SystemClock.uptimeMillis()
            taps = if (now - last < 450L) taps + 1 else 1
            last = now
            view.removeCallbacks(open)
            if (taps >= 3) {
                taps = 0
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onCollapse()
            } else {
                view.postDelayed(open, 340L)
            }
        }
    }

    fun panel(context: Context, dark: Boolean, radiusDp: Float = 26f) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val d = resources.displayMetrics.density
        background = ClearLensCardDrawable(radiusDp * d, d, dark)
        clipToOutline = false
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = px(context, 14f) }
    }

    /** Settings row: round coloured icon, title, current value and a chevron. */
    fun settingRow(context: Context, iconRes: Int, tileColor: Int, title: String, value: String, open: Boolean, textColor: Int, subColor: Int): LinearLayout {
        fun dp(v: Float) = px(context, v)
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(58f)
            setPadding(dp(14f), 0, dp(14f), 0)
            val tile = FrameLayout(context).apply {
                background = oval(tileColor)
                addView(ImageView(context).apply {
                    setImageResource(iconRes)
                    setColorFilter(Color.WHITE)
                }, FrameLayout.LayoutParams(dp(19f), dp(19f), Gravity.CENTER))
            }
            addView(tile, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(12f) })
            addView(label(context, 15f, textColor).apply { text = title }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label(context, 13f, subColor).apply { text = value }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8f) })
            addView(label(context, 19f, subColor).apply {
                text = "›"
                tag = "chevron"
                gravity = Gravity.CENTER
                rotation = if (open) 90f else 0f
            }, LinearLayout.LayoutParams(dp(20f), dp(24f)).apply { marginStart = dp(4f) })
        }
    }

    /** Equal-width options in one pill; the chosen one is solid. */
    fun segmented(context: Context, items: List<Triple<String, Boolean, () -> Unit>>, dark: Boolean): LinearLayout {
        fun dp(v: Float) = px(context, v)
        return LinearLayout(context).apply {
            background = rounded(999f, if (dark) Color.argb(70, 0, 0, 0) else Color.argb(26, 15, 23, 42))
            setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
            items.forEach { (text, on, pick) ->
                val fill = if (dark) Color.WHITE else INK
                val offText = if (dark) Color.argb(205, 255, 255, 255) else Color.argb(205, 15, 23, 42)
                addView(label(context, 13f, if (on) (if (dark) INK else Color.WHITE) else offText, bold = on).apply {
                    this.text = text
                    gravity = Gravity.CENTER
                    if (on) background = rounded(999f, fill)
                    setOnClickListener { if (!on) pick() }
                }, LinearLayout.LayoutParams(0, dp(36f), 1f))
            }
        }
    }

    /** The accent-coloured play button core, sitting inside a ring of [glass]. */
    fun accentPlay(glass: Drawable, accent: Int, ringPx: Int): Drawable = LayerDrawable(
        arrayOf(glass, GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ColorUtils.blendARGB(accent, Color.WHITE, 0.20f), accent, ColorUtils.blendARGB(accent, Color.BLACK, 0.14f))
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(1, Color.argb(95, 255, 255, 255))
        })
    ).apply { setLayerInset(1, ringPx, ringPx, ringPx, ringPx) }

    private val VIDEO_EXT = Regex("(?i)\\.(mkv|mp4|avi|mov|webm|m4v|ts|flv|wmv|3gp|mpg|mpeg)$")
    private val YOUTUBE_ID = Regex("\\s*\\[[A-Za-z0-9_-]{11}]\\s*$")
    private val EPISODE = Regex("(?i)^(.+?)[ ._-]*\\b(S\\d{1,2})[ ._-]*(E\\d{1,3})\\b.*$")
    private val RELEASE = Regex("(?i)\\b(x26[45]|h\\.?26[45]|hevc|web[-. ]?dl|web[-. ]?rip|blu[-. ]?ray|b[rd]rip|hdrip|dvdrip|hdtv)\\b")
    private val QUALITY_ON = Regex("(?i)[ ._\\[(-]+(\\d{3,4}p|4k|x26[45]|h\\.?26[45]|hevc|web[-. ]?dl|web[-. ]?rip|blu[-. ]?ray|b[rd]rip|hdrip|dvdrip|hdtv)\\b.*$")

    /** Shortens release-style file names for display, e.g. "Dark.S02E08.1080p.WEB-DL" to "Dark · S02E08". */
    fun cleanTitle(raw: String): String {
        val name = raw.replace(VIDEO_EXT, "").replace(YOUTUBE_ID, "").trim()
        fun spaced(s: String) = s.replace(Regex("[._]+"), " ").replace(Regex("\\s+"), " ").trim(' ', '-', '[', '(')
        val episode = EPISODE.find(name)
        val clean = when {
            episode != null -> spaced(episode.groupValues[1]) + " · " +
                episode.groupValues[2].uppercase() + episode.groupValues[3].uppercase()
            RELEASE.containsMatchIn(name) -> spaced(name.replace(QUALITY_ON, ""))
            ' ' !in name && name.count { it == '.' } >= 2 -> spaced(name)
            else -> name
        }
        return clean.takeIf { it.length >= 2 } ?: raw
    }
}

/** Fades a cover image into [tint] at the bottom and draws the bright glass edge around the card. */
internal class CoverFadeDrawable(
    private val tint: Int,
    private val radius: Float,
    private val density: Float,
    private val edge: Float,
    private val from: Float = 0.30f,
    private val to: Float = 0.86f
) : Drawable() {
    private val fade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    override fun onBoundsChange(bounds: Rect) {
        val t = bounds.top.toFloat()
        val b = bounds.bottom.toFloat()
        val clear = tint and 0x00FFFFFF
        fade.shader = LinearGradient(
            0f, t, 0f, b,
            intArrayOf(clear, clear, clear or (0xB8 shl 24), tint, tint),
            floatArrayOf(0f, from, from + (to - from) * 0.66f, to, 1f), Shader.TileMode.CLAMP
        )
        rim.strokeWidth = 1.2f * density
        rim.shader = LinearGradient(
            0f, t, 0f, b,
            intArrayOf(white(150), white(38), white(66)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun white(alpha: Int) = Color.argb((alpha * edge).toInt().coerceIn(0, 255), 255, 255, 255)

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        canvas.drawRect(rect, fade)
        val half = rim.strokeWidth / 2f
        rect.inset(half, half)
        canvas.drawRoundRect(rect, radius - half, radius - half, rim)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Slim rounded watch-progress line. */
internal class ThinProgress(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fraction = 0f
    private var color = Color.WHITE

    fun set(value: Float, barColor: Int) {
        fraction = value.coerceIn(0f, 1f)
        color = barColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        paint.color = Color.argb(84, 255, 255, 255)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2f, h / 2f, paint)
        if (fraction <= 0f) return
        paint.color = color
        canvas.drawRoundRect(0f, 0f, (width * fraction).coerceAtLeast(h), h, h / 2f, h / 2f, paint)
    }
}
