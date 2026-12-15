package com.example.smartvehicledashboard.ui.navigate

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.navigation.Endpoint
import com.example.smartvehicledashboard.navigation.NavPhase
import com.example.smartvehicledashboard.navigation.NavUiState
import com.example.smartvehicledashboard.navigation.NavigationViewModel
import com.example.smartvehicledashboard.navigation.Place
import com.example.smartvehicledashboard.navigation.TripField
import com.example.smartvehicledashboard.ui.components.Banner
import com.example.smartvehicledashboard.ui.theme.NumberStyle
import com.example.smartvehicledashboard.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The Navigate tab: a full-screen map, From/To on top and the trip panel below. */
@Composable
fun NavigateScreen(state: NavUiState, viewModel: NavigationViewModel, onAllowLocation: () -> Unit) {
    val navigating = state.phase == NavPhase.Navigating
    val focus = LocalFocusManager.current

    // Keep the screen on only while navigating
    val view = LocalView.current
    DisposableEffect(navigating) {
        view.keepScreenOn = navigating
        onDispose { view.keepScreenOn = false }
    }

    // Turn-by-turn goes to the car display only while this screen is open
    DisposableEffect(viewModel) {
        viewModel.setScreenShown(true)
        onDispose { viewModel.setScreenShown(false) }
    }

    // Back closes the suggestions or "choose on map" first
    BackHandler(enabled = state.editing != null || state.picking != null) {
        focus.clearFocus()
        if (state.picking != null) viewModel.cancelPicking() else viewModel.stopEditing()
    }

    Box(Modifier.fillMaxSize()) {
        OsmMap(
            myLocation = state.myLocation,
            bearing = state.bearing,
            origin = (state.from as? Endpoint.At)?.place?.location,
            destination = (state.to as? Endpoint.At)?.place?.location,
            route = state.route?.points,
            navigating = navigating,
            following = state.following,
            onUserPan = {
                viewModel.setFollowing(false)
                if (state.editing != null) {
                    focus.clearFocus()
                    viewModel.stopEditing()
                }
            },
            onMapTap = viewModel::onMapTap,
            modifier = Modifier.fillMaxSize(),
        )

        // Top: From/To, "choose on map", or the next turn while navigating
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            when {
                navigating || state.phase == NavPhase.Arrived -> state.status?.let { TurnBanner(state) }
                state.picking != null -> PickBanner(state, viewModel)
                else -> TripCard(state, viewModel)
            }
        }

        // Right: voice and recentre
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (navigating) {
                MapButton(
                    icon = if (state.voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    description = if (state.voiceOn) "Mute voice" else "Unmute voice",
                    onClick = viewModel::toggleVoice,
                )
            }
            AnimatedVisibility(visible = !state.following && state.myLocation != null, enter = fadeIn(), exit = fadeOut()) {
                MapButton(Icons.Filled.MyLocation, "Show my location", onClick = { viewModel.setFollowing(true) })
            }
        }

        // Bottom: what to do next (hidden while typing, so the keyboard has room)
        if (state.editing == null) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(12.dp)
            ) {
                Text(
                    mapAttribution,
                    color = Color(0xFF3A4654),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(8.dp))
                BottomPanel(state, viewModel, onAllowLocation)
            }
        }
    }
}

// ---- Top: From and To --------------------------------------------------

@Composable
private fun TripCard(state: NavUiState, viewModel: NavigationViewModel) {
    val focus = LocalFocusManager.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Palette.Surface,
        shadowElevation = 8.dp,
        modifier = Modifier.border(1.dp, Palette.Outline, RoundedCornerShape(20.dp)),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TripFieldBox(TripField.From, state, viewModel)
                    Box(
                        Modifier
                            .padding(start = 52.dp, end = 8.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Palette.Outline)
                    )
                    TripFieldBox(TripField.To, state, viewModel)
                }
                IconButton(onClick = { focus.clearFocus(); viewModel.swap() }, enabled = state.to != null) {
                    Icon(
                        Icons.Filled.SwapVert,
                        contentDescription = "Swap From and To",
                        tint = if (state.to != null) Palette.Primary else Palette.Outline,
                    )
                }
            }

            if (state.editing != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Outline))
                Suggestions(state, viewModel)
            }
        }
    }
}

