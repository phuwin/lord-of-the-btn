package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.widget.LinearLayout
import kotlin.math.sin
import kotlin.random.Random

/**
 * A list card that can burn. When [burning] is true, flames rise from the
 * bottom edge across the full width, behind the content of the card.
 * [seed] makes the flames of each card different. [flash] shows the flames
 * for a short time, as the answer to a tap.
 */
class FireRow(
    context: Context,
    burning: Boolean,
    private val seed: Int,
    private val cornerPx: Float,
) : LinearLayout(context) {

    private class Tongue(val x: Float, val height: Float, val width: Float, val speed: Float, val phase: Float)

    private var tongues: List<Tongue> = emptyList()
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val flame = Path()

    private var burning = burning
        set(value) {
            field = value
            invalidate()
        }
    private val steady = burning
    private val endFlash = Runnable { this.burning = steady }

    init {
        // A layout draws nothing of its own by default.
        setWillNotDraw(false)
    }

    /** Shows the flames for a short time, then goes back to the usual look. */
    fun flash() {
        removeCallbacks(endFlash)
        burning = true
        postDelayed(endFlash, FLASH_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(endFlash)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        val x = w.toFloat()
        val y = h.toFloat()
        clip.rewind()
        clip.addRoundRect(0f, 0f, x, y, cornerPx, cornerPx, Path.Direction.CW)

        // One tongue for each fifth of the card height, so the flames overlap.
        val count = (x / (y * 0.2f)).toInt().coerceAtLeast(2)
        val random = Random(seed + 1)
        tongues = List(count) { index ->
            Tongue(
                x = x * index / (count - 1),
                height = y * (0.45f + random.nextFloat() * 0.5f),
                width = y * (0.16f + random.nextFloat() * 0.1f),
                speed = 4f + random.nextFloat() * 6f,
                phase = random.nextFloat() * 6.28f,
            )
        }
        outerPaint.shader = LinearGradient(
            0f, y, 0f, 0f,
            intArrayOf(FLAME_ORANGE, FLAME_RED, Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        innerPaint.shader = LinearGradient(
            0f, y, 0f, 0.35f * y,
            intArrayOf(FLAME_YELLOW, FLAME_ORANGE, Color.TRANSPARENT),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
        // A red light on the full card, strongest at the bottom.
        emberPaint.shader = LinearGradient(0f, y, 0f, 0f, EMBER, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!burning) return
        val now = SystemClock.uptimeMillis() / 1000f
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawPaint(emberPaint)
        flames(canvas, now, 1f, outerPaint)
        flames(canvas, now + 0.4f, 0.6f, innerPaint)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun flames(canvas: Canvas, now: Float, scale: Float, paint: Paint) {
        val base = height.toFloat()
        for (tongue in tongues) {
            val flicker = 0.75f + 0.25f * sin(now * tongue.speed + tongue.phase)
            val top = base - tongue.height * scale * flicker
            val middle = (base + top) / 2
            val half = tongue.width * scale
            val sway = tongue.width * 0.5f * sin(now * tongue.speed * 0.7f + tongue.phase * 2f)
            flame.rewind()
            flame.moveTo(tongue.x - half, base)
            flame.quadTo(tongue.x - half * 1.1f, middle, tongue.x + sway, top)
            flame.quadTo(tongue.x + half * 1.1f, middle, tongue.x + half, base)
            flame.close()
            canvas.drawPath(flame, paint)
        }
    }

    private companion object {
        const val FLASH_MS = 900L
        // The flames are partly transparent, so the text on the card stays readable.
        val FLAME_YELLOW = Color.argb(150, 0xFF, 0xD8, 0x60)
        val FLAME_ORANGE = Color.argb(150, 0xFF, 0x7A, 0x1A)
        val FLAME_RED = Color.argb(130, 0xD0, 0x20, 0x08)
        val EMBER = Color.argb(110, 0xA0, 0x20, 0x08)
    }
}
