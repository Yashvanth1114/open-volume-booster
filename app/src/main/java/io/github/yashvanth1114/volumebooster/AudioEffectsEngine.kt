package io.github.yashvanth1114.volumebooster

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log

/**
 * Owns the Android audio effects and keeps them in sync with [BoostSettings].
 *
 * Effects are attached to:
 *  - session 0 (the global output mix), which boosts all audio on most devices, and
 *  - any playback session a music/video app announces via
 *    [AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION], for devices where the
 *    global session is restricted.
 *
 * Every effect call is guarded: vendors differ widely and a failing effect must never
 * crash the booster, it should just be skipped.
 */
class AudioEffectsEngine {

    private class Chain(val sessionId: Int) {
        var loudness: LoudnessEnhancer? = null
        var bass: BassBoost? = null
        var equalizer: Equalizer? = null

        val isEmpty: Boolean get() = loudness == null && bass == null && equalizer == null

        fun release() {
            listOf(loudness, bass, equalizer).forEach { effect ->
                runCatching { effect?.release() }
            }
            loudness = null
            bass = null
            equalizer = null
        }
    }

    private val chains = LinkedHashMap<Int, Chain>()
    private var settings = BoostSettings()

    /** True when the global output mix (session 0) accepted at least one effect. */
    val globalActive: Boolean get() = chains.containsKey(GLOBAL_SESSION)

    /** Number of app playback sessions (besides the global mix) currently boosted. */
    val appSessionCount: Int get() = chains.keys.count { it != GLOBAL_SESSION }

    /** Attaches effects to [sessionId]. Returns false if the device refused all of them. */
    fun attach(sessionId: Int): Boolean {
        if (chains.containsKey(sessionId)) return true
        val chain = Chain(sessionId)
        chain.loudness = create("LoudnessEnhancer", sessionId) { LoudnessEnhancer(sessionId) }
        chain.bass = create("BassBoost", sessionId) { BassBoost(PRIORITY, sessionId) }
        chain.equalizer = create("Equalizer", sessionId) { Equalizer(PRIORITY, sessionId) }
        if (chain.isEmpty) return false
        chains[sessionId] = chain
        applyTo(chain)
        return true
    }

    fun detach(sessionId: Int) {
        chains.remove(sessionId)?.release()
    }

    fun apply(newSettings: BoostSettings) {
        settings = newSettings
        chains.values.forEach(::applyTo)
    }

    fun releaseAll() {
        chains.values.forEach(Chain::release)
        chains.clear()
    }

    private fun applyTo(chain: Chain) {
        val s = settings

        chain.loudness?.guard("loudness", chain.sessionId) {
            setTargetGain(s.boostPercent * BoostSettings.MILLIBELS_PER_PERCENT)
            enabled = s.boostPercent > 0
        }

        chain.bass?.guard("bass", chain.sessionId) {
            if (strengthSupported) setStrength((s.bassPercent * 10).toShort()) // 0..1000
            enabled = s.bassPercent > 0
        }

        chain.equalizer?.guard("equalizer", chain.sessionId) {
            if (s.eqEnabled) {
                val (min, max) = bandLevelRange.let { it[0].toInt() to it[1].toInt() }
                for (band in 0 until numberOfBands.toInt()) {
                    val level = s.eqBandLevels.getOrElse(band) { 0 }.coerceIn(min, max)
                    setBandLevel(band.toShort(), level.toShort())
                }
            }
            enabled = s.eqEnabled
        }
    }

    private fun <T : AudioEffect> create(name: String, sessionId: Int, factory: () -> T): T? =
        try {
            factory()
        } catch (e: Exception) {
            Log.w(TAG, "$name unavailable for session $sessionId: ${e.message}")
            null
        }

    private inline fun <T : AudioEffect> T.guard(name: String, sessionId: Int, block: T.() -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            // Typically another app took control of the effect, or the session ended.
            Log.w(TAG, "Could not update $name on session $sessionId: ${e.message}")
        }
    }

    companion object {
        const val GLOBAL_SESSION = 0
        private const val PRIORITY = 1000
        private const val TAG = "AudioEffectsEngine"
    }
}
