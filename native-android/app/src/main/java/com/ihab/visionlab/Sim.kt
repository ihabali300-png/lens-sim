package com.ihab.visionlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/* ---------- lens geometry: the same model and numbers as the web version ---------- */
object G {
    const val SW = 160f; const val SH = 90f      // scene size in scene units (width grows in full screen)
    const val K = 1.6f                            // scene units per lens unit (1.7 full screen, 1.5 split)
    const val L = 14f; const val M = 2.2f
    const val GX = 96; const val GY = 54          // blur mask grid (for a 160 wide scene)
    const val FV0 = 10.5f; const val FV1 = 83.5f  // scene rows shown in full screen
    fun zf() = -.2f * L
    fun zn() = -.9f * L
    fun gx(sw: Float) = (96 * sw / 160).roundToInt()
}
/* radial distortion per design, and edge softness per design */
val DZ = floatArrayOf(.05f, .03f, .016f, .006f)
val EB = floatArrayOf(.38f, .27f, .18f, .09f)

/* frame test: shape and eye size change the lens outline */
data class Frame(val ar: String, val en: String, val ic: String, val h: Float, val np: Float)
val FRAMES = linkedMapOf(
    "rect" to Frame("مستطيل", "Rectangle", "▭", 18f / 26f, 3.2f), "square" to Frame("مربع", "Square", "▢", .8f, 5f),
    "oval" to Frame("بيضاوي", "Oval", "⬭", .66f, 2.1f), "round" to Frame("دائري", "Round", "◯", .94f, 2f))
val FSIZE = linkedMapOf("S" to Triple("صغير", "Small", .86f), "M" to Triple("وسط", "Medium", 1f), "L" to Triple("كبير", "Large", 1.14f))

/* light zone colours, shared by the picture and the legend on the cards */
const val ZC_FAR = 0x6EB4FF; const val ZC_MID = 0x5AE1A0; const val ZC_NEAR = 0xFFC35A; const val ZC_SOFT = 0xFF5A78
fun zoneLegend(sv: Boolean): List<Pair<Int, String>> =
    if (sv) listOf(ZC_MID to L("وضوح كامل", "Fully clear"), ZC_NEAR to L("وضوح أقل", "Less clear"), ZC_SOFT to L("تشويش الأطراف", "Edge blur"))
    else listOf(ZC_FAR to L("بعيد", "Far"), ZC_MID to L("متوسط", "Intermediate"), ZC_NEAR to L("قريب", "Near"), ZC_SOFT to L("تشويش الأطراف", "Edge blur"))

/* zone bits */
const val ZFAR = 1; const val ZMID = 2; const val ZNEAR = 4

data class Rx(val sph: Float = 0f, val cyl: Float = 0f, val axis: Int = 180, val add: Float = 2f, val on: Boolean = false, val idx: Float = 1.5f)

/* everything that decides what the simulator draws */
data class SimP(
    val sv: Boolean, val ta: Lens, val tb: Lens, val rx: Rx, val gx: Float, val gy: Float,
    val scene: String, val zones: Int = 0, val noLens: Boolean = false, val split: Boolean = false,
    val frame: String = "rect", val fsize: String = "M", val dOv: Int = -1,
    val tint: Int = 0, val dk: Float = 0f, val tintLine: Boolean = false,
    val eyeX: Float = Float.NaN, val eyeY: Float = 0f, val swimA: Float = 0f, val swimPh: Float = 0f,
    val peekName: String? = null, val ffP: Float = -1f, val ffA: Float = 0f,
    val k: Float = G.K, val sw: Float = G.SW, val fs: Boolean = false,
    val demoK: String? = null, val demoM: Float = 0f,
    val zoneTags: Boolean = true,                 // names on the coloured zones
) {
    val live get() = scene == "live" || scene == "photo"
    /* the ready-made scene photos come with a depth map; camera and gallery pictures do not */
    val depOk get() = !live
    /* with the prescription off the lens is worked out at plano, like the web version */
    val e: Rx get() = if (rx.on) rx else Rx(add = rx.add)
    val lw get() = 26f * (FSIZE[fsize]?.third ?: 1f)
    val lh get() = lw * (FRAMES[frame]?.h ?: (18f / 26f))
    val np get() = FRAMES[frame]?.np ?: 3.2f
    fun des(t: Lens): Design = if (dOv >= 0 && t === ta) DESIGNS[dOv] else t.design
    fun desI(t: Lens): Int = if (dOv >= 0 && t === ta) dOv else t.d
}

private fun clamp(v: Float, a: Float, b: Float) = max(a, min(b, v))
private fun ss(t0: Float): Float { val t = clamp(t0, 0f, 1f); return t * t * (3 - 2 * t) }
private fun sig(z: Float) = 1f / (1f + exp(-z))
private fun spl(z: Float) = if (z > 20) z else ln1p(exp(z))
private fun argb(a: Float, r: Int, g: Int, b: Int) = ((clamp(a, 0f, 1f) * 255).roundToInt() shl 24) or (r shl 16) or (g shl 8) or b

fun rxNarrow(p: SimP, t: Lens): Float {
    val r = p.e; val q = p.des(t).k; val ob = abs(sin(2 * r.axis * PI / 180)).toFloat()
    return 1f / (1f + q * (.06f * abs(r.sph) + .05f * abs(r.cyl) * (1 + .5f * ob)))
}

fun halfW(p: SimP, t: Lens, y: Float): Float {
    val a = p.rx.add; val L = G.L; val M = G.M
    val wC = 1.3f * M * t.cf * L / (4 * a); val wN = M * t.nf * 14 / (a + .5f); val wD = M * t.df * 28 / (a + .5f)
    val w = wC + (wD - wC) * sig((y + .28f * L) / (.11f * L)) + (wN - wC) * sig((-y - .9f * L) / (.11f * L)) +
        (1.2f + t.df * 1.6f) * 2 * spl(y / 2) + .5f * spl((-y - L) / 2.5f)
    return rxNarrow(p, t) * w
}

/* how far a lens point is outside the clear zone (negative = clear) */
fun clearDist(p: SimP, t: Lens, x: Float, y: Float): Float =
    if (p.sv) hypot(x, (y + 3) / .85f) - t.rc * rxNarrow(p, t) else abs(x) - halfW(p, t, y)

/* is a lens point (lens units) inside the frame outline */
fun inLens(p: SimP, x: Float, yc: Float) = (abs(yc) / p.lh).pow(p.np) + (abs(x) / p.lw).pow(p.np) <= 1f

/* uncorrected cylinder: how much it bothers the eye (axis near 90 bothers most) */
fun cylEff(r: Rx): Float { val c = abs(r.cyl); if (c == 0f) return 0f; val m = if (c < 1) c * c * .7f else c - .3f; val sn = sin(r.axis * PI / 180).toFloat(); return m * (.55f + .45f * sn * sn) }

/* prescription magnification (plus) / minification (minus), along and across the cylinder */
fun magXY(p: SimP): Pair<Float, Float> {
    val r = p.e; val k = 1.3f * (1 - (r.idx - 1.5f) * .5f)
    fun m(P: Float) = 1f / (1 - .012f * k * P)
    return m(r.sph) to m(r.sph + r.cyl)
}

/* coating look: basic lenses have an off-white cast and a blue reflex, the rest green */
private fun arcBlue(t: Lens) = t.b == 0 || (t.b == 1 && t.en == "Premier")
private fun offWhite(t: Lens) = if (t.b == 0) .22f else if (t.b == 1 && t.en == "Premier") .09f else 0f

