package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.engine.BossRushEngine
import com.example.game.model.BossFighter
import com.example.game.model.BossState
import com.example.game.model.BossType
import com.example.game.model.FightHazard
import com.example.game.model.FightHazardKind
import com.example.game.model.ParticleShape
import com.example.game.model.FighterPlayer
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val OUTLINE = Color(0xFF140703)
private val CRUST = Color(0xFFB5651D)
private val CRUST_DARK = Color(0xFF8D5A2B)
private val CHEESE = Color(0xFFFFD54F)
private val CHEESE_LIGHT = Color(0xFFFFE082)
private val CHEESE_DARK = Color(0xFFF2C14E)
private val PEPPERONI = Color(0xFFD32F2F)
private val PEPPERONI_RIM = Color(0xFFB71C1C)
private val FAT = Color(0xFFFFCDD2)
private val DANGER = Color(0xFFFF1744)

@Composable
fun BossRushCanvasView(
    engine: BossRushEngine,
    tick: Long,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        tick
        val shakeX = if (engine.screenShake > 0f) {
            (Random.nextFloat() - 0.5f) * engine.screenShake * 1.6f
        } else 0f
        val shakeY = if (engine.screenShake > 0f) {
            (Random.nextFloat() - 0.5f) * engine.screenShake * 1.6f
        } else 0f

        drawArenaBackground(engine, size.width, size.height)
        val zoom = (size.width / 720f).coerceIn(0.6f, 2.4f)
        val floorScreenY = size.height * 0.80f + shakeY

        withTransform({
            translate(left = size.width / 2f + shakeX, top = floorScreenY)
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
        }) {
            drawArenaBounds(engine)
            for (hazard in engine.hazards) drawHazard(engine, hazard)
            for (particle in engine.particles) {
                drawBattleParticle(
                    particle.x,
                    particle.y,
                    particle.color,
                    particle.size,
                    particle.shape,
                    (particle.life / particle.maxLife).coerceIn(0f, 1f)
                )
            }
            drawBattlePlayer(engine, engine.player)
            if (!engine.isEscapeRift) drawTauntCounterEffect(engine)
            for (b in engine.bosses) {
                drawBoss(engine, b)
            }
            for (b in engine.bosses) {
                if (b.laserActive) {
                    drawBossLaser(b)
                }
            }
        }

        if (engine.flash > 0f) {
            drawRect(Color(0xFFFFF3E0).copy(alpha = (engine.flash * 0.55f).coerceIn(0f, 0.55f)))
        }
        drawVignette(size.width, size.height)
    }
}

// ------------------------------------------------------------------ background

private fun DrawScope.drawArenaBackground(engine: BossRushEngine, w: Float, h: Float) {
    val accent = engine.boss?.type?.accent ?: Color(0xFFE0A33A)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF171021),
                Color(0xFF241A31),
                Color(0xFF2E1E3C)
            ),
            startY = 0f,
            endY = h
        ),
        size = Size(w, h)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(w / 2f, h * 0.62f),
            radius = w * 0.8f
        ),
        radius = w * 0.8f,
        center = Offset(w / 2f, h * 0.62f)
    )
    // Simple wall panels, cheap enough for every frame
    val panelColor = Color(0xFF3B2444).copy(alpha = 0.35f)
    val panelDark = Color(0xFF241A31).copy(alpha = 0.55f)
    for (i in 0 until 7) {
        val x = w * i / 7f
        drawRect(panelDark, Offset(x, 0f), Size(w / 14f, h))
        drawRect(panelColor, Offset(x + w / 14f + 3f, 0f), Size(w / 90f, h))
    }
    drawRect(Color(0xFFFFB300).copy(alpha = 0.35f), Offset(0f, h * 0.80f - 3f), Size(w, 3f))
}

private fun DrawScope.drawArenaBounds(engine: BossRushEngine) {
    // Side walls
    drawRect(Color(0xFF180E20), Offset(-400f, -800f), Size(50f, 800f))
    drawRect(Color(0xFF180E20), Offset(350f, -800f), Size(50f, 800f))
    drawLine(Color(0xFF0E0714), Offset(-350f, -800f), Offset(-350f, 0f), strokeWidth = 5f)
    drawLine(Color(0xFF0E0714), Offset(350f, -800f), Offset(350f, 0f), strokeWidth = 5f)
    // Ceiling strip
    drawRect(Color(0xFF180E20), Offset(-400f, -800f), Size(800f, 30f))
    // Floor
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF3B2444), Color(0xFF180E20)),
            startY = 0f,
            endY = 340f
        ),
        topLeft = Offset(-400f, 0f),
        size = Size(800f, 340f)
    )
    drawRect(Color(0xFFFFB300), Offset(-400f, -4f), Size(800f, 7f))
    drawRect(Color(0xFF8A5A00), Offset(-400f, 3f), Size(800f, 4f))
    val accent = engine.boss?.type?.accent ?: CHEESE
    drawLine(accent.copy(alpha = 0.4f), Offset(-350f, -6f), Offset(350f, -6f), strokeWidth = 2f)
    // Exit-less arena: small floor decorations
    for (i in -3..3) {
        drawOval(
            color = Color(0xFF0D0612).copy(alpha = 0.35f),
            topLeft = Offset(i * 100f - 32f, 24f),
            size = Size(64f, 14f)
        )
    }
}

private fun DrawScope.drawVignette(w: Float, h: Float) {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xAA000000)),
            center = Offset(w / 2f, h * 0.55f),
            radius = w * 0.85f
        ),
        size = Size(w, h)
    )
}

// ------------------------------------------------------------------ player

