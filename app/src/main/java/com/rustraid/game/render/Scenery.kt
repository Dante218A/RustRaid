package com.rustraid.game.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.rustraid.game.core.Level
import com.rustraid.game.core.ROWS
import com.rustraid.game.core.TILE
import com.rustraid.game.core.Tile
import com.rustraid.game.core.WORLD_H
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private fun bitmap(w: Int, h: Int, draw: (Canvas, Paint) -> Unit): Bitmap =
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), Paint()) }

private fun Canvas.box(p: Paint, color: Long, x: Int, y: Int, w: Int, h: Int) {
    p.color = color.toInt()
    drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), p)
}

/** Задний план: слои повторяются по горизонтали через [LAYER_W] пикселей. */
object Scenery {
    const val LAYER_W = 512

    val hills = bitmap(LAYER_W, 90) { c, p ->
        for (x in 0 until LAYER_W) {
            val a = x * 2 * PI / LAYER_W
            val h = (45 + 14 * sin(a * 2) + 9 * sin(a * 5 + 1) + 4 * sin(a * 11 + 2)).toInt()
            c.box(p, 0xFF9C4858, x, 90 - h, 1, h)
            c.box(p, 0xFFC4605C, x, 90 - h, 1, 2)
        }
    }

    /** Силуэты разрушенного завода. */
    val ruins = bitmap(LAYER_W, 100) { c, p ->
        val r = Random(7)
        var x = 0
        while (x < LAYER_W - 20) {
            val w = 18 + r.nextInt(26)
            val h = 30 + r.nextInt(42)
            val width = minOf(w, LAYER_W - x)
            c.box(p, 0xFF5A2E48, x, 100 - h, width, h)
            c.box(p, 0xFF74405A, x, 100 - h, 2, h)
            // Обвалившийся верх
            for (i in 0 until width step 4) {
                val bite = r.nextInt(9)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                c.box(p, 0, x + i, 100 - h, 4, bite)
                p.xfermode = null
            }
            for (wy in 100 - h + 13 until 92 step 10) for (wx in x + 5 until x + width - 5 step 7) {
                val lit = r.nextInt(9) == 0
                c.box(p, if (lit) 0xFFF8A850 else 0xFF3E1E38, wx, wy, 3, 5)
            }
            if (r.nextInt(3) == 0) {
                c.box(p, 0xFF4C263E, x + 6, 100 - h - 22, 7, 30)
                c.box(p, 0xFF9C4858, x + 6, 100 - h - 18, 7, 3)
            }
            x += w + r.nextInt(14)
        }
    }

    fun sky(w: Int, h: Int): Bitmap = bitmap(w, h) { c, p ->
        val bands = longArrayOf(0xFF38284E, 0xFF55305A, 0xFF7C3C62, 0xFFA84C60, 0xFFD06858, 0xFFEC8C54, 0xFFF8B464)
        val horizon = h - 45
        val band = horizon / bands.size + 1
        bands.forEachIndexed { i, color ->
            c.box(p, color, 0, i * band, w, if (i == bands.lastIndex) h else band)
            // Шахматная растушёвка на границе полос
            if (i > 0) for (x in 0 until w step 2) {
                c.box(p, color, x, i * band - 1, 1, 1)
                c.box(p, color, x + 1, i * band - 2, 1, 1)
                c.box(p, color, x, i * band - 3, 1, 1)
            }
        }
        val sx = (w * 0.68f)
        val sy = horizon - 38f
        p.color = 0xFFF8C070.toInt()
        c.drawCircle(sx, sy, 24f, p)
        p.color = 0xFFFFE8A0.toInt()
        c.drawCircle(sx, sy, 20f, p)
    }

    fun terrain(level: Level): Bitmap = bitmap(level.widthPx, WORLD_H) { c, p ->
        val r = Random(3)
        for (col in 0 until level.cols) for (row in 0 until ROWS) {
            val x = col * TILE
            val y = row * TILE
            when (level.tile(col, row)) {
                Tile.EMPTY -> Unit
                Tile.GROUND -> {
                    c.box(p, 0xFF5C3A34, x, y, TILE, TILE)
                    repeat(5) {
                        val dark = r.nextBoolean()
                        c.box(p, if (dark) 0xFF452A2C else 0xFF7A4E3C, x + r.nextInt(13), y + r.nextInt(14), 3, 2)
                    }
                    if (level.tile(col, row - 1) != Tile.GROUND) {
                        c.box(p, 0xFFD8A058, x, y, TILE, 2)
                        c.box(p, 0xFFA87040, x, y + 2, TILE, 2)
                        for (i in 0 until TILE step 2) c.box(p, 0xFFA87040, x + i, y + 4, 2, r.nextInt(4))
                    }
                    if (level.tile(col - 1, row) == Tile.EMPTY) c.box(p, 0xFF33202A, x, y + 2, 2, TILE - 2)
                    if (level.tile(col + 1, row) == Tile.EMPTY) c.box(p, 0xFF33202A, x + 14, y + 2, 2, TILE - 2)
                }
                Tile.CRATE -> {
                    c.box(p, 0xFF1A1420, x, y, 16, 16)
                    c.box(p, 0xFFB07C44, x + 1, y + 1, 14, 14)
                    c.box(p, 0xFF7C5230, x + 3, y + 3, 10, 10)
                    for (i in 0 until 10) c.box(p, 0xFFB07C44, x + 3 + i, y + 3 + i, 2, 1)
                    c.box(p, 0xFFD8A868, x + 1, y + 1, 14, 1)
                }
                Tile.PLATFORM -> {
                    c.box(p, 0xFF1A1420, x, y, 16, 7)
                    c.box(p, 0xFFA8B4C0, x, y + 1, 16, 1)
                    c.box(p, 0xFF68748A, x, y + 2, 16, 3)
                    c.box(p, 0xFF343C48, x + 3, y + 3, 2, 1)
                    c.box(p, 0xFF343C48, x + 11, y + 3, 2, 1)
                    // Стойки до земли по краям
                    val edge = level.tile(col - 1, row) != Tile.PLATFORM || level.tile(col + 1, row) != Tile.PLATFORM
                    if (edge) for (below in row + 1 until ROWS) {
                        if (level.solid(col, below)) break
                        c.box(p, 0xFF343C48, x + 6, below * TILE - 9, 4, TILE)
                        c.box(p, 0xFF4E5868, x + 6, below * TILE - 9, 1, TILE)
                    }
                    if (edge) for (below in row + 1 until ROWS) if (level.solid(col, below)) {
                        c.box(p, 0xFF343C48, x + 6, below * TILE - 9, 4, 9)
                        break
                    }
                }
            }
        }
    }
}
