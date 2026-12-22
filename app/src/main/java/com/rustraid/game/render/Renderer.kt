package com.rustraid.game.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import com.rustraid.game.Controls
import com.rustraid.game.Game
import com.rustraid.game.Screen
import com.rustraid.game.core.Enemy
import com.rustraid.game.core.EnemyKind
import com.rustraid.game.core.Particle
import com.rustraid.game.core.Player
import com.rustraid.game.core.ShotKind
import com.rustraid.game.core.Thing
import com.rustraid.game.core.WORLD_H
import com.rustraid.game.core.World
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Рисует кадр в маленький буфер; экран потом увеличивает его в целое число раз без сглаживания. */
class Renderer(private val w: Int, private val h: Int) {
    val frame: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val c = Canvas(frame)
    private val paint = Paint()
    private val plain = Paint()
    private val white = Paint().apply { colorFilter = PorterDuffColorFilter(-1, PorterDuff.Mode.SRC_IN) }
    private val sky = Scenery.sky(w, h)
    private var terrainOwner: World? = null
    private var terrain: Bitmap? = null

    fun draw(game: Game) {
        val world = game.world
        if (terrainOwner !== world) {
            terrain = terrain.takeIf { terrainOwner?.level === world.level } ?: Scenery.terrain(world.level)
            terrainOwner = world
        }
        val cam = world.camX.toInt()
        c.drawBitmap(sky, 0f, 0f, plain)
        layer(Scenery.hills, cam * 0.15f, h - 32 - Scenery.hills.height)
        layer(Scenery.ruins, cam * 0.4f, h - 28 - Scenery.ruins.height)
        // Дно ям тёмное, чтобы их нельзя было принять за землю
        box(PIT, 0f, h - 30f, w.toFloat(), 30f)

        c.save()
        val shake = world.shake
        c.translate(
            (sin(world.time * 70) * shake).roundToInt().toFloat(),
            (h - WORLD_H + (sin(world.time * 93) * shake / 2).roundToInt()).toFloat(),
        )
        c.translate(-cam.toFloat(), 0f)
        terrain?.let { c.drawBitmap(it, 0f, 0f, plain) }
        drawWorld(world, showPlayer = game.screen != Screen.TITLE)
        c.restore()

        when (game.screen) {
            Screen.TITLE -> drawTitle(game)
            Screen.PLAYING -> {
                drawHud(world, game)
                drawControls(game)
            }
            Screen.PAUSED -> {
                drawHud(world, game)
                drawPanel("ПАУЗА", YELLOW, "КОСНИТЕСЬ - ПРОДОЛЖИТЬ", "НАЗАД - ВЫЙТИ В МЕНЮ")
            }
            Screen.LOST -> drawPanel("ОТРЯД РАЗБИТ", RED, "СЧЁТ ${world.score}", again(game))
            Screen.WON -> drawPanel("ПОБЕДА!", YELLOW, "СЧЁТ ${world.score}", again(game))
        }
    }

    private fun again(game: Game) = if (game.newBest) "НОВЫЙ РЕКОРД!" else "РЕКОРД ${game.best}"

    private fun layer(b: Bitmap, scroll: Float, y: Int) {
        var x = -(scroll.toInt() % Scenery.LAYER_W)
        while (x < w) {
            c.drawBitmap(b, x.toFloat(), y.toFloat(), plain)
            x += Scenery.LAYER_W
        }
    }

    private fun box(color: Int, x: Float, y: Float, bw: Float, bh: Float) {
        paint.color = color
        val px = x.roundToInt().toFloat()
        val py = y.roundToInt().toFloat()
        c.drawRect(px, py, px + bw, py + bh, paint)
    }

    private fun sprite(s: Sprite, x: Float, y: Float, facing: Int = 1, flash: Boolean = false) =
        c.drawBitmap(
            if (facing >= 0) s.bitmap else s.flipped,
            x.roundToInt().toFloat(), y.roundToInt().toFloat(), if (flash) white else plain,
        )

    // --- Мир ---