private fun DrawScope.drawBattlePlayer(engine: BossRushEngine, p: FighterPlayer) {
    val cx = p.x
    val feet = p.y
    val facing = if (p.facingRight) 1f else -1f
    val bob = if (p.grounded && kotlin.math.abs(p.vx) > 20f) sin(p.runCycle * 2f) * 3f else 0f
    val taunting = !engine.isEscapeRift && p.tauntAnim > 0f

    drawOval(
        color = Color.Black.copy(alpha = 0.35f),
        topLeft = Offset(cx - 28f, feet - 7f),
        size = Size(56f, 14f)
    )

    if (taunting) {
        val pulse = (sin(p.tauntAnim * 34f) + 1f) * 0.5f
        drawCircle(
            Color(0x4400E5FF),
            48f + pulse * 6f,
            Offset(cx, feet - 34f),
            style = Stroke(5f)
        )
        drawCircle(
            Color(0x55FFD54F),
            56f + pulse * 8f,
            Offset(cx, feet - 34f),
            style = Stroke(3f)
        )
    }

    if (p.dashTime > 0f) {
        for (i in 1..3) {
            drawCircle(
                Color(0xFF00E5FF).copy(alpha = 0.10f + i * 0.05f),
                22f,
                Offset(cx - facing * i * 22f, feet - 28f)
            )
        }
    }

    // Legs
    val legSwing = if (p.grounded) sin(p.runCycle) * 9f else 6f
    drawThickLine(
        listOf(Offset(cx - 7f, feet - 16f), Offset(cx - 7f + legSwing * facing, feet - 1f)),
        7f,
        Color(0xFF212121),
        2.5f
    )
    drawThickLine(
        listOf(Offset(cx + 7f, feet - 16f), Offset(cx + 7f - legSwing * facing, feet - 1f)),
        7f,
        Color(0xFF212121),
        2.5f
    )

    // Body
    orr(cx, feet - 34f + bob, 34f, 28f, 7f, Color(0xFFFAFAFA))
    orr(cx, feet - 20f + bob, 28f, 15f, 4f, Color(0xFF212121))
    // Scarf
    drawRoundRect(
        color = Color(0xFFC62828),
        topLeft = Offset(cx - 12f, feet - 51f + bob),
        size = Size(24f, 7f),
        cornerRadius = CornerRadius(3f, 3f)
    )

    // Chef hat
    val hatTilt = if (p.dashTime > 0f) -facing * 8f else 0f
    orr(cx + hatTilt, feet - 60f + bob, 32f, 18f, 8f, Color.White)
    oc(cx - 8f + hatTilt, feet - 62f + bob, 9f, Color.White)
    oc(cx + 8f + hatTilt, feet - 62f + bob, 9f, Color.White)

    // Face
    val eyeY = feet - 40f + bob
    oc(cx - 6f, eyeY, 5.5f, Color.White, 2f)
    oc(cx + 6f, eyeY, 5.5f, Color.White, 2f)
    drawCircle(Color.Black, 2.6f, Offset(cx - 6f + facing * 1.5f, eyeY))
    drawCircle(Color.Black, 2.6f, Offset(cx + 6f + facing * 1.5f, eyeY))
    drawThickLine(
        listOf(Offset(cx - 9f, feet - 31f + bob), Offset(cx + 9f, feet - 31f + bob)),
        4f,
        Color(0xFF1E1E1E),
        1.5f
    )

    if (taunting) {
        val shrug = sin(p.tauntAnim * 26f) * 4f
        val leftHand = Offset(cx - 36f, feet - 42f + bob + shrug)
        val rightHand = Offset(cx + 36f, feet - 42f + bob - shrug)
        drawThickLine(
            listOf(Offset(cx - 14f, feet - 35f + bob), leftHand),
            7f,
            Color(0xFFFFE0B2),
            2.5f
        )
        drawThickLine(
            listOf(Offset(cx + 14f, feet - 35f + bob), rightHand),
            7f,
            Color(0xFFFFE0B2),
            2.5f
        )
        drawCircle(Color.White, 7f, leftHand)
        drawCircle(Color.White, 7f, rightHand)
        drawCircle(Color(0xFFFFD54F), 3.5f, leftHand)
        drawCircle(Color(0xFFFFD54F), 3.5f, rightHand)
    }

    // Attack arm + swipe
    if (p.attackAnim > 0f) {
        val progress = 1f - p.attackAnim / 0.2f
        drawThickLine(
            listOf(
                Offset(cx + facing * 10f, feet - 36f + bob),
                Offset(cx + facing * 48f, feet - 42f + bob)
            ),
            8f,
            Color(0xFFFFE0B2),
            2.5f
        )
        drawArc(
            color = Color(0xFFFFF176).copy(alpha = 0.8f - progress * 0.5f),
            startAngle = if (p.facingRight) -70f else 110f,
            sweepAngle = if (p.facingRight) 100f else -100f,
            useCenter = false,
            topLeft = Offset(cx - 62f, feet - 96f + bob),
            size = Size(124f, 124f),
            style = Stroke(width = 8f, cap = StrokeCap.Round)
        )
        drawCircle(
            Color(0xFFFFF59D).copy(alpha = 0.9f - progress * 0.4f),
            10f,
            Offset(cx + facing * 52f, feet - 44f + bob)
        )
    }

    if (p.slamDive) {
        drawLine(Color(0xFFFFF176).copy(alpha = 0.6f), Offset(cx, feet - 80f), Offset(cx, feet - 150f), strokeWidth = 5f)
        drawLine(Color(0xFFFFF176).copy(alpha = 0.35f), Offset(cx - 14f, feet - 70f), Offset(cx - 14f, feet - 120f), strokeWidth = 3f)
        drawLine(Color(0xFFFFF176).copy(alpha = 0.35f), Offset(cx + 14f, feet - 70f), Offset(cx + 14f, feet - 120f), strokeWidth = 3f)
        if (!engine.isEscapeRift) {
            drawLine(Color(0xFFFFD54F), Offset(cx, feet + 6f), Offset(cx, feet + 38f), strokeWidth = 6f)
            drawLine(Color(0xFFFFD54F), Offset(cx - 16f, feet + 22f), Offset(cx, feet + 40f), strokeWidth = 6f)
            drawLine(Color(0xFFFFD54F), Offset(cx + 16f, feet + 22f), Offset(cx, feet + 40f), strokeWidth = 6f)
            drawCircle(
                Color(0x66FFD54F),
                30f,
                Offset(cx, feet - 6f),
                style = Stroke(4f)
            )
        }
    }

    if (p.invuln > 0f) {
        drawCircle(Color(0x8800E5FF), 42f, Offset(cx, feet - 30f), style = Stroke(4f))
    }
    if (p.hitFlash > 0f) {
        drawCircle(Color(0x66FF1744), 34f, Offset(cx, feet - 30f))
    }
}

private fun DrawScope.drawTauntCounterEffect(engine: BossRushEngine) {
    if (engine.tauntCounterTimer <= 0f) return
    val progress = (engine.tauntCounterTimer / 0.65f).coerceIn(0f, 1f)
    val cx = engine.player.x
    val cy = engine.player.y - 34f
    val radius = 52f + (1f - progress) * 46f
    drawCircle(
        Color(0xFFFFF176).copy(alpha = progress * 0.85f),
        radius,
        Offset(cx, cy),
        style = Stroke(5f)
    )
    drawCircle(
        Color(0xFFFFD54F).copy(alpha = progress * 0.45f),
        radius + 10f,
        Offset(cx, cy),
        style = Stroke(2.5f)
    )
    for (i in 0 until 8) {
        val angle = (i / 8f) * (PI * 2f).toFloat() + (1f - progress) * 2.4f
        val inner = radius + 6f
        val outer = radius + 22f
        drawLine(
            Color(0xFFFFF59D).copy(alpha = progress * 0.8f),
            Offset(cx + cos(angle) * inner, cy + sin(angle) * inner),
            Offset(cx + cos(angle) * outer, cy + sin(angle) * outer),
            strokeWidth = 3f
        )
    }
}

// ------------------------------------------------------------------ bosses

private fun DrawScope.drawBoss(engine: BossRushEngine, b: BossFighter) {
    when (b.type) {
        BossType.PEPPERONI -> drawPepperoni(engine, b)
        BossType.HUNTER_CHEESE -> drawHunterCheese(engine, b)
        BossType.DOX -> drawDox(engine, b)
        BossType.ANTI_CHEF -> drawAntiChef(engine, b)
        BossType.PURSUER -> drawPursuerBoss(engine, b)
    }
    if (b.flash > 0f) {
        drawCircle(
            Color.White.copy(alpha = (b.flash * 0.35f).coerceIn(0f, 0.35f)),
            bossFlashRadius(b),
            Offset(b.x, bossCenterY(b))
        )
    }
    if (b.isWeak && b.state != BossState.DEFEATED) {
        drawCircle(
            Color(0x55FFD54F),
            bossFlashRadius(b) + 14f,
            Offset(b.x, bossCenterY(b)),
            style = Stroke(4f)
        )
    }
    if (b.state == BossState.TELEGRAPH) {
        drawWarningBadge(b.x, bossTopY(b) - 16f, b.type.accent, b.animTimer)
    }
    if (b.state == BossState.STUNNED) {
        drawBossStunEffect(b)
    }
    if (b.state == BossState.DEFEATED) {
        val fade = (b.stateTimer / 2.3f).coerceIn(0f, 1f)
        if (fade < 1f) {
            drawCircle(
                Color(0xFF000000).copy(alpha = (1f - fade) * 0.35f),
                bossFlashRadius(b) * (1.4f - fade * 0.4f),
                Offset(b.x, bossCenterY(b))
            )
        }
    }
}

