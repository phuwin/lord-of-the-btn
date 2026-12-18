package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * An eye of fire with a slit pupil. The eye is calm when stopped. While it
 * records, the fire moves faster, the eye beats, and the pupil opens wide.
 * All shapes are drawn in code. There is no picture file.
 */
class EyeView(context: Context) : View(context) {

    var recording = false
        set(value) {
            field = value
            invalidate()
        }

    private class Fiber(
        val angle: Float,
        val phase: Float,
        val speed: Float,
        val reach: Float,
        val width: Float,
        val bright: Boolean,
    )

    private val fibers: List<Fiber> = Random(7).let { random ->
        List(FIBERS) { index ->
            Fiber(
                angle = (index + random.nextFloat()) * TURN / FIBERS,
                phase = random.nextFloat() * TURN,
                speed = 1.5f + random.nextFloat() * 3f,
                reach = 0.55f + random.nextFloat() * 0.38f,
                width = 0.012f + random.nextFloat() * 0.035f,
                bright = index % 3 != 0,
            )
        }
    }

    private val irisPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val fiberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pupil = Path()

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    /** 0 is calm, 1 is full fire. It follows [recording] with a short fade. */
    private var heat = 0f
    private var clock = 0f
    private var lastFrame = 0L

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cx = w / 2f
        cy = h / 2f
        // The margin gives room for the beat of the eye.
        radius = min(w, h) / 2f * 0.95f
        irisPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(
                Color.rgb(0xFF, 0xD9, 0x7A),
                Color.rgb(0xFF, 0x8A, 0x1F),
                Color.rgb(0xD9, 0x3A, 0x0A),
                Color.rgb(0x7A, 0x14, 0x04),
                Color.rgb(0x2A, 0x05, 0x00),
            ),
            floatArrayOf(0f, 0.3f, 0.62f, 0.88f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowPaint.shader = RadialGradient(
            cx, cy, radius * 0.9f,
            intArrayOf(
                Color.argb(235, 0xFF, 0xF0, 0xB0),
                Color.argb(120, 0xFF, 0xA8, 0x30),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else min((now - lastFrame) / 1000f, 0.1f)
        lastFrame = now
        heat += ((if (recording) 1f else 0f) - heat) * min(1f, dt * 12f)
        // The fire has its own clock, so a change of speed does not make the flames jump.
        clock += dt * (2.2f + 4.3f * heat)

        val beat = 1f + 0.035f * heat * sin(clock * 4f)
        canvas.save()
        canvas.scale(beat, beat, cx, cy)

        canvas.drawCircle(cx, cy, radius, irisPaint)
        drawFibers(canvas)

        rimPaint.strokeWidth = radius * 0.05f
        rimPaint.color = Color.argb((150 + 70 * sin(clock * 3f)).toInt(), 0xFF, 0xBE, 0x50)
        canvas.drawCircle(cx, cy, radius * 0.97f, rimPaint)

        // The calm eye is a little darker.
        dimPaint.alpha = ((1f - heat) * 60).toInt()
        canvas.drawCircle(cx, cy, radius, dimPaint)

        // The pupil looks slowly from side to side.
        val gaze = radius * 0.05f * sin(clock * 0.5f)
        val half = radius * (0.07f + 0.08f * heat + 0.012f * sin(clock * 2.3f))
        val tall = radius * 0.74f

        canvas.save()
        canvas.scale(0.32f + 0.18f * heat, 1f, cx + gaze, cy)
        canvas.drawCircle(cx + gaze, cy, radius * 0.9f, glowPaint)
        canvas.restore()

        val x = cx + gaze
        pupil.rewind()
        pupil.moveTo(x, cy - tall)
        pupil.cubicTo(x + half, cy - tall * 0.45f, x + half, cy + tall * 0.45f, x, cy + tall)
        pupil.cubicTo(x - half, cy + tall * 0.45f, x - half, cy - tall * 0.45f, x, cy - tall)
        pupil.close()
        canvas.drawPath(pupil, pupilPaint)

        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawFibers(canvas: Canvas) {
        val inner = radius * 0.14f
        for (fiber in fibers) {
            val wave = sin(clock * fiber.speed + fiber.phase)
            val angle = fiber.angle + 0.04f * sin(clock * 0.7f + fiber.phase)
            val outer = radius * min(0.96f, fiber.reach + 0.07f * wave * (0.5f + heat))
            val dx = cos(angle)
            val dy = sin(angle)
            fiberPaint.strokeWidth = radius * fiber.width
            fiberPaint.color = if (fiber.bright) {
                Color.argb((95 + 60 * wave + 40 * heat).toInt(), 0xFF, 0xD6, 0x78)
            } else {
                Color.argb(150, 0x28, 0x06, 0x00)
            }
            canvas.drawLine(cx + dx * inner, cy + dy * inner, cx + dx * outer, cy + dy * outer, fiberPaint)
        }
    }

    private companion object {
        const val FIBERS = 72
        const val TURN = 6.2831855f
    }
}
