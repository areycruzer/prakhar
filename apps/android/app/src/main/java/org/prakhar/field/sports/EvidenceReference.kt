package org.prakhar.field.sports

internal data class MotionEvidence(val id: String, val elapsedMs: Long)

private val archiveReference = Regex(
    "Motion review ([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}) · ([0-9]{1,10}) ms"
)

internal fun motionEvidence(text: String): MotionEvidence? {
    val (id, time) = archiveReference.matchEntire(text.trim())?.destructured ?: return null
    val elapsed = time.toLongOrNull() ?: return null
    return MotionEvidence(id, elapsed)
}
