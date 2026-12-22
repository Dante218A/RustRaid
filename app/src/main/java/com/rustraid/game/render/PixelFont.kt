package com.rustraid.game.render

import android.graphics.Canvas
import android.graphics.Paint

/** Собственный пиксельный шрифт 5x7: по две шестнадцатеричные цифры на строку знака. */
object PixelFont {
    private const val ADVANCE = 6
    private val glyphs: Map<Char, IntArray> = mapOf(
        'А' to "0E11111F111111", 'Б' to "1F10101E11111E", 'В' to "1E11111E11111E", 'Г' to "1F101010101010",
        'Д' to "060A0A0A0A1F11", 'Е' to "1F10101E10101F", 'Ж' to "15150E040E1515", 'З' to "0E11010601110E",
        'И' to "11111315191111", 'Й' to "15111315191111", 'К' to "11121418141211", 'Л' to "07090909090911",
        'М' to "111B1515111111", 'Н' to "1111111F111111", 'О' to "0E11111111110E", 'П' to "1F111111111111",
        'Р' to "1E11111E101010", 'С' to "0E11101010110E", 'Т' to "1F040404040404", 'У' to "1111110F01110E",
        'Ф' to "040E1515150E04", 'Х' to "11110A040A1111", 'Ц' to "12121212121F01", 'Ч' to "1111110F010101",
        'Ш' to "1111151515151F", 'Щ' to "15151515151F01", 'Ъ' to "1808080E09090E", 'Ы' to "11111119151519",
        'Ь' to "1010101E11111E", 'Э' to "0E11010701110E", 'Ю' to "1215151D151512", 'Я' to "0F11110F050911",
        '0' to "0E11131519110E", '1' to "040C040404040E", '2' to "0E11010204081F", '3' to "1F02040201110E",
        '4' to "02060A121F0202", '5' to "1F101E0101110E", '6' to "0608101E11110E", '7' to "1F010204080808",
        '8' to "0E11110E11110E", '9' to "0E11110F01020C", '!' to "04040404040004", '.' to "00000000000C0C",
        '-' to "0000001F000000", ':' to "000C0C000C0C00",
    ).mapValues { (_, hex) -> IntArray(7) { hex.substring(it * 2, it * 2 + 2).toInt(16) } }

    fun width(text: String, scale: Int = 1) = (text.length * ADVANCE - 1) * scale

    fun draw(c: Canvas, paint: Paint, text: String, x: Int, y: Int, color: Int, scale: Int = 1) {
        // Тёмная тень со сдвигом сохраняет читаемость на любом фоне.
        pass(c, paint, text, x + scale, y + scale, 0xFF1A1420.toInt(), scale)
        pass(c, paint, text, x, y, color, scale)
    }

    fun centered(c: Canvas, paint: Paint, text: String, cx: Int, y: Int, color: Int, scale: Int = 1) =
        draw(c, paint, text, cx - width(text, scale) / 2, y, color, scale)

    private fun pass(c: Canvas, paint: Paint, text: String, x: Int, y: Int, color: Int, scale: Int) {
        paint.color = color
        text.uppercase().replace('Ё', 'Е').forEachIndexed { i, ch ->
            glyphs[ch]?.forEachIndexed { row, bits ->
                for (col in 0 until 5) if (bits shr (4 - col) and 1 == 1) {
                    val px = (x + (i * ADVANCE + col) * scale).toFloat()
                    val py = (y + row * scale).toFloat()
                    c.drawRect(px, py, px + scale, py + scale, paint)
                }
            }
        }
    }
}
