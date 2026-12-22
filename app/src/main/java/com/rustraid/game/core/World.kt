package com.rustraid.game.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Вся логика игры. От Android не зависит, поэтому проверяется обычными юнит-тестами. */
class World(
    val level: Level = firstLevel(),
    var viewW: Float = 320f,
    seed: Int = 1,
    private val onSound: (Sound) -> Unit = {},
) {
    enum class State { PLAYING, LOST, WON }

    private val random = Random(seed)
    val player = Player(40f, 8f * TILE - 22f)
    val enemies = mutableListOf<Enemy>()
    val shots = mutableListOf<Shot>()
    val pickups = mutableListOf<Pickup>()
    val particles = mutableListOf<Particle>()
    private val pending = level.spawns.sortedBy { it.col }.toMutableList()

    var state = State.PLAYING
        private set
    var score = 0
        private set
    var camX = 0f
        private set
    var shake = 0f
        private set
    var time = 0f
        private set
    var boss: Enemy? = null
        private set

    private var accumulator = 0f
    private var jumpBuffer = 0f
    private var coyote = 0f
    private var safeX = player.x
    private var safeY = player.y

    /** Продвигает мир на [seconds] фиксированными шагами: поведение не зависит от частоты экрана. */
    fun advance(seconds: Float, input: Input) {
        accumulator += min(seconds, 0.1f)
        while (accumulator >= STEP) {
            accumulator -= STEP
            step(input)
        }
    }

    fun step(input: Input) {
        time += STEP
        shake = max(0f, shake - STEP * 10)
        if (state == State.PLAYING) {
            updatePlayer(input)
            updateCamera()
            spawn()
        }
        if (state != State.LOST) updateEnemies()
        updateShots()
        updatePickups()
        updateParticles()
    }

    // --- Игрок ---

    private fun updatePlayer(input: Input) {
        val p = player
        p.invulnerable = max(0f, p.invulnerable - STEP)
        p.cooldown = max(0f, p.cooldown - STEP)
        p.muzzleFlash = max(0f, p.muzzleFlash - STEP)

        val dir = (if (input.right) 1 else 0) - (if (input.left) 1 else 0)
        if (dir != 0) p.facing = dir
        p.aimUp = input.up
        p.vx = dir * RUN_SPEED

        jumpBuffer = if (input.jumpQueued) 0.12f else jumpBuffer - STEP
        input.jumpQueued = false
        coyote = if (p.grounded) 0.08f else coyote - STEP
        if (jumpBuffer > 0 && coyote > 0) {
            p.vy = -JUMP_SPEED
            jumpBuffer = 0f
            coyote = 0f
            onSound(Sound.JUMP)
        }
        // Отпущенная кнопка обрывает подъём: короткое касание - низкий прыжок.
        if (!input.jumpHeld && p.vy < -110f) p.vy = -110f

        move(p)
        p.x = p.x.coerceIn(camX + 2, camX + viewW - p.w - 2)
        p.walked = if (p.grounded && dir != 0) p.walked + RUN_SPEED * STEP else 0f

        if (p.grounded) {
            val row = floor((p.y + p.h) / TILE).toInt()
            val left = floor(p.x / TILE).toInt()
            val right = floor((p.x + p.w) / TILE).toInt()
            if (level.solid(left, row) && level.solid(right, row)) {
                safeX = p.x
                safeY = p.y
            }
        }
        if (p.y > WORLD_H + 30) {
            hurtPlayer(ignoreInvulnerability = true)
            if (state == State.PLAYING) {
                p.x = safeX
                p.y = safeY
                p.vy = 0f
            }
        }

        if (input.fire && p.cooldown <= 0f) shoot()
        if (input.grenadeQueued) throwGrenade()
        input.grenadeQueued = false
    }

    private fun shoot() {
        val p = player
        val heavy = p.heavyAmmo > 0
        if (heavy) p.heavyAmmo--
        p.cooldown = if (heavy) 0.075f else 0.15f
        p.muzzleFlash = 0.05f
        val spread = if (heavy) (random.nextFloat() - 0.5f) * 30f else 0f
        val shot = if (p.aimUp) {
            Shot(ShotKind.BULLET, p.cx + p.facing * 3, p.y - 6, 4f, true).apply { vx = spread; vy = -BULLET_SPEED }
        } else {
            Shot(ShotKind.BULLET, p.cx + p.facing * 12, p.y + 11, 4f, true)
                .apply { vx = p.facing * BULLET_SPEED; vy = spread }
        }
        shots += shot
        onSound(if (heavy) Sound.HEAVY else Sound.SHOT)
    }

    private fun throwGrenade() {
        val p = player
        if (p.grenades == 0) return
        p.grenades--
        shots += Shot(ShotKind.GRENADE, p.cx + p.facing * 6, p.y + 4, 5f, true).apply {
            vx = p.facing * (if (p.aimUp) 60f else 130f)
            vy = if (p.aimUp) -260f else -150f
        }
    }

    private fun hurtPlayer(ignoreInvulnerability: Boolean = false) {
        val p = player
        if (state != State.PLAYING || (p.invulnerable > 0 && !ignoreInvulnerability)) return
        p.lives--
        p.invulnerable = 1.8f
        shake = 3f
        burst(p.cx, p.cy, 8, Particle.Kind.SPARK)
        if (p.lives <= 0) {
            state = State.LOST
            burst(p.cx, p.cy, 16, Particle.Kind.FIRE)
            onSound(Sound.LOSE)
        } else {
            onSound(Sound.HURT)
        }
    }

    private fun updateCamera() {
        // Камера, как в классических шутерах, едет только вперёд.
        val target = min(player.cx - viewW * 0.4f, level.widthPx - viewW)
        camX = max(camX, target)
        if (boss == null && camX >= level.widthPx - viewW - 1f) {
            val b = Enemy(EnemyKind.BOSS, level.widthPx + 10f, 8f * TILE - EnemyKind.BOSS.h)
            b.reload = 2.5f
            boss = b
            enemies += b
        }
    }

    // --- Враги ---

    private fun spawn() {
        while (pending.isNotEmpty() && pending.first().col * TILE < camX + viewW + 24) {
            val s = pending.removeAt(0)
            val x = s.col * TILE.toFloat()
            val floorY = s.row * TILE.toFloat()
            when (s.thing) {
                Thing.GRUNT -> enemies += Enemy(EnemyKind.GRUNT, x + 2, floorY - EnemyKind.GRUNT.h)
                Thing.TURRET -> enemies += Enemy(EnemyKind.TURRET, x, floorY - EnemyKind.TURRET.h)
                Thing.DRONE -> enemies += Enemy(EnemyKind.DRONE, x, 34f)
                else -> pickups += Pickup(s.thing, x + 1, floorY - 12)
            }
        }
    }

    private fun updateEnemies() {
        for (e in enemies.toList()) {
            e.age += STEP
            e.flash = max(0f, e.flash - STEP)
            when (e.kind) {
                EnemyKind.GRUNT -> updateGrunt(e)
                EnemyKind.DRONE -> updateDrone(e)
                EnemyKind.TURRET -> updateTurret(e)
                EnemyKind.BOSS -> updateBoss(e)
            }
            if (e.hp > 0 && e.overlaps(player)) hurtPlayer()
        }
        enemies.removeAll { it.hp <= 0 || it.x + it.w < camX - 40 || it.y > WORLD_H + 40 }
    }

    private fun onScreen(b: Body) = b.x < camX + viewW && b.x + b.w > camX

    /** Перезарядка; true в момент выстрела. */
    private fun fires(e: Enemy, interval: Float): Boolean {
        if (!onScreen(e) || state != State.PLAYING) return false
        e.reload -= STEP
        if (e.reload > 0) return false
        e.reload = interval
        return true
    }

    private fun updateGrunt(e: Enemy) {
        val dx = player.cx - e.cx
        e.facing = if (dx < 0) -1 else 1
        val ahead = floor((e.cx + e.facing * 9) / TILE).toInt()
        val below = floor((e.y + e.h + 2) / TILE).toInt()
        val hasFloor = level.solid(ahead, below)
        val walks = abs(dx) > 85 && !e.telegraph && hasFloor
        e.vx = if (walks) e.facing * 32f else 0f
        move(e)
        e.walked = if (walks) e.walked + 32f * STEP else 0f
        if (fires(e, 2.1f)) enemyShot(e.cx + e.facing * 11, e.y + 11, e.facing * 100f, 0f)
    }

    private fun updateDrone(e: Enemy) {
        val dx = player.cx - e.cx
        e.vx = (e.vx + (if (dx < 0) -90f else 90f) * STEP).coerceIn(-55f, 55f)
        e.x += e.vx * STEP
        e.y = e.homeY + sin(e.age * 3f) * 6f
        if (abs(dx) < 60 && fires(e, 1.7f)) {
            shots += Shot(ShotKind.BOMB, e.cx, e.y + e.h + 3, 6f, false)
        }
    }

    private fun updateTurret(e: Enemy) {
        e.facing = if (player.cx < e.cx) -1 else 1
        if (fires(e, 1.9f)) aimedShot(e.cx, e.y + 4, 95f, 0f)
    }

    private fun updateBoss(e: Enemy) {
        val angry = e.hp < e.kind.hp / 2
        val rightStop = level.widthPx - e.w - 6
        val leftStop = level.widthPx - viewW * 0.5f
        // Сначала выходит на арену, затем медленно ходит туда-обратно.
        val target = if (e.age < 2.5f) rightStop else
            leftStop + (rightStop - leftStop) * (0.5f + 0.5f * cos((e.age - 2.5f) * if (angry) 0.9f else 0.55f))
        val dx = (target - e.x).coerceIn(-70f * STEP, 70f * STEP)
        e.x += dx
        e.walked += abs(dx)

        // Разворачивается только между залпами
        if (e.volley == 0) e.facing = if (player.cx < e.cx) -1 else 1
        val muzzleX = e.cx + e.facing * 28
        if (!fires(e, 0.16f)) return
        if (e.volley == 0) {
            e.attack = (e.attack + 1) % 3
            e.volley = if (e.attack == 1) 3 else 4
        }
        when (e.attack) {
            0 -> aimedShot(muzzleX, e.y + 24, 115f, 0f)
            1 -> shots += Shot(ShotKind.BOMB, e.cx + e.facing * 16, e.y - 2, 7f, false).apply {
                // Навес: снаряды падают вокруг текущей позиции игрока.
                vx = (player.cx - e.cx) * 0.75f + (e.volley - 2) * 34f
                vy = -230f
            }
            2 -> aimedShot(muzzleX, e.y + 24, 100f, (e.volley - 2.5f) * 0.22f)
        }
        e.volley--
        if (e.volley == 0) e.reload = if (angry) 1.0f else 1.6f
    }

    private fun aimedShot(x: Float, y: Float, speed: Float, angle: Float) {
        val dx = player.cx - x
        val dy = player.cy - y
        val d = max(1f, hypot(dx, dy))
        val c = cos(angle)
        val s = sin(angle)
        enemyShot(x, y, (dx * c - dy * s) / d * speed, (dx * s + dy * c) / d * speed)
    }

    private fun enemyShot(x: Float, y: Float, vx: Float, vy: Float) {
        shots += Shot(ShotKind.ORB, x, y, 4f, false).apply { this.vx = vx; this.vy = vy; life = 5f }
        onSound(Sound.ENEMY_SHOT)
    }

    fun damage(e: Enemy, amount: Int) {
        if (e.hp <= 0) return
        e.hp -= amount
        e.flash = 0.06f
        if (e.hp > 0) return
        score += e.kind.score
        blast(e.cx, e.cy, if (e.kind == EnemyKind.BOSS) 40f else 14f)
        burst(e.cx, e.cy, if (e.kind == EnemyKind.BOSS) 50 else 10, Particle.Kind.SCRAP)
        if (e.kind == EnemyKind.BOSS) {
            shake = 10f
            shots.clear()
            score += player.lives * 500
            state = State.WON
            onSound(Sound.WIN)
        }
    }

    // --- Снаряды ---

    private fun updateShots() {
        val spent = mutableSetOf<Shot>()
        for (s in shots.toList()) {
            s.vy += s.gravity * STEP
            s.x += s.vx * STEP
            s.y += s.vy * STEP
            s.life -= STEP
            val explosive = s.gravity > 0
            var hit = level.solid(floor(s.cx / TILE).toInt(), floor(s.cy / TILE).toInt())
            if (s.friendly) {
                val target = enemies.firstOrNull { it.hp > 0 && onScreen(it) && it.overlaps(s) }
                if (target != null) {
                    hit = true
                    if (!explosive) {
                        damage(target, 1)
                        onSound(Sound.CLANG)
                    }
                }
            } else if (s.overlaps(player) && player.invulnerable <= 0 && state == State.PLAYING) {
                hit = true
                if (!explosive) hurtPlayer()
            }
            if (hit) {
                spent += s
                if (explosive) explode(s) else burst(s.cx, s.cy, 3, Particle.Kind.SPARK)
            }
        }
        shots.removeAll {
            it in spent || it.life <= 0 || it.x < camX - 20 || it.x > camX + viewW + 20 || it.y > WORLD_H + 20
        }
    }

    private fun explode(s: Shot) {
        val radius = if (s.friendly) 30f else 15f
        blast(s.cx, s.cy, radius)
        if (s.friendly) {
            enemies.filter { near(it, s, radius) }.forEach { damage(it, GRENADE_DAMAGE) }
        } else if (near(player, s, radius)) {
            hurtPlayer()
        }
    }

    /** Расстояние от центра взрыва до ближайшей точки тела. */
    private fun near(b: Body, s: Shot, radius: Float): Boolean {
        val dx = s.cx - s.cx.coerceIn(b.x, b.x + b.w)
        val dy = s.cy - s.cy.coerceIn(b.y, b.y + b.h)
        return hypot(dx, dy) < radius
    }

    // --- Подбираемые предметы и частицы ---

    private fun updatePickups() {
        val taken = pickups.filter { it.overlaps(player) }
        for (item in taken) {
            when (item.thing) {
                Thing.HEAVY_GUN -> player.heavyAmmo += 120
                Thing.GRENADES -> player.grenades += 5
                Thing.MEDKIT -> player.lives = min(MAX_LIVES, player.lives + 1)
                else -> Unit
            }
            score += 50
            onSound(Sound.PICKUP)
        }
        pickups.removeAll(taken)
        pickups.removeAll { it.x < camX - 40 }
    }

    private fun blast(x: Float, y: Float, radius: Float) {
        particles += Particle(x, y, 0f, 0f, radius, 0.22f, Particle.Kind.BLAST)
        burst(x, y, (radius / 2).toInt(), Particle.Kind.FIRE)
        burst(x, y, (radius / 4).toInt(), Particle.Kind.SMOKE)
        shake = max(shake, radius / 8)
        onSound(Sound.EXPLOSION)
    }

    private fun burst(x: Float, y: Float, count: Int, kind: Particle.Kind) = repeat(count) {
        val angle = random.nextFloat() * 2 * PI.toFloat()
        val speed = 20f + random.nextFloat() * if (kind == Particle.Kind.SMOKE) 20f else 110f
        particles += Particle(
            x, y, cos(angle) * speed, sin(angle) * speed - 30f,
            1f + random.nextInt(if (kind == Particle.Kind.SPARK) 2 else 4),
            0.2f + random.nextFloat() * if (kind == Particle.Kind.SPARK) 0.15f else 0.6f, kind,
        )
    }

    private fun updateParticles() {
        for (p in particles) {
            p.life -= STEP
            p.x += p.vx * STEP
            p.y += p.vy * STEP
            if (p.kind == Particle.Kind.SCRAP) p.vy += 350f * STEP
            if (p.kind == Particle.Kind.SMOKE) p.vy -= 30f * STEP
        }
        particles.removeAll { it.life <= 0 }
    }

    // --- Столкновения с картой ---

    private fun inSolid(b: Body): Boolean {
        for (col in floor(b.x / TILE).toInt()..floor((b.x + b.w - SKIN) / TILE).toInt())
            for (row in floor(b.y / TILE).toInt()..floor((b.y + b.h - SKIN) / TILE).toInt())
                if (level.solid(col, row)) return true
        return false
    }

    private fun move(b: Body) {
        b.x += b.vx * STEP
        if (b.vx != 0f && inSolid(b)) {
            b.x = if (b.vx > 0) floor((b.x + b.w) / TILE) * TILE - b.w else (floor(b.x / TILE) + 1) * TILE
            b.vx = 0f
        }

        val oldBottom = b.y + b.h
        b.vy = min(b.vy + GRAVITY * STEP, 340f)
        b.y += b.vy * STEP
        b.grounded = false
        if (b.vy >= 0) {
            val row = floor((b.y + b.h) / TILE).toInt()
            val cols = floor(b.x / TILE).toInt()..floor((b.x + b.w - SKIN) / TILE).toInt()
            val lands = cols.any {
                level.solid(it, row) || (level.tile(it, row) == Tile.PLATFORM && oldBottom <= row * TILE + 0.5f)
            }
            if (lands) {
                b.y = row * TILE - b.h
                b.vy = 0f
                b.grounded = true
            }
        } else if (inSolid(b)) {
            b.y = (floor(b.y / TILE) + 1) * TILE
            b.vy = 0f
        }
    }

    companion object {
        const val STEP = 1f / 60f
        const val RUN_SPEED = 85f
        const val JUMP_SPEED = 275f
        const val GRAVITY = 700f
        const val BULLET_SPEED = 330f
        const val GRENADE_DAMAGE = 8
        const val MAX_LIVES = 7
        private const val SKIN = 0.01f
    }
}