/* ---------- scene pictures: sharp copy, blur chain made only by downscaling, and the depth grid (bright = near) ---------- */
class Scene(val sharp: Bitmap, val b1: Bitmap, val b2: Bitmap, val q: FloatArray, val gx: Int = G.GX, val sw: Float = G.SW)

private fun scaled(b: Bitmap, w: Int, h: Int): Bitmap = Bitmap.createScaledBitmap(b, max(1, w), max(1, h), true)

/* sharp → 5·SW×450 → 2.5·SW×225 (b1) → SW×90 (b2), each step a smooth downscale like the browser */
fun blurChain(sharp: Bitmap, sw: Float): Pair<Bitmap, Bitmap> {
    val mid = scaled(sharp, (5 * sw).roundToInt(), 450)
    val b1 = scaled(mid, (2.5f * sw).roundToInt(), 225)
    val b2 = scaled(scaled(b1, (1.25f * sw).roundToInt(), 112), sw.roundToInt(), 90)
    if (mid !== sharp) mid.recycle()
    return b1 to b2
}

/* draw a picture to cover a w×h box (centred), with an extra zoom */
fun coverInto(src: Bitmap, w: Int, h: Int, zoom: Float = 1f, rot: Int = 0): Bitmap {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val rw = if (rot % 180 == 0) src.width else src.height; val rh = if (rot % 180 == 0) src.height else src.width
    val s = max(w / rw.toFloat(), h / rh.toFloat()) * zoom
    val m = Matrix(); m.postTranslate(-src.width / 2f, -src.height / 2f); m.postRotate(rot.toFloat()); m.postScale(s, s); m.postTranslate(w / 2f, h / 2f)
    Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

object Res {
    private val scenes = HashMap<String, Scene>()
    var photoSrc: Bitmap? = null
    var photoV = 0
    var bold: Typeface = Typeface.DEFAULT_BOLD; var med: Typeface = Typeface.DEFAULT
    var dens = 2.625f
    fun init(ctx: Context) {
        dens = ctx.resources.displayMetrics.density
        try { ResourcesCompat.getFont(ctx, R.font.plex_bold)?.let { bold = it }; ResourcesCompat.getFont(ctx, R.font.plex_medium)?.let { med = it } } catch (_: Exception) {}
    }
    fun setPhoto(b: Bitmap) { photoSrc = b; photoV++; scenes.keys.removeAll { it.startsWith("photo@") } }
    fun scene(ctx: Context, k: String, sw: Float = G.SW): Scene {
        val swi = sw.roundToInt()
        return when (k) {
            "live" -> Live.scene?.takeIf { it.sw.roundToInt() == swi } ?: Live.scene ?: scene(ctx, "office", sw)
            "photo" -> { val src = photoSrc ?: return scene(ctx, "office", sw)
                scenes.getOrPut("photo@$swi") {
                    // landscape photos get the same comfortable zoom as portrait ones
                    val sharp = coverInto(src, 8 * swi, 720, if (src.width > src.height) 1.35f else 1f)
                    val (b1, b2) = blurChain(sharp, sw)
                    Scene(sharp, b1, b2, gradQ(G.gx(sw)), G.gx(sw), sw)
                } }
            else -> scenes.getOrPut("$k@$swi") {
                val src = ctx.assets.open("scenes/$k.jpg").use { BitmapFactory.decodeStream(it) }
                val sharp = coverInto(src, 8 * swi, 720); src.recycle()
                val (b1, b2) = blurChain(sharp, sw)
                val gx = G.gx(sw)
                val dm = ctx.assets.open("scenes/${k}_depth.png").use { BitmapFactory.decodeStream(it) }
                val dq = coverInto(dm, 2 * swi, 180); dm.recycle()
                val ds = scaled(dq, gx, G.GY); dq.recycle()
                val px = IntArray(gx * G.GY); ds.getPixels(px, 0, gx, 0, 0, gx, G.GY)
                Scene(sharp, b1, b2, FloatArray(px.size) { (px[it] and 0xFF) / 255f }, gx, sw)
            }
        }
    }
    /* no depth: far at the top of the picture, near at the bottom */
    fun gradQ(gx: Int) = FloatArray(gx * G.GY) { val j = it / gx; ss(((j + .5f) / G.GY * 90 - 25) / 60) }

    /* small box blur (3 passes ≈ gaussian) */
    fun blur(b: Bitmap, r: Int): Bitmap {
        val w = b.width; val h = b.height; val a = IntArray(w * h); b.getPixels(a, 0, w, 0, 0, w, h)
        val t = IntArray(w * h)
        repeat(3) { box(a, t, w, h, r, true); box(t, a, w, h, r, false) }
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); o.setPixels(a, 0, w, 0, 0, w, h); return o
    }
    private fun box(s: IntArray, d: IntArray, w: Int, h: Int, r: Int, hor: Boolean) {
        val n = if (hor) w else h; val m = if (hor) h else w
        for (j in 0 until m) {
            var rs = 0; var gs = 0; var bs = 0
            fun at(i: Int): Int { val c = i.coerceIn(0, n - 1); return if (hor) s[j * w + c] else s[c * w + j] }
            for (i in -r..r) { val c = at(i); rs += c shr 16 and 255; gs += c shr 8 and 255; bs += c and 255 }
            val dv = 2 * r + 1
            for (i in 0 until n) {
                val idx = if (hor) j * w + i else i * w + j
                d[idx] = (0xFF shl 24) or ((rs / dv) shl 16) or ((gs / dv) shl 8) or (bs / dv)
                val cin = at(i + r + 1); val cout = at(i - r)
                rs += (cin shr 16 and 255) - (cout shr 16 and 255); gs += (cin shr 8 and 255) - (cout shr 8 and 255); bs += (cin and 255) - (cout and 255)
            }
        }
    }
}

/* ---------- blur masks: how much of each blur level shows at every scene cell ---------- */
class Masks(val m1: Bitmap, val m2: Bitmap)

