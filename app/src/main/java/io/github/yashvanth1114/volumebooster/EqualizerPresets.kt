package io.github.yashvanth1114.volumebooster

import android.media.audiofx.Equalizer
import kotlin.math.ln

/** What the device equalizer offers. Band count and ranges differ between phones. */
data class EqualizerInfo(
    val centerFrequenciesHz: List<Int>,
    val minLevelMb: Int,
    val maxLevelMb: Int,
) {
    val bandCount: Int get() = centerFrequenciesHz.size

    companion object {
        /** Typical 5-band layout, used when the device equalizer can't be queried. */
        val FALLBACK = EqualizerInfo(listOf(60, 230, 910, 3600, 14000), -1500, 1500)

        /** Briefly opens an equalizer on the output mix to read its band layout. */
        fun query(): EqualizerInfo = try {
            val eq = Equalizer(0, 0)
            try {
                val range = eq.bandLevelRange
                EqualizerInfo(
                    centerFrequenciesHz = (0 until eq.numberOfBands).map { band ->
                        eq.getCenterFreq(band.toShort()) / 1000 // milliHertz -> Hz
                    },
                    minLevelMb = range[0].toInt(),
                    maxLevelMb = range[1].toInt(),
                )
            } finally {
                eq.release()
            }
        } catch (e: Exception) {
            FALLBACK
        }
    }
}

/**
 * Built-in presets, defined as gain curves over frequency rather than per-band values,
 * so they map cleanly onto however many bands the device equalizer has.
 */
object EqualizerPresets {
    const val FLAT = "Flat"
    const val CUSTOM = "Custom"

    private val referenceHz = listOf(60.0, 230.0, 910.0, 3600.0, 14000.0)

    /**
     * Gain in dB at each [referenceHz] point. Strong enough to hear clearly on phone
     * speakers and earbuds; the engine keeps them from clipping (see AudioEffectsEngine).
     */
    private val curves: Map<String, List<Double>> = linkedMapOf(
        FLAT to listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        "Bass" to listOf(10.0, 6.0, 0.0, 0.0, 0.0),
        "Rock" to listOf(8.0, 5.0, -2.0, 5.0, 8.0),
        "Pop" to listOf(-2.0, 4.0, 7.0, 4.0, -2.0),
        "Vocal" to listOf(-4.0, -2.0, 6.0, 7.0, 2.0),
        "Classical" to listOf(7.0, 4.0, -2.0, 4.0, 7.0),
        "Treble" to listOf(0.0, 0.0, 0.0, 6.0, 10.0),
    )

    val names: List<String> = curves.keys.toList()

    /** Band levels in millibels for [preset] on a device described by [info]. */
    fun levelsFor(preset: String, info: EqualizerInfo): List<Int> {
        val curve = curves[preset] ?: curves.getValue(FLAT)
        return info.centerFrequenciesHz.map { hz ->
            val db = interpolate(curve, hz.toDouble())
            (db * 100).toInt().coerceIn(info.minLevelMb, info.maxLevelMb)
        }
    }

    /** Linear interpolation of the curve on a log-frequency axis. */
    private fun interpolate(curve: List<Double>, hz: Double): Double {
        if (hz <= referenceHz.first()) return curve.first()
        if (hz >= referenceHz.last()) return curve.last()
        val i = referenceHz.indexOfLast { it <= hz }
        val x0 = ln(referenceHz[i])
        val x1 = ln(referenceHz[i + 1])
        val t = (ln(hz) - x0) / (x1 - x0)
        return curve[i] + t * (curve[i + 1] - curve[i])
    }
}
