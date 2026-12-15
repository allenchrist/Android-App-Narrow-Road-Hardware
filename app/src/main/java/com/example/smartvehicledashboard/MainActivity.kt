package com.example.smartvehicledashboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.smartvehicledashboard.gatt.GattViewModel
import com.example.smartvehicledashboard.navigation.NavigationViewModel
import com.example.smartvehicledashboard.ui.AppRoot
import com.example.smartvehicledashboard.ui.theme.DrivePulseTheme
import com.example.smartvehicledashboard.ui.theme.Palette
import com.example.smartvehicledashboard.update.UpdateViewModel
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {

    // Owned by the activity, so Bluetooth and navigation keep running when
    // you switch between the GATT and Navigate tabs
    private val gattViewModel: GattViewModel by viewModels()
    private val navigationViewModel: NavigationViewModel by viewModels()
    private val updateViewModel: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark bars with light icons, drawn over by the app
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Palette.Background.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Palette.Background.toArgb()),
        )
        super.onCreate(savedInstanceState)
        setContent {
            DrivePulseTheme {
                AppRoot(gattViewModel, navigationViewModel, updateViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        navigationViewModel.setForeground(true)
    }

    override fun onResume() {
        super.onResume()
        // Back from "Allow from this source": carry on with the update
        updateViewModel.onResume()
    }

    override fun onStop() {
        navigationViewModel.setForeground(false)
        super.onStop()
    }
}
