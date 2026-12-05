package com.example.marketalert.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.marketalert.data.Store
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

class GeofenceManager(private val context: Context) {

    private val client: GeofencingClient = LocationServices.getGeofencingClient(context)

    private val geofencePendingIntent: PendingIntent by lazy {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    fun sync(stores: List<Store>) {
        if (!hasLocationPermission()) {
            Log.d(TAG, "Skipping geofence sync: no location permission")
            return
        }

        val validStores = stores.filter { store ->
            store.latitude != 0.0 && store.longitude != 0.0 && store.radius > 0f
        }
        Log.d(TAG, "Syncing ${validStores.size}/${stores.size} valid store(s)")

        // Remove old geofences first, then re-register only the valid ones (idempotent)
        client.removeGeofences(geofencePendingIntent).addOnCompleteListener { removeTask ->
            Log.d(TAG, "Old geofences removed (success=${removeTask.isSuccessful})")
            if (validStores.isEmpty()) return@addOnCompleteListener

            val geofences = validStores.map { store ->
                Log.d(
                    TAG,
                    "Registering store=${store.name} id=${store.id} " +
                        "lat=${store.latitude} lng=${store.longitude} radius=${store.radius}"
                )
                Geofence.Builder()
                    .setRequestId(store.id.toString())
                    .setCircularRegion(
                        store.latitude,
                        store.longitude,
                        maxOf(store.radius, MIN_RADIUS_METERS)
                    )
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                    .build()
            }

            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0)
                .addGeofences(geofences)
                .build()

            client.addGeofences(request, geofencePendingIntent)
                .addOnSuccessListener {
                    Log.d(TAG, "Registered ${geofences.size} geofence(s)")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to register geofences", e)
                }
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "GeofenceDebug"
        private const val MIN_RADIUS_METERS = 100f
    }
}
