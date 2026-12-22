package com.rustraid.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.rustraid.game.core.WORLD_H
import com.rustraid.game.render.Renderer

@Composable
fun GameScreen(game: Game) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF1A1420))) {
        val screenW = constraints.maxWidth
        val screenH = constraints.maxHeight
        // Целый масштаб: каждый игровой пиксель занимает одинаковый квадрат экрана.
        val scale = minOf(screenH / WORLD_H, screenW / MIN_VIEW_W).coerceAtLeast(1)
        val w = (screenW / scale).coerceAtMost(MAX_VIEW_W)
        val h = (screenH / scale).coerceAtMost(MAX_VIEW_H)
        val offset = IntOffset((screenW - w * scale) / 2, (screenH - h * scale) / 2)

        val renderer = remember(w, h) {
            game.resize(w, h)
            Renderer(w, h)
        }
        val image = remember(renderer) { renderer.frame.asImageBitmap() }
        var frame by remember { mutableLongStateOf(0L) }

        LaunchedEffect(renderer) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                game.update((now - last) / 1e9f)
                last = now
                renderer.draw(game)
                frame = now
            }
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(renderer) {
                awaitPointerEventScope {
                    while (true) {
                        for (change in awaitPointerEvent().changes) {
                            val x = (change.position.x - offset.x) / scale
                            val y = (change.position.y - offset.y) / scale
                            when {
                                change.changedToDown() -> game.touchDown(change.id.value, x, y)
                                change.changedToUp() || !change.pressed -> game.touchUp(change.id.value)
                                else -> game.touchMove(change.id.value, x, y)
                            }
                            change.consume()
                        }
                    }
                }
            },
        ) {
            if (frame == 0L) return@Canvas // чтение состояния перерисовывает холст каждый кадр
            drawImage(
                image,
                dstOffset = offset,
                dstSize = IntSize(w * scale, h * scale),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

private const val MIN_VIEW_W = 220
private const val MAX_VIEW_W = 512
private const val MAX_VIEW_H = 260
