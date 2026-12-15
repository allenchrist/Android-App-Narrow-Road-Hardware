package com.example.smartvehicledashboard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import com.example.smartvehicledashboard.update.UpdateUiState
import com.example.smartvehicledashboard.update.UpdateViewModel
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.smartvehicledashboard.core.Permissions
import com.example.smartvehicledashboard.gatt.BleState
import com.example.smartvehicledashboard.gatt.GattViewModel
import com.example.smartvehicledashboard.navigation.NavPhase
import com.example.smartvehicledashboard.navigation.NavigationViewModel
import com.example.smartvehicledashboard.ui.gatt.GattScreen
import com.example.smartvehicledashboard.ui.navigate.NavigateScreen
import com.example.smartvehicledashboard.ui.theme.Palette

enum class AppTab(val label: String, val icon: ImageVector) {
    Gatt("GATT", Icons.Filled.Bluetooth),
    Navigate("Navigate", Icons.Filled.Navigation),
}

/** The whole app: a top bar with the GATT | Navigate switch, and the chosen screen below. */
@Composable
fun AppRoot(
    gattViewModel: GattViewModel,
    navigationViewModel: NavigationViewModel,
    updateViewModel: UpdateViewModel,
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(AppTab.Gatt) }
    var askedAtStart by rememberSaveable { mutableStateOf(false) }

    val gatt by gattViewModel.state.collectAsState()
    val nav by navigationViewModel.state.collectAsState()
    val update by updateViewModel.state.collectAsState()

    // One launcher for both halves: the answers are checked again afterwards
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        gattViewModel.onPermissionResult(Permissions.hasBluetooth(context))
        navigationViewModel.onLocationPermission(Permissions.hasLocation(context))
    }

    // At start: use what's already allowed, and ask once for the rest
    LaunchedEffect(Unit) {
        val bluetooth = Permissions.hasBluetooth(context)
        val location = Permissions.hasLocation(context)
        gattViewModel.onPermissionResult(bluetooth)
        navigationViewModel.onLocationPermission(location)
        if (!askedAtStart && (!bluetooth || !location)) {
            askedAtStart = true
            permissionLauncher.launch((Permissions.bluetooth + Permissions.location).distinct().toTypedArray())
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .statusBarsPadding()
    ) {
        TopBar(
            selected = tab,
            onSelect = { tab = it },
            gattBadge = gatt.bleState == BleState.Connected && gatt.liveFresh,
            navBadge = nav.phase == NavPhase.Navigating,
        )
        AnimatedVisibility(visible = update.showBanner) {
            UpdateBanner(update, onUpdate = updateViewModel::update, onDismiss = updateViewModel::dismiss)
        }
        // Clipped so nothing in the screen (the map while dragging) can draw over the top bar
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            when (tab) {
                AppTab.Gatt -> GattScreen(
                    state = gatt,
                    onRefresh = gattViewModel::refresh,
                    onAllowBluetooth = { permissionLauncher.launch(Permissions.bluetooth) },
                )
                AppTab.Navigate -> NavigateScreen(
                    state = nav,
                    viewModel = navigationViewModel,
                    onAllowLocation = { permissionLauncher.launch(Permissions.location) },
                )
            }
        }
    }
}

@Composable
private fun TopBar(selected: AppTab, onSelect: (AppTab) -> Unit, gattBadge: Boolean, navBadge: Boolean) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Palette.Primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("DP", color = Palette.Primary, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Drive Pulse", style = MaterialTheme.typography.titleLarge, color = Palette.Text)
                Text(
                    "Vehicle health · Navigation",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextMuted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SegmentedSwitch(selected, onSelect, badges = mapOf(AppTab.Gatt to gattBadge, AppTab.Navigate to navBadge))
    }
}

/** Two equal segments; the chosen one is filled. A green dot shows that tab has something live. */
@Composable
private fun SegmentedSwitch(selected: AppTab, onSelect: (AppTab) -> Unit, badges: Map<AppTab, Boolean>) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Surface)
            .border(1.dp, Palette.Outline, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val background by animateColorAsState(if (isSelected) Palette.Primary else Color.Transparent, label = "segBg")
            val content by animateColorAsState(if (isSelected) Palette.OnPrimary else Palette.TextMuted, label = "segFg")
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(background)
                    .clickable(role = Role.Tab) { onSelect(tab) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tab.label, color = content, style = MaterialTheme.typography.labelLarge)
                if (badges[tab] == true) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Palette.OnPrimary else Palette.Success)
                    )
                }
            }
        }
    }
}

/** "New version available" with Update; a progress bar while it downloads. */
@Composable
private fun UpdateBanner(state: UpdateUiState, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val info = state.available ?: return
    val downloading = state.progress != null
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Primary.copy(alpha = 0.12f))
            .border(1.dp, Palette.Primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = Palette.Primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("New version available", color = Palette.Text, style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        downloading -> "Downloading… ${((state.progress ?: 0f) * 100).toInt()} %"
                        state.needsPermission -> "Turn on \"Allow from this source\", then come back"
                        state.message != null -> state.message
                        else -> info.title
                    },
                    color = if (state.message != null && !downloading) Palette.Danger else Palette.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                )
            }
            Button(
                onClick = onUpdate,
                enabled = !downloading,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(38.dp),
            ) {
                Text(if (state.message != null) "Retry" else "Update")
            }
            IconButton(onClick = onDismiss, enabled = !downloading) {
                Icon(Icons.Filled.Close, contentDescription = "Later", tint = Palette.TextMuted)
            }
        }
        if (downloading) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { state.progress ?: 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                color = Palette.Primary,
                trackColor = Palette.Outline,
            )
        }
    }
}
