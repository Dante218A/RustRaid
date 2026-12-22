package com.rustraid.game.core

open class Body(var x: Float, var y: Float, val w: Float, val h: Float) {
    var vx = 0f
    var vy = 0f
    var grounded = false
    val cx get() = x + w / 2
    val cy get() = y + h / 2

    fun overlaps(o: Body) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

class Player(x: Float, y: Float) : Body(x, y, 10f, 22f) {
    var facing = 1
    var aimUp = false
    var lives = 5
    var grenades = 5
    var heavyAmmo = 0
    var invulnerable = 0f
    var cooldown = 0f
    var muzzleFlash = 0f
    var walked = 0f
}

enum class EnemyKind(val w: Float, val h: Float, val hp: Int, val score: Int) {
    GRUNT(12f, 22f, 3, 100),
    DRONE(18f, 11f, 3, 150),
    TURRET(16f, 15f, 6, 200),
    BOSS(60f, 60f, 110, 3000),
}

class Enemy(val kind: EnemyKind, x: Float, y: Float) : Body(x, y, kind.w, kind.h) {
    var hp = kind.hp
    var facing = -1
    var reload = 1.2f
    var flash = 0f
    var age = 0f
    var walked = 0f
    val homeY = y
    var volley = 0
    var attack = 0

    /** Враг вот-вот выстрелит: это видно игроку. */
    val telegraph get() = reload < 0.4f
}

enum class ShotKind { BULLET, GRENADE, ORB, BOMB }

class Shot(val kind: ShotKind, x: Float, y: Float, size: Float, val friendly: Boolean) :
    Body(x - size / 2, y - size / 2, size, size) {
    var life = 3f
    val gravity get() = if (kind == ShotKind.GRENADE || kind == ShotKind.BOMB) 420f else 0f
}

class Pickup(val thing: Thing, x: Float, y: Float) : Body(x, y, 14f, 12f)

class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    val size: Float, val maxLife: Float, val kind: Kind,
) {
    enum class Kind { FIRE, SMOKE, SCRAP, SPARK, BLAST }

    var life = maxLife
}

enum class Sound { SHOT, HEAVY, ENEMY_SHOT, EXPLOSION, CLANG, HURT, JUMP, PICKUP, WIN, LOSE }

/** Состояние управления. Прыжок и граната защёлкиваются, чтобы короткое касание не потерялось. */
class Input {
    var left = false
    var right = false
    var up = false
    var fire = false
    var jumpHeld = false
    var jumpQueued = false
    var grenadeQueued = false
}
