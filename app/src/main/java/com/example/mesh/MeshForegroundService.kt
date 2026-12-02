package com.example.mesh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground Service keeping Wi-Fi Direct / LAN NSD discovery, TCP packet server,
 * and multi-hop relay routing active while the user switches apps or locks the screen.
 */
class MeshForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "mesh_connect_radio_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.mesh.ACTION_START"
        const val ACTION_UPDATE = "com.example.mesh.ACTION_UPDATE"
        const val ACTION_STOP = "com.example.mesh.ACTION_STOP"
        const val EXTRA_MESH_ID = "extra_mesh_id"
        const val EXTRA_STATUS = "extra_status"

        fun startOrUpdate(context: Context, meshId: String, statusText: String) {
            val intent = Intent(context, MeshForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MESH_ID, meshId)
                putExtra(EXTRA_STATUS, statusText)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MeshForegroundService::class.java))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val meshId = intent?.getStringExtra(EXTRA_MESH_ID) ?: "MESH-NODE"
        val status = intent?.getStringExtra(EXTRA_STATUS) ?: "Listening for nearby mesh peers"
        val notification = buildNotification(meshId, status)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.fgs_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(meshId: String, status: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MeshForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Mesh Connect • $meshId")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Radio", stopIntent)
            .build()
    }
}