    private fun drawWorld(world: World, showPlayer: Boolean) {
        for (item in world.pickups) {
            val s = when (item.thing) {
                Thing.HEAVY_GUN -> Sprites.pickupGun
                Thing.GRENADES -> Sprites.pickupGrenades
                else -> Sprites.pickupMedkit
            }
            sprite(s, item.x, item.y - abs(sin(world.time * 4)) * 2)
        }
        world.enemies.forEach(::drawEnemy)
        val p = world.player
        val blink = p.invulnerable > 0 && (world.time * 15).toInt() % 2 == 0
        if (showPlayer && world.state != World.State.LOST && !blink) drawPlayer(p)

        for (s in world.shots) when (s.kind) {
            ShotKind.BULLET -> if (abs(s.vx) > abs(s.vy)) {
                box(ORANGE, s.cx - 5, s.cy - 1, 10f, 3f)
                box(PALE, s.cx - 3, s.cy, 7f, 1f)
            } else {
                box(ORANGE, s.cx - 1, s.cy - 5, 3f, 10f)
                box(PALE, s.cx, s.cy - 3, 1f, 7f)
            }
            ShotKind.GRENADE -> sprite(Sprites.grenade, s.x, s.y)
            ShotKind.ORB -> {
                disc(INK, s.cx, s.cy, 4f)
                disc(RED, s.cx, s.cy, 3f)
                box(PALE, s.cx - 1, s.cy - 1, 2f, 2f)
            }
            ShotKind.BOMB -> {
                disc(INK, s.cx, s.cy, 4.5f)
                box(ORANGE, s.cx - 1, s.cy - 3, 2f, 5f)
            }
        }
        for (q in world.particles) {
            val t = q.life / q.maxLife
            when (q.kind) {
                Particle.Kind.BLAST -> {
                    disc(if (t > 0.6f) -1 else ORANGE, q.x, q.y, q.size * (1.2f - t * 0.5f))
                    if (t <= 0.6f) disc(PALE, q.x, q.y, q.size * t)
                }
                Particle.Kind.FIRE ->
                    box(if (t > 0.6f) PALE else if (t > 0.3f) ORANGE else RED, q.x, q.y, q.size, q.size)
                Particle.Kind.SMOKE -> box(0xFF5A4858.toInt(), q.x, q.y, q.size + 1, q.size + 1)
                Particle.Kind.SCRAP -> box(if (q.size > 2) RUST else STEEL, q.x, q.y, q.size, q.size)
                Particle.Kind.SPARK -> box(YELLOW, q.x, q.y, q.size, q.size)
            }
        }
    }

    private fun disc(color: Int, x: Float, y: Float, r: Float) {
        paint.color = color
        c.drawCircle(x.roundToInt().toFloat(), y.roundToInt().toFloat(), r, paint)
    }

    private fun drawPlayer(p: Player) {
        val step = (p.walked / 9).toInt() % 4
        val running = p.grounded && p.vx != 0f
        val legs = if (!p.grounded) Sprites.heroJump else if (running) Sprites.heroRun[step] else Sprites.heroStand
        val bob = if (running && step % 2 == 1) 1 else 0
        val x = p.cx - 8
        val bottom = p.y + p.h
        sprite(legs, x, bottom - 9, p.facing)
        sprite(Sprites.heroBody, x, bottom - 24 + bob, p.facing)

        val gun = if (p.heavyAmmo > 0) Sprites.heavyGun else Sprites.gun
        val gx = (p.cx + p.facing * 2).roundToInt().toFloat()
        val gy = (bottom - 13 + bob).roundToInt().toFloat()
        c.save()
        c.translate(gx, gy)
        c.scale(p.facing.toFloat(), 1f)
        if (p.aimUp) c.rotate(-90f)
        c.drawBitmap(gun.bitmap, -3f, -1f, plain)
        if (p.muzzleFlash > 0) {
            val tip = gun.w - 3f
            box(ORANGE, tip, -3f, 5f, 7f)
            box(PALE, tip, -1f, 8f, 3f)
        }
        c.restore()
    }

    private fun drawEnemy(e: Enemy) {
        val flash = e.flash > 0
        when (e.kind) {
            EnemyKind.GRUNT -> {
                val step = (e.walked / 6).toInt() % 2
                sprite(Sprites.gruntLegs[step], e.cx - 8, e.y + e.h - 7, e.facing, flash)
                sprite(Sprites.gruntBody, e.cx - 8, e.y + step, e.facing, flash)
                if (e.telegraph) charge(e.cx + e.facing * 10, e.y + 11, e)
            }
            EnemyKind.DRONE -> sprite(Sprites.drone[(e.age * 20).toInt() % 2], e.x, e.y, 1, flash)
            EnemyKind.TURRET -> {
                sprite(Sprites.turret, e.x, e.y, e.facing, flash)
                if (e.telegraph) charge(e.cx + e.facing * 9, e.y + 4, e)
            }
            EnemyKind.BOSS -> {
                c.save()
                if (e.facing > 0) c.scale(-1f, 1f, e.x.roundToInt() + e.w / 2, 0f)
                drawBoss(e, flash)
                c.restore()
            }
        }
    }

