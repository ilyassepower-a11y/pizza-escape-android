package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.R
import com.example.game.engine.PizzaEscapeEngine
import com.example.game.model.CollectibleType
import com.example.game.model.FinalEscapeHazard
import com.example.game.model.FinalEscapeSection
import com.example.game.model.FinalHazardKind
import com.example.game.model.ParticleShape
import com.example.game.model.PlatformType
import com.example.game.model.PursuerState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun GameCanvasView(
    engine: PizzaEscapeEngine,
    tick: State<Long>,
    skinId: String = "chef",
    modifier: Modifier = Modifier
) {
    // The classic chef is drawn by code; every other skin is a picture
    val skinImage: ImageBitmap? = when (skinId) {
        "hero_chef" -> ImageBitmap.imageResource(R.drawable.skin_hero)
        "brave" -> ImageBitmap.imageResource(R.drawable.skin_brave)
        "zynox" -> ImageBitmap.imageResource(R.drawable.skin_zynox)
        "hedgehog" -> ImageBitmap.imageResource(R.drawable.skin_hedgehog)
        "skeleton" -> ImageBitmap.imageResource(R.drawable.skin_skeleton)
        else -> null
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read the frame tick here so only the drawing is redone each frame
        tick.value

        val screenW = size.width
        val screenH = size.height

        // Screen Shake calculation
        val shakeX = if (engine.screenShake > 0f) (Random.nextFloat() - 0.5f) * engine.screenShake * 2f else 0f
        val shakeY = if (engine.screenShake > 0f) (Random.nextFloat() - 0.5f) * engine.screenShake * 2f else 0f

        val camX = engine.cameraX - shakeX
        val camY = engine.cameraY - shakeY

        // 1. Draw Atmospheric Parallax Background
        drawTowerBackground(camX, camY, screenW, screenH, engine.pursuer.state == PursuerState.ENRAGED)
        if (engine.finalEscapeActive) {
            drawFinalEscapeSectionTint(engine.finalEscapeSection, screenW, screenH)
        }

        // 2. World Elements with Camera Transform
        // Zoom so the characters are a good size on a tall portrait screen
        val zoom = (screenW / 720f).coerceIn(0.6f, 3f)
        withTransform({
            translate(left = screenW / 2f, top = screenH / 2f)
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
            translate(left = -camX, top = -camY)
        }) {
            // Platforms
            for (p in engine.platforms) {
                if (p.isDestroyed) continue
                drawPlatform(p)
            }

            // Collectibles
            for (c in engine.collectibles) {
                if (c.isCollected) continue
                drawCollectible(c.x, c.y + c.bobOffset, c.radius, c.type)
            }

            if (engine.finalEscapeActive) {
                for (hazard in engine.finalEscapeHazards) {
                    drawFinalEscapeHazard(hazard)
                }
                if (engine.finalEscapeExitVisible) {
                    drawFinalEscapeExit(engine.finalEscapeExitX, engine.finalEscapeExitY, engine.finalEscapeElapsed)
                }
            }

            // Optional Boss Rift portal
            if (engine.bossRiftVisible) {
                drawBossRift(engine.bossRiftX, engine.bossRiftY, engine.bossRiftPulse)
            }

            // Ghost Trails
            for (g in engine.ghostTrails) {
                drawGhostTrail(g.x, g.y, g.facingRight, g.machLevel, g.alpha)
            }

            // Particles
            for (pt in engine.particles) {
                drawParticle(pt.x, pt.y, pt.color, pt.size, pt.shape, pt.life / pt.maxLife)
            }

            // Player (Peppino-style Chef)
            drawPlayer(engine, skinImage)

            // Pursuer (Pizzaface)
            drawPursuer(engine)
        }

        // 3. Proximity Danger Vignette & Offscreen Pursuer Radar
        drawDangerVignette(screenW, screenH, engine.stats.pursuerDistance)
        drawPursuerOffscreenIndicator(screenW, screenH, camX, camY, engine.pursuer.x, engine.pursuer.y, zoom)
    }
}

