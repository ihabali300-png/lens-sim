package com.ihab.visionlab

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/* Experimental live view. It has its own screen and its own state: closing it leaves the main app exactly as it was. */

/* what the target needs, in dioptres (1 / metres): far, screen at 70 cm, reading at 40 cm */
val LAB_V = floatArrayOf(0f, 1 / .7f, 2.5f)

/* which distance the phone's tilt means; the gap between the two angles stops it flickering */
fun tiltTarget(elev: Float, cur: Int): Int = if (elev < -38f) 2 else if (elev > -22f) 0 else if (cur == 1) 0 else cur

class LabState(val opts: List<Int>, add0: Float, val sv: Boolean = false, val sph: Float = 0f, val cyl: Float = 0f, sel0: Int = 0) {
    // progressive: 0 = plain single vision, then the lenses in opts. single vision: index into opts
    var sel by mutableIntStateOf(sel0)
    var other by mutableIntStateOf(if (sv && opts.size > 1) (sel0 + opts.size - 1) % opts.size else 0)   // lens on the right half
    var split by mutableStateOf(false)
    var dist by mutableIntStateOf(0)           // 0 far, 1 screen, 2 reading
    var auto by mutableStateOf(true)
    var add by mutableFloatStateOf(add0)
    var bare by mutableStateOf(false)          // finger held down: no lens
    var dx by mutableFloatStateOf(0f); var dy by mutableFloatStateOf(0f)
    var fps by mutableIntStateOf(0)
    var heat by mutableIntStateOf(0)
    var error by mutableStateOf<String?>(null)
    var hint by mutableStateOf(true)
    fun lens(k: Int = sel) = if (sv) LENS_SV[opts[k]] else if (k == 0) null else LENS_PAL[opts[k - 1]]
}

/* the numbers the GPU needs, read by the drawing thread */
class LabU(val sv: Boolean, val fac: FloatArray, val tier: FloatArray, val add: Float, val v: Float, val on: Boolean, val dx: Float, val dy: Float,
    val rc: FloatArray = floatArrayOf(30f, 30f), val gk: FloatArray = floatArrayOf(0f, 0f), val bend: FloatArray = floatArrayOf(0f, 0f),
    val split: Boolean = false, val str: Float = 0f, val warp: Float = 0f)
private val BEND = floatArrayOf(1.3f, 1f, .77f, .6f)
fun labU(s: LabState): LabU {
    if (s.sv) {
        val a = s.lens()!!; val b = if (s.split) s.lens(s.other)!! else a
        // a stronger prescription shows more side aberration and more bending
        val m = abs(s.sph) + abs(s.cyl) / 2
        return LabU(true, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 1f), 0f, 0f, !s.bare, s.dx, s.dy,
            floatArrayOf(a.rc, b.rc), floatArrayOf(a.gk, b.gk), floatArrayOf(BEND[a.d], BEND[b.d]), s.split,
            (.6f + .2f * m).coerceIn(.6f, 1.6f), (if (s.sph > 0) -1f else 1f) * abs(s.sph).coerceIn(1f, 6f))
    }
    val t = s.lens()
    return LabU(t == null, floatArrayOf(t?.cf ?: 1f, t?.nf ?: 1f, t?.df ?: 1f), floatArrayOf(t?.gk ?: 0f, BEND[t?.d ?: 0]), s.add, LAB_V[s.dist], !s.bare, s.dx, s.dy)
}

