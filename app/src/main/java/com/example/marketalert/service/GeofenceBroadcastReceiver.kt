package com.example.marketalert.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.marketalert.data.MarketAlertDatabase
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Broadcast received")

        val event = GeofencingEvent.fromIntent(intent)
        if (event == null) {
            Log.d(TAG, "GeofencingEvent is null")
            return
        }
        if (event.hasError()) {
            Log.d(TAG, "GeofencingEvent error code=${event.errorCode}")
            return
        }

        Log.d(TAG, "Transition=${event.geofenceTransition}")
        if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) {
            Log.d(TAG, "Ignoring non-ENTER transition")
            return
        }

        val requestIds = event.triggeringGeofences?.mapNotNull { it.requestId } ?: emptyList()
        Log.d(TAG, "Triggering requestIds=$requestIds")
        if (requestIds.isEmpty()) return

        // goAsync() gives the receiver ~10 seconds to finish async work (Room queries)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = MarketAlertDatabase.getInstance(context)
                for (requestId in requestIds) {
                    val storeId = requestId.toIntOrNull()
                    if (storeId == null) {
                        Log.d(TAG, "Invalid requestId=$requestId")
                        continue
                    }
                    val store = db.storeDao().getByIdOnce(storeId)
                    if (store == null) {
                        Log.d(TAG, "Store not found for id=$storeId")
                        continue
                    }
                    val items = db.shoppingItemDao().getUnboughtByStore(storeId)
                    Log.d(TAG, "Store=${store.name} unboughtItems=${items.size}")
                    if (items.isNotEmpty()) {
                        NotificationHelper.showStoreReminder(context, store, items)
                        Log.d(TAG, "Notification posted for store=${store.name}")
                    } else {
                        Log.d(TAG, "No unbought items, skipping notification")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle geofence event", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "GeofenceDebug"
    }
}
