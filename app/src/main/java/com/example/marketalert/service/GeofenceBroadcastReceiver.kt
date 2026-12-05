package com.example.marketalert.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.marketalert.data.MarketAlertDatabase
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return

        if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) return

        val requestIds = event.triggeringGeofences?.mapNotNull { it.requestId } ?: return
        if (requestIds.isEmpty()) return

        // goAsync() gives the receiver ~10 seconds to finish async work (Room queries)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = MarketAlertDatabase.getInstance(context)
                for (requestId in requestIds) {
                    val storeId = requestId.toIntOrNull() ?: continue
                    val store = db.storeDao().getByIdOnce(storeId) ?: continue
                    val items = db.shoppingItemDao().getUnboughtByStore(storeId)
                    if (items.isNotEmpty()) {
                        NotificationHelper.showStoreReminder(context, store, items)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
