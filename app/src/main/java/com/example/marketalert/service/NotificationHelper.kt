package com.example.marketalert.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.marketalert.MainActivity
import com.example.marketalert.R
import com.example.marketalert.data.ShoppingItem
import com.example.marketalert.data.Store

object NotificationHelper {

    private const val TAG = "GeofenceDebug"
    const val CHANNEL_ID = "store_geofence_channel"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Store reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies you when you are near a saved store"
            }
            context.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    fun showStoreReminder(context: Context, store: Store, items: List<ShoppingItem>) {
        if (!canPostNotifications(context)) {
            Log.d(TAG, "Skipping notification for ${store.name}: POST_NOTIFICATIONS not granted")
            return
        }

        val summary = "${items.size} item(s) to buy at ${store.name}"
        val bigText = items.joinToString("\n") { "• ${it.name}" }

        val contentIntent = PendingIntent.getActivity(
            context,
            store.id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Near ${store.name}")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(store.id, notification)
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
