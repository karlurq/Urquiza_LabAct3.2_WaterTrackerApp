package com.example.mywatertracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager

class WaterTrackerService : Service() {

    companion object {
        private const val TAG = "WaterTrackerService"
        const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "water_tracker_channel"
        const val EXTRA_ADD_WATER = "extra_add_water"
        const val ACTION_GET_WATER_LEVEL = "com.example.mywatertracker.GET_WATER_LEVEL"
        const val ACTION_WATER_LEVEL_UPDATE = "com.example.mywatertracker.WATER_LEVEL_UPDATE"
        const val EXTRA_WATER_LEVEL = "water_level"
        
        private const val INITIAL_WATER_LEVEL = 2500f
        private const val WATER_DECREASE_AMOUNT = 0.144f
        private const val DECREASE_INTERVAL_MS = 5000L
    }

    private var waterLevel: Float = INITIAL_WATER_LEVEL
    private var handler: Handler? = null
    private var decreaseWaterRunnable: Runnable? = null
    private var isForegroundStarted = false

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate: Service created")
        
        try {
            handler = Handler(Looper.getMainLooper())
            Log.d(TAG, "onCreate: Handler created")
        } catch (e: Exception) {
            Log.e(TAG, "onCreate: Error creating handler", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand: Called with startId=$startId")
        

        if (!isForegroundStarted) {
            try {
                Log.d(TAG, "onStartCommand: Starting foreground service")
                createNotificationChannel()
                
                val notification = createNotification()
                if (notification != null) {
                    startForeground(NOTIFICATION_ID, notification)
                    isForegroundStarted = true
                    Log.d(TAG, "onStartCommand: Foreground service started successfully")
                    

                    if (decreaseWaterRunnable == null) {
                        startWaterDecrease()
                    }
                } else {
                    Log.e(TAG, "onStartCommand: Failed to create notification")
                    stopSelf()
                    return START_NOT_STICKY
                }
            } catch (e: Exception) {
                Log.e(TAG, "onStartCommand: Error starting foreground service", e)
                e.printStackTrace()
                try {
                    stopSelf()
                } catch (stopEx: Exception) {
                    Log.e(TAG, "onStartCommand: Error stopping service", stopEx)
                }
                return START_NOT_STICKY
            }
        }
        

        try {
            intent?.let {
                when (it.action) {
                    ACTION_GET_WATER_LEVEL -> {

                        broadcastWaterLevel()
                    }
                    else -> {

                        val addWater = it.getFloatExtra(EXTRA_ADD_WATER, 0f)
                        if (addWater > 0) {
                            waterLevel += addWater
                            Log.d(TAG, "onStartCommand: Water added: $addWater ml, new level: $waterLevel ml")
                            updateNotification()
                            broadcastWaterLevel()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "onStartCommand: Error handling intent", e)
        }
        
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val notificationManager = getSystemService(NotificationManager::class.java)
                if (notificationManager == null) {
                    Log.e(TAG, "createNotificationChannel: NotificationManager is null")
                    return
                }
                
                if (notificationManager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Water Tracker",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Tracks your water balance"
                        setShowBadge(false)
                    }
                    notificationManager.createNotificationChannel(channel)
                    Log.d(TAG, "createNotificationChannel: Channel created")
                } else {
                    Log.d(TAG, "createNotificationChannel: Channel already exists")
                }
            } catch (e: Exception) {
                Log.e(TAG, "createNotificationChannel: Error", e)
                e.printStackTrace()
            }
        } else {
            Log.d(TAG, "createNotificationChannel: Android version < O, skipping channel creation")
        }
    }

    private fun createNotification(): Notification? {
        return try {
            Log.d(TAG, "createNotification: Creating notification")
            

            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            

            val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                pendingIntentFlags
            )
            Log.d(TAG, "createNotification: PendingIntent created")

            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Water Tracker")
                .setContentText(formatWaterLevelText())
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(false)
                .build()
            
            Log.d(TAG, "createNotification: Notification built successfully")
            notification
        } catch (e: Exception) {
            Log.e(TAG, "createNotification: Error creating notification", e)
            e.printStackTrace()

            try {
                NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle("Water Tracker")
                    .setContentText("Running")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setOngoing(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .build()
            } catch (e2: Exception) {
                Log.e(TAG, "createNotification: Error creating fallback notification", e2)
                null
            }
        }
    }

    private fun updateNotification() {
        try {
            if (!isForegroundStarted) {
                Log.w(TAG, "updateNotification: Service not in foreground, skipping update")
                return
            }
            
            val notification = createNotification()
            if (notification != null) {
                val notificationManager = getSystemService(NotificationManager::class.java)
                if (notificationManager != null) {
                    notificationManager.notify(NOTIFICATION_ID, notification)
                    Log.d(TAG, "updateNotification: Notification updated")
                } else {
                    Log.e(TAG, "updateNotification: NotificationManager is null")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "updateNotification: Error", e)
        }
    }

    private fun formatWaterLevelText(): String {
        return try {
            String.format("Water Level: %.1f ml", waterLevel)
        } catch (e: Exception) {
            Log.e(TAG, "formatWaterLevelText: Error", e)
            "Water Level: $waterLevel ml"
        }
    }

    private fun startWaterDecrease() {
        try {
            val h = handler
            if (h == null) {
                Log.e(TAG, "startWaterDecrease: Handler is null")
                return
            }
            
            Log.d(TAG, "startWaterDecrease: Starting water decrease timer")
            
            decreaseWaterRunnable = object : Runnable {
                override fun run() {
                    try {
                        waterLevel -= WATER_DECREASE_AMOUNT
                        if (waterLevel < 0) {
                            waterLevel = 0f
                        }
                        updateNotification()
                        broadcastWaterLevel() // Broadcast update to activity
                        
                        // Schedule next update
                        val currentHandler = handler
                        if (currentHandler != null && decreaseWaterRunnable != null) {
                            currentHandler.postDelayed(this, DECREASE_INTERVAL_MS)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "startWaterDecrease: Error in runnable", e)
                    }
                }
            }
            
            decreaseWaterRunnable?.let {
                h.postDelayed(it, DECREASE_INTERVAL_MS)
            }
        } catch (e: Exception) {
            Log.e(TAG, "startWaterDecrease: Error", e)
        }
    }

    private fun broadcastWaterLevel() {
        try {
            val intent = Intent(ACTION_WATER_LEVEL_UPDATE)
            intent.putExtra(EXTRA_WATER_LEVEL, waterLevel)
            LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
            Log.d(TAG, "broadcastWaterLevel: Broadcast sent with level: $waterLevel")
        } catch (e: Exception) {
            Log.e(TAG, "broadcastWaterLevel: Error", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy: Service destroyed")
        
        try {

            decreaseWaterRunnable?.let {
                handler?.removeCallbacks(it)
            }
        } catch (e: Exception) {
            Log.e(TAG, "onDestroy: Error cleaning up", e)
        }
        
        decreaseWaterRunnable = null
        handler = null
        isForegroundStarted = false
    }
}