private fun DrawScope.drawTowerBackground(
    camX: Float,
    camY: Float,
    w: Float,
    h: Float,
    isEnraged: Boolean
) {
    // Deep brick tower backdrop
    val topColor = if (isEnraged) Color(0xFF3E0A0A) else Color(0xFF1E1428)
    val bottomColor = if (isEnraged) Color(0xFF6B1212) else Color(0xFF331C38)
    drawRect(
        brush = Brush.verticalGradient(listOf(topColor, bottomColor)),
        size = Size(w, h)
    )

    // Parallax brick grid
    val parallaxX = (camX * 0.2f) % 80f
    val parallaxY = (camY * 0.2f) % 50f
    val brickColor = if (isEnraged) Color(0x22FF5252) else Color(0x18FFFFFF)

    var y = -parallaxY
    while (y < h + 50f) {
        var x = -parallaxX
        while (x < w + 80f) {
            drawRoundRect(
                color = brickColor,
                topLeft = Offset(x, y),
                size = Size(74f, 44f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            x += 80f
        }
        y += 50f
    }
}

private fun DrawScope.drawFinalEscapeSectionTint(section: FinalEscapeSection, w: Float, h: Float) {
    val (top, bottom) = when (section) {
        FinalEscapeSection.THE_COLLAPSE -> Color(0x331A0505) to Color(0x336B1A1A)
        FinalEscapeSection.THE_KITCHEN_RUN -> Color(0x332A1205) to Color(0x338A3B12)
        FinalEscapeSection.THE_BROKEN_PATH -> Color(0x33120F24) to Color(0x333D1E4A)
        FinalEscapeSection.THE_FINAL_CHASE -> Color(0x33240A0A) to Color(0x337A1010)
        FinalEscapeSection.THE_LAST_DELIVERY -> Color(0x330A1A12) to Color(0x331E5A36)
    }
    drawRect(
        brush = Brush.verticalGradient(listOf(top, bottom)),
        size = Size(w, h)
    )
}

private fun DrawScope.drawFinalEscapeHazard(hazard: FinalEscapeHazard) {
    val active = hazard.phaseOffset % hazard.period < hazard.activeDuration
    val alpha = if (active) 1f else 0.35f

    when (hazard.kind) {
        FinalHazardKind.STEAM -> {
            drawRoundRect(
                color = Color(0xFFB0BEC5).copy(alpha = 0.35f * alpha),
                topLeft = Offset(hazard.x, hazard.y),
                size = Size(hazard.width, hazard.height),
                cornerRadius = CornerRadius(8f, 8f)
            )
            for (i in 0..2) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.3f * alpha),
                    radius = hazard.width * 0.2f,
                    center = Offset(hazard.x + hazard.width * 0.25f + i * hazard.width * 0.25f, hazard.y - 4f - i * 5f)
                )
            }
        }
        FinalHazardKind.SAW -> {
            val cx = hazard.x + hazard.width / 2f
            val cy = hazard.y + hazard.height / 2f
            val radius = hazard.width / 2f
            drawCircle(Color(0xFF90A4AE).copy(alpha = alpha), radius, Offset(cx, cy))
            for (i in 0 until 8) {
                val angle = i * PI.toFloat() / 4f
                drawLine(
                    color = Color(0xFFCFD8DC).copy(alpha = alpha),
                    start = Offset(cx + cos(angle) * radius * 0.7f, cy + sin(angle) * radius * 0.7f),
                    end = Offset(cx + cos(angle) * radius * 1.25f, cy + sin(angle) * radius * 1.25f),
                    strokeWidth = 5f
                )
            }
            drawCircle(Color(0xFFECEFF1).copy(alpha = alpha), radius * 0.3f, Offset(cx, cy))
        }
        FinalHazardKind.FIRE -> {
            val outer = Path().apply {
                moveTo(hazard.x, hazard.y + hazard.height)
                lineTo(hazard.x + hazard.width * 0.2f, hazard.y + hazard.height * 0.35f)
                lineTo(hazard.x + hazard.width * 0.45f, hazard.y + hazard.height * 0.75f)
                lineTo(hazard.x + hazard.width * 0.65f, hazard.y)
                lineTo(hazard.x + hazard.width * 0.82f, hazard.y + hazard.height * 0.65f)
                lineTo(hazard.x + hazard.width, hazard.y + hazard.height)
                close()
            }
            drawPath(outer, Color(0xFFFF6D00).copy(alpha = alpha))
            val inner = Path().apply {
                moveTo(hazard.x + hazard.width * 0.18f, hazard.y + hazard.height)
                lineTo(hazard.x + hazard.width * 0.42f, hazard.y + hazard.height * 0.55f)
                lineTo(hazard.x + hazard.width * 0.62f, hazard.y + hazard.height * 0.8f)
                lineTo(hazard.x + hazard.width * 0.82f, hazard.y + hazard.height)
                close()
            }
            drawPath(inner, Color(0xFFFFD600).copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawFinalEscapeExit(x: Float, y: Float, pulse: Float) {
    val radius = 38f + sin(pulse * 3f) * 5f
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0x0000E676), Color(0x5500E676))
        ),
        topLeft = Offset(x - 22f, y - radius * 4f),
        size = Size(44f, radius * 4f)
    )
    drawCircle(Color(0x3300E676), radius * 1.6f, Offset(x, y))
    drawCircle(Color(0x6600E676), radius * 1.15f, Offset(x, y))
    drawCircle(Color(0xFF00E676), radius, Offset(x, y), style = Stroke(6f))
    drawCircle(Color(0xCCB9F6CA), radius * 0.55f, Offset(x, y))
}

