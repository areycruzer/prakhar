package org.prakhar.field.ar

import android.content.Context
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Coordinates2d
import com.google.ar.core.HitResult
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.NotTrackingException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.abs

internal enum class CourtState(val message: String, val hasAnchor: Boolean = false) {
    SCAN("Aim at a textured floor. Move the phone slowly sideways in good light."),
    READY("Confirm the ring is on the floor. Aim with the center of the screen."),
    PLACED("Align the reticle with a separate mark measured 50 cm from the target center.", true),
    CHECK_AREA("The floor area under the ring needs more scanning. Move slowly, then retry the check.", true),
    CHECK_MISSED("The 50 cm check did not pass. Aim at the measured mark and retry.", true),
    VERIFIED("50 cm check passed. Keep one athlete and both feet visible.", true),
    LOST("Tracking paused. Return to the previous view and check the target again.", true),
    STOPPED("Target lost. Reset and scan the floor again.", true),
    ERROR("The AR view stopped. Retry or return to the standard camera.")
}

/** Only the GL thread touches a running session. The activity pauses GL before changing sessions. */
internal class CourtRenderer(
    context: Context,
    private val notify: (CourtState) -> Unit,
    private val readout: (AthleteReadout) -> Unit
) : GLSurfaceView.Renderer {
    private enum class Action { PLACE, CHECK, RESET }
    private val pipeline = CourtPosePipeline(context)
    private var proposals = EntryProposals()
    private val identity = TorsoContinuity()
    private val latestReview = AtomicReference<SpatialReview?>()
    private var firstVerifiedFrame: Long? = null
    private var lastReadout: AthleteReadout? = null
    private var lastPoseFrame = 0L
    private var checkMissed = false
    private var witness: Anchor? = null
    private var surfacePlane: Plane? = null
    private var cameraTracked = false
    private var poseProgram = 0
    private val pending = AtomicReference<Action?>(null)
    private var session: Session? = null
    private var anchor: Anchor? = null
    private var state: CourtState? = null
    private var texture = 0
    private var background = 0
    private var indicator = 0
    private var rotation = 0
    private var width = 0
    private var height = 0
    private var configure = true
    private val corners = floats(floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f))
    private val uv = floats(FloatArray(8))
    private val skeleton = floats(FloatArray(BONES.size * 4))
    private val joints = floats(FloatArray(33 * 2))
    private val reticle = floats(floatArrayOf(-.019f, 0f, .019f, 0f, 0f, -.014f, 0f, .014f))
    private val ring = floats(FloatArray(65 * 4) { index ->
        val angle = (index / 4) * PI / 32
        val radius = if (index % 4 < 2) TARGET_RADIUS_M.toDouble() - .04 else TARGET_RADIUS_M.toDouble()
        (radius * if (index % 2 == 0) cos(angle) else sin(angle)).toFloat()
    })
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val modelView = FloatArray(16)
    private val matrix = FloatArray(16)

    fun requestPlacement() = pending.set(Action.PLACE)
    fun requestReset() = pending.set(Action.RESET)
    fun requestCheck() = pending.set(Action.CHECK)
    fun spatialReview(): SpatialReview? = latestReview.get()
    fun releasePose() = pipeline.close()

    fun attach(current: Session, displayRotation: Int) {
        session = current
        rotation = displayRotation
        configure = true
        pending.set(null)
        state = null
        cameraTracked = false
        resetPoseObservations()
        clearWitness()
    }

    fun detach() {
        resetTarget()
        session = null
    }

    private fun resetPoseObservations() {
        pipeline.invalidate()
        identity.reset()
        proposals.gap()
        lastPoseFrame = 0L
    }

    private fun clearWitness() {
        witness?.detach()
        witness = null
        proposals.gap()
    }

    private fun invalidateFloorCheck() {
        if (witness != null) {
            clearWitness()
            resetPoseObservations()
        }
    }

    private fun resetTarget() {
        clearWitness()
        anchor?.detach()
        anchor = null
        surfacePlane = null
        proposals = EntryProposals()
        latestReview.set(null)
        firstVerifiedFrame = null
        checkMissed = false
        resetPoseObservations()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        configure = true
        texture = 0
        try {
            background = program(
                "attribute vec2 pos, uv; varying mediump vec2 tex; void main(){gl_Position=vec4(pos,0.,1.); tex=uv;}",
                "#extension GL_OES_EGL_image_external : require\n" +
                    "precision mediump float; uniform samplerExternalOES video; varying mediump vec2 tex;" +
                    "void main(){gl_FragColor=texture2D(video,tex);}"
            )
            indicator = program(
                "attribute vec2 pos; uniform mat4 mvp; void main(){gl_Position=mvp*vec4(pos.x,0.,pos.y,1.);}",
                "precision mediump float; uniform vec4 color; void main(){gl_FragColor=color;}"
            )
            poseProgram = program(
                "attribute vec2 pos; void main(){gl_Position=vec4(pos,0.,1.); gl_PointSize=11.;}",
                "precision mediump float; uniform vec4 color; uniform bool dot;" +
                    "void main(){if(dot && distance(gl_PointCoord,vec2(.5))>.5) discard; gl_FragColor=color;}"
            )
            val names = IntArray(1)
            glGenTextures(1, names, 0)
            texture = names[0]
            glBindTexture(GL_TEXTURE_EXTERNAL_OES, texture)
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        } catch (_: IllegalStateException) {
            texture = 0
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        glViewport(0, 0, w, h)
        configure = true
    }

    override fun onDrawFrame(gl: GL10?) {
        val current = session ?: return
        glClear(GL_COLOR_BUFFER_BIT)
        if (texture == 0 || state == CourtState.ERROR) return report(CourtState.ERROR)
        if (width <= 0 || height <= 0) return
        try {
            if (configure) {
                current.setCameraTextureName(texture)
                current.setDisplayGeometry(rotation, width, height)
            }
            val frame = current.update()
            if (frame.timestamp == 0L) return
            if (configure || frame.hasDisplayGeometryChanged()) {
                resetPoseObservations()
                corners.rewind()
                uv.rewind()
                frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
                    corners, Coordinates2d.TEXTURE_NORMALIZED, uv)
                configure = false
            }
            drawVideo()
            val floor = updateTarget(frame)
            if (frame.camera.trackingState != TrackingState.TRACKING) {
                trackingInterrupted()
                return
            }
            cameraTracked = true
            drawAthlete(frame, floor)
            pipeline.offer(frame, floor?.targetPose?.inverse()?.compose(frame.camera.pose))
        } catch (_: NotTrackingException) {
            trackingInterrupted()
            report(if (anchor != null) CourtState.LOST else CourtState.SCAN)
        } catch (_: Exception) {
            report(CourtState.ERROR)
        }
    }

    private data class VerifiedFloor(val targetPose: Pose, val plane: Plane)

    private fun trackingInterrupted() {
        if (cameraTracked) {
            resetPoseObservations()
            clearWitness()
        }
        cameraTracked = false
        publish(AthleteReadout("Athlete overlay paused", proposals.entriesMillis.size))
    }

    private fun updateTarget(frame: Frame): VerifiedFloor? {
        val action = pending.getAndSet(null)
        if (action == Action.RESET) resetTarget()
        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) {
            report(if (anchor == null) CourtState.SCAN else CourtState.LOST)
            return null
        }
        val target = anchor
        if (target == null) {
            val hit = floorHit(frame)
            if (hit == null) {
                report(CourtState.SCAN)
                return null
            }
            if (action == Action.PLACE) {
                anchor = hit.createAnchor()
                surfacePlane = hit.trackable as Plane
            }
            drawRing(camera, hit.hitPose, verified = false)
            drawReticle()
            report(if (anchor == null) CourtState.READY else CourtState.PLACED)
            return null
        }
        if (target.trackingState != TrackingState.TRACKING) {
            invalidateFloorCheck()
            report(if (target.trackingState == TrackingState.STOPPED) CourtState.STOPPED else CourtState.LOST)
            return null
        }
        val targetPose = target.pose
        val plane = surfacePlane?.resolved()
        if (plane == null || plane.trackingState != TrackingState.TRACKING ||
            !plane.isPoseInPolygon(targetPose) || abs(plane.centerPose.inverse().compose(targetPose).ty()) > .035f
        ) {
            invalidateFloorCheck()
            report(CourtState.LOST)
            return null
        }
        val inverse = targetPose.inverse()
        val wholeTargetInPlane = (0 until 8).all { index ->
            val angle = index * PI / 4
            val position = targetPose.transformPoint(floatArrayOf(
                TARGET_RADIUS_M * cos(angle).toFloat(), 0f, TARGET_RADIUS_M * sin(angle).toFloat()
            ))
            plane.isPoseInPolygon(Pose.makeTranslation(position))
        }
        if (action == Action.CHECK) {
            clearWitness()
            resetPoseObservations()
            val hit = floorHit(frame)
            val valid = wholeTargetInPlane && hit != null && (hit.trackable as Plane).resolved() == plane &&
                isFloorCheckValid(inverse.compose(hit.hitPose).translation.point())
            if (valid) {
                witness = hit!!.createAnchor()
                if (firstVerifiedFrame == null) firstVerifiedFrame = frame.timestamp
                checkMissed = false
            } else checkMissed = true
        }
        val proof = witness
        val verified = wholeTargetInPlane && proof != null && proof.trackingState == TrackingState.TRACKING &&
            plane.isPoseInPolygon(proof.pose) && isFloorCheckValid(inverse.compose(proof.pose).translation.point())
        if (proof != null && !verified) {
            clearWitness()
            resetPoseObservations()
            checkMissed = true
        }
        drawRing(camera, targetPose, verified)
        if (!verified) drawReticle()
        report(when {
            verified -> CourtState.VERIFIED
            checkMissed && !wholeTargetInPlane -> CourtState.CHECK_AREA
            checkMissed -> CourtState.CHECK_MISSED
            else -> CourtState.PLACED
        })
        return if (verified) VerifiedFloor(targetPose, plane) else null
    }

    private fun floorHit(frame: Frame): HitResult? = frame.hitTest(width / 2f, height / 2f).firstOrNull {
        val plane = it.trackable as? Plane
        plane != null && plane.trackingState == TrackingState.TRACKING &&
            plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
            plane.isPoseInPolygon(it.hitPose) && it.hitPose.ty() < frame.camera.pose.ty() - .1f
    }

    private fun Plane.resolved(): Plane {
        var current = this
        while (true) current = current.subsumedBy ?: return current
    }

    private fun drawAthlete(frame: Frame, floor: VerifiedFloor?) {
        val pose = pipeline.result.get()
        val movement = pose?.let { frame.camera.pose.inverse().compose(it.cameraPose) }
        if (pose == null || movement == null || !pipeline.isCurrent(pose) ||
            !isPoseFresh(frame.timestamp, pose.frameNanos, movement.translation.point().length(), movement.rotationQuaternion[3])
        ) {
            proposals.gap()
            publish(AthleteReadout(
                if (pipeline.failed.get()) "Pose analysis unavailable. Reopen this view to retry." else "Finding a visible athlete…",
                proposals.entriesMillis.size
            ))
            return
        }
        if (pose.sample.multiple) {
            proposals.gap()
            publish(AthleteReadout("Multiple athletes detected. Clear the frame.", proposals.entriesMillis.size))
            return
        }
        val torso = TORSO.mapNotNull(pose::rawJoint)
        if (torso.size < 3) {
            proposals.gap()
            publish(AthleteReadout("Isolate one athlete and keep shoulders and hips in view.", proposals.entriesMillis.size))
            return
        }
        drawSkeleton(pose)
        val nearTarget = if (floor != null) footEntry(pose, floor) else null
        if (floor == null) proposals.gap()
        else if (pose.frameNanos != lastPoseFrame) {
            val origin = firstVerifiedFrame ?: pose.frameNanos
            val time = (pose.frameNanos - origin) / 1_000_000L
            if (!identity.accept(torso, time)) proposals.gap()
            val earlierCount = proposals.entriesMillis.size
            proposals.observe(time, nearTarget)
            if (proposals.entriesMillis.size > earlierCount) {
                latestReview.set(SpatialReview(origin, proposals.entriesMillis.toList()))
            }
            lastPoseFrame = pose.frameNanos
        }
        val hint = when {
            floor == null -> "Athlete visible · complete the floor check"
            nearTarget == null -> "Projection withheld · expose both feet inside the checked area"
            nearTarget -> "Foot projection inside target"
            else -> "Foot projection outside target"
        }
        publish(AthleteReadout(hint, proposals.entriesMillis.size))
    }

    private fun footEntry(pose: CourtPose, floor: VerifiedFloor): Boolean? {
        val camera = pose.cameraInTarget ?: return null
        val projected = ArrayList<Boolean>(2)
        for ((heel, toe) in FEET) {
            val a = pose.rawJoint(heel) ?: return null
            val b = pose.rawJoint(toe) ?: return null
            val midpoint = ImagePoint((a.x+b.x)/2f, (a.y+b.y)/2f)
            val direction = camera.rotateVector(pose.intrinsics.ray(midpoint).array()).point()
            val hit = projectToFloor(camera.translation.point(), direction) ?: return null
            val world = floor.targetPose.transformPoint(hit.array())
            if (!floor.plane.isPoseInPolygon(Pose.makeTranslation(world))) return null
            projected.add(insideTarget(hit) ?: return null)
        }
        return projected.any { it }
    }

    private fun FloatArray.point() = FloorPoint(this[0], this[1], this[2])
    private fun FloorPoint.array() = floatArrayOf(x, y, z)

    private fun drawSkeleton(pose: CourtPose) {
        val viewport = Array<ImagePoint?>(33) { index ->
            pose.rawJoint(index)?.let(pose.imageMap::apply)
        }
        skeleton.clear()
        joints.clear()
        viewport.filterNotNull().forEach { joints.put(it.x).put(it.y) }
        for ((first, second) in BONES) {
            val a = viewport[first] ?: continue
            val b = viewport[second] ?: continue
            skeleton.put(a.x).put(a.y).put(b.x).put(b.y)
        }
        val segmentVertices = skeleton.position() / 2
        val jointVertices = joints.position() / 2
        glUseProgram(poseProgram)
        glUniform4f(glGetUniformLocation(poseProgram, "color"), .75f, .98f, .38f, 1f)
        val dot = glGetUniformLocation(poseProgram, "dot")
        glUniform1i(dot, 0)
        glLineWidth(3f)
        glDrawArraysWrapped(skeleton, GL_LINES, segmentVertices)
        glUniform1i(dot, 1)
        glDrawArraysWrapped(joints, GL_POINTS, jointVertices)
    }

    private fun drawReticle() {
        glUseProgram(poseProgram)
        glUniform1i(glGetUniformLocation(poseProgram, "dot"), 0)
        glUniform4f(glGetUniformLocation(poseProgram, "color"), .25f, .93f, 1f, 1f)
        glLineWidth(2f)
        glDrawArraysWrapped(reticle, GL_LINES, 4)
    }

    private fun glDrawArraysWrapped(buffer: FloatBuffer, mode: Int, count: Int) {
        val attr = attribute(poseProgram, "pos", buffer)
        glDrawArrays(mode, 0, count)
        glDisableVertexAttribArray(attr)
    }

    private fun publish(next: AthleteReadout) {
        if (lastReadout != next) {
            lastReadout = next
            readout(next)
        }
    }

    private fun drawVideo() {
        glUseProgram(background)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_EXTERNAL_OES, texture)
        glUniform1i(glGetUniformLocation(background, "video"), 0)
        val pos = attribute(background, "pos", corners)
        val coords = attribute(background, "uv", uv)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisableVertexAttribArray(coords)
        glDisableVertexAttribArray(pos)
    }

    private fun drawRing(camera: Camera, pose: Pose, verified: Boolean) {
        camera.getProjectionMatrix(projection, 0, .05f, 100f)
        camera.getViewMatrix(view, 0)
        pose.toMatrix(model, 0)
        Matrix.multiplyMM(modelView, 0, view, 0, model, 0)
        Matrix.multiplyMM(matrix, 0, projection, 0, modelView, 0)
        glUseProgram(indicator)
        glUniformMatrix4fv(glGetUniformLocation(indicator, "mvp"), 1, false, matrix, 0)
        val color = glGetUniformLocation(indicator, "color")
        if (verified) glUniform4f(color, .75f, .98f, .38f, 1f)
        else glUniform4f(color, .25f, .9f, 1f, 1f)
        val pos = attribute(indicator, "pos", ring)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, ring.capacity() / 2)
        glDisableVertexAttribArray(pos)
    }

    private fun report(next: CourtState) {
        if (state != next) {
            state = next
            notify(next)
        }
    }

    private fun attribute(program: Int, name: String, data: FloatBuffer): Int {
        val location = glGetAttribLocation(program, name)
        data.rewind()
        glEnableVertexAttribArray(location)
        glVertexAttribPointer(location, 2, GL_FLOAT, false, 0, data)
        return location
    }

    private fun program(vertex: String, fragment: String): Int {
        val id = glCreateProgram()
        fun attachShader(type: Int, text: String) {
            val shader = glCreateShader(type)
            glShaderSource(shader, text)
            glCompileShader(shader)
            val status = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
            check(status[0] == GL_TRUE) { glGetShaderInfoLog(shader) }
            glAttachShader(id, shader)
            glDeleteShader(shader)
        }
        attachShader(GL_VERTEX_SHADER, vertex)
        attachShader(GL_FRAGMENT_SHADER, fragment)
        glLinkProgram(id)
        val status = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, status, 0)
        check(status[0] == GL_TRUE) { glGetProgramInfoLog(id) }
        return id
    }

    companion object {
        private val BONES = listOf(
            11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16,
            11 to 23, 12 to 24, 23 to 24, 23 to 25, 25 to 27, 24 to 26, 26 to 28,
            27 to 29, 29 to 31, 28 to 30, 30 to 32
        )
        private val TORSO = listOf(11, 12, 23, 24)
        private val FEET = listOf(29 to 31, 30 to 32)
    }

    private fun floats(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply { put(values); rewind() }
}

internal data class AthleteReadout(val message: String, val proposals: Int)

internal data class SpatialReview(val startNanos: Long, val eventsMillis: List<Long>)
