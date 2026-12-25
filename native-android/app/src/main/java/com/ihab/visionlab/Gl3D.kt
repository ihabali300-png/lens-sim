package com.ihab.visionlab

import android.content.Context
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tan

/* "Your lens from the inside" — a direct port of the web viewer (lens3d.js):
   same models, sizes (metres), coating spacing, camera angles and animation speeds */

/* coating layers, from the lens surface outward (same order and colours as the web) */
data class Layer(val k: String, val sh: String, val warn: String, val ic: String, val ar: String, val p: Int, val col: Int, val off: String)
val LAYERS = listOf(
    Layer("hard", "مقاومة الخدش", "خدوش", "💎", "مقاومة الخدش", 0, 0xd6def7, "من غيرها: خدوش بتبان مع الاستعمال وبتشوّش الرؤية"),
    Layer("blue", "فلتر الأزرق", "ضوء أزرق بيدخل عينك", "🔵", "فلتر الضوء الأزرق", 1, 0x5c9dff, "من غيره: ضوء الشاشات الأزرق بيوصل لعينك ويتعبها"),
    Layer("uv", "حماية UV", "أشعة UV بتوصل لعينك", "☀️", "حماية UV", 2, 0xb48cff, "من غيرها: أشعة الشمس فوق البنفسجية بتعدّي لعينك"),
    Layer("ar", "مقاومة الانعكاس", "لمعة وانعكاسات", "✨", "مضاد الانعكاس", -1, 0x63f0a8, "من غيره: لمعة وانعكاسات بتتعب العين، خصوصاً بالليل وقدام الشاشة"),
    Layer("fog", "مقاومة الضباب", "بتغبّش مع الحر والكمامة", "🌫️", "مقاومة الضباب", 3, 0xeaf4ff, "من غيرها: العدسة بتغبّش كل شوية مع الحر والكمامة، وتفضل تمسحها طول اليوم"),
    Layer("dust", "مقاومة التراب", "تراب بيتجمّع مع اليوم", "🌪️", "مقاومة التراب", 4, 0xffd59a, "من غيرها: التراب بيتجمّع على العدسة مع اليوم، وتمسحها كتير"),
    Layer("clean", "مقاومة البصمات", "بصمات بتتجمّع مع اللمس", "💧", "مقاومة البصمات والمية", 5, 0x7fe3ff, "من غيرها: البصمات والمية بتتجمّع مع اللمس، وتنضيفها أصعب"),
)
const val DESIGN_OFF = "من غير التصميم ده: عدسة بتصميم عادي، والجناب أضيق ومشوّشة أكتر"
const val DESIGN_OFF_SV = "من غير التصميم ده: عدسة سفريك عادية، الوضوح في النص بس والأطراف مشوّشة"

fun levelOf(t: Lens, l: Layer) = if (l.p >= 0) t.p[l.p] else when (t.lv) { "متقدمة جداً" -> 5; "متقدمة" -> 4; else -> 3 }

/* lens designs (illustrative models): basic → most advanced */
val GLB_DES = listOf("G1_Hard_Classic" to 55, "G2_Soft_Multi" to 64, "G3_Freeform_Back" to 69, "G4_Digital_Individual" to 75, "G5_Binocular_Personal" to 79)
/* single vision designs: spherical, aspheric, double aspheric, freeform */
private val SV_DES = listOf(floatArrayOf(.54f, 1.8f, .10f), floatArrayOf(.60f, 1.5f, .35f), floatArrayOf(.63f, 1.25f, .6f), floatArrayOf(.65f, 1.0f, .85f))

fun designOf(lenses: List<Lens>, sv: Boolean, t: Lens): Int {
    if (sv) return min(3, t.d)
    val k = lenses.filter { it.b == t.b }.indexOf(t)
    return min(4, listOf(0, 1, 2)[t.b] + max(0, k))
}

