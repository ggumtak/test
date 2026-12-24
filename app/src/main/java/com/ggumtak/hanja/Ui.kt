package com.ggumtak.hanja

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.Spanned
import android.text.style.ClickableSpan
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

/** Colours for the system's light or dark mode. */
class Palette(ctx: Context) {
    val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val card = if (dark) Color.rgb(0x22, 0x22, 0x22) else Color.WHITE
    val text = if (dark) Color.rgb(0xEE, 0xEE, 0xEE) else Color.rgb(0x16, 0x16, 0x16)
    val sub = if (dark) Color.rgb(0xA8, 0xA8, 0xA8) else Color.rgb(0x66, 0x66, 0x66)
    val accent = if (dark) Color.rgb(0xF0, 0x8A, 0x70) else Color.rgb(0xB8, 0x48, 0x30)
    /** A kanji's sound part (the radical takes [accent]). */
    val sound = if (dark) Color.rgb(0x7E, 0xB6, 0xEC) else Color.rgb(0x1F, 0x63, 0xB0)
    val line = if (dark) Color.rgb(0x3A, 0x3A, 0x3A) else Color.rgb(0xE2, 0xE2, 0xE2)
    val ghostStroke = if (dark) Color.rgb(0x48, 0x48, 0x48) else Color.rgb(0xD6, 0xD3, 0xCE)
    val button = if (dark) Color.rgb(0x33, 0x33, 0x33) else Color.rgb(0xF0, 0xEE, 0xEA)
}

fun Context.dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

fun Context.label(text: CharSequence, sp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(color)
    if (bold) paint.isFakeBoldText = true
}

/** Han characters in their Japanese shapes (the system picks the Chinese or Korean ones otherwise); Hangul is unaffected. */
fun TextView.japanese() {
    textLocales = android.os.LocaleList(java.util.Locale.JAPANESE, java.util.Locale.KOREAN)
}

fun rounded(color: Int, radiusPx: Int, strokePx: Int = 0, strokeColor: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx.toFloat()
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

fun Context.rippleRounded(
    color: Int,
    radiusPx: Int,
    strokePx: Int = 0,
    strokeColor: Int = 0,
    rippleColor: Int = if ((resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) 0x33FFFFFF else 0x1F000000
): android.graphics.drawable.RippleDrawable {
    val content = rounded(color, radiusPx, strokePx, strokeColor)
    val mask = rounded(Color.BLACK, radiusPx)
    return android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(rippleColor), content, mask
    )
}

fun Context.selectableBackground(): android.graphics.drawable.Drawable? {
    val tv = TypedValue()
    theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
    return if (tv.resourceId != 0) getDrawable(tv.resourceId) else null
}

/**
 * A ScrollView never taller than [fraction] of the screen as it is now (rotation does not recreate the card); the card
 * raises it while an AI answer or the chat is open. The scroll bar is drawn over the padding, outside the text.
 */
class CappedScrollView(ctx: Context, fraction: Float) : ScrollView(ctx) {
    var fraction: Float = fraction
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    init {
        scrollBarStyle = View.SCROLLBARS_OUTSIDE_OVERLAY
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxPx = (resources.displayMetrics.heightPixels * fraction).toInt()
        val size = View.MeasureSpec.getSize(heightMeasureSpec)
        val cap = if (View.MeasureSpec.getMode(heightMeasureSpec) == View.MeasureSpec.UNSPECIFIED) maxPx else minOf(size, maxPx)
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(cap, View.MeasureSpec.AT_MOST))
    }
}

/**
 * A line of text whose ClickableSpans open on a tap, while a tap anywhere else goes on to the row it is in (a TextView
 * with a movement method would keep every tap). With a keyboard: Tab to the line, ←→ between its links, Enter opens.
 */
class LinkLine(ctx: Context) : TextView(ctx) {
    private class Link(val span: ClickableSpan, val start: Int, val end: Int)

    private var links: List<Link> = emptyList()
    /** The link under the finger, or the one chosen with the keyboard: drawn on a tinted ground. */
    private var touched: Link? = null
    private var chosen = 0
    private val shape = Path()
    private val tint = Paint().apply {
        color = if (Palette(ctx).dark) 0x33FFFFFF else 0x1F000000
    }

    val hasLinks: Boolean get() = links.isNotEmpty()

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
        super.onTextChanged(text, start, before, count)
        touched = null
        val s = text as? Spanned
        links = s?.getSpans(0, s.length, ClickableSpan::class.java).orEmpty()
            .map { Link(it, s!!.getSpanStart(it), s.getSpanEnd(it)) }.sortedBy { it.start }
    }

    /** The link at (or within a finger's slack beside) this point of its text line. */
    private fun linkAt(x: Float, y: Float): Link? {
        val l = layout ?: return null
        val line = l.getLineForVertical((y - extendedPaddingTop).toInt())
        val from = l.getLineStart(line)
        val to = l.getLineVisibleEnd(line)
        val tx = x - compoundPaddingLeft
        fun distance(k: Link): Float {
            val a = maxOf(k.start, from)
            val b = minOf(k.end, to)
            if (a >= b) return Float.MAX_VALUE
            val left = l.getPrimaryHorizontal(a)
            val right = if (b == to) l.getLineRight(line) else l.getPrimaryHorizontal(b)
            return maxOf(left - tx, tx - right, 0f)
        }
        return links.minByOrNull(::distance)?.takeIf { distance(it) <= context.dp(8f) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> touched = linkAt(event.x, event.y) ?: return false
            MotionEvent.ACTION_UP -> {
                val hit = touched
                touched = null
                if (hit != null && event.y >= 0 && event.y <= height && linkAt(event.x, event.y) === hit) hit.span.onClick(this)
            }
            MotionEvent.ACTION_CANCEL -> touched = null
            else -> return true
        }
        invalidate()
        return true
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        if (focused) chosen = if (direction == View.FOCUS_BACKWARD || direction == View.FOCUS_LEFT) links.size - 1 else 0
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val step = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> 0
            else -> return super.onKeyDown(keyCode, event)
        }
        // Past the first or last link the arrow moves on to the next part of the card.
        val link = links.getOrNull(chosen + step) ?: return super.onKeyDown(keyCode, event)
        if (step == 0) {
            if (event.repeatCount == 0) link.span.onClick(this)
        } else {
            chosen += step
            invalidate()
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val k = touched ?: if (isFocused) links.getOrNull(chosen) else null
        val l = layout
        if (k != null && l != null && k.end <= l.text.length) {
            canvas.save()
            canvas.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
            l.getSelectionPath(k.start, k.end, shape)
            canvas.drawPath(shape, tint)
            canvas.restore()
        }
        super.onDraw(canvas)
    }
}