fun buildMasks(p: SimP, sc: Scene): Masks {
    val gx = sc.gx; val gy = G.GY; val a1 = IntArray(gx * gy); val a2 = IntArray(gx * gy)
    val r = p.e; val pw = abs(r.sph) + abs(r.cyl)
    // outside the lens = the customer's own eye: myopia blurs far more than near, hyperopia blurs near more
    val sph = r.sph + r.cyl * .2f
    fun defo(q: Float): Float { val d = if (sph < 0) max(0f, -sph - 2.5f * q) else max(0f, sph + 2.5f * q - 1.5f) + sph * .35f; return clamp(d * .3f, 0f, 1f) }
    for (j in 0 until gy) {
        val v = (j + .5f) / gy * G.SH; val yc = -(v - p.gy) / p.k; val y = yc - 3
        val ey = (abs(yc) / p.lh).pow(p.np)
        for (i in 0 until gx) {
            val u = (i + .5f) / gx * sc.sw; val x = (u - p.gx) / p.k; val q = sc.q[j * gx + i]
            val be: Float = if (!p.noLens && ey + (abs(x) / p.lw).pow(p.np) <= 1f) {
                val t = if (x > 0) p.tb else p.ta
                val d = clearDist(p, t, x, y)
                val rxb = (1 + p.des(t).k * .06f * pw) * (1 + (r.idx - 1.5f) * 1.3f)
                val ba = if (d > 0) clamp(d * (if (p.sv) 1.6f else r.add) * t.gk * rxb * p.des(t).bl / 1.5f, 0f, 1f) * .6f else 0f
                val bd = if (r.on && p.depOk && !p.sv) clamp((abs(ss(-y / G.L) - q) - .16f) * 1.7f, 0f, .9f) else 0f
                // single vision: edge blur comes from the prescription, light at 0.00 and growing with power
                val svm = if (p.sv) (if (r.on) min(1f, pw / 4f) else .3f + .7f * min(1f, pw / 4f)) else 1f
                max((if (p.sv) ba else ba * 1.4f) * svm, bd)
            } else if (r.on) defo(q) else 0f
            a1[j * gx + i] = (255 * clamp(be / .45f, 0f, 1f)).toInt() shl 24
            a2[j * gx + i] = (255 * clamp((be - .45f) / .55f, 0f, 1f)).toInt() shl 24
        }
    }
    val m1 = Bitmap.createBitmap(gx, gy, Bitmap.Config.ARGB_8888); m1.setPixels(a1, 0, gx, 0, 0, gx, gy)
    val m2 = Bitmap.createBitmap(gx, gy, Bitmap.Config.ARGB_8888); m2.setPixels(a2, 0, gx, 0, 0, gx, gy)
    return Masks(m1, m2)
}

/* where the scene sits inside a panel (x0, pw) of the view */
data class Fit(val sc: Float, val ox: Float, val oy: Float, val x0: Float = 0f, val pw: Float = Float.MAX_VALUE) {
    fun x(u: Float) = ox + u * sc
    fun y(v: Float) = oy + v * sc
    fun u(x: Float) = (x - ox) / sc
    fun v(y: Float) = (y - oy) / sc
}

fun fitCover(w: Float, h: Float, sw: Float = G.SW, x0: Float = 0f): Fit { val sc = max(w / sw, h / G.SH); return Fit(sc, x0 + (w - sw * sc) / 2, (h - G.SH * sc) * .65f, x0, w) }
fun fitContain(w: Float, h: Float): Fit { val sc = min(w / G.SW, h / G.SH); return Fit(sc, (w - G.SW * sc) / 2, (h - G.SH * sc) / 2, 0f, w) }
/* full screen: the whole scene between the top selectors and the bottom controls, empty sky and desk edge cropped */
fun fitFull(pw: Float, h: Float, sw: Float, split: Boolean, x0: Float = 0f): Fit {
    val d = Res.dens; val top = (if (split) 54 else 4) * d; val av = h - top - 60 * d; val vh = G.FV1 - G.FV0
    val sc = min(pw / sw, av / vh)
    return Fit(sc, x0 + (pw - sw * sc) / 2, top + (av - vh * sc) / 2 - G.FV0 * sc, x0, pw)
}
/* full screen: the scene gets wider to fill the screen shape */
fun fullSW(w: Float, h: Float, split: Boolean): Float {
    val d = Res.dens; val av = h - (if (split) 54 else 4) * d - 60 * d; val pw = if (split) w / 2 else w
    return clamp(((G.FV1 - G.FV0) * pw / av).roundToInt().toFloat(), 160f, 420f)
}

private val fpaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

/* the composed view as a bitmap (drawn many times with different bends) */
private class Pic(val b: Bitmap)
private fun Canvas.drawPic(p: Pic) = drawBitmap(p.b, 0f, 0f, fpaint)

/* lens outline in scene units */
private fun lensPoly(p: SimP): Path {
    val path = Path(); val a0 = p.lw * p.k; val b0 = p.lh * p.k
    path.moveTo(p.gx + a0, p.gy)
    for (n in 1 until 80) {
        val a = n / 80.0 * PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
        path.lineTo(p.gx + a0 * sign(c) * abs(c).pow(2 / p.np), p.gy + b0 * sign(s) * abs(s).pow(2 / p.np))
    }
    path.close(); return path
}

/* lens outline in view pixels */
fun lensPath(p: SimP, f: Fit): Path { val m = Matrix(); m.setScale(f.sc, f.sc); m.postTranslate(f.ox, f.oy); return Path(lensPoly(p)).apply { transform(m) } }

/* edge of the clear zone on one side (scene units) */
private fun edgePath(path: Path, p: SimP, t: Lens, side: Int, y0: Float, y1: Float, move: Boolean = true) {
    if (p.sv) {
        val r0 = t.rc * rxNarrow(p, t); val n = 60
        for (j in 0..n) { val a = -PI / 2 + PI * j / n; val u = p.gx + side * r0 * cos(a).toFloat() * p.k; val v = p.gy - r0 * .85f * sin(a).toFloat() * p.k
            if (j == 0 && move) path.moveTo(u, v) else path.lineTo(u, v) }
        return
    }
    val n = 70
    for (j in 0..n) { val y = y0 + (y1 - y0) * j / n; val u = p.gx + side * halfW(p, t, y) * p.k; val v = p.gy - (y + 3) * p.k
        if (j == 0 && move) path.moveTo(u, v) else path.lineTo(u, v) }
}

/* the clear region (scene units) */
private fun clearPath(p: SimP, more: Float = 0f): Path {
    val path = Path()
    if (p.sv) {
        val n = 60; val rb = p.tb.rc * rxNarrow(p, p.tb) + more
        for (j in 0..n) { val a = -PI / 2 + PI * j / n; val u = p.gx + rb * cos(a).toFloat() * p.k; val v = p.gy - rb * .85f * sin(a).toFloat() * p.k; if (j == 0) path.moveTo(u, v) else path.lineTo(u, v) }
        val r0 = p.ta.rc * rxNarrow(p, p.ta) + more
        for (j in 0..n) { val a = PI / 2 + PI * j / n; path.lineTo(p.gx + r0 * cos(a).toFloat() * p.k, p.gy - r0 * .85f * sin(a).toFloat() * p.k) }
    } else {
        edgePath(path, p, p.tb, 1, 30f, -30f)
        val n = 70; for (j in 0..n) { val y = -30 + 60f * j / n; path.lineTo(p.gx - halfW(p, p.ta, y) * p.k, p.gy - (y + 3) * p.k) }
    }
    path.close(); return path
}

/* a rounded label (used outside the scene drawing, in view pixels) */
fun pill(c: Canvas, s: String, x: Float, y: Float, size: Float, bg: Int, fg: Int) {
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = size; color = fg; textAlign = Paint.Align.CENTER }
    val w = tp.measureText(s) + size * 1.3f; val h = size * 1.75f
    val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    c.drawRoundRect(RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), h / 2, h / 2, bp)
    c.drawText(s, x, y + size * .36f, tp)
}

/* which zone a lens point belongs to (for tapping zones on and off) */
fun zoneAt(p: SimP, f: Fit, px: Float, py: Float): Int {
    if (p.sv || p.noLens) return 0
    val u = f.u(px); val v = f.v(py)
    if ((abs(u - p.gx) / (p.lw * p.k)).pow(p.np) + (abs(v - p.gy) / (p.lh * p.k)).pow(p.np) > 1) return 0
    val y = -(v - p.gy) / p.k - 3
    return if (y >= G.zf()) ZFAR else if (y > G.zn()) ZMID else ZNEAR
}

