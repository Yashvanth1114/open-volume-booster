package io.github.yashvanth1114.volumebooster.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.yashvanth1114.volumebooster.BoostSettings
import io.github.yashvanth1114.volumebooster.BoosterService
import io.github.yashvanth1114.volumebooster.EngineStatus
import io.github.yashvanth1114.volumebooster.EqualizerInfo
import io.github.yashvanth1114.volumebooster.EqualizerPresets
import io.github.yashvanth1114.volumebooster.R
import io.github.yashvanth1114.volumebooster.SettingsRepository
import io.github.yashvanth1114.volumebooster.rememberMediaVolume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val QuickBoosts = listOf(0, 50, 100, 150, 200)

@Composable
fun BoosterScreen(onToggle: (Boolean) -> Unit) {
    val settings by SettingsRepository.settings.collectAsStateWithLifecycle()
    val status by BoosterService.status.collectAsStateWithLifecycle()
    val eqInfo by produceState(EqualizerInfo.FALLBACK) {
        value = withContext(Dispatchers.Default) { EqualizerInfo.query() }
    }

    // Keep stored band levels matching the selected preset on this device (its band count,
    // and the preset's current curve if an update changed it).
    LaunchedEffect(eqInfo, settings.eqPreset) {
        val s = SettingsRepository.settings.value
        if (s.eqPreset == EqualizerPresets.CUSTOM) return@LaunchedEffect
        val expected = EqualizerPresets.levelsFor(s.eqPreset, eqInfo)
        if (s.eqBandLevels != expected) {
            SettingsRepository.update { it.copy(eqBandLevels = expected) }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(settings.enabled, status)

            BoostDial(
                boostPercent = settings.boostPercent,
                maxPercent = BoostSettings.MAX_BOOST_PERCENT,
                active = settings.enabled,
                modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(0.8f),
            )

            PowerButton(enabled = settings.enabled, onToggle = onToggle)

            BoostCard(settings.boostPercent)
            VolumeCard()
            BassCard(settings.bassPercent)
            EqualizerCard(settings, eqInfo)

            if (settings.enabled && status.running && !status.globalActive) {
                InfoCard(stringResource(R.string.global_unavailable_hint))
            }
            InfoCard(stringResource(R.string.hearing_warning))
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Header(enabled: Boolean, status: EngineStatus) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        val statusText = when {
            !enabled -> stringResource(R.string.status_off)
            !status.running -> stringResource(R.string.status_starting)
            status.globalActive -> stringResource(R.string.status_global)
            status.appSessions > 0 -> pluralStringResource(
                R.plurals.status_apps,
                status.appSessions,
                status.appSessions,
            )
            else -> stringResource(R.string.status_waiting)
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) BoostTeal else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PowerButton(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(50)
    val modifier = Modifier
        .fillMaxWidth(0.7f)
        .height(56.dp)
    if (enabled) {
        OutlinedButton(onClick = { onToggle(false) }, modifier = modifier, shape = shape) {
            Text(stringResource(R.string.turn_off), style = MaterialTheme.typography.titleMedium)
        }
    } else {
        Button(
            onClick = { onToggle(true) },
            modifier = modifier,
            shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = BoostOrange),
        ) {
            Text(stringResource(R.string.turn_on), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun BoostCard(boostPercent: Int) {
    SectionCard(title = stringResource(R.string.boost_title), value = "+$boostPercent%") {
        Slider(
            value = boostPercent.toFloat(),
            onValueChange = { v ->
                SettingsRepository.update { it.copy(boostPercent = v.roundToInt()) }
            },
            valueRange = 0f..BoostSettings.MAX_BOOST_PERCENT.toFloat(),
            colors = sliderColors(BoostOrange),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QuickBoosts.forEach { level ->
                QuickBoostPill(
                    text = "$level%",
                    selected = boostPercent == level,
                    onClick = { SettingsRepository.update { it.copy(boostPercent = level) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun VolumeCard() {
    val volume = rememberMediaVolume()
    val percent = if (volume.max > 0) volume.current * 100 / volume.max else 0
    SectionCard(title = stringResource(R.string.volume_title), value = "$percent%") {
        Slider(
            value = volume.current.toFloat(),
            onValueChange = { volume.set(it.roundToInt()) },
            valueRange = 0f..volume.max.toFloat().coerceAtLeast(1f),
            steps = (volume.max - 1).coerceAtLeast(0),
            colors = sliderColors(BoostTeal),
        )
    }
}

@Composable
private fun BassCard(bassPercent: Int) {
    SectionCard(title = stringResource(R.string.bass_title), value = "$bassPercent%") {
        Slider(
            value = bassPercent.toFloat(),
            onValueChange = { v ->
                SettingsRepository.update { it.copy(bassPercent = v.roundToInt()) }
            },
            valueRange = 0f..100f,
            colors = sliderColors(BoostPink),
        )
    }
}

@Composable
private fun EqualizerCard(settings: BoostSettings, info: EqualizerInfo) {
    val levels = if (settings.eqBandLevels.size == info.bandCount) {
        settings.eqBandLevels
    } else {
        EqualizerPresets.levelsFor(settings.eqPreset, info)
    }

    SectionCard(
        title = stringResource(R.string.equalizer_title),
        trailing = {
            Switch(
                checked = settings.eqEnabled,
                onCheckedChange = { on -> SettingsRepository.update { it.copy(eqEnabled = on) } },
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (EqualizerPresets.names + EqualizerPresets.CUSTOM).forEach { name ->
                FilterChip(
                    selected = settings.eqPreset == name,
                    enabled = settings.eqEnabled,
                    onClick = {
                        if (name != EqualizerPresets.CUSTOM) {
                            SettingsRepository.update {
                                it.copy(
                                    eqPreset = name,
                                    eqBandLevels = EqualizerPresets.levelsFor(name, info),
                                )
                            }
                        }
                    },
                    label = { Text(presetLabel(name)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BoostTeal.copy(alpha = 0.18f),
                        selectedLabelColor = BoostTeal,
                    ),
                )
            }
        }

        levels.forEachIndexed { band, level ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatFrequency(info.centerFrequenciesHz[band]),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 64.dp),
                )
                Slider(
                    value = level.toFloat(),
                    onValueChange = { v ->
                        val newLevels = levels.toMutableList().also { it[band] = v.roundToInt() }
                        SettingsRepository.update {
                            it.copy(eqPreset = EqualizerPresets.CUSTOM, eqBandLevels = newLevels)
                        }
                    },
                    valueRange = info.minLevelMb.toFloat()..info.maxLevelMb.toFloat(),
                    enabled = settings.eqEnabled,
                    colors = sliderColors(BoostTeal),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatDb(level),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 52.dp).padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (value != null) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun QuickBoostPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(50),
        color = if (selected) BoostOrange else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun sliderColors(color: Color) = SliderDefaults.colors(
    thumbColor = color,
    activeTrackColor = color,
    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
    disabledActiveTickColor = Color.Transparent,
    disabledInactiveTickColor = Color.Transparent,
)

@Composable
private fun presetLabel(name: String): String = when (name) {
    EqualizerPresets.FLAT -> stringResource(R.string.preset_flat)
    "Bass" -> stringResource(R.string.preset_bass)
    "Rock" -> stringResource(R.string.preset_rock)
    "Pop" -> stringResource(R.string.preset_pop)
    "Vocal" -> stringResource(R.string.preset_vocal)
    "Classical" -> stringResource(R.string.preset_classical)
    "Treble" -> stringResource(R.string.preset_treble)
    EqualizerPresets.CUSTOM -> stringResource(R.string.preset_custom)
    else -> name
}

private fun formatFrequency(hz: Int): String =
    if (hz >= 1000) {
        String.format(Locale.US, "%.1f kHz", hz / 1000f).replace(".0 ", " ")
    } else {
        "$hz Hz"
    }

private fun formatDb(millibels: Int): String =
    String.format(Locale.US, "%+.1f dB", millibels / 100f)
