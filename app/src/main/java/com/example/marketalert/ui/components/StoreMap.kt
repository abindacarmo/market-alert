package com.example.marketalert.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

private const val DEFAULT_ZOOM = 15.0
private const val DEFAULT_LATITUDE = -6.2088
private const val DEFAULT_LONGITUDE = 106.8456

@Composable
fun StoreMap(
    latitude: Double,
    longitude: Double,
    onLocationSelected: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapViewHolder = remember { arrayOfNulls<MapView>(1) }
    val lastCenter = remember { mutableStateOf(Pair(0.0, 0.0)) }

    DisposableEffect(Unit) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewHolder[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewHolder[0]?.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapViewHolder[0]?.onDetach()
            mapViewHolder[0] = null
        }
    }

    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            // Set User-Agent BEFORE loading preferences to prevent overwriting
            Configuration.getInstance().userAgentValue =
                "MarketAlert/1.0 (https://github.com/abindacarmo/market-alert; contact@marketalert.app)"
            Configuration.getInstance().load(
                ctx,
                ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE)
            )
            // Re-apply after load() in case cached preferences overwrote it
            Configuration.getInstance().userAgentValue =
                "MarketAlert/1.0 (https://github.com/abindacarmo/market-alert; contact@marketalert.app)"

            MapView(ctx).apply {
                // OpenTopoMap does not block emulator/cloud requests (unlike tile.openstreetmap.org)
                setTileSource(
                    XYTileSource(
                        "OpenTopoMap",
                        0, 17, 256, ".png",
                        arrayOf("https://a.tile.opentopomap.org/")
                    )
                )

                setMultiTouchControls(true)
                controller.setZoom(DEFAULT_ZOOM)
                val hasLocation = latitude != 0.0 && longitude != 0.0
                controller.setCenter(
                    GeoPoint(
                        if (hasLocation) latitude else DEFAULT_LATITUDE,
                        if (hasLocation) longitude else DEFAULT_LONGITUDE
                    )
                )

                val pin = Marker(this).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    if (hasLocation) position = GeoPoint(latitude, longitude)
                }
                tag = pin
                overlays.add(pin)

                overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(point: GeoPoint?): Boolean {
                        point?.let { onLocationSelected(it.latitude, it.longitude) }
                        return true
                    }

                    override fun longPressHelper(point: GeoPoint?): Boolean = false
                }))

                mapViewHolder[0] = this
            }
        },
        update = { view ->
            if (latitude != 0.0 && longitude != 0.0) {
                (view.tag as? Marker)?.position = GeoPoint(latitude, longitude)
                if (lastCenter.value.first != latitude || lastCenter.value.second != longitude) {
                    view.controller.setCenter(GeoPoint(latitude, longitude))
                    lastCenter.value = Pair(latitude, longitude)
                }
                view.invalidate()
            }
        },
        modifier = modifier
    )
}