class LiveLabActivity : ComponentActivity(), SensorEventListener {
    private lateinit var st: LabState
    private var gl: LabView? = null
    private var allowed by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok; if (!ok) st.error = L("لازم تسمح بالكاميرا عشان اللايف يشتغل", "Allow the camera to use the live view")
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars())
        }
        val sv = intent.getBooleanExtra("sv", false)
        val range = if (sv) LENS_SV.indices else LENS_PAL.indices
        val opts = (intent.getIntArrayExtra("opts") ?: intArrayOf(0)).filter { it in range }.ifEmpty { listOf(0) }
        st = LabState(opts, if (sv) 0f else intent.getFloatExtra("add", 2f).coerceIn(0f, 3f), sv, intent.getFloatExtra("sph", 0f), intent.getFloatExtra("cyl", 0f),
            intent.getIntExtra("sel", 0).coerceIn(0, if (sv) opts.size - 1 else opts.size))
        if (sv) st.auto = false
        allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!allowed) ask.launch(Manifest.permission.CAMERA)
        setContent {
            VLTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (allowed) AndroidView({ c -> LabView(c, this@LiveLabActivity, st).also { gl = it } }, Modifier.fillMaxSize())
                    val u = labU(st)
                    SideEffect { gl?.let { it.r.u = u; it.requestRender() } }
                    LabUi(st) { finish() }
                }
                LaunchedEffect(Unit) {
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    while (true) {
                        delay(1000)
                        gl?.let { st.fps = it.r.takeFrames() }
                        if (Build.VERSION.SDK_INT >= 29) st.heat = pm.currentThermalStatus
                    }
                }
                LaunchedEffect(Unit) { delay(9000); st.hint = false }
            }
        }
    }

    override fun onResume() {
        super.onResume(); gl?.onResume()
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        (sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }
    override fun onPause() { (getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(this); gl?.onPause(); super.onPause() }
    override fun onDestroy() { gl?.stop(); gl = null; super.onDestroy() }

    private var gz = Float.NaN
    override fun onSensorChanged(e: SensorEvent) {
        val n = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]); if (n < 1f) return
        val z = e.values[2] / n; gz = if (gz.isNaN()) z else gz + (z - gz) * .2f
        // the back camera looks along -z: the flatter the phone, the further down it looks
        if (st.auto) { val t = tiltTarget(-Math.toDegrees(asin(gz.coerceIn(-1f, 1f).toDouble())).toFloat(), st.dist); if (t != st.dist) st.dist = t }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    companion object {
        /* opens on the lens shown in the app; the pinned ones are what the arrows and chips go through */
        fun open(ctx: Context, st: AppState) {
            val pinned = if (st.shortlist) st.pins.toList() else emptyList()
            val opts: List<Int>; val sel: Int
            if (st.sv) { opts = pinned.ifEmpty { LENS_SV.indices.toList() }.sorted(); sel = opts.indexOf(st.i).coerceAtLeast(0) }
            else { opts = if (pinned.isNotEmpty()) pinned else listOf(0, st.i, 8).distinct().sorted(); sel = opts.indexOf(st.i) + 1 }
            try {
                ctx.startActivity(Intent(ctx, LiveLabActivity::class.java).putExtra("opts", opts.toIntArray()).putExtra("sel", sel).putExtra("sv", st.sv)
                    .putExtra("add", st.rx.add).putExtra("sph", st.rx.sph).putExtra("cyl", st.rx.cyl))
            } catch (_: Exception) {}
        }
    }
}

/* ---------- camera + GPU ---------- */
class LabView(ctx: Context, private val act: ComponentActivity, private val st: LabState) : GLSurfaceView(ctx) {
    val r = LabRenderer(this) { startCamera() }
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var dead = false

    init { setEGLContextClientVersion(3); preserveEGLContextOnPause = true; setRenderer(r); renderMode = RENDERMODE_WHEN_DIRTY }

    fun fail(e: Throwable) { post { st.error = L("اللايف ما اشتغلش على الموبايل ده", "The live view didn't start on this phone") + " (${e.message?.take(80)})" } }

