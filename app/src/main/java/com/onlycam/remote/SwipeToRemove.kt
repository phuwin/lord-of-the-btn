package com.onlycam.remote

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Lets the user push a card to the side. A push past one third of the card
 * width calls [onRemove]. The card always goes back to its place, because
 * [onRemove] asks the user first.
 *
 * A touch that does not move is a tap, and goes to the click listener of the card.
 */
class SwipeToRemove(private val onRemove: () -> Unit) : View.OnTouchListener {
    private var startX = 0f
    private var startY = 0f
    private var dragging = false

    @SuppressLint("ClickableViewAccessibility") // A tap calls performClick.
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - startX
                val dy = event.rawY - startY
                val slop = ViewConfiguration.get(view.context).scaledTouchSlop
                if (!dragging && abs(dx) > slop && abs(dx) > abs(dy)) {
                    dragging = true
                    // The list must not scroll during the push.
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    view.translationX = dx
                    view.alpha = 1f - (abs(dx) / view.width).coerceAtMost(0.7f)
                }
            }
            MotionEvent.ACTION_UP -> {
                val far = dragging && abs(view.translationX) > view.width / 3f
                val tap = !dragging
                release(view)
                if (far) onRemove() else if (tap) view.performClick()
            }
            MotionEvent.ACTION_CANCEL -> release(view)
        }
        return true
    }

    private fun release(view: View) {
        dragging = false
        view.animate().translationX(0f).alpha(1f).setDuration(180).start()
    }
}