private fun DrawScope.drawPlatform(p: com.example.game.model.Platform) {
    when (p.type) {
        PlatformType.CRUST_SOLID -> {
            // Baked pizza crust with dark border
            drawRoundRect(
                color = Color(0xFFB5651D),
                topLeft = Offset(p.x, p.y),
                size = Size(p.width, p.height),
                cornerRadius = CornerRadius(6f, 6f)
            )
            // Cheesy top surface
            drawRoundRect(
                color = Color(0xFFFFB300),
                topLeft = Offset(p.x, p.y),
                size = Size(p.width, 10f),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
        PlatformType.MELTING_CHEESE -> {
            drawRoundRect(
                color = Color(0xFFFFD54F),
                topLeft = Offset(p.x, p.y),
                size = Size(p.width, p.height),
                cornerRadius = CornerRadius(8f, 8f)
            )
            // Dripping cheese drips
            var dripX = p.x + 20f
            while (dripX < p.right - 20f) {
                drawCircle(
                    color = Color(0xFFFFCA28),
                    radius = 7f,
                    center = Offset(dripX, p.bottom + 2f)
                )
                dripX += 45f
            }
        }
        PlatformType.BOUNCY_MUSHROOM -> {
            // Mushroom bounce spring pad
            drawRoundRect(
                color = Color(0xFFE91E63),
                topLeft = Offset(p.x, p.y + 6f),
                size = Size(p.width, p.height - 6f),
                cornerRadius = CornerRadius(14f, 14f)
            )
            // White bouncy spots
            drawCircle(Color.White, 7f, Offset(p.x + p.width * 0.3f, p.y + 16f))
            drawCircle(Color.White, 9f, Offset(p.x + p.width * 0.5f, p.y + 14f))
            drawCircle(Color.White, 7f, Offset(p.x + p.width * 0.7f, p.y + 16f))
            // Top spring highlight
            drawRoundRect(
                color = Color(0xFFFF80AB),
                topLeft = Offset(p.x + 8f, p.y),
                size = Size(p.width - 16f, 8f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
        PlatformType.CRUST_BREAKABLE -> {
            // Cracked breakable crust
            drawRoundRect(
                color = Color(0xFF8D6E63),
                topLeft = Offset(p.x, p.y),
                size = Size(p.width, p.height),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Crack lines
            drawLine(
                color = Color(0xFF3E2723),
                start = Offset(p.x + 10f, p.y + 10f),
                end = Offset(p.x + p.width - 10f, p.y + p.height - 10f),
                strokeWidth = 3f
            )
            drawLine(
                color = Color(0xFF3E2723),
                start = Offset(p.x + p.width - 15f, p.y + 15f),
                end = Offset(p.x + 15f, p.y + p.height - 15f),
                strokeWidth = 3f
            )
        }
        PlatformType.SPEED_RAIL -> {
            drawRoundRect(
                color = Color(0xFF00E5FF),
                topLeft = Offset(p.x, p.y),
                size = Size(p.width, p.height),
                cornerRadius = CornerRadius(6f, 6f)
            )
            // Speed arrows
            var arrowX = p.x + 15f
            while (arrowX < p.right - 15f) {
                drawLine(
                    color = Color.White,
                    start = Offset(arrowX, p.y + 8f),
                    end = Offset(arrowX + 12f, p.y + p.height / 2f),
                    strokeWidth = 4f
                )
                drawLine(
                    color = Color.White,
                    start = Offset(arrowX + 12f, p.y + p.height / 2f),
                    end = Offset(arrowX, p.y + p.height - 8f),
                    strokeWidth = 4f
                )
                arrowX += 35f
            }
        }
    }
}

private fun DrawScope.drawCollectible(x: Float, y: Float, radius: Float, type: CollectibleType) {
    when (type) {
        CollectibleType.PEPPERONI -> {
            drawCircle(Color(0xFFD32F2F), radius, Offset(x, y))
            drawCircle(Color(0xFFB71C1C), radius, Offset(x, y), style = Stroke(3f))
            drawCircle(Color(0xFFFFCDD2), 3f, Offset(x - 4f, y - 4f))
            drawCircle(Color(0xFFFFCDD2), 2.5f, Offset(x + 5f, y + 3f))
        }
        CollectibleType.MUSHROOM -> {
            // Cap
            drawArc(
                color = Color(0xFFD7CCC8),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(x - radius, y - radius),
                size = Size(radius * 2, radius * 2)
            )
            // Stem
            drawRoundRect(
                color = Color(0xFFEFEBE9),
                topLeft = Offset(x - 5f, y),
                size = Size(10f, radius * 0.9f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
        CollectibleType.OLIVE -> {
            drawCircle(Color(0xFF33691E), radius, Offset(x, y))
            drawCircle(Color(0xFF1B5E20), radius, Offset(x, y), style = Stroke(3f))
            drawCircle(Color(0xFF1E1428), radius * 0.4f, Offset(x, y))
        }
        CollectibleType.CHEESE_SLICE -> {
            val path = Path().apply {
                moveTo(x - radius, y + radius * 0.8f)
                lineTo(x + radius, y + radius * 0.8f)
                lineTo(x, y - radius)
                close()
            }
            drawPath(path, Color(0xFFFFD54F))
            drawCircle(Color(0xFFFFA000), 4f, Offset(x - 3f, y + 2f))
            drawCircle(Color(0xFFFFA000), 3f, Offset(x + 5f, y + 5f))
        }
        CollectibleType.HOT_PEPPER -> {
            // Fiery aura
            drawCircle(Color(0x55FF5722), radius * 1.5f, Offset(x, y))
            // Pepper body
            val path = Path().apply {
                moveTo(x - radius * 0.7f, y - radius * 0.8f)
                quadraticTo(x + radius, y, x, y + radius)
                quadraticTo(x - radius, y + radius * 0.3f, x - radius * 0.7f, y - radius * 0.8f)
                close()
            }
            drawPath(path, Color(0xFFFF1744))
            // Green stem
            drawCircle(Color(0xFF4CAF50), 5f, Offset(x - radius * 0.6f, y - radius * 0.8f))
        }
        CollectibleType.PIZZA_CLOCK -> {
            drawCircle(Color(0xFF00E5FF), radius, Offset(x, y))
            drawCircle(Color.White, radius * 0.75f, Offset(x, y))
            drawLine(Color.Black, Offset(x, y), Offset(x, y - radius * 0.5f), strokeWidth = 3f)
            drawLine(Color.Black, Offset(x, y), Offset(x + radius * 0.4f, y), strokeWidth = 3f)
        }
    }
}

private fun DrawScope.drawBossRift(x: Float, y: Float, pulse: Float) {
    val beat = (sin(pulse * 3.2f) * 0.5f + 0.5f)
    val glow = 66f + beat * 16f

    drawCircle(Color(0x33B388FF), glow * 1.8f, Offset(x, y))
    drawCircle(Color(0x55E040FB), glow * 1.25f, Offset(x, y))
    drawCircle(Color(0xFF1A0B2E), 54f, Offset(x, y))
    drawOval(
        color = Color(0xFF311B4D),
        topLeft = Offset(x - 34f, y - 60f),
        size = Size(68f, 120f)
    )

    rotate(degrees = pulse * 90f, pivot = Offset(x, y)) {
        drawArc(
            color = Color(0xFFE0A33A),
            startAngle = 0f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(x - 48f, y - 48f),
            size = Size(96f, 96f),
            style = Stroke(width = 6f, cap = StrokeCap.Round)
        )
        drawArc(
            color = Color(0xFFB388FF),
            startAngle = 180f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(x - 58f, y - 58f),
            size = Size(116f, 116f),
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }

    rotate(degrees = -pulse * 130f, pivot = Offset(x, y)) {
        for (i in 0 until 4) {
            val a = i * (PI / 2f).toFloat()
            val px = x + cos(a) * 79f
            val py = y + sin(a) * 79f
            drawCircle(Color(0xFFD32F2F), 8f, Offset(px, py))
            drawCircle(Color(0xFFB71C1C), 8f, Offset(px, py), style = Stroke(2f))
        }
    }

    drawCircle(Color(0xFFFFF176), 7f + beat * 3f, Offset(x, y - 6f))
    drawCircle(Color.White, 3f, Offset(x - 2f, y - 8f))
}

private fun DrawScope.drawGhostTrail(
    x: Float,
    y: Float,
    facingRight: Boolean,
    machLevel: Int,
    alpha: Float
) {
    val trailColor = when (machLevel) {
        4 -> Color(0xFFFF1744).copy(alpha = alpha * 0.7f)
        3 -> Color(0xFFFF9100).copy(alpha = alpha * 0.6f)
        else -> Color(0xFF00E5FF).copy(alpha = alpha * 0.5f)
    }

    drawCircle(
        color = trailColor,
        radius = 24f,
        center = Offset(x, y - 28f)
    )
}

private fun DrawScope.drawParticle(
    x: Float,
    y: Float,
    color: Color,
    size: Float,
    shape: ParticleShape,
    lifeRatio: Float
) {
    val alphaColor = color.copy(alpha = lifeRatio.coerceIn(0f, 1f))
    when (shape) {
        ParticleShape.CIRCLE -> {
            drawCircle(alphaColor, size * lifeRatio, Offset(x, y))
        }
        ParticleShape.STAR, ParticleShape.SPARK -> {
            val s = size * lifeRatio
            drawLine(alphaColor, Offset(x - s, y), Offset(x + s, y), strokeWidth = 3f)
            drawLine(alphaColor, Offset(x, y - s), Offset(x, y + s), strokeWidth = 3f)
        }
        ParticleShape.FLAME -> {
            drawCircle(alphaColor, size * lifeRatio * 1.2f, Offset(x, y))
        }
    }
}

private fun DrawScope.drawPlayer(engine: PizzaEscapeEngine, skin: ImageBitmap? = null) {
    val p = engine.player
    val cx = p.x
    val cy = p.y
    val facing = if (p.facingRight) 1f else -1f

    // Flame aura at Mach 3 / 4 or Hot Pepper
    if (p.machLevel >= 3 || p.hotPepperTimer > 0f) {
        val auraColor = if (p.machLevel == 4) Color(0x66FF1744) else Color(0x66FF9800)
        drawCircle(
            color = auraColor,
            radius = 36f,
            center = Offset(cx, cy - 28f)
        )
    }

    // A picture skin replaces the drawn chef
    if (skin != null) {
        if (p.isTaunting) {
            drawCircle(Color(0xFFFFF176), 44f, Offset(cx, cy - 42f), style = Stroke(4f))
        }
        val spriteH = 88f
        val spriteW = spriteH * skin.width.toFloat() / skin.height.toFloat()
        val running = p.isGrounded && Math.abs(p.vx) > 20f
        val bobY = if (running) sin(p.runCycle * 2f) * 3f else 0f
        val squash = if (p.isSliding) 0.62f else 1f
        val tilt = if (p.isDashing || p.machLevel >= 3) 10f else if (running) sin(p.runCycle) * 3f else 0f
        withTransform({
            translate(left = cx, top = cy + bobY)
            scale(scaleX = facing, scaleY = 1f, pivot = Offset.Zero)
            rotate(degrees = tilt, pivot = Offset.Zero)
        }) {
            drawImage(
                image = skin,
                dstOffset = IntOffset((-spriteW / 2f).roundToInt(), (-spriteH * squash).roundToInt()),
                dstSize = IntSize(spriteW.roundToInt(), (spriteH * squash).roundToInt()),
                filterQuality = FilterQuality.Medium
            )
        }
        if (p.invincibilityTimer > 0f) {
            drawCircle(Color(0x8800E5FF), 52f, Offset(cx, cy - 42f), style = Stroke(5f))
        }
        return
    }

    // Taunt Heroic Pose!
    if (p.isTaunting) {
        // Freeze-frame sparkling pose
        drawCircle(Color(0xFFFFF176), 34f, Offset(cx, cy - 28f), style = Stroke(4f))
        // Body
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - 16f, cy - 44f),
            size = Size(32f, 30f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        // Chef Hat
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - 14f, cy - 62f),
            size = Size(28f, 22f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Black mustache & triumphant eyes
        drawCircle(Color.Black, 4f, Offset(cx - 5f, cy - 36f))
        drawCircle(Color.Black, 4f, Offset(cx + 5f, cy - 36f))
        drawLine(Color.Black, Offset(cx - 12f, cy - 30f), Offset(cx + 12f, cy - 30f), strokeWidth = 5f)
        return
    }

    // Normal & Mach Running Chef
    val bob = if (p.isGrounded && Math.abs(p.vx) > 20f) sin(p.runCycle * 2f) * 4f else 0f

    // White Chef Uniform Body
    drawRoundRect(
        color = Color(0xFFFAFAFA),
        topLeft = Offset(cx - 16f, cy - 44f + bob),
        size = Size(32f, 28f),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Apron / Overalls
    drawRoundRect(
        color = Color(0xFF212121),
        topLeft = Offset(cx - 14f, cy - 26f + bob),
        size = Size(28f, 16f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Running legs
    val legOffset1 = if (p.isGrounded) sin(p.runCycle) * 10f else 6f
    val legOffset2 = if (p.isGrounded) -sin(p.runCycle) * 10f else -6f
    drawLine(
        color = Color(0xFF212121),
        start = Offset(cx - 6f, cy - 12f + bob),
        end = Offset(cx - 6f + legOffset1 * facing, cy),
        strokeWidth = 7f
    )
    drawLine(
        color = Color(0xFF212121),
        start = Offset(cx + 6f, cy - 12f + bob),
        end = Offset(cx + 6f + legOffset2 * facing, cy),
        strokeWidth = 7f
    )

    // Fluffy Chef Hat (tilted back if dashing!)
    val hatTilt = if (p.isDashing) -facing * 10f else 0f
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - 16f + hatTilt, cy - 64f + bob),
        size = Size(32f, 24f),
        cornerRadius = CornerRadius(12f, 12f)
    )
    drawCircle(Color.White, 12f, Offset(cx - 8f + hatTilt, cy - 62f + bob))
    drawCircle(Color.White, 12f, Offset(cx + 8f + hatTilt, cy - 62f + bob))

    // Expressive Panicked/Speedy Face
    val eyeX = cx + (facing * 4f)
    val eyeY = cy - 38f + bob
    // Big comical whites of eyes
    drawCircle(Color.White, 7f, Offset(eyeX - 5f, eyeY))
    drawCircle(Color.White, 7f, Offset(eyeX + 5f, eyeY))
    // Pupils (looking frantic toward movement or back toward pursuer!)
    val pupilLook = facing * 2f
    drawCircle(Color.Black, 3.5f, Offset(eyeX - 5f + pupilLook, eyeY))
    drawCircle(Color.Black, 3.5f, Offset(eyeX + 5f + pupilLook, eyeY))

    // Bushy Chef Mustache
    val mustacheY = cy - 30f + bob
    drawLine(
        color = Color(0xFF1E1E1E),
        start = Offset(eyeX - 12f, mustacheY),
        end = Offset(eyeX + 12f, mustacheY),
        strokeWidth = 6f
    )
}

private fun DrawScope.drawPursuer(engine: PizzaEscapeEngine) {
    val pursuer = engine.pursuer
    val cx = pursuer.x
    val r = pursuer.radius
    val phase = pursuer.floatPhase

    val isStunned = pursuer.state == PursuerState.STUNNED
    val isEnraged = pursuer.state == PursuerState.ENRAGED
    val chaseBob = if (isStunned) 0f else sin(phase * 2f) * 2.5f
    val cy = pursuer.y + chaseBob

    val outline = Color(0xFF140703)
    val crustColor = when {
        isStunned -> Color(0xFF7A7A7A)
        isEnraged -> Color(0xFF9C2A12)
        else -> Color(0xFFB8683A)
    }
    val cheeseInner = when {
        isStunned -> Color(0xFFB0B0B0)
        isEnraged -> Color(0xFFE4572E)
        else -> Color(0xFFF2C86B)
    }
    val cheeseOuter = when {
        isStunned -> Color(0xFF6E6E6E)
        isEnraged -> Color(0xFF8E1B0A)
        else -> Color(0xFFB5792F)
    }
    val pepperGreen = if (isStunned) Color(0xFF6E7F6E) else Color(0xFF4CAF50)

    // Small helper: a thick rounded stroke with a dark outline (looks like a pepper strip)
    fun pepper(path: Path, width: Float) {
        drawPath(path, outline, style = Stroke(width = width * 1.5f, cap = StrokeCap.Round))
        drawPath(path, pepperGreen, style = Stroke(width = width, cap = StrokeCap.Round))
    }

    // Crust + shaded cheese
    drawCircle(crustColor, r, Offset(cx, cy))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(cheeseInner, cheeseOuter),
            center = Offset(cx - r * 0.15f, cy - r * 0.2f),
            radius = r * 0.95f
        ),
        radius = r * 0.84f,
        center = Offset(cx, cy)
    )
    drawCircle(outline, r * 0.84f, Offset(cx, cy), style = Stroke(width = r * 0.04f))
    drawCircle(outline, r, Offset(cx, cy), style = Stroke(width = r * 0.05f))

    // Pineapple-ring eyes
    val eyeR = r * 0.25f
    val eyeY = cy - r * 0.14f
    val ringColor = when {
        isStunned -> Color(0xFFC9C6A0)
        isEnraged -> Color(0xFFFFB300)
        else -> Color(0xFFFFD54F)
    }
    val ringRim = when {
        isStunned -> Color(0xFF8A8870)
        isEnraged -> Color(0xFFB85C00)
        else -> Color(0xFFE09B00)
    }
    val holeColor = if (isStunned) Color(0xFF4A4A4A) else Color(0xFF1A0A04)
    val glow = if (isEnraged) Color(0xFFFF1744) else Color(0xFFFFEB3B)
    val px = cos(pursuer.angle) * r * 0.03f
    val py = sin(pursuer.angle) * r * 0.02f
    for (sx in listOf(-1f, 1f)) {
        val ex = cx + sx * r * 0.4f
        drawCircle(ringColor, eyeR, Offset(ex, eyeY))
        // fibres of the pineapple slice
        for (f in 0 until 10) {
            val fa = f * 2f * PI.toFloat() / 10f
            drawLine(
                ringRim,
                Offset(ex + cos(fa) * eyeR * 0.5f, eyeY + sin(fa) * eyeR * 0.5f),
                Offset(ex + cos(fa) * eyeR * 0.88f, eyeY + sin(fa) * eyeR * 0.88f),
                strokeWidth = r * 0.025f
            )
        }
        drawCircle(ringRim, eyeR, Offset(ex, eyeY), style = Stroke(width = r * 0.05f))
        drawCircle(outline, eyeR, Offset(ex, eyeY), style = Stroke(width = r * 0.025f))
        // dark core of the slice
        drawCircle(holeColor, eyeR * 0.4f, Offset(ex, eyeY))
        if (isStunned) {
            drawLine(outline, Offset(ex - eyeR * 0.5f, eyeY - eyeR * 0.5f), Offset(ex + eyeR * 0.5f, eyeY + eyeR * 0.5f), strokeWidth = r * 0.07f)
            drawLine(outline, Offset(ex + eyeR * 0.5f, eyeY - eyeR * 0.5f), Offset(ex - eyeR * 0.5f, eyeY + eyeR * 0.5f), strokeWidth = r * 0.07f)
        } else {
            val eyeGlowAlpha = (0.2f + pursuer.eyeGlow * 0.6f).coerceIn(0.2f, 0.8f)
            // glowing slit pupil in the core that follows the player
            drawCircle(glow.copy(alpha = eyeGlowAlpha * 0.22f), eyeR * 0.8f, Offset(ex, eyeY))
            drawCircle(glow.copy(alpha = eyeGlowAlpha), eyeR * 0.34f, Offset(ex + px, eyeY + py))
            drawLine(glow.copy(alpha = eyeGlowAlpha), Offset(ex + px, eyeY + py - eyeR * 0.28f), Offset(ex + px, eyeY + py + eyeR * 0.28f), strokeWidth = r * 0.045f)
        }
    }

    // Angry pepper brows
    for (sx in listOf(-1f, 1f)) {
        val brow = Path().apply {
            moveTo(cx + sx * r * 0.8f, cy - r * 0.5f)
            quadraticTo(cx + sx * r * 0.5f, cy - r * 0.78f, cx + sx * r * 0.08f, cy - r * 0.3f)
        }
        pepper(brow, r * 0.1f)
    }

    // Little nose
    drawCircle(Color(0xFFC9854F), r * 0.1f, Offset(cx, cy + r * 0.14f))
    drawCircle(outline, r * 0.1f, Offset(cx, cy + r * 0.14f), style = Stroke(width = r * 0.03f))

    if (isStunned) {
        // Flat dazed mouth
        drawLine(outline, Offset(cx - r * 0.35f, cy + r * 0.5f), Offset(cx + r * 0.35f, cy + r * 0.45f), strokeWidth = r * 0.07f)

        // Orbiting pale stars
        for (i in 0 until 4) {
            val starAngle = phase * 3f + (i * PI.toFloat() / 2f)
            val sx = cx + cos(starAngle) * (r + 18f)
            val sy = cy + sin(starAngle) * (r + 14f)
            drawCircle(Color(0xFFFFF59D), r * 0.1f, Offset(sx, sy))
        }
    } else {
        // Wide grinning mouth
        val mouth = Path().apply {
            moveTo(cx - r * 0.64f, cy + r * 0.26f)
            quadraticTo(cx, cy + r * 0.4f, cx + r * 0.64f, cy + r * 0.26f)
            quadraticTo(cx, cy + r * 1.15f, cx - r * 0.64f, cy + r * 0.26f)
            close()
        }
        drawPath(mouth, Color(0xFF0A0303))

        val toothColor = Color(0xFFEFE6D2)
        // Top fangs hang from the upper lip
        for (k in 0 until 11) {
            val t = (k + 0.5f) / 11f
            val tx = cx + r * (-0.64f + 1.28f * t)
            val ty = cy + r * (0.26f + 0.28f * t * (1f - t))
            val len = if (k % 2 == 0) 0.18f else 0.12f
            val tooth = Path().apply {
                moveTo(tx - r * 0.06f, ty)
                lineTo(tx + r * 0.06f, ty)
                lineTo(tx, ty + r * len)
                close()
            }
            drawPath(tooth, toothColor)
        }
        // Bottom teeth point up from the lower lip
        for (j in 0 until 8) {
            val t = (j + 0.5f) / 8f
            val tx = cx + r * (-0.64f + 1.28f * t)
            val ty = cy + r * (0.26f + 1.78f * t * (1f - t))
            val len = if (j % 2 == 0) 0.15f else 0.1f
            val tooth = Path().apply {
                moveTo(tx - r * 0.065f, ty)
                lineTo(tx + r * 0.065f, ty)
                lineTo(tx, ty - r * len)
                close()
            }
            drawPath(tooth, toothColor)
        }

        // Green pepper lips
        val upperLip = Path().apply {
            moveTo(cx - r * 0.64f, cy + r * 0.26f)
            quadraticTo(cx, cy + r * 0.4f, cx + r * 0.64f, cy + r * 0.26f)
        }
        val lowerLip = Path().apply {
            moveTo(cx + r * 0.64f, cy + r * 0.26f)
            quadraticTo(cx, cy + r * 1.15f, cx - r * 0.64f, cy + r * 0.26f)
        }
        pepper(upperLip, r * 0.09f)
        pepper(lowerLip, r * 0.1f)
    }
}

private fun DrawScope.drawDangerVignette(w: Float, h: Float, distance: Float) {
    if (distance > 500f) return
    val intensity = ((500f - distance) / 500f).coerceIn(0f, 1f)
    val vignetteAlpha = intensity * 0.45f

    // Red warning vignette borders
    val borderThickness = 32f * intensity
    drawRect(
        color = Color(0xFFFF1744).copy(alpha = vignetteAlpha),
        topLeft = Offset(0f, 0f),
        size = Size(w, borderThickness)
    )
    drawRect(
        color = Color(0xFFFF1744).copy(alpha = vignetteAlpha),
        topLeft = Offset(0f, h - borderThickness),
        size = Size(w, borderThickness)
    )
    drawRect(
        color = Color(0xFFFF1744).copy(alpha = vignetteAlpha),
        topLeft = Offset(0f, 0f),
        size = Size(borderThickness, h)
    )
    drawRect(
        color = Color(0xFFFF1744).copy(alpha = vignetteAlpha),
        topLeft = Offset(w - borderThickness, 0f),
        size = Size(borderThickness, h)
    )
}

private fun DrawScope.drawPursuerOffscreenIndicator(
    screenW: Float,
    screenH: Float,
    camX: Float,
    camY: Float,
    pursuerX: Float,
    pursuerY: Float,
    zoom: Float
) {
    // Relative to screen center (in screen pixels)
    val relX = (pursuerX - camX) * zoom
    val relY = (pursuerY - camY) * zoom

    val halfW = screenW / 2f - 40f
    val halfH = screenH / 2f - 70f

    // Check if pursuer is offscreen
    if (Math.abs(relX) > halfW || Math.abs(relY) > halfH) {
        val angle = atan2(relY, relX)
        val edgeX = (screenW / 2f + cos(angle) * halfW).coerceIn(40f, screenW - 40f)
        val edgeY = (screenH / 2f + sin(angle) * halfH).coerceIn(60f, screenH - 60f)

        // Pulsing warning radar pointer
        drawCircle(Color(0xFFD50000), 18f, Offset(edgeX, edgeY))
        drawCircle(Color(0xFFFFD54F), 10f, Offset(edgeX, edgeY))

        // Exclamation mark
        drawLine(Color.Black, Offset(edgeX, edgeY - 6f), Offset(edgeX, edgeY + 2f), strokeWidth = 3f)
        drawCircle(Color.Black, 1.5f, Offset(edgeX, edgeY + 6f))
    }
}
