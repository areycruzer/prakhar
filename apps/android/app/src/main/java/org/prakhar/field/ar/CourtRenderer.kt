package org.prakhar.field.ar

import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Coordinates2d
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

internal enum class CourtState(val message: String, val hasAnchor: Boolean = false) {
    SCAN("Aim at a textured floor. Move the phone slowly sideways in good light."),
    READY("Confirm the ring is on the floor. Aim with the center of the screen."),
    PLACED("Target anchored. Move the phone slowly and check it against a court marking.", true),
    LOST("Tracking paused. Return to the previous view and check the target again.", true),
    STOPPED("Target lost. Reset and scan the floor again.", true),
    ERROR("The AR view stopped. Retry or return to the standard camera.")
}

/** Only the GL thread touches a running session. The activity pauses GL before changing sessions. */
internal class CourtRenderer(private val notify: (CourtState) -> Unit) : GLSurfaceView.Renderer {
    private enum class Action { PLACE, RESET }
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
    private val ring = floats(FloatArray(65 * 4) { index ->
        val angle = (index / 4) * PI / 32
        val radius = if (index % 4 < 2) 0.21 else 0.25
        (radius * if (index % 2 == 0) cos(angle) else sin(angle)).toFloat()
    })
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val modelView = FloatArray(16)
    private val matrix = FloatArray(16)

    fun requestPlacement() = pending.set(Action.PLACE)
    fun requestReset() = pending.set(Action.RESET)

    fun attach(current: Session, displayRotation: Int) {
        session = current
        rotation = displayRotation
        configure = true
        pending.set(null)
        state = null
    }

    fun detach() {
        anchor?.detach()
        anchor = null
        session = null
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
                corners.rewind()
                uv.rewind()
                frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
                    corners, Coordinates2d.TEXTURE_NORMALIZED, uv)
                configure = false
            }
            drawVideo()
            updateTarget(frame)
        } catch (_: NotTrackingException) {
            report(if (anchor != null) CourtState.LOST else CourtState.SCAN)
        } catch (_: Exception) {
            report(CourtState.ERROR)
        }
    }

    private fun updateTarget(frame: Frame) {
        val action = pending.getAndSet(null)
        if (action == Action.RESET) {
            anchor?.detach()
            anchor = null
        }
        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) {
            return report(if (anchor == null) CourtState.SCAN else CourtState.LOST)
        }
        anchor?.let { target ->
            when (target.trackingState) {
                TrackingState.TRACKING -> {
                    drawRing(camera, target.pose, true)
                    report(CourtState.PLACED)
                }
                TrackingState.STOPPED -> report(CourtState.STOPPED)
                else -> report(CourtState.LOST)
            }
            return
        }
        val hit = frame.hitTest(width / 2f, height / 2f).firstOrNull {
            val plane = it.trackable as? Plane
            plane != null && plane.trackingState == TrackingState.TRACKING &&
                plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                plane.isPoseInPolygon(it.hitPose) && it.hitPose.ty() < camera.pose.ty()
        } ?: return report(CourtState.SCAN)
        if (action == Action.PLACE) anchor = hit.createAnchor()
        drawRing(camera, hit.hitPose, anchor != null)
        report(if (anchor == null) CourtState.READY else CourtState.PLACED)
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

    private fun drawRing(camera: Camera, pose: Pose, placed: Boolean) {
        camera.getProjectionMatrix(projection, 0, .05f, 100f)
        camera.getViewMatrix(view, 0)
        pose.toMatrix(model, 0)
        Matrix.multiplyMM(modelView, 0, view, 0, model, 0)
        Matrix.multiplyMM(matrix, 0, projection, 0, modelView, 0)
        glUseProgram(indicator)
        glUniformMatrix4fv(glGetUniformLocation(indicator, "mvp"), 1, false, matrix, 0)
        val color = glGetUniformLocation(indicator, "color")
        if (placed) glUniform4f(color, .75f, .98f, .38f, 1f)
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

    private fun floats(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply { put(values); rewind() }
}
