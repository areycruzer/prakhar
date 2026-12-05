package org.prakhar.field.ar

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.text.Html
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import org.prakhar.field.ink
import org.prakhar.field.lime
import org.prakhar.field.soft
import kotlin.math.roundToInt

/** An independent AR camera owner. No screen-space positions travel back into CameraX. */
class CourtActivity : ComponentActivity() {
    private val Int.dp get() = (this * resources.displayMetrics.density).roundToInt()
    private lateinit var surface: GLSurfaceView
    private lateinit var renderer: CourtRenderer
    private lateinit var hint: TextView
    private lateinit var status: TextView
    private lateinit var action: Button
    private var session: Session? = null
    private var resumed = false
    private var requested = false
    private var installRequested = false
    private var checking = false
    private var rendering = false
    private var mode = CourtState.SCAN
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startIfReady() else unavailable("Camera permission declined. Clip import is still available.")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        installRequested = state?.getBoolean("installRequested") == true
        requested = state?.getBoolean("requested") == true
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 10.dp, 16.dp, 16.dp)
            setBackgroundColor(ink)
        }
        val header = LinearLayout(this)
        header.addView(label("AR  /  Court setup", 20, lime), LinearLayout.LayoutParams(0, -1, 1f))
        header.addView(button("Back", false) { finish() }, LinearLayout.LayoutParams(80.dp, -1))
        layout.addView(header, LinearLayout.LayoutParams(-1, 48.dp))
        renderer = CourtRenderer { next ->
            runOnUiThread {
                if (rendering && resumed) {
                    if (next == CourtState.ERROR) unavailable(next.message)
                    else update(next)
                }
            }
        }
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            onPause()
            visibility = View.INVISIBLE
        }
        val camera = FrameLayout(this).apply { setBackgroundColor(Color.rgb(21, 35, 35)) }
        camera.addView(surface)
        hint = label("Place a virtual target on the court.\n\nClear the floor, then aim down and slowly move the phone sideways. No recording or distance measurement.", 17, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setPadding(20.dp, 0, 20.dp, 0)
        }
        camera.addView(hint)
        layout.addView(camera, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 14.dp })
        status = label("Optional AR • Targets last for this session only.", 14, Color.WHITE)
        status.setPadding(0, 10.dp, 0, 10.dp)
        status.minHeight = 64.dp
        layout.addView(status)
        action = button("Start AR", true) {
            if (rendering) {
                if (mode == CourtState.READY) renderer.requestPlacement()
                else if (mode.hasAnchor) renderer.requestReset()
            } else {
                requested = true
                if (hasPermission()) startIfReady() else permission.launch(Manifest.permission.CAMERA)
            }
        }
        layout.addView(action, LinearLayout.LayoutParams(-1, 52.dp))
        layout.addView(label("", 12, soft).apply {
            setPadding(0, 10.dp, 0, 0)
            text = Html.fromHtml(
                "This mode uses Google's <a href='https://play.google.com/store/apps/details?id=com.google.ar.core'>Google Play Services for AR</a>. " +
                    "Google's handling of data is governed by its <a href='https://policies.google.com/privacy'>Privacy Policy</a>.",
                Html.FROM_HTML_MODE_LEGACY
            )
            setLinkTextColor(lime)
            movementMethod = LinkMovementMethod.getInstance()
        })
        setContentView(layout)
    }

    private fun label(value: String, size: Int, color: Int) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        gravity = Gravity.CENTER_VERTICAL
        setTextColor(color)
        if (size >= 20) typeface = Typeface.DEFAULT_BOLD
    }

    private fun button(value: String, primary: Boolean, click: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setTextColor(if (primary) ink else Color.WHITE)
        background = GradientDrawable().apply {
            setColor(if (primary) lime else Color.rgb(34, 49, 49))
            cornerRadius = 14.dp.toFloat()
        }
        setOnClickListener { click() }
    }

    private fun hasPermission() =
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startIfReady() {
        if (!resumed || !requested || rendering || checking || !hasPermission()) return
        if (session != null) return resumeCamera()
        checking = true
        action.isEnabled = false
        status.text = "Checking this phone for AR support…"
        ArCoreApk.getInstance().checkAvailabilityAsync(this) { availability ->
            runOnUiThread {
                checking = false
                if (!resumed || !requested || isFinishing || isDestroyed) return@runOnUiThread
                when {
                    availability.isSupported -> prepareSession()
                    availability.isUnknown -> unavailable("Cannot confirm AR support. Check connectivity or use the camera.")
                    else -> unavailable("This device does not support ARCore. Use a fixed camera target instead.")
                }
            }
        }
    }

    private fun prepareSession() {
        try {
            if (ArCoreApk.getInstance().requestInstall(this, !installRequested) ==
                ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                installRequested = true
                status.text = "Waiting for Google Play Services for AR…"
                return
            }
            val next = Session(this)
            session = next
            next.configure(Config(next).apply {
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                cloudAnchorMode = Config.CloudAnchorMode.DISABLED
                geospatialMode = Config.GeospatialMode.DISABLED
            })
            resumeCamera()
        } catch (_: UnavailableUserDeclinedInstallationException) {
            unavailable("AR service installation declined. The standard camera still works.")
        } catch (_: Exception) {
            unavailable("AR setup failed. Check Google Play Services for AR, or return to the camera.")
        }
    }

    @Suppress("DEPRECATION")
    private fun resumeCamera() {
        val current = session ?: return
        try {
            current.resume()
            renderer.attach(current, windowManager.defaultDisplay.rotation)
            update(CourtState.SCAN)
            rendering = true
            surface.visibility = View.VISIBLE
            hint.visibility = View.GONE
            surface.onResume()
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } catch (_: CameraNotAvailableException) {
            unavailable("Camera busy. Close other camera apps, then retry.")
        } catch (_: Exception) {
            unavailable("Camera unavailable. Check permission and AR services, then retry.")
        }
    }

    private fun update(next: CourtState) {
        mode = next
        status.text = next.message
        action.isEnabled = next == CourtState.READY || next.hasAnchor
        action.alpha = if (action.isEnabled) 1f else .55f
        action.text = when {
            next.hasAnchor -> "Reset target"
            next == CourtState.READY -> "Place target"
            else -> "Looking for floor…"
        }
    }

    private fun stopCamera() {
        if (!rendering) return
        rendering = false
        surface.onPause()
        session?.pause()
        surface.visibility = View.INVISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun discardSession() {
        val previous = session ?: return
        renderer.detach()
        session = null
        Thread { previous.close() }.start()
    }

    private fun unavailable(message: String) {
        stopCamera()
        discardSession()
        requested = false
        installRequested = false
        hint.visibility = View.VISIBLE
        hint.text = message
        status.text = "Back returns to camera and clip review."
        action.isEnabled = true
        action.alpha = 1f
        action.text = "Try AR again"
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (requested && !hasPermission() && session != null) unavailable("Camera permission was removed.")
        else startIfReady()
    }

    override fun onPause() {
        resumed = false
        stopCamera()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("requested", requested)
        outState.putBoolean("installRequested", installRequested)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        stopCamera()
        discardSession()
        super.onDestroy()
    }
}