    /** Мигающая точка у ствола предупреждает о выстреле. */
    private fun charge(x: Float, y: Float, e: Enemy) {
        if ((e.age * 14).toInt() % 2 == 0) disc(PALE, x, y, 2.5f)
    }

    /** Шагающий танк 60x60; нарисован смотрящим влево, вправо отражается холстом. */
    private fun drawBoss(e: Enemy, flash: Boolean) {
        val x = e.x.roundToInt().toFloat()
        val y = e.y.roundToInt() + (sin(e.walked / 4) * 1.5f).roundToInt().toFloat()
        val floor = e.y + e.h
        fun part(color: Int, px: Float, py: Float, pw: Float, ph: Float) =
            box(if (flash) -1 else color, x + px, y + py, pw, ph)

        fun plate(px: Float, py: Float, pw: Float, ph: Float, base: Int, light: Int, dark: Int) {
            part(INK, px, py, pw, ph)
            part(base, px + 1, py + 1, pw - 2, ph - 2)
            part(light, px + 1, py + 1, pw - 2, 2f)
            part(dark, px + 1, py + ph - 4, pw - 2, 3f)
        }
        // Ноги переставляются в противофазе
        for (i in 0..1) {
            val swing = sin(e.walked / 5 + i * Math.PI.toFloat()) * 5
            val lift = maxOf(0f, sin(e.walked / 5 + i * Math.PI.toFloat() + 1.5f)) * 3
            val lx = 12f + i * 24
            plate(lx + swing / 2, 38f, 10f, 14f, STEEL, LIGHT, SLATE)
            box(if (flash) -1 else INK, x + lx - 5 + swing, floor - 10 - lift, 21f, 10f)
            box(if (flash) -1 else SLATE, x + lx - 4 + swing, floor - 9 - lift, 19f, 8f)
            box(if (flash) -1 else STEEL, x + lx - 4 + swing, floor - 9 - lift, 19f, 2f)
        }
        plate(6f, 10f, 50f, 32f, RUST, COPPER, DARK_RUST)
        plate(20f, 0f, 28f, 14f, RUST, COPPER, DARK_RUST)
        // Мортира, труба и пушка
        plate(9f, 1f, 9f, 12f, STEEL, LIGHT, SLATE)
        plate(48f, 2f, 6f, 12f, STEEL, LIGHT, SLATE)
        plate(-4f, 20f, 22f, 8f, STEEL, LIGHT, SLATE)
        plate(-6f, 19f, 5f, 10f, SLATE, STEEL, INK)
        // Глаз краснеет, когда босс ранен
        part(INK, 22f, 4f, 17f, 7f)
        val angry = e.hp < e.kind.hp / 2
        part(if (angry) RED else YELLOW, 24f + (if (e.telegraph) 0f else 3f), 5f, 8f, 5f)
        part(-1, 26f, 6f, 2f, 2f)
        for (i in 0..5) part(YELLOW, 22f + i * 5, 34f, 3f, 3f)
        for (i in 0..3) part(DARK_RUST, 24f + i * 8, 18f, 2f, 2f)
        if (angry) {
            part(INK, 38f, 22f, 10f, 7f)
            part(if ((e.age * 12).toInt() % 2 == 0) ORANGE else RED, 40f, 24f, 6f, 3f)
        }
        if (e.telegraph && !flash) charge(e.x - 6, e.y + 24, e)
    }

    // --- Интерфейс ---

    private fun drawHud(world: World, game: Game) {
        val p = world.player
        repeat(p.lives) { sprite(Sprites.heart, 8f + it * 9, 6f) }
        sprite(Sprites.grenade, 9f, 17f)
        PixelFont.draw(c, paint, "${p.grenades}", 18, 16, -1)
        if (p.heavyAmmo > 0) PixelFont.draw(c, paint, "ПУЛЕМЁТ ${p.heavyAmmo}", 36, 16, YELLOW)
        PixelFont.centered(c, paint, "${world.score}", w / 2, 6, -1)

        val pause = game.controls.pause
        box(-1, pause.x - 4, pause.y - 4, 3f, 9f)
        box(-1, pause.x + 2, pause.y - 4, 3f, 9f)

        world.boss?.takeIf { it.hp > 0 }?.let { boss ->
            val bw = w / 3
            val left = (w - bw) / 2f
            box(INK, left - 1, 17f, bw + 2f, 6f)
            box(DARK_RUST, left, 18f, bw.toFloat(), 4f)
            box(RED, left, 18f, (bw * boss.hp / boss.kind.hp).toFloat(), 4f)
        }
        if (game.screen == Screen.PLAYING && world.time < 4f) {
            PixelFont.centered(c, paint, "УНИЧТОЖЬ РОБОТОВ!", w / 2, h / 3, YELLOW)
        }
    }