/* ---------- drawing ---------- */
/* reusable bitmaps, one per use within a frame (a bitmap drawn to the screen must not change again in the same frame) */
private val pool = HashMap<String, Bitmap>()
private val compKeys = HashMap<String, Any>()
private fun buf(key: String, w: Int, h: Int): Bitmap {
    val cur = pool[key]
    if (cur != null && cur.width == w && cur.height == h && !cur.isRecycled) { cur.eraseColor(0); return cur }
    return Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888).also { pool[key] = it }
}

/* one blur level shown through its mask: blur level drawn at 4·SW×360, cut by the mask, like the web "tmp" canvas */
private fun masked(b: Bitmap, m: Bitmap, sw: Float): Bitmap {
    val t = Bitmap.createBitmap((4 * sw).roundToInt(), 360, Bitmap.Config.ARGB_8888); val c = Canvas(t); val r = RectF(0f, 0f, t.width.toFloat(), 360f)
    c.drawBitmap(b, null, r, fpaint)
    c.drawBitmap(m, null, r, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
    return t
}

/* draws the simulator: one panel normally, two side by side in full-screen comparison */
fun drawSim(c: Canvas, w: Float, h: Float, p: SimP, sc: Scene, f: Fit, labels: Boolean = true, sc2: Scene? = null): List<Fit> {
    if (p.fs && p.split) {
        val hw = w / 2
        val fa = fitFull(hw, h, p.sw, true, 0f); val fb = fitFull(hw, h, p.sw, true, hw)
        drawPanel(c, w, h, p.copy(tb = p.ta, split = false), sc, fa, labels, true)
        drawPanel(c, w, h, p.copy(ta = p.tb, dOv = -1, split = false), sc2 ?: sc, fb, labels, true)
        c.drawRect(hw - 1.5f * Res.dens, 0f, hw + 1.5f * Res.dens, h, Paint().apply { color = 0xFF0D1430.toInt() })
        return listOf(fa, fb)
    }
    drawPanel(c, w, h, p, sc, f, labels, false)
    return listOf(f)
}

private fun drawPanel(c: Canvas, W: Float, H: Float, p: SimP, sc: Scene, f: Fit, labels: Boolean, fsSplit: Boolean) {
    val x0 = f.x0; val pw = min(f.pw, W - x0); val s = f.sc
    val dst = RectF(f.ox, f.oy, f.ox + sc.sw * s, f.oy + G.SH * s)
    // the composed view (sharp + both blur levels) as one picture, so the lens can redraw it bent and magnified;
    // rebuilt only when something that changes it changed (not while only the eye or the tint moves)
    val pk = if (x0 > 0f) "1" else "0"
    val key = listOf(p.copy(eyeX = 0f, eyeY = 0f, swimA = 0f, swimPh = 0f, dk = 0f, tint = 0, peekName = null, ffP = 0f, ffA = 0f, tintLine = false), System.identityHashCode(sc), W, H, f)
    var comp = pool["comp$pk"]
    if (comp == null || compKeys[pk] != key || comp.width != W.toInt().coerceAtLeast(1) || comp.height != H.toInt().coerceAtLeast(1)) {
        val mk = buildMasks(p, sc)
        val t1 = masked(sc.b1, mk.m1, sc.sw); val t2 = masked(sc.b2, mk.m2, sc.sw)
        comp = buf("comp$pk", W.toInt().coerceAtLeast(1), H.toInt().coerceAtLeast(1))
        val pc = Canvas(comp)
        pc.clipRect(x0, 0f, x0 + pw, H)
        pc.drawColor(0xFF05081A.toInt())
        if (p.fs) { pc.drawBitmap(sc.b2, null, RectF(x0, 0f, x0 + pw, H), fpaint); pc.drawRect(x0, 0f, x0 + pw, H, Paint().apply { color = argb(.45f, 8, 12, 30) }) }
        pc.drawBitmap(sc.sharp, null, dst, fpaint); pc.drawBitmap(t1, null, dst, fpaint); pc.drawBitmap(t2, null, dst, fpaint)
        compKeys[pk] = key
    }
    val pic = Pic(comp!!)

    val save0 = c.save(); c.clipRect(x0, 0f, x0 + pw, H)
    c.drawBitmap(comp, 0f, 0f, fpaint)
    val r = p.e
    if (r.on && r.cyl != 0f && cylEff(r) > .02f) astig(c, pic, p, f, x0, pw, H)
    if (p.noLens) {
        c.restoreToCount(save0)
        if (labels) { val ts = max(2.3f * s, min(pw, H) * .036f); pill(c, L("👓 بدون عدسة: ده نظرك من غير نضارة", "👓 No lens: your eyes without glasses"), x0 + pw / 2, ts * 1.6f, ts, 0xE6FF8A3D.toInt(), 0xFF1B0C00.toInt()) }
        return
    }
    interior(c, pic, p, f, W, H)
    // ---------- overlays in scene units ----------
    val so = c.save(); c.translate(f.ox, f.oy); c.scale(s, s)
    val lp = lensPoly(p)
    val dim = Path().apply { addRect(-20f, -20f, sc.sw + 20, 110f, Path.Direction.CW); addPath(lp); fillType = Path.FillType.EVEN_ODD }
    c.drawPath(dim, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.26f, 8, 12, 30) })
    val sl = c.save(); c.clipPath(lp)
    fun vy(y: Float) = p.gy - (y + 3) * p.k
    val offs = if (!p.zoneTags) emptyList() else if (p.ta !== p.tb) listOf(-11f, 11f) else listOf(0f)
    // everything past the clear zone gets a light rose tint, so the size of the clear zone shows at a glance
    fun ring(inner: Path, outer: Path?, a: Float, col: Int) {
        val q = Path(inner); if (outer != null) q.addPath(outer) else q.addRect(-200f, -200f, sc.sw + 200, 300f, Path.Direction.CW)
        q.fillType = Path.FillType.EVEN_ODD; c.drawPath(q, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(a, col shr 16 and 255, col shr 8 and 255, col and 255) })
    }
    val far = p.zones and ZFAR != 0; val mid = p.zones and ZMID != 0; val near = p.zones and ZNEAR != 0
    if (p.sv) {
        if (p.zones != 0) {
            val clear = clearPath(p); val mild = clearPath(p, 5f)
            c.drawPath(clear, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.22f, 90, 225, 160) })
            ring(clear, mild, .26f, ZC_NEAR); ring(mild, null, .21f, ZC_SOFT)
            if (labels && p.zoneTags) zlabel(c, "✅", L("منطقة الوضوح", "Clear zone"), L("هنا الرؤية واضحة", "Sharp vision here"), p.gx, vy(-3f), s)
        }
    } else {
        if (far && mid && near) ring(clearPath(p), null, .19f, ZC_SOFT)
        if (far) { zoneFill(c, p, 30f, G.zf(), 110, 180, 255); if (labels) offs.forEach { zlabel(c, "🚗", L("بعيد", "Far"), L("أكتر من 2 متر", "Over 2 m"), p.gx + it, vy(7f), s) } }
        if (mid) { zoneFill(c, p, G.zf(), G.zn(), 90, 225, 160); if (labels) offs.forEach { zlabel(c, "💻", L("متوسط", "Intermediate"), L("من 60 سم لمتر", "60 cm to 1 m"), p.gx + it * .5f, vy(-.55f * G.L), s) } }
        if (near) { zoneFill(c, p, G.zn(), -30f, 255, 195, 90); if (labels) offs.forEach { zlabel(c, "📖", L("قريب", "Near"), L("من 35 لـ 40 سم", "35 to 40 cm"), p.gx + it * .5f, vy(-G.L - 3.2f), s) } }
    }
    if (p.zones != 0 && p.zoneTags) {
        val fy = vy(0f); val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.55f, 255, 255, 255); strokeWidth = .3f; style = Paint.Style.STROKE }
        c.drawLine(p.gx - 2, fy, p.gx + 2, fy, cp); c.drawLine(p.gx, fy - 2, p.gx, fy + 2, cp)
    }
    // clear-zone boundary
    for ((t, sd) in listOf(p.ta to -1, p.tb to 1)) {
        val ep = Path(); edgePath(ep, p, t, sd, 24f, -30f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        if (p.sv) {
            bp.strokeWidth = .17f; bp.pathEffect = DashPathEffect(floatArrayOf(1f, 1f), 0f); bp.color = argb(.55f, 20, 30, 60); c.drawPath(ep, bp)
            bp.pathEffect = DashPathEffect(floatArrayOf(1f, 1f), 1f); bp.color = argb(.8f, 255, 255, 255); c.drawPath(ep, bp)
        } else {
            bp.strokeWidth = .45f; bp.color = argb(.3f, 0, 0, 0); c.drawPath(ep, bp)
            bp.strokeWidth = .2f; bp.pathEffect = DashPathEffect(floatArrayOf(1.3f, 1f), 0f); bp.color = argb(.9f, 255, 255, 255); c.drawPath(ep, bp)
        }
    }
    if (p.ta !== p.tb) {
        c.drawLine(p.gx, p.gy - 40, p.gx, p.gy + 40, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.9f, 255, 255, 255); strokeWidth = .45f })
        if (labels) { val hw = p.lw * p.k; val w = .74f * hw; scenePill(c, p.ta.name(), p.gx - .42f * hw, p.gy - p.lh * p.k + 7.5f, s, w); scenePill(c, p.tb.name(), p.gx + .42f * hw, p.gy - p.lh * p.k + 7.5f, s, w) }
    }
    c.restoreToCount(sl)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = if (r.on) .9f else 2.4f; color = 0xFF12151D.toInt() }
    c.drawPath(lp, rim); rim.strokeWidth = .45f; rim.color = argb(.4f, 255, 255, 255); c.drawPath(lp, rim)
    c.restoreToCount(so)
    if (fsSplit && labels) pill(c, p.ta.name(), x0 + pw / 2, 30 * Res.dens, 15 * Res.dens, 0xF2E8C46A.toInt(), 0xFF231A04.toInt())
    extras(c, x0, pw, H, p, f, labels)
    c.restoreToCount(save0)
}

