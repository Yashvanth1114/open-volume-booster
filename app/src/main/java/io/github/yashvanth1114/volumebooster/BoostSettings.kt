package io.github.yashvanth1114.volumebooster

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Everything the user can change. Persisted so the booster comes back the way it was left. */
data class BoostSettings(
    /** True while the booster service should be running. */
    val enabled: Boolean = false,
    /** Extra loudness on top of the system volume, 0..[MAX_BOOST_PERCENT]. */
    val boostPercent: Int = 0,
    /** Bass boost strength, 0..100. */
    val bassPercent: Int = 0,
    val eqEnabled: Boolean = false,
    val eqPreset: String = EqualizerPresets.FLAT,
    /** Equalizer band levels in millibels, one per device band. Empty = all flat. */
    val eqBandLevels: List<Int> = emptyList(),
) {
    companion object {
        const val MAX_BOOST_PERCENT = 200

        /** Loudness gain at [MAX_BOOST_PERCENT]: +20 dB. */
        const val MAX_BOOST_MILLIBELS = 2000

        /**
         * Loudness gain in millibels for [percent] boost, on a square-root curve so the
         * slider is responsive early on: 10% = +4.5 dB, 50% = +10 dB, 100% = +14 dB,
         * 200% = +20 dB. (A straight line left the first quarter of the slider barely
         * audible, since a few dB is hard to hear.)
         */
        fun boostMillibels(percent: Int): Int {
            val fraction = percent.coerceIn(0, MAX_BOOST_PERCENT) / MAX_BOOST_PERCENT.toDouble()
            return (MAX_BOOST_MILLIBELS * sqrt(fraction)).roundToInt()
        }
    }
}

/** Single source of truth for [BoostSettings], shared by the UI and [BoosterService]. */
object SettingsRepository {
    private const val PREFS = "booster_settings"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_BOOST = "boost_percent"
    private const val KEY_BASS = "bass_percent"
    private const val KEY_EQ_ENABLED = "eq_enabled"
    private const val KEY_EQ_PRESET = "eq_preset"
    private const val KEY_EQ_BANDS = "eq_bands"

    private lateinit var prefs: SharedPreferences
    private val state = MutableStateFlow(BoostSettings())
    val settings: StateFlow<BoostSettings> = state.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        state.value = BoostSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            boostPercent = prefs.getInt(KEY_BOOST, 0).coerceIn(0, BoostSettings.MAX_BOOST_PERCENT),
            bassPercent = prefs.getInt(KEY_BASS, 0).coerceIn(0, 100),
            eqEnabled = prefs.getBoolean(KEY_EQ_ENABLED, false),
            eqPreset = prefs.getString(KEY_EQ_PRESET, null) ?: EqualizerPresets.FLAT,
            eqBandLevels = prefs.getString(KEY_EQ_BANDS, null)
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?: emptyList(),
        )
    }

    fun update(transform: (BoostSettings) -> BoostSettings) {
        state.update(transform)
        val s = state.value
        prefs.edit {
            putBoolean(KEY_ENABLED, s.enabled)
            putInt(KEY_BOOST, s.boostPercent)
            putInt(KEY_BASS, s.bassPercent)
            putBoolean(KEY_EQ_ENABLED, s.eqEnabled)
            putString(KEY_EQ_PRESET, s.eqPreset)
            putString(KEY_EQ_BANDS, s.eqBandLevels.joinToString(","))
        }
    }
}