    private fun drawControls(game: Game) {
        val k = game.controls
        val input = game.input
        ring(k.pad, false)
        arrow(k.pad.x - 17, k.pad.y, -1, 0, input.left)
        arrow(k.pad.x + 17, k.pad.y, 1, 0, input.right)
        arrow(k.pad.x, k.pad.y - 17, 0, -1, input.up)

        ring(k.fire, input.fire)
        box(TINT, k.fire.x - 7, k.fire.y - 2, 9f, 5f)
        box(TINT, k.fire.x + 3, k.fire.y - 1, 4f, 3f)
        ring(k.jump, input.jumpHeld)
        arrow(k.jump.x, k.jump.y, 0, -1, input.jumpHeld)
        ring(k.grenade, false)
        sprite(Sprites.grenade, k.grenade.x - 2, k.grenade.y - 2)
    }

    private fun ring(b: Controls.Button, pressed: Boolean) {
        paint.color = if (pressed) 0x70FFFFFF else 0x48100818
        c.drawCircle(b.x, b.y, b.r, paint)
        paint.style = Paint.Style.STROKE
        paint.color = 0x90FFFFFF.toInt()
        c.drawCircle(b.x, b.y, b.r, paint)
        paint.style = Paint.Style.FILL
    }

    private fun arrow(x: Float, y: Float, dx: Int, dy: Int, pressed: Boolean) {
        for (i in 0..5) {
            val half = 5f - i
            val at = i - 2f
            if (dx != 0) box(if (pressed) YELLOW else TINT, x + dx * at, y - half, 1f, half * 2 + 1)
            else box(if (pressed) YELLOW else TINT, x - half, y + dy * at, half * 2 + 1, 1f)
        }
    }

    private fun drawTitle(game: Game) {
        val cx = w / 2
        val top = h / 5
        PixelFont.centered(c, paint, "РЖАВЫЙ", cx, top, ORANGE, 4)
        PixelFont.centered(c, paint, "РЕЙД", cx, top + 34, PALE, 4)
        val bottom = h - 32f
        sprite(Sprites.heroStand, cx - 92f, bottom - 9)
        sprite(Sprites.heroBody, cx - 92f, bottom - 24)
        sprite(Sprites.heavyGun, cx - 85f, bottom - 14)
        sprite(Sprites.gruntLegs[0], cx + 24f, bottom - 7, -1)
        sprite(Sprites.gruntBody, cx + 24f, bottom - 22, -1)
        sprite(Sprites.turret, cx + 48f, bottom - 15, -1)
        if ((game.clock * 2).toInt() % 3 != 0) {
            PixelFont.centered(c, paint, "КОСНИТЕСЬ ЭКРАНА", cx, top + 72, -1)
        }
        if (game.best > 0) PixelFont.centered(c, paint, "РЕКОРД ${game.best}", cx, 6, YELLOW)
    }

    private fun drawPanel(title: String, color: Int, line1: String, line2: String) {
        box(0xA0100818.toInt(), 0f, 0f, w.toFloat(), h.toFloat())
        val y = h / 2 - 34
        PixelFont.centered(c, paint, title, w / 2, y, color, 3)
        PixelFont.centered(c, paint, line1, w / 2, y + 36, -1)
        PixelFont.centered(c, paint, line2, w / 2, y + 50, -1)
    }

    private companion object {
        const val INK = 0xFF1A1420.toInt()
        const val PIT = 0xFF20101E.toInt()
        const val RED = 0xFFFF4838.toInt()
        const val ORANGE = 0xFFF08030.toInt()
        const val YELLOW = 0xFFF8D048.toInt()
        const val PALE = 0xFFFFF0B0.toInt()
        const val RUST = 0xFFB85C30.toInt()
        const val DARK_RUST = 0xFF783820.toInt()
        const val COPPER = 0xFFE08C48.toInt()
        const val STEEL = 0xFF68748A.toInt()
        const val LIGHT = 0xFFA8B4C0.toInt()
        const val SLATE = 0xFF343C48.toInt()
        const val TINT = 0xD0FFFFFF.toInt()
    }
}
