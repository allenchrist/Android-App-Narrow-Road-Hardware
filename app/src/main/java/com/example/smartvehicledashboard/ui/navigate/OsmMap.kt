package com.example.smartvehicledashboard.ui.navigate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.MapTiles
import com.example.smartvehicledashboard.navigation.LatLng
import com.example.smartvehicledashboard.ui.theme.Palette
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/**
 * The standard OpenStreetMap map: the same tiles as the Leaflet page
 * (tile.openstreetmap.org). OSM asks apps to send their own User-Agent,
 * which [createMapView] sets. Fine for testing; heavy use of a published
 * app needs OSM's permission or another provider.
 */
private val OsmStandardTiles = object : OnlineTileSourceBase(
    "OpenStreetMap", 0, 19, 256, ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + MapTileIndex.getZoom(index) + "/" + MapTileIndex.getX(index) + "/" + MapTileIndex.getY(index) + ".png"
}

/** What to show in the map's corner for the tiles in use. */
val mapAttribution: String
    get() = when (AppConfig.MAP_TILES) {
        MapTiles.OpenStreetMap -> "© OpenStreetMap contributors"
        MapTiles.Esri -> "Tiles © Esri · Search & routes © OpenStreetMap contributors"
    }

/**
 * Esri World Street Map: the backup if OpenStreetMap refuses the app
 * (AppConfig.MAP_TILES = MapTiles.Esri). Esri's URL order is {z}/{y}/{x}.
 */
private val EsriStreetTiles = object : OnlineTileSourceBase(
    "EsriWorldStreetMap", 0, 19, 256, ".png",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
    "Tiles © Esri",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + MapTileIndex.getZoom(index) + "/" + MapTileIndex.getY(index) + "/" + MapTileIndex.getX(index)
}

/** The map's own objects, made once and updated in place (not removed and re-added each time). */
private class MapObjects(context: Context, val map: MapView) {
    val routeCasing = Polyline(map).apply {
        outlinePaint.color = 0xFF0B4FA8.toInt()
        outlinePaint.strokeWidth = 18f
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        isEnabled = false
    }
    val routeLine = Polyline(map).apply {
        outlinePaint.color = Palette.Route.toArgb()
        outlinePaint.strokeWidth = 11f
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        isEnabled = false
    }
    val start = Marker(map).apply {
        setIcon(BitmapDrawable(context.resources, pinBitmap(context, Palette.Success.toArgb())))
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        setPanToView(false)
        setOnMarkerClickListener { _, _ -> true }
        isEnabled = false
    }
    val destination = Marker(map).apply {
        setIcon(BitmapDrawable(context.resources, pinBitmap(context, Palette.Danger.toArgb())))
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        setPanToView(false)
        setOnMarkerClickListener { _, _ -> true } // no pop-up bubble
        isEnabled = false
    }
    private val dot = BitmapDrawable(context.resources, locationBitmap(context, arrow = false))
    private val arrow = BitmapDrawable(context.resources, locationBitmap(context, arrow = true))
    val me = Marker(map).apply {
        setIcon(dot)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        setPanToView(false)
        setOnMarkerClickListener { _, _ -> true } // no pop-up bubble
        isEnabled = false
    }

    var shownRoute: List<LatLng>? = null
    var centredOnce = false

    init {
        map.overlays.addAll(listOf(routeCasing, routeLine, start, destination, me))
    }

    private var arrowShown = false

    fun showArrow(show: Boolean) {
        if (show == arrowShown) return
        arrowShown = show
        me.setIcon(if (show) arrow else dot)
    }
}

