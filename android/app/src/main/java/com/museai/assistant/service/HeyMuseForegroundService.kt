package com.museai.assistant.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.museai.assistant.MainActivity
import com.museai.assistant.MuseApplication
import com.museai.assistant.voice.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Foreground Service keeping local "Hey Muse" wake-word detection active with a
 * persistent, transparent privacy notification and instant Stop button.
 */
class HeyMuseForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wakeWordEngine: WakeWordEngine

    override fun onCreate() {
        super.onCreate()
        wakeWordEngine = WakeWordEngine {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WAKE_TRIGGERED, true)
            }
            startActivity(openIntent)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            wakeWordEngine.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        // Android 14+ (targetSdk 35): microphone foreground service must
        // declare its type in the startForeground call, otherwise the
        // system throws MissingForegroundServiceTypeException and the
        // app closes. Guard so a failure never crashes the app.
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        val settings = (application as MuseApplication).memoryStore.loadSettings()
        wakeWordEngine.start(serviceScope, settings.wakeSensitivity)
        return START_STICKY
    }

    override fun onDestroy() {
        wakeWordEngine.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, HeyMuseForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, MuseApplication.CHANNEL_WAKE_WORD)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("MUSE AI is listening for \"Hey Muse\"")
            .setContentText("On-device wake word active. Tap Stop to mute immediately.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Stop Mic", stopPending)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.museai.assistant.ACTION_STOP_WAKE"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"

        fun start(context: Context) {
            // Never crash the caller (mic flow resumes wake word from a
            // speech callback, possibly while backgrounded, where
            // startForegroundService can throw on Android 12+).
            runCatching {
                val intent = Intent(context, HeyMuseForegroundService::class.java)
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, HeyMuseForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }
}