/* soft zone tint: a band inside the clear region, edges feathered */
private fun zoneFill(c: Canvas, p: SimP, yTop: Float, yBot: Float, r: Int, g: Int, b: Int) {
    fun vy(y: Float) = p.gy - (y + 3) * p.k
    val fe = 2.2f; val cs = c.save(); c.clipPath(clearPath(p))
    val v0 = vy(yTop + fe); val v1 = vy(yBot - fe); val t = (2 * fe * p.k) / (v1 - v0)
    val gp = Paint().apply { shader = LinearGradient(0f, v0, 0f, v1, intArrayOf(argb(0f, r, g, b), argb(.24f, r, g, b), argb(.24f, r, g, b), argb(0f, r, g, b)),
        floatArrayOf(0f, clamp(t, 0f, .5f), clamp(1 - t, .5f, 1f), 1f), Shader.TileMode.CLAMP) }
    c.drawRect(p.gx - 60, v0, p.gx + 60, v1, gp)
    c.restoreToCount(cs)
}

private val zt1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = -1 }
private val zt2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = argb(.9f, 220, 232, 255) }
/* zone label: icon + name on top, distance under it (positions in scene units, text drawn at view size so it stays crisp) */
private fun zlabel(c: Canvas, icon: String, str: String, sub: String, x0: Float, y0: Float, s: Float) {
    val cs = c.save(); c.scale(1 / s, 1 / s); val x = x0 * s; val y = y0 * s
    zt1.typeface = Res.bold; zt1.textSize = 2.5f * s; zt2.typeface = Res.med; zt2.textSize = 1.7f * s
    val t = "$icon $str"; val w = max(zt1.measureText(t), zt2.measureText(sub)) + 3.2f * s
    c.drawRoundRect(RectF(x - w / 2, y - 2.9f * s, x + w / 2, y + 2.9f * s), 2.2f * s, 2.2f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.62f, 10, 16, 40) })
    c.drawText(t, x, y + (-.9f + 2.5f * .35f) * s, zt1)
    c.drawText(sub, x, y + (1.5f + 1.7f * .34f) * s, zt2)
    c.restoreToCount(cs)
}

/* gold name pill over each half of a compared lens */
private fun scenePill(c: Canvas, str: String, x0: Float, y0: Float, s: Float, maxW: Float) {
    val cs = c.save(); c.scale(1 / s, 1 / s); val x = x0 * s; val y = y0 * s
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = 3.1f * s; textAlign = Paint.Align.CENTER; color = 0xFF231A04.toInt() }
    // long names get smaller instead of being cut by the lens edge
    val room = (maxW - 3) * s; val tw = tp.measureText(str); if (tw > room) tp.textSize *= room / tw
    val w = tp.measureText(str) + 3 * s
    c.drawRect(x - w / 2, y - 2.6f * s, x + w / 2, y + 2.6f * s, Paint().apply { color = argb(.95f, 240, 195, 106) })
    c.drawText(str, x, y + (.1f + 3.1f * .35f) * s, tp)
    c.restoreToCount(cs)
}

/* uncorrected astigmatism (only outside the lens shows it in the end; the lens redraws the corrected view) */
private fun astig(c: Canvas, pic: Pic, p: SimP, f: Fit, x0: Float, pw: Float, H: Float) {
    val r = p.e; val cy = abs(r.cyl); val e = cylEff(r); val a = r.axis * PI / 180; val dx = cos(a).toFloat(); val dy = -sin(a).toFloat(); val u = f.sc
    val len = (if (cy <= 1) e * .9f else .63f + (e - .7f) * .55f) * u
    val amix = if (cy <= 1) .25f + .5f * cy * cy else min(1f, .75f + .1f * (cy - 1))
    val sw = ceil(pw / 2).toInt(); val sh = ceil(H / 2).toInt()
    val smc = buf("smc" + (if (x0 > 0f) 1 else 0), sw, sh)
    val g = Canvas(smc); val nn = if (cy <= 1) 4 else min(10, 5 + (cy * 1.5f).roundToInt())
    for (k in 0 until nn) {
        val t = (k / (nn - 1f) - .5f) * len
        val ls = g.saveLayerAlpha(null, (255f / (k + 1)).roundToInt())
        g.scale(.5f, .5f); g.translate(-x0 + dx * t, dy * t); g.drawPic(pic)
        g.restoreToCount(ls)
    }
    c.drawBitmap(smc, null, RectF(x0, 0f, x0 + sw * 2, sh * 2f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (amix * (.7f + .3f * min(1f, e)) * 255).roundToInt() })
    if (cy > 1) {
        val gh = if (cy <= 2.5f) .07f + .08f * (cy - 1) / 1.5f else min(.28f, .15f + .05f * (cy - 2.5f)); val off = (.7f + .45f * e) * u
        val ls = c.saveLayerAlpha(null, (gh * (.6f + .4f * min(1f, e / 1.5f)) * 255).roundToInt())
        c.translate(dx * off, dy * off); c.drawPic(pic); c.restoreToCount(ls)
    }
}

