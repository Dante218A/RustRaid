package com.rustraid.game

import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    private lateinit var sfx: Sfx
    private lateinit var game: Game

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences("game", Context.MODE_PRIVATE)
        sfx = Sfx(this)
        game = Game(
            best = prefs.getInt("best", 0),
            saveBest = { prefs.edit().putInt("best", it).apply() },
            onSound = sfx::play,
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!game.back()) finish()
            }
        })
        setContent { GameScreen(game) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        super.onPause()
        game.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        sfx.release()
    }

    // Клавиатура: удобно играть в эмуляторе.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        handleKey(keyCode, down = true) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        handleKey(keyCode, down = false) || super.onKeyUp(keyCode, event)

    private fun handleKey(keyCode: Int, down: Boolean): Boolean {
        val key = when (keyCode) {
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> Game.Key.LEFT
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> Game.Key.RIGHT
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> Game.Key.UP
            KeyEvent.KEYCODE_SPACE -> Game.Key.JUMP
            KeyEvent.KEYCODE_J -> Game.Key.FIRE
            KeyEvent.KEYCODE_K -> Game.Key.GRENADE
            else -> return false
        }
        game.key(key, down)
        return true
    }
}
