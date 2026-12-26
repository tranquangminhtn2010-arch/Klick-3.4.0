package com.buzbuz.smartautoclicker.core.processing.data.shop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF

import com.buzbuz.smartautoclicker.core.processing.R

import kotlin.math.sqrt

/** Finds the picture of the Transfers card in the bottom part of the lobby. */
internal class TransfersMatcher(context: Context) {

    /** Grey levels of the picture, at the size it has on a screen [WIDTH] x [HEIGHT]. */
    private val template: Bitmap = BitmapFactory.decodeResource(
        context.resources, R.drawable.dls_transfers, BitmapFactory.Options().apply { inScaled = false },
    )
    private val templateWidth = template.width
    private val templateHeight = template.height

    /** Template pixels minus their mean. */
    private val centered: FloatArray = template.grey().let { grey ->
        val mean = grey.average().toFloat()
        FloatArray(grey.size) { grey[it] - mean }
    }
    private val templateNorm = sqrt(centered.fold(0f) { sum, v -> sum + v * v })

    /** @return the area of the card, in fractions of the screen, or null if the picture is not on screen. */
    fun find(frame: Bitmap): RectF? {
        val screen = Bitmap.createScaledBitmap(frame, WIDTH, HEIGHT, true).grey()

        var bestScore = 0f
        var bestX = 0
        var bestY = 0
        fun test(x: Int, y: Int) {
            val score = score(screen, x, y)
            if (score > bestScore) {
                bestScore = score
                bestX = x
                bestY = y
            }
        }

        // Only the search area measured on the real screen: where the Transfers card sits in the lobby.
        val minX = (SEARCH_LEFT * WIDTH).toInt()
        val maxX = minOf(WIDTH - templateWidth, (SEARCH_RIGHT * WIDTH).toInt())
        val minY = maxOf(MIN_Y, (SEARCH_TOP * HEIGHT).toInt())
        val maxY = HEIGHT - templateHeight
        // Every other pixel first, then all the pixels around the best one.
        for (y in minY..maxY step 2) for (x in minX..maxX step 2) test(x, y)
        val coarseX = bestX
        val coarseY = bestY
        for (y in (coarseY - 2)..(coarseY + 2)) for (x in (coarseX - 2)..(coarseX + 2)) {
            if (x in minX..maxX && y in minY..maxY) test(x, y)
        }

        if (bestScore < MIN_SCORE) return null
        return RectF(
            bestX.toFloat() / WIDTH,
            bestY.toFloat() / HEIGHT,
            (bestX + templateWidth).toFloat() / WIDTH,
            (bestY + templateHeight).toFloat() / HEIGHT,
        )
    }

    /** Normalized correlation between the template and the screen at [left], [top]. 1 is a perfect match. */
    private fun score(screen: FloatArray, left: Int, top: Int): Float {
        var sum = 0f
        var squares = 0f
        var product = 0f
        for (y in 0 until templateHeight) {
            var from = (top + y) * WIDTH + left
            var at = y * templateWidth
            repeat(templateWidth) {
                val value = screen[from++]
                sum += value
                squares += value * value
                product += value * centered[at++]
            }
        }
        val variance = squares - sum * sum / centered.size
        return if (variance <= 0f) 0f else product / (sqrt(variance) * templateNorm)
    }

    private fun Bitmap.grey(): FloatArray {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return FloatArray(pixels.size) {
            val c = pixels[it]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }
    }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 270
        const val MIN_Y = 160
        const val MIN_SCORE = 0.8f
        // Vùng tìm nút TRANSFERS, đo từ vùng "transfer" trên màn LDPlayer (đơn vị: % màn hình), có đệm thêm.
        const val SEARCH_LEFT = 0.45f
        const val SEARCH_RIGHT = 0.67f
        const val SEARCH_TOP = 0.78f
    }
}
