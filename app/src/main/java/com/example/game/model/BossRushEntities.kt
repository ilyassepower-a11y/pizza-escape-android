package com.example.game.model

import androidx.compose.ui.graphics.Color

/** The four regular Boss Rush bosses plus the final Pursuer encounter. */
enum class BossType(
    val title: String,
    val tagline: String,
    val maxHp: Float,
    val accent: Color,
    val bodyRadius: Float
) {
    PEPPERONI(
        "PEPPERONI",
        "THE STACK",
        180f,
        Color(0xFFD32F2F),
        92f
    ),
    HUNTER_CHEESE(
        "HUNTER CHEESE",
        "THE MYSTERIOUS SNIPER",
        165f,
        Color(0xFFF2C14E),
        58f
    ),
    DOX(
        "DOX",
        "THE TRICKSTER",
        155f,
        Color(0xFFE0A33A),
        62f
    ),
    ANTI_CHEF(
        "ANTI-CHEF",
        "THE DARK MIRROR",
        190f,
        Color(0xFFB0BEC5),
        60f
    ),
    PURSUER(
        "PURSUER",
        "THE LAST SLICE",
        260f,
        Color(0xFFE4572E),
        96f
    )
}

enum class BossRole {
    PRIMARY,
    REUNION
}

enum class BossState {
    INTRO,
    IDLE,
    MOVING,
    TELEGRAPH,
    ATTACKING,
    RECOVERING,
    DAMAGED,
    RAGE,
    STUNNED,
    DEFEATED
}

enum class BossRunState {
    READY,
    FIGHTING,
    DEFEAT_PAUSE,
    VICTORY,
    GAME_OVER
}

enum class BossRushPhase {
    PHASE_1,
    PHASE_2,
    PHASE_3,
    PHASE_4
}

enum class FightHazardKind {
    SHOCKWAVE,
    PELLET,
    SONIC,
    STRING,
    KNIFE,
    PLAYER_RING,
    IMPACT
}

data class BossFighter(
    val type: BossType,
    var x: Float,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var hp: Float = type.maxHp,
    val maxHp: Float = type.maxHp,
    var phase: Int = 1,
    var state: BossState = BossState.INTRO,
    var stateTimer: Float = 2.2f,
    var animTimer: Float = 0f,
    var walkPhase: Float = 0f,
    var cooldown: Float = 1.2f,
    var facingRight: Boolean = true,
    var flash: Float = 0f,
    var weakTimer: Float = 0f,
    var invulnTimer: Float = 0f,
    var enraged: Boolean = false,
    var defeated: Boolean = false,
    var action: Int = 0,
    var attackStep: Int = 0,
    var weapon: Int = 1,
    var aimX: Float = 0f,
    var aimY: Float = 0f,
    var headTilt: Float = 0f,
    var jitter: Float = 0f,
    var role: BossRole = BossRole.PRIMARY,
    var bossId: Int = -1,
    var isOriginal: Boolean = false,
    var laserActive: Boolean = false,
    var laserLocked: Boolean = false,
    var laserFromX: Float = 0f,
    var laserFromY: Float = 0f,
    var laserToX: Float = 0f,
    var laserToY: Float = 0f,
    var attackResultChecked: Boolean = false,
    var contactCooldown: Float = 0f
) {
    val healthFraction: Float
        get() = if (maxHp <= 0f) 0f else (hp / maxHp).coerceIn(0f, 1f)

    val isWeak: Boolean
        get() = state == BossState.RECOVERING || weakTimer > 0f
}

data class FighterPlayer(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var hp: Float = 100f,
    var maxHp: Float = 100f,
    var grounded: Boolean = true,
    var facingRight: Boolean = true,
    var invuln: Float = 0f,
    var hitFlash: Float = 0f,
    var attackCd: Float = 0f,
    var attackAnim: Float = 0f,
    var dashCd: Float = 0f,
    var dashTime: Float = 0f,
    var runCycle: Float = 0f,
    var slamDive: Boolean = false,
    var coyote: Float = 0f,
    var jumpBuffer: Float = 0f,
    var tauntCd: Float = 0f,
    var tauntAnim: Float = 0f,
    var tauntWindow: Float = 0f
) {
    val healthFraction: Float
        get() = if (maxHp <= 0f) 0f else (hp / maxHp).coerceIn(0f, 1f)
}

data class FightHazard(
    val kind: FightHazardKind,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var radius: Float = 20f,
    var life: Float = 1f,
    var maxLife: Float = 1f,
    var damage: Float = 10f,
    var delay: Float = 0f,
    var hit: Boolean = false,
    var ownerId: Int = -1
)
