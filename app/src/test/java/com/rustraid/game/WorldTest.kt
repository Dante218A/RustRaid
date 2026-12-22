package com.rustraid.game

import com.rustraid.game.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class WorldTest {
    private fun arena(content: LevelBuilder.Section.() -> Unit = {}) =
        LevelBuilder().apply { flat(80, content = content) }.build()

    private fun World.run(seconds: Float, input: Input = Input()) =
        repeat((seconds / World.STEP).toInt()) { step(input) }

    @Test fun `прыжок достаёт до платформы и возвращает на землю`() {
        val world = World(arena())
        world.run(0.2f)
        val ground = world.player.y
        val input = Input().apply { jumpQueued = true; jumpHeld = true }
        var top = ground
        repeat(70) { world.step(input); top = minOf(top, world.player.y) }
        assertTrue("высота ${ground - top}", ground - top > 3 * TILE)
        assertEquals(ground, world.player.y, 0.01f)
    }

    @Test fun `стрельба уничтожает врага и даёт очки`() {
        val world = World(arena { put(Thing.GRUNT, 12) })
        world.run(2f, Input().apply { fire = true })
        assertTrue(world.enemies.isEmpty())
        assertEquals(EnemyKind.GRUNT.score, world.score)
    }

    @Test fun `падение в яму отнимает жизнь и возвращает на землю`() {
        val world = World(LevelBuilder().apply { flat(6); gap(3); flat(60) }.build())
        val input = Input().apply { right = true }
        while (world.player.lives == 5 && world.time < 10) world.step(input)
        assertEquals(4, world.player.lives)
        assertTrue(world.player.x < 6 * TILE)
    }

    @Test fun `бездействие под огнём приводит к поражению`() {
        val world = World(arena { put(Thing.TURRET, 10) })
        world.run(40f)
        assertEquals(World.State.LOST, world.state)
    }

    @Test fun `победа над боссом завершает уровень`() {
        val world = World(LevelBuilder().apply { flat(24) }.build(), viewW = 320f)
        val input = Input().apply { right = true }
        while (world.boss == null && world.time < 10) world.step(input)
        val boss = world.boss
        assertNotNull(boss)
        world.damage(boss!!, boss.hp)
        assertEquals(World.State.WON, world.state)
    }

    /** Бот бежит вправо, прыгает перед препятствиями и стреляет: уровень должен проходиться целиком. */
    @Test fun `уровень проходим до победы на экранах разной ширины`() {
        for (width in listOf(230f, 320f, 400f, 512f)) {
            val world = World(viewW = width)
            val input = Input().apply { right = true; fire = true; jumpHeld = true }
            while (world.state == World.State.PLAYING && world.time < 180) {
                val p = world.player
                p.lives = 5
                val col = floor((p.x + p.w + 6) / TILE).toInt()
                val feet = floor((p.y + p.h - 1) / TILE).toInt()
                val gap = (0 until ROWS).none { world.level.solid(col, it) }
                val wall = world.level.solid(col, feet)
                if (p.grounded && (gap || wall)) input.jumpQueued = true
                if (world.boss != null) input.right = p.x < world.camX + 60
                world.step(input)
            }
            assertEquals("ширина $width, x=${world.player.x}", World.State.WON, world.state)
        }
    }
}
