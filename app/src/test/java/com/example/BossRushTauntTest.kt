package com.example

import com.example.game.engine.BossRushEngine
import com.example.game.engine.PizzaEscapeEngine
import com.example.game.model.BossFighter
import com.example.game.model.BossRushPhase
import com.example.game.model.BossState
import com.example.game.model.BossType
import com.example.game.model.FightHazard
import com.example.game.model.FightHazardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BossRushTauntTest {

    private fun startBossRush(type: BossType): BossRushEngine {
        val engine = BossRushEngine()
        engine.startRun()
        val boss = BossFighter(type = type, x = 0f, state = BossState.IDLE)
        boss.bossId = 1
        engine.boss = boss
        engine.primaryBoss = boss
        return engine
    }

    @Test
    fun slamFromAirDivesDownward() {
        val engine = startBossRush(BossType.PEPPERONI)
        engine.player.grounded = false
        engine.player.y = -160f
        engine.player.vy = -120f

        engine.slam()

        assertTrue(engine.player.slamDive)
        assertTrue(engine.player.vy >= 1500f)
    }

    @Test
    fun groundedSlamDamagesBoss() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x + 100f
        boss.state = BossState.IDLE
        boss.invulnTimer = 0f
        val hpBefore = boss.hp

        engine.slam()

        assertTrue(boss.hp < hpBefore)
    }

    @Test
    fun tauntCountersTelegraphWithoutDamagingBoss() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x + 80f
        boss.state = BossState.TELEGRAPH
        boss.action = 1
        boss.stateTimer = 0.5f
        val hpBefore = boss.hp

        engine.taunt()

        assertEquals(BossState.STUNNED, boss.state)
        assertEquals(hpBefore, boss.hp, 0f)
        assertEquals(engine.tauntStunSeconds, boss.stateTimer, 0.001f)
        assertTrue(engine.tauntActive)
        assertEquals(engine.tauntCooldownSeconds, engine.player.tauntCd, 0.001f)
    }

    @Test
    fun tauntDoesNotStunAnIdleBoss() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = BossRushEngine.ARENA_HALF - 40f
        boss.state = BossState.IDLE

        engine.taunt()

        assertNotEquals(BossState.STUNNED, boss.state)
        assertEquals(engine.tauntCooldownSeconds, engine.player.tauntCd, 0.001f)
    }

    @Test
    fun tauntOnlyStunsTheBossWhoseAttackThreatensThePlayer() {
        val engine = startBossRush(BossType.PEPPERONI)
        val primary = engine.boss!!
        primary.x = engine.player.x + 80f
        primary.state = BossState.TELEGRAPH
        primary.action = 1
        primary.stateTimer = 0.5f
        val idleReunion = BossFighter(
            type = BossType.HUNTER_CHEESE,
            x = BossRushEngine.ARENA_HALF - 40f,
            state = BossState.IDLE
        )
        engine.reunionBoss = idleReunion

        engine.taunt()

        assertEquals(BossState.STUNNED, primary.state)
        assertNotEquals(BossState.STUNNED, idleReunion.state)
    }

    @Test
    fun tauntDoesNotStunAfterAnInstantAttackHasFinished() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x + 80f
        boss.state = BossState.ATTACKING
        boss.action = 1
        boss.stateTimer = 0.2f

        engine.taunt()

        assertNotEquals(BossState.STUNNED, boss.state)
    }

    @Test
    fun tauntCancelsOwnedHazardAndKeepsPlayerHp() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.state = BossState.ATTACKING
        boss.action = 1
        val hpBefore = engine.player.hp
        engine.hazards.add(
            FightHazard(
                kind = FightHazardKind.PELLET,
                x = engine.player.x,
                y = engine.player.y - 28f,
                vx = 0f,
                vy = 0f,
                radius = 14f,
                life = 1f,
                maxLife = 1f,
                damage = 10f,
                ownerId = boss.bossId
            )
        )

        engine.taunt()

        assertEquals(BossState.STUNNED, boss.state)
        assertTrue(engine.hazards.none { it.ownerId == boss.bossId })
        assertEquals(hpBefore, engine.player.hp, 0f)
    }

    @Test
    fun tauntInterceptsHazardOnDamageFrame() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.state = BossState.IDLE
        val hpBefore = engine.player.hp
        engine.hazards.add(
            FightHazard(
                kind = FightHazardKind.PELLET,
                x = engine.player.x + 100f,
                y = engine.player.y - 28f,
                vx = -570f,
                vy = 0f,
                radius = 11f,
                life = 1f,
                maxLife = 1f,
                damage = 10f,
                ownerId = boss.bossId
            )
        )

        engine.taunt()
        assertNotEquals(BossState.STUNNED, boss.state)

        repeat(3) { engine.update(0.04f) }

        assertEquals(BossState.STUNNED, boss.state)
        assertEquals(hpBefore, engine.player.hp, 0f)
    }

    @Test
    fun tauntBlocksAllSameOwnerHazardsOnHitFrame() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.state = BossState.IDLE
        val hpBefore = engine.player.hp
        repeat(2) {
            engine.hazards.add(
                FightHazard(
                    kind = FightHazardKind.PELLET,
                    x = engine.player.x,
                    y = engine.player.y - 28f,
                    vx = 0f,
                    vy = 0f,
                    radius = 11f,
                    life = 1f,
                    maxLife = 1f,
                    damage = 10f,
                    delay = 0.01f,
                    ownerId = boss.bossId
                )
            )
        }

        engine.taunt()
        assertEquals(hpBefore, engine.player.hp, 0f)

        engine.update(0.04f)

        assertEquals(BossState.STUNNED, boss.state)
        assertEquals(hpBefore, engine.player.hp, 0f)
        assertTrue(engine.hazards.none { it.ownerId == boss.bossId })
    }

    @Test
    fun repeatedTauntCannotRefreshStunOrCooldown() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x + 80f
        boss.state = BossState.TELEGRAPH
        boss.action = 1
        boss.stateTimer = 0.5f

        engine.taunt()
        val cooldownAfterFirst = engine.player.tauntCd
        boss.state = BossState.TELEGRAPH
        boss.stateTimer = 1f
        engine.taunt()

        assertEquals(cooldownAfterFirst, engine.player.tauntCd, 0.001f)
        assertEquals(1f, boss.stateTimer, 0.001f)
    }

    @Test
    fun stunnedBossDoesNotMoveOrDamageDuringStun() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x
        boss.state = BossState.TELEGRAPH
        boss.action = 1
        boss.stateTimer = 0.5f
        engine.player.invuln = 0f
        val hpBefore = engine.player.hp

        engine.taunt()
        assertEquals(BossState.STUNNED, boss.state)
        val xBefore = boss.x

        engine.update(0.04f)

        assertEquals(BossState.STUNNED, boss.state)
        assertEquals(xBefore, boss.x, 0.001f)
        assertEquals(hpBefore, engine.player.hp, 0f)
        assertTrue(engine.tauntActive)
    }

    @Test
    fun stunExpiresAndBossResumesAi() {
        val engine = startBossRush(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = BossRushEngine.ARENA_HALF - 40f
        boss.state = BossState.STUNNED
        boss.stateTimer = 0.1f
        boss.cooldown = 0f
        engine.player.invuln = 99f

        repeat(3) { engine.update(0.04f) }

        assertEquals(BossState.IDLE, boss.state)
        assertEquals(0.6f, boss.cooldown, 0.001f)
    }

    @Test
    fun tauntIsDisabledInEscapeRifts() {
        val engine = BossRushEngine()
        engine.startRift(BossType.PEPPERONI)
        val boss = engine.boss!!
        boss.x = engine.player.x + 80f
        boss.state = BossState.TELEGRAPH
        boss.action = 1
        boss.stateTimer = 0.5f

        engine.taunt()

        assertNotEquals(BossState.STUNNED, boss.state)
        assertEquals(0f, engine.player.tauntCd, 0f)
        assertFalse(engine.tauntActive)
        assertFalse(engine.tauntReady)
    }

    @Test
    fun tauntBlockedDuringFinalReunionPause() {
        val engine = BossRushEngine()
        engine.startRun()
        engine.runPhase = BossRushPhase.PHASE_3
        val primary = engine.boss!!
        primary.state = BossState.TELEGRAPH
        primary.action = 1
        primary.stateTimer = 2f
        val reunion = BossFighter(
            type = BossType.PEPPERONI,
            x = BossRushEngine.ARENA_HALF - 40f,
            state = BossState.DEFEATED
        )
        reunion.defeated = true
        reunion.stateTimer = 0f
        engine.reunionBoss = reunion
        engine.reunionIndex = 3

        engine.update(0.04f)

        assertTrue(engine.finalReunionPauseActive)
        engine.taunt()

        assertNotEquals(BossState.STUNNED, primary.state)
        assertEquals(0f, engine.player.tauntCd, 0f)
        assertFalse(engine.tauntReady)
    }

    @Test
    fun tauntDoesNotCounterMeleeOutsideActualHitbox() {
        val cases = listOf(
            Triple(BossType.PEPPERONI, 2, 170f),
            Triple(BossType.DOX, 2, 170f),
            Triple(BossType.ANTI_CHEF, 3, 180f)
        )
        for ((type, action, x) in cases) {
            val engine = startBossRush(type)
            val boss = engine.boss!!
            boss.x = engine.player.x + x
            boss.state = BossState.TELEGRAPH
            boss.action = action
            boss.stateTimer = 0.5f

            engine.taunt()

            assertNotEquals(
                "$type action $action should not counter outside its hitbox",
                BossState.STUNNED,
                boss.state
            )
        }
    }

    @Test
    fun tauntCountersAntiChefChargeAcrossArena() {
        val engine = startBossRush(BossType.ANTI_CHEF)
        val boss = engine.boss!!
        boss.x = -270f
        engine.player.x = 320f
        boss.state = BossState.TELEGRAPH
        boss.action = 1
        boss.stateTimer = 0.65f

        engine.taunt()

        assertEquals(BossState.STUNNED, boss.state)
    }

    @Test
    fun tauntIgnoresRecedingShockwaveAndCountersApproachingOne() {
        val receding = startBossRush(BossType.PEPPERONI)
        val recedingBoss = receding.boss!!
        recedingBoss.state = BossState.IDLE
        receding.hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = 200f,
                y = 0f,
                vx = 350f,
                radius = 100f,
                life = 1f,
                maxLife = 1f,
                damage = 10f,
                ownerId = recedingBoss.bossId
            )
        )

        receding.taunt()

        assertNotEquals(BossState.STUNNED, recedingBoss.state)

        val approaching = startBossRush(BossType.PEPPERONI)
        val approachingBoss = approaching.boss!!
        approachingBoss.state = BossState.IDLE
        approaching.hazards.add(
            FightHazard(
                kind = FightHazardKind.SHOCKWAVE,
                x = 70f,
                y = 0f,
                vx = -350f,
                radius = 50f,
                life = 1f,
                maxLife = 1f,
                damage = 10f,
                ownerId = approachingBoss.bossId
            )
        )

        approaching.taunt()

        assertEquals(BossState.STUNNED, approachingBoss.state)
    }

    @Test
    fun stunClearsWeakWindow() {
        val engine = BossRushEngine(tauntStunDuration = 0.3f)
        engine.startRun()
        val boss = BossFighter(
            type = BossType.PEPPERONI,
            x = engine.player.x + 80f,
            state = BossState.TELEGRAPH
        )
        boss.bossId = 1
        boss.action = 1
        boss.stateTimer = 0.5f
        boss.weakTimer = 2f
        engine.boss = boss
        engine.primaryBoss = boss

        engine.taunt()

        assertEquals(BossState.STUNNED, boss.state)
        assertEquals(0f, boss.weakTimer, 0f)
    }

    @Test
    fun finalEscapeDoesNotMutateBossRushState() {
        val bossRush = BossRushEngine()
        bossRush.startRun()
        val bossBefore = bossRush.boss
        val phaseBefore = bossRush.runPhase
        val defeatedBefore = bossRush.bossesDefeated
        val hpBefore = bossRush.player.hp
        val bossCountBefore = bossRush.bosses.size
        val elapsedBefore = bossRush.elapsedTime

        val finalEscape = PizzaEscapeEngine()
        finalEscape.startFinalEscape()
        finalEscape.update(0f, 1f)

        assertTrue(finalEscape.finalEscapeActive)
        assertEquals(phaseBefore, bossRush.runPhase)
        assertEquals(defeatedBefore, bossRush.bossesDefeated)
        assertEquals(hpBefore, bossRush.player.hp, 0f)
        assertEquals(bossCountBefore, bossRush.bosses.size)
        assertEquals(bossBefore, bossRush.boss)
        assertEquals(elapsedBefore, bossRush.elapsedTime, 0f)
    }
}
