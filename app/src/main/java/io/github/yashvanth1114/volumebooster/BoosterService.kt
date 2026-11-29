package io.github.yashvanth1114.volumebooster

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the running service reports back to the UI. */
data class EngineStatus(
    val running: Boolean = false,
    val globalActive: Boolean = false,
    val appSessions: Int = 0,
)

/**
 * Foreground service that keeps the audio effects alive while the booster is on.
 * Its lifetime follows [BoostSettings.enabled]: turning the booster off stops it.
 */
class BoosterService : Service() {

    private val engine = AudioEffectsEngine()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationJob: Job? = null
    private var receiverRegistered = false

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
            if (session <= 0) return // 0 is the global mix, which we manage ourselves
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> engine.attach(session)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> engine.detach(session)
            }
            publishStatus()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        createChannel()
        if (!startInForeground()) {
            stopSelf()
            return
        }

        engine.attach(AudioEffectsEngine.GLOBAL_SESSION)

        ContextCompat.registerReceiver(
            this,
            sessionReceiver,
            IntentFilter().apply {
                addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            },
            // Music and video apps send these broadcasts, so they must reach us from outside.
            ContextCompat.RECEIVER_EXPORTED,
        )
        receiverRegistered = true

        scope.launch {
            SettingsRepository.settings.collect { settings ->
                if (!settings.enabled) {
                    stopSelf()
                    return@collect
                }
                engine.apply(settings)
                scheduleNotificationUpdate(settings)
                // Throttle effect updates while a slider is dragged. Each new loudness gain
                // resets the effect's limiter, which clicks, and dozens of resets a second
                // are heard as crackling. Settings is a StateFlow, so changes made during
                // the pause are merged and the latest one is applied next.
                delay(EFFECT_UPDATE_INTERVAL_MS)
            }
        }
        publishStatus()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            SettingsRepository.update { it.copy(enabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(sessionReceiver) }
            receiverRegistered = false
        }
        engine.releaseAll()
        statusFlow.value = EngineStatus()
        super.onDestroy()
    }

    private fun publishStatus() {
        statusFlow.value = EngineStatus(
            running = true,
            globalActive = engine.globalActive,
            appSessions = engine.appSessionCount,
        )
    }

    private fun startInForeground(): Boolean = try {
        val notification = buildNotification(SettingsRepository.settings.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (e: Exception) {
        // E.g. the system restarted us from the background where foreground starts are blocked.
        Log.w(TAG, "Could not start in foreground: ${e.message}")
        false
    }

    /** Debounced so dragging a slider doesn't hit the system's notification rate limit. */
    private fun scheduleNotificationUpdate(settings: BoostSettings) {
        notificationJob?.cancel()
        notificationJob = scope.launch {
            delay(300)
            if (canPostNotifications()) {
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, buildNotification(settings))
            }
        }
    }

    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(settings: BoostSettings): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, BoosterService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(
                getString(R.string.notification_text, settings.boostPercent, settings.bassPercent),
            )
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.turn_off), stop)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "BoosterService"
        private const val CHANNEL_ID = "booster"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "io.github.yashvanth1114.volumebooster.STOP"

        /** Minimum time between effect updates: slow enough to avoid crackle, quick enough to feel live. */
        private const val EFFECT_UPDATE_INTERVAL_MS = 150L

        private val statusFlow = MutableStateFlow(EngineStatus())
        val status: StateFlow<EngineStatus> = statusFlow.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, BoosterService::class.java),
            )
        }
    }
}
