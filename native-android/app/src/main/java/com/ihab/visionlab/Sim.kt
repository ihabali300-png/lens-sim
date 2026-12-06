package com.ihab.visionlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/* ---------- lens geometry (same model as the web version) ---------- */
object G {
    const val SW = 160f; const val SH = 90f      // scene size in scene units
    const val K = 1.6f                            // scene units per lens unit
    const val L = 14f; const val M = 2.2f
    const val GX = 160; const val GY = 90         // blur mask grid
    fun zf() = -.2f * L
    fun zn() = -.9f * L
}

/* frame test: shape and eye size change the lens outline */
data class Frame(val ar: String, val en: String, val ic: String, val h: Float, val np: Float)
val FRAMES = linkedMapOf(
    "rect" to Frame("مستطيل", "Rectangle", "▭", 18f / 26f, 3.2f), "square" to Frame("مربع", "Square", "▢", .8f, 5f),
    "oval" to Frame("بيضاوي", "Oval", "⬭", .66f, 2.1f), "round" to Frame("دائري", "Round", "◯", .94f, 2f))
val FSIZE = linkedMapOf("S" to Triple("صغير", "Small", .86f), "M" to Triple("وسط", "Medium", 1f), "L" to Triple("كبير", "Large", 1.14f))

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
) {
    val live get() = scene == "live" || scene == "photo"
    val lw get() = 26f * (FSIZE[fsize]?.third ?: 1f)
    val lh get() = lw * (FRAMES[frame]?.h ?: (18f / 26f))
    val np get() = FRAMES[frame]?.np ?: 3.2f
    fun des(t: Lens): Design = if (dOv >= 0 && t === ta) DESIGNS[dOv] else t.design
}

private fun clamp(v: Float, a: Float, b: Float) = max(a, min(b, v))
private fun ss(t0: Float): Float { val t = clamp(t0, 0f, 1f); return t * t * (3 - 2 * t) }
private fun sig(z: Float) = 1f / (1f + exp(-z))
private fun spl(z: Float) = if (z > 20) z else ln1p(exp(z))

