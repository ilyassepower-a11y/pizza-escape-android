package com.example.game.engine

import androidx.compose.ui.graphics.Color
import com.example.game.model.BossFighter
import com.example.game.model.BossRole
import com.example.game.model.BossRunState
import com.example.game.model.BossRushPhase
import com.example.game.model.BossState
import com.example.game.model.BossType
import com.example.game.model.FightHazard
import com.example.game.model.FightHazardKind
import com.example.game.model.FighterPlayer
import com.example.game.model.Particle
import com.example.game.model.ParticleShape
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Self-contained boss arena engine used by Boss Rush mode and by the optional
 * boss rift encounters inside Escape mode. It never touches Escape progression.
 */
class BossRushEngine(
    private val phaseTwoAt: Float = 0.60f,
    private val phaseThreeAt: Float = 0.30f,
    private val tauntStunDuration: Float = 1.5f,
    private val tauntCooldown: Float = 8f,
    private val tauntActiveWindow: Float = 0.45f,
    private val tauntAnimationDuration: Float = 0.55f
) {

    init {
        require(phaseTwoAt > phaseThreeAt)
        require(phaseThreeAt > 0f && phaseTwoAt <= 1f)
        require(tauntStunDuration > 0f)
        require(tauntCooldown > 0f)
        require(tauntActiveWindow > 0f)
        require(tauntAnimationDuration > 0f)
    }

    companion object {
        const val ARENA_HALF = 350f
        const val FLOOR_Y = 0f
        const val PLAYER_ACCEL = 2400f
        const val PLAYER_SPEED = 330f
        const val DASH_SPEED = 790f
        const val GRAVITY = 1950f
        const val JUMP_VELOCITY = -780f
        private const val HAZARD_LOOKAHEAD_SECONDS = 0.06f
        private val BOSS_ORDER = listOf(
            BossType.PEPPERONI,
            BossType.HUNTER_CHEESE,
            BossType.DOX,
            BossType.ANTI_CHEF,
            BossType.PURSUER
        )
        private val REUNION_ORDER = listOf(
            BossType.PEPPERONI,
            BossType.HUNTER_CHEESE,
            BossType.DOX,
            BossType.ANTI_CHEF
        )
    }

    val player = FighterPlayer()
    var boss: BossFighter? = null
    var primaryBoss: BossFighter? = null
    var reunionBoss: BossFighter? = null

    val bosses: List<BossFighter>
        get() {
            val primary = primaryBoss ?: boss
            return buildList {
                if (primary != null) add(primary)
                val reunion = reunionBoss
                if (reunion != null && reunion !== primary) add(reunion)
            }
        }

    var runState: BossRunState = BossRunState.READY
    var runPhase: BossRushPhase = BossRushPhase.PHASE_1
    var encounterIndex: Int = 0
    var reunionIndex: Int = 0
    val hazards = mutableListOf<FightHazard>()
    val particles = mutableListOf<Particle>()

    var screenShake: Float = 0f
    var flash: Float = 0f
    var banner: String = ""
    var bannerTimer: Float = 0f
    var paused: Boolean = false
    var elapsedTime: Float = 0f
    var bossesDefeated: Int = 0
    var score: Int = 0
    var isEscapeRift: Boolean = false
    val totalBosses: Int
        get() = if (isEscapeRift) 1 else BOSS_ORDER.size
    var singleBossType: BossType? = null

    var inputLeft = false
    var inputRight = false
    var inputDown = false

    var tauntCounterTimer = 0f
        private set

    val tauntCooldownSeconds: Float
        get() = tauntCooldown
    val tauntStunSeconds: Float
        get() = tauntStunDuration
    val tauntReady: Boolean
        get() = runState == BossRunState.FIGHTING && !paused && !isEscapeRift &&
            finalReunionPause <= 0f && player.tauntCd <= 0f
    val tauntActive: Boolean
        get() = !isEscapeRift && player.tauntWindow > 0f
    val tauntCooldownFraction: Float
        get() = (player.tauntCd / tauntCooldown).coerceIn(0f, 1f)
    val finalReunionPauseActive: Boolean
        get() = finalReunionPause > 0f

    var laserActive = false
    var laserLocked = false
    var laserFromX = 0f
    var laserFromY = 0f
    var laserToX = 0f
    var laserToY = 0f

    var onStageStartEvent: ((BossType) -> Unit)? = null
    var onBossIntroEvent: (() -> Unit)? = null
    var onBossHitEvent: (() -> Unit)? = null
    var onPlayerHitEvent: (() -> Unit)? = null
    var onTelegraphEvent: (() -> Unit)? = null
    var onAttackEvent: (() -> Unit)? = null
    var onRageEvent: (() -> Unit)? = null
    var onBossPhaseEvent: ((BossType, Int) -> Unit)? = null
    var onBossDefeatedEvent: (() -> Unit)? = null
    var onVictoryEvent: (() -> Unit)? = null
    var onDefeatEvent: (() -> Unit)? = null

    private var rng = Random(2026)
    private var finalReunionPause = 0f
    private val pendingHazardCleanup = mutableSetOf<Int>()

    // ------------------------------------------------------------------ lifecycle

    fun startRun() {
        rng = Random(2026)
        isEscapeRift = false
        singleBossType = null
        primaryBoss = null
        reunionBoss = null
        runPhase = BossRushPhase.PHASE_1
        finalReunionPause = 0f
        encounterIndex = 0
        reunionIndex = 0
        bossesDefeated = 0
        elapsedTime = 0f
        score = 0
        paused = false
        tauntCounterTimer = 0f
        pendingHazardCleanup.clear()
        hazards.clear()
        particles.clear()
        resetPlayer()
        startEncounterType(BossType.PURSUER)
        encounterIndex = BOSS_ORDER.lastIndex
        boss?.let { primary ->
            primary.role = BossRole.PRIMARY
            primary.isOriginal = true
            primary.bossId = 1
            primaryBoss = primary
        }
    }

    fun startRift(type: BossType) {
        rng = Random(2026)
        isEscapeRift = true
        singleBossType = type
        primaryBoss = null
        reunionBoss = null
        runPhase = BossRushPhase.PHASE_1
        finalReunionPause = 0f
        encounterIndex = 0
        reunionIndex = 0
        bossesDefeated = 0
        elapsedTime = 0f
        score = 0
        paused = false
        tauntCounterTimer = 0f
        pendingHazardCleanup.clear()
        hazards.clear()
        particles.clear()
        resetPlayer()
        startEncounterType(type)
    }

    fun stopRun() {
        runState = BossRunState.READY
        boss?.laserActive = false
        reunionBoss?.laserActive = false
        boss = null
        primaryBoss = null
        reunionBoss = null
        runPhase = BossRushPhase.PHASE_1
        reunionIndex = 0
        finalReunionPause = 0f
        tauntCounterTimer = 0f
        pendingHazardCleanup.clear()
        hazards.clear()
        paused = false
        laserActive = false
        player.tauntCd = 0f
        player.tauntAnim = 0f
        player.tauntWindow = 0f
    }

    private fun resetPlayer() {
        player.x = 0f
        player.y = 0f
        player.vx = 0f
        player.vy = 0f
        player.hp = 100f
        player.maxHp = 100f
        player.grounded = true
        player.facingRight = true
        player.invuln = 1.2f
        player.hitFlash = 0f
        player.attackCd = 0f
        player.attackAnim = 0f
        player.dashCd = 0f
        player.dashTime = 0f
        player.runCycle = 0f
        player.slamDive = false
        player.coyote = 0f
        player.jumpBuffer = 0f
        player.tauntCd = 0f
        player.tauntAnim = 0f
        player.tauntWindow = 0f
    }

    private fun startEncounter(index: Int) {
        startEncounterType(BOSS_ORDER[index.coerceIn(0, BOSS_ORDER.lastIndex)])
    }

    private fun createBoss(type: BossType): BossFighter {
        val startX = when (type) {
            BossType.PEPPERONI -> 270f
            BossType.HUNTER_CHEESE -> 0f
            BossType.DOX -> 240f
            BossType.ANTI_CHEF -> -270f
            BossType.PURSUER -> -250f
        }
        return BossFighter(
            type = type,
            x = startX,
            y = 0f,
            state = BossState.INTRO,
            stateTimer = if (type == BossType.PURSUER) 2.8f else 2.2f,
            facingRight = type != BossType.ANTI_CHEF
        )
    }

    private fun startEncounterType(type: BossType) {
        boss = createBoss(type).apply { bossId = 1 }
        player.x = 0f
        player.y = 0f
        player.vx = 0f
        player.vy = 0f
        player.grounded = true
        player.slamDive = false
        player.invuln = 1.4f
        player.tauntAnim = 0f
        player.tauntWindow = 0f
        tauntCounterTimer = 0f
        pendingHazardCleanup.clear()
        hazards.clear()
        laserActive = false
        runState = BossRunState.FIGHTING
        banner = type.title
        bannerTimer = 2.0f
        onStageStartEvent?.invoke(type)
        onBossIntroEvent?.invoke()
    }

    private fun spawnReunionBoss() {
        if (runPhase != BossRushPhase.PHASE_3) return
        if (reunionBoss != null) return
        if (reunionIndex !in REUNION_ORDER.indices) return
        val type = REUNION_ORDER[reunionIndex]
        reunionBoss = createBoss(type).apply {
            role = BossRole.REUNION
            bossId = 2 + reunionIndex
            isOriginal = false
        }
        banner = type.title
        bannerTimer = 2.0f
    }

    // ------------------------------------------------------------------ input

    fun jump() {
        if (runState != BossRunState.FIGHTING || paused) return
        if (player.grounded || player.coyote > 0f) {
            player.vy = JUMP_VELOCITY
            player.grounded = false
            player.coyote = 0f
            player.jumpBuffer = 0f
            spawnDust(player.x, 0f, Color(0xFFD7CCC8), 5, 90f)
        } else {
            player.jumpBuffer = 0.12f
        }
    }

    fun dash() {
        if (runState != BossRunState.FIGHTING || paused) return
        if (player.dashCd > 0f) return
        player.dashTime = 0.16f
        player.dashCd = 0.9f
        player.vx = (if (player.facingRight) 1f else -1f) * DASH_SPEED
        spawnDust(player.x, 0f, Color(0xFF90CAF9), 6, 130f)
    }

    fun slam() {
        if (runState != BossRunState.FIGHTING || paused) return
        if (player.grounded) {
            groundedSlam()
        } else {
            player.slamDive = true
            player.vy = 1500f
        }
    }

    fun attack() {
        if (runState != BossRunState.FIGHTING || paused) return
        if (player.attackCd > 0f) return
        player.attackCd = 0.34f
        player.attackAnim = 0.2f
        performPlayerAttack()
    }

    fun taunt() {
        if (runState != BossRunState.FIGHTING || paused || isEscapeRift || finalReunionPause > 0f) return
        if (player.tauntCd > 0f) return
        player.tauntCd = tauntCooldown
        player.tauntAnim = tauntAnimationDuration
        player.tauntWindow = tauntActiveWindow
        counterThreateningBosses()
    }

    private fun playerDamageTarget(): BossFighter? =
        if (!isEscapeRift && runPhase == BossRushPhase.PHASE_3) reunionBoss else boss

    private fun performPlayerAttack() {
        val b = playerDamageTarget() ?: return
        val dx = b.x - player.x
        if (abs(dx) > 118f) return
        if (abs(player.y) > 150f) return
        val weak = b.isWeak
        val hitX = (player.x + b.x) / 2f
        val hitY = -70f
        damageBoss(9f, weak)
        spawnBurst(
            hitX,
            hitY,
            if (weak) Color(0xFFFFF176) else Color(0xFFFFD54F),
            if (weak) 12 else 6,
            if (weak) 250f else 150f
        )
    }

    private fun groundedSlam() {
        hazards.add(
            FightHazard(
                kind = FightHazardKind.PLAYER_RING,
                x = player.x,
                y = 0f,
                radius = 34f,
                life = 0.45f,
                maxLife = 0.45f,
                damage = 0f,
                ownerId = -1
            )
        )
        screenShake = max(screenShake, 7f)
        spawnDust(player.x, 0f, Color(0xFFFFD54F), 10, 190f)
        val b = playerDamageTarget()
        if (b != null && abs(b.x - player.x) < 195f) {
            damageBoss(17f, b.isWeak)
        }
    }

    // ------------------------------------------------------------------ taunt counter

    private fun counterThreateningBosses() {
        if (player.tauntWindow <= 0f || isEscapeRift || finalReunionPause > 0f) return
        for (b in bosses) {
            if (isThreateningAttack(b)) {
                stunBoss(b)
            }
        }
    }

    private fun isThreateningAttack(b: BossFighter): Boolean {
        if (b.defeated || isEscapeRift || finalReunionPause > 0f) return false
        if (b.state == BossState.INTRO ||
            b.state == BossState.RAGE ||
            b.state == BossState.DEFEATED ||
            b.state == BossState.STUNNED
        ) {
            return false
        }
        if (hasImminentHazard(b)) return true

        val dx = abs(player.x - b.x)
        if (b.state == BossState.TELEGRAPH) {
            return when (b.type) {
                BossType.PEPPERONI -> when (b.action) {
                    1 -> player.y > -10f
                    2 -> player.y > -120f && dx < 150f
                    else -> false
                }
                BossType.HUNTER_CHEESE -> b.action == 1 || b.action == 2
                BossType.DOX -> when (b.action) {
                    1 -> true
                    2 -> player.y > -130f && dx < 155f
                    3 -> true
                    else -> false
                }
                BossType.ANTI_CHEF -> when (b.action) {
                    1 -> player.y >= -110f && dx <= 720f
                    2 -> true
                    3 -> player.y > -130f && dx < 170f
                    else -> false
                }
                BossType.PURSUER -> when (b.action) {
                    1 -> player.y >= -110f && dx <= 720f
                    2 -> true
                    3 -> player.y > -10f
                    else -> false
                }
            }
        }

        if (b.state == BossState.ATTACKING && b.action == 1) {
            if (b.type == BossType.ANTI_CHEF || b.type == BossType.PURSUER) {
                return player.y >= -110f && dx <= 720f &&
                    b.vx * (player.x - b.x) >= 0f
            }
        }
        return false
    }

    private fun hasImminentHazard(b: BossFighter): Boolean {
        return hazards.any { h ->
            if (h.ownerId != b.bossId || h.damage <= 0f || h.hit || h.delay > 0f) {
                return@any false
            }
            if (h.kind == FightHazardKind.SHOCKWAVE &&
                h.vx * (player.x - h.x) < 0f
            ) {
                return@any false
            }
            val x = when (h.kind) {
                FightHazardKind.PELLET, FightHazardKind.SONIC, FightHazardKind.SHOCKWAVE ->
                    h.x + h.vx * HAZARD_LOOKAHEAD_SECONDS
                else -> h.x
            }
            val y = when (h.kind) {
                FightHazardKind.PELLET, FightHazardKind.SONIC, FightHazardKind.KNIFE ->
                    h.y + h.vy * HAZARD_LOOKAHEAD_SECONDS
                else -> h.y
            }
            val radius = if (h.kind == FightHazardKind.SHOCKWAVE) {
                h.radius + 90f * HAZARD_LOOKAHEAD_SECONDS
            } else {
                h.radius
            }
            hazardHitsPlayer(h, x, y, radius)
        }
    }

    private fun hazardHitsPlayer(
        h: FightHazard,
        x: Float = h.x,
        y: Float = h.y,
        radius: Float = h.radius
    ): Boolean = when (h.kind) {
        FightHazardKind.SHOCKWAVE -> player.y > -10f && abs(player.x - x) < radius
        FightHazardKind.STRING -> abs(player.x - x) < 30f && player.y > -120f
        FightHazardKind.KNIFE -> abs(player.x - x) < 36f && y > -100f && y < 30f
        FightHazardKind.PELLET ->
            distance(player.x, player.y - 28f, x, y) < radius + 22f
        FightHazardKind.SONIC ->
            distance(player.x, player.y - 28f, x, y) < radius + 24f
        else -> false
    }

    private fun stunBoss(b: BossFighter, cancelHazards: Boolean = true): Boolean {
        if (b.defeated || isEscapeRift || finalReunionPause > 0f) return false
        if (b.state == BossState.INTRO ||
            b.state == BossState.RAGE ||
            b.state == BossState.DEFEATED ||
            b.state == BossState.STUNNED
        ) {
            return false
        }
        b.state = BossState.STUNNED
        b.stateTimer = tauntStunDuration
        b.weakTimer = 0f
        b.vx = 0f
        b.jitter = 0f
        b.headTilt = 0f
        b.attackResultChecked = true
        b.laserActive = false
        b.laserLocked = false
        if (b === boss) {
            laserActive = false
            laserLocked = false
        }
        if (cancelHazards) {
            removeHazardsFor(b.bossId)
        } else {
            pendingHazardCleanup.add(b.bossId)
        }
        tauntCounterTimer = max(tauntCounterTimer, 0.65f)
        screenShake = max(screenShake, 5f)
        spawnBurst(b.x, -110f, Color(0xFFFFF176), 16, 230f)
        return true
    }

    private fun findBossById(id: Int): BossFighter? {
        if (id < 0) return null
        return bosses.firstOrNull { it.bossId == id }
    }

    // ------------------------------------------------------------------ update

    fun update(dt: Float) {
        if (paused || runState == BossRunState.READY) return
        val step = dt.coerceIn(0.001f, 0.04f)

        screenShake = (screenShake - step * 30f).coerceAtLeast(0f)
        flash = (flash - step * 2.2f).coerceAtLeast(0f)
        bannerTimer = (bannerTimer - step).coerceAtLeast(0f)
        tauntCounterTimer = (tauntCounterTimer - step).coerceAtLeast(0f)
        if (bannerTimer <= 0f) banner = ""

        updateParticles(step)

        when (runState) {
            BossRunState.FIGHTING -> {
                elapsedTime += step
                updatePlayer(step)
                counterThreateningBosses()
                updateBosses(step)
                updateHazards(step)
                if (runState == BossRunState.FIGHTING && finalReunionPause > 0f) {
                    finalReunionPause = (finalReunionPause - step).coerceAtLeast(0f)
                    if (finalReunionPause <= 0f) {
                        runPhase = BossRushPhase.PHASE_4
                    }
                }
            }
            BossRunState.DEFEAT_PAUSE -> {
                val b = boss
                if (b != null) {
                    b.animTimer += step
                    b.stateTimer -= step
                    if (b.stateTimer <= 0f) advanceAfterDefeat()
                }
                updateHazards(step)
            }
            else -> {}
        }
    }

    private fun updatePlayer(dt: Float) {
        val p = player
        p.attackCd = (p.attackCd - dt).coerceAtLeast(0f)
        p.attackAnim = (p.attackAnim - dt).coerceAtLeast(0f)
        p.dashCd = (p.dashCd - dt).coerceAtLeast(0f)
        p.invuln = (p.invuln - dt).coerceAtLeast(0f)
        p.hitFlash = (p.hitFlash - dt * 3.5f).coerceAtLeast(0f)
        p.jumpBuffer = (p.jumpBuffer - dt).coerceAtLeast(0f)
        p.tauntCd = (p.tauntCd - dt).coerceAtLeast(0f)
        p.tauntAnim = (p.tauntAnim - dt).coerceAtLeast(0f)
        p.tauntWindow = (p.tauntWindow - dt).coerceAtLeast(0f)

        var dir = 0
        if (inputLeft) dir -= 1
        if (inputRight) dir += 1
        if (dir != 0) {
            p.facingRight = dir > 0
            if (p.dashTime <= 0f) {
                p.vx += dir * PLAYER_ACCEL * dt
            }
        } else if (p.dashTime <= 0f) {
            val friction = 1800f * dt
            if (p.vx > 0f) p.vx = (p.vx - friction).coerceAtLeast(0f)
            else if (p.vx < 0f) p.vx = (p.vx + friction).coerceAtMost(0f)
        }

        if (p.dashTime > 0f) {
            p.dashTime -= dt
            p.vx = (if (p.facingRight) 1f else -1f) * DASH_SPEED
        }
        p.vx = p.vx.coerceIn(-PLAYER_SPEED, PLAYER_SPEED).let {
            if (p.dashTime > 0f) p.vx else it
        }

        p.vy += GRAVITY * dt
        if (p.slamDive) p.vy = max(p.vy, 1450f)
        if (inputDown && !p.grounded) p.vy = max(p.vy, 1250f)

        p.x += p.vx * dt
        p.x = p.x.coerceIn(-ARENA_HALF + 30f, ARENA_HALF - 30f)

        p.y += p.vy * dt
        if (p.y >= FLOOR_Y) {
            val wasAir = !p.grounded
            p.y = FLOOR_Y
            p.vy = 0f
            p.grounded = true
            p.coyote = 0.1f
            if (p.slamDive) {
                p.slamDive = false
                groundedSlam()
            } else if (wasAir) {
                spawnDust(p.x, 0f, Color(0xFFD7CCC8), 4, 70f)
            }
            if (p.jumpBuffer > 0f) {
                p.jumpBuffer = 0f
                jump()
            }
        } else {
            p.grounded = false
            p.coyote = (p.coyote - dt).coerceAtLeast(0f)
        }

        if (p.grounded && abs(p.vx) > 20f) {
            p.runCycle += dt * (abs(p.vx) / 38f)
        }
    }

    // ------------------------------------------------------------------ boss AI

    private fun updateBosses(dt: Float) {
        val primary = boss
        if (primary != null) {
            val stationary = !isEscapeRift &&
                runPhase == BossRushPhase.PHASE_3 &&
                primary === primaryBoss
            updateBoss(primary, dt, stationary)
        }
        val reunion = reunionBoss
        if (reunion != null && reunion !== primary &&
            runPhase == BossRushPhase.PHASE_3
        ) {
            updateBoss(reunion, dt, stationary = false)
            if (reunion.state == BossState.DEFEATED && reunion.stateTimer <= 0f) {
                finishReunionDefeat()
            }
        }
    }

    private fun updateBoss(b: BossFighter, dt: Float, stationary: Boolean) {
        b.animTimer += dt
        b.flash = (b.flash - dt * 5f).coerceAtLeast(0f)
        b.invulnTimer = (b.invulnTimer - dt).coerceAtLeast(0f)
        b.weakTimer = (b.weakTimer - dt).coerceAtLeast(0f)
        b.jitter = (b.jitter - dt * 3f).coerceAtLeast(0f)
        b.headTilt = (b.headTilt - dt * 2.2f).coerceAtLeast(0f)
        b.contactCooldown = (b.contactCooldown - dt).coerceAtLeast(0f)

        b.stateTimer -= dt

        when (b.state) {
            BossState.INTRO -> {
                facePlayer(b)
                if (b.stateTimer <= 0f) {
                    b.state = BossState.IDLE
                    b.invulnTimer = 0f
                    b.cooldown = 0.9f
                    bannerTimer = 0f
                }
            }
            BossState.RAGE -> {
                if (b.stateTimer <= 0f) {
                    b.state = BossState.IDLE
                    b.cooldown = 0.7f
                }
            }
            BossState.RECOVERING -> {
                b.weakTimer = max(b.weakTimer, 0.08f)
                if (b.stateTimer <= 0f) {
                    b.state = BossState.IDLE
                    b.cooldown = cooldownFor(b)
                }
            }
            BossState.STUNNED -> {
                b.vx = 0f
                b.laserActive = false
                b.laserLocked = false
                if (b === boss) {
                    laserActive = false
                    laserLocked = false
                }
                if (b.stateTimer <= 0f) {
                    b.state = BossState.IDLE
                    b.cooldown = 0.6f
                }
            }
            BossState.TELEGRAPH -> {
                if (b.type == BossType.HUNTER_CHEESE && b.action == 1) {
                    b.laserActive = true
                    b.laserLocked = b.stateTimer <= 0.35f
                    if (!b.laserLocked) {
                        b.aimX = player.x
                        b.aimY = player.y - 28f
                    }
                    updateLaserGeometry(b)
                    if (b === boss) {
                        laserActive = b.laserActive
                        laserLocked = b.laserLocked
                    }
                }
                facePlayer(b)
                if (b.stateTimer <= 0f) {
                    beginAttacking(b)
                }
            }
            BossState.ATTACKING -> {
                updateAttack(b, dt, stationary)
                if (b.state == BossState.ATTACKING && b.stateTimer <= 0f) {
                    beginRecovering(b)
                }
            }
            BossState.IDLE, BossState.MOVING -> {
                if (stationary) {
                    b.state = BossState.IDLE
                    b.vx = 0f
                } else {
                    b.state = BossState.MOVING
                    moveBoss(b, dt)
                }
                b.cooldown -= dt
                if (b.cooldown <= 0f) chooseAttack(b)
            }
            else -> {}
        }

        if (b.state != BossState.TELEGRAPH && b.state != BossState.ATTACKING) {
            b.laserActive = false
            if (b === boss) laserActive = false
        }
        if (!b.defeated &&
            b.state != BossState.INTRO &&
            b.state != BossState.STUNNED
        ) {
            checkContactDamage(b)
        }
    }

    private fun facePlayer(b: BossFighter) {
        b.facingRight = player.x >= b.x
    }

    private fun moveBoss(b: BossFighter, dt: Float) {
        b.walkPhase += dt * 3.4f
        val dx = player.x - b.x
        val dir = if (dx >= 0f) 1f else -1f
        when (b.type) {
            BossType.PEPPERONI -> {
                b.facingRight = dir > 0f
                if (abs(dx) > 135f) {
                    val speed = if (b.enraged) 96f else 62f
                    b.x += dir * speed * dt
                }
            }
            BossType.HUNTER_CHEESE -> {
                b.facingRight = dir > 0f
                val desired = if (b.phase == 1) {
                    if (player.x < b.x) player.x + 320f else player.x - 320f
                } else {
                    if (player.x < b.x) player.x + 145f else player.x - 145f
                }
                val target = desired.coerceIn(-ARENA_HALF + 80f, ARENA_HALF - 80f)
                b.x += (target - b.x).coerceIn(-170f * dt, 170f * dt)
            }
            BossType.DOX -> {
                b.facingRight = dir > 0f
                val desired = player.x + if (b.x < player.x) -215f else 215f
                val target = desired.coerceIn(-ARENA_HALF + 80f, ARENA_HALF - 80f)
                b.x += (target - b.x).coerceIn(-150f * dt, 150f * dt)
            }
            BossType.ANTI_CHEF -> {
                b.facingRight = dir > 0f
                if (abs(dx) > 110f) {
                    val speed = if (b.enraged) 125f else 82f
                    b.x += dir * speed * dt
                }
            }
            BossType.PURSUER -> {
                b.facingRight = dir > 0f
                if (abs(dx) > 125f) {
                    val speed = when (b.phase) {
                        1 -> 72f
                        2 -> 108f
                        else -> 148f
                    }
                    b.x += dir * speed * dt
                }
            }
        }
        b.x = b.x.coerceIn(-ARENA_HALF + 70f, ARENA_HALF - 70f)
    }

    private fun chooseAttack(b: BossFighter) {
        b.flash = 0f
        when (b.type) {
            BossType.PEPPERONI -> {
                b.action = if (abs(player.x - b.x) < 165f && rng.nextFloat() < 0.45f) 2 else 1
                b.state = BossState.TELEGRAPH
                b.stateTimer = if (b.action == 1) {
                    if (b.enraged) 0.6f else 0.78f
                } else {
                    if (b.enraged) 0.34f else 0.48f
                }
            }
            BossType.HUNTER_CHEESE -> {
                b.action = if (b.phase == 1) 1 else 2
                b.state = BossState.TELEGRAPH
                b.stateTimer = if (b.phase == 1) 1.0f else 0.55f
                b.aimX = player.x
                b.aimY = player.y - 28f
            }
            BossType.DOX -> {
                b.action = rng.nextInt(3) + 1
                b.state = BossState.TELEGRAPH
                b.stateTimer = 0.5f
                if (b.action == 2) {
                    b.jitter = 1f
                    b.x = (player.x + if (rng.nextBoolean()) 190f else -190f)
                        .coerceIn(-ARENA_HALF + 90f, ARENA_HALF - 90f)
                }
            }
            BossType.ANTI_CHEF -> {
                b.action = when {
                    abs(player.x - b.x) < 200f -> 3
                    rng.nextFloat() < 0.55f -> 1
                    else -> 2
                }
                b.state = BossState.TELEGRAPH
                b.stateTimer = if (b.action == 1) 0.65f else 0.55f
                b.headTilt = 1f
            }
            BossType.PURSUER -> {
                b.action = when {
                    b.phase == 3 -> if (rng.nextFloat() < 0.55f) 2 else 3
                    b.phase == 2 -> rng.nextInt(3) + 1
                    abs(player.x - b.x) < 210f -> 1
                    else -> 2
                }
                b.state = BossState.TELEGRAPH
                b.stateTimer = when (b.phase) {
                    1 -> 0.68f
                    2 -> 0.46f
                    else -> 0.32f
                }
                b.jitter = if (b.phase == 3) 0.6f else 0f
            }
        }
        onTelegraphEvent?.invoke()
    }

    private fun beginAttacking(b: BossFighter) {
        if (player.tauntWindow > 0f && isThreateningAttack(b) && stunBoss(b)) {
            return
        }
        b.state = BossState.ATTACKING
        b.attackResultChecked = false
        when (b.type) {
            BossType.PEPPERONI -> {
                if (b.action == 1) {
                    b.stateTimer = 0.55f
                    pepperoniSlam(b)
                } else {
                    b.stateTimer = 0.32f
                    pepperoniSwipe(b)
                }
            }
            BossType.HUNTER_CHEESE -> {
                if (b.action == 1) {
                    b.stateTimer = 0.42f
                    hunterSniperShot(b)
                } else {
                    b.stateTimer = 0.34f
                    hunterShotgun(b)
                }
            }
            BossType.DOX -> {
                when (b.action) {
                    1 -> {
                        b.stateTimer = 0.42f
                        doxFingerGun(b)
                    }
                    2 -> {
                        b.stateTimer = 0.34f
                        doxSlash(b)
                    }
                    else -> {
                        b.stateTimer = 0.45f
                        doxStrings(b)
                    }
                }
            }
            BossType.ANTI_CHEF -> {
                when (b.action) {
                    1 -> {
                        b.stateTimer = 0.58f
                        b.vx = (if (player.x >= b.x) 1f else -1f) * (if (b.enraged) 1100f else 920f)
                        onAttackEvent?.invoke()
                    }
                    2 -> {
                        b.stateTimer = 0.6f
                        antiChefKnives(b)
                    }
                    else -> {
                        b.stateTimer = 0.3f
                        antiChefMirrorSlash(b)
                    }
                }
            }
            BossType.PURSUER -> {
                when (b.action) {
                    1 -> {
                        b.stateTimer = 0.55f
                        val speed = when (b.phase) {
                            1 -> 940f
                            2 -> 1140f
                            else -> 1320f
                        }
                        b.vx = (if (player.x >= b.x) 1f else -1f) * speed
                        onAttackEvent?.invoke()
                    }
                    2 -> {
                        b.stateTimer = 0.42f
                        pursuerSliceVolley(b)
                    }
                    else -> {
                        b.stateTimer = 0.5f
                        pursuerShockwave(b)
                    }
                }
            }
        }
    }

    private fun updateAttack(b: BossFighter, dt: Float, stationary: Boolean) {
        if (b.type == BossType.HUNTER_CHEESE && b.action == 1) {
            updateLaserGeometry(b)
        }
        if (stationary) {
            b.vx = 0f
        } else if ((b.type == BossType.ANTI_CHEF || b.type == BossType.PURSUER) && b.action == 1) {
            b.x += b.vx * dt
            if (b.x <= -ARENA_HALF + 72f || b.x >= ARENA_HALF - 72f) {
                b.x = b.x.coerceIn(-ARENA_HALF + 72f, ARENA_HALF - 72f)
                b.vx = 0f
                b.state = BossState.RECOVERING
                b.stateTimer = if (b.type == BossType.PURSUER) {
                    if (b.phase == 3) 1.7f else 2.1f
                } else {
                    2.6f
                }
                b.weakTimer = b.stateTimer
                b.headTilt = 1f
                banner = if (b.type == BossType.PURSUER) {
                    "STUNNED — STRIKE THE CORE!"
                } else {
                    "STUNNED — CORE EXPOSED!"
                }
                bannerTimer = 1.8f
                screenShake = max(screenShake, 20f)
                spawnBurst(b.x, -80f, b.type.accent, 18, 330f)
                onAttackEvent?.invoke()
            }
        }
        if (b.type == BossType.DOX && b.action == 2) {
            b.jitter = 1f
        }
    }

    private fun beginRecovering(b: BossFighter) {
        b.state = BossState.RECOVERING
        b.stateTimer = recoveryFor(b)
        b.weakTimer = b.stateTimer
        b.vx = 0f
        b.jitter = 0f
        b.laserActive = false
        if (b === boss) laserActive = false
    }

    private fun recoveryFor(b: BossFighter): Float = when (b.type) {
        BossType.PEPPERONI -> if (b.enraged) 0.9f else 1.3f
        BossType.HUNTER_CHEESE -> if (b.phase == 1) 1.35f else 1.0f
        BossType.DOX -> if (b.enraged) 0.9f else 1.2f
        BossType.ANTI_CHEF -> if (b.enraged) 0.85f else 1.1f
        BossType.PURSUER -> when (b.phase) {
            1 -> 1.05f
            2 -> 0.78f
            else -> 0.55f
        }
    }

    private fun cooldownFor(b: BossFighter): Float = when (b.type) {
        BossType.PEPPERONI -> if (b.enraged) 0.7f else 1.15f
        BossType.HUNTER_CHEESE -> if (b.phase == 1) 1.4f else 0.85f
        BossType.DOX -> if (b.enraged) 0.7f else 1.0f
        BossType.ANTI_CHEF -> if (b.enraged) 0.75f else 1.1f
        BossType.PURSUER -> when (b.phase) {
            1 -> 0.95f
            2 -> 0.68f
            else -> 0.45f
        }
    }

    // ------------------------------------------------------------------ boss attacks

    private fun pepperoniSlam(b: BossFighter) {
        screenShake = max(screenShake, if (b.enraged) 22f else 17f)
        spawnDust(b.x, 0f, Color(0xFFFFB74D), 16, 280f)
        val waveDamage = if (b.enraged) 14f else 11f
        hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = b.x,
                y = 0f,
                vx = -(if (b.enraged) 430f else 350f),
                radius = 34f,
                life = 1.25f,
                maxLife = 1.25f,
                damage = waveDamage,
                ownerId = b.bossId
            )
        )
        hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = b.x,
                y = 0f,
                vx = if (b.enraged) 430f else 350f,
                radius = 34f,
                life = 1.25f,
                maxLife = 1.25f,
                damage = waveDamage,
                ownerId = b.bossId
            )
        )
        if (player.grounded && abs(player.x - b.x) < 150f) {
            damagePlayer(waveDamage + 3f, b.x, b.bossId, counterable = true)
        }
        onAttackEvent?.invoke()
    }

    private fun pepperoniSwipe(b: BossFighter) {
        screenShake = max(screenShake, 10f)
        spawnBurst(b.x + (if (b.facingRight) 70f else -70f), -90f, Color(0xFFD32F2F), 12, 220f)
        if (abs(player.x - b.x) < 150f && player.y > -120f) {
            damagePlayer(if (b.enraged) 15f else 12f, b.x, b.bossId, counterable = true)
        }
        onAttackEvent?.invoke()
    }

    private fun hunterSniperShot(b: BossFighter) {
        updateLaserGeometry(b)
        val fromX = b.laserFromX
        val fromY = b.laserFromY
        val targetX = b.laserToX
        val targetY = b.laserToY
        if (!b.attackResultChecked) {
            b.attackResultChecked = true
            val distance = distanceToSegment(player.x, player.y - 28f, fromX, fromY, targetX, targetY)
            if (distance < 36f) {
                damagePlayer(if (b.enraged) 20f else 16f, fromX, b.bossId, counterable = true)
            }
        }
        spawnBurst(targetX, targetY, Color(0xFFFF1744), 14, 210f)
        screenShake = max(screenShake, 9f)
        onAttackEvent?.invoke()
    }

    private fun hunterShotgun(b: BossFighter) {
        val originX = b.x
        val originY = -95f
        val baseAngle = atan2((player.y - 30f) - originY, player.x - originX)
        val count = 5
        for (i in 0 until count) {
            val spread = (i - (count - 1) / 2f) * 0.12f
            val angle = baseAngle + spread
            hazards.add(
                FightHazard(
                    kind = FightHazardKind.PELLET,
                    x = originX,
                    y = originY,
                    vx = cos(angle) * 570f,
                    vy = sin(angle) * 570f,
                    radius = 11f,
                    life = 1.5f,
                    maxLife = 1.5f,
                    damage = if (b.enraged) 9f else 7f,
                    ownerId = b.bossId
                )
            )
        }
        screenShake = max(screenShake, 8f)
        spawnBurst(originX, originY, Color(0xFFFFD54F), 10, 180f)
        onAttackEvent?.invoke()
    }

    private fun doxFingerGun(b: BossFighter) {
        val originX = b.x
        val originY = -120f
        val angle = atan2((player.y - 30f) - originY, player.x - originX)
        for (i in 0 until 3) {
            hazards.add(
                FightHazard(
                    kind = FightHazardKind.SONIC,
                    x = originX,
                    y = originY,
                    vx = cos(angle) * 340f,
                    vy = sin(angle) * 340f,
                    radius = 22f,
                    life = 2.0f,
                    maxLife = 2.0f,
                    damage = 9f,
                    delay = i * 0.13f,
                    ownerId = b.bossId
                )
            )
        }
        b.jitter = 1f
        onAttackEvent?.invoke()
    }

    private fun doxSlash(b: BossFighter) {
        b.jitter = 1f
        hazards.add(
            FightHazard(
                kind = FightHazardKind.IMPACT,
                x = b.x,
                y = 0f,
                radius = 30f,
                life = 0.5f,
                maxLife = 0.5f,
                damage = 0f,
                ownerId = b.bossId
            )
        )
        if (abs(player.x - b.x) < 155f && player.y > -130f) {
            damagePlayer(if (b.enraged) 15f else 12f, b.x, b.bossId, counterable = true)
        }
        screenShake = max(screenShake, 13f)
        onAttackEvent?.invoke()
    }

    private fun doxStrings(b: BossFighter) {
        val offsets = listOf(-110f, 0f, 110f)
        for (i in 0 until offsets.size) {
            hazards.add(
                FightHazard(
                    kind = FightHazardKind.STRING,
                    x = (player.x + offsets[i]).coerceIn(-ARENA_HALF + 30f, ARENA_HALF - 30f),
                    y = -560f,
                    radius = 22f,
                    life = 1.4f,
                    maxLife = 1.4f,
                    damage = 10f,
                    delay = 0.35f + i * 0.12f,
                    ownerId = b.bossId
                )
            )
        }
        b.jitter = 1f
        onAttackEvent?.invoke()
    }

    private fun antiChefKnives(b: BossFighter) {
        for (i in 0 until 4) {
            val x = (player.x + (rng.nextFloat() - 0.5f) * 300f)
                .coerceIn(-ARENA_HALF + 40f, ARENA_HALF - 40f)
            hazards.add(
                FightHazard(
                    kind = FightHazardKind.KNIFE,
                    x = x,
                    y = -640f,
                    radius = 16f,
                    life = 2.2f,
                    maxLife = 2.2f,
                    damage = 10f,
                    delay = 0.25f + i * 0.1f,
                    ownerId = b.bossId
                )
            )
        }
        b.headTilt = 1f
        onAttackEvent?.invoke()
    }

    private fun antiChefMirrorSlash(b: BossFighter) {
        b.jitter = 1f
        if (abs(player.x - b.x) < 170f && player.y > -130f) {
            damagePlayer(if (b.enraged) 16f else 13f, b.x, b.bossId, counterable = true)
        }
        hazards.add(
            FightHazard(
                kind = FightHazardKind.IMPACT,
                x = player.x,
                y = 0f,
                radius = 26f,
                life = 0.4f,
                maxLife = 0.4f,
                damage = 0f,
                ownerId = b.bossId
            )
        )
        screenShake = max(screenShake, 12f)
        onAttackEvent?.invoke()
    }

    private fun pursuerSliceVolley(b: BossFighter) {
        val originX = b.x
        val originY = -132f
        val baseAngle = atan2((player.y - 30f) - originY, player.x - originX)
        val count = if (b.phase >= 2) 7 else 5
        val speed = if (b.phase >= 2) 720f else 610f
        for (i in 0 until count) {
            val spread = (i - (count - 1) / 2f) * 0.10f
            val angle = baseAngle + spread
            hazards.add(
                FightHazard(
                    kind = FightHazardKind.PELLET,
                    x = originX,
                    y = originY,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    radius = if (b.phase == 3) 15f else 13f,
                    life = 1.8f,
                    maxLife = 1.8f,
                    damage = if (b.phase == 3) 11f else 8f,
                    ownerId = b.bossId
                )
            )
        }
        screenShake = max(screenShake, 10f)
        spawnBurst(originX, originY, b.type.accent, 14, 230f)
        onAttackEvent?.invoke()
    }

    private fun pursuerShockwave(b: BossFighter) {
        screenShake = max(screenShake, if (b.phase == 3) 24f else 19f)
        spawnDust(b.x, 0f, b.type.accent, 18, 310f)
        val speed = when (b.phase) {
            1 -> 380f
            2 -> 450f
            else -> 530f
        }
        val damage = when (b.phase) {
            1 -> 11f
            2 -> 14f
            else -> 17f
        }
        hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = b.x,
                y = 0f,
                vx = -speed,
                radius = 38f,
                life = 1.25f,
                maxLife = 1.25f,
                damage = damage,
                ownerId = b.bossId
            )
        )
        hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = b.x,
                y = 0f,
                vx = speed,
                radius = 38f,
                life = 1.25f,
                maxLife = 1.25f,
                damage = damage,
                ownerId = b.bossId
            )
        )
        if (player.grounded && abs(player.x - b.x) < 175f) {
            damagePlayer(damage + 3f, b.x, b.bossId, counterable = true)
        }
        onAttackEvent?.invoke()
    }

    private fun updateLaserGeometry(b: BossFighter) {
        b.laserFromX = b.x + (if (b.facingRight) 48f else -48f)
        b.laserFromY = -150f
        b.laserToX = b.aimX
        b.laserToY = b.aimY
        if (b === boss) {
            laserFromX = b.laserFromX
            laserFromY = b.laserFromY
            laserToX = b.laserToX
            laserToY = b.laserToY
        }
    }

    // ------------------------------------------------------------------ damage

    private fun checkContactDamage(b: BossFighter) {
        if (b.contactCooldown > 0f) return
        if (b.type != BossType.PEPPERONI && b.type != BossType.ANTI_CHEF && b.type != BossType.PURSUER) return
        if (player.y < -110f) return
        val reach = b.type.bodyRadius + 18f
        if (abs(player.x - b.x) < reach) {
            val damage = when {
                b.type == BossType.PURSUER && b.state == BossState.ATTACKING && b.action == 1 -> 16f
                b.type == BossType.ANTI_CHEF && b.state == BossState.ATTACKING && b.action == 1 -> 15f
                b.enraged -> 11f
                else -> 8f
            }
            val counterableCharge = b.state == BossState.ATTACKING && b.action == 1 &&
                (b.type == BossType.ANTI_CHEF || b.type == BossType.PURSUER)
            damagePlayer(damage, b.x, b.bossId, counterable = counterableCharge)
            b.contactCooldown = 1.1f
        }
    }

    private fun damagePlayer(
        amount: Float,
        sourceX: Float,
        sourceBossId: Int = -1,
        counterable: Boolean = false
    ) {
        if (runState != BossRunState.FIGHTING) return
        if (finalReunionPause > 0f) return
        if (counterable && player.tauntWindow > 0f) {
            val source = findBossById(sourceBossId)
            if (source != null &&
                source.state != BossState.INTRO &&
                source.state != BossState.RAGE &&
                source.state != BossState.DEFEATED &&
                (source.state == BossState.STUNNED || stunBoss(source))
            ) {
                return
            }
        }
        if (player.invuln > 0f) return
        if (boss?.state == BossState.INTRO) return
        player.hp = (player.hp - amount).coerceIn(0f, player.maxHp)
        player.invuln = 0.9f
        player.hitFlash = 1f
        val dir = if (player.x >= sourceX) 1f else -1f
        player.vx = dir * 290f
        if (player.grounded) player.vy = -230f
        screenShake = max(screenShake, 14f)
        flash = max(flash, 0.22f)
        spawnBurst(player.x, player.y - 34f, Color(0xFFFF1744), 10, 220f)
        onPlayerHitEvent?.invoke()
        if (player.hp <= 0f) {
            player.hp = 0f
            runState = BossRunState.GAME_OVER
            boss?.laserActive = false
            reunionBoss?.laserActive = false
            hazards.clear()
            laserActive = false
            screenShake = 24f
            onDefeatEvent?.invoke()
        }
    }

    private fun damageBoss(base: Float, weak: Boolean) {
        val b = playerDamageTarget() ?: return
        if (!isEscapeRift && runPhase == BossRushPhase.PHASE_3 && b === primaryBoss) return
        if (b.defeated) return
        if (b.state == BossState.INTRO || b.state == BossState.RAGE || b.state == BossState.DEFEATED) return
        if (b.invulnTimer > 0f) return
        val multiplier = if (weak) 2.2f else 0.18f
        val damage = base * multiplier
        b.hp = (b.hp - damage).coerceIn(0f, b.maxHp)
        b.flash = 1f
        score += (damage * 9f).toInt()
        screenShake = max(screenShake, if (weak) 7f else 3f)
        onBossHitEvent?.invoke()
        val isPrimaryRun = !isEscapeRift && b === primaryBoss
        if (isPrimaryRun) {
            if (runPhase == BossRushPhase.PHASE_1 && b.hp > 0f &&
                b.hp <= b.maxHp * phaseTwoAt
            ) {
                runPhase = BossRushPhase.PHASE_2
                startBossPhase(b, 2)
            }
            if (runPhase == BossRushPhase.PHASE_2 &&
                b.hp <= b.maxHp * phaseThreeAt
            ) {
                runPhase = BossRushPhase.PHASE_3
                spawnReunionBoss()
            }
            if (runPhase == BossRushPhase.PHASE_3) {
                b.hp = max(b.hp, b.maxHp * phaseThreeAt)
            }
        }
        if (b.hp <= 0f) {
            defeatBoss(b)
            return
        }
        if (!isPrimaryRun) {
            val targetPhase = when {
                b.hp <= b.maxHp * phaseThreeAt -> 3
                b.hp <= b.maxHp * phaseTwoAt -> 2
                else -> 1
            }
            if (targetPhase > b.phase) {
                startBossPhase(b, targetPhase)
            }
        }
    }

    private fun startBossPhase(b: BossFighter, phase: Int) {
        b.phase = phase
        b.enraged = true
        b.state = BossState.RAGE
        b.stateTimer = if (phase >= 3) 1.45f else 1.25f
        b.invulnTimer = 1.5f
        b.weakTimer = 0f
        b.vx = 0f
        b.jitter = if (phase >= 3 && b.type == BossType.PURSUER) 0.6f else 0f
        if (isEscapeRift) hazards.clear() else removeHazardsFor(b.bossId)
        b.laserActive = false
        if (b === boss) laserActive = false
        if (b.type == BossType.HUNTER_CHEESE) b.weapon = 2
        banner = when {
            phase >= 3 && b.type == BossType.PURSUER -> "FINAL PHASE — NO ESCAPE!"
            phase >= 3 -> "PHASE 3 — FINAL RAGE!"
            b.type == BossType.HUNTER_CHEESE -> "WEAPON SWITCH — SHOTGUN!"
            else -> "PHASE 2 — ENRAGED!"
        }
        bannerTimer = if (phase >= 3) 1.8f else 1.6f
        screenShake = max(screenShake, if (phase >= 3) 26f else 18f)
        flash = max(flash, if (phase >= 3) 0.38f else 0.25f)
        spawnBurst(b.x, -100f, b.type.accent, if (phase >= 3) 32 else 24, if (phase >= 3) 420f else 360f)
        onBossPhaseEvent?.invoke(b.type, phase)
        onRageEvent?.invoke()
    }

    private fun defeatBoss(b: BossFighter) {
        if (b === reunionBoss) {
            defeatReunionBoss(b)
            return
        }
        b.hp = 0f
        b.defeated = true
        b.state = BossState.DEFEATED
        b.stateTimer = 2.3f
        b.invulnTimer = 99f
        b.weakTimer = 0f
        b.vx = 0f
        b.laserActive = false
        if (isEscapeRift) hazards.clear() else removeHazardsFor(b.bossId)
        if (b === boss) laserActive = false
        bossesDefeated += 1
        score += 1200
        banner = "${b.type.title} DEFEATED"
        bannerTimer = 2.3f
        screenShake = 24f
        flash = max(flash, 0.4f)
        spawnBurst(b.x, -90f, b.type.accent, 30, 430f)
        runState = BossRunState.DEFEAT_PAUSE
        onBossDefeatedEvent?.invoke()
    }

    private fun defeatReunionBoss(b: BossFighter) {
        b.hp = 0f
        b.defeated = true
        b.state = BossState.DEFEATED
        b.stateTimer = 2.3f
        b.invulnTimer = 99f
        b.weakTimer = 0f
        b.vx = 0f
        b.laserActive = false
        removeHazardsFor(b.bossId)
        bossesDefeated += 1
        score += 1200
        banner = "${b.type.title} DEFEATED"
        bannerTimer = 2.3f
        screenShake = 24f
        flash = max(flash, 0.4f)
        spawnBurst(b.x, -90f, b.type.accent, 30, 430f)
    }

    private fun finishReunionDefeat() {
        val b = reunionBoss ?: return
        if (b.state != BossState.DEFEATED || b.stateTimer > 0f) return
        reunionBoss = null
        if (reunionIndex < REUNION_ORDER.lastIndex) {
            reunionIndex += 1
            spawnReunionBoss()
        } else {
            reunionIndex = REUNION_ORDER.size
            finalReunionPause = 2.3f
        }
    }

    private fun advanceAfterDefeat() {
        if (isEscapeRift || encounterIndex >= BOSS_ORDER.lastIndex) {
            runState = BossRunState.VICTORY
            banner = if (isEscapeRift) "RIFT CLEARED" else "BOSS RUSH COMPLETE!"
            bannerTimer = 3f
            onVictoryEvent?.invoke()
        } else {
            encounterIndex += 1
            startEncounter(encounterIndex)
        }
    }

    // ------------------------------------------------------------------ hazards

    private fun removeHazardsFor(ownerId: Int) {
        hazards.removeAll { it.ownerId == ownerId }
    }

    private fun flushPendingHazardCleanup() {
        if (pendingHazardCleanup.isEmpty()) return
        for (ownerId in pendingHazardCleanup) {
            hazards.removeAll { it.ownerId == ownerId }
        }
        pendingHazardCleanup.clear()
    }

    private fun updateHazards(dt: Float) {
        val iterator = hazards.iterator()
        while (iterator.hasNext()) {
            val h = iterator.next()
            h.life -= dt
            if (h.delay > 0f) {
                h.delay -= dt
                if (h.delay > 0f) {
                    if (h.life <= 0f) iterator.remove()
                    continue
                }
            }
            when (h.kind) {
                FightHazardKind.KNIFE -> {
                    h.vy += 1500f * dt
                    h.y += h.vy * dt
                }
                FightHazardKind.SHOCKWAVE -> {
                    h.x += h.vx * dt
                    h.radius += 90f * dt
                }
                FightHazardKind.PLAYER_RING -> h.radius += 560f * dt
                FightHazardKind.STRING -> {}
                FightHazardKind.IMPACT -> h.radius += 260f * dt
                else -> {
                    h.x += h.vx * dt
                    h.y += h.vy * dt
                }
            }
            if (h.damage > 0f && !h.hit && runState == BossRunState.FIGHTING) {
                if (hazardHitsPlayer(h)) {
                    h.hit = true
                    if (player.tauntWindow > 0f) {
                        val owner = findBossById(h.ownerId)
                        if (owner != null &&
                            owner.state != BossState.INTRO &&
                            owner.state != BossState.RAGE &&
                            owner.state != BossState.DEFEATED &&
                            (owner.state == BossState.STUNNED ||
                                stunBoss(owner, cancelHazards = false))
                        ) {
                            continue
                        }
                    }
                    damagePlayer(h.damage, h.x)
                }
            }
            if (h.life <= 0f || h.x < -700f || h.x > 700f || h.y > 120f) {
                iterator.remove()
            }
        }
        flushPendingHazardCleanup()
    }

    // ------------------------------------------------------------------ particles

    private fun updateParticles(dt: Float) {
        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.life -= dt
            if (p.life <= 0f) {
                iterator.remove()
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 700f * dt
        }
        if (particles.size > 220) {
            val extra = particles.size - 220
            repeat(extra) {
                if (particles.isNotEmpty()) particles.removeAt(0)
            }
        }
    }

    private fun spawnDust(x: Float, y: Float, color: Color, count: Int, power: Float) {
        for (i in 0 until count) {
            particles.add(
                Particle(
                    x = x + (rng.nextFloat() - 0.5f) * 34f,
                    y = y,
                    vx = (rng.nextFloat() - 0.5f) * power,
                    vy = -rng.nextFloat() * power * 0.6f,
                    color = color,
                    size = rng.nextFloat() * 6f + 3f,
                    life = 0.35f,
                    maxLife = 0.35f,
                    shape = ParticleShape.CIRCLE
                )
            )
        }
    }

    private fun spawnBurst(x: Float, y: Float, color: Color, count: Int, power: Float) {
        for (i in 0 until count) {
            val angle = rng.nextFloat() * (Math.PI * 2.0).toFloat()
            val speed = 90f + rng.nextFloat() * power
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    color = color,
                    size = rng.nextFloat() * 8f + 4f,
                    life = 0.55f,
                    maxLife = 0.55f,
                    shape = if (rng.nextBoolean()) ParticleShape.STAR else ParticleShape.SPARK
                )
            )
        }
    }

    // ------------------------------------------------------------------ math helpers

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        return sqrt(dx * dx + dy * dy)
    }

    private fun distanceToSegment(
        px: Float,
        py: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared <= 0.0001f) return distance(px, py, x1, y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lengthSquared).coerceIn(0f, 1f)
        return distance(px, py, x1 + dx * t, y1 + dy * t)
    }
}