private fun DrawScope.drawBossStunEffect(b: BossFighter) {
    val cx = b.x
    val cy = bossTopY(b) + 16f
    val pulse = (sin(b.animTimer * 10f) + 1f) * 0.5f
    drawCircle(
        Color(0x44FFD54F),
        bossFlashRadius(b) + 10f,
        Offset(cx, bossCenterY(b)),
        style = Stroke(4f)
    )
    for (i in 0 until 3) {
        val angle = b.animTimer * 3.4f + i * (PI * 2f / 3f).toFloat()
        val starX = cx + cos(angle) * (34f + pulse * 5f)
        val starY = cy + sin(angle) * 11f
        val star = Path().apply {
            moveTo(starX, starY - 8f)
            lineTo(starX + 2.4f, starY - 2.4f)
            lineTo(starX + 8f, starY)
            lineTo(starX + 2.4f, starY + 2.4f)
            lineTo(starX, starY + 8f)
            lineTo(starX - 2.4f, starY + 2.4f)
            lineTo(starX - 8f, starY)
            lineTo(starX - 2.4f, starY - 2.4f)
            close()
        }
        drawPath(star, Color(0xFFFFF176))
        drawCircle(Color(0x88FFFFFF), 2f, Offset(starX - 1f, starY - 2f))
    }
}

private fun bossCenterY(b: BossFighter): Float = when (b.type) {
    BossType.PEPPERONI -> -110f
    BossType.HUNTER_CHEESE -> -170f
    BossType.DOX -> -130f
    BossType.ANTI_CHEF -> -120f
    BossType.PURSUER -> -128f
}

private fun bossFlashRadius(b: BossFighter): Float = when (b.type) {
    BossType.PEPPERONI -> 100f
    BossType.HUNTER_CHEESE -> 78f
    BossType.DOX -> 84f
    BossType.ANTI_CHEF -> 84f
    BossType.PURSUER -> 104f
}

private fun bossTopY(b: BossFighter): Float = when (b.type) {
    BossType.PEPPERONI -> -246f
    BossType.HUNTER_CHEESE -> -250f
    BossType.DOX -> -220f
    BossType.ANTI_CHEF -> -248f
    BossType.PURSUER -> -240f
}

// ---- PEPPERONI -----------------------------------------------------------

