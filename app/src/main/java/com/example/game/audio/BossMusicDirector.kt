package com.example.game.audio

import android.content.Context
import android.media.MediaPlayer
import com.example.R
import com.example.game.model.BossType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

enum class BossMusicLayer {
    RAGE_PERCUSSION,
    RAGE_GUITAR,
    RAGE_BASS,
    TENSION_PULSE,
    SNIPER_SFX,
    ATMOSPHERE,
    GLITCH,
    DISTORTION,
    CHAOS,
    CINEMATIC,
    HEAVY_ACCENT
}

data class BossMusicLayerSpec(
    val layer: BossMusicLayer,
    val phaseVolumes: List<Float>,
    val trackRes: Int? = null
)

data class BossMusicConfig(
    val baseTrackRes: Int,
    val basePhaseVolumes: List<Float> = listOf(0.54f, 0.62f, 0.72f),
    val layers: List<BossMusicLayerSpec> = emptyList(),
    val phaseCrossfadeSeconds: Float = 0.9f,
    val defeatFadeSeconds: Float = 0.8f
)

private fun List<Float>.volumeAt(phase: Int): Float =
    getOrNull((phase - 1).coerceIn(0, 2)) ?: lastOrNull() ?: 0f

object BossMusicCatalog {
    private fun slot(layer: BossMusicLayer, phaseTwo: Float, phaseThree: Float) =
        BossMusicLayerSpec(layer, listOf(0f, phaseTwo, phaseThree))

    fun forBoss(type: BossType): BossMusicConfig = when (type) {
        BossType.PEPPERONI -> BossMusicConfig(
            baseTrackRes = R.raw.music_boss_pepperoni,
            basePhaseVolumes = listOf(0.56f, 0.65f, 0.75f),
            layers = listOf(
                slot(BossMusicLayer.RAGE_PERCUSSION, 0.22f, 0.38f),
                slot(BossMusicLayer.RAGE_GUITAR, 0.18f, 0.34f),
                slot(BossMusicLayer.RAGE_BASS, 0.14f, 0.28f)
            )
        )
        BossType.HUNTER_CHEESE -> BossMusicConfig(
            baseTrackRes = R.raw.music_boss_hunter,
            basePhaseVolumes = listOf(0.50f, 0.58f, 0.67f),
            layers = listOf(
                slot(BossMusicLayer.TENSION_PULSE, 0.20f, 0.34f),
                slot(BossMusicLayer.SNIPER_SFX, 0.16f, 0.30f),
                slot(BossMusicLayer.ATMOSPHERE, 0.18f, 0.30f)
            )
        )
        BossType.DOX -> BossMusicConfig(
            baseTrackRes = R.raw.music_boss_dox,
            basePhaseVolumes = listOf(0.52f, 0.60f, 0.70f),
            layers = listOf(
                slot(BossMusicLayer.GLITCH, 0.22f, 0.40f),
                slot(BossMusicLayer.DISTORTION, 0.18f, 0.36f),
                slot(BossMusicLayer.CHAOS, 0.16f, 0.32f)
            )
        )
        BossType.ANTI_CHEF -> BossMusicConfig(
            baseTrackRes = R.raw.music_boss_antichef,
            basePhaseVolumes = listOf(0.54f, 0.63f, 0.74f),
            layers = listOf(
                slot(BossMusicLayer.CINEMATIC, 0.22f, 0.38f),
                slot(BossMusicLayer.HEAVY_ACCENT, 0.18f, 0.34f)
            )
        )
        BossType.PURSUER -> BossMusicConfig(
            baseTrackRes = R.raw.life_bar_crisis,
            basePhaseVolumes = listOf(0.55f, 0.55f, 0.55f),
            layers = emptyList()
        )
    }
}

