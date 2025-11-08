package com.example.mywatertracker

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager

class MainActivity : AppCompatActivity() {

    private val TAG = "MainActivity"
    private var btnDrinkWater: Button? = null
    private var tvWaterLevel: TextView? = null
    private var progressBar: ProgressBar? = null
    companion object {
        const val ACTION_WATER_LEVEL_UPDATE = "com.example.mywatertracker.WATER_LEVEL_UPDATE"
        const val EXTRA_WATER_LEVEL = "water_level"
    }

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            Log.d(TAG, "Permission result: $isGranted")
            if (isGranted) {
                startWaterService()
            }
        }

    private val waterLevelReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val waterLevel = intent?.getFloatExtra(EXTRA_WATER_LEVEL, 2500f) ?: 2500f
            updateWaterLevelDisplay(waterLevel)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate: Starting")
        
        try {
            setContentView(R.layout.activity_main)
            Log.d(TAG, "onCreate: Layout set")
            

            btnDrinkWater = findViewById(R.id.btnDrinkWater)
            tvWaterLevel = findViewById(R.id.tvWaterLevel)
            progressBar = findViewById(R.id.progressBar)
            
            Log.d(TAG, "onCreate: Views initialized")
            

            updateWaterLevelDisplay(2500f)
            
            btnDrinkWater?.setOnClickListener {
                Log.d(TAG, "Button clicked")
                val intent = Intent(this, WaterTrackerService::class.java)
                intent.putExtra(WaterTrackerService.EXTRA_ADD_WATER, 250f)
                try {
                    ContextCompat.startForegroundService(this, intent)
                    Log.d(TAG, "Service start command sent")
                    

                    val currentLevel = getCurrentWaterLevel()
                    updateWaterLevelDisplay(currentLevel + 250f)
                } catch (e: Exception) {
                    Log.e(TAG, "Error starting service: ${e.message}", e)
                }
            }
            

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    Log.d(TAG, "Notification permission already granted, starting service")
                    startWaterService()
                } else {
                    Log.d(TAG, "Requesting notification permission")
                    requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                Log.d(TAG, "Android < 13, starting service directly")
                startWaterService()
            }
            
            Log.d(TAG, "onCreate: Completed successfully")
        } catch (e: Exception) {
            Log.e(TAG, "onCreate: FATAL ERROR", e)
            e.printStackTrace()
        }
    }

    override fun onResume() {
        super.onResume()

        LocalBroadcastManager.getInstance(this)
            .registerReceiver(waterLevelReceiver, IntentFilter(ACTION_WATER_LEVEL_UPDATE))
        

        val intent = Intent(this, WaterTrackerService::class.java)
        intent.action = WaterTrackerService.ACTION_GET_WATER_LEVEL
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting water level", e)
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(waterLevelReceiver)
        } catch (e: Exception) {

        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    private fun updateWaterLevelDisplay(waterLevel: Float) {
        tvWaterLevel?.text = String.format("%.1f ml", waterLevel)
        progressBar?.progress = waterLevel.toInt().coerceIn(0, 2500)
    }

    private fun getCurrentWaterLevel(): Float {
        val text = tvWaterLevel?.text?.toString() ?: "2500.0 ml"
        return text.replace(" ml", "").toFloatOrNull() ?: 2500f
    }

    private fun startWaterService() {
        try {
            val intent = Intent(this, WaterTrackerService::class.java)
            Log.d(TAG, "Attempting to start WaterTrackerService")
            ContextCompat.startForegroundService(this, intent)
            Log.d(TAG, "WaterTrackerService start command sent")
        } catch (e: IllegalStateException) {
            Log.e(TAG, "IllegalStateException starting service: ${e.message}", e)
            try {
                val intent = Intent(this, WaterTrackerService::class.java)
                startService(intent)
                Log.d(TAG, "Started service using startService()")
            } catch (e2: Exception) {
                Log.e(TAG, "Error starting service: ${e2.message}", e2)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting service: ${e.message}", e)
            e.printStackTrace()
        }
    }
}