/** One box: a coloured mark, the text, and ✕ or a spinner. */
@Composable
private fun TripFieldBox(field: TripField, state: NavUiState, viewModel: NavigationViewModel) {
    val focus = LocalFocusManager.current
    val isFrom = field == TripField.From
    val editingThis = state.editing == field
    val endpoint = if (isFrom) state.from else state.to
    val shown = if (editingThis) state.query else state.labelOf(endpoint)

    TextField(
        value = shown,
        onValueChange = {
            if (!editingThis) viewModel.startEditing(field)
            viewModel.onQueryChange(it)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { if (it.isFocused) viewModel.startEditing(field) },
        placeholder = {
            Text(if (isFrom) "Search start point" else "Where to?", color = Palette.TextMuted)
        },
        leadingIcon = {
            if (isFrom) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Palette.Success)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Palette.Surface)
                )
            } else {
                Icon(Icons.Filled.Place, contentDescription = null, tint = Palette.Danger, modifier = Modifier.size(20.dp))
            }
        },
        trailingIcon = {
            when {
                editingThis && state.searching ->
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                editingThis && state.query.isNotEmpty() ->
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear text", tint = Palette.TextMuted)
                    }
                !editingThis && (if (isFrom) state.from != Endpoint.MyLocation else state.to != null) ->
                    IconButton(onClick = { focus.clearFocus(); viewModel.clearField(field) }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = if (isFrom) "Start from my location" else "Clear destination",
                            tint = Palette.TextMuted,
                        )
                    }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { viewModel.searchNow() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = Palette.Primary,
            focusedTextColor = Palette.Text,
            unfocusedTextColor = if (!isFrom || state.from != Endpoint.MyLocation) Palette.Text else Palette.Primary,
        ),
    )
}

