package com.example.game.engine

import androidx.compose.ui.graphics.Color
import com.example.game.model.Collectible
import com.example.game.model.CollectibleType
import com.example.game.model.FinalEscapeHazard
import com.example.game.model.FinalEscapeSection
import com.example.game.model.FinalEscapeStatus
import com.example.game.model.FinalHazardKind
import com.example.game.model.GameDifficulty
import com.example.game.model.GameState
import com.example.game.model.GameStats
import com.example.game.model.GhostTrail
import com.example.game.model.Particle
import com.example.game.model.ParticleShape
import com.example.game.model.Platform
import com.example.game.model.PlatformType
import com.example.game.model.Player
import com.example.game.model.Pursuer
import com.example.game.model.PursuerState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class PizzaEscapeEngine(
    var difficulty: GameDifficulty = GameDifficulty.CLASSIC
) {
    val worldWidth = 2800f
    val worldHeight = 2000f

    val player = Player(x = 350f, y = 1700f)
    val pursuer = Pursuer(x = 100f, y = 800f)
    val stats = GameStats(
        timeRemaining = difficulty.durationSeconds,
        totalTime = difficulty.durationSeconds
    )

    var gameState: GameState = GameState.MENU
    val platforms = mutableListOf<Platform>()
    val collectibles = mutableListOf<Collectible>()
    val particles = mutableListOf<Particle>()
    val ghostTrails = mutableListOf<GhostTrail>()

    // Optional Boss Rift encounter in Escape mode (does not replace the pursuit)
    var bossRiftVisible = false
    var bossRiftSpawned = false
    var bossRiftUsed = false
    var bossRiftPulse = 0f
    val bossRiftX = 1450f
    val bossRiftY = 1330f

    private val finalEscapeCountdownSeconds: Float = 240f
    private val finalEscapePhysicsMaxDt: Float = 0.04f
    private val finalEscapeLedgeAssist: Float = 18f
    private val finalEscapeBounceGrace: Float = 0.35f

    var finalEscapeActive: Boolean = false
    var finalEscapeStatus: FinalEscapeStatus = FinalEscapeStatus.READY
    var finalEscapeTimer: Float = 0f
    var finalEscapeElapsed: Float = 0f
    var finalEscapeCinematicTimer: Float = 0f
    var finalEscapeSection: FinalEscapeSection = FinalEscapeSection.THE_COLLAPSE
    var finalEscapeExitX: Float = 2500f
    var finalEscapeExitY: Float = 430f
    var finalEscapeExitRevealX: Float = 2200f
    var finalEscapeExitVisible: Boolean = false
    var finalEscapeExitReached: Boolean = false
    var finalEscapeChaseStarted: Boolean = false
    val finalEscapeHazards = mutableListOf<FinalEscapeHazard>()

    // Inputs
    var inputLeft = false
    var inputRight = false
    var inputDash = false
    var inputDown = false

    // Screen Shake & Camera
    var screenShake: Float = 0f
    var cameraX: Float = 0f
    var cameraY: Float = 0f

    // Events to signal to Audio/Haptics
    var onJumpEvent: (() -> Unit)? = null
    var onMachBoostEvent: (() -> Unit)? = null
    var onWallSmashEvent: (() -> Unit)? = null
    var onCollectEvent: (() -> Unit)? = null
    var onTauntParryEvent: (() -> Unit)? = null
    var onBounceEvent: (() -> Unit)? = null
    var onPursuerAlertEvent: (() -> Unit)? = null
    var onCaughtEvent: (() -> Unit)? = null
    var onVictoryEvent: (() -> Unit)? = null
    var onBossRiftEvent: (() -> Unit)? = null
    var onBossRiftAppearEvent: (() -> Unit)? = null

    private var alertSoundCooldown = 0f
    private var coyoteTimer = 0f
    private var jumpBufferTimer = 0f
    private val random = Random(System.currentTimeMillis())

    init {
        buildWorld()
    }

    fun startNewGame(newDifficulty: GameDifficulty = difficulty) {
        difficulty = newDifficulty
        finalEscapeActive = false
        finalEscapeStatus = FinalEscapeStatus.CLOSED
        finalEscapeChaseStarted = false
        finalEscapeExitVisible = false
        finalEscapeExitReached = false
        finalEscapeHazards.clear()
        platforms.clear()
        collectibles.clear()
        particles.clear()
        ghostTrails.clear()
        buildWorld()

        player.x = 350f
        player.y = 1700f
        player.vx = 0f
        player.vy = 0f
        player.machLevel = 0
        player.isDashing = false
        player.isSliding = false
        player.isTaunting = false
        player.tauntTimer = 0f
        player.hotPepperTimer = 0f
        player.invincibilityTimer = 1.5f // brief initial grace
        player.runCycle = 0f
        coyoteTimer = 0f
        jumpBufferTimer = 0f

        pursuer.x = 2200f
        pursuer.y = 400f
        pursuer.vx = 0f
        pursuer.vy = 0f
        pursuer.state = PursuerState.CHASING
        pursuer.stunTimer = 0f
        pursuer.speed = difficulty.pursuerBaseSpeed

        stats.totalTime = difficulty.durationSeconds
        stats.timeRemaining = difficulty.durationSeconds
        stats.score = 0
        stats.combo = 0
        stats.comboTimer = 0f
        stats.maxCombo = 0
        stats.toppingsCollected = 0
        stats.blocksDestroyed = 0
        stats.tauntsPerformed = 0
        stats.pursuerDistance = 1000f
        stats.rank = "D"

        bossRiftVisible = false
        bossRiftSpawned = false
        bossRiftUsed = false
        bossRiftPulse = 0f

        screenShake = 0f
        alertSoundCooldown = 0f
        gameState = GameState.RUNNING
    }

    fun startFinalEscape() {
        finalEscapeActive = true
        finalEscapeStatus = FinalEscapeStatus.INTRO
        finalEscapeTimer = finalEscapeCountdownSeconds
        finalEscapeElapsed = 0f
        finalEscapeCinematicTimer = 2.4f
        finalEscapeSection = FinalEscapeSection.THE_COLLAPSE
        finalEscapeExitX = 2500f
        finalEscapeExitY = 430f
        finalEscapeExitRevealX = 2200f
        finalEscapeExitVisible = false
        finalEscapeExitReached = false
        finalEscapeChaseStarted = false
        finalEscapeHazards.clear()
        platforms.clear()
        collectibles.clear()
        particles.clear()
        ghostTrails.clear()
        bossRiftVisible = false
        bossRiftSpawned = false
        bossRiftUsed = false
        bossRiftPulse = 0f

        buildFinalEscapeWorld()

        inputLeft = false
        inputRight = false
        inputDash = false
        inputDown = false

        player.x = 80f
        player.y = 1920f
        player.vx = 0f
        player.vy = 0f
        player.machLevel = 0
        player.machRunTimer = 0f
        player.isDashing = false
        player.isSliding = false
        player.isTaunting = false
        player.tauntTimer = 0f
        player.hotPepperTimer = 0f
        player.invincibilityTimer = 1.5f
        player.isGrounded = true
        player.isTouchingWall = false
        player.wallDirection = 0
        player.facingRight = true
        player.runCycle = 0f
        coyoteTimer = 0f
        jumpBufferTimer = 0f

        pursuer.x = -300f
        pursuer.y = 800f
        pursuer.vx = 0f
        pursuer.vy = 0f
        pursuer.state = PursuerState.CHASING
        pursuer.stunTimer = 0f
        pursuer.floatPhase = 0f
        pursuer.eyeGlow = 0f
        pursuer.angle = 0f
        pursuer.speed = difficulty.pursuerBaseSpeed * 1.35f

        stats.totalTime = finalEscapeCountdownSeconds
        stats.timeRemaining = finalEscapeCountdownSeconds
        stats.score = 0
        stats.combo = 0
        stats.comboTimer = 0f
        stats.maxCombo = 0
        stats.toppingsCollected = 0
        stats.blocksDestroyed = 0
        stats.tauntsPerformed = 0
        stats.pursuerDistance = 1000f
        stats.rank = "D"

        screenShake = 0f
        alertSoundCooldown = 0f
        finalEscapeElapsed = 0f
        gameState = GameState.RUNNING
    }

    fun restartFinalEscape() {
        startFinalEscape()
    }

    fun closeFinalEscape() {
        finalEscapeActive = false
        finalEscapeStatus = FinalEscapeStatus.CLOSED
        finalEscapeChaseStarted = false
        finalEscapeExitVisible = false
        finalEscapeExitReached = false
        finalEscapeHazards.clear()
    }

    fun caughtFinalEscape() {
        finalEscapeStatus = FinalEscapeStatus.CAUGHT
    }

    fun timeOutFinalEscape() {
        finalEscapeStatus = FinalEscapeStatus.TIME_UP
    }

    fun victoryFinalEscape() {
        finalEscapeStatus = FinalEscapeStatus.VICTORY
        finalEscapeActive = false
        finalEscapeExitReached = true
        finalEscapeExitVisible = false
        finalEscapeChaseStarted = false
        finalEscapeCinematicTimer = 0f
        triggerVictory()
    }

    private fun updateFinalEscape(realDt: Float) {
        val timerDt = realDt.coerceIn(0.001f, 0.5f)
        val physicsDt = realDt.coerceIn(0.001f, finalEscapePhysicsMaxDt)
        when (finalEscapeStatus) {
            FinalEscapeStatus.READY -> {
            }
            FinalEscapeStatus.INTRO -> {
                inputLeft = false
                inputRight = false
                inputDash = false
                inputDown = false
                finalEscapeCinematicTimer -= timerDt
                if (finalEscapeCinematicTimer <= 0f) {
                    finalEscapeStatus = FinalEscapeStatus.RUNNING
                    finalEscapeChaseStarted = true
                    finalEscapeTimer = finalEscapeCountdownSeconds
                }
            }
            FinalEscapeStatus.RUNNING -> {
                finalEscapeElapsed += timerDt
                finalEscapeTimer -= timerDt
                stats.timeRemaining = finalEscapeTimer
                if (finalEscapeTimer <= 0f) {
                    timeOutFinalEscape()
                    restartFinalEscape()
                    return
                }

                updateFinalEscapeSection()
                updateFinalEscapeTransientState(physicsDt)
                val dxP = pursuer.x - player.x
                val dyP = pursuer.y - player.y
                stats.pursuerDistance = sqrt(dxP * dxP + dyP * dyP)
                updatePursuer(physicsDt)

                if (finalEscapeStatus == FinalEscapeStatus.CAUGHT) {
                    restartFinalEscape()
                    return
                }

                updatePlayerPhysics(physicsDt)
                updateFinalEscapeHazards(physicsDt)
                if (finalEscapeStatus == FinalEscapeStatus.CAUGHT) {
                    restartFinalEscape()
                    return
                }
                updateCollectibles(physicsDt)
                checkFinalEscapeExit()
                updateParticles(physicsDt)
                updateCamera(physicsDt)
                updateRank()
            }
            FinalEscapeStatus.CAUGHT -> restartFinalEscape()
            FinalEscapeStatus.TIME_UP -> restartFinalEscape()
            FinalEscapeStatus.VICTORY -> {
            }
            FinalEscapeStatus.CLOSED -> {
            }
        }
    }

    private fun updateFinalEscapeTransientState(dt: Float) {
        if (player.invincibilityTimer > 0f) {
            player.invincibilityTimer = (player.invincibilityTimer - dt).coerceAtLeast(0f)
        }
        if (player.hotPepperTimer > 0f) {
            player.hotPepperTimer = (player.hotPepperTimer - dt).coerceAtLeast(0f)
        }
        if (player.isTaunting) {
            player.tauntTimer -= dt
            if (player.tauntTimer <= 0f) {
                player.tauntTimer = 0f
                player.isTaunting = false
            }
        }
        if (stats.comboTimer > 0f) {
            stats.comboTimer -= dt
            if (stats.comboTimer <= 0f) {
                stats.combo = 0
            }
        }
        if (screenShake > 0f) {
            screenShake = (screenShake - dt * 24f).coerceAtLeast(0f)
        }
    }

    private fun updateFinalEscapeSection() {
        val nextSection = when (finalEscapeSection) {
            FinalEscapeSection.THE_COLLAPSE ->
                if (player.x >= 560f) FinalEscapeSection.THE_KITCHEN_RUN else null
            FinalEscapeSection.THE_KITCHEN_RUN ->
                if (player.x >= 1120f) FinalEscapeSection.THE_BROKEN_PATH else null
            FinalEscapeSection.THE_BROKEN_PATH ->
                if (player.x >= 1680f) FinalEscapeSection.THE_FINAL_CHASE else null
            FinalEscapeSection.THE_FINAL_CHASE ->
                if (player.x >= finalEscapeExitRevealX) FinalEscapeSection.THE_LAST_DELIVERY else null
            FinalEscapeSection.THE_LAST_DELIVERY -> null
        } ?: return

        finalEscapeSection = nextSection
        if (nextSection == FinalEscapeSection.THE_LAST_DELIVERY) {
            finalEscapeExitVisible = true
        }
    }

    private fun updateFinalEscapeHazards(dt: Float) {
        for (hazard in finalEscapeHazards) {
            hazard.phaseOffset += dt
            val cycle = hazard.phaseOffset % hazard.period
            if (cycle >= hazard.activeDuration) continue
            val hitsPlayer = player.left < hazard.x + hazard.width &&
                player.right > hazard.x &&
                player.top < hazard.y + hazard.height &&
                player.bottom > hazard.y
            if (hitsPlayer && player.invincibilityTimer <= 0f) {
                caughtFinalEscape()
                return
            }
        }
    }

    private fun checkFinalEscapeExit() {
        if (finalEscapeStatus != FinalEscapeStatus.RUNNING) return
        if (!finalEscapeExitVisible && player.x >= finalEscapeExitRevealX) {
            finalEscapeExitVisible = true
        }
        if (finalEscapeExitVisible && !finalEscapeExitReached && playerIntersectsFinalEscapeExit()) {
            victoryFinalEscape()
        }
    }

    private fun playerIntersectsFinalEscapeExit(): Boolean {
        val halfWidth = 28f
        val halfHeight = 28f
        val exitLeft = finalEscapeExitX - halfWidth
        val exitRight = finalEscapeExitX + halfWidth
        val exitTop = finalEscapeExitY - halfHeight
        val exitBottom = finalEscapeExitY + halfHeight
        return player.left < exitRight &&
            player.right > exitLeft &&
            player.top < exitBottom &&
            player.bottom > exitTop
    }

    private fun buildFinalEscapeWorld() {
        var id = 0

        platforms.add(Platform(id++, 0f, 1920f, worldWidth, 80f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 0f, 0f, worldWidth, 40f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 0f, 0f, 40f, worldHeight, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, worldWidth - 40f, 0f, 40f, worldHeight, PlatformType.CRUST_SOLID))

        // Section 1 - THE COLLAPSE
        platforms.add(Platform(id++, 160f, 1720f, 400f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 400f, 1500f, 160f, 32f, PlatformType.CRUST_SOLID))

        // Section 2 - THE KITCHEN RUN
        platforms.add(Platform(id++, 560f, 1620f, 280f, 32f, PlatformType.SPEED_RAIL))
        platforms.add(Platform(id++, 840f, 1320f, 280f, 32f, PlatformType.CRUST_SOLID))

        // Section 3 - THE BROKEN PATH
        platforms.add(Platform(id++, 1120f, 1380f, 180f, 32f, PlatformType.MELTING_CHEESE))
        platforms.add(Platform(id++, 1300f, 1260f, 180f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 1480f, 1120f, 200f, 32f, PlatformType.BOUNCY_MUSHROOM))

        // Section 4 - THE FINAL CHASE
        platforms.add(Platform(id++, 1680f, 1180f, 200f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 1880f, 980f, 180f, 32f, PlatformType.SPEED_RAIL))
        platforms.add(Platform(id++, 2060f, 820f, 140f, 32f, PlatformType.CRUST_SOLID))

        // Section 5 - THE LAST DELIVERY
        platforms.add(Platform(id++, 2200f, 620f, 180f, 32f, PlatformType.MELTING_CHEESE))
        platforms.add(Platform(id++, 2380f, 430f, 120f, 32f, PlatformType.CRUST_SOLID))

        finalEscapeHazards.add(FinalEscapeHazard(FinalHazardKind.STEAM, 300f, 1660f, 40f, 40f))
        finalEscapeHazards.add(FinalEscapeHazard(FinalHazardKind.SAW, 1000f, 1280f, 60f, 30f))
        finalEscapeHazards.add(FinalEscapeHazard(FinalHazardKind.FIRE, 1560f, 1080f, 60f, 30f))
        finalEscapeHazards.add(FinalEscapeHazard(FinalHazardKind.FIRE, 2280f, 580f, 60f, 30f))
    }

    private fun buildWorld() {
        var id = 0

        // Outer boundaries
        platforms.add(Platform(id++, 0f, 1920f, worldWidth, 80f, PlatformType.CRUST_SOLID)) // Floor
        platforms.add(Platform(id++, 0f, 0f, worldWidth, 40f, PlatformType.CRUST_SOLID)) // Ceiling
        platforms.add(Platform(id++, 0f, 0f, 40f, worldHeight, PlatformType.CRUST_SOLID)) // Left Wall
        platforms.add(Platform(id++, worldWidth - 40f, 0f, 40f, worldHeight, PlatformType.CRUST_SOLID)) // Right Wall

        // Floor 1 platforms & obstacles (Y ~ 1550 - 1850)
        platforms.add(Platform(id++, 160f, 1720f, 280f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 560f, 1620f, 340f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 980f, 1680f, 160f, 32f, PlatformType.BOUNCY_MUSHROOM)) // Bouncy pad
        platforms.add(Platform(id++, 1220f, 1620f, 420f, 32f, PlatformType.SPEED_RAIL)) // Speed rail
        platforms.add(Platform(id++, 1740f, 1620f, 80f, 100f, PlatformType.CRUST_BREAKABLE)) // Breakable wall
        platforms.add(Platform(id++, 1920f, 1680f, 300f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 2320f, 1620f, 180f, 32f, PlatformType.BOUNCY_MUSHROOM)) // Super bounce

        // Floor 2 platforms & vertical shafts (Y ~ 1150 - 1450)
        platforms.add(Platform(id++, 240f, 1380f, 420f, 32f, PlatformType.MELTING_CHEESE))
        platforms.add(Platform(id++, 760f, 1320f, 360f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 1220f, 1260f, 80f, 180f, PlatformType.CRUST_BREAKABLE)) // Vertical barrier
        platforms.add(Platform(id++, 1400f, 1320f, 400f, 32f, PlatformType.SPEED_RAIL))
        platforms.add(Platform(id++, 1900f, 1280f, 200f, 32f, PlatformType.BOUNCY_MUSHROOM))
        platforms.add(Platform(id++, 2180f, 1340f, 340f, 32f, PlatformType.CRUST_SOLID))

        // Floor 3 platforms (Y ~ 750 - 1050)
        platforms.add(Platform(id++, 140f, 980f, 360f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 600f, 920f, 160f, 32f, PlatformType.BOUNCY_MUSHROOM))
        platforms.add(Platform(id++, 860f, 880f, 500f, 32f, PlatformType.SPEED_RAIL))
        platforms.add(Platform(id++, 1460f, 920f, 120f, 120f, PlatformType.CRUST_BREAKABLE))
        platforms.add(Platform(id++, 1680f, 880f, 440f, 32f, PlatformType.MELTING_CHEESE))
        platforms.add(Platform(id++, 2220f, 940f, 340f, 32f, PlatformType.CRUST_SOLID))

        // Floor 4 Spire Balcony & Rooftop chutes (Y ~ 350 - 650)
        platforms.add(Platform(id++, 200f, 580f, 460f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 760f, 520f, 180f, 32f, PlatformType.BOUNCY_MUSHROOM))
        platforms.add(Platform(id++, 1040f, 460f, 620f, 32f, PlatformType.SPEED_RAIL))
        platforms.add(Platform(id++, 1760f, 460f, 80f, 140f, PlatformType.CRUST_BREAKABLE))
        platforms.add(Platform(id++, 1940f, 520f, 480f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 2500f, 460f, 160f, 32f, PlatformType.BOUNCY_MUSHROOM))

        // Central vertical shaft platforms & towers
        platforms.add(Platform(id++, 1340f, 680f, 220f, 32f, PlatformType.CRUST_SOLID))
        platforms.add(Platform(id++, 1340f, 1080f, 220f, 32f, PlatformType.BOUNCY_MUSHROOM))
        platforms.add(Platform(id++, 1340f, 1480f, 220f, 32f, PlatformType.CRUST_SOLID))

        // Spawn Collectibles
        var cId = 0
        val toppingTypes = listOf(
            CollectibleType.PEPPERONI,
            CollectibleType.MUSHROOM,
            CollectibleType.OLIVE,
            CollectibleType.CHEESE_SLICE
        )

        // Add toppings across platforms
        for (p in platforms) {
            if (p.type != PlatformType.CRUST_BREAKABLE && p.width >= 160f && p.height <= 40f) {
                val count = (p.width / 100f).toInt().coerceIn(1, 4)
                val step = p.width / (count + 1)
                for (i in 1..count) {
                    val type = toppingTypes[random.nextInt(toppingTypes.size)]
                    collectibles.add(
                        Collectible(
                            id = cId++,
                            x = p.x + step * i,
                            y = p.y - 28f,
                            type = type
                        )
                    )
                }
            }
        }

        // Special Hot Peppers for max Mach speed & pursuer stun
        collectibles.add(Collectible(cId++, 1150f, 420f, 20f, CollectibleType.HOT_PEPPER))
        collectibles.add(Collectible(cId++, 2360f, 1300f, 20f, CollectibleType.HOT_PEPPER))
        collectibles.add(Collectible(cId++, 300f, 1340f, 20f, CollectibleType.HOT_PEPPER))

        // Pizza Clocks
        collectibles.add(Collectible(cId++, 1450f, 640f, 22f, CollectibleType.PIZZA_CLOCK))
        collectibles.add(Collectible(cId++, 2040f, 1640f, 22f, CollectibleType.PIZZA_CLOCK))
    }

    fun jump() {
        if (gameState != GameState.RUNNING) return
        if (finalEscapeActive && finalEscapeStatus == FinalEscapeStatus.INTRO) return

        if (player.isGrounded || coyoteTimer > 0f) {
            // Normal / Mach jump (higher than before so the floors are reachable)
            val jumpPower = when (player.machLevel) {
                4 -> -1050f
                3 -> -1000f
                2 -> -960f
                else -> -920f
            }
            player.vy = jumpPower
            player.isGrounded = false
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            spawnJumpParticles()
            onJumpEvent?.invoke()
        } else if (player.isTouchingWall) {
            // Wall Kick / Wall Jump
            player.vy = -900f
            player.vx = -player.wallDirection * 620f
            player.facingRight = player.wallDirection < 0
            player.machLevel = maxOf(player.machLevel, 2)
            spawnWallHitParticles(player.x, player.y - 30f)
            onJumpEvent?.invoke()
        } else {
            // Pressed a bit early: remember it for a moment and jump on landing
            jumpBufferTimer = 0.15f
        }
    }

    fun triggerTaunt() {
        if (gameState != GameState.RUNNING) return
        if (player.isTaunting) return

        player.isTaunting = true
        player.tauntTimer = 0.35f
        stats.tauntsPerformed++

        // Check if pursuer is close for parry
        val dx = pursuer.x - player.x
        val dy = pursuer.y - player.y
        val dist = sqrt(dx * dx + dy * dy)

        if (dist < 260f) {
            // PARRY SUCCESS!
            pursuer.state = PursuerState.STUNNED
            pursuer.stunTimer = 3.0f
            // Knock pursuer back
            val angle = atan2(dy, dx)
            pursuer.vx = cos(angle) * 450f
            pursuer.vy = sin(angle) * 450f
            pursuer.x += cos(angle) * 120f
            pursuer.y += sin(angle) * 120f

            stats.score += 500
            stats.combo++
            stats.comboTimer = 5f
            screenShake = 14f

            // Parry sparks
            for (i in 0 until 18) {
                val a = random.nextFloat() * 2 * Math.PI.toFloat()
                val spd = random.nextFloat() * 400f + 150f
                particles.add(
                    Particle(
                        x = player.x,
                        y = player.y - 30f,
                        vx = cos(a) * spd,
                        vy = sin(a) * spd,
                        color = Color(0xFFFFEB3B),
                        size = random.nextFloat() * 9f + 5f,
                        life = 0.5f,
                        maxLife = 0.5f,
                        shape = ParticleShape.STAR
                    )
                )
            }
            onTauntParryEvent?.invoke()
        } else {
            // Simple comical taunt pose
            stats.score += 25
            for (i in 0 until 6) {
                particles.add(
                    Particle(
                        x = player.x + (random.nextFloat() - 0.5f) * 40f,
                        y = player.y - 40f,
                        vx = (random.nextFloat() - 0.5f) * 80f,
                        vy = -random.nextFloat() * 120f,
                        color = Color(0xFFFFD54F),
                        size = 6f,
                        life = 0.4f,
                        maxLife = 0.4f,
                        shape = ParticleShape.SPARK
                    )
                )
            }
            onTauntParryEvent?.invoke()
        }
    }

    fun update(dt: Float, realDt: Float = dt) {
        if (finalEscapeActive) {
            if (gameState == GameState.RUNNING) {
                updateFinalEscape(realDt)
            }
            return
        }

        if (gameState != GameState.RUNNING) return

        val clampedDt = dt.coerceIn(0.001f, 0.05f)

        // 1. Countdown Timer (عليك الهروب حتى ينفذ الوقت)
        // Uses the real elapsed time so the countdown always ends, even if the phone lags
        stats.timeRemaining -= realDt.coerceIn(0.001f, 0.5f)
        if (stats.timeRemaining <= 0f) {
            stats.timeRemaining = 0f
            triggerVictory()
            return
        }

        // Proximity alert sound & haptics update
        alertSoundCooldown -= clampedDt
        val dxP = pursuer.x - player.x
        val dyP = pursuer.y - player.y
        stats.pursuerDistance = sqrt(dxP * dxP + dyP * dyP)

        if (stats.pursuerDistance < 320f && alertSoundCooldown <= 0f && pursuer.state != PursuerState.STUNNED) {
            onPursuerAlertEvent?.invoke()
            alertSoundCooldown = if (stats.pursuerDistance < 180f) 0.6f else 1.2f
        }

        // Combo timer
        if (stats.comboTimer > 0f) {
            stats.comboTimer -= clampedDt
            if (stats.comboTimer <= 0f) {
                stats.combo = 0
            }
        }
        stats.maxCombo = maxOf(stats.maxCombo, stats.combo)

        // Screen Shake decay
        if (screenShake > 0f) {
            screenShake = (screenShake - clampedDt * 24f).coerceAtLeast(0f)
        }

        // Hot Pepper & Invincibility timer
        if (player.hotPepperTimer > 0f) {
            player.hotPepperTimer -= clampedDt
            player.machLevel = 4
            // Spawn fire particles
            particles.add(
                Particle(
                    x = player.x + (random.nextFloat() - 0.5f) * 30f,
                    y = player.y - 20f + (random.nextFloat() - 0.5f) * 20f,
                    vx = -player.vx * 0.2f + (random.nextFloat() - 0.5f) * 60f,
                    vy = -random.nextFloat() * 120f,
                    color = if (random.nextBoolean()) Color(0xFFFF5722) else Color(0xFFFFD600),
                    size = random.nextFloat() * 8f + 6f,
                    life = 0.35f,
                    maxLife = 0.35f,
                    shape = ParticleShape.FLAME
                )
            )
        }
        if (player.invincibilityTimer > 0f) {
            player.invincibilityTimer -= clampedDt
        }

        // Taunt timer
        if (player.isTaunting) {
            player.tauntTimer -= clampedDt
            if (player.tauntTimer <= 0f) {
                player.isTaunting = false
            }
        }

        // 2. Player Physics & Mach System
        updatePlayerPhysics(clampedDt)

        // 3. Pursuer AI & Movement
        updatePursuer(clampedDt)

        // 4. Collectibles & Bobbing
        updateCollectibles(clampedDt)

        // 5. Optional Boss Rift portal (entering it pauses the escape for the encounter)
        updateBossRift(clampedDt)

        // 6. Particles & Ghost Trails
        updateParticles(clampedDt)

        // 7. Camera Follow with Smooth Lerp
        updateCamera(clampedDt)

        // 8. Calculate Current Rank
        updateRank()
    }

    private fun updateBossRift(dt: Float) {
        if (!bossRiftSpawned && !bossRiftUsed &&
            stats.timeRemaining <= stats.totalTime - 15f
        ) {
            bossRiftSpawned = true
            bossRiftVisible = true
            bossRiftPulse = 0f
            onBossRiftAppearEvent?.invoke()
        }
        if (!bossRiftVisible) return

        bossRiftPulse += dt
        val dx = player.x - bossRiftX
        val dy = (player.y - player.height / 2f) - bossRiftY
        if (dx * dx + dy * dy <= 64f * 64f) {
            bossRiftVisible = false
            bossRiftUsed = true
            gameState = GameState.PAUSED
            onBossRiftEvent?.invoke()
        }
    }

    /** Called by the ViewModel when the optional boss rift encounter ends. */
    fun returnFromBossRift(victory: Boolean, bonusScore: Int, timeBonus: Float) {
        bossRiftVisible = false
        bossRiftUsed = true
        if (victory) {
            stats.score += bonusScore.coerceAtLeast(0)
            stats.timeRemaining = (stats.timeRemaining + timeBonus)
                .coerceIn(0f, stats.totalTime)
            player.invincibilityTimer = 2f
            gameState = GameState.RUNNING
            updateRank()
        } else {
            triggerGameOver()
        }
    }

    private fun updatePlayerPhysics(dt: Float) {
        val gravity = 1800f
        val maxFallSpeed = 1200f
        val accel = if (player.isGrounded) 1400f else 900f
        val friction = if (player.isGrounded) 1100f else 400f

        // Mach Dash logic
        player.isDashing = inputDash || player.hotPepperTimer > 0f
        player.isSliding = inputDown && player.isGrounded

        // Target speeds based on Mach level
        val maxSpeed = when (player.machLevel) {
            4 -> 1250f
            3 -> 920f
            2 -> 640f
            1 -> 420f
            else -> 280f
        }

        // Horizontal input
        var moveDir = 0
        if (inputLeft) moveDir -= 1
        if (inputRight) moveDir += 1

        if (moveDir != 0 && !player.isTaunting) {
            player.facingRight = moveDir > 0
            player.vx += moveDir * accel * dt

            // Build Mach Speed if dashing
            if (player.isDashing) {
                player.machRunTimer += dt
                val oldMach = player.machLevel
                if (player.hotPepperTimer > 0f) {
                    player.machLevel = 4
                } else if (player.machRunTimer > 2.6f) {
                    player.machLevel = 4
                } else if (player.machRunTimer > 1.6f) {
                    player.machLevel = 3
                } else if (player.machRunTimer > 0.8f) {
                    player.machLevel = 2
                } else {
                    player.machLevel = 1
                }

                if (player.machLevel > oldMach && player.machLevel >= 2) {
                    onMachBoostEvent?.invoke()
                    screenShake = 6f
                }
            } else {
                player.machRunTimer = 0f
                player.machLevel = 0
            }
        } else {
            // Apply friction
            if (player.vx > 0) {
                player.vx = (player.vx - friction * dt).coerceAtLeast(0f)
            } else if (player.vx < 0) {
                player.vx = (player.vx + friction * dt).coerceAtMost(0f)
            }
            if (!player.isDashing) {
                player.machRunTimer = 0f
                player.machLevel = 0
            }
        }

        // Clamp horizontal velocity
        player.vx = player.vx.coerceIn(-maxSpeed, maxSpeed)

        // Downward slam
        if (inputDown && !player.isGrounded) {
            player.vy = 1200f
        } else {
            player.vy = (player.vy + gravity * dt).coerceAtMost(maxFallSpeed)
        }

        // Ghost trails at Mach 3 / 4
        if (player.machLevel >= 3 && Math.abs(player.vx) > 300f) {
            if (random.nextFloat() < 0.35f) {
                ghostTrails.add(
                    GhostTrail(
                        x = player.x,
                        y = player.y,
                        facingRight = player.facingRight,
                        machLevel = player.machLevel
                    )
                )
            }
        }

        // Run cycle animation
        if (player.isGrounded && Math.abs(player.vx) > 20f) {
            player.runCycle += dt * (Math.abs(player.vx) / 30f)
        }

        // Move Horizontal & Collide
        player.x += player.vx * dt
        player.isTouchingWall = false
        player.wallDirection = 0

        for (p in platforms) {
            if (p.isDestroyed) continue
            if (checkCollision(player.left, player.top, player.width, player.height, p)) {
                // Breakable platform check
                if (p.type == PlatformType.CRUST_BREAKABLE && player.machLevel >= 2) {
                    destroyPlatform(p)
                    continue
                }

                if (tryFinalEscapeLedgeAssist(p)) continue

                if (player.vx > 0) { // Moving right
                    player.x = p.left - player.width / 2
                    player.isTouchingWall = true
                    player.wallDirection = 1
                } else if (player.vx < 0) { // Moving left
                    player.x = p.right + player.width / 2
                    player.isTouchingWall = true
                    player.wallDirection = -1
                }
                player.vx = 0f
            }
        }

        // Move Vertical & Collide
        player.y += player.vy * dt
        player.isGrounded = false

        for (p in platforms) {
            if (p.isDestroyed) continue
            if (checkCollision(player.left, player.top, player.width, player.height, p)) {
                if (player.vy > 0) { // Falling down onto platform
                    // Slamming through breakable platform
                    if (p.type == PlatformType.CRUST_BREAKABLE && inputDown) {
                        destroyPlatform(p)
                        continue
                    }

                    player.y = p.top
                    player.vy = 0f
                    player.isGrounded = true

                    // Bouncy mushroom platform
                    if (p.type == PlatformType.BOUNCY_MUSHROOM) {
                        player.vy = -1350f
                        player.isGrounded = false
                        if (finalEscapeActive) {
                            player.invincibilityTimer = maxOf(player.invincibilityTimer, finalEscapeBounceGrace)
                        }
                        spawnBounceParticles(p.x + p.width / 2, p.top)
                        onBounceEvent?.invoke()
                        screenShake = 5f
                    }
                } else if (player.vy < 0) { // Hitting ceiling
                    player.y = p.bottom + player.height
                    player.vy = 0f
                }
            }
        }

        // World Bounds clamp
        if (player.x < 40f + player.width / 2) {
            player.x = 40f + player.width / 2
            player.vx = 0f
        } else if (player.x > worldWidth - 40f - player.width / 2) {
            player.x = worldWidth - 40f - player.width / 2
            player.vx = 0f
        }

        if (player.y > worldHeight - 60f) {
            player.y = worldHeight - 60f
            player.vy = 0f
            player.isGrounded = true
        }

        // Coyote time + jump buffer (makes jumping feel responsive)
        if (player.isGrounded) {
            coyoteTimer = 0.1f
        } else {
            coyoteTimer = (coyoteTimer - dt).coerceAtLeast(0f)
        }
        if (jumpBufferTimer > 0f) {
            jumpBufferTimer -= dt
            if (player.isGrounded) {
                jumpBufferTimer = 0f
                jump()
            }
        }
    }

    private fun tryFinalEscapeLedgeAssist(p: Platform): Boolean {
        if (!finalEscapeActive || player.vy >= 0f) return false
        val feetBelowTop = player.bottom - p.y
        if (feetBelowTop !in 0f..finalEscapeLedgeAssist) return false

        val overlap = minOf(player.right, p.x + p.width) - maxOf(player.left, p.x)
        if (overlap <= 0f || overlap > finalEscapeLedgeAssist) return false

        player.x = if (player.x < p.x + p.width / 2f) {
            p.x + 2f
        } else {
            p.x + p.width - 2f
        }
        player.y = p.y
        player.vx = 0f
        player.vy = 0f
        player.isGrounded = true
        return true
    }

    private fun destroyPlatform(p: Platform) {
        p.isDestroyed = true
        stats.blocksDestroyed++
        stats.score += 150
        stats.combo++
        stats.comboTimer = 4f
        screenShake = 9f
        spawnWallHitParticles(p.x + p.width / 2, p.y + p.height / 2)
        onWallSmashEvent?.invoke()
    }

    private fun updatePursuer(dt: Float) {
        pursuer.floatPhase += dt * 4f

        if (pursuer.state == PursuerState.STUNNED) {
            pursuer.stunTimer -= dt
            // Slow drag
            pursuer.vx *= 0.92f
            pursuer.vy *= 0.92f
            pursuer.x += pursuer.vx * dt
            pursuer.y += pursuer.vy * dt
            if (pursuer.stunTimer <= 0f) {
                pursuer.state = PursuerState.CHASING
            }
            return
        }

        // Pursuer dynamic speed
        val timeRatio = (stats.totalTime - stats.timeRemaining) / stats.totalTime
        val speedBoost = timeRatio * 90f // speeds up as time ticks down!
        val currentSpeed = difficulty.pursuerBaseSpeed + speedBoost

        // Enraged state when timer is low (< 20 seconds) or when player is far away
        if (stats.timeRemaining < 20f || stats.pursuerDistance > 850f) {
            pursuer.state = PursuerState.ENRAGED
            pursuer.speed = currentSpeed * 1.25f
            pursuer.eyeGlow = (sin(pursuer.floatPhase * 2f) + 1f) * 0.5f
        } else {
            pursuer.state = PursuerState.CHASING
            pursuer.speed = currentSpeed
            pursuer.eyeGlow = 0.2f
        }

        // Float toward player
        val dx = player.x - pursuer.x
        val dy = (player.y - 30f) - pursuer.y
        val angle = atan2(dy, dx)
        pursuer.angle = angle

        // Add wavy floating movement
        val floatOffsetY = sin(pursuer.floatPhase) * 60f

        val targetVx = cos(angle) * pursuer.speed
        val targetVy = sin(angle) * pursuer.speed + floatOffsetY

        // Smooth steering
        pursuer.vx += (targetVx - pursuer.vx) * 3.5f * dt
        pursuer.vy += (targetVy - pursuer.vy) * 3.5f * dt

        pursuer.x += pursuer.vx * dt
        pursuer.y += pursuer.vy * dt

        // Check Caught Collision with Player!
        val dist = sqrt(dx * dx + dy * dy)
        if (dist < (pursuer.radius + 24f) && player.invincibilityTimer <= 0f && player.hotPepperTimer <= 0f) {
            if (finalEscapeActive) {
                caughtFinalEscape()
            } else {
                triggerGameOver()
            }
        }
    }

    private fun updateCollectibles(dt: Float) {
        val iterator = collectibles.iterator()
        while (iterator.hasNext()) {
            val c = iterator.next()
            if (c.isCollected) continue

            c.bobOffset = sin(pursuer.floatPhase * 1.5f + c.id) * 6f

            // Collision with player
            val dx = player.x - c.x
            val dy = (player.y - 28f) - (c.y + c.bobOffset)
            val dist = sqrt(dx * dx + dy * dy)

            if (dist < (c.radius + 24f)) {
                c.isCollected = true
                stats.toppingsCollected++
                stats.score += c.type.points
                stats.combo++
                stats.comboTimer = 4.5f

                if (c.type == CollectibleType.HOT_PEPPER) {
                    player.hotPepperTimer = 5.0f
                    screenShake = 12f
                    // Stun pursuer immediately
                    pursuer.state = PursuerState.STUNNED
                    pursuer.stunTimer = 2.5f
                } else if (c.type == CollectibleType.PIZZA_CLOCK) {
                    stats.score += 300
                    screenShake = 6f
                }

                spawnCollectParticles(c.x, c.y, c.type.color)
                onCollectEvent?.invoke()
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.life -= dt
            if (p.life <= 0f) {
                pIter.remove()
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 400f * dt // gravity on crumbs
        }

        val gIter = ghostTrails.iterator()
        while (gIter.hasNext()) {
            val g = gIter.next()
            g.alpha -= dt * 2.8f
            if (g.alpha <= 0f) {
                gIter.remove()
            }
        }
    }

    private fun updateCamera(dt: Float) {
        val targetCamX = player.x
        val targetCamY = player.y - 80f
        cameraX += (targetCamX - cameraX) * 7f * dt
        cameraY += (targetCamY - cameraY) * 7f * dt
    }

    private fun updateRank() {
        val baseScore = stats.score + (stats.toppingsCollected * 60) + (stats.blocksDestroyed * 100) + (stats.maxCombo * 200)
        stats.rank = when {
            baseScore >= 4500 && stats.maxCombo >= 8 -> "P" // Perfect Pizza Tower P Rank!
            baseScore >= 3200 -> "S"
            baseScore >= 2200 -> "A"
            baseScore >= 1400 -> "B"
            baseScore >= 700 -> "C"
            else -> "D"
        }
    }

    private fun triggerGameOver() {
        gameState = GameState.GAME_OVER
        screenShake = 22f
        onCaughtEvent?.invoke()
    }

    private fun triggerVictory() {
        gameState = GameState.VICTORY
        screenShake = 10f
        updateRank()
        // Bonus points for surviving!
        stats.score += 2000
        // Victory confetti
        for (i in 0 until 50) {
            val a = random.nextFloat() * 2 * Math.PI.toFloat()
            val spd = random.nextFloat() * 400f + 100f
            val colors = listOf(Color(0xFFFFD54F), Color(0xFFFF5722), Color(0xFF4CAF50), Color(0xFF00E5FF), Color(0xFFE91E63))
            particles.add(
                Particle(
                    x = player.x,
                    y = player.y - 40f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd - 200f,
                    color = colors[random.nextInt(colors.size)],
                    size = random.nextFloat() * 8f + 5f,
                    life = 1.8f,
                    maxLife = 1.8f,
                    shape = ParticleShape.STAR
                )
            )
        }
        onVictoryEvent?.invoke()
    }

    private fun checkCollision(x: Float, y: Float, w: Float, h: Float, p: Platform): Boolean {
        return x < p.right && x + w > p.left && y < p.bottom && y + h > p.top
    }

    private fun spawnJumpParticles() {
        for (i in 0 until 6) {
            particles.add(
                Particle(
                    x = player.x + (random.nextFloat() - 0.5f) * 30f,
                    y = player.bottom,
                    vx = (random.nextFloat() - 0.5f) * 120f,
                    vy = -random.nextFloat() * 60f,
                    color = Color(0xFFD7CCC8),
                    size = random.nextFloat() * 6f + 3f,
                    life = 0.3f,
                    maxLife = 0.3f
                )
            )
        }
    }

    private fun spawnWallHitParticles(x: Float, y: Float) {
        for (i in 0 until 14) {
            val a = random.nextFloat() * 2 * Math.PI.toFloat()
            val spd = random.nextFloat() * 260f + 80f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    color = if (random.nextBoolean()) Color(0xFFFFB74D) else Color(0xFF8D6E63),
                    size = random.nextFloat() * 7f + 4f,
                    life = 0.45f,
                    maxLife = 0.45f,
                    shape = ParticleShape.SPARK
                )
            )
        }
    }

    private fun spawnBounceParticles(x: Float, y: Float) {
        for (i in 0 until 10) {
            particles.add(
                Particle(
                    x = x + (random.nextFloat() - 0.5f) * 40f,
                    y = y,
                    vx = (random.nextFloat() - 0.5f) * 180f,
                    vy = -random.nextFloat() * 250f - 100f,
                    color = Color(0xFFFF4081),
                    size = random.nextFloat() * 6f + 4f,
                    life = 0.4f,
                    maxLife = 0.4f,
                    shape = ParticleShape.STAR
                )
            )
        }
    }

    private fun spawnCollectParticles(x: Float, y: Float, color: Color) {
        for (i in 0 until 8) {
            val a = random.nextFloat() * 2 * Math.PI.toFloat()
            val spd = random.nextFloat() * 160f + 60f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    color = color,
                    size = random.nextFloat() * 5f + 3f,
                    life = 0.35f,
                    maxLife = 0.35f,
                    shape = ParticleShape.CIRCLE
                )
            )
        }
    }
}
