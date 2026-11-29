package io.github.yashvanth1114.volumebooster

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** The system media (music) volume, kept in sync with hardware volume-key presses. */
class MediaVolume(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)

    val max: Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    var current by mutableIntStateOf(read())
        private set

    fun set(value: Int) {
        val v = value.coerceIn(0, max)
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
        current = read()
    }

    fun refresh() {
        current = read()
    }

    private fun read(): Int = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
}

@Composable
fun rememberMediaVolume(): MediaVolume {
    val context = LocalContext.current
    val volume = remember { MediaVolume(context) }
    DisposableEffect(context) {
        // Volume changes are written to system settings, so observing them catches
        // volume-key presses and changes made by other apps.
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = volume.refresh()
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return volume
}
