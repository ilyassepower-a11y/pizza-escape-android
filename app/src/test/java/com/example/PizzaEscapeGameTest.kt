package com.example

import com.example.game.engine.PizzaEscapeEngine
import com.example.game.model.FinalEscapeSection
import com.example.game.model.FinalEscapeStatus
import com.example.game.model.GameDifficulty
import com.example.game.model.GameState
import com.example.game.model.PursuerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PizzaEscapeGameTest {

    private lateinit var engine: PizzaEscapeEngine

    @Before
    fun setup() {
        engine = PizzaEscapeEngine(GameDifficulty.CLASSIC)
    }

    @Test
    fun testStartGameInitializesCorrectly() {
        engine.startNewGame(GameDifficulty.CLASSIC)
        assertEquals(GameState.RUNNING, engine.gameState)
        assertEquals(60f, engine.stats.totalTime)
        assertEquals(60f, engine.stats.timeRemaining)
        assertEquals(0, engine.stats.score)
        assertTrue(engine.platforms.isNotEmpty())
        assertTrue(engine.collectibles.isNotEmpty())
    }

    @Test
    fun testMachDashRamping() {
        engine.startNewGame(GameDifficulty.CLASSIC)
        engine.inputRight = true
        engine.inputDash = true

        // Simulate 1.0 second of dashing
        for (i in 0 until 60) {
            engine.update(1f / 60f)
        }

        assertTrue(engine.player.machLevel >= 2)
        assertTrue(engine.player.vx > 300f)
    }

    @Test
    fun testTauntParryStunsPursuerWhenClose() {
        engine.startNewGame(GameDifficulty.CLASSIC)
        // Position pursuer close to player
        engine.pursuer.x = engine.player.x + 100f
        engine.pursuer.y = engine.player.y

        engine.triggerTaunt()

        assertTrue(engine.player.isTaunting)
        assertEquals(PursuerState.STUNNED, engine.pursuer.state)
        assertTrue(engine.pursuer.stunTimer > 0f)
        assertTrue(engine.stats.score > 0)
    }

    @Test
    fun testSurvivingUntilTimeRunsOutTriggersVictory() {
        engine.startNewGame(GameDifficulty.SPRINT)
        // Set time remaining to nearly 0
        engine.stats.timeRemaining = 0.05f
        engine.player.invincibilityTimer = 10f // avoid collision during test tick

        engine.update(0.1f)

        assertEquals(0f, engine.stats.timeRemaining)
        assertEquals(GameState.VICTORY, engine.gameState)
    }

    @Test
    fun testSprintAndPanicDifficultyTimers() {
        engine.startNewGame(GameDifficulty.SPRINT)
        assertEquals(45f, engine.stats.totalTime)

        engine.startNewGame(GameDifficulty.PANIC)
        assertEquals(90f, engine.stats.totalTime)
    }

    @Test
    fun testStartFinalEscapeInitializesFinalEscapeRun() {
        engine.startFinalEscape()

        assertTrue(engine.finalEscapeActive)
        assertEquals(FinalEscapeStatus.INTRO, engine.finalEscapeStatus)
        assertEquals(240f, engine.finalEscapeTimer)
        assertEquals(0f, engine.finalEscapeElapsed)
        assertEquals(FinalEscapeSection.THE_COLLAPSE, engine.finalEscapeSection)
        assertFalse(engine.finalEscapeExitVisible)
        assertFalse(engine.finalEscapeExitReached)
        assertFalse(engine.finalEscapeChaseStarted)
        assertEquals(240f, engine.stats.timeRemaining)
        assertEquals(GameState.RUNNING, engine.gameState)
    }

    @Test
    fun testFinalEscapeCountdownStartsWhenIntroEnds() {
        engine.startFinalEscape()
        engine.finalEscapeCinematicTimer = 0f
        engine.update(0f, 0.5f)

        assertEquals(FinalEscapeStatus.RUNNING, engine.finalEscapeStatus)
        assertTrue(engine.finalEscapeChaseStarted)
        assertEquals(240f, engine.finalEscapeTimer)
    }

    @Test
    fun testFinalEscapeCountdownDoesNotGoNegative() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeTimer = 0.033f

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.RUNNING, engine.finalEscapeStatus)
        assertEquals(0.017f, engine.finalEscapeTimer, 0.001f)
        assertEquals(0.017f, engine.stats.timeRemaining, 0.001f)
    }

    @Test
    fun testFinalEscapeCatchRestartsFromBeginning() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeSection = FinalEscapeSection.THE_LAST_DELIVERY
        engine.finalEscapeExitVisible = true
        engine.finalEscapeExitReached = true
        engine.player.invincibilityTimer = 0f
        engine.player.hotPepperTimer = 0f
        engine.pursuer.x = engine.player.x
        engine.pursuer.y = engine.player.y

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.INTRO, engine.finalEscapeStatus)
        assertEquals(240f, engine.finalEscapeTimer)
        assertEquals(0f, engine.finalEscapeElapsed)
        assertEquals(FinalEscapeSection.THE_COLLAPSE, engine.finalEscapeSection)
        assertFalse(engine.finalEscapeExitVisible)
        assertFalse(engine.finalEscapeExitReached)
    }

    @Test
    fun testFinalEscapeSectionsAdvanceInOrder() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 10f

        engine.player.x = 560f
        engine.update(0f, 0.016f)
        assertEquals(FinalEscapeSection.THE_KITCHEN_RUN, engine.finalEscapeSection)

        engine.player.x = 1120f
        engine.update(0f, 0.016f)
        assertEquals(FinalEscapeSection.THE_BROKEN_PATH, engine.finalEscapeSection)

        engine.player.x = 1680f
        engine.update(0f, 0.016f)
        assertEquals(FinalEscapeSection.THE_FINAL_CHASE, engine.finalEscapeSection)

        engine.player.x = 2200f
        engine.update(0f, 0.016f)
        assertEquals(FinalEscapeSection.THE_LAST_DELIVERY, engine.finalEscapeSection)
        assertTrue(engine.finalEscapeExitVisible)
    }

    @Test
    fun testFinalEscapeExitHiddenUntilFinalSection() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeSection = FinalEscapeSection.THE_FINAL_CHASE
        engine.player.invincibilityTimer = 10f

        engine.player.x = 2100f
        engine.update(0f, 0.016f)
        assertFalse(engine.finalEscapeExitVisible)
        assertEquals(FinalEscapeSection.THE_FINAL_CHASE, engine.finalEscapeSection)

        engine.player.x = 2200f
        engine.update(0f, 0.016f)
        assertTrue(engine.finalEscapeExitVisible)
        assertEquals(FinalEscapeSection.THE_LAST_DELIVERY, engine.finalEscapeSection)
    }

    @Test
    fun testFinalEscapeHazardCollisionRestartsRun() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 0f
        val hazard = engine.finalEscapeHazards.first()
        engine.player.x = hazard.x + hazard.width / 2f
        engine.player.y = hazard.y + hazard.height

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.INTRO, engine.finalEscapeStatus)
        assertEquals(FinalEscapeSection.THE_COLLAPSE, engine.finalEscapeSection)
    }

    @Test
    fun testFinalEscapeVictoryAfterExit() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeExitVisible = true
        engine.finalEscapeExitReached = false
        engine.player.invincibilityTimer = 10f
        engine.player.x = engine.finalEscapeExitX
        engine.player.y = engine.finalEscapeExitY

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.VICTORY, engine.finalEscapeStatus)
        assertFalse(engine.finalEscapeActive)
        assertTrue(engine.finalEscapeExitReached)
        assertEquals(GameState.VICTORY, engine.gameState)
    }

    @Test
    fun testFinalEscapeTimeoutRestartsFromBeginning() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeSection = FinalEscapeSection.THE_FINAL_CHASE
        engine.finalEscapeExitVisible = true
        engine.finalEscapeTimer = 0.016f
        engine.finalEscapeElapsed = 0f

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.INTRO, engine.finalEscapeStatus)
        assertEquals(240f, engine.finalEscapeTimer)
        assertEquals(0f, engine.finalEscapeElapsed)
        assertEquals(FinalEscapeSection.THE_COLLAPSE, engine.finalEscapeSection)
        assertFalse(engine.finalEscapeExitVisible)
    }

    @Test
    fun testFinalEscapeBuildsLongMultiSectionLevel() {
        engine.startFinalEscape()

        assertTrue(engine.platforms.size >= 16)
        assertEquals(4, engine.finalEscapeHazards.size)
        assertTrue(engine.platforms.any { it.x == 160f && it.y == 1720f })
        assertTrue(engine.platforms.any { it.x == 2380f && it.y == 430f })
    }

    @Test
    fun testFinalEscapeTimerPausesWhenGameIsPaused() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.gameState = GameState.PAUSED
        val before = engine.finalEscapeTimer

        engine.update(0f, 1f)

        assertEquals(before, engine.finalEscapeTimer)
        assertEquals(FinalEscapeStatus.RUNNING, engine.finalEscapeStatus)
    }

    @Test
    fun testFinalEscapeTimerResumesAfterPause() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 10f
        engine.gameState = GameState.PAUSED
        val before = engine.finalEscapeTimer

        engine.gameState = GameState.RUNNING
        engine.update(0f, 0.5f)

        assertTrue(engine.finalEscapeTimer < before)
    }

    @Test
    fun testClosingFinalEscapeDeactivatesRun() {
        engine.startFinalEscape()

        engine.closeFinalEscape()

        assertFalse(engine.finalEscapeActive)
        assertEquals(FinalEscapeStatus.CLOSED, engine.finalEscapeStatus)
        assertFalse(engine.finalEscapeExitVisible)
        assertFalse(engine.finalEscapeExitReached)
    }

    @Test
    fun testStartingNormalGameClosesFinalEscape() {
        engine.startFinalEscape()

        engine.startNewGame(GameDifficulty.CLASSIC)

        assertFalse(engine.finalEscapeActive)
        assertEquals(FinalEscapeStatus.CLOSED, engine.finalEscapeStatus)
        assertEquals(GameState.RUNNING, engine.gameState)
    }

    @Test
    fun testFinalEscapeVictoryRequiresEnteringExit() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.finalEscapeExitVisible = true
        engine.finalEscapeExitReached = false
        engine.player.invincibilityTimer = 10f
        engine.player.x = engine.finalEscapeExitX
        engine.player.y = engine.finalEscapeExitY - 200f

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.RUNNING, engine.finalEscapeStatus)
        assertFalse(engine.finalEscapeExitReached)

        engine.player.y = engine.finalEscapeExitY
        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.VICTORY, engine.finalEscapeStatus)
        assertTrue(engine.finalEscapeExitReached)
    }

    @Test
    fun testFinalEscapePhysicsUsesBoundedDeltaTime() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 10f
        engine.pursuer.x = 2000f
        engine.pursuer.y = 200f
        engine.inputRight = true
        val startX = engine.player.x
        val hazard = engine.finalEscapeHazards.first()

        engine.update(0f, 1f)

        assertTrue(engine.player.x - startX < 10f)
        assertEquals(239.5f, engine.finalEscapeTimer, 0.001f)
        assertEquals(0.5f, engine.finalEscapeElapsed, 0.001f)
        assertEquals(0.04f, hazard.phaseOffset, 0.001f)
        assertEquals(0.16f, engine.pursuer.floatPhase, 0.001f)
    }

    @Test
    fun testFinalEscapeLedgeAssistLiftsRisingPlayerOntoPlatform() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 10f
        engine.pursuer.x = 2000f
        engine.pursuer.y = 200f
        engine.player.x = 1858f
        engine.player.y = 995f
        engine.player.vx = 0f
        engine.player.vy = -200f
        engine.player.isGrounded = false
        engine.inputRight = true

        engine.update(0f, 0.016f)

        assertTrue(engine.player.y <= 980.5f)
        assertTrue(engine.player.x > 1880f)
    }

    @Test
    fun testFinalEscapeIntroIgnoresAndClearsInput() {
        engine.startFinalEscape()
        engine.inputRight = true
        engine.inputDash = true

        engine.jump()
        engine.update(0f, 0.016f)

        assertEquals(0f, engine.player.vy, 0.001f)
        assertFalse(engine.inputRight)
        assertFalse(engine.inputDash)
        assertEquals(80f, engine.player.x, 0.001f)
    }

    @Test
    fun testFinalEscapeRestartClearsHeldAndTransientState() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.inputLeft = true
        engine.inputRight = true
        engine.inputDash = true
        engine.inputDown = true
        engine.player.vx = 100f
        engine.player.vy = -200f
        engine.player.machLevel = 3
        engine.player.machRunTimer = 2f
        engine.player.isTouchingWall = true
        engine.player.wallDirection = 1
        engine.player.isTaunting = true
        engine.player.tauntTimer = 0.3f
        engine.player.hotPepperTimer = 2f
        engine.screenShake = 10f

        engine.restartFinalEscape()

        assertFalse(engine.inputLeft)
        assertFalse(engine.inputRight)
        assertFalse(engine.inputDash)
        assertFalse(engine.inputDown)
        assertEquals(0f, engine.player.vx, 0.001f)
        assertEquals(0f, engine.player.vy, 0.001f)
        assertEquals(0, engine.player.machLevel)
        assertFalse(engine.player.isTouchingWall)
        assertFalse(engine.player.isTaunting)
        assertEquals(0f, engine.player.hotPepperTimer, 0.001f)
        assertEquals(0f, engine.screenShake, 0.001f)
        assertEquals(1.5f, engine.player.invincibilityTimer, 0.001f)
        assertEquals(FinalEscapeStatus.INTRO, engine.finalEscapeStatus)
        assertEquals(240f, engine.finalEscapeTimer, 0.001f)
    }

    @Test
    fun testFinalEscapeBounceGrantsBriefHazardGrace() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 0f
        engine.pursuer.x = 2000f
        engine.pursuer.y = 200f
        engine.player.x = 1560f
        engine.player.y = 1119f
        engine.player.vx = 0f
        engine.player.vy = 200f
        engine.player.isGrounded = false

        engine.update(0f, 0.016f)

        assertEquals(FinalEscapeStatus.RUNNING, engine.finalEscapeStatus)
        assertTrue(engine.player.vy < -1000f)
        assertTrue(engine.player.invincibilityTimer > 0f)
    }

    @Test
    fun testFinalEscapeTransientTimersDecay() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 1.5f
        engine.screenShake = 5f
        engine.pursuer.x = 2000f
        engine.pursuer.y = 200f

        engine.update(0f, 0.016f)

        assertTrue(engine.player.invincibilityTimer < 1.5f)
        assertTrue(engine.screenShake < 5f)
    }

    @Test
    fun testFinalEscapePursuerChaseStateAnimates() {
        engine.startFinalEscape()
        engine.finalEscapeStatus = FinalEscapeStatus.RUNNING
        engine.player.invincibilityTimer = 10f
        engine.pursuer.x = 2000f
        engine.pursuer.y = 200f

        engine.update(0f, 0.016f)

        assertTrue(engine.pursuer.floatPhase > 0f)
        assertTrue(engine.pursuer.eyeGlow > 0.2f)
        assertEquals(PursuerState.ENRAGED, engine.pursuer.state)
    }

    @Test
    fun testNormalEscapeStillUsesBoundedPhysicsAndRealCountdown() {
        engine.startNewGame(GameDifficulty.CLASSIC)
        engine.player.invincibilityTimer = 10f
        engine.inputRight = true
        val startX = engine.player.x

        engine.update(0.04f, 1f)

        assertTrue(engine.player.x - startX < 10f)
        assertEquals(59.5f, engine.stats.timeRemaining, 0.001f)
        assertFalse(engine.finalEscapeActive)
    }
}
