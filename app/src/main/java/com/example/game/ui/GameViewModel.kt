package com.example.game.ui

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.audio.SoundManager
import com.example.game.data.GameRepository
import com.example.game.data.GameSaveData
import com.example.game.engine.BossRushEngine
import com.example.game.engine.PizzaEscapeEngine
import com.example.game.haptics.HapticsManager
import com.example.game.model.BossType
import com.example.game.model.GameDifficulty
import com.example.game.model.GameState
import com.example.game.model.PursuerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {
    val soundManager = SoundManager(application.applicationContext)
    val hapticsManager = HapticsManager(application.applicationContext)
    val repository = GameRepository(application.applicationContext)
    private val shopRepository = ShopRepository(application.applicationContext)
    private val sfx = SfxPlayer(application.applicationContext)

    val engine = PizzaEscapeEngine()
    val bossEngine = BossRushEngine()

    private val _bossActive = MutableStateFlow(false)
    val bossActive: StateFlow<Boolean> = _bossActive.asStateFlow()

    private val _bossInEscapeRift = MutableStateFlow(false)
    val bossInEscapeRift: StateFlow<Boolean> = _bossInEscapeRift.asStateFlow()

    private val _saveData = MutableStateFlow(repository.getSaveData())
    val saveData: StateFlow<GameSaveData> = _saveData.asStateFlow()

    // Spendable toppings, bought items and claimed milestones
    private val _shop = MutableStateFlow(shopRepository.load())
    val shop: StateFlow<ShopState> = _shop.asStateFlow()

    private var lastPursuerState = PursuerState.CHASING

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    // Frame trigger state flow for recomposition
    private val _gameTick = MutableStateFlow(0L)
    val gameTick: StateFlow<Long> = _gameTick.asStateFlow()

    // Tells the UI when the screen (menu / running / paused / game over) changes
    private val _gameState = MutableStateFlow(GameState.MENU)
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private var urgentMusic = false
    private var pursuerMusicState: PursuerState? = null
    private var bossAutoPausedForBackground = false

    // Pause the game and the music when the app leaves the screen, restart the music when it returns
    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (_bossActive.value && !bossEngine.isEscapeRift && bossAutoPausedForBackground) {
                bossAutoPausedForBackground = false
                bossEngine.paused = false
            }
            soundManager.resumeMusic()
        }

        override fun onActivityStopped(activity: Activity) {
            if (_bossActive.value) {
                if (bossEngine.isEscapeRift) {
                    bossEngine.paused = true
                    soundManager.stopBgm()
                } else {
                    if (activity.isChangingConfigurations) return
                    if (!bossEngine.paused) {
                        bossEngine.paused = true
                        bossAutoPausedForBackground = true
                    }
                }
            } else if (engine.gameState == GameState.RUNNING) {
                pauseGame()
            }
            soundManager.suspendMusic()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    init {
        setupEngineCallbacks()
        setupBossCallbacks()
        startGameLoop()
        application.registerActivityLifecycleCallbacks(lifecycleCallbacks)
        soundManager.startMenuBgm()
    }

    private fun setupEngineCallbacks() {
        engine.onJumpEvent = {
            soundManager.playJump()
            hapticsManager.lightTap()
        }

        engine.onMachBoostEvent = {
            soundManager.playMachBoost()
            hapticsManager.impactHeavy()
        }

        engine.onWallSmashEvent = {
            soundManager.playWallSmash()
            hapticsManager.impactHeavy()
        }

        engine.onCollectEvent = {
            sfx.playCollect()
        }

        engine.onTauntParryEvent = {
            soundManager.playTauntParry()
            hapticsManager.impactHeavy()
        }

        engine.onBounceEvent = {
            soundManager.playBounce()
        }

        engine.onPursuerAlertEvent = {
            soundManager.playPursuerAlert()
            hapticsManager.dangerPulse()
        }

        engine.onCaughtEvent = {
            soundManager.stopBgm()
            soundManager.playCaught()
            hapticsManager.impactHeavy()
            repository.recordGameResult(
                score = engine.stats.score,
                rank = engine.stats.rank,
                escaped = false,
                toppings = engine.stats.toppingsCollected
            )
            _saveData.value = repository.getSaveData()
            shopRepository.addToppings(engine.stats.toppingsCollected)
            _shop.value = shopRepository.load()
        }

        engine.onVictoryEvent = {
            soundManager.stopBgm()
            soundManager.playVictory()
            hapticsManager.victoryFanfare()
            repository.recordGameResult(
                score = engine.stats.score,
                rank = engine.stats.rank,
                escaped = true,
                toppings = engine.stats.toppingsCollected
            )
            _saveData.value = repository.getSaveData()
            shopRepository.addToppings(engine.stats.toppingsCollected)
            _shop.value = shopRepository.load()
        }

        engine.onBossRiftAppearEvent = {
            soundManager.playBossRift()
            hapticsManager.dangerPulse()
        }

        engine.onBossRiftEvent = {
            startEscapeBossRift()
        }
    }

    private fun setupBossCallbacks() {
        bossEngine.onStageStartEvent = { type ->
            if (bossEngine.isEscapeRift) {
                soundManager.startBossBgm(type)
            } else {
                soundManager.startBossRushBgm(type)
            }
        }
        bossEngine.onBossIntroEvent = {
            soundManager.playBossIntro()
            hapticsManager.dangerPulse()
        }
        bossEngine.onBossHitEvent = {
            soundManager.playBossHit()
            hapticsManager.lightTap()
        }
        bossEngine.onPlayerHitEvent = {
            soundManager.playPlayerHurt()
            hapticsManager.impactHeavy()
        }
        bossEngine.onTelegraphEvent = {
            soundManager.playBossTelegraph()
        }
        bossEngine.onAttackEvent = {
            soundManager.playBossAttack()
        }
        bossEngine.onRageEvent = {
            soundManager.playBossRage()
            hapticsManager.impactHeavy()
        }
        bossEngine.onBossPhaseEvent = { type, phase ->
            if (!bossEngine.isEscapeRift) {
                soundManager.setBossRushPhase(type, phase)
            }
        }
        bossEngine.onBossDefeatedEvent = {
            if (!bossEngine.isEscapeRift) {
                soundManager.stopBossRushBgm(fadeOut = true)
            }
            soundManager.playBossDefeated()
            hapticsManager.victoryFanfare()
        }
        bossEngine.onVictoryEvent = {
            handleBossVictory()
        }
        bossEngine.onDefeatEvent = {
            handleBossDefeat()
        }
    }

    private fun handleBossVictory() {
        if (bossEngine.isEscapeRift) {
            engine.returnFromBossRift(
                victory = true,
                bonusScore = bossEngine.score,
                timeBonus = 15f
            )
            closeBossSession()
            _gameState.value = engine.gameState
            urgentMusic = engine.stats.timeRemaining < 20f
            pursuerMusicState = null
            refreshPursuerMusic(force = true)
            soundManager.playVictory()
            hapticsManager.victoryFanfare()
        } else {
            soundManager.stopBgm()
            closeBossSession()
            engine.startFinalEscape()
            urgentMusic = false
            pursuerMusicState = null
            soundManager.startFinalEscapeBgm()
            _gameState.value = engine.gameState
        }
    }

    private fun handleBossDefeat() {
        if (bossEngine.isEscapeRift) {
            engine.returnFromBossRift(victory = false, bonusScore = 0, timeBonus = 0f)
            closeBossSession()
            _gameState.value = engine.gameState
        } else {
            soundManager.stopBgm()
            soundManager.playCaught()
            hapticsManager.impactHeavy()
        }
    }

    private fun closeBossSession() {
        bossEngine.stopRun()
        _bossInEscapeRift.value = false
        _bossActive.value = false
    }

    private fun startEscapeBossRift() {
        if (_bossActive.value) return
        pursuerMusicState = null
        bossEngine.startRift(chooseRiftBoss())
        _bossInEscapeRift.value = true
        _bossActive.value = true
    }

    private fun chooseRiftBoss(): BossType {
        val order = BossType.values().filter { it != BossType.PURSUER }
        val index = (engine.stats.toppingsCollected / 5) + engine.difficulty.ordinal
        return order[index.coerceIn(0, order.lastIndex)]
    }

    fun startBossRush() {
        engine.gameState = GameState.MENU
        urgentMusic = false
        pursuerMusicState = null
        _bossInEscapeRift.value = false
        _bossActive.value = true
        bossEngine.startRun()
    }

    fun toggleBossPause() {
        if (!_bossActive.value) return
        bossEngine.paused = !bossEngine.paused
        if (bossEngine.paused) {
            if (bossEngine.isEscapeRift) {
                soundManager.stopBgm()
            } else {
                soundManager.pauseBossRushBgm()
            }
        } else {
            val b = bossEngine.boss
            if (b != null) {
                if (bossEngine.isEscapeRift) {
                    soundManager.startBossBgm(b.type)
                } else {
                    soundManager.resumeBossRushBgm()
                }
            }
        }
    }

    fun retryBossRush() {
        if (_bossInEscapeRift.value) return
        _bossActive.value = true
        bossEngine.startRun()
    }

    fun exitBossSession() {
        val wasRift = _bossInEscapeRift.value
        bossEngine.stopRun()
        _bossActive.value = false
        _bossInEscapeRift.value = false
        if (wasRift) {
            engine.returnFromBossRift(victory = false, bonusScore = 0, timeBonus = 0f)
            _gameState.value = engine.gameState
        } else {
            goToMenu()
        }
    }

    private fun startGameLoop() {
        viewModelScope.launch {
            var lastTime = System.nanoTime()
            while (isActive) {
                val currentTime = System.nanoTime()
                val realDt = ((currentTime - lastTime) / 1_000_000_000.0).toFloat()
                val dt = realDt.coerceIn(0.001f, 0.04f)
                lastTime = currentTime

                if (_bossActive.value) {
                    bossEngine.update(dt)
                    _gameTick.value = currentTime
                } else if (engine.gameState == GameState.RUNNING) {
                    engine.update(dt, realDt)
                    _gameTick.value = currentTime

                    // Sound when the pursuer gets stunned (parry, hot pepper or freeze item)
                    val pursuerState = engine.pursuer.state
                    if (pursuerState == PursuerState.STUNNED && lastPursuerState != PursuerState.STUNNED) {
                        sfx.playStun()
                    }
                    lastPursuerState = pursuerState

                    refreshPursuerMusic()
                }
                _gameState.value = engine.gameState

                delay(16) // ~60 FPS
            }
        }
    }

    private fun refreshPursuerMusic(force: Boolean = false) {
        if (engine.finalEscapeActive) {
            soundManager.startFinalEscapeBgm()
            return
        }
        if (_bossActive.value || engine.gameState != GameState.RUNNING) return
        val state = engine.pursuer.state
        val close = if (pursuerMusicState == PursuerState.CHASING) {
            engine.stats.pursuerDistance < 620f
        } else {
            engine.stats.pursuerDistance < 430f
        }
        val desired = when {
            state == PursuerState.STUNNED -> PursuerState.STUNNED
            state == PursuerState.ENRAGED -> PursuerState.ENRAGED
            state == PursuerState.CHASING && close -> PursuerState.CHASING
            else -> null
        }
        if (!force && desired == pursuerMusicState) return
        pursuerMusicState = desired
        if (desired != null) {
            soundManager.startPursuerBgm(desired)
        } else {
            urgentMusic = engine.stats.timeRemaining < 20f
            soundManager.startEscapeBgm(urgent = urgentMusic)
        }
    }

    fun startEscape(difficulty: GameDifficulty) {
        bossEngine.stopRun()
        _bossActive.value = false
        _bossInEscapeRift.value = false
        engine.startNewGame(difficulty)
        urgentMusic = false
        pursuerMusicState = null
        soundManager.startEscapeBgm(urgent = false)
    }

    fun restartFinalEscape() {
        engine.startFinalEscape()
        urgentMusic = false
        pursuerMusicState = null
        soundManager.startFinalEscapeBgm()
        _gameState.value = engine.gameState
    }

    fun pauseGame() {
        if (engine.gameState == GameState.RUNNING) {
            engine.gameState = GameState.PAUSED
            soundManager.stopBgm()
        }
    }

    fun resumeGame() {
        if (engine.gameState == GameState.PAUSED) {
            engine.gameState = GameState.RUNNING
            urgentMusic = engine.stats.timeRemaining < 20f
            refreshPursuerMusic(force = true)
        }
    }

    fun goToMenu() {
        if (_bossActive.value) {
            bossEngine.stopRun()
            _bossActive.value = false
            _bossInEscapeRift.value = false
        }
        pursuerMusicState = null
        engine.closeFinalEscape()
        engine.gameState = GameState.MENU
        soundManager.startMenuBgm()
    }

    fun buyItem(item: PowerUp) {
        if (shopRepository.buy(item)) {
            sfx.playBuy()
            _shop.value = shopRepository.load()
        }
    }

    fun buySkin(skin: Skin) {
        if (shopRepository.buySkin(skin)) {
            sfx.playBuy()
            _shop.value = shopRepository.load()
        }
    }

    fun equipSkin(skin: Skin) {
        shopRepository.selectSkin(skin)
        _shop.value = shopRepository.load()
    }

    // Returns true when the secret code is right (the admin skin is unlocked and equipped)
    fun unlockAdminSkin(code: String): Boolean {
        if (!code.trim().equals(ADMIN_CODE, ignoreCase = true)) return false
        if (shopRepository.unlockSkin(Skin.ZYNOX)) {
            sfx.playMilestone()
        }
        _shop.value = shopRepository.load()
        return true
    }

    fun claimMilestone(milestone: Milestone) {
        if (!milestone.isDone(_saveData.value)) return
        if (shopRepository.claim(milestone)) {
            sfx.playMilestone()
            _shop.value = shopRepository.load()
        }
    }

    fun usePowerUp(item: PowerUp) {
        if (engine.gameState != GameState.RUNNING) return
        if (!shopRepository.consume(item)) return
        _shop.value = shopRepository.load()
        sfx.playPowerUp()
        when (item) {
            PowerUp.SHIELD -> engine.player.invincibilityTimer = 5f
            PowerUp.TURBO -> engine.player.hotPepperTimer = 6f
            PowerUp.FREEZE -> {
                engine.pursuer.state = PursuerState.STUNNED
                engine.pursuer.stunTimer = 5f
            }
            PowerUp.HOURGLASS -> {
                engine.stats.timeRemaining = (engine.stats.timeRemaining - 10f).coerceAtLeast(1f)
            }
        }
    }

    fun toggleMute() {
        val newMuted = !_isMuted.value
        _isMuted.value = newMuted
        soundManager.isMuted = newMuted
        sfx.isMuted = newMuted
    }

    override fun onCleared() {
        super.onCleared()
        getApplication<Application>().unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
        soundManager.release()
        sfx.release()
    }
}