/* inside the lens: magnification / minification, the bend past the clear zone, edge softness and the coating look */
private fun interior(c: Canvas, pic: Pic, p: SimP, f: Fit, W: Float, H: Float) {
    val (mA, mP) = magXY(p); val s = f.sc
    val cx = f.x(p.gx); val cy = f.y(p.gy); val axDeg = -p.e.axis.toFloat()
    val Rx = p.lw * p.k * s; val Ry = p.lh * p.k * s
    val lp = lensPath(p, f)
    val halves = if (p.ta === p.tb) listOf(0 to p.ta) else listOf(-1 to p.ta, 1 to p.tb)
    fun half(cv: Canvas, side: Int) { if (side < 0) cv.clipRect(-1e5f, -1e5f, cx, 1e5f) else if (side > 0) cv.clipRect(cx, -1e5f, 1e5f, 1e5f) }
    /* the rings: drawn from the edge inwards, each clipped to its own band so every pixel is drawn once */
    fun rings(cv: Canvas) {
        val c0 = cv.save(); cv.clipPath(lp)
        for ((side, t) in halves) {
            val c1 = cv.save(); half(cv, side)
            val r = p.e
            val kd = DZ[p.desI(t)] * (1 + .06f * abs(r.sph)) * (if (r.sph > 0) -1 else 1) * (if (r.on) min(1f, (abs(r.sph) + abs(r.cyl)) / 4) else 1f)
            val cr = if (p.sv) t.rc * rxNarrow(p, t) else min(p.lw, halfW(p, t, 0f)); val t0 = clamp(cr / p.lw, .25f, .92f)
            val nr = if (abs(kd) > .002f || p.swimA > 0) (if (p.live) 7 else 14) else 0
            fun dr(tt: Float, ti: Float, fc: Float, wg: Float) {
                val c2 = cv.save(); val path = Path()
                if (tt < 1) path.addOval(RectF(cx - Rx * tt, cy - Ry * tt, cx + Rx * tt, cy + Ry * tt), Path.Direction.CW) else path.addRect(-1e5f, -1e5f, 1e5f, 1e5f, Path.Direction.CW)
                if (ti > 0) path.addOval(RectF(cx - Rx * ti, cy - Ry * ti, cx + Rx * ti, cy + Ry * ti), Path.Direction.CW)
                path.fillType = Path.FillType.EVEN_ODD; cv.clipPath(path)
                if (p.swimA > 0 && wg > 0) { val q = p.swimA * wg * p.k * s; cv.translate(q * sin(p.swimPh), q * .45f * sin(p.swimPh * 1.37f + .6f)) }
                cv.translate(cx, cy); cv.rotate(axDeg); cv.scale(mA * fc, mP * fc); cv.rotate(-axDeg); cv.translate(-cx, -cy)
                cv.drawPic(pic); cv.restoreToCount(c2)
            }
            for (n in nr downTo 1) {
                val tt = t0 + (1 - t0) * n / nr; val ti = t0 + (1 - t0) * (n - 1) / nr; val tm = (t0 + (1 - t0) * (n - .5f) / nr - t0) / (1 - t0)
                dr(if (n == nr) 1f else tt, ti * .995f, 1 - kd * tm * tm, tm.pow(1.5f))
            }
            dr(if (nr > 0) t0 else 1f, 0f, 1f, 0f)
            cv.restoreToCount(c1)
        }
        cv.restoreToCount(c0)
    }
    rings(c)
    // edge softness: a light blur from between the clear centre and the rim, growing toward the edge
    val bx = max(0f, floor(cx - Rx)); val by = max(0f, floor(cy - Ry)); val bw = min(W, ceil(cx + Rx)) - bx; val bh = min(H, ceil(cy + Ry)) - by
    val q = 5f; val qw = ceil(bw / q).toInt(); val qh = ceil(bh / q).toInt()
    val pk = if (f.x0 > 0f) 1 else 0
    val e0b = if (bw > 8 && bh > 8) buf("e0$pk", qw, qh) else null
    if (e0b != null) { val e0 = Canvas(e0b); e0.scale(1 / q, 1 / q); e0.translate(-bx, -by); rings(e0) }
    val cl = c.save(); c.clipPath(lp)
    for ((side, t) in halves) {
        val c1 = c.save(); half(c, side)
        val r = p.e
        val eb = EB[p.desI(t)] * (if (r.on) clamp(.45f + (abs(r.sph) + abs(r.cyl)) / 5, .3f, 1.3f) else 1f)
        if (eb > .02f && e0b != null) {
            val e1b = buf("e1$pk$side", qw, qh); val e1 = Canvas(e1b)
            e1.drawBitmap(e0b, null, RectF(-.6f, -.6f, qw + .6f, qh + .6f), fpaint)
            e1.drawBitmap(e0b, null, RectF(.6f, .6f, qw - .6f, qh - .6f), fpaint)
            val dr = cr0(p, t); val t0 = clamp(dr / p.lw, .25f, .92f); val i0 = clamp(t0 * 1.12f, .3f, .95f)
            val ex = (cx - bx) / q; val ey = (cy - by) / q; val rx = Rx / q; val ry = Ry / q
            val gs = e1.save(); e1.translate(ex, ey); e1.scale(1f, ry / rx)
            val R = rx * 1.02f; val p0 = i0 / 1.02f; val pm = p0 + .35f * (1 - p0)
            e1.drawRect(-rx * 1.2f, -rx * 1.2f, rx * 1.2f, rx * 1.2f, Paint().apply {
                shader = RadialGradient(0f, 0f, R, intArrayOf(0, 0, argb(eb * .35f, 0, 0, 0), argb(eb, 0, 0, 0)), floatArrayOf(0f, p0, pm, 1f), Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            e1.restoreToCount(gs)
            c.drawBitmap(e1b, null, RectF(bx, by, bx + qw * q, by + qh * q), fpaint)
        }
        // coating look: off-white cast, then the anti-reflection colour
        val box = RectF(cx - Rx, cy - Ry, cx + Rx, cy + Ry)
        val ow = offWhite(t)
        if (ow > 0) c.drawRect(box, multiply(0xFFFFE9B8.toInt(), ow))
        val (ar, ag, ab) = if (arcBlue(t)) Triple(90, 150, 255) else Triple(80, 220, 140)
        c.drawRect(box, Paint().apply { shader = RadialGradient(cx - Rx * .55f, cy - Ry * .6f, Rx * .7f, argb(.2f, ar, ag, ab), argb(0f, ar, ag, ab), Shader.TileMode.CLAMP); xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) })
        c.restoreToCount(c1)
    }
    // smart lens tint: multiply the colour inside the lens by how dark it is right now
    if (p.tint != 0 && p.dk > .005f) {
        c.drawPaint(multiply(p.tint, min(1f, p.dk * 1.15f)))
        c.drawPaint(Paint().apply { color = 0xFF000000.toInt(); alpha = (p.dk * .22f * 255).toInt() })
    }
    c.restoreToCount(cl)
}
/* "multiply" blend at a given strength, like the web canvas: the colour is mixed toward white first and drawn fully opaque,
   because Android's MULTIPLY mode also multiplies the alpha and would turn a faint layer almost black */
private fun multiply(col: Int, a: Float): Paint {
    fun ch(v: Int) = (255 - a * (255 - v)).roundToInt().coerceIn(0, 255)
    return Paint().apply { color = (0xFF shl 24) or (ch(col shr 16 and 255) shl 16) or (ch(col shr 8 and 255) shl 8) or ch(col and 255); xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
}
private fun cr0(p: SimP, t: Lens) = if (p.sv) t.rc * rxNarrow(p, t) else min(p.lw, halfW(p, t, 0f))

/* sun line, peek name, eye, FreeForm dots (view pixels) */
private fun extras(c: Canvas, x0: Float, pw: Float, h: Float, p: SimP, f: Fit, labels: Boolean) {
    val d = Res.dens
    if (p.tintLine && labels) {
        val lx = f.x(p.sw / 2)
        val lpnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x80000000.toInt(); strokeWidth = 6 * d }
        c.drawLine(lx, 0f, lx, h, lpnt); lpnt.color = 0xFFFFD23F.toInt(); lpnt.strokeWidth = 3 * d; c.drawLine(lx, 0f, lx, h, lpnt)
        pill(c, L("☀️ برّه", "☀️ Outside"), lx + 52 * d, h * .42f, 15 * d, 0xFFFFD23F.toInt(), 0xFF3A2A00.toInt())
        pill(c, L("🏠 جوه", "🏠 Inside"), lx - 52 * d, h * .42f, 15 * d, 0xE60D1430.toInt(), -1)
    }
    if (p.peekName != null && labels) pill(c, p.peekName, x0 + pw / 2, 26 * d, 14 * d, 0xFFFF8A3D.toInt(), 0xFF1B0C00.toInt())
    if (!p.eyeX.isNaN()) drawEye(c, x0, pw, h, p, f)
    when (p.demoK) { "straight" -> demoGrid(c, p, f); "thin" -> demoThin(c, x0, p); "eyes" -> demoEyes(c, x0, p) }
    if (p.ffP >= 0 && p.ffA > 0) {
        // FreeForm demo: dots spreading over the lens from the centre outward
        val cx = f.x(p.gx); val cy = f.y(p.gy); val rx = p.lw * p.k * f.sc; val ry = p.lh * p.k * f.sc; val n = 13; val st = rx * 2 / n
        val dp = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..n) for (j in 0..(n * ry / rx).toInt()) {
            val x = cx - rx + i * st; val y = cy - ry + j * st; val r = hypot((x - cx) / rx, (y - cy) / ry)
            if (r > .98f || r > p.ffP * 1.05f) continue
            val fresh = clamp((p.ffP * 1.05f - r) / .12f, 0f, 1f)
            dp.color = if (fresh < 1) 0xFFFFD23F.toInt() else 0xFF9FE6FF.toInt(); dp.alpha = (p.ffA * (.35f + .65f * (1 - fresh * .6f)) * 255).toInt()
            c.drawCircle(x, y, max(3f, .35f * p.k * f.sc) * (if (fresh < 1) 1.5f else 1f), dp)
        }
    }
}

/* eye mode: what the eye sees where it looks inside the lens */
fun eyeInfo(p: SimP): Pair<Float, Float> {
    val t = if (p.eyeX > 0 && p.split) p.tb else p.ta
    val x = p.eyeX / p.k; val y = -p.eyeY / p.k - 3
    return clearDist(p, t, x, y) to y
}

private fun drawEye(c: Canvas, x0: Float, pw: Float, h: Float, p: SimP, f: Fit) {
    if (p.noLens) return
    val d = Res.dens
    val (dd, y) = eyeInfo(p)
    val lab = when {
        dd <= 0 -> if (p.sv) L("✅ واضح", "✅ Clear") else L("✅ واضح · ", "✅ Clear · ") + if (y > G.zf()) L("بعيد", "Far") else if (y > G.zn()) L("متوسط", "Intermediate") else L("قريب", "Near")
        dd < 2.5f -> L("〰️ تشويش خفيف", "〰️ Slight blur")
        else -> if (p.sv) L("〰️ طرف العدسة: تشويش", "〰️ Lens edge: blur") else L("〰️ جناب العدسة: تشويش وتمايل", "〰️ Lens sides: blur and swim")
    }
    val col = if (dd <= 0) 0xFF2ECC71.toInt() else if (dd < 2.5f) 0xFFFFD23F.toInt() else 0xFFFF7A59.toInt()
    var ex = f.x(p.gx + p.eyeX); val ey = f.y(p.gy + p.eyeY); val r = max(9 * f.sc, 26 * d)
    c.drawRect(x0, 0f, x0 + pw, h, Paint().apply { shader = RadialGradient(ex, ey, r * 2.2f, intArrayOf(argb(0f, 5, 8, 20), argb(0f, 5, 8, 20), argb(.42f, 5, 8, 20)), floatArrayOf(0f, .25f, 1f), Shader.TileMode.CLAMP) })
    val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; color = argb(.45f, 0, 0, 0) }
    c.drawCircle(ex, ey, r * .55f, rp); rp.strokeWidth = 1.6f * d; rp.color = col; c.drawCircle(ex, ey, r * .55f, rp)
    c.drawCircle(ex, ey, 1.8f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = 13 * d; color = col; textAlign = Paint.Align.CENTER }
    val w = tp.measureText(lab) + 18 * d
    var ty = ey + r * .55f + 16 * d; if (ty > h - 16 * d) ty = ey - r * .55f - 16 * d
    ex = clamp(ex, x0 + w / 2 + 6 * d, x0 + pw - w / 2 - 6 * d)
    c.drawRoundRect(RectF(ex - w / 2, ty - 12 * d, ex + w / 2, ty + 12 * d), 12 * d, 12 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.88f, 13, 20, 48) })
    c.drawText(lab, ex, ty + 13 * d * .35f, tp)
}