fun rxNarrow(p: SimP, t: Lens): Float {
    val q = p.des(t).k; val ob = abs(sin(2 * p.rx.axis * PI / 180)).toFloat()
    return 1f / (1f + q * (.06f * abs(p.rx.sph) + .05f * abs(p.rx.cyl) * (1 + .5f * ob)))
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

/* ---------- scene photos: sharp copy, two blur levels and the depth map (bright = near) ---------- */
class Scene(val sharp: Bitmap, val b1: Bitmap, val b2: Bitmap, val q: FloatArray)

object Res {
    private val scenes = HashMap<String, Scene>()
    var photo: Scene? = null
    var bold: Typeface = Typeface.DEFAULT_BOLD; var med: Typeface = Typeface.DEFAULT
    fun init(ctx: Context) {
        try { ResourcesCompat.getFont(ctx, R.font.plex_bold)?.let { bold = it }; ResourcesCompat.getFont(ctx, R.font.plex_medium)?.let { med = it } } catch (_: Exception) {}
    }
    fun scene(ctx: Context, k: String): Scene = when (k) {
        "live" -> Live.scene ?: scene(ctx, "office")
        "photo" -> photo ?: scene(ctx, "office")
        else -> scenes.getOrPut(k) {
            val src = ctx.assets.open("scenes/$k.jpg").use { BitmapFactory.decodeStream(it) }
            val sharp = Bitmap.createScaledBitmap(src, 1280, 720, true)
            val b1 = blur(Bitmap.createScaledBitmap(src, 320, 180, true), 3)
            val b2 = blur(Bitmap.createScaledBitmap(src, 128, 72, true), 3)
            if (src != sharp) src.recycle()
            val dm = ctx.assets.open("scenes/${k}_depth.png").use { BitmapFactory.decodeStream(it) }
            val ds = Bitmap.createScaledBitmap(dm, G.GX, G.GY, true)
            val px = IntArray(G.GX * G.GY); ds.getPixels(px, 0, G.GX, 0, 0, G.GX, G.GY)
            Scene(sharp, b1, b2, FloatArray(px.size) { (px[it] and 0xFF) / 255f })
        }
    }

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
    val gx = G.GX; val gy = G.GY; val a1 = IntArray(gx * gy); val a2 = IntArray(gx * gy)
    val pw = abs(p.rx.sph) + abs(p.rx.cyl)
    // the customer's own eye without glasses: myopia blurs far, hyperopia blurs near
    val sph = p.rx.sph + p.rx.cyl * .2f
    fun defo(q: Float): Float { val d = if (sph < 0) max(0f, -sph - 2.5f * q) else max(0f, sph + 2.5f * q - 1.5f) + sph * .35f; return clamp(d * .3f, 0f, 1f) }
    for (j in 0 until gy) {
        val v = (j + .5f) / gy * G.SH; val yc = -(v - p.gy) / G.K; val y = yc - 3
        val ey = (abs(yc) / p.lh).pow(p.np)
        for (i in 0 until gx) {
            val u = (i + .5f) / gx * G.SW; val x = (u - p.gx) / G.K; val q = sc.q[j * gx + i]
            val be: Float = if (!p.noLens && ey + (abs(x) / p.lw).pow(p.np) <= 1f) {
                val t = if (x > 0) p.tb else p.ta
                val d = clearDist(p, t, x, y)
                val rxb = (1 + p.des(t).k * .06f * pw) * (1 + (p.rx.idx - 1.5f) * 1.3f)
                val ba = if (d > 0) clamp(d * (if (p.sv) 1.6f else p.rx.add) * t.gk * rxb * p.des(t).bl / 1.5f, 0f, 1f) * .6f else 0f
                val bd = if (!p.sv && !p.live) clamp((abs(ss(-y / G.L) - q) - .16f) * 1.7f, 0f, .9f) else 0f
                val svm = if (p.sv) (if (p.rx.on) min(1f, pw / 4f) else .3f + .7f * min(1f, pw / 4f)) else 1f
                max((if (p.live && !p.sv) ba * 1.4f else ba) * svm, bd)
            } else if (p.rx.on) defo(q) else if (p.live) 0f else .3f + .5f * q
            a1[j * gx + i] = (255 * clamp(be / .45f, 0f, 1f)).toInt() shl 24
            a2[j * gx + i] = (255 * clamp((be - .45f) / .55f, 0f, 1f)).toInt() shl 24
        }
    }
    val m1 = Bitmap.createBitmap(gx, gy, Bitmap.Config.ARGB_8888); m1.setPixels(a1, 0, gx, 0, 0, gx, gy)
    val m2 = Bitmap.createBitmap(gx, gy, Bitmap.Config.ARGB_8888); m2.setPixels(a2, 0, gx, 0, 0, gx, gy)
    return Masks(m1, m2)
}

/* where the scene sits inside a view of w×h pixels */
data class Fit(val sc: Float, val ox: Float, val oy: Float) {
    fun x(u: Float) = ox + u * sc
    fun y(v: Float) = oy + v * sc
    fun u(x: Float) = (x - ox) / sc
    fun v(y: Float) = (y - oy) / sc
}

fun fitCover(w: Float, h: Float): Fit { val sc = max(w / G.SW, h / G.SH); return Fit(sc, (w - G.SW * sc) / 2, (h - G.SH * sc) * .65f) }
fun fitContain(w: Float, h: Float): Fit { val sc = min(w / G.SW, h / G.SH); return Fit(sc, (w - G.SW * sc) / 2, (h - G.SH * sc) / 2) }

private val fpaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
private val dstIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }

fun lensPath(p: SimP, f: Fit): Path {
    val path = Path(); val rx = (p.lw * G.K) * f.sc; val ry = (p.lh * G.K) * f.sc
    val cx = f.x(p.gx); val cy = f.y(p.gy)
    for (n in 0..96) {
        val a = n / 96.0 * PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
        val x = cx + rx * sign(c) * abs(c).pow(2 / p.np); val y = cy + ry * sign(s) * abs(s).pow(2 / p.np)
        if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close(); return path
}

/* the clear region of the lens as a path (corridor for progressive, round for single vision) */
private fun clearPath(p: SimP, f: Fit): Path {
    val path = Path(); val n = 80
    fun vx(x: Float) = f.x(p.gx + x * G.K)
    fun vy(y: Float) = f.y(p.gy - (y + 3) * G.K)
    if (p.sv) {
        for (k in 0..n) {
            val a = k / n.toDouble() * PI * 2
            val c = cos(a).toFloat(); val t = if (c > 0) p.tb else p.ta; val rr = t.rc * rxNarrow(p, t)
            val x = rr * c; val y = rr * .85f * sin(a).toFloat() - 3
            if (k == 0) path.moveTo(vx(x), vy(y)) else path.lineTo(vx(x), vy(y))
        }
    } else {
        for (k in 0..n) { val y = 30 - 60f * k / n; val x = halfW(p, p.tb, y); if (k == 0) path.moveTo(vx(x), vy(y)) else path.lineTo(vx(x), vy(y)) }
        for (k in 0..n) { val y = -30 + 60f * k / n; path.lineTo(vx(-halfW(p, p.ta, y)), vy(y)) }
    }
    path.close(); return path
}

fun pill(c: Canvas, s: String, x: Float, y: Float, size: Float, bg: Int, fg: Int) {
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = size; color = fg; textAlign = Paint.Align.CENTER }
    val w = tp.measureText(s) + size * 1.3f; val h = size * 1.75f
    val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    c.drawRoundRect(RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), h / 2, h / 2, bp)
    c.drawText(s, x, y + size * .36f, tp)
}

/* which zone a lens point belongs to (for tapping zones on and off) */
fun zoneAt(p: SimP, f: Fit, px: Float, py: Float): Int {
    val x = (f.u(px) - p.gx) / G.K; val yc = -(f.v(py) - p.gy) / G.K; val y = yc - 3
    if (p.noLens || !inLens(p, x, yc)) return 0
    if (p.sv) return ZFAR or ZMID or ZNEAR
    return if (y > G.zf()) ZFAR else if (y > G.zn()) ZMID else ZNEAR
}

/* draws the full simulator view: scene, blur where the lens is not clear, the frame, zones and labels */
fun drawSim(c: Canvas, w: Float, h: Float, p: SimP, sc: Scene, mk: Masks, f: Fit, labels: Boolean = true) {
    if (p.swimA > .01f && !p.noLens) {
        // swim: draw the view into a picture, then push the lens edges back and forth over it
        val bmp = Bitmap.createBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        drawBase(Canvas(bmp), p, sc, mk, f)
        c.drawBitmap(bmp, 0f, 0f, null)
        val cx = f.x(p.gx); val cy = f.y(p.gy); val rx = p.lw * G.K * f.sc; val ry = p.lh * G.K * f.sc
        val x0 = (cx - rx * 1.1f).toInt().coerceIn(0, bmp.width - 2); val y0 = (cy - ry * 1.1f).toInt().coerceIn(0, bmp.height - 2)
        val x1 = (cx + rx * 1.1f).toInt().coerceIn(x0 + 1, bmp.width); val y1 = (cy + ry * 1.1f).toInt().coerceIn(y0 + 1, bmp.height)
        val crop = Bitmap.createBitmap(bmp, x0, y0, x1 - x0, y1 - y0)
        val nx = 24; val ny = 16; val verts = FloatArray((nx + 1) * (ny + 1) * 2); var k = 0
        for (j in 0..ny) for (i in 0..nx) {
            val x = x0 + (x1 - x0) * i / nx.toFloat(); val y = y0 + (y1 - y0) * j / ny.toFloat()
            val wgt = ss((hypot((x - cx) / rx, (y - cy) / ry) - .25f) / .75f)
            val amp = p.swimA * wgt * 1.6f * f.sc
            verts[k++] = x + amp * sin(p.swimPh + y / (6f * f.sc)); verts[k++] = y + amp * .6f * cos(p.swimPh * .8f + x / (7f * f.sc))
        }
        val cs = c.save(); c.clipPath(lensPath(p, f))
        c.drawBitmapMesh(crop, nx, ny, verts, 0, null, 0, fpaint)
        c.restoreToCount(cs)
    } else drawBase(c, p, sc, mk, f)
    drawOverlay(c, w, h, p, f, labels)
}

