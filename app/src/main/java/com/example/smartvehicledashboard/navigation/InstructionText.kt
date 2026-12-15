package com.example.smartvehicledashboard.navigation

/** Turns OSRM's manoeuvre codes into words to show and speak, and an arrow shape. */
object InstructionText {

    /** Manoeuvres that need no instruction: carrying straight on, or leaving a roundabout. */
    fun isMinor(type: String, modifier: String?): Boolean =
        ((type == "new name" || type == "continue") && (modifier == null || modifier == "straight")) ||
            type == "exit roundabout" ||
            type == "exit rotary" ||
            type == "notification"

    /** For example "Turn left onto Avinashi Road" or "At the roundabout, take the second exit". */
    fun build(type: String, modifier: String?, road: String, exit: Int?): String {
        val direction = when (modifier) {
            "left" -> "left"
            "right" -> "right"
            "slight left" -> "slightly left"
            "slight right" -> "slightly right"
            "sharp left" -> "sharply left"
            "sharp right" -> "sharply right"
            else -> null
        }

        val action = when (type) {
            "depart" -> "Start your journey"
            "arrive" -> "Your destination is ahead"
            "turn" -> when {
                modifier == "uturn" -> "Make a U-turn"
                direction != null -> "Turn $direction"
                else -> "Continue straight"
            }
            "end of road" -> if (direction != null) "Turn $direction at the end of the road" else "Continue straight"
            "fork" -> when {
                modifier?.contains("left") == true -> "Keep left at the fork"
                modifier?.contains("right") == true -> "Keep right at the fork"
                else -> "Continue at the fork"
            }
            "merge" -> "Merge"
            "on ramp" -> "Take the ramp"
            "off ramp" -> "Take the exit"
            "roundabout", "rotary", "roundabout turn" ->
                if (exit != null) "At the roundabout, take the ${ordinal(exit)} exit" else "Enter the roundabout"
            "continue", "new name" -> "Continue straight"
            else -> direction?.let { "Turn $it" } ?: "Continue straight"
        }

        return if (road.isNotBlank() && type != "arrive" && type != "depart") "$action onto $road" else action
    }

    /** The arrow to draw for a manoeuvre. */
    fun kind(type: String, modifier: String?): ManeuverKind = when {
        type == "depart" -> ManeuverKind.Depart
        type == "arrive" -> ManeuverKind.Arrive
        type == "roundabout" || type == "rotary" || type == "roundabout turn" -> ManeuverKind.Roundabout
        modifier == "uturn" -> ManeuverKind.UTurn
        modifier == "sharp left" -> ManeuverKind.SharpLeft
        modifier == "left" -> ManeuverKind.Left
        modifier == "slight left" -> ManeuverKind.SlightLeft
        modifier == "sharp right" -> ManeuverKind.SharpRight
        modifier == "right" -> ManeuverKind.Right
        modifier == "slight right" -> ManeuverKind.SlightRight
        else -> ManeuverKind.Straight
    }

    fun ordinal(n: Int): String = when (n) {
        1 -> "first"
        2 -> "second"
        3 -> "third"
        4 -> "fourth"
        5 -> "fifth"
        6 -> "sixth"
        else -> "${n}th"
    }
}