private fun DrawScope.drawPepperoni(engine: BossRushEngine, b: BossFighter) {
    val cx = b.x
    val bob = sin(b.walkPhase) * 2.5f
    val enraged = b.enraged
    if (enraged) {
        drawCircle(Color(0x33FF1744), 190f, Offset(cx, -120f))
    }
    drawOval(Color.Black.copy(alpha = 0.4f), Offset(cx - 92f, -16f), Size(184f, 32f))

    // Short crust legs
    orr(cx - 30f, -14f, 34f, 24f, 8f, CRUST)
    orr(cx + 30f, -14f, 34f, 24f, 8f, CRUST)
    drawLine(OUTLINE, Offset(cx - 42f, -2f), Offset(cx - 18f, -2f), strokeWidth = 4f)
    drawLine(OUTLINE, Offset(cx + 18f, -2f), Offset(cx + 42f, -2f), strokeWidth = 4f)

    // Arms and fists
    val slamWindup = b.state == BossState.TELEGRAPH && b.action == 1
    val slamDown = b.state == BossState.ATTACKING && b.action == 1
    val fistLift = when {
        slamWindup -> 120f
        slamDown -> 38f
        else -> 62f
    }
    for (side in listOf(-1f, 1f)) {
        val shoulder = Offset(cx + side * 78f, -128f + bob)
        val fist = Offset(cx + side * 100f, -fistLift)
        drawThickLine(listOf(shoulder, fist), 24f, CRUST, 4f)
        oc(fist.x, fist.y, 26f, PEPPERONI, 4f)
        drawCircle(PEPPERONI_RIM, 17f, fist, style = Stroke(5f))
        drawOval(FAT, Offset(fist.x - 9f, fist.y - 8f), Size(11f, 7f))
    }

    // Three pepperoni discs
    pepperoniDisc(cx, -62f + bob, 64f)
    pepperoniDisc(cx, -132f + bob, 52f)
    pepperoniDisc(cx, -190f + bob, 40f)

    // Face on the top disc
    val faceY = -196f + bob
    oc(cx - 15f, faceY, 10f, Color(0xFFFFF3E0), 3f)
    oc(cx + 15f, faceY, 10f, Color(0xFFFFF3E0), 3f)
    drawCircle(Color.Black, 4.5f, Offset(cx - 13f, faceY))
    drawCircle(Color.Black, 4.5f, Offset(cx + 17f, faceY))
    drawThickLine(
        listOf(Offset(cx - 27f, faceY - 16f), Offset(cx - 9f, faceY - 12f)),
        5f,
        CRUST_DARK,
        2f
    )
    drawThickLine(
        listOf(Offset(cx + 27f, faceY - 16f), Offset(cx + 9f, faceY - 12f)),
        5f,
        CRUST_DARK,
        2f
    )

    // Crust mouth with teeth on the middle disc
    orr(cx, -112f + bob, 62f, 24f, 8f, CRUST_DARK)
    for (i in -2..2) {
        drawRoundRect(
            color = Color(0xFFFFF3E0),
            topLeft = Offset(cx + i * 12f - 4f, -120f + bob),
            size = Size(8f, 12f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }

    // Grease bead telegraph
    if (b.state == BossState.TELEGRAPH && b.action == 1) {
        val swell = (1f - (b.stateTimer / 0.8f)).coerceIn(0f, 1f)
        val beadR = 6f + swell * 13f
        drawLine(OUTLINE, Offset(cx, -232f + bob), Offset(cx, -222f + bob), strokeWidth = 2f)
        oc(cx, -238f + bob, beadR, CHEESE_LIGHT, 3f)
        drawCircle(Color.White.copy(alpha = 0.7f), beadR * 0.35f, Offset(cx - beadR * 0.3f, -240f + bob))
    }
    // Grease sheen
    drawArc(
        Color(0x66FFE082),
        startAngle = 210f,
        sweepAngle = 80f,
        useCenter = false,
        topLeft = Offset(cx - 48f, -80f),
        size = Size(96f, 40f),
        style = Stroke(4f)
    )
}

private fun DrawScope.pepperoniDisc(cx: Float, cy: Float, r: Float) {
    drawCircle(OUTLINE, r + 5f, Offset(cx, cy))
    drawCircle(PEPPERONI_RIM, r, Offset(cx, cy))
    drawCircle(PEPPERONI, r * 0.88f, Offset(cx, cy))
    drawCircle(PEPPERONI_RIM.copy(alpha = 0.8f), r * 0.96f, Offset(cx, cy), style = Stroke(5f))
    val spots = listOf(
        Offset(-0.42f, -0.22f), Offset(0.30f, -0.36f), Offset(0.52f, 0.12f),
        Offset(-0.18f, 0.30f), Offset(-0.58f, 0.18f), Offset(0.12f, 0.02f)
    )
    for (s in spots) {
        drawOval(
            FAT,
            Offset(cx + s.x * r - r * 0.14f, cy + s.y * r - r * 0.08f),
            Size(r * 0.28f, r * 0.16f)
        )
    }
    drawArc(
        Color(0x55FFCDD2),
        startAngle = 200f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
        size = Size(r * 1.44f, r * 1.44f),
        style = Stroke(4f)
    )
}

// ---- HUNTER CHEESE ------------------------------------------------------

private fun DrawScope.drawHunterCheese(engine: BossRushEngine, b: BossFighter) {
    val cx = b.x
    val hover = -104f + sin(b.animTimer * 2.2f) * 8f
    drawOval(Color.Black.copy(alpha = 0.3f), Offset(cx - 50f, -14f), Size(100f, 26f))

    // Melted mozzarella cloak
    val cloak = Path().apply {
        moveTo(cx - 48f, hover - 108f)
        quadraticTo(cx - 92f, hover - 30f, cx - 72f, -6f)
        lineTo(cx - 56f, -2f)
        lineTo(cx - 48f, -18f)
        lineTo(cx - 34f, -4f)
        lineTo(cx - 22f, -20f)
        lineTo(cx - 8f, -3f)
        lineTo(cx + 6f, -19f)
        lineTo(cx + 20f, -2f)
        lineTo(cx + 34f, -18f)
        lineTo(cx + 48f, -4f)
        lineTo(cx + 66f, -2f)
        quadraticTo(cx + 94f, hover - 34f, cx + 48f, hover - 108f)
        close()
    }
    drawPath(cloak, OUTLINE, style = Stroke(10f))
    drawPath(cloak, CHEESE_DARK)
    val innerCloak = Path().apply {
        moveTo(cx - 30f, hover - 96f)
        quadraticTo(cx - 62f, hover - 26f, cx - 40f, -8f)
        lineTo(cx - 26f, -16f)
        lineTo(cx - 10f, -2f)
        lineTo(cx + 4f, -18f)
        lineTo(cx + 20f, -4f)
        lineTo(cx + 40f, -10f)
        quadraticTo(cx + 62f, hover - 30f, cx + 30f, hover - 96f)
        close()
    }
    drawPath(innerCloak, CHEESE)

    // Cloak strands (lift while aiming)
    val lifted = b.state == BossState.TELEGRAPH || b.state == BossState.ATTACKING
    for (i in 0 until 5) {
        val sx = cx - 34f + i * 17f
        val sway = sin(b.animTimer * 2.4f + i) * 4f
        val endY = if (lifted) -46f - i * 4f else -6f
        drawThickLine(
            listOf(Offset(sx, hover - 34f), Offset(sx + sway, endY)),
            4f,
            if (i % 2 == 0) CHEESE_DARK else CHEESE_LIGHT,
            2f
        )
    }

    // Hood + face
    oc(cx, hover - 150f, 44f, Color(0xFF33213D), 4f)
    drawCircle(Color(0xFF24162E), 34f, Offset(cx, hover - 148f))
    // Crust brim
    orr(cx, hover - 184f, 118f, 14f, 7f, CRUST, 3.5f)
    // Cheese-slice crown
    val crown = Path().apply {
        moveTo(cx + 6f, hover - 206f)
        lineTo(cx + 32f, hover - 246f)
        lineTo(cx + 44f, hover - 194f)
        close()
    }
    drawPath(crown, OUTLINE, style = Stroke(9f))
    drawPath(crown, CHEESE_LIGHT)
    drawCircle(CHEESE_DARK, 4f, Offset(cx + 28f, hover - 214f))
    drawCircle(CHEESE_DARK, 3f, Offset(cx + 34f, hover - 228f))
    drawCircle(OUTLINE, 2.2f, Offset(cx + 30f, hover - 216f))

    // Single scope-lens eye
    val lensX = cx + (if (b.facingRight) 12f else -12f)
    oc(lensX, hover - 154f, 16f, Color(0xFF2B1D35), 3f)
    drawCircle(Color(0xFF4E342E), 12f, Offset(lensX, hover - 154f))
    drawCircle(DANGER, 8.5f, Offset(lensX, hover - 154f))
    drawCircle(
        Color(0xFFFF8A80).copy(alpha = if (lifted) 0.9f else 0.55f),
        4.5f,
        Offset(lensX, hover - 154f)
    )
    drawCircle(Color.White, 2.2f, Offset(lensX - 2.5f, hover - 158f))

    // Rifle, aimed at the locked point or the player
    val targetX = if (b.state == BossState.TELEGRAPH || b.state == BossState.ATTACKING) b.aimX else engine.player.x
    val targetY = if (b.state == BossState.TELEGRAPH || b.state == BossState.ATTACKING) b.aimY else engine.player.y - 28f
    val gunX = cx
    val gunY = hover - 160f
    val angleDeg = Math.toDegrees(atan2(targetY - gunY, targetX - gunX).toDouble()).toFloat()
    withTransform({
        translate(left = gunX, top = gunY)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
    }) {
        rifleDraw(b.weapon == 2)
    }

    // Ammo glow when charging the shot
    if (b.state == BossState.TELEGRAPH && b.action == 1) {
        val pulse = (sin(b.animTimer * 18f) + 1f) * 0.5f
        drawCircle(DANGER.copy(alpha = 0.25f + pulse * 0.3f), 14f, Offset(cx, gunY))
    }
}

private fun DrawScope.rifleDraw(shotgun: Boolean) {
    if (shotgun) {
        // Crust stock
        drawRoundRect(CRUST, Offset(-46f, -9f), Size(44f, 18f), CornerRadius(7f, 7f))
        drawRoundRect(OUTLINE, Offset(-48f, -11f), Size(48f, 22f), CornerRadius(8f, 8f), style = Stroke(4f))
        // Double cheese barrels
        drawRoundRect(CHEESE_LIGHT, Offset(-8f, -9f), Size(78f, 8f), CornerRadius(4f, 4f))
        drawRoundRect(CHEESE, Offset(-8f, 1f), Size(78f, 8f), CornerRadius(4f, 4f))
        for (x in listOf(8f, 26f, 44f, 60f)) {
            drawCircle(CRUST_DARK, 2.6f, Offset(x, -5f))
            drawCircle(CRUST_DARK, 2.6f, Offset(x + 6f, 5f))
        }
        drawRoundRect(OUTLINE, Offset(-10f, -11f), Size(82f, 22f), CornerRadius(6f, 6f), style = Stroke(3f))
        // Scope
        drawRoundRect(Color(0xFF4E342E), Offset(-12f, -21f), Size(34f, 9f), CornerRadius(4f, 4f))
        drawCircle(DANGER, 3.5f, Offset(20f, -16.5f))
        // Trigger guard
        drawCircle(OUTLINE, 7f, Offset(-20f, 12f), style = Stroke(3f))
    } else {
        // Long cheese sniper rifle
        drawRoundRect(CRUST, Offset(-58f, -9f), Size(50f, 18f), CornerRadius(7f, 7f))
        drawRoundRect(OUTLINE, Offset(-60f, -11f), Size(55f, 22f), CornerRadius(8f, 8f), style = Stroke(4f))
        drawRoundRect(CHEESE_LIGHT, Offset(-10f, -7f), Size(132f, 14f), CornerRadius(6f, 6f))
        drawRoundRect(OUTLINE, Offset(-12f, -9f), Size(136f, 18f), CornerRadius(7f, 7f), style = Stroke(3f))
        for (x in listOf(10f, 34f, 58f, 82f, 106f)) {
            drawCircle(CHEESE_DARK, 2.8f, Offset(x, -2f))
            drawCircle(OUTLINE, 1.2f, Offset(x, -2f))
        }
        // Scope
        drawRoundRect(Color(0xFF4E342E), Offset(-4f, -23f), Size(56f, 11f), CornerRadius(5f, 5f))
        drawCircle(DANGER, 4f, Offset(46f, -17.5f))
        drawCircle(Color(0xFFFF8A80), 1.6f, Offset(44f, -18.5f))
        // Bipod
        drawThickLine(listOf(Offset(86f, 7f), Offset(72f, 30f)), 3f, CRUST, 1.5f)
        drawThickLine(listOf(Offset(92f, 7f), Offset(104f, 30f)), 3f, CRUST, 1.5f)
        // Muzzle
        drawRoundRect(CRUST, Offset(118f, -11f), Size(10f, 22f), CornerRadius(4f, 4f))
    }
}

// ---- DOX ----------------------------------------------------------------

private fun DrawScope.drawDox(engine: BossRushEngine, b: BossFighter) {
    val jitterX = if (b.jitter > 0f) sin(b.animTimer * 46f) * 5f * b.jitter else 0f
    val jitterY = if (b.jitter > 0f) cos(b.animTimer * 39f) * 4f * b.jitter else 0f
    val cx = b.x + jitterX
    val hover = -52f + sin(b.animTimer * 2.4f) * 6f + jitterY
    val facing = if (b.facingRight) 1f else -1f
    drawOval(Color.Black.copy(alpha = 0.3f), Offset(cx - 46f, -12f), Size(92f, 22f))

    // Marionette strings
    for (i in -1..1) {
        val sx = cx + i * 26f
        drawLine(
            Color(0xFFE0A33A).copy(alpha = 0.35f),
            Offset(sx, -620f),
            Offset(sx, hover - 130f),
            strokeWidth = 2f
        )
        drawCircle(Color(0xFFE0A33A).copy(alpha = 0.5f), 3f, Offset(sx, hover - 130f))
    }

    // Gold cape
    val cape = Path().apply {
        moveTo(cx - 30f, hover - 96f)
        quadraticTo(cx - 88f, hover - 48f, cx - 74f, -10f)
        lineTo(cx - 48f, -18f)
        lineTo(cx - 20f, -6f)
        quadraticTo(cx, -22f, cx + 22f, -6f)
        lineTo(cx + 54f, -18f)
        quadraticTo(cx + 90f, hover - 50f, cx + 30f, hover - 96f)
        close()
    }
    drawPath(cape, OUTLINE, style = Stroke(9f))
    drawPath(cape, Color(0xFFE0A33A))
    drawPath(
        Path().apply {
            moveTo(cx - 20f, hover - 84f)
            quadraticTo(cx - 58f, hover - 30f, cx - 30f, -22f)
            lineTo(cx - 8f, -30f)
            lineTo(cx + 14f, -18f)
            quadraticTo(cx + 56f, hover - 34f, cx + 20f, hover - 84f)
            close()
        },
        Color(0xFFB47E22)
    )

    // Legs and suit
    orr(cx - 15f, -22f, 22f, 30f, 7f, Color(0xFF2C3A85))
    orr(cx + 15f, -22f, 22f, 30f, 7f, Color(0xFF2C3A85))
    orr(cx, -66f + hover * 0.06f, 62f, 58f, 17f, Color(0xFF3A4CA8))
    drawLine(OUTLINE, Offset(cx, -92f), Offset(cx, -42f), strokeWidth = 2f)
    for (by in listOf(-78f, -66f, -54f)) {
        oc(cx, by, 3.2f, Color(0xFFE0A33A), 1.5f)
    }

    // Arms / finger gun
    val gunArm = (b.state == BossState.TELEGRAPH || b.state == BossState.ATTACKING) && b.action == 1
    val armAngle = atan2((engine.player.y - 34f) - (hover - 74f), engine.player.x - cx)
    if (gunArm) {
        val handX = cx + cos(armAngle) * 58f
        val handY = hover - 74f + sin(armAngle) * 58f
        drawThickLine(listOf(Offset(cx + facing * 24f, hover - 74f), Offset(handX, handY)), 13f, Color(0xFF3A4CA8), 3f)
        oc(handX, handY, 11f, Color(0xFFFDF6EC), 3f)
        val fingerX = handX + cos(armAngle) * 24f
        val fingerY = handY + sin(armAngle) * 24f
        drawThickLine(listOf(Offset(handX, handY), Offset(fingerX, fingerY)), 6f, Color(0xFFFDF6EC), 2f)
        drawCircle(DANGER.copy(alpha = 0.65f), 4f, Offset(fingerX, fingerY))
    } else {
        drawThickLine(
            listOf(Offset(cx - facing * 26f, hover - 76f), Offset(cx - facing * 40f, hover - 46f)),
            13f,
            Color(0xFF3A4CA8),
            3f
        )
        oc(cx - facing * 42f, hover - 42f, 11f, Color(0xFFFDF6EC), 3f)
        drawThickLine(
            listOf(Offset(cx + facing * 26f, hover - 76f), Offset(cx + facing * 38f, hover - 40f)),
            13f,
            Color(0xFF3A4CA8),
            3f
        )
        oc(cx + facing * 40f, hover - 37f, 11f, Color(0xFFFDF6EC), 3f)
    }

    // Big mascot head
    orr(cx, hover - 132f, 90f, 78f, 27f, Color(0xFFF6E7C8), 4f)
    // Toque
    orr(cx, hover - 184f, 96f, 16f, 7f, Color(0xFFFFF7E6), 3.5f)
    drawRoundRect(
        color = Color(0xFFE0A33A),
        topLeft = Offset(cx - 48f, hover - 183f),
        size = Size(96f, 7f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    oc(cx - 26f, hover - 202f, 20f, Color(0xFFFFF7E6), 3f)
    oc(cx + 4f, hover - 208f, 24f, Color(0xFFFFF7E6), 3f)
    oc(cx + 32f, hover - 198f, 17f, Color(0xFFFFF7E6), 3f)

    // Uneven eyes
    oc(cx - 16f, hover - 140f, 12f, Color(0xFFFFF7E6), 3f)
    oc(cx + 18f, hover - 138f, 9.5f, Color(0xFFFFF7E6), 3f)
    drawCircle(Color(0xFF2A1B12), 5.2f, Offset(cx - 15f, hover - 139f))
    drawCircle(Color(0xFF2A1B12), 4.4f, Offset(cx + 19f, hover - 137f))
    drawCircle(Color.White, 1.8f, Offset(cx - 17f, hover - 142f))
    drawCircle(Color.White, 1.4f, Offset(cx + 17f, hover - 140f))

    // Off-centre droopy nose
    drawOval(
        Color(0xFFD9B38C),
        Offset(cx + 4f, hover - 129f),
        Size(15f, 11f)
    )
    drawOval(
        Color(0xFF8D6E63),
        Offset(cx + 6f, hover - 127f),
        Size(6f, 4f)
    )

    // Wide laugh with bucktooth and tongue
    drawOval(
        Color(0xFF3B1F1F),
        Offset(cx - 24f, hover - 120f),
        Size(48f, 20f)
    )
    drawOval(
        Color(0xFFE57373),
        Offset(cx - 12f, hover - 107f),
        Size(24f, 8f)
    )
    drawRoundRect(
        color = Color(0xFFFFF7E6),
        topLeft = Offset(cx - 5f, hover - 119f),
        size = Size(11f, 11f),
        cornerRadius = CornerRadius(2f, 2f)
    )
    drawCircle(Color(0xFFE8A08A).copy(alpha = 0.5f), 6f, Offset(cx - 30f, hover - 126f))
    drawCircle(Color(0xFFE8A08A).copy(alpha = 0.5f), 6f, Offset(cx + 32f, hover - 124f))

    // Glitch marks while jittering
    if (b.jitter > 0.2f) {
        drawRect(
            Color(0xFF00E5FF).copy(alpha = 0.25f * b.jitter),
            Offset(cx - 50f, hover - 150f),
            Size(100f, 4f)
        )
        drawRect(
            Color(0xFFFF1744).copy(alpha = 0.18f * b.jitter),
            Offset(cx - 44f, hover - 90f),
            Size(88f, 3f)
        )
    }
}

// ---- ANTI-CHEF ----------------------------------------------------------

private fun DrawScope.drawAntiChef(engine: BossRushEngine, b: BossFighter) {
    val cx = b.x + if (b.jitter > 0f) sin(b.animTimer * 40f) * 3f * b.jitter else 0f
    val feet = 0f
    val facing = if (b.facingRight) 1f else -1f
    val tilt = b.headTilt * 14f * facing
    drawOval(Color.Black.copy(alpha = 0.4f), Offset(cx - 42f, -12f), Size(84f, 20f))

    // Trailing apron straps
    for (side in listOf(-1f, 1f)) {
        val sway = sin(b.animTimer * 2.2f + side) * 7f
        drawThickLine(
            listOf(
                Offset(cx + side * 12f, -50f),
                Offset(cx + side * 28f, -26f),
                Offset(cx + side * 38f + sway, -2f)
            ),
            3.5f,
            Color(0xFFE4DED2),
            1.5f
        )
    }

    // Legs and boots
    for (side in listOf(-1f, 1f)) {
        drawThickLine(
            listOf(Offset(cx + side * 12f, -36f), Offset(cx + side * 14f, -10f)),
            11f,
            Color(0xFF1C1C1C),
            3f
        )
        orr(cx + side * 18f, -6f, 26f, 10f, 4f, Color(0xFF0E0E0E), 2.5f)
    }

    // Jacket
    orr(cx, -64f, 66f, 58f, 17f, Color(0xFF1F1F1F), 3.5f)
    drawLine(Color(0xFF3A3A3A), Offset(cx - 15f, -86f), Offset(cx - 22f, -76f), strokeWidth = 2f)
    drawLine(Color(0xFF3A3A3A), Offset(cx + 15f, -86f), Offset(cx + 22f, -76f), strokeWidth = 2f)

    // Apron with the approved dark stain
    orr(cx, -50f, 50f, 40f, 9f, Color(0xFFEDE7DC), 2.5f)
    orr(cx, -77f, 28f, 26f, 6f, Color(0xFFEDE7DC), 2.5f)
    val stain = Path().apply {
        moveTo(cx - 16f, -42f)
        lineTo(cx - 11f, -31f)
        lineTo(cx - 2f, -37f)
        lineTo(cx + 6f, -29f)
        lineTo(cx - 4f, -24f)
        lineTo(cx - 17f, -28f)
        close()
    }
    drawPath(stain, Color(0xFF7A1B1B))
    drawCircle(Color(0xFF5E1111), 3f, Offset(cx - 8f, -33f))

    // Long lagging arms
    val attackReach = b.state == BossState.TELEGRAPH || b.state == BossState.ATTACKING
    for (side in listOf(-1f, 1f)) {
        val lag = sin(b.animTimer * 2.6f - 0.9f + side) * 5f
        val handX = cx + side * (if (attackReach && side * facing > 0f) 68f else 46f)
        val handY = -30f + lag
        drawThickLine(
            listOf(Offset(cx + side * 33f, -84f), Offset(cx + side * 41f, -55f), Offset(handX, handY)),
            11f,
            Color(0xFF1C1C1C),
            3f
        )
        oc(handX, handY, 11.5f, Color(0xFFD9C3A5), 3f)
        for (k in 0..3) {
            drawCircle(Color(0xFFC4AB8D), 2.2f, Offset(handX - 5f + k * 3.4f, handY - 7f))
        }
    }

    // Head, tilted before moving
    withTransform({
        rotate(degrees = tilt, pivot = Offset(cx, -120f))
    }) {
        orr(cx, -146f, 62f, 52f, 16f, Color(0xFFD9C3A5), 3.5f)
        // Hollow eyes and run-off stains
        for (side in listOf(-1f, 1f)) {
            drawOval(
                Color(0xFF0B0705),
                Offset(cx + side * 14f - 8f, -164f),
                Size(16f, 20f)
            )
            drawLine(
                Color(0xFF0B0705),
                Offset(cx + side * 13f, -146f),
                Offset(cx + side * 12f, -136f),
                strokeWidth = 2f
            )
        }
        // Sewn mustache / mouth
        drawRoundRect(
            color = Color(0xFF0B0705),
            topLeft = Offset(cx - 16f, -137f),
            size = Size(32f, 7f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawCircle(Color(0xFF0B0705), 6f, Offset(cx - 15f, -133f))
        drawCircle(Color(0xFF0B0705), 6f, Offset(cx + 15f, -133f))
        for (sx in -12..12 step 6) {
            drawLine(
                Color(0xFF6B4A34),
                Offset(cx + sx.toFloat(), -140f),
                Offset(cx + sx.toFloat(), -128f),
                strokeWidth = 2f
            )
            drawCircle(Color(0xFF6B4A34), 1.4f, Offset(cx + sx.toFloat(), -141f))
            drawCircle(Color(0xFF6B4A34), 1.4f, Offset(cx + sx.toFloat(), -127f))
        }
        // Crack when exposed
        if (b.isWeak) {
            drawLine(Color(0xFFFFD54F), Offset(cx - 18f, -170f), Offset(cx - 4f, -154f), strokeWidth = 2f)
            drawLine(Color(0xFFFFD54F), Offset(cx - 4f, -154f), Offset(cx - 12f, -140f), strokeWidth = 2f)
            drawCircle(Color(0x88FFD54F), 14f, Offset(cx, -150f))
        }

        // Deflated toque and blade/mallet
        oc(cx - 14f, -182f, 17f, Color(0xFFE4DED2), 3f)
        oc(cx + 11f, -180f, 18f, Color(0xFFE4DED2), 3f)
        orr(cx, -168f, 62f, 10f, 4f, Color(0xFFF1ECE2), 3f)
        drawThickLine(
            listOf(Offset(cx + 7f, -174f), Offset(cx + 3f, -180f), Offset(cx + 8f, -184f)),
            1.6f,
            Color(0xFF8D6E63),
            1f
        )
        val blade = Path().apply {
            moveTo(cx + 30f, -181f)
            lineTo(cx + 58f, -197f)
            lineTo(cx + 37f, -167f)
            close()
        }
        drawPath(blade, OUTLINE, style = Stroke(7f))
        drawPath(blade, Color(0xFFB0BEC5))
        drawLine(Color(0xFFECEFF1), Offset(cx + 34f, -181f), Offset(cx + 52f, -194f), strokeWidth = 1.6f)
        orr(cx + 29f, -174f, 8f, 13f, 2.5f, Color(0xFF4E342E), 2f)
    }

    // Exposed core
    if (b.isWeak) {
        drawCircle(Color(0x66FFD54F), 22f, Offset(cx, -54f))
        drawCircle(Color(0xFFFFB300), 9f, Offset(cx, -54f))
        drawCircle(Color(0xFFFFF59D), 4f, Offset(cx, -54f))
    }

    // Mirror-attack afterimage
    if (b.jitter > 0.25f) {
        drawCircle(
            Color(0x33FF1744),
            60f,
            Offset(cx - facing * 40f, -110f)
        )
    }
}

// ---- PURSUER ------------------------------------------------------------

private fun DrawScope.drawPursuerBoss(engine: BossRushEngine, b: BossFighter) {
    val cx = b.x
    val bob = sin(b.walkPhase * 1.8f) * 7f
    val cy = -128f + bob
    val r = b.type.bodyRadius
    val isFinal = b.phase >= 3
    val enraged = b.enraged
    val outline = Color(0xFF140703)
    val crustColor = when {
        isFinal -> Color(0xFF6E160C)
        enraged -> Color(0xFF9C2A12)
        else -> Color(0xFFB8683A)
    }
    val cheeseInner = when {
        isFinal -> Color(0xFFFFB300)
        enraged -> Color(0xFFF06A32)
        else -> Color(0xFFF2C86B)
    }
    val cheeseOuter = when {
        isFinal -> Color(0xFF8E1B0A)
        enraged -> Color(0xFF8E1B0A)
        else -> Color(0xFFB5792F)
    }
    val pepperGreen = when {
        isFinal -> Color(0xFF9CCC65)
        enraged -> Color(0xFF66BB6A)
        else -> Color(0xFF4CAF50)
    }
    val ringColor = when {
        isFinal -> Color(0xFFFFD54F)
        enraged -> Color(0xFFFFB300)
        else -> Color(0xFFFFD54F)
    }
    val glow = when {
        isFinal -> Color(0xFFFF1744)
        enraged -> Color(0xFFFF1744)
        else -> Color(0xFFFFEB3B)
    }

    if (enraged) {
        drawCircle(
            Color(0x22FF1744),
            r * 2.1f,
            Offset(cx, cy)
        )
    }
    drawOval(Color.Black.copy(alpha = 0.38f), Offset(cx - r * 0.9f, -18f), Size(r * 1.8f, 26f))

    fun pepper(path: Path, width: Float) {
        drawPath(path, outline, style = Stroke(width = width * 1.5f, cap = StrokeCap.Round))
        drawPath(path, pepperGreen, style = Stroke(width = width, cap = StrokeCap.Round))
    }

    // Floating sauce drips under the body.
    for (i in 0 until 3) {
        val dx = cx + (i - 1) * r * 0.46f
        val sway = sin(b.animTimer * 2.2f + i) * 6f
        val drip = Path().apply {
            moveTo(dx - 10f, cy + r * 0.72f)
            quadraticTo(dx - 8f + sway, cy + r * 1.1f, dx + sway, cy + r * 1.32f)
            quadraticTo(dx + 8f + sway, cy + r * 1.05f, dx + 10f, cy + r * 0.72f)
            close()
        }
        drawPath(drip, crustColor)
        drawPath(drip, outline, style = Stroke(3f))
    }

    drawCircle(crustColor, r, Offset(cx, cy))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(cheeseInner, cheeseOuter),
            center = Offset(cx - r * 0.16f, cy - r * 0.22f),
            radius = r * 0.96f
        ),
        radius = r * 0.84f,
        center = Offset(cx, cy)
    )
    drawCircle(outline, r * 0.84f, Offset(cx, cy), style = Stroke(width = r * 0.04f))
    drawCircle(outline, r, Offset(cx, cy), style = Stroke(width = r * 0.045f))

    val eyeR = r * 0.245f
    val eyeY = cy - r * 0.12f
    val lookX = ((engine.player.x - cx) / 220f).coerceIn(-1f, 1f) * 4f
    val lookY = ((engine.player.y - 40f + 128f) / 260f).coerceIn(-1f, 1f) * 3f
    for (sx in listOf(-1f, 1f)) {
        val ex = cx + sx * r * 0.39f
        drawCircle(ringColor, eyeR, Offset(ex, eyeY))
        for (f in 0 until 10) {
            val fa = f * 2f * PI.toFloat() / 10f
            drawLine(
                Color(0xFFB85C00),
                Offset(ex + cos(fa) * eyeR * 0.5f, eyeY + sin(fa) * eyeR * 0.5f),
                Offset(ex + cos(fa) * eyeR * 0.88f, eyeY + sin(fa) * eyeR * 0.88f),
                strokeWidth = r * 0.022f
            )
        }
        drawCircle(Color(0xFFB85C00), eyeR, Offset(ex, eyeY), style = Stroke(width = r * 0.045f))
        drawCircle(outline, eyeR, Offset(ex, eyeY), style = Stroke(width = r * 0.022f))
        drawCircle(Color(0xFF1A0A04), eyeR * 0.4f, Offset(ex, eyeY))
        if (b.isWeak) {
            drawLine(outline, Offset(ex - eyeR * 0.46f, eyeY - eyeR * 0.46f), Offset(ex + eyeR * 0.46f, eyeY + eyeR * 0.46f), strokeWidth = r * 0.06f)
            drawLine(outline, Offset(ex + eyeR * 0.46f, eyeY - eyeR * 0.46f), Offset(ex - eyeR * 0.46f, eyeY + eyeR * 0.46f), strokeWidth = r * 0.06f)
        } else {
            drawCircle(glow.copy(alpha = 0.42f), eyeR * 0.34f, Offset(ex + lookX, eyeY + lookY))
            drawLine(glow, Offset(ex + lookX, eyeY + lookY - eyeR * 0.27f), Offset(ex + lookX, eyeY + lookY + eyeR * 0.27f), strokeWidth = r * 0.042f)
        }
    }

    for (sx in listOf(-1f, 1f)) {
        val brow = Path().apply {
            moveTo(cx + sx * r * 0.78f, cy - r * 0.46f)
            quadraticTo(cx + sx * r * 0.47f, cy - r * 0.75f, cx + sx * r * 0.07f, cy - r * 0.29f)
        }
        pepper(brow, r * 0.095f)
    }

    drawCircle(Color(0xFFC9854F), r * 0.095f, Offset(cx, cy + r * 0.13f))
    drawCircle(outline, r * 0.095f, Offset(cx, cy + r * 0.13f), style = Stroke(width = r * 0.028f))

    if (b.isWeak) {
        drawLine(outline, Offset(cx - r * 0.33f, cy + r * 0.49f), Offset(cx + r * 0.33f, cy + r * 0.44f), strokeWidth = r * 0.065f)
        for (i in 0 until 3) {
            val angle = b.animTimer * 3f + i * 2f * PI.toFloat() / 3f
            val sx = cx + cos(angle) * (r + 24f)
            val sy = cy + sin(angle) * (r + 18f)
            drawCircle(Color(0xFFFFF59D), r * 0.085f, Offset(sx, sy))
        }
    } else {
        val mouth = Path().apply {
            moveTo(cx - r * 0.62f, cy + r * 0.24f)
            quadraticTo(cx, cy + r * 0.39f, cx + r * 0.62f, cy + r * 0.24f)
            quadraticTo(cx, cy + r * 1.12f, cx - r * 0.62f, cy + r * 0.24f)
            close()
        }
        drawPath(mouth, Color(0xFF0A0303))

        val toothColor = if (isFinal) Color(0xFFFFE0B2) else Color(0xFFEFE6D2)
        for (k in 0 until 11) {
            val t = (k + 0.5f) / 11f
            val tx = cx + r * (-0.62f + 1.24f * t)
            val ty = cy + r * (0.24f + 0.28f * t * (1f - t))
            val len = if (k % 2 == 0) 0.17f else 0.11f
            val tooth = Path().apply {
                moveTo(tx - r * 0.058f, ty)
                lineTo(tx + r * 0.058f, ty)
                lineTo(tx, ty + r * len)
                close()
            }
            drawPath(tooth, toothColor)
        }
        for (j in 0 until 8) {
            val t = (j + 0.5f) / 8f
            val tx = cx + r * (-0.62f + 1.24f * t)
            val ty = cy + r * (0.24f + 1.76f * t * (1f - t))
            val len = if (j % 2 == 0) 0.14f else 0.09f
            val tooth = Path().apply {
                moveTo(tx - r * 0.062f, ty)
                lineTo(tx + r * 0.062f, ty)
                lineTo(tx, ty - r * len)
                close()
            }
            drawPath(tooth, toothColor)
        }
        val upperLip = Path().apply {
            moveTo(cx - r * 0.62f, cy + r * 0.24f)
            quadraticTo(cx, cy + r * 0.39f, cx + r * 0.62f, cy + r * 0.24f)
        }
        val lowerLip = Path().apply {
            moveTo(cx + r * 0.62f, cy + r * 0.24f)
            quadraticTo(cx, cy + r * 1.12f, cx - r * 0.62f, cy + r * 0.24f)
        }
        pepper(upperLip, r * 0.085f)
        pepper(lowerLip, r * 0.095f)
    }

    if (isFinal) {
        val crack = Path().apply {
            moveTo(cx - r * 0.55f, cy - r * 0.66f)
            lineTo(cx - r * 0.28f, cy - r * 0.44f)
            lineTo(cx - r * 0.4f, cy - r * 0.2f)
            lineTo(cx - r * 0.05f, cy + r * 0.02f)
        }
        drawPath(crack, Color(0xFFFFD54F), style = Stroke(width = r * 0.035f, cap = StrokeCap.Round))
        drawCircle(Color(0x99FFD54F), r * 0.16f, Offset(cx - r * 0.05f, cy + r * 0.02f))
    } else if (enraged) {
        drawCircle(Color(0x33FF1744), r * 1.02f, Offset(cx, cy), style = Stroke(width = r * 0.08f))
    }
}

// ------------------------------------------------------------------ hazards / effects

private fun DrawScope.drawHazard(engine: BossRushEngine, h: FightHazard) {
    when (h.kind) {
        FightHazardKind.SHOCKWAVE -> {
            drawOval(
                color = Color(0x99FF7A00),
                topLeft = Offset(h.x - h.radius, -h.radius * 0.22f),
                size = Size(h.radius * 2f, h.radius * 0.44f),
                style = Stroke(6f)
            )
            drawOval(
                color = Color(0xFFFFD54F).copy(alpha = (h.life / h.maxLife).coerceIn(0f, 1f)),
                topLeft = Offset(h.x - h.radius * 0.75f, -h.radius * 0.16f),
                size = Size(h.radius * 1.5f, h.radius * 0.32f),
                style = Stroke(3f)
            )
        }
        FightHazardKind.PLAYER_RING -> {
            drawOval(
                color = Color(0xAA00E5FF),
                topLeft = Offset(h.x - h.radius, -h.radius * 0.22f),
                size = Size(h.radius * 2f, h.radius * 0.44f),
                style = Stroke(5f)
            )
        }
        FightHazardKind.IMPACT -> {
            drawOval(
                color = Color(0x88B388FF),
                topLeft = Offset(h.x - h.radius, -h.radius * 0.22f),
                size = Size(h.radius * 2f, h.radius * 0.44f),
                style = Stroke(6f)
            )
        }
        FightHazardKind.SONIC -> {
            drawCircle(
                Color(0x99D500F9),
                h.radius,
                Offset(h.x, h.y),
                style = Stroke(5f)
            )
            drawCircle(
                Color(0x66E040FB),
                h.radius * 0.65f,
                Offset(h.x, h.y),
                style = Stroke(3f)
            )
            drawCircle(Color(0xCCFFD54F), 4f, Offset(h.x, h.y))
        }
        FightHazardKind.PELLET -> {
            oc(h.x, h.y, h.radius, CHEESE_LIGHT, 2.5f)
            drawCircle(CHEESE_DARK, h.radius * 0.4f, Offset(h.x - 2f, h.y - 2f))
        }
        FightHazardKind.STRING -> {
            val active = h.delay <= 0f
            if (active) {
                drawLine(Color(0xFFFFF176), Offset(h.x, -700f), Offset(h.x, 0f), strokeWidth = 8f)
                drawLine(Color(0xFFFFF59D), Offset(h.x, -700f), Offset(h.x, 0f), strokeWidth = 3f)
                drawOval(
                    Color(0xFFFFD54F).copy(alpha = 0.6f),
                    Offset(h.x - 34f, -10f),
                    Size(68f, 20f)
                )
            } else {
                drawLine(
                    Color(0xFFE0A33A).copy(alpha = 0.3f + 0.2f * sin(h.life * 20f)),
                    Offset(h.x, -700f),
                    Offset(h.x, 0f),
                    strokeWidth = 2f
                )
                drawCircle(Color(0xFFFFD54F).copy(alpha = 0.5f), 10f, Offset(h.x, -6f))
            }
        }
        FightHazardKind.KNIFE -> {
            drawOval(Color.Black.copy(alpha = 0.3f), Offset(h.x - 20f, -8f), Size(40f, 12f))
            if (h.delay > 0f) {
                drawLine(
                    Color(0xFFFF1744).copy(alpha = 0.5f),
                    Offset(h.x, -700f),
                    Offset(h.x, 0f),
                    strokeWidth = 2f
                )
            } else {
                withTransform({
                    translate(left = h.x, top = h.y)
                    rotate(degrees = sin(h.animTimerSafe()) * 14f, pivot = Offset.Zero)
                }) {
                    drawRoundRect(OUTLINE, Offset(-7f, -34f), Size(16f, 40f), CornerRadius(5f, 5f), style = Stroke(4f))
                    drawRoundRect(Color(0xFFECEFF1), Offset(-5f, -32f), Size(10f, 32f), CornerRadius(3f, 3f))
                    drawRoundRect(OUTLINE, Offset(-6f, 4f), Size(12f, 18f), CornerRadius(3f, 3f), style = Stroke(3f))
                    drawRoundRect(CRUST_DARK, Offset(-4f, 6f), Size(8f, 14f), CornerRadius(2f, 2f))
                }
            }
        }
    }
}

private fun FightHazard.animTimerSafe(): Float = (maxLife - life) * 300f

private fun DrawScope.drawBossLaser(b: BossFighter) {
    val from = Offset(b.laserFromX, b.laserFromY)
    val to = Offset(b.laserToX, b.laserToY)
    val firing = b.state == BossState.ATTACKING && b.action == 1
    val pulse = (sin(b.animTimer * 20f) + 1f) * 0.5f
    if (firing) {
        drawLine(DANGER.copy(alpha = 0.25f), from, to, strokeWidth = 24f)
        drawLine(DANGER.copy(alpha = 0.85f), from, to, strokeWidth = 9f)
        drawLine(Color(0xFFFFF59D), from, to, strokeWidth = 3f)
    } else {
        drawLine(DANGER.copy(alpha = 0.35f + pulse * 0.25f), from, to, strokeWidth = 2f)
    }
    val reticle = if (b.laserLocked) 18f else 26f
    drawCircle(DANGER.copy(alpha = 0.6f), reticle, to, style = Stroke(2.5f))
    drawLine(DANGER.copy(alpha = 0.6f), Offset(to.x - reticle, to.y), Offset(to.x - 6f, to.y), strokeWidth = 2f)
    drawLine(DANGER.copy(alpha = 0.6f), Offset(to.x + 6f, to.y), Offset(to.x + reticle, to.y), strokeWidth = 2f)
    drawLine(DANGER.copy(alpha = 0.6f), Offset(to.x, to.y - reticle), Offset(to.x, to.y - 6f), strokeWidth = 2f)
    drawLine(DANGER.copy(alpha = 0.6f), Offset(to.x, to.y + 6f), Offset(to.x, to.y + reticle), strokeWidth = 2f)
}

private fun DrawScope.drawWarningBadge(cx: Float, cy: Float, color: Color, time: Float) {
    val pulse = 1f + sin(time * 14f) * 0.08f
    drawCircle(OUTLINE.copy(alpha = 0.8f), 21f * pulse, Offset(cx, cy))
    drawCircle(Color(0xFFFFFDE7), 18f * pulse, Offset(cx, cy))
    drawRoundRect(
        color = color,
        topLeft = Offset(cx - 3.5f, cy - 13f),
        size = Size(7f, 14f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawCircle(color, 4f, Offset(cx, cy + 6f))
}

private fun DrawScope.drawBattleParticle(
    x: Float,
    y: Float,
    color: Color,
    size: Float,
    shape: ParticleShape,
    life: Float
) {
    val c = color.copy(alpha = (life * 0.9f).coerceIn(0f, 0.9f))
    when (shape) {
        ParticleShape.CIRCLE -> drawCircle(c, size * life, Offset(x, y))
        ParticleShape.STAR, ParticleShape.SPARK -> {
            val s = size * life
            drawLine(c, Offset(x - s, y), Offset(x + s, y), strokeWidth = 3f)
            drawLine(c, Offset(x, y - s), Offset(x, y + s), strokeWidth = 3f)
        }
        ParticleShape.FLAME -> drawCircle(c, size * life * 1.2f, Offset(x, y))
    }
}

// ------------------------------------------------------------------ drawing helpers

private fun DrawScope.oc(cx: Float, cy: Float, r: Float, fill: Color, outlineWidth: Float = 3f) {
    drawCircle(OUTLINE, r + outlineWidth, Offset(cx, cy))
    drawCircle(fill, r, Offset(cx, cy))
}

private fun DrawScope.orr(
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    radius: Float,
    fill: Color,
    outlineWidth: Float = 3f
) {
    drawRoundRect(
        color = OUTLINE,
        topLeft = Offset(cx - w / 2f - outlineWidth, cy - h / 2f - outlineWidth),
        size = Size(w + outlineWidth * 2f, h + outlineWidth * 2f),
        cornerRadius = CornerRadius(radius + outlineWidth / 2f, radius + outlineWidth / 2f)
    )
    drawRoundRect(
        color = fill,
        topLeft = Offset(cx - w / 2f, cy - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(radius, radius)
    )
}

private fun DrawScope.drawThickLine(
    points: List<Offset>,
    width: Float,
    color: Color,
    outlineWidth: Float = 2.5f
) {
    for (i in 0 until points.size - 1) {
        drawLine(
            color = OUTLINE,
            start = points[i],
            end = points[i + 1],
            strokeWidth = width + outlineWidth * 2f,
            cap = StrokeCap.Round
        )
    }
    for (i in 0 until points.size - 1) {
        drawLine(
            color = color,
            start = points[i],
            end = points[i + 1],
            strokeWidth = width,
            cap = StrokeCap.Round
        )
    }
}