private fun drawBase(c: Canvas, p: SimP, sc: Scene, mk: Masks, f: Fit) {
    val dst = RectF(f.ox, f.oy, f.ox + G.SW * f.sc, f.oy + G.SH * f.sc)
    c.drawColor(0xFF05081A.toInt())
    c.drawBitmap(sc.sharp, null, dst, fpaint)
    for ((b, m) in listOf(sc.b1 to mk.m1, sc.b2 to mk.m2)) {
        val s = c.saveLayer(dst, null)
        c.drawBitmap(b, null, dst, fpaint); c.drawBitmap(m, null, dst, dstIn)
        c.restoreToCount(s)
    }
    if (p.noLens) return
    val lp = lensPath(p, f)
    // smart lens tint: multiply the colour inside the lens, by how dark it is right now
    if (p.tint != 0 && p.dk > .005f) {
        val cs = c.save(); c.clipPath(lp)
        c.drawPaint(Paint().apply { color = p.tint; alpha = (min(1f, p.dk * 1.15f) * 255).toInt(); xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) })
        c.drawPaint(Paint().apply { color = 0xFF000000.toInt(); alpha = (p.dk * .22f * 255).toInt() })
        c.restoreToCount(cs)
    }
    val outside = Path().apply { addRect(dst, Path.Direction.CW); op(lp, Path.Op.DIFFERENCE) }
    c.drawPath(outside, Paint().apply { color = 0x33000000 })
    if (p.zones != 0) {
        val cs = c.save(); c.clipPath(clearPath(p, f)); c.clipPath(lp)
        fun vy(y: Float) = f.y(p.gy - (y + 3) * G.K)
        if (p.sv) c.drawPaint(Paint().apply { color = 0x3D4FA3FF })
        else {
            val bands = listOf(Triple(ZFAR, 30f to G.zf(), 0x4FA3FF), Triple(ZMID, G.zf() to G.zn(), 0x2ECC71), Triple(ZNEAR, G.zn() to -30f, 0xFFB020))
            for ((bit, yy, rgb) in bands) {
                if (p.zones and bit == 0) continue
                val v0 = vy(yy.first); val v1 = vy(yy.second); val fe = 2.2f * G.K * f.sc
                val gp = Paint().apply {
                    shader = LinearGradient(0f, v0 - fe, 0f, v1 + fe, intArrayOf(rgb, (0x45 shl 24) or rgb, (0x45 shl 24) or rgb, rgb), floatArrayOf(0f, .25f, .75f, 1f), Shader.TileMode.CLAMP)
                }
                c.drawRect(f.x(p.gx - 60), v0 - fe, f.x(p.gx + 60), v1 + fe, gp)
            }
        }
        c.restoreToCount(cs)
    }
}

