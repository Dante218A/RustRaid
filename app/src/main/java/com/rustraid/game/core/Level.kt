package com.rustraid.game.core

const val TILE = 16
const val ROWS = 10
const val WORLD_H = TILE * ROWS

enum class Tile { EMPTY, GROUND, CRATE, PLATFORM }

enum class Thing { GRUNT, DRONE, TURRET, HEAVY_GUN, GRENADES, MEDKIT }

/** Объект на карте: столбец и строка, на верхнюю грань которой он опирается. */
data class Spawn(val thing: Thing, val col: Int, val row: Int)

class Level(private val columns: List<Array<Tile>>, val spawns: List<Spawn>) {
    val cols get() = columns.size
    val widthPx get() = cols * TILE

    /** За боковыми краями карты стена, сверху и снизу пусто. */
    fun tile(col: Int, row: Int): Tile = when {
        col !in columns.indices -> Tile.GROUND
        row !in 0 until ROWS -> Tile.EMPTY
        else -> columns[col][row]
    }

    fun solid(col: Int, row: Int) = tile(col, row).let { it == Tile.GROUND || it == Tile.CRATE }
}

/** Собирает уровень слева направо из участков земли и ям. */
class LevelBuilder {
    private val columns = mutableListOf<Array<Tile>>()
    private val spawns = mutableListOf<Spawn>()

    /** Участок земли; [top] - строка поверхности. Столбцы внутри [content] считаются от начала участка. */
    fun flat(length: Int, top: Int = 8, content: Section.() -> Unit = {}) {
        val start = columns.size
        repeat(length) { columns += Array(ROWS) { if (it >= top) Tile.GROUND else Tile.EMPTY } }
        Section(start, top).content()
    }

    fun gap(length: Int) = repeat(length) { columns += Array(ROWS) { Tile.EMPTY } }

    fun build() = Level(columns, spawns)

    inner class Section(private val start: Int, private val top: Int) {
        fun platform(col: Int, row: Int, length: Int) =
            repeat(length) { columns[start + col + it][row] = Tile.PLATFORM }

        fun crates(col: Int, height: Int = 1) =
            repeat(height) { columns[start + col][top - 1 - it] = Tile.CRATE }

        fun put(thing: Thing, col: Int, row: Int = top) {
            spawns += Spawn(thing, start + col, row)
        }
    }
}

/** Плоская арена босса в конце уровня; должна быть не уже самого широкого экрана. */
const val ARENA_COLS = 34

fun firstLevel(): Level = LevelBuilder().apply {
    // Знакомство с управлением
    flat(24) {
        crates(10)
        put(Thing.GRUNT, 17)
        put(Thing.GRUNT, 22)
    }
    gap(2)
    // Платформы и первый дрон
    flat(24) {
        platform(4, 5, 5)
        put(Thing.HEAVY_GUN, 6, 5)
        put(Thing.GRUNT, 10)
        put(Thing.DRONE, 15)
        crates(18)
        put(Thing.GRUNT, 21)
    }
    gap(3)
    // Возвышенность с турелью
    flat(8, top = 7) { put(Thing.GRUNT, 5) }
    flat(12, top = 6) {
        put(Thing.TURRET, 9)
        put(Thing.GRENADES, 3)
    }
    flat(12) {
        put(Thing.GRUNT, 5)
        put(Thing.GRUNT, 9)
    }
    gap(3)
    flat(4, top = 7)
    gap(3)
    // Цех: турель наверху, пехота внизу
    flat(28) {
        put(Thing.MEDKIT, 2)
        platform(6, 5, 6)
        put(Thing.TURRET, 10, 5)
        put(Thing.GRUNT, 12)
        put(Thing.DRONE, 16)
        crates(17, 2)
        crates(16)
        put(Thing.GRUNT, 21)
        put(Thing.GRUNT, 25)
    }
    gap(2)
    flat(20) {
        put(Thing.DRONE, 6)
        put(Thing.DRONE, 11)
        platform(8, 5, 4)
        put(Thing.HEAVY_GUN, 10, 5)
        put(Thing.TURRET, 16)
    }
    gap(3)
    // Передышка перед боссом
    flat(10) {
        put(Thing.MEDKIT, 4)
        put(Thing.GRENADES, 7)
    }
    flat(ARENA_COLS)
}.build()
