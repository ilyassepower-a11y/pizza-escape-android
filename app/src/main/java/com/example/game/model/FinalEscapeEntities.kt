package com.example.game.model

enum class FinalEscapeStatus {
    READY,
    INTRO,
    RUNNING,
    CAUGHT,
    TIME_UP,
    VICTORY,
    CLOSED
}

enum class FinalEscapeSection(
    val title: String,
    val shortTitle: String
) {
    THE_COLLAPSE("SECTION 1 — THE COLLAPSE", "THE COLLAPSE"),
    THE_KITCHEN_RUN("SECTION 2 — THE KITCHEN RUN", "THE KITCHEN RUN"),
    THE_BROKEN_PATH("SECTION 3 — THE BROKEN PATH", "THE BROKEN PATH"),
    THE_FINAL_CHASE("SECTION 4 — THE FINAL CHASE", "THE FINAL CHASE"),
    THE_LAST_DELIVERY("SECTION 5 — THE LAST DELIVERY", "THE LAST DELIVERY")
}

data class FinalEscapeSectionInfo(
    val section: FinalEscapeSection,
    val startX: Float,
    val endX: Float
)

enum class FinalPlatformKind {
    SOLID,
    CRUMBLING
}

data class FinalEscapePlatform(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float = 30f,
    val kind: FinalPlatformKind = FinalPlatformKind.SOLID,
    val collapseDelay: Float = 0.55f,
    var active: Boolean = true,
    var collapseTimer: Float = -1f
) {
    fun freshCopy(): FinalEscapePlatform = copy(active = true, collapseTimer = -1f)
}

enum class FinalHazardKind {
    STEAM,
    SAW,
    FIRE
}

data class FinalEscapeHazard(
    val kind: FinalHazardKind,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val period: Float = 2.4f,
    val activeDuration: Float = 0.9f,
    var phaseOffset: Float = 0f
)

data class FinalEscapePlayer(
    var x: Float = 80f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var grounded: Boolean = true,
    var facingRight: Boolean = true,
    var coyote: Float = 0f,
    var jumpBuffer: Float = 0f,
    var dashCd: Float = 0f,
    var dashTime: Float = 0f,
    var runCycle: Float = 0f,
    var invuln: Float = 0f,
    var hitFlash: Float = 0f
)

data class FinalEscapePursuer(
    var x: Float = -300f,
    var vx: Float = 0f,
    var animTimer: Float = 0f,
    var walkPhase: Float = 0f,
    var aggression: Float = 0f
)

data class FinalEscapeLevelData(
    val length: Float,
    val exitX: Float,
    val exitRevealX: Float,
    val sections: List<FinalEscapeSectionInfo>,
    val platforms: List<FinalEscapePlatform>,
    val hazards: List<FinalEscapeHazard>
)
