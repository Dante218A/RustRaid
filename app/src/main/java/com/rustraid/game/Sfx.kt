package com.rustraid.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.rustraid.game.core.Sound
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Звуки синтезируются при первом запуске, поэтому аудиофайлов в проекте нет. */
class Sfx(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()

    private val ids = Sound.entries.associateWith { sound ->
        val file = File(context.cacheDir, "sfx1_${sound.name}.wav")
        if (!file.exists()) file.writeBytes(wav(synth(sound)))
        pool.load(file.path, 1)
    }

    fun play(sound: Sound) {
        val volume = when (sound) {
            Sound.SHOT, Sound.HEAVY -> 0.35f
            Sound.CLANG, Sound.ENEMY_SHOT -> 0.25f
            else -> 0.7f
        }
        ids[sound]?.let { pool.play(it, volume, volume, 1, 0, 1f) }
    }

    fun release() = pool.release()

    private fun synth(sound: Sound): FloatArray = when (sound) {
        Sound.SHOT -> tone(0.09f, 900f, 180f, noise = 0.5f)
        Sound.HEAVY -> tone(0.08f, 420f, 90f, noise = 0.7f)
        Sound.ENEMY_SHOT -> tone(0.16f, 500f, 900f, noise = 0f)
        Sound.EXPLOSION -> tone(0.55f, 110f, 30f, noise = 0.85f)
        Sound.CLANG -> tone(0.05f, 1800f, 1300f, noise = 0.2f)
        Sound.HURT -> tone(0.3f, 520f, 110f, noise = 0.25f)
        Sound.JUMP -> tone(0.13f, 240f, 520f, noise = 0f)
        Sound.PICKUP -> notes(0.07f, 660f, 880f, 1320f)
        Sound.WIN -> notes(0.15f, 523f, 659f, 784f, 659f, 784f, 1047f, 1047f)
        Sound.LOSE -> notes(0.2f, 392f, 330f, 262f, 196f)
    }

    private fun notes(length: Float, vararg freqs: Float) =
        freqs.map { tone(length, it, it, 0f) }.reduce(FloatArray::plus)

    /** Прямоугольная волна со скольжением частоты, подмешанным шумом и затуханием. */
    private fun tone(length: Float, from: Float, to: Float, noise: Float): FloatArray {
        val random = Random(5)
        var phase = 0.0
        var held = 0f
        val n = (length * RATE).toInt()
        return FloatArray(n) { i ->
            val t = i / n.toFloat()
            phase += 2 * PI * from * (to / from).pow(t) / RATE
            if (i % 5 == 0) held = random.nextFloat() * 2 - 1
            val square = if (sin(phase) > 0) 0.6f else -0.6f
            (square * (1 - noise) + held * noise) * (1 - t) * (1 - t)
        }
    }

    private fun wav(samples: FloatArray): ByteArray {
        val size = samples.size * 2
        val b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(size)
        samples.forEach { b.putShort((it.coerceIn(-1f, 1f) * 32000).toInt().toShort()) }
        return b.array()
    }

    private companion object {
        const val RATE = 22050
    }
}