/* the simulator as a picture (for the lens card and the "what you lose" view) */
fun renderSim(ctx: Context, p: SimP, w: Int, h: Int, contain: Boolean = false, labels: Boolean = true): Bitmap {
    val q = p.copy(eyeX = Float.NaN, swimA = 0f, peekName = null, tintLine = false, fs = false)
    val sc = Res.scene(ctx, q.scene)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val f = if (contain) fitContain(w.toFloat(), h.toFloat()) else fitCover(w.toFloat(), h.toFloat())
    drawSim(Canvas(bmp), w.toFloat(), h.toFloat(), q, sc, f, labels)
    return bmp
}

/* ---------- lens design demos ---------- */
/* design index while morphing from spherical (0) to the lens's own design */
private fun demoDes(p: SimP) = p.demoM * p.ta.d

/* straight lines: a grid over the lens, bent at the sides by the design's edge distortion (stronger for spherical) */
private fun demoGrid(c: Canvas, p: SimP, f: Fit) {
    val cx = f.x(p.gx); val cy = f.y(p.gy); val Rx = p.lw * p.k * f.sc; val Ry = p.lh * p.k * f.sc; val d = Res.dens
    val di = demoDes(p); val i0 = di.toInt().coerceIn(0, 2); val fr = di - i0
    val t00 = clamp(cr0(p, p.ta) / p.lw, .25f, .92f)
    // never so strong that a line folds back on itself
    val kd = (DZ[i0] * (1 - fr) + DZ[min(3, i0 + 1)] * fr) * min(4f, .85f * (1 - t00) / (3 - t00) / DZ[0])
    val t0 = clamp(cr0(p, p.ta) / p.lw, .25f, .92f)
    fun map(x: Float, y: Float): Pair<Float, Float> {
        val rn = hypot((x - cx) / Rx, (y - cy) / Ry); val tm = clamp((rn - t0) / (1 - t0), 0f, 1f); val fc = 1 - kd * tm * tm
        return (cx + (x - cx) * fc) to (cy + (y - cy) * fc)
    }
    val cs = c.save(); c.clipPath(lensPath(p, f))
    val under = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.8f * d; color = argb(.3f, 0, 0, 0) }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = .8f * d; color = argb(.8f, 255, 255, 255) }
    val paths = ArrayList<Path>()
    for (i in -4..4) {
        val pv = Path(); val ph = Path()
        for (j in 0..48) {
            val s = -1f + 2f * j / 48
            val (ax, ay) = map(cx + i * Rx / 4.4f, cy + s * Ry); if (j == 0) pv.moveTo(ax, ay) else pv.lineTo(ax, ay)
            val (bx, by) = map(cx + s * Rx, cy + i * Ry / 4.4f); if (j == 0) ph.moveTo(bx, by) else ph.lineTo(bx, by)
        }
        paths.add(pv); if (i in -3..3) paths.add(ph)
    }
    paths.forEach { c.drawPath(it, under) }; paths.forEach { c.drawPath(it, line) }
    c.restoreToCount(cs)
}

