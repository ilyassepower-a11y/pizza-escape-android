package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.game.engine.BossRushEngine

@Composable
fun BossRushScreen(
    engine: BossRushEngine,
    tickState: State<Long>,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onPauseToggle: () -> Unit,
    onExit: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tick = tickState.value
    val hudTick by remember { derivedStateOf { tickState.value / 100_000_000L } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E0714))
    ) {
        BossRushCanvasView(engine = engine, tick = tick)
        BossRushOverlay(
            engine = engine,
            tick = hudTick,
            isMuted = isMuted,
            onToggleMute = onToggleMute,
            onPauseToggle = onPauseToggle,
            onExit = onExit,
            onRetry = onRetry
        )
    }
}
