package com.ropa.cleanfotos

import kotlin.math.abs

internal const val SWIPE_FRACTION = 0.26f

internal fun swipeChoice(dx: Float, dy: Float, width: Int): Choice? = when {
    width <= 0 || abs(dx) < width * SWIPE_FRACTION -> null
    abs(dx) < abs(dy) * 1.25f -> null
    dx < 0 -> Choice.MARK
    else -> Choice.KEEP
}