class BossMusicDirector(
    private val context: Context,
    private val isMuted: () -> Boolean
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var config: BossMusicConfig? = null
    private var currentType: BossType? = null
    private var basePlayer: MediaPlayer? = null
    private val layerPlayers = LinkedHashMap<BossMusicLayer, MediaPlayer>()
    private val layerLevels = LinkedHashMap<BossMusicLayer, Float>()
    private var baseLevel = 0f
    private var phase = 1
    private var paused = false
    private var suspended = false
    private var rampJob: Job? = null
    private var fadeJob: Job? = null

    fun start(type: BossType) {
        releaseNow()
        val nextConfig = BossMusicCatalog.forBoss(type)
        val nextBase = createPlayer(nextConfig.baseTrackRes) ?: return
        config = nextConfig
        currentType = type
        basePlayer = nextBase
        phase = 1
        paused = false
        suspended = false
        baseLevel = 0f
        layerLevels.clear()
        if (allowed()) startPlayer(nextBase)
        for (spec in nextConfig.layers) {
            val res = spec.trackRes ?: continue
            if (layerPlayers.containsKey(spec.layer)) continue
            val player = createPlayer(res) ?: continue
            layerPlayers[spec.layer] = player
            layerLevels[spec.layer] = 0f
            if (allowed()) startPlayer(player)
        }
        rampToPhase()
    }

    fun setPhase(type: BossType, nextPhase: Int) {
        if (currentType != type) return
        val clamped = nextPhase.coerceIn(1, 3)
        if (clamped <= phase) return
        phase = clamped
        rampToPhase()
    }

    fun pause() {
        if (paused) return
        paused = true
        rampJob?.cancel()
        pausePlayers()
    }

    fun resume() {
        if (!paused) return
        paused = false
        if (allowed()) startPlayers()
        rampToPhase()
    }

    fun suspendPlayback() {
        suspended = true
        pausePlayers()
    }

    fun resumeFromSuspend() {
        suspended = false
        if (allowed()) {
            startPlayers()
            rampToPhase()
        }
    }

    fun refreshVolumes() {
        if (config == null) return
        if (allowed()) startPlayers()
        basePlayer?.let { applyVolume(it, baseLevel) }
        for ((layer, player) in layerPlayers) {
            applyVolume(player, layerLevels[layer] ?: 0f)
        }
    }

    fun stop(fadeOut: Boolean) {
        if (!fadeOut || config == null || basePlayer == null) {
            releaseNow()
            return
        }
        rampJob?.cancel()
        fadeJob?.cancel()
        val nextConfig = config ?: return
        val startBase = baseLevel
        val startLayers = layerLevels.toMap()
        val duration = max(0.05f, nextConfig.defeatFadeSeconds)
        val startedAt = System.nanoTime()
        fadeJob = scope.launch {
            while (isActive) {
                val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000f
                val t = (elapsed / duration).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                setBaseLevel(startBase * (1f - eased))
                for ((layer, level) in startLayers) {
                    setLayerLevel(layer, level * (1f - eased))
                }
                if (t >= 1f) break
                delay(16)
            }
            releasePlayers()
            resetState()
        }
    }

    fun stopNow() {
        releaseNow()
    }

    fun release() {
        releaseNow()
        scope.cancel()
    }

    private fun rampToPhase() {
        val nextConfig = config ?: return
        val base = basePlayer ?: return
        rampJob?.cancel()
        val startBase = baseLevel
        val startLayers = layerLevels.toMap()
        val targetBase = nextConfig.basePhaseVolumes.volumeAt(phase)
        val targets = nextConfig.layers.associate { it.layer to it.phaseVolumes.volumeAt(phase) }
        val duration = max(0.05f, nextConfig.phaseCrossfadeSeconds)
        val startedAt = System.nanoTime()
        rampJob = scope.launch {
            while (isActive) {
                val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000f
                val t = (elapsed / duration).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                setBaseLevel(startBase + (targetBase - startBase) * eased)
                for ((layer, target) in targets) {
                    val from = startLayers[layer] ?: 0f
                    setLayerLevel(layer, from + (target - from) * eased)
                }
                if (t >= 1f) break
                delay(16)
            }
        }
        applyVolume(base, baseLevel)
    }

    private fun setBaseLevel(value: Float) {
        baseLevel = value.coerceIn(0f, 1f)
        basePlayer?.let { applyVolume(it, baseLevel) }
    }

    private fun setLayerLevel(layer: BossMusicLayer, value: Float) {
        layerLevels[layer] = value.coerceIn(0f, 1f)
        layerPlayers[layer]?.let { applyVolume(it, layerLevels[layer] ?: 0f) }
    }

    private fun applyVolume(player: MediaPlayer, level: Float) {
        val volume = if (isMuted()) 0f else level.coerceIn(0f, 1f)
        try {
            player.setVolume(volume, volume)
        } catch (_: Exception) {
        }
    }

    private fun allowed(): Boolean = !isMuted() && !suspended && !paused

    private fun startPlayers() {
        basePlayer?.let { startPlayer(it) }
        for (player in layerPlayers.values) startPlayer(player)
    }

    private fun startPlayer(player: MediaPlayer) {
        try {
            if (!player.isPlaying) player.start()
        } catch (_: Exception) {
        }
    }

    private fun pausePlayers() {
        basePlayer?.let { pausePlayer(it) }
        for (player in layerPlayers.values) pausePlayer(player)
    }

    private fun pausePlayer(player: MediaPlayer) {
        try {
            if (player.isPlaying) player.pause()
        } catch (_: Exception) {
        }
    }

    private fun createPlayer(resId: Int): MediaPlayer? = try {
        MediaPlayer.create(context, resId)?.also {
            it.isLooping = true
            it.setVolume(0f, 0f)
        }
    } catch (_: Exception) {
        null
    }

    private fun releasePlayers() {
        basePlayer?.let { releasePlayer(it) }
        basePlayer = null
        for (player in layerPlayers.values) releasePlayer(player)
        layerPlayers.clear()
    }

    private fun releasePlayer(player: MediaPlayer) {
        try {
            player.stop()
        } catch (_: Exception) {
        }
        try {
            player.release()
        } catch (_: Exception) {
        }
    }

    private fun releaseNow() {
        rampJob?.cancel()
        fadeJob?.cancel()
        rampJob = null
        fadeJob = null
        releasePlayers()
        resetState()
    }

    private fun resetState() {
        config = null
        currentType = null
        phase = 1
        paused = false
        suspended = false
        baseLevel = 0f
        layerLevels.clear()
    }
}
