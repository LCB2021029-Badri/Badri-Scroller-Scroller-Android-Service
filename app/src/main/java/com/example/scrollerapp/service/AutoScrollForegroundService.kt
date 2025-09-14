package com.example.scrollerapp.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.example.scrollerapp.R

class AutoScrollForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "AutoScrollChannel"
        private const val CHANNEL_NAME = "Auto Scroll Service"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_TOGGLE = "com.example.scrollerapp.action.TOGGLE"
        const val ACTION_SET_INTERVAL = "com.example.scrollerapp.action.SET_INTERVAL"
    }

    private var isRunning = false
    private var intervalMs: Long = 30_000L // default 30 seconds

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let {
            when (it.action) {
                ACTION_TOGGLE -> toggleScrolling()
                ACTION_SET_INTERVAL -> handleRemoteInput(it)
            }
        }
        return START_STICKY
    }

    private fun handleRemoteInput(intent: Intent) {
        val remoteInput = RemoteInput.getResultsFromIntent(intent)
        val input = remoteInput?.getCharSequence("remote_input_interval")?.toString()
        val seconds = input?.toLongOrNull()
        if (seconds != null && seconds >= 1L) {
            intervalMs = seconds * 1000L // convert to ms
            if (isRunning) {
                AutoScrollAccessibilityService.instance?.startScrolling(intervalMs)
            }
            // Update notification
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        AutoScrollAccessibilityService.instance?.stopScrolling()
        super.onDestroy()
    }

    private fun toggleScrolling() {
        if (isRunning) {
            AutoScrollAccessibilityService.instance?.stopScrolling()
            isRunning = false
        } else {
            AutoScrollAccessibilityService.instance?.startScrolling(intervalMs)
            isRunning = true
        }
        // Update notification to reflect state
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chan = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notification channel for auto-scroll foreground service"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(chan)
        }
    }

    private fun buildNotification(): Notification {
        // Toggle PendingIntent
        val toggleIntent = Intent(this, AutoScrollForegroundService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePending = PendingIntent.getService(
            this,
            10,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )

        // RemoteInput for interval (seconds)
        val remoteInput = RemoteInput.Builder("remote_input_interval")
            .setLabel("Interval in seconds")
            .setAllowFreeFormInput(true)
            .build()

        val intervalIntent = Intent(this, AutoScrollForegroundService::class.java).apply {
            action = ACTION_SET_INTERVAL
        }
        val intervalPending = PendingIntent.getService(
            this,
            11,
            intervalIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        )

        val intervalAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_edit,
            "Set Interval",
            intervalPending
        ).addRemoteInput(remoteInput).build()

        val text = if (isRunning) "Running — interval ${intervalMs / 1000} sec" else "Stopped"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Auto Scroll")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .addAction(intervalAction)
            .addAction(
                android.R.drawable.ic_media_play,
                if (isRunning) "Stop" else "Start",
                togglePending
            )
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
