package com.example.marketalert

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.example.marketalert.data.MarketAlertDatabase
import com.example.marketalert.data.Store
import com.example.marketalert.service.GeofenceManager
import com.example.marketalert.service.NotificationHelper
import com.example.marketalert.ui.navigation.NavGraph
import com.example.marketalert.ui.theme.MarketAlertTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MarketAlertTheme {
                val navController = rememberNavController()

                // 1. Create (or get) the singleton database instance
                val db = MarketAlertDatabase.getInstance(this)

                // 2. Create the ViewModel with a factory (needs the DAOs from the db)
                val viewModel: ShoppingViewModel = viewModel(
                    factory = ShoppingViewModel.factory(db.storeDao(), db.shoppingItemDao())
                )

                val stores by viewModel.stores.collectAsState()
                val geofenceManager = remember {
                    GeofenceManager(this@MainActivity.applicationContext)
                }

                GeofencePermissionSetup(geofenceManager = geofenceManager, stores = stores)

                // Re-register geofences whenever the store list changes
                LaunchedEffect(stores) {
                    geofenceManager.sync(stores)
                }

                // 3. Pass it to NavGraph
                NavGraph(navController = navController, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun GeofencePermissionSetup(
    geofenceManager: GeofenceManager,
    stores: List<Store>
) {
    val context = LocalContext.current
    var showBackgroundDialog by remember { mutableStateOf(false) }

    val foregroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            geofenceManager.sync(stores)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !hasBackgroundLocation(context)
            ) {
                showBackgroundDialog = true
            }
        }
    }

    LaunchedEffect(Unit) {
        NotificationHelper.createChannel(context)
        if (!hasForegroundPermissions(context)) {
            foregroundLauncher.launch(foregroundPermissions())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !hasBackgroundLocation(context)
        ) {
            showBackgroundDialog = true
        }
    }

    if (showBackgroundDialog) {
        AlertDialog(
            onDismissRequest = { showBackgroundDialog = false },
            title = { Text("Allow location all the time") },
            text = {
                Text(
                    "To get store reminders while the app is in the background, " +
                        "set Location permission to \"Allow all the time\" in Settings."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackgroundDialog = false
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { showBackgroundDialog = false }) { Text("Later") }
            }
        )
    }
}

private fun foregroundPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

private fun hasForegroundPermissions(context: Context): Boolean =
    foregroundPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

private fun hasBackgroundLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
