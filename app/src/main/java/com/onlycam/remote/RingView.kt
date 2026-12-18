package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.min
import kotlin.random.Random

/**
 * A round gold ring with the ring verse cut into it. The letters are dark when
 * stopped. While it records, the letters turn around the ring and glow like fire.
 */
class RingView(context: Context, private val strokePx: Float) : View(context) {

    var recording = false
        set(value) {
            if (field == value) return
            field = value
            lastFrame = 0L
            invalidate()
        }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
    }
    private val bevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
    }
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val scratchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx * 0.02f
        strokeCap = Paint.Cap.ROUND
    }
    private val lightScratches = Path()
    private val darkScratches = Path()
    private var glintRadius = 0f
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.ringbearer)
        textSize = strokePx * 0.56f
    }
    private val circle = Path()

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    /** 0 is stopped, 1 is full speed. It follows [recording] with a short fade. */
    private var heat = 0f
    private var angle = 0f
    private var lastFrame = 0L

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cx = w / 2f
        cy = h / 2f
        radius = min(w, h) / 2f - strokePx / 2f
        ringPaint.shader = SweepGradient(cx, cy, GOLD, GOLD_STOPS)

        // Dark edges and a bright line across the band give it a round profile.
        val outer = radius + strokePx / 2f
        val inner = (radius - strokePx / 2f) / outer
        val band = strokePx / outer
        bevelPaint.shader = RadialGradient(
            cx, cy, outer,
            intArrayOf(EDGE, EDGE, Color.TRANSPARENT, SHINE, Color.TRANSPARENT, EDGE),
            floatArrayOf(0f, inner, inner + band * 0.18f, inner + band * 0.3f, inner + band * 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )

        // Two thin white reflections, one for each light in GOLD.
        glintPaint.strokeWidth = strokePx * 0.09f
        glintPaint.shader = SweepGradient(cx, cy, GLINT, GLINT_STOPS)
        glintRadius = radius - strokePx * 0.2f

        // Fine scratches along the band. The seed is fixed, so the ring keeps its marks.
        val random = Random(7)
        lightScratches.rewind()
        darkScratches.rewind()
        repeat(SCRATCHES) { index ->
            val r = radius + strokePx * (random.nextFloat() - 0.5f) * 0.86f
            val box = RectF(cx - r, cy - r, cx + r, cy + r)
            val path = if (index % 2 == 0) lightScratches else darkScratches
            path.addArc(box, random.nextFloat() * 360f, 2f + random.nextFloat() * 22f)
        }
        circle.rewind()
        circle.addCircle(cx, cy, radius, Path.Direction.CW)

        // Spread the letters so that the verse closes the circle with no gap.
        textPaint.letterSpacing = 0f
        val spare = (2 * PI * radius).toFloat() - textPaint.measureText(VERSE)
        textPaint.letterSpacing = spare / (VERSE.length * textPaint.textSize)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else min((now - lastFrame) / 1000f, 0.1f)
        lastFrame = now
        val target = if (recording) 1f else 0f
        heat += (target - heat) * min(1f, dt * 4f)
        angle = (angle + dt * TURN_SPEED * heat) % 360f

        // The light does not move, so only the letters turn with the ring.
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius, bevelPaint)
        canvas.drawCircle(cx, cy, glintRadius, glintPaint)

        canvas.save()
        canvas.rotate(angle, cx, cy)
        scratchPaint.color = LIGHT_SCRATCH
        canvas.drawPath(lightScratches, scratchPaint)
        scratchPaint.color = DARK_SCRATCH
        canvas.drawPath(darkScratches, scratchPaint)
        val baseline = textPaint.textSize * 0.34f

        // A pale copy just below the cold letters makes them look cut into the gold.
        textPaint.clearShadowLayer()
        textPaint.color = Color.argb((150 * (1f - heat)).toInt(), 0xFF, 0xF6, 0xC8)
        canvas.drawTextOnPath(VERSE, circle, 0f, baseline + strokePx * 0.03f, textPaint)

        textPaint.color = Color.rgb(
            (0x4A + (0xFF - 0x4A) * heat).toInt(),
            (0x2E + (0x4A - 0x2E) * heat).toInt(),
            (0x00 + 0x10 * heat).toInt(),
        )
        textPaint.setShadowLayer(strokePx * 0.3f * heat, 0f, 0f, Color.argb((255 * heat).toInt(), 0xFF, 0x7A, 0x1A))
        canvas.drawTextOnPath(VERSE, circle, 0f, baseline, textPaint)
        canvas.restore()

        // Draw again only while the ring turns or changes its speed.
        if (recording || heat > 0.01f) postInvalidateOnAnimation()
    }

    private companion object {
        /** Degrees for each second at full speed. */
        const val TURN_SPEED = 40f

        const val VERSE = "Ash nazg durbatulûk · ash nazg gimbatul · " +
            "ash nazg thrakatulûk · agh burzum-ishi krimpatul · "

        // The sweep starts at 3 o'clock and goes clockwise. The light comes from
        // the top left, with a weaker reflection at the bottom right. The first
        // and last colors are the same, so the sweep has no visible seam.
        val GOLD = intArrayOf(
            Color.rgb(0xD9, 0x9A, 0x14),
            Color.rgb(0xFF, 0xD2, 0x4A),
            Color.rgb(0xC6, 0x86, 0x0A),
            Color.rgb(0x8A, 0x52, 0x00),
            Color.rgb(0xE0, 0xA2, 0x18),
            Color.rgb(0xFF, 0xE2, 0x6E),
            Color.rgb(0xF2, 0xB8, 0x2A),
            Color.rgb(0x96, 0x5C, 0x02),
            Color.rgb(0xD9, 0x9A, 0x14),
        )
        val GOLD_STOPS = floatArrayOf(0f, 0.125f, 0.22f, 0.375f, 0.5f, 0.625f, 0.72f, 0.875f, 1f)

        val GLINT = intArrayOf(
            Color.TRANSPARENT,
            Color.TRANSPARENT,
            Color.argb(120, 0xFF, 0xFF, 0xF0),
            Color.TRANSPARENT,
            Color.TRANSPARENT,
            Color.argb(230, 0xFF, 0xFF, 0xF0),
            Color.TRANSPARENT,
            Color.TRANSPARENT,
        )
        val GLINT_STOPS = floatArrayOf(0f, 0.09f, 0.125f, 0.16f, 0.56f, 0.625f, 0.69f, 1f)

        const val SCRATCHES = 110
        val LIGHT_SCRATCH = Color.argb(70, 0xFF, 0xF4, 0xC0)
        val DARK_SCRATCH = Color.argb(60, 0x50, 0x2C, 0x00)

        val EDGE = Color.argb(185, 0x4A, 0x26, 0x00)
        val SHINE = Color.argb(150, 0xFF, 0xF2, 0xB0)
    }
}