    /* called when the GPU side is ready (again after the GPU context was lost) */
    private fun startCamera() {
        val main = ContextCompat.getMainExecutor(context)
        main.execute {
            if (dead) return@execute
            val fut = ProcessCameraProvider.getInstance(context)
            fut.addListener({
                try {
                    if (dead) return@addListener
                    val p = fut.get(); provider = p
                    preview?.let { p.unbind(it) }
                    val sel = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(ResolutionStrategy(android.util.Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
                    val pv = Preview.Builder().setResolutionSelector(sel).build()
                    pv.setSurfaceProvider(main) { req -> queueEvent { r.newCamera(req) } }
                    p.bindToLifecycle(act, CameraSelector.DEFAULT_BACK_CAMERA, pv)
                    preview = pv; r.focal = focalRatio(context); st.error = null
                } catch (e: Exception) { fail(e) }
            }, main)
        }
    }
    /* only our own use case is released, the main app's camera is left alone */
    fun stop() { dead = true; try { preview?.let { provider?.unbind(it) } } catch (_: Exception) {}; preview = null }
}

/* focal length of the back camera, relative to the long side of the picture */
private fun focalRatio(ctx: Context): Float = try {
    val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val c = cm.cameraIdList.map { cm.getCameraCharacteristics(it) }.first { it.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    val f = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first(); val s = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    (f / max(s.width, s.height)).coerceIn(.45f, 1.2f)
} catch (_: Exception) { .72f }

class LabRenderer(private val view: LabView, private val onReady: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var u: LabU? = null
    @Volatile var focal = .72f
    @Volatile private var frames = 0
    fun takeFrames(): Int { val f = frames; frames = 0; return f }

    private var pCam = 0; private var pDown = 0; private var pLens = 0
    private val tex = IntArray(6); private val fbo = IntArray(6); private val tw = IntArray(6); private val th = IntArray(6)
    private var W = 0; private var H = 0; private var ok = false
    private var cam: SurfaceTexture? = null; private var camTex = 0; private var camW = 1920; private var camH = 1080
    private val fresh = java.util.concurrent.atomic.AtomicBoolean(false)
    private var hasPic = false
    private val m = FloatArray(16)
    private var vNow = Float.NaN; private var tLast = 0L
    private val loc = HashMap<Pair<Int, String>, Int>()
    private fun l(p: Int, n: String) = loc.getOrPut(p to n) { GLES30.glGetUniformLocation(p, n) }

    private fun prog(fs: String): Int {
        val p = GLES30.glCreateProgram(); val ok = IntArray(1)
        for ((t, s) in listOf(GLES30.GL_VERTEX_SHADER to LabGl.VERT, GLES30.GL_FRAGMENT_SHADER to fs)) {
            val h = GLES30.glCreateShader(t); GLES30.glShaderSource(h, s); GLES30.glCompileShader(h)
            GLES30.glGetShaderiv(h, GLES30.GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("shader: " + GLES30.glGetShaderInfoLog(h))
            GLES30.glAttachShader(p, h); GLES30.glDeleteShader(h)
        }
        GLES30.glLinkProgram(p); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
        return p
    }
    private fun texPar(target: Int) {
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        ok = false; loc.clear(); hasPic = false; W = 0; tex.fill(0); fbo.fill(0); cam = null
        try {
            pCam = prog(LabGl.CAM); pDown = prog(LabGl.DOWN); pLens = prog(LabGl.LENS)
            val vb = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer().put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)); vb.position(0)
            val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 24, vb, GLES30.GL_STATIC_DRAW)
            GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
            ok = true; onReady()
        } catch (e: Exception) { view.fail(e) }
    }

    /* the picture is worked on at no more than 1920 wide, then shown at full screen size */
    override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) {
        sw = w; sh = h
        val s = min(1f, 1920f / max(w, h)); W = (w * s).toInt(); H = (h * s).toInt(); hasPic = false
        if (tex[0] != 0) { GLES30.glDeleteTextures(6, tex, 0); GLES30.glDeleteFramebuffers(6, fbo, 0) }
        GLES30.glGenTextures(6, tex, 0); GLES30.glGenFramebuffers(6, fbo, 0)
        var a = W; var b = H
        for (i in 0 until 6) {
            tw[i] = a; th[i] = b
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i]); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_SRGB8_ALPHA8, a, b); texPar(GLES30.GL_TEXTURE_2D)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[i]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[i], 0)
            a = max(1, a / 2); b = max(1, b / 2)
        }
    }
    private var sw = 1; private var sh = 1

    fun newCamera(req: SurfaceRequest) {
        if (!ok) { req.willNotProvideSurface(); return }
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id[0]); texPar(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        val t = SurfaceTexture(id[0]); t.setDefaultBufferSize(req.resolution.width, req.resolution.height)
        t.setOnFrameAvailableListener({ fresh.set(true); view.requestRender() }, android.os.Handler(android.os.Looper.getMainLooper()))
        cam = t; camTex = id[0]; camW = max(req.resolution.width, req.resolution.height); camH = min(req.resolution.width, req.resolution.height)
        val s = Surface(t)
        req.provideSurface(s, { it.run() }) { s.release(); t.release() }
    }

    private fun pass(f: Int, w: Int, h: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f); GLES30.glViewport(0, 0, w, h); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3) }

    override fun onDrawFrame(g: GL10?) {
        val q = u; val t = cam
        if (!ok || q == null || W == 0) { GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        if (t != null && fresh.getAndSet(false)) try {
            t.updateTexImage(); t.getTransformMatrix(m)
            // the camera picture arrives upright for a phone held in portrait; turn it to the way the phone is held now
            val rot = view.display?.rotation ?: Surface.ROTATION_90
            val side = rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270
            val nw = if (side) H else W; val nh = if (side) W else H
            val s = max(nw / camH.toFloat(), nh / camW.toFloat())
            GLES30.glUseProgram(pCam)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, camTex); GLES30.glUniform1i(l(pCam, "uCam"), 0)
            GLES30.glUniformMatrix4fv(l(pCam, "uTex"), 1, false, m, 0)
            GLES30.glUniformMatrix2fv(l(pCam, "uRot"), 1, false, labRot(rot), 0)
            GLES30.glUniform2f(l(pCam, "uRes"), W.toFloat(), H.toFloat()); GLES30.glUniform2f(l(pCam, "uImg"), camH * s, camW * s)
            pass(fbo[0], W, H); fPx = camW * s * focal
            GLES30.glUseProgram(pDown); GLES30.glUniform1i(l(pDown, "uSrc"), 0)
            for (i in 1 until 6) { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i - 1]); pass(fbo[i], tw[i], th[i]) }
            hasPic = true; frames++
        } catch (_: Exception) {}
        if (!hasPic) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        // the distance glides instead of jumping, like the eye moving from far to near
        val now = System.nanoTime(); val dt = if (tLast == 0L) 0f else min(.1f, (now - tLast) / 1e9f); tLast = now
        vNow = if (vNow.isNaN()) q.v else vNow + (q.v - vNow) * (1 - exp(-dt / .16f))
        GLES30.glUseProgram(pLens)
        for (i in 0 until 6) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + i); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i]); GLES30.glUniform1i(l(pLens, "u$i"), i) }
        val k = H * .83f / 36f
        GLES30.glUniform2f(l(pLens, "uRes"), W.toFloat(), H.toFloat())
        GLES30.glUniform2f(l(pLens, "uC"), W * (.5f + q.dx), H * (.565f - q.dy)); GLES30.glUniform1f(l(pLens, "uK"), k); GLES30.glUniform1f(l(pLens, "uF"), fPx)
        GLES30.glUniform1f(l(pLens, "uV"), vNow); GLES30.glUniform1f(l(pLens, "uAdd"), q.add)
        GLES30.glUniform1f(l(pLens, "uOn"), if (q.on) 1f else 0f); GLES30.glUniform1f(l(pLens, "uSv"), if (q.sv) 1f else 0f)
        GLES30.glUniform3f(l(pLens, "uFac"), q.fac[0], q.fac[1], q.fac[2]); GLES30.glUniform2f(l(pLens, "uTier"), q.tier[0], q.tier[1])
        GLES30.glUniform3f(l(pLens, "uFrame"), 26f, 18f, 3.2f)
        GLES30.glUniform2f(l(pLens, "uRc"), q.rc[0], q.rc[1]); GLES30.glUniform2f(l(pLens, "uGk"), q.gk[0], q.gk[1]); GLES30.glUniform2f(l(pLens, "uBend"), q.bend[0], q.bend[1])
        GLES30.glUniform1f(l(pLens, "uSplit"), if (q.split) 1f else 0f); GLES30.glUniform1f(l(pLens, "uStr"), q.str); GLES30.glUniform1f(l(pLens, "uWarp"), q.warp)
        pass(0, sw, sh)
    }
    private var fPx = 1400f
}

