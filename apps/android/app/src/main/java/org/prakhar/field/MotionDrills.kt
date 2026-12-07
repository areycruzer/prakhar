package org.prakhar.field

/** Persisted indices 0–5 predate profile filtering. Append new modes without renumbering history. */
internal data class MotionDrill(val id: String?, val name: String, val focus: String)
internal val motionDrills = listOf(
    MotionDrill("badminton", "Badminton", "Return to base"),
    MotionDrill("athletics", "Athletics", "Step into a zone"),
    MotionDrill("football", "Football", "Footwork review"),
    MotionDrill("cricket", "Cricket", "Foot placement"),
    MotionDrill(null, "Squat check", "Knee bend cycles"),
    MotionDrill(null, "Samarth", "Upper-body review"),
    MotionDrill("hockey", "Hockey", "Stance changes"),
    MotionDrill("swimming", "Swimming", "Dryland rehearsal"),
    MotionDrill("volleyball", "Volleyball", "Reception stance"),
    MotionDrill("gymnastics", "Gymnastics", "Transition review"),
    MotionDrill("table-tennis", "Table tennis", "Return stance"),
    MotionDrill("basketball", "Basketball", "Landing review"),
    MotionDrill("kabaddi", "Kabaddi", "Footwork review"),
    MotionDrill("handball", "Handball", "Stride review")
)
internal fun availableDrills(selected: Set<String>?) = motionDrills.indices.filter {
    val id = motionDrills[it].id
    id == null || selected == null || id in selected
}.sortedBy { motionDrills[it].id == null }