private const val W = 0.054f; private const val H = 0.036f; private const val R = 0.13f
private const val TH = 0.0022f; const val FRONT3 = 0.003f
private fun inside(x: Float, y: Float) = (abs(x) / (W / 2)).pow(4) + (abs(y) / (H / 2)).pow(3.2f) <= 1f
private fun sag(x: Float, y: Float) = -(x * x + y * y) / (2 * R)
private fun ssf(e0: Float, e1: Float, v: Float): Float { val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

private fun fb(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }
private fun sb(a: ShortArray): ShortBuffer = ByteBuffer.allocateDirect(a.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(a); position(0) }

class GMesh(val pos: FloatBuffer, val nrm: FloatBuffer?, val col: FloatBuffer?, val uv: FloatBuffer?, val dist: FloatBuffer?, val idx: ShortBuffer?, val count: Int, val mode: Int)

private fun gridMesh(n: Int, m: Int, color: ((Float, Float) -> FloatArray)?): Pair<GMesh, Int> {
    val pos = ArrayList<Float>(); val col = ArrayList<Float>(); val id = IntArray((n + 1) * (m + 1)) { -1 }; var clr = 0; var cnt = 0
    for (j in 0..m) for (i in 0..n) {
        val x = (i / n.toFloat() - .5f) * W; val y = (j / m.toFloat() - .5f) * H
        if (!inside(x, y)) continue
        id[j * (n + 1) + i] = pos.size / 3; pos.add(x); pos.add(y); pos.add(sag(x, y))
        color?.invoke(x, y)?.let { c -> col.addAll(c.take(4)); if (c[4] < .5f) clr++ }; cnt++
    }
    val idx = ArrayList<Short>()
    for (j in 0 until m) for (i in 0 until n) {
        val a = id[j * (n + 1) + i]; val b = id[j * (n + 1) + i + 1]; val c = id[(j + 1) * (n + 1) + i + 1]; val d = id[(j + 1) * (n + 1) + i]
        if (a < 0 || b < 0 || c < 0 || d < 0) continue
        idx.add(a.toShort()); idx.add(b.toShort()); idx.add(c.toShort()); idx.add(a.toShort()); idx.add(c.toShort()); idx.add(d.toShort())
    }
    val p = pos.toFloatArray(); val nr = normals(p, idx.toShortArray())
    return GMesh(fb(p), fb(nr), if (color != null) fb(col.toFloatArray()) else null, null, null, sb(idx.toShortArray()), idx.size, GL_TRIANGLES) to (if (cnt > 0) (clr * 100 / cnt) else 0)
}

private fun normals(p: FloatArray, idx: ShortArray): FloatArray {
    val n = FloatArray(p.size)
    var k = 0
    while (k < idx.size) {
        val a = idx[k].toInt() and 0xFFFF; val b = idx[k + 1].toInt() and 0xFFFF; val c = idx[k + 2].toInt() and 0xFFFF
        val ux = p[b * 3] - p[a * 3]; val uy = p[b * 3 + 1] - p[a * 3 + 1]; val uz = p[b * 3 + 2] - p[a * 3 + 2]
        val vx = p[c * 3] - p[a * 3]; val vy = p[c * 3 + 1] - p[a * 3 + 1]; val vz = p[c * 3 + 2] - p[a * 3 + 2]
        val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
        for (q in intArrayOf(a, b, c)) { n[q * 3] += nx; n[q * 3 + 1] += ny; n[q * 3 + 2] += nz }
        k += 3
    }
    for (q in 0 until n.size / 3) { val l = hypot(hypot(n[q * 3], n[q * 3 + 1]), n[q * 3 + 2]).coerceAtLeast(1e-12f); n[q * 3] /= l; n[q * 3 + 1] /= l; n[q * 3 + 2] /= l }
    return n
}

private fun rimMesh(): GMesh {
    val p = FloatArray(161 * 3); val d = FloatArray(161); var len = 0f
    for (k in 0..160) {
        val a = k / 160.0 * PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
        val x = sign(c) * abs(c).pow(2 / 4f) * W / 2; val y = sign(s) * abs(s).pow(2 / 3.2f) * H / 2
        p[k * 3] = x; p[k * 3 + 1] = y; p[k * 3 + 2] = sag(x, y)
        if (k > 0) len += hypot(x - p[k * 3 - 3], y - p[k * 3 - 2]); d[k] = len
    }
    return GMesh(fb(p), null, null, null, fb(d), null, 161, GL_LINE_STRIP)
}

/* single vision model: blur colour grows from the optical centre outward (clear blue → yellow → red) */
private fun svColour(a: Float): FloatArray {
    val t1 = ssf(.35f, .65f, a); val t2 = ssf(.85f, 1.35f, a)
    val clear = floatArrayOf(.55f, .8f, 1f, .18f); val yel = floatArrayOf(1f, .85f, .1f, .75f); val red = floatArrayOf(.95f, .1f, .1f, .9f)
    return FloatArray(4) { k -> (clear[k] * (1 - t1) + yel[k] * t1) * (1 - t2) + red[k] * t2 }
}

internal fun svModel(di: Int): Pair<GMesh, Int> {
    val D = SV_DES[di]
    return gridMesh(90, 60) { x, y ->
        val r = hypot(x / (W / 2), y / (H / 2) * .8f); val d = max(0f, r - D[0]); val ramp = .15f + .3f * D[2]
        val a = D[1] * min(1f, (d / ramp).pow(1.3f))
        val mark = (abs(y) < .00045f && abs(x) < .003f) || (abs(x) < .00045f && abs(y) < .003f)
        val c = if (mark) floatArrayOf(.05f, .05f, .08f, 1f) else svColour(a)
        floatArrayOf(c[0], c[1], c[2], c[3], a)
    }
}

/* a glTF binary (.glb) with one mesh: positions, normals, vertex colours, 16-bit indices */
private class Glb(val mesh: GMesh, val front: Float)
private fun loadGlb(ctx: Context, name: String): Glb {
    val b = ctx.assets.open("models/$name.glb").use { it.readBytes() }
    val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    val jl = bb.getInt(12); val js = JSONObject(String(b, 20, jl))
    val binStart = 20 + jl + 8
    val acc = js.getJSONArray("accessors"); val views = js.getJSONArray("bufferViews")
    val prim = js.getJSONArray("meshes").getJSONObject(0).getJSONArray("primitives").getJSONObject(0); val at = prim.getJSONObject("attributes")
    fun view(ai: Int): Triple<Int, Int, JSONObject> { val a = acc.getJSONObject(ai); val v = views.getJSONObject(a.getInt("bufferView")); return Triple(binStart + v.optInt("byteOffset", 0) + a.optInt("byteOffset", 0), a.getInt("count"), a) }
    fun floats(ai: Int, n: Int): FloatArray { val (o, c, _) = view(ai); val r = FloatArray(c * n); for (k in r.indices) r[k] = bb.getFloat(o + k * 4); return r }
    fun color(ai: Int): FloatArray {
        val (o, c, a) = view(ai); val ct = a.getInt("componentType"); val r = FloatArray(c * 4)
        for (k in r.indices) r[k] = if (ct == 5121) (b[o + k].toInt() and 0xFF) / 255f else if (ct == 5123) (bb.getShort(o + k * 2).toInt() and 0xFFFF) / 65535f else bb.getFloat(o + k * 4)
        return r
    }
    val pos = floats(at.getInt("POSITION"), 3); val nrm = floats(at.getInt("NORMAL"), 3)
    var col = if (at.has("COLOR_0")) color(at.getInt("COLOR_0")) else null
    if (at.has("COLOR_1")) { val c0 = col; val white = c0 == null || (0 until min(400, c0.size / 4)).all { c0[it * 4] >= .99f && c0[it * 4 + 1] >= .99f && c0[it * 4 + 2] >= .99f }; if (white) col = color(at.getInt("COLOR_1")) }
    val (io, ic, _) = view(prim.getInt("indices")); val idx = ShortArray(ic) { bb.getShort(io + it * 2) }
    // the models' front (convex) face points away from the viewer: turn them half a turn about y, then centre them
    var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f; var z1 = -1e9f
    for (k in 0 until pos.size / 3) {
        pos[k * 3] = -pos[k * 3]; pos[k * 3 + 2] = -pos[k * 3 + 2]; nrm[k * 3] = -nrm[k * 3]; nrm[k * 3 + 2] = -nrm[k * 3 + 2]
        x0 = min(x0, pos[k * 3]); x1 = max(x1, pos[k * 3]); y0 = min(y0, pos[k * 3 + 1]); y1 = max(y1, pos[k * 3 + 1]); z1 = max(z1, pos[k * 3 + 2])
    }
    val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
    for (k in 0 until pos.size / 3) { pos[k * 3] -= cx; pos[k * 3 + 1] -= cy }
    return Glb(GMesh(fb(pos), fb(nrm), col?.let { fb(it) }, null, null, sb(idx), ic, GL_TRIANGLES), z1)
}

/* everything the screen tells the viewer; the GL thread reads it every frame */
class View3D {
    @Volatile var lens: Lens = LENS_PAL[7]
    @Volatile var lenses: List<Lens> = LENS_PAL
    @Volatile var sv = false
    @Volatile var design = true
    val on = HashMap<String, Boolean>().apply { LAYERS.forEach { put(it.k, true) } }
    @Volatile var explodeTo = 0f
    @Volatile var zonesOn = true
    @Volatile var userMoved = false
    @Volatile var viewDirty = true
    @Volatile var rx: Rx = Rx()
    // orbit input from the screen (accumulated, consumed by the GL thread)
    @Volatile var dTheta = 0f
    @Volatile var dPhi = 0f
    @Volatile var dZoom = 1f
    @Volatile var dPanX = 0f
    @Volatile var dPanY = 0f
    @Volatile var reset = false
    var onLabels: ((List<Lab>) -> Unit)? = null
}

data class Lab(val x: Float, val y: Float, val t: String, val sub: String?, val alpha: Float, val zone: Boolean, val has: Boolean, val ax: Float = Float.NaN, val ay: Float = Float.NaN, val col: Int = 0)

class LensRenderer(private val ctx: Context, private val v: View3D) : GLSurfaceView.Renderer {
    private var litP = 0; private var flatP = 0; private var bgP = 0
    private var w = 1; private var h = 1
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val model = FloatArray(16); private val mvp = FloatArray(16)
    private val glbs = HashMap<Int, Glb>(); private val svm = HashMap<Int, Pair<GMesh, Int>>()
    private lateinit var sheet: GMesh; private lateinit var rim: GMesh; private lateinit var edge: GMesh; private lateinit var zonePlane: GMesh
    private var zoneTex = 0; private var zoneFor: Lens? = null
    private var explode = 0f
    private val lz = FloatArray(LAYERS.size); private val la = FloatArray(LAYERS.size) { 1f }
    private var fov = 32f; private var baseD = .1f
    private val cam = floatArrayOf(0f, 0f, .1f); private val tgt = floatArrayOf(0f, 0f, .004f)
    private var lastLab = 0L
    private var bgQuad: FloatBuffer = fb(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) {
        litP = prog(LIT_VS, LIT_FS); flatP = prog(FLAT_VS, FLAT_FS); bgP = prog(BG_VS, BG_FS)
        sheet = gridMesh(72, 48, null).first; rim = rimMesh(); edge = edgeMesh(); zonePlane = planeMesh()
        val t = IntArray(1); glGenTextures(1, t, 0); zoneTex = t[0]
        zoneFor = null
        LAYERS.indices.forEach { lz[it] = FRONT3 + .00012f + it * .00007f }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        this.w = w; this.h = h; glViewport(0, 0, w, h)
        val t = tan(Math.toRadians(16.0)).toFloat(); val asp = w / h.toFloat()
        baseD = max(.05f / 2 / t, .075f / 2 / (t * asp)) * .78f * 1.25f
        v.viewDirty = true
    }

    private fun designShown(): Int = if (v.design) designOf(v.lenses, v.sv, v.lens) else 0

    override fun onDrawFrame(gl: GL10?) {
        val asp = w / h.toFloat(); val e0 = explode
        explode += (v.explodeTo - explode) * .12f
        if (v.reset) { v.reset = false; v.userMoved = false; v.viewDirty = true }
        // automatic camera: straight-on when assembled, side profile when the layers come apart
        if ((abs(explode - e0) > 1e-4f || v.viewDirty) && !v.userMoved) {
            v.viewDirty = false
            val e = explode
            fov = 32 - 22 * e
            val tf = tan(Math.toRadians(fov / 2.0)).toFloat(); val z0 = -.012f; val z1 = FRONT3 + .0062f + 6 * .0096f + .004f
            val dSide = max(.021f / tf, (z1 - z0) / 2 / (tf * asp)) * 1.12f
            val d = baseD * (1 - e) * tan(Math.toRadians(16.0)).toFloat() / tf + dSide * e
            val a = e * 90 * PI.toFloat() / 180
            var dx = -sin(a); var dy = .06f * (1 - e) + e * .03f; var dz = cos(a); val l = hypot(hypot(dx, dy), dz); dx /= l; dy /= l; dz /= l
            tgt[0] = 0f; tgt[1] = 0f; tgt[2] = .004f * (1 - e) + e * ((z0 + z1) / 2)
            cam[0] = dx * d + tgt[0]; cam[1] = dy * d + tgt[1]; cam[2] = dz * d + tgt[2]
        }
        orbit()
        Matrix.perspectiveM(proj, 0, fov, asp, .001f, 10f)
        Matrix.setLookAtM(view, 0, cam[0], cam[1], cam[2], tgt[0], tgt[1], tgt[2], 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        glClearColor(0f, 0f, 0f, 1f); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE)
        background()
        glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)

        val t = v.lens; val di = designShown()
        // lens body: glass edge and back face
        identity(); trans(0f, 0f, 0f)
        lit(edge, 0xbfe0ff, .85f, emissive = 0x3a6fa8, emI = .5f)
        val backZ = FRONT3 - .0004f - TH
        identity(); trans(0f, 0f, backZ); lit(sheet, 0x9cc8ff, .14f)
        flat(rim, 0xd6ecff, .8f)
        // lens design
        if (v.sv) {
            val (m, _) = svm.getOrPut(di) { svModel(di) }
            identity(); trans(0f, 0f, FRONT3 - .0008f); lit(m, 0xffffff, 1f, vcol = true)
            flat(rim, 0xc9d3f2, 1f)
        } else {
            val g = glbs.getOrPut(di) { loadGlb(ctx, GLB_DES[di].first) }
            identity(); trans(0f, 0f, FRONT3 - g.front); lit(g.mesh, 0xffffff, 1f, vcol = true)
        }
        // soft colours of the vision zones on the lens
        if (!v.sv) {
            if (zoneFor !== t) { zoneFor = t; zoneTexture(t) }
            val op = max(0f, 1 - explode * 4)
            if (v.zonesOn && explode < .25f && op > 0) { identity(); trans(0f, 0f, FRONT3 + .00005f); flat(zonePlane, 0xffffff, op, tex = zoneTex) }
        }
        // coating layers
        val labs = ArrayList<Lab>()
        LAYERS.forEachIndexed { i, L ->
            val lv = levelOf(t, L); val has = lv >= 2; val on = has && v.on[L.k] == true
            val zt = FRONT3 + .00012f + i * (.00007f + explode * .0096f) + explode * .006f + if (has && !on) .035f else 0f
            val at = if (has) (if (on) 1f else 0f) else 0f
            lz[i] += (zt - lz[i]) * .14f; la[i] += (at - la[i]) * .14f
            val a = la[i]
            identity(); trans(0f, 0f, lz[i])
            if (a > .02f) {
                lit(sheet, L.col, (.035f + explode * (.12f + .14f * lv / 5f)) * a, emissive = L.col, emI = .1f + explode * .3f, rough = .25f)
                flat(rim, L.col, a * (.35f + .65f * explode))
            }
            if (!has && explode > .3f) flat(rim, 0x8d98bf, .7f, dashed = true)
            if (explode > .3f && (a > .5f || !has)) {
                val up = i % 2 == 0; val yy = if (up) H / 2 else -H / 2
                val p = project(0f, yy, sag(0f, yy) + lz[i])
                val d = ctx.resources.displayMetrics.density
                // names sit out in the empty space above and below the layers, in two staggered rows each side,
                // so they never cover each other; a line joins each name to its layer
                val txt = L.ic + " " + tr(L.ar)
                val hw = (txt.length * 6.2f + 28) * d / 2
                val x = p[0].coerceIn(hw + 4 * d, w - hw - 4 * d)
                val row = (i / 2) % 2
                val y = (if (up) min(h * (if (row == 0) .21f else .09f), p[1] - 22 * d) else max(h * (if (row == 0) .79f else .91f), p[1] + 22 * d)).coerceIn(14 * d, h - 14 * d)
                labs.add(Lab(x, y, txt, null, min(1f, (explode - .3f) * 2), false, has, p[0], p[1], L.col))
            }
        }
        if (v.zonesOn && explode < .25f) {
            val zs = if (v.sv) listOf(Triple(0f, "🎯 منطقة الوضوح", "لمسافة واحدة حسب مقاسك"))
            else listOf(Triple(10.5f, "🚗 بعيد", "أكتر من 2 متر"), Triple(-3.5f, "💻 متوسط", "من 60 سم لمتر"), Triple(-12.5f, "📖 قريب", "من 35 لـ 40 سم"))
            zs.forEach { (yy, a, b) -> val p = project(0f, yy / 1000, FRONT3 + .0004f); labs.add(Lab(p[0], p[1], tr(a), tr(b), 1 - explode * 4, true, true)) }
        }
        val now = System.currentTimeMillis()
        if (now - lastLab > 33) { lastLab = now; v.onLabels?.invoke(labs) }
    }

    /* finger orbit like OrbitControls: one finger turns around the target, two fingers zoom and move */
    private fun orbit() {
        val dt = v.dTheta; val dp = v.dPhi; val dz = v.dZoom; val px = v.dPanX; val py = v.dPanY
        if (dt == 0f && dp == 0f && dz == 1f && px == 0f && py == 0f) return
        v.dTheta = 0f; v.dPhi = 0f; v.dZoom = 1f; v.dPanX = 0f; v.dPanY = 0f; v.userMoved = true
        var ox = cam[0] - tgt[0]; var oy = cam[1] - tgt[1]; var oz = cam[2] - tgt[2]
        var r = hypot(hypot(ox, oy), oz); var th = kotlin.math.atan2(ox, oz); var ph = kotlin.math.acos((oy / r).coerceIn(-1f, 1f))
        th -= dt; ph = (ph - dp).coerceIn(.05f, PI.toFloat() - .05f); r = (r / dz).coerceIn(baseD * .35f, baseD * 8)
        // pan in the camera plane
        val sx = cos(th); val sz = -sin(th); val k = r * tan(Math.toRadians(fov / 2.0)).toFloat() * 2 / h
        tgt[0] -= px * k * sx; tgt[2] -= px * k * sz; tgt[1] += py * k
        ox = r * sin(ph) * sin(th); oy = r * cos(ph); oz = r * sin(ph) * cos(th)
        cam[0] = tgt[0] + ox; cam[1] = tgt[1] + oy; cam[2] = tgt[2] + oz
    }

    private fun project(x: Float, y: Float, z: Float): FloatArray {
        val p = floatArrayOf(x, y, z, 1f); val o = FloatArray(4); Matrix.multiplyMV(o, 0, vp, 0, p, 0)
        return floatArrayOf((o[0] / o[3] + 1) / 2 * w, (1 - o[1] / o[3]) / 2 * h)
    }

    private fun identity() = Matrix.setIdentityM(model, 0)
    private fun trans(x: Float, y: Float, z: Float) = Matrix.translateM(model, 0, x, y, z)

    private fun edgeMesh(): GMesh {
        val n = 160; val p = FloatArray((n + 1) * 6); val idx = ShortArray(n * 6)
        for (i in 0..n) {
            val a = i / n.toDouble() * PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
            val x = sign(c) * abs(c).pow(2 / 4f) * W / 2 * .995f; val y = sign(s) * abs(s).pow(2 / 3.2f) * H / 2 * .995f
            val zf = FRONT3 + sag(x, y) - sag(0f, 0f) - .0004f
            p[i * 6] = x; p[i * 6 + 1] = y; p[i * 6 + 2] = zf; p[i * 6 + 3] = x; p[i * 6 + 4] = y; p[i * 6 + 5] = zf - TH
            if (i < n) { val b = (i * 2).toShort(); val k = i * 6; idx[k] = b; idx[k + 1] = (b + 1).toShort(); idx[k + 2] = (b + 2).toShort(); idx[k + 3] = (b + 1).toShort(); idx[k + 4] = (b + 3).toShort(); idx[k + 5] = (b + 2).toShort() }
        }
        return GMesh(fb(p), fb(normals(p, idx)), null, null, null, sb(idx), idx.size, GL_TRIANGLES)
    }

    private fun planeMesh(): GMesh {
        val n = 54; val m = 36; val p = FloatArray((n + 1) * (m + 1) * 3); val uv = FloatArray((n + 1) * (m + 1) * 2); val idx = ShortArray(n * m * 6); var q = 0
        for (j in 0..m) for (i in 0..n) {
            val x = (i / n.toFloat() - .5f) * W; val y = (.5f - j / m.toFloat()) * H; val k = j * (n + 1) + i
            p[k * 3] = x; p[k * 3 + 1] = y; p[k * 3 + 2] = sag(x, y); uv[k * 2] = i / n.toFloat(); uv[k * 2 + 1] = j / m.toFloat()
        }
        for (j in 0 until m) for (i in 0 until n) {
            val a = j * (n + 1) + i; val b = a + 1; val c = a + n + 2; val d = a + n + 1
            idx[q++] = a.toShort(); idx[q++] = d.toShort(); idx[q++] = b.toShort(); idx[q++] = d.toShort(); idx[q++] = c.toShort(); idx[q++] = b.toShort()
        }
        return GMesh(fb(p), null, null, fb(uv), null, sb(idx), idx.size, GL_TRIANGLES)
    }

    /* far blue, intermediate green, near amber, faded where the clear corridor ends (as the web zoneMesh) */
    private fun zoneTexture(t: Lens) {
        val cw = 216; val ch = 144; val px = IntArray(cw * ch)
        val p = SimP(false, t, t, v.rx, 0f, 0f, "office")
        for (j in 0 until ch) for (i in 0 until cw) {
            val X = ((i + .5f) / cw - .5f) * W * 1000; val Yc = (.5f - (j + .5f) / ch) * H * 1000; val y = Yc - 3
            if (!inside(X / 1000, Yc / 1000)) continue
            val hw = halfW(p, t, y); val e = ((hw - abs(X)) / 2.5f).coerceIn(0f, 1f)
            val c = if (y > -2) intArrayOf(110, 180, 255) else if (y > -G.L * .85f) intArrayOf(90, 225, 160) else intArrayOf(255, 195, 90)
            px[j * cw + i] = ((e * 120).toInt() shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
        }
        val bmp = android.graphics.Bitmap.createBitmap(px, cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
        glBindTexture(GL_TEXTURE_2D, zoneTex)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
    }

    private fun background() {
        glUseProgram(bgP)
        val a = glGetAttribLocation(bgP, "aP"); glEnableVertexAttribArray(a); glVertexAttribPointer(a, 2, GL_FLOAT, false, 0, bgQuad)
        glUniform2f(glGetUniformLocation(bgP, "uR"), w.toFloat(), h.toFloat())
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4); glDisableVertexAttribArray(a)
    }

    private fun rgb(c: Int) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)

    private fun lit(m: GMesh, color: Int, opacity: Float, vcol: Boolean = false, emissive: Int = 0, emI: Float = 0f, rough: Float = .45f) {
        glUseProgram(litP)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        glUniformMatrix4fv(glGetUniformLocation(litP, "uMVP"), 1, false, mvp, 0)
        glUniformMatrix4fv(glGetUniformLocation(litP, "uM"), 1, false, model, 0)
        val c = rgb(color); val e = rgb(emissive)
        glUniform3f(glGetUniformLocation(litP, "uC"), c[0], c[1], c[2])
        glUniform3f(glGetUniformLocation(litP, "uE"), e[0] * emI, e[1] * emI, e[2] * emI)
        glUniform1f(glGetUniformLocation(litP, "uO"), opacity); glUniform1f(glGetUniformLocation(litP, "uV"), if (vcol && m.col != null) 1f else 0f)
        glUniform1f(glGetUniformLocation(litP, "uR"), rough)
        glUniform3f(glGetUniformLocation(litP, "uEye"), cam[0], cam[1], cam[2])
        val ap = glGetAttribLocation(litP, "aP"); val an = glGetAttribLocation(litP, "aN"); val ac = glGetAttribLocation(litP, "aC")
        glEnableVertexAttribArray(ap); glVertexAttribPointer(ap, 3, GL_FLOAT, false, 0, m.pos)
        glEnableVertexAttribArray(an); glVertexAttribPointer(an, 3, GL_FLOAT, false, 0, m.nrm ?: m.pos)
        if (m.col != null) { glEnableVertexAttribArray(ac); glVertexAttribPointer(ac, 4, GL_FLOAT, false, 0, m.col) } else { glDisableVertexAttribArray(ac); glVertexAttrib4f(ac, 1f, 1f, 1f, 1f) }
        if (m.idx != null) glDrawElements(m.mode, m.count, GL_UNSIGNED_SHORT, m.idx) else glDrawArrays(m.mode, 0, m.count)
        glDisableVertexAttribArray(ap); glDisableVertexAttribArray(an); if (m.col != null) glDisableVertexAttribArray(ac)
    }

    private fun flat(m: GMesh, color: Int, opacity: Float, dashed: Boolean = false, tex: Int = 0) {
        glUseProgram(flatP)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        glUniformMatrix4fv(glGetUniformLocation(flatP, "uMVP"), 1, false, mvp, 0)
        val c = rgb(color)
        glUniform3f(glGetUniformLocation(flatP, "uC"), c[0], c[1], c[2]); glUniform1f(glGetUniformLocation(flatP, "uO"), opacity)
        glUniform1f(glGetUniformLocation(flatP, "uDash"), if (dashed) 1f else 0f); glUniform1f(glGetUniformLocation(flatP, "uT"), if (tex != 0) 1f else 0f)
        val ap = glGetAttribLocation(flatP, "aP"); val ad = glGetAttribLocation(flatP, "aD"); val au = glGetAttribLocation(flatP, "aU")
        glEnableVertexAttribArray(ap); glVertexAttribPointer(ap, 3, GL_FLOAT, false, 0, m.pos)
        if (m.dist != null) { glEnableVertexAttribArray(ad); glVertexAttribPointer(ad, 1, GL_FLOAT, false, 0, m.dist) } else { glDisableVertexAttribArray(ad); glVertexAttrib1f(ad, 0f) }
        if (m.uv != null) { glEnableVertexAttribArray(au); glVertexAttribPointer(au, 2, GL_FLOAT, false, 0, m.uv) } else { glDisableVertexAttribArray(au); glVertexAttrib2f(au, 0f, 0f) }
        if (tex != 0) { glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex); glUniform1i(glGetUniformLocation(flatP, "uS"), 0) }
        glLineWidth(2.5f)
        if (m.idx != null) glDrawElements(m.mode, m.count, GL_UNSIGNED_SHORT, m.idx) else glDrawArrays(m.mode, 0, m.count)
        glDisableVertexAttribArray(ap); if (m.dist != null) glDisableVertexAttribArray(ad); if (m.uv != null) glDisableVertexAttribArray(au)
    }

    private fun prog(vs: String, fs: String): Int {
        fun sh(t: Int, s: String): Int { val o = glCreateShader(t); glShaderSource(o, s); glCompileShader(o); return o }
        val p = glCreateProgram(); glAttachShader(p, sh(GL_VERTEX_SHADER, vs)); glAttachShader(p, sh(GL_FRAGMENT_SHADER, fs)); glLinkProgram(p); return p
    }

    companion object {
        // lighting like the web scene: hemisphere light (sky white, ground 0x334466, 1.7) + key light (1.3) at (0.4, 0.6, 1)
        const val LIT_VS = """
            attribute vec3 aP; attribute vec3 aN; attribute vec4 aC;
            uniform mat4 uMVP; uniform mat4 uM;
            varying vec3 vN; varying vec4 vC; varying vec3 vW;
            void main(){ gl_Position = uMVP * vec4(aP,1.0); vN = mat3(uM) * aN; vC = aC; vW = (uM * vec4(aP,1.0)).xyz; }"""
        const val LIT_FS = """
            precision mediump float;
            varying vec3 vN; varying vec4 vC; varying vec3 vW;
            uniform vec3 uC; uniform vec3 uE; uniform float uO; uniform float uV; uniform float uR; uniform vec3 uEye;
            vec3 toLin(vec3 c){ return pow(c, vec3(2.2)); }
            void main(){
              vec3 n = normalize(vN); if(!gl_FrontFacing) n = -n;
              vec3 base = uV > 0.5 ? vC.rgb : toLin(uC);
              float a = (uV > 0.5 ? vC.a : 1.0) * uO;
              vec3 L = normalize(vec3(0.4,0.6,1.0));
              vec3 hemi = mix(toLin(vec3(0.2,0.267,0.4)), vec3(1.0), 0.5*n.y+0.5) * 1.7;
              float nl = max(dot(n,L),0.0);
              vec3 dif = base * (hemi + vec3(1.3)*nl) / 3.14159;
              vec3 V = normalize(uEye - vW); vec3 Hh = normalize(L+V);
              float sh = 2.0/(uR*uR*uR*uR) - 2.0;
              float sp = pow(max(dot(n,Hh),0.0), sh) * (sh+8.0)/25.1 * 0.04 * 1.3 * nl;
              vec3 col = dif + vec3(sp) + toLin(uE);
              gl_FragColor = vec4(pow(col, vec3(1.0/2.2)), a);
            }"""
        const val FLAT_VS = """
            attribute vec3 aP; attribute float aD; attribute vec2 aU; uniform mat4 uMVP; varying float vD; varying vec2 vU;
            void main(){ gl_Position = uMVP * vec4(aP,1.0); vD = aD; vU = aU; }"""
        const val FLAT_FS = """
            precision mediump float;
            varying float vD; varying vec2 vU; uniform vec3 uC; uniform float uO; uniform float uDash; uniform float uT; uniform sampler2D uS;
            void main(){
              if(uDash > 0.5 && mod(vD, 0.0035) > 0.002) discard;
              if(uT > 0.5){ vec4 t = texture2D(uS, vU); gl_FragColor = vec4(t.rgb, t.a*uO); }
              else gl_FragColor = vec4(uC, uO);
            }"""
        const val BG_VS = "attribute vec2 aP; void main(){ gl_Position = vec4(aP,0.0,1.0); }"
        // radial background like the web (circle at 50% 40%, #1d2a5c → #0b1128)
        const val BG_FS = """
            precision mediump float; uniform vec2 uR;
            void main(){ vec2 p = gl_FragCoord.xy / uR; p.y = 1.0 - p.y; float d = distance(p*vec2(uR.x/uR.y,1.0), vec2(0.5*uR.x/uR.y,0.4));
              float t = clamp(d/0.85,0.0,1.0); gl_FragColor = vec4(mix(vec3(0.114,0.165,0.361), vec3(0.043,0.067,0.157), t), 1.0); }"""
    }
}