/** Under the boxes while typing: "Your location", "Choose on map", then search results. */
@Composable
private fun Suggestions(state: NavUiState, viewModel: NavigationViewModel) {
    val focus = LocalFocusManager.current
    val field = state.editing ?: return
    LazyColumn(Modifier.heightIn(max = 340.dp)) {
        if (field == TripField.From && state.from != Endpoint.MyLocation) {
            item {
                SuggestionRow(Icons.Filled.MyLocation, "Your location", "Start from where the phone is", Palette.Primary) {
                    focus.clearFocus()
                    viewModel.chooseMyLocation()
                }
            }
        }
        item {
            SuggestionRow(
                Icons.Filled.Map, "Choose on map",
                if (field == TripField.From) "Tap the map to set the start" else "Tap the map to set the destination",
                Palette.Primary,
            ) {
                focus.clearFocus()
                viewModel.startPicking()
            }
        }
        items(state.results, key = { it.name + it.detail + it.location }) { place ->
            PlaceRow(place) {
                focus.clearFocus()
                viewModel.choosePlace(place)
            }
        }
        state.searchMessage?.let { message ->
            item {
                Text(
                    message,
                    color = Palette.TextMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, title: String, detail: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PlaceRow(place: Place, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Palette.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = Palette.TextMuted, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, color = Palette.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place.detail.isNotEmpty()) {
                Text(place.detail, color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "Choose on map": what to tap, and Cancel. */
@Composable
private fun PickBanner(state: NavUiState, viewModel: NavigationViewModel) {
    val isFrom = state.picking == TripField.From
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Palette.Surface,
        shadowElevation = 8.dp,
        modifier = Modifier.border(1.dp, Palette.Primary, RoundedCornerShape(20.dp)),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.TouchApp, contentDescription = null, tint = Palette.Primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (isFrom) "Tap the map to set the start" else "Tap the map to set the destination",
                    color = Palette.Text, style = MaterialTheme.typography.titleSmall,
                )
                Text("Drag and zoom first if you need to", color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = viewModel::cancelPicking) { Text("Cancel") }
        }
    }
}

/** The next manoeuvre: arrow, distance and instruction, big enough to read at a glance. */
@Composable
private fun TurnBanner(state: NavUiState) {
    val status = state.status ?: return
    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF0E5A3F), shadowElevation = 10.dp) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ManeuverIcon(status.kind, Color.White, size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    if (!status.arrived) {
                        Text(
                            formatDistance(status.distanceToTurn),
                            style = NumberStyle.copy(fontSize = 30.sp),
                            color = Color.White,
                        )
                    }
                    Text(
                        status.instruction,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.rerouting) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Recalculating route…", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            } else if (status.offRoute) {
                Spacer(Modifier.height(10.dp))
                Text("Off route", color = Palette.Warning, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ---- Bottom ------------------------------------------------------------

@Composable
private fun BottomPanel(state: NavUiState, viewModel: NavigationViewModel, onAllowLocation: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Palette.Surface,
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Palette.Outline, RoundedCornerShape(22.dp)),
    ) {
        Column(Modifier.padding(18.dp)) {
            if (!state.hasLocationPermission) {
                Banner(
                    "Location permission is needed to show where you are and navigate.",
                    Palette.Warning, Icons.Filled.MyLocation,
                    actionLabel = "Allow", onAction = onAllowLocation,
                )
                Spacer(Modifier.height(12.dp))
            }

            state.routeMessage?.let { message ->
                val canRetry = state.to != null && state.phase == NavPhase.Idle
                Banner(
                    message, Palette.Danger, Icons.Filled.Warning,
                    actionLabel = if (canRetry) "Retry" else "OK",
                    onAction = { if (canRetry) viewModel.calculateRoute() else viewModel.dismissRouteMessage() },
                )
                Spacer(Modifier.height(12.dp))
            }

            when (state.phase) {
                NavPhase.Idle -> IdleContent(state)
                NavPhase.Planning -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(state.toName, color = Palette.Text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Finding the best route…", color = Palette.TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                NavPhase.RouteReady -> RouteReadyContent(state, viewModel)
                NavPhase.Navigating -> NavigatingContent(state, viewModel)
                NavPhase.Arrived -> ArrivedContent(state, viewModel)
            }
        }
    }
}

@Composable
private fun IdleContent(state: NavUiState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Navigation, contentDescription = null, tint = Palette.Primary)
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Where are you going?", color = Palette.Text, style = MaterialTheme.typography.titleMedium)
            Text(
                if (state.myLocation == null && state.hasLocationPermission) "Finding your location…"
                else "Set From and To above, or choose them on the map.",
                color = Palette.TextMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun TripSummary(seconds: Double, meters: Double) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(formatDuration(seconds), style = NumberStyle.copy(fontSize = 28.sp), color = Palette.Success)
        Spacer(Modifier.width(12.dp))
        Text(
            "${formatDistance(meters)} · arrive ${arrivalTime(seconds)}",
            color = Palette.TextMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun RouteReadyContent(state: NavUiState, viewModel: NavigationViewModel) {
    val route = state.route ?: return
    Text(
        "${state.labelOf(state.from)}  →  ${state.toName}",
        color = Palette.Text,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    TripSummary(route.durationSeconds, route.distanceMeters)

    // Turn-by-turn follows the phone, so it can only start at the From point
    val away = state.distanceToStart
    if (!state.canStart && away != null && away > AppConfig.START_NEAR_METERS) {
        Spacer(Modifier.height(8.dp))
        Text(
            "You are ${formatDistance(away)} from the start. This route is a preview; " +
                "to drive it, go to the start or set From to My location.",
            color = Palette.Warning,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = viewModel::startNavigation,
            enabled = state.canStart,
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(
            onClick = viewModel::calculateRoute,
            modifier = Modifier.height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Recalculate route")
        }
        OutlinedButton(
            onClick = viewModel::clearRoute,
            modifier = Modifier.height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Clear trip")
        }
    }
}

@Composable
private fun NavigatingContent(state: NavUiState, viewModel: NavigationViewModel) {
    val status = state.status
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (status != null) {
                TripSummary(status.remainingSeconds, status.remainingMeters)
            } else {
                Text("Waiting for GPS…", color = Palette.TextMuted)
            }
            Text(
                state.toName,
                color = Palette.TextMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.sendingToDisplay) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Cast, contentDescription = null, tint = Palette.Primary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Turns shown on the car display", color = Palette.Primary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Button(
            onClick = viewModel::stopNavigation,
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Danger, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(52.dp),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("End", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ArrivedContent(state: NavUiState, viewModel: NavigationViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("You have arrived", color = Palette.Success, style = MaterialTheme.typography.titleLarge)
            Text(
                state.toName,
                color = Palette.TextMuted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Button(onClick = viewModel::clearRoute, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(52.dp)) {
            Text("Done", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun MapButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = Palette.Surface,
        contentColor = Palette.Primary,
        shape = CircleShape,
        modifier = Modifier.size(52.dp),
    ) {
        Icon(icon, contentDescription = description)
    }
}

// ---- Formatting --------------------------------------------------------

/** "350 m" (to the nearest 10 m) or "2.4 km". */
internal fun formatDistance(meters: Double): String = when {
    meters < 1000 -> "${(Math.round(meters / 10.0) * 10).coerceAtLeast(0)} m"
    meters < 10_000 -> String.format(Locale.US, "%.1f km", meters / 1000)
    else -> "${Math.round(meters / 1000)} km"
}

/** "8 min" or "1 h 25 min". */
internal fun formatDuration(seconds: Double): String {
    val minutes = Math.round(seconds / 60.0).coerceAtLeast(1)
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

private fun arrivalTime(seconds: Double): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + (seconds * 1000).toLong()))
