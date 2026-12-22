package com.rustraid.game

import com.rustraid.game.core.Input
import com.rustraid.game.core.Level
import com.rustraid.game.core.Sound
import com.rustraid.game.core.World
import com.rustraid.game.core.firstLevel
import kotlin.math.abs
import kotlin.math.hypot

enum class Screen { TITLE, PLAYING, PAUSED, LOST, WON }

/** Экранные кнопки в координатах маленького буфера. */
class Controls(val w: Float, val h: Float) {
    class Button(val x: Float, val y: Float, val r: Float) {
        fun distance(px: Float, py: Float) = hypot(px - x, py - y) / r
    }

    val pad = Button(40f, h - 36, 29f)
    val fire = Button(w - 30, h - 30, 19f)
    val jump = Button(w - 74, h - 24, 17f)
    val grenade = Button(w - 34, h - 74, 13f)
    val pause = Button(w - 16, 13f, 10f)
}

/** Экраны, ввод и рекорд вокруг игрового мира. */
class Game(
    var best: Int,
    private val saveBest: (Int) -> Unit,
    private val onSound: (Sound) -> Unit,
) {
    enum class Key { LEFT, RIGHT, UP, JUMP, FIRE, GRENADE }

    private val level: Level = firstLevel()
    val input = Input()
    var controls = Controls(320f, 180f)
        private set
    var world = newWorld()
        private set
    var screen = Screen.TITLE
        private set
    var newBest = false
        private set
    var clock = 0f
        private set

    private var screenAge = 0f
    private var endDelay = 0f
    private val touches = mutableMapOf<Long, Pair<Float, Float>>()
    private val keys = mutableSetOf<Key>()

    private fun newWorld() = World(level, controls.w, onSound = onSound)

    fun resize(w: Int, h: Int) {
        if (controls.w == w.toFloat() && controls.h == h.toFloat()) return
        controls = Controls(w.toFloat(), h.toFloat())
        world.viewW = w.toFloat()
    }

    fun update(seconds: Float) {
        clock += seconds
        screenAge += seconds
        if (screen == Screen.PAUSED || screen == Screen.TITLE) return
        applyInput()
        world.advance(seconds, input)
        if (screen == Screen.PLAYING && world.state != World.State.PLAYING) {
            // Даём досмотреть взрыв, прежде чем показать итог.
            endDelay += seconds
            if (endDelay > 1.6f) finish()
        }
    }

    private fun finish() {
        newBest = world.score > best
        if (newBest) {
            best = world.score
            saveBest(best)
        }
        show(if (world.state == World.State.WON) Screen.WON else Screen.LOST)
    }

    private fun show(next: Screen) {
        screen = next
        screenAge = 0f
        touches.clear()
        keys.clear()
        input.jumpQueued = false
        input.grenadeQueued = false
    }

    private fun start() {
        world = newWorld()
        endDelay = 0f
        show(Screen.PLAYING)
    }

    fun pause() {
        if (screen == Screen.PLAYING) show(Screen.PAUSED)
    }

    /** Кнопка «Назад»; false означает, что пора закрыть приложение. */
    fun back(): Boolean {
        when (screen) {
            Screen.TITLE -> return false
            Screen.PLAYING -> pause()
            else -> {
                world = newWorld()
                show(Screen.TITLE)
            }
        }
        return true
    }

    private fun confirm() {
        if (screenAge < 0.4f) return
        when (screen) {
            Screen.TITLE, Screen.LOST, Screen.WON -> start()
            Screen.PAUSED -> show(Screen.PLAYING)
            Screen.PLAYING -> Unit
        }
    }

    fun touchDown(id: Long, x: Float, y: Float) {
        if (screen != Screen.PLAYING) return confirm()
        touches[id] = x to y
        when (buttonAt(x, y)) {
            controls.pause -> pause()
            controls.jump -> input.jumpQueued = true
            controls.grenade -> input.grenadeQueued = true
        }
    }

    fun touchMove(id: Long, x: Float, y: Float) {
        if (id in touches) touches[id] = x to y
    }

    fun touchUp(id: Long) {
        touches.remove(id)
    }

    fun key(key: Key, down: Boolean) {
        if (!down) {
            keys -= key
            return
        }
        if (screen != Screen.PLAYING) {
            if (key == Key.JUMP || key == Key.FIRE) confirm()
            return
        }
        if (keys.add(key)) {
            if (key == Key.JUMP) input.jumpQueued = true
            if (key == Key.GRENADE) input.grenadeQueued = true
        }
    }

    /** Ближайшая кнопка справа; зона нажатия заметно больше рисунка. */
    private fun buttonAt(x: Float, y: Float) =
        listOf(controls.fire, controls.jump, controls.grenade, controls.pause)
            .minBy { it.distance(x, y) }
            .takeIf { it.distance(x, y) < 1.6f }

    private fun applyInput() {
        var left = Key.LEFT in keys
        var right = Key.RIGHT in keys
        var up = Key.UP in keys
        var fire = Key.FIRE in keys
        var jump = Key.JUMP in keys
        for ((x, y) in touches.values) {
            if (x < controls.w * 0.42f) {
                val dx = x - controls.pad.x
                val dy = y - controls.pad.y
                if (abs(dx) > 7) if (dx < 0) left = true else right = true
                if (dy < -13) up = true
            } else {
                when (buttonAt(x, y)) {
                    controls.fire -> fire = true
                    controls.jump -> jump = true
                }
            }
        }
        input.left = left
        input.right = right
        input.up = up
        input.fire = fire
        input.jumpHeld = jump
    }
}
