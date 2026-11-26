package com.example.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.BossRushEngine
import com.example.game.model.BossFighter
import com.example.game.model.BossRunState
import com.example.game.model.BossState
import com.example.game.model.BossType
import kotlin.math.ceil

private val HP_GREEN = Color(0xFF43A047)
private val HP_ORANGE = Color(0xFFFB8C00)
private val HP_RED = Color(0xFFD50000)
private val PANEL_DARK = Color(0xE6120A16)
private val GOLD = Color(0xFFE0A33A)

@Composable
fun BossRushOverlay(
    engine: BossRushEngine,
    tick: Long,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onPauseToggle: () -> Unit,
    onExit: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Reading the tick keeps the HUD in sync with the engine without extra flows
    tick.hashCode()
    val boss = engine.boss
    val player = engine.player
    val visibleBosses = engine.bosses.filter {
        it === engine.reunionBoss || it.state != BossState.INTRO
    }
    val playerHpTarget = player.healthFraction
    val animatedPlayerHp by animateFloatAsState(
        targetValue = playerHpTarget,
        animationSpec = tween(durationMillis = 260),
        label = "playerHp"
    )
    val playerHpColor = when {
        playerHpTarget > 0.6f -> HP_GREEN
        playerHpTarget > 0.3f -> HP_ORANGE
        else -> HP_RED
    }
    val tauntVisible = !engine.isEscapeRift
    val tauntBlocked = engine.finalReunionPauseActive
    val bottomInset = if (engine.isEscapeRift) Modifier else Modifier.navigationBarsPadding()
    val tauntColor = when {
        tauntBlocked -> Color(0xFF4A4A55)
        engine.tauntCounterTimer > 0f -> Color(0xFFFFD54F)
        engine.tauntActive -> Color(0xFFFFB300)
        engine.tauntReady -> Color(0xFF8E24AA)
        else -> Color(0xFF4A4A55)
    }
    val tauntLabel = when {
        tauntBlocked -> "WAIT"
        engine.tauntCounterTimer > 0f -> "BLOCK!"
        engine.tauntActive -> "GUARD"
        player.tauntCd > 0f -> "${ceil(player.tauntCd).toInt()}s"
        else -> "TAUNT"
    }
    val tauntRecharge = (1f - engine.tauntCooldownFraction).coerceIn(0f, 1f)

    DisposableEffect(Unit) {
        onDispose {
            engine.inputLeft = false
            engine.inputRight = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        // ---------------------------------------------------------- top HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeMute
                        else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Sound",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onPauseToggle,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Pause",
                        tint = Color.White
                    )
                }
            }

            if (visibleBosses.isNotEmpty() &&
                engine.runState != BossRunState.VICTORY &&
                engine.runState != BossRunState.GAME_OVER
            ) {
                visibleBosses.forEachIndexed { index, b ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    key(b.bossId) {
                        BossHealthPanel(
                            boss = b,
                            headerLabel = when {
                                engine.isEscapeRift -> "RIFT CHALLENGE"
                                b === engine.reunionBoss -> "REUNION"
                                else -> "BOSS ${engine.encounterIndex + 1} / ${engine.totalBosses}"
                            },
                            compact = b === engine.reunionBoss
                        )
                        if (b.isWeak) {
                            Spacer(modifier = Modifier.height(4.dp))
                            WeakWindowBadge()
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------- intro
        if (boss != null && boss.state == BossState.INTRO && engine.runState == BossRunState.FIGHTING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0E0714))
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (engine.isEscapeRift) "RIFT CHALLENGE" else "BOSS ${engine.encounterIndex + 1} / ${engine.totalBosses}",
                        color = GOLD,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        letterSpacing = 4.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = boss.type.title,
                        color = Color(0xFFFFF3E0),
                        fontWeight = FontWeight.Black,
                        fontSize = 38.sp,
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = boss.type.tagline,
                        color = boss.type.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "GET READY",
                        color = Color(0xFFB39DDB),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 3.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // ---------------------------------------------------------- banner
        if (engine.banner.isNotEmpty() && engine.bannerTimer > 0f &&
            (boss == null || boss.state != BossState.INTRO)
        ) {
            Surface(
                color = Color(0xDD140703),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .border(2.dp, GOLD, RoundedCornerShape(10.dp))
            ) {
                Text(
                    text = engine.banner,
                    color = Color(0xFFFFF176),
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }

        // ---------------------------------------------------------- player HP
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(bottomInset)
                .padding(bottom = 170.dp)
                .width(190.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "HP ${player.hp.toInt()} / ${player.maxHp.toInt()}",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (playerHpTarget <= 0.3f) {
                    Text(
                        text = "CRITICAL",
                        color = Color(0xFFFF5252),
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .background(Color(0xCC120A16), RoundedCornerShape(6.dp))
                    .border(2.dp, Color(0xFF140703), RoundedCornerShape(6.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedPlayerHp.coerceIn(0.001f, 1f))
                        .height(16.dp)
                        .background(
                            Brush.horizontalGradient(listOf(playerHpColor, playerHpColor.copy(alpha = 0.7f))),
                            RoundedCornerShape(4.dp)
                        )
                )
                if (player.hitFlash > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = (player.hitFlash * 0.45f).coerceIn(0f, 0.45f)))
                    )
                }
            }
        }

        // ---------------------------------------------------------- controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(bottomInset)
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Defensive taunt + movement
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tauntVisible) {
                        Column(horizontalAlignment = Alignment.Start) {
                            ArcadeTapButton(
                                icon = Icons.Default.Star,
                                label = tauntLabel,
                                testTag = "boss_btn_taunt",
                                color = tauntColor,
                                size = 56.dp
                            ) { engine.taunt() }
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(4.dp)
                                    .background(Color(0xCC120A16), RoundedCornerShape(2.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(tauntRecharge)
                                        .height(4.dp)
                                        .background(Color(0xFFFFD54F), RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ArcadeHoldButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            testTag = "boss_btn_left",
                            color = Color(0xFF37474F),
                            size = 64.dp
                        ) { engine.inputLeft = it }
                        ArcadeHoldButton(
                            icon = Icons.AutoMirrored.Filled.ArrowForward,
                            testTag = "boss_btn_right",
                            color = Color(0xFF37474F),
                            size = 64.dp
                        ) { engine.inputRight = it }
                    }
                }

                // Attacks
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArcadeTapButton(
                            icon = Icons.Default.LocalFireDepartment,
                            label = "ATTACK",
                            testTag = "boss_btn_attack",
                            color = Color(0xFFD32F2F),
                            size = 62.dp
                        ) { engine.attack() }
                        ArcadeTapButton(
                            icon = Icons.Default.ArrowUpward,
                            label = "JUMP",
                            testTag = "boss_btn_jump",
                            color = Color(0xFF2E7D32),
                            size = 62.dp
                        ) { engine.jump() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArcadeTapButton(
                            icon = Icons.Default.ArrowDownward,
                            label = "SLAM",
                            testTag = "boss_btn_slam",
                            color = Color(0xFFEF6C00),
                            size = 62.dp
                        ) { engine.slam() }
                        ArcadeTapButton(
                            icon = Icons.Default.Bolt,
                            label = "DASH",
                            testTag = "boss_btn_dash",
                            color = Color(0xFF00838F),
                            size = 62.dp
                        ) { engine.dash() }
                    }
                }
            }
        }

        // ---------------------------------------------------------- pause
        if (engine.paused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0E0714))
            ) {
                Surface(
                    color = Color(0xFF241A31),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.84f)
                        .border(2.5.dp, GOLD, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "PAUSED",
                            color = Color(0xFFFFF3E0),
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onPauseToggle,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("RESUME", fontWeight = FontWeight.Black)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onExit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D4C41)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (engine.isEscapeRift) "ABANDON RIFT" else "QUIT TO MENU", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------- results
        if (!engine.isEscapeRift &&
            (engine.runState == BossRunState.VICTORY || engine.runState == BossRunState.GAME_OVER)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xDD0E0714))
            ) {
                Surface(
                    color = Color(0xFF241A31),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.88f)
                        .border(2.5.dp, if (engine.runState == BossRunState.VICTORY) GOLD else Color(0xFFD50000), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (engine.runState == BossRunState.VICTORY) Icons.Default.Star
                            else Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (engine.runState == BossRunState.VICTORY) GOLD else Color(0xFFFF5252),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (engine.runState == BossRunState.VICTORY) "BOSS RUSH COMPLETE!" else "YOU WERE DEFEATED",
                            color = Color(0xFFFFF3E0),
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Bosses defeated: ${engine.bossesDefeated} / ${engine.totalBosses}",
                            color = Color(0xFFB39DDB),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Time: ${engine.elapsedTime.toInt()}s",
                            color = Color(0xFFB39DDB),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Score: ${engine.score}",
                            color = Color(0xFFFFD54F),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("RUN AGAIN", fontWeight = FontWeight.Black)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onExit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D4C41)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("MAIN MENU", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BossHealthPanel(
    boss: BossFighter,
    headerLabel: String,
    compact: Boolean
) {
    val animatedHp by animateFloatAsState(
        targetValue = boss.healthFraction,
        animationSpec = tween(durationMillis = 260),
        label = "bossHp-${boss.role}-${boss.bossId}"
    )
    val panelPadding = if (compact) 6.dp else 8.dp
    val nameSize = if (compact) 14.sp else 16.sp
    val labelSize = if (compact) 9.sp else 11.sp
    val detailSize = if (compact) 9.sp else 10.sp
    val topGap = if (compact) 3.dp else 5.dp
    val bottomGap = if (compact) 3.dp else 4.dp
    val barHeight = if (compact) 14.dp else 20.dp

    Surface(
        color = PANEL_DARK,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .border(1.5.dp, boss.type.accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = panelPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = boss.type.title,
                    color = Color(0xFFFFF3E0),
                    fontWeight = FontWeight.Black,
                    fontSize = nameSize,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = headerLabel,
                    color = boss.type.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = labelSize,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(topGap))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .background(Color(0xFF2B1B24), RoundedCornerShape(6.dp))
                    .border(2.dp, Color(0xFF140703), RoundedCornerShape(6.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedHp.coerceIn(0.001f, 1f))
                        .height(barHeight)
                        .background(
                            Brush.horizontalGradient(
                                listOf(boss.type.accent, Color(0xFFFF8A65))
                            ),
                            RoundedCornerShape(4.dp)
                        )
                )
                if (boss.flash > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = (boss.flash * 0.4f).coerceIn(0f, 0.4f)))
                    )
                }
            }
            Spacer(modifier = Modifier.height(bottomGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = boss.phaseLabel(),
                    color = Color(0xFFB0A0A8),
                    fontSize = detailSize,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "HP ${boss.hp.toInt()} / ${boss.maxHp.toInt()}",
                    color = Color(0xFFFFD54F),
                    fontSize = detailSize,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

private fun BossFighter.phaseLabel(): String = when {
    type == BossType.HUNTER_CHEESE && phase == 1 -> "SNIPER PHASE"
    type == BossType.HUNTER_CHEESE -> "SHOTGUN PHASE"
    type == BossType.PURSUER && phase == 1 -> "PHASE 1 — THE HUNT"
    type == BossType.PURSUER && phase == 2 -> "PHASE 2 — ENRAGED"
    type == BossType.PURSUER -> "FINAL PHASE — NO ESCAPE"
    enraged -> "PHASE 2 — ENRAGED"
    else -> "PHASE 1"
}

@Composable
private fun WeakWindowBadge() {
    Surface(
        color = Color(0xCC4E342E),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, GOLD, RoundedCornerShape(8.dp))
    ) {
        Text(
            text = "WEAK WINDOW — ATTACK!",
            color = Color(0xFFFFF176),
            fontWeight = FontWeight.Black,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}