/* screen position -> position in the picture as seen with the phone in portrait (column by column) */
fun labRot(r: Int): FloatArray = when (r) {
    Surface.ROTATION_90 -> floatArrayOf(0f, -1f, 1f, 0f)
    Surface.ROTATION_180 -> floatArrayOf(-1f, 0f, 0f, -1f)
    Surface.ROTATION_270 -> floatArrayOf(0f, 1f, -1f, 0f)
    else -> floatArrayOf(1f, 0f, 0f, 1f)
}

/* ---------- controls ---------- */
@Composable
fun LabUi(st: LabState, onClose: () -> Unit) {
    var addOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()
        .pointerInput(Unit) { detectDragGestures { ch, d -> ch.consume(); st.dx = (st.dx + d.x / size.width).coerceIn(-.3f, .3f); st.dy = (st.dy + d.y / size.height).coerceIn(-.25f, .25f) } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { st.bare = true }, onPress = { tryAwaitRelease(); st.bare = false }) }) {
        // corners: close, and what this is
        Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("✕", onClick = onClose); Spacer(Modifier.width(8.dp))
            Column { LabTag(L("🔴 لايف", "🔴 Live"), C.gold); LabTag(L("محاكاة تقريبية وتوضيحية", "Approximate, for illustration"), C.soft) }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!st.sv) Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1128)).border(1.dp, C.line, RoundedCornerShape(50)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn("+") { st.add = (if (st.add < .75f) .75f else st.add + .25f).coerceAtMost(3f) }
                Text(if (st.add == 0f) L("بدون ADD", "No ADD") else "ADD +" + String.format(java.util.Locale.US, "%.2f", st.add), style = MaterialTheme.typography.labelMedium, color = C.ink, textAlign = TextAlign.Center, modifier = Modifier.width(84.dp))
                IconBtn("−") { st.add = if (st.add <= .75f) 0f else st.add - .25f }
            }
            // prices show on the single vision lenses only, so the add-on button does too
            if (st.sv) { Chip((if (AddOn.cur == "none") L("+ إضافة", "+ Add-on") else "✓ " + AddOn.name()), AddOn.cur != "none") { addOpen = !addOpen }; if (addOpen) AddOnPanel(-1) { addOpen = false } }
            LabTag("${st.fps} " + L("إطار", "fps") + " · " + if (st.heat >= 3) L("🔥 الموبايل سخن", "🔥 Phone is hot") else if (st.heat == 2) L("دافي", "Warm") else L("الحرارة عادية", "Cool"), if (st.heat >= 3) C.red else C.soft)
        }
        val msg = st.error
        if (msg != null) Text(msg, style = MaterialTheme.typography.titleSmall, color = C.ink, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).widthIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xE60B1128)).padding(18.dp))
        AnimatedVisibility(st.hint && msg == null, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Text(if (st.sv) L("وجّهه على رف أو إطار باب وحرّك الموبايل ببطء\nالدايرة = منطقة الوضوح · اضغط مطولاً بدون عدسة", "Point at shelves or a door frame and move slowly\nRing = clear area · hold to see without the lens") else L("وجّهه على الرف البعيد، وبعدين نزّله على كلام قريب\nاضغط مطولاً لتشوف من غير عدسة", "Point at the far shelf, then lower it to nearby text\nHold to see without the lens"), style = MaterialTheme.typography.labelLarge, color = C.ink, textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xCC0B1128)).padding(horizontal = 16.dp, vertical = 10.dp))
        }
        // bottom. single vision: arrows through the lenses, one per half when split (screen sides, not reading direction)
        if (st.sv) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val n = st.opts.size
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = if (st.split) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                LensPick(st.lens()!!, Color(0xFF000000 or HALF_A.toLong())) { d -> st.sel = (st.sel + d + n) % n }
                if (n > 1) Chip(L("نصين", "Halves"), st.split) { st.split = !st.split; if (st.split && st.other == st.sel) st.other = (st.sel + 1) % n }
                if (st.split) LensPick(st.lens(st.other)!!, Color(0xFF000000 or HALF_B.toLong())) { d -> st.other = (st.other + d + n) % n }
            }
        }
        // progressive: distance on one side, lens on the other
        else Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(L("🔄 تلقائي", "🔄 Auto"), st.auto, accent = C.blue) { st.auto = !st.auto }
                listOf(L("🏬 بعيد", "🏬 Far"), L("💻 شاشة", "💻 Screen"), L("📖 قراءة", "📖 Reading")).forEachIndexed { k, s -> Chip(s, st.dist == k) { st.auto = false; st.dist = k } }
            }
            Spacer(Modifier.width(8.dp))
            // a long shortlist scrolls sideways
            Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(L("👓 سنجل", "👓 Single"), st.sel == 0) { st.sel = 0 }
                st.opts.forEachIndexed { k, i -> val t = LENS_PAL[i]; Chip(t.brand.flag + " " + t.tier(), st.sel == k + 1) { st.sel = k + 1 } }
            }
        }
    }
}


@Composable
private fun LensPick(t: Lens, c: Color, step: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1128)).border(2.dp, c, RoundedCornerShape(50)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn("‹") { step(-1) }
        Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.brand.flag + " " + t.tier(), style = MaterialTheme.typography.titleSmall, color = C.ink, maxLines = 1)
            // the row is left to right; the price keeps its own reading direction
            Text((if (Lang.en) "" else "\u200F") + t.priceFull(), maxLines = 1, style = MaterialTheme.typography.labelSmall, color = c)
        }
        IconBtn("›") { step(1) }
    }
}

@Composable
private fun LabTag(s: String, c: Color) = Text(s, style = MaterialTheme.typography.labelSmall, color = c, modifier = Modifier.padding(vertical = 1.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 2.dp))