private fun drawOverlay(c: Canvas, w: Float, h: Float, p: SimP, f: Fit, labels: Boolean) {
    val ts = max(2.3f * f.sc, min(w, h) * .036f)
    if (p.noLens) { if (labels) pill(c, L("👓 بدون عدسة: ده نظرك من غير نضارة", "👓 No lens: your eyes without glasses"), w / 2, ts * 1.6f, ts, 0xE6FF8A3D.toInt(), 0xFF1B0C00.toInt()); return }
    val lp = lensPath(p, f)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f * f.sc; color = 0xFF1A1F33.toInt() }
    c.drawPath(lp, rim)
    rim.strokeWidth = .45f * f.sc; rim.color = 0xFFE8C46A.toInt(); c.drawPath(lp, rim)
    val cxp = f.x(p.gx); val cyp = f.y(p.gy); val cr = 1.6f * f.sc
    val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); strokeWidth = .22f * f.sc }
    c.drawLine(cxp - cr, cyp, cxp + cr, cyp, cp); c.drawLine(cxp, cyp - cr, cxp, cyp + cr, cp)
    if (p.split) {
        val dv = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); strokeWidth = .35f * f.sc }
        val cs = c.save(); c.clipPath(lp); c.drawLine(cxp, 0f, cxp, h, dv); c.restoreToCount(cs)
        if (labels) {
            val t2 = max(2.6f * f.sc, min(w, h) * .04f); val ty = f.y(p.gy - p.lh * G.K) + t2 * 1.4f
            pill(c, p.ta.name(), f.x(p.gx - p.lw * G.K / 2), ty, t2, 0xF2E8C46A.toInt(), 0xFF231A04.toInt())
            pill(c, p.tb.name(), f.x(p.gx + p.lw * G.K / 2), ty, t2, 0xF2E8C46A.toInt(), 0xFF231A04.toInt())
        }
    }
    if (p.zones != 0 && labels) {
        fun vy(y: Float) = f.y(p.gy - (y + 3) * G.K)
        if (p.sv) pill(c, L("✅ منطقة الوضوح", "✅ Clear zone"), cxp, vy(-3f), ts, 0xB30A1028.toInt(), -1)
        else {
            if (p.zones and ZFAR != 0) pill(c, L("🚗 بعيد · أكتر من 2 متر", "🚗 Far · over 2 m"), cxp, vy(6f), ts, 0xB30A1028.toInt(), -1)
            if (p.zones and ZMID != 0) pill(c, L("💻 متوسط · 60 سم لمتر", "💻 Intermediate · 60 cm–1 m"), cxp, vy((G.zf() + G.zn()) / 2), ts, 0xB30A1028.toInt(), -1)
            if (p.zones and ZNEAR != 0) pill(c, L("📖 قريب · 35 لـ 40 سم", "📖 Near · 35–40 cm"), cxp, vy(G.zn() - 4.5f), ts, 0xB30A1028.toInt(), -1)
        }
    }
    // smart lens: the yellow sun / shade line (move the lens right into the sun)
    if (p.tintLine && labels) {
        val lx = f.x(G.SW / 2)
        val lpnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x80000000.toInt(); strokeWidth = 6f }
        c.drawLine(lx, 0f, lx, h, lpnt); lpnt.color = 0xFFFFD23F.toInt(); lpnt.strokeWidth = 3f; c.drawLine(lx, 0f, lx, h, lpnt)
        pill(c, L("☀️ برّه", "☀️ Outside"), lx + ts * 3, h * .42f, ts, 0xFFFFD23F.toInt(), 0xFF3A2A00.toInt())
        pill(c, L("🏠 جوه", "🏠 Inside"), lx - ts * 3, h * .42f, ts, 0xE60D1430.toInt(), -1)
    }
    if (p.peekName != null && labels) pill(c, p.peekName, w / 2, ts * 1.6f, ts, 0xFFFF8A3D.toInt(), 0xFF1B0C00.toInt())
    if (!p.eyeX.isNaN()) drawEye(c, w, h, p, f, ts)
    if (p.ffP >= 0 && p.ffA > 0) {
        // FreeForm demo: dots spreading over the lens from the centre outward
        val cx = f.x(p.gx); val cy = f.y(p.gy); val rx = p.lw * G.K * f.sc; val ry = p.lh * G.K * f.sc; val n = 13; val st = rx * 2 / n
        val dp = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..n) for (j in 0..(n * ry / rx).toInt()) {
            val x = cx - rx + i * st; val y = cy - ry + j * st; val r = hypot((x - cx) / rx, (y - cy) / ry)
            if (r > .98f || r > p.ffP * 1.05f) continue
            val fresh = clamp((p.ffP * 1.05f - r) / .12f, 0f, 1f)
            dp.color = if (fresh < 1) 0xFFFFD23F.toInt() else 0xFF9FE6FF.toInt(); dp.alpha = (p.ffA * (.35f + .65f * (1 - fresh * .6f)) * 255).toInt()
            c.drawCircle(x, y, max(3f, .35f * G.K * f.sc) * (if (fresh < 1) 1.5f else 1f), dp)
        }
    }
}