/* a small card in the corner of the picture */
private fun demoCard(c: Canvas, x0: Float, w: Float, h: Float): RectF {
    val d = Res.dens; val r = RectF(x0 + 10 * d, 10 * d, x0 + 10 * d + w, 10 * d + h)
    c.drawRoundRect(r, 14 * d, 14 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.9f, 11, 17, 40) })
    c.drawRoundRect(r, 14 * d, 14 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = argb(.6f, 232, 196, 106) })
    return r
}
private fun cardText(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int) =
    c.drawText(s, x, y, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = size; color = col; textAlign = Paint.Align.CENTER })

/* the lens seen from the side: spherical is bulged with thick edges, aspheric flatter and thinner, double aspheric flattest */
private fun demoThin(c: Canvas, x0: Float, p: SimP) {
    val d = Res.dens; val r = demoCard(c, x0, 170 * d, 150 * d)
    val di = demoDes(p); val plus = p.e.sph > 0
    // front and back curves (illustrative shape, minus lens unless the prescription is plus)
    val cf = .30f - .10f * min(di, 1f) - .06f * max(0f, di - 1); val cb = cf + .45f
    val a4 = .14f * min(di, 1f) + .08f * max(0f, di - 1)
    val cxm = r.centerX(); val top = r.top + 14 * d; val hh = 92 * d; val sc = 26 * d
    fun thick(y: Float) = if (plus) max(.05f, .5f - .45f * y * y + a4 * y * y * y * y) else .07f + .45f * y * y - a4 * y * y * y * y
    val front = Path(); val back = Path(); val shape = Path()
    for (j in 0..40) { val y = -1 + 2f * j / 40; val fx = cxm - 14 * d + cf * y * y * sc * 2; val yy = top + (y + 1) / 2 * hh
        if (j == 0) { front.moveTo(fx, yy); shape.moveTo(fx, yy) } else { front.lineTo(fx, yy); shape.lineTo(fx, yy) } }
    for (j in 40 downTo 0) { val y = -1 + 2f * j / 40; val fx = cxm - 14 * d + cf * y * y * sc * 2; val bx = fx + thick(y) * sc * 3f; val yy = top + (y + 1) / 2 * hh
        shape.lineTo(bx, yy); if (j == 40) back.moveTo(bx, yy) else back.lineTo(bx, yy) }
    shape.close()
    c.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.35f, 150, 190, 255) })
    val g = 0xFFE8C46A.toInt(); val n = 0xFF7D89B3.toInt()
    c.drawPath(front, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (if (di >= .5f) 2.6f else 1.6f) * d; color = if (di >= .5f) g else n })
    c.drawPath(back, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (if (di >= 1.5f) 2.6f else 1.6f) * d; color = if (di >= 1.5f) g else n })
    val name = if (p.demoM < .5f) L("سفريك", "Spherical") else if (p.ta.d == 2) L("دبل أسفريك", "Double aspheric") else L("أسفريك", "Aspheric")
    cardText(c, name, r.centerX(), r.bottom - 28 * d, 13 * d, if (p.demoM < .5f) -1 else g)
    cardText(c, if (p.demoM < .5f) L("أطراف أتخن ومنفوخة", "Thicker, bulged edges") else L("أفلت وأرفع على الأطراف", "Flatter, thinner edges"), r.centerX(), r.bottom - 11 * d, 10.5f * d, argb(.85f, 220, 228, 251))
}

/* the wearer's eyes seen by other people: spherical shrinks (minus) or enlarges (plus) them more */
private fun demoEyes(c: Canvas, x0: Float, p: SimP) {
    val d = Res.dens; val r = demoCard(c, x0, 190 * d, 132 * d)
    val P = if (p.rx.on && p.e.sph != 0f) p.e.sph else -4f
    val di = demoDes(p); val k = 1.3f * (1.5f - .25f * di)
    val m = 1f / (1 - .012f * k * P); val s = 1 + (m - 1) * 2.2f      // shown a little stronger so the change reads on a phone
    val cy = r.top + 50 * d; val ew = 30 * d
    for (side in listOf(-1, 1)) {
        val cx = r.centerX() + side * 44 * d
        val lens = RectF(cx - 38 * d, cy - 26 * d, cx + 38 * d, cy + 26 * d)
        c.drawRoundRect(lens, 18 * d, 18 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(.18f, 150, 190, 255) })
        c.drawRoundRect(lens, 18 * d, 18 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; color = 0xFF12151D.toInt() })
        val w = ew * s; val hgt = w * .5f
        val eye = Path().apply { moveTo(cx - w / 2, cy); quadTo(cx, cy - hgt * 1.2f, cx + w / 2, cy); quadTo(cx, cy + hgt * 1.2f, cx - w / 2, cy); close() }
        c.drawPath(eye, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F1EC.toInt() })
        c.drawCircle(cx, cy, hgt * .62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B3A1E.toInt() })
        c.drawCircle(cx, cy, hgt * .3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt() })
    }
    c.drawRect(r.centerX() - 7 * d, cy - 3 * d, r.centerX() + 7 * d, cy, Paint().apply { color = 0xFF12151D.toInt() })
    val sph = p.demoM < .5f
    cardText(c, if (sph) L("سفريك", "Spherical") else if (p.ta.d == 2) L("دبل أسفريك", "Double aspheric") else L("أسفريك", "Aspheric"), r.centerX(), r.bottom - 28 * d, 13 * d, if (sph) -1 else 0xFFE8C46A.toInt())
    cardText(c, if (sph) (if (P < 0) L("العين بتبان أصغر", "Eyes look smaller") else L("العين بتبان أكبر", "Eyes look bigger")) else L("العين أقرب لحجمها الطبيعي", "Eyes closer to their real size"),
        r.centerX(), r.bottom - 11 * d, 10.5f * d, argb(.85f, 220, 228, 251))
}
