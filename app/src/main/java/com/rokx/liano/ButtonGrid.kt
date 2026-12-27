package com.rokx.liano

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import kotlin.math.roundToInt

internal fun gridColumns(widthDp: Float, fontScale: Float, actions: Boolean): Int {
    val minimum = (if (actions) 112 else 232) * fontScale.coerceAtLeast(1f)
    val count = ((widthDp + 8) / (minimum + 8)).toInt()
    // Keep six actions balanced across two rows until all six fit.
    return when {
        actions && count >= 6 -> 6
        else -> count.coerceIn(1, 3)
    }
}

/** Equal-width buttons with enough height for the longest label. */
class ButtonGrid(context: Context, attrs: AttributeSet) : ViewGroup(context, attrs) {
    private val gap = (8 * resources.displayMetrics.density).roundToInt()
    private var columns = 1

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        columns = gridColumns(
            width / resources.displayMetrics.density,
            resources.configuration.fontScale,
            id == R.id.menuActions
        )
        val cellWidth = (width - gap * (columns - 1)) / columns
        val exactWidth = MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY)
        val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var height = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            child.measure(exactWidth, unbounded)
            height = maxOf(height, child.measuredHeight)
        }
        val exactHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        for (index in 0 until childCount) {
            getChildAt(index).measure(exactWidth, exactHeight)
        }
        val rows = (childCount + columns - 1) / columns
        setMeasuredDimension(width, resolveSize((rows * (height + gap) - gap).coerceAtLeast(0), heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            val offset = index % columns * (child.measuredWidth + gap)
            val x = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) width - offset - child.measuredWidth else offset
            val y = index / columns * (child.measuredHeight + gap)
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
        }
    }
}