/**
 * The OpenStreetMap view. While [navigating] the map follows the driver,
 * zoomed in and turned so the road ahead points up. Dragging the map calls
 * [onUserPan] so the screen can offer a "recentre" button. A tap on the map
 * calls [onMapTap] (used for "Choose on map").
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun OsmMap(
    myLocation: LatLng?,
    bearing: Float?,
    origin: LatLng?,
    destination: LatLng?,
    route: List<LatLng>?,
    navigating: Boolean,
    following: Boolean,
    onUserPan: () -> Unit,
    onMapTap: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnUserPan by rememberUpdatedState(onUserPan)
    val currentOnMapTap by rememberUpdatedState(onMapTap)

    val objects = remember(context) {
        val map = createMapView(context)
        map.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_MOVE) currentOnUserPan()
            false // let the map handle the gesture as usual
        }
        // Taps on the map itself (markers and gestures still work as usual)
        map.overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                currentOnMapTap(LatLng(p.latitude, p.longitude))
                return false
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))
        MapObjects(context, map)
    }

    DisposableEffect(lifecycleOwner, objects) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> objects.map.onResume()
                Lifecycle.Event.ON_PAUSE -> objects.map.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            objects.map.onPause()
            objects.map.onDetach()
        }
    }

    AndroidView(
        // The map moves its picture while you drag it; without clipping it
        // was drawn over the bar and buttons above it
        modifier = modifier.clipToBounds(),
        factory = { objects.map },
        update = { map ->
            // Route: only touched when it changes
            if (route !== objects.shownRoute) {
                objects.shownRoute = route
                val points = route?.map { GeoPoint(it.latitude, it.longitude) }.orEmpty()
                objects.routeCasing.setPoints(points)
                objects.routeLine.setPoints(points)
                objects.routeCasing.isEnabled = points.size >= 2
                objects.routeLine.isEnabled = points.size >= 2
                if (points.size >= 2 && !navigating) {
                    // Show the whole route, leaving room for the panels on top
                    val box = BoundingBox.fromGeoPoints(points)
                    map.post {
                        map.mapOrientation = 0f
                        map.zoomToBoundingBox(box, true, (map.height / 4).coerceAtLeast(100))
                    }
                }
            }

            objects.start.isEnabled = origin != null
            origin?.let { objects.start.position = GeoPoint(it.latitude, it.longitude) }

            objects.destination.isEnabled = destination != null
            destination?.let { objects.destination.position = GeoPoint(it.latitude, it.longitude) }

            objects.me.isEnabled = myLocation != null
            objects.showArrow(navigating && bearing != null)
            if (myLocation != null) {
                val here = GeoPoint(myLocation.latitude, myLocation.longitude)
                objects.me.position = here

                if (navigating && following) {
                    if (map.zoomLevelDouble < 17.0) map.controller.setZoom(17.5)
                    map.controller.animateTo(here)
                    map.mapOrientation = if (bearing != null) -bearing else 0f
                } else {
                    if (map.mapOrientation != 0f) map.mapOrientation = 0f
                    if (following && route.isNullOrEmpty()) map.controller.animateTo(here)
                    else if (!objects.centredOnce) map.controller.setCenter(here)
                }
                objects.centredOnce = true
            }
            map.invalidate()
        },
    )
}

private fun createMapView(context: Context): MapView {
    Configuration.getInstance().apply {
        load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        userAgentValue = AppConfig.USER_AGENT
        // Tile cache in the app's own cache folder: no storage permission needed
        val base = File(context.cacheDir, "osmdroid")
        osmdroidBasePath = base
        osmdroidTileCache = File(base, "tiles")
    }
    return MapView(context).apply {
        setTileSource(if (AppConfig.MAP_TILES == MapTiles.OpenStreetMap) OsmStandardTiles else EsriStreetTiles)
        setMultiTouchControls(true)
        setUseDataConnection(true)
        isTilesScaledToDpi = true
        zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
        setMinZoomLevel(3.0)
        controller.setZoom(15.0)
        controller.setCenter(GeoPoint(AppConfig.DEFAULT_LATITUDE, AppConfig.DEFAULT_LONGITUDE))
    }
}

// ---- Marker pictures, drawn in code so no image files are needed -------

private fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density

/** A blue dot with a white ring and a soft halo; with [arrow], a direction arrow instead. */
private fun locationBitmap(context: Context, arrow: Boolean): Bitmap {
    val size = dp(context, 44f).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val blue = Palette.Route.toArgb()

    paint.color = (blue and 0x00FFFFFF) or 0x33000000
    canvas.drawCircle(c, c, c, paint)

    if (arrow) {
        val r = dp(context, 13f)
        val path = Path().apply {
            moveTo(c, c - r)
            lineTo(c + r * 0.8f, c + r * 0.85f)
            lineTo(c, c + r * 0.4f)
            lineTo(c - r * 0.8f, c + r * 0.85f)
            close()
        }
        paint.color = android.graphics.Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(context, 4f)
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = blue
        canvas.drawPath(path, paint)
    } else {
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(c, c, dp(context, 10f), paint)
        paint.color = blue
        canvas.drawCircle(c, c, dp(context, 7f), paint)
    }
    return bitmap
}

/** A map pin in [color] with a white centre, its tip at the bottom middle. */
private fun pinBitmap(context: Context, color: Int): Bitmap {
    val w = dp(context, 34f)
    val h = dp(context, 46f)
    val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val r = w / 2f - dp(context, 2f)
    val cx = w / 2f
    val cy = r + dp(context, 2f)

    val path = Path().apply {
        addCircle(cx, cy, r, Path.Direction.CW)
        moveTo(cx - r * 0.62f, cy + r * 0.78f)
        lineTo(cx, h - dp(context, 1f))
        lineTo(cx + r * 0.62f, cy + r * 0.78f)
        close()
    }
    paint.color = color
    canvas.drawPath(path, paint)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(cx, cy, r * 0.38f, paint)
    return bitmap
}
