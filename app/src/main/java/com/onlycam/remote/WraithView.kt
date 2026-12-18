package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

/**
 * A ringwraith: a black cloak with a pointed hood and no face. Cold light
 * falls on it from the top left. When [awake] is true, which shows that the
 * camera phone has a connection, embers burn inside the hood. Without a
 * connection the hood is empty and the cloak is darker.
 *
 * When [burning] is true, which shows that the phone records, the eyes and
 * the light on the cloak are brighter. The card around the wraith has the fire.
 */
class WraithView(
    context: Context,
    private val awake: Boolean,
    private val burning: Boolean = false,
) : View(context) {

    private val cloakPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val foldDarkPaint = stroke(FOLD_DARK)
    private val foldLightPaint = stroke(if (awake) FOLD_LIGHT else FOLD_LIGHT_ASLEEP)
    private val rimPaint = stroke(Color.WHITE)
    private val liningPaint = stroke(Color.WHITE)
    private val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EYE }

    private val cloak = Path()
    private val rim = Path()
    private val opening = Path()
    private val foldsDark = Path()
    private val foldsLight = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val x = w.toFloat()
        val y = h.toFloat()

        // Outline: left shoulder, hood with a bent tip, right shoulder, torn hem.
        cloak.rewind()
        cloak.moveTo(0.02f * x, 0.94f * y)
        cloak.cubicTo(0.04f * x, 0.74f * y, 0.12f * x, 0.62f * y, 0.27f * x, 0.57f * y)
        cloak.cubicTo(0.2f * x, 0.4f * y, 0.3f * x, 0.14f * y, 0.54f * x, 0.01f * y)
        cloak.cubicTo(0.6f * x, 0.1f * y, 0.8f * x, 0.36f * y, 0.73f * x, 0.57f * y)
        cloak.cubicTo(0.88f * x, 0.62f * y, 0.96f * x, 0.74f * y, 0.98f * x, 0.94f * y)
        val hem = floatArrayOf(
            0.9f, 0.9f, 0.84f, 1f, 0.74f, 0.91f, 0.66f, 0.99f, 0.56f, 0.92f,
            0.47f, 1f, 0.38f, 0.91f, 0.28f, 0.99f, 0.19f, 0.9f, 0.1f, 0.99f,
        )
        for (i in hem.indices step 2) cloak.lineTo(hem[i] * x, hem[i + 1] * y)
        cloak.close()

        // The edge that the light touches: left shoulder and left side of the hood.
        rim.rewind()
        rim.moveTo(0.05f * x, 0.8f * y)
        rim.cubicTo(0.08f * x, 0.7f * y, 0.14f * x, 0.62f * y, 0.27f * x, 0.57f * y)
        rim.cubicTo(0.2f * x, 0.4f * y, 0.3f * x, 0.14f * y, 0.54f * x, 0.01f * y)

        // The opening of the hood, narrow at the top and round at the chin.
        opening.rewind()
        opening.moveTo(0.5f * x, 0.17f * y)
        opening.cubicTo(0.33f * x, 0.26f * y, 0.31f * x, 0.5f * y, 0.42f * x, 0.62f * y)
        opening.quadTo(0.5f * x, 0.67f * y, 0.58f * x, 0.62f * y)
        opening.cubicTo(0.69f * x, 0.5f * y, 0.67f * x, 0.26f * y, 0.5f * x, 0.17f * y)
        opening.close()

        // Folds of the cloth that hang from the shoulders and the chin.
        foldsDark.rewind()
        fold(foldsDark, x, y, 0.3f, 0.62f, 0.24f, 0.8f, 0.27f, 0.97f)
        fold(foldsDark, x, y, 0.5f, 0.68f, 0.47f, 0.84f, 0.5f, 0.98f)
        fold(foldsDark, x, y, 0.68f, 0.62f, 0.76f, 0.8f, 0.72f, 0.95f)
        foldsLight.rewind()
        fold(foldsLight, x, y, 0.2f, 0.64f, 0.13f, 0.8f, 0.16f, 0.94f)
        fold(foldsLight, x, y, 0.42f, 0.67f, 0.37f, 0.82f, 0.4f, 0.95f)
        fold(foldsLight, x, y, 0.6f, 0.66f, 0.63f, 0.82f, 0.6f, 0.96f)

        cloakPaint.shader = LinearGradient(
            0.1f * x, 0f, x, 0.7f * y,
            if (awake) CLOAK_LIT else CLOAK_LIT_ASLEEP, CLOAK_DARK,
            Shader.TileMode.CLAMP,
        )
        // The cloak fades to black at the hem.
        shadePaint.shader = LinearGradient(
            0f, 0.55f * y, 0f, y, Color.TRANSPARENT, HEM_SHADE, Shader.TileMode.CLAMP,
        )
        rimPaint.strokeWidth = x * 0.022f
        rimPaint.shader = LinearGradient(
            0f, 0.8f * y, 0.54f * x, 0f,
            intArrayOf(Color.TRANSPARENT, if (awake) RIM else RIM_ASLEEP, Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        // The inner edge of the hood takes light on the right side.
        liningPaint.strokeWidth = x * 0.035f
        liningPaint.shader = LinearGradient(
            0.3f * x, 0f, 0.7f * x, 0f, LINING_DARK, LINING_LIT, Shader.TileMode.CLAMP,
        )
        foldDarkPaint.strokeWidth = x * 0.025f
        foldLightPaint.strokeWidth = x * 0.012f
        glowPaint.shader = RadialGradient(
            0.5f * x, 0.47f * y, 0.24f * x, GLOW, Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        eyePaint.setShadowLayer(x * (if (burning) 0.12f else 0.06f), 0f, 0f, EYE_GLOW)
        if (burning) {
            eyePaint.color = EYE_BURNING
            glowPaint.shader = RadialGradient(
                0.5f * x, 0.47f * y, 0.3f * x, GLOW_BURNING, Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            rimPaint.shader = LinearGradient(
                0f, 0.8f * y, 0.54f * x, 0f,
                intArrayOf(Color.TRANSPARENT, RIM_BURNING, Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val x = width.toFloat()
        val y = height.toFloat()
        canvas.drawPath(cloak, cloakPaint)
        canvas.drawPath(foldsDark, foldDarkPaint)
        canvas.drawPath(foldsLight, foldLightPaint)
        canvas.drawPath(cloak, shadePaint)
        canvas.drawPath(rim, rimPaint)
        canvas.drawPath(opening, liningPaint)
        canvas.drawPath(opening, voidPaint)
        if (!awake) return
        canvas.drawPath(opening, glowPaint)
        // Two narrow eyes that slant down to the middle.
        eye(canvas, 0.435f * x, 0.46f * y, x, 18f)
        eye(canvas, 0.565f * x, 0.46f * y, x, -18f)
    }

    private fun eye(canvas: Canvas, cx: Float, cy: Float, x: Float, angle: Float) {
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawOval(cx - 0.042f * x, cy - 0.013f * x, cx + 0.042f * x, cy + 0.013f * x, eyePaint)
        canvas.restore()
    }

    private fun fold(
        path: Path, x: Float, y: Float,
        x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float,
    ) {
        path.moveTo(x0 * x, y0 * y)
        path.quadTo(x1 * x, y1 * y, x2 * x, y2 * y)
    }

    private fun stroke(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        this.color = color
    }

    private companion object {
        val CLOAK_LIT = Color.rgb(0x3A, 0x3C, 0x48)
        val CLOAK_LIT_ASLEEP = Color.rgb(0x24, 0x24, 0x2A)
        val CLOAK_DARK = Color.rgb(0x07, 0x07, 0x0A)
        val HEM_SHADE = Color.argb(200, 0, 0, 0)
        val FOLD_DARK = Color.argb(150, 0, 0, 0)
        val FOLD_LIGHT = Color.argb(70, 0x9A, 0xA4, 0xC0)
        val FOLD_LIGHT_ASLEEP = Color.argb(30, 0x9A, 0xA4, 0xC0)
        val RIM = Color.argb(220, 0xA8, 0xB4, 0xD0)
        val RIM_ASLEEP = Color.argb(90, 0xA8, 0xB4, 0xD0)
        val LINING_DARK = Color.rgb(0x0C, 0x0C, 0x10)
        val LINING_LIT = Color.rgb(0x34, 0x36, 0x42)
        val GLOW = Color.argb(110, 0xFF, 0x48, 0x10)
        val EYE = Color.rgb(0xFF, 0xB0, 0x50)
        val EYE_GLOW = Color.rgb(0xFF, 0x40, 0x08)
        val EYE_BURNING = Color.rgb(0xFF, 0xE0, 0x90)
        val GLOW_BURNING = Color.argb(210, 0xFF, 0x58, 0x10)
        val RIM_BURNING = Color.argb(230, 0xFF, 0x8A, 0x30)
    }
}
