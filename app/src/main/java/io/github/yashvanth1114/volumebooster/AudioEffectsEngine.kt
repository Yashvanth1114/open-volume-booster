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

        // The equalizer's band layout on this session, read once when it's created.
        var eqBandCount = 0
        var eqMinMb = 0
        var eqMaxMb = 0

        // Values last sent to each effect, so unchanged parameters aren't sent again.
        // Re-sending every EQ band whenever the boost slider moves can cause clicks.
        var sentGainMb: Int? = null
        var sentLoudnessOn: Boolean? = null
        var sentBassStrength: Short? = null
        var sentBassOn: Boolean? = null
        var sentEqLevels: List<Int>? = null
        var sentEqOn: Boolean? = null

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
        chain.equalizer?.guard("equalizer", sessionId) {
            val range = bandLevelRange
            chain.eqMinMb = range[0].toInt()
            chain.eqMaxMb = range[1].toInt()
            chain.eqBandCount = numberOfBands.toInt()
        }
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

        // Headroom: the equalizer only ever cuts. The curve is shifted down so its highest
        // band sits at 0 dB, and that lift is added to the loudness enhancer instead, whose
        // limiter stops peaks from clipping. Raising EQ bands on top of the boosted signal
        // would push it past full scale, which is heard as crackling. Without a loudness
        // enhancer there's nothing to make up the level, so the curve is used as-is.
        val eqActive = s.eqEnabled && chain.equalizer != null && chain.eqBandCount > 0
        val wanted = if (eqActive) {
            List(chain.eqBandCount) { band ->
                s.eqBandLevels.getOrElse(band) { 0 }.coerceIn(chain.eqMinMb, chain.eqMaxMb)
            }
        } else {
            emptyList()
        }
        val makeupMb = if (chain.loudness != null) (wanted.maxOrNull() ?: 0).coerceAtLeast(0) else 0
        val eqLevels = wanted.map { (it - makeupMb).coerceAtLeast(chain.eqMinMb) }

        chain.loudness?.guard("loudness", chain.sessionId) {
            val gain = BoostSettings.boostMillibels(s.boostPercent) + makeupMb
            if (chain.sentGainMb != gain) {
                setTargetGain(gain)
                chain.sentGainMb = gain
            }
            val on = gain > 0
            if (chain.sentLoudnessOn != on) {
                enabled = on
                chain.sentLoudnessOn = on
            }
        }

        chain.bass?.guard("bass", chain.sessionId) {
            val strength = (s.bassPercent * 10).toShort() // 0..1000
            if (strengthSupported && chain.sentBassStrength != strength) {
                setStrength(strength)
                chain.sentBassStrength = strength
            }
            val on = s.bassPercent > 0
            if (chain.sentBassOn != on) {
                enabled = on
                chain.sentBassOn = on
            }
        }

        chain.equalizer?.guard("equalizer", chain.sessionId) {
            if (eqActive && chain.sentEqLevels != eqLevels) {
                eqLevels.forEachIndexed { band, level ->
                    if (chain.sentEqLevels?.getOrNull(band) != level) {
                        setBandLevel(band.toShort(), level.toShort())
                    }
                }
                chain.sentEqLevels = eqLevels
            }
            if (chain.sentEqOn != eqActive) {
                enabled = eqActive
                chain.sentEqOn = eqActive
            }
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
