package com.example.smartvehicledashboard.navigation

import com.example.smartvehicledashboard.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlin.math.roundToInt

/**
 * Sends the next turn to the car's Display Unit over Wi-Fi, the same way the
 * other units talk to it: a small JSON packet broadcast on UDP port 4210 on
 * the phone's hotspot (or the Wi-Fi network the phone and display share).
 *
 *   {"type":"nav","on":true,"turn":"right","dist":350,"text":"Turn right onto MG Road","left":4200,"min":8}
 *   {"type":"nav","on":false}    when navigation ends or the Navigate screen closes
 */
class DisplayLink {

    private var socket: DatagramSocket? = null

    /** Sends [packet] to every local network the phone is on. Never throws. */
    suspend fun send(packet: String) = withContext(Dispatchers.IO) {
        try {
            val s = socket ?: DatagramSocket().also {
                it.broadcast = true
                socket = it
            }
            val bytes = packet.toByteArray(Charsets.UTF_8)
            for (address in broadcastAddresses()) {
                try {
                    s.send(DatagramPacket(bytes, bytes.size, address, AppConfig.DISPLAY_UDP_PORT))
                } catch (e: Exception) {
                    // that network refused it; the others may still work
                }
            }
        } catch (e: Exception) {
            close()
        }
    }

    fun close() {
        socket?.close()
        socket = null
    }

    /**
     * The broadcast address of each Wi-Fi network the phone is on: its
     * hotspot (such as 192.168.x.255) and any Wi-Fi it has joined. Mobile
     * data, VPNs and loopback are skipped.
     */
    private fun broadcastAddresses(): List<InetAddress> {
        val found = mutableListOf<InetAddress>()
        try {
            for (nif in NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()) {
                if (!nif.isUp || nif.isLoopback || SKIP.any { nif.name.startsWith(it) }) continue
                for (ia in nif.interfaceAddresses) {
                    val broadcast = ia.broadcast
                    if (ia.address is Inet4Address && broadcast != null) found += broadcast
                }
            }
        } catch (e: Exception) {
            // fall back to the general broadcast address below
        }
        return found.distinct().ifEmpty { listOf(InetAddress.getByName("255.255.255.255")) }
    }

    private companion object {
        /** Interfaces that aren't a local Wi-Fi network: mobile data, VPNs and the like. */
        val SKIP = listOf("rmnet", "ccmni", "pdp", "tun", "ppp", "dummy", "v4-", "clat", "ip6tnl", "lo")
    }
}

/** Builds the packets for the Display Unit. Plain Kotlin, tested on the computer. */
object DisplayPacket {

    /** The display's receive buffer is 256 bytes, so the text is kept short. */
    private const val MAX_TEXT = 80

    fun off(): String = JSONObject().put("type", "nav").put("on", false).toString()

    fun of(status: NavigationStatus): String {
        val json = JSONObject()
            .put("type", "nav")
            .put("on", true)
            .put("turn", turnCode(if (status.arrived) ManeuverKind.Arrive else status.kind))
            .put("dist", if (status.arrived) 0 else status.distanceToTurn.roundToInt())
            .put("text", screenText(status.instruction))
            .put("left", status.remainingMeters.roundToInt())
            .put("min", (status.remainingSeconds / 60.0).roundToInt())
        return json.toString()
    }

    /** The arrow the display draws. */
    fun turnCode(kind: ManeuverKind): String = when (kind) {
        ManeuverKind.Depart, ManeuverKind.Straight -> "straight"
        ManeuverKind.SlightLeft -> "slight_left"
        ManeuverKind.Left -> "left"
        ManeuverKind.SharpLeft -> "sharp_left"
        ManeuverKind.SlightRight -> "slight_right"
        ManeuverKind.Right -> "right"
        ManeuverKind.SharpRight -> "sharp_right"
        ManeuverKind.UTurn -> "uturn"
        ManeuverKind.Roundabout -> "roundabout"
        ManeuverKind.Arrive -> "arrive"
    }

    /** Only letters the display's font has (plain ASCII), and not too long. */
    fun screenText(text: String): String {
        val plain = text.filter { it.code in 32..126 }.replace(Regex(" {2,}"), " ").trim()
        return if (plain.length <= MAX_TEXT) plain else plain.take(MAX_TEXT - 3).trimEnd() + "..."
    }
}