/* eye mode: what the eye sees where it looks inside the lens */
fun eyeInfo(p: SimP): Pair<Float, Float> {
    val t = if (p.eyeX > 0 && p.split) p.tb else p.ta
    val x = p.eyeX / G.K; val y = -p.eyeY / G.K - 3
    return clearDist(p, t, x, y) to y
}

private fun drawEye(c: Canvas, w: Float, h: Float, p: SimP, f: Fit, ts: Float) {
    val (d, y) = eyeInfo(p)
    val lab = when {
        d <= 0 -> if (p.sv) L("✅ واضح", "✅ Clear") else L("✅ واضح · ", "✅ Clear · ") + if (y > G.zf()) L("بعيد", "Far") else if (y > G.zn()) L("متوسط", "Intermediate") else L("قريب", "Near")
        d < 2.5f -> L("〰️ تشويش خفيف", "〰️ Slight blur")
        else -> if (p.sv) L("〰️ طرف العدسة: تشويش", "〰️ Lens edge: blur") else L("〰️ جناب العدسة: تشويش وتمايل", "〰️ Lens sides: blur and swim")
    }
    val col = if (d <= 0) 0xFF2ECC71.toInt() else if (d < 2.5f) 0xFFFFD23F.toInt() else 0xFFFF7A59.toInt()
    val ex = f.x(p.gx + p.eyeX); val ey = f.y(p.gy + p.eyeY); val r = max(9f * f.sc, ts * 2.4f)
    val g = Paint().apply { shader = RadialGradient(ex, ey, r * 2.2f, intArrayOf(0x00050814, 0x00050814, 0x6B050814), floatArrayOf(0f, .25f, 1f), Shader.TileMode.CLAMP) }
    c.drawRect(0f, 0f, w, h, g)
    val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = 0x73000000 }
    c.drawCircle(ex, ey, r * .55f, rp); rp.strokeWidth = 3f; rp.color = col; c.drawCircle(ex, ey, r * .55f, rp)
    c.drawCircle(ex, ey, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
    var ly = ey + r * .55f + ts * 1.4f; if (ly > h - ts) ly = ey - r * .55f - ts * 1.4f
    pill(c, lab, ex.coerceIn(ts * 6, w - ts * 6), ly, ts, 0xE00D1430.toInt(), col)
}

/* the simulator as a picture (for the lens card and the "what you lose" view) */
fun renderSim(ctx: Context, p: SimP, w: Int, h: Int, contain: Boolean = false, labels: Boolean = true): Bitmap {
    val q = p.copy(eyeX = Float.NaN, swimA = 0f, peekName = null, tintLine = false)
    val sc = Res.scene(ctx, q.scene); val mk = buildMasks(q, sc)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val f = if (contain) fitContain(w.toFloat(), h.toFloat()) else fitCover(w.toFloat(), h.toFloat())
    drawSim(Canvas(bmp), w.toFloat(), h.toFloat(), q, sc, mk, f, labels)
    return bmp
}
