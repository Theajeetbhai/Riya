package com.museai.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.museai.assistant.data.memory.EncryptedMemoryStore

class MuseApplication : Application() {
    lateinit var memoryStore: EncryptedMemoryStore
        private set

    override fun onCreate() {
        super.onCreate()
        memoryStore = EncryptedMemoryStore(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_WAKE_WORD,
                getString(R.string.fg_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fg_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_WAKE_WORD = "muse_wake_word_channel"
    }
}
