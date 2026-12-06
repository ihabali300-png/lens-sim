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
    const val LW = 26f; const val LH = 18f; const val NP = 3.2f
    const val GX = 160; const val GY = 90         // blur mask grid
    fun zf() = -.2f * L
    fun zn() = -.9f * L
}

data class Rx(val sph: Float = 0f, val cyl: Float = 0f, val axis: Int = 180, val add: Float = 2f)

/* everything that decides what the simulator draws */
data class SimP(
    val sv: Boolean, val ta: Lens, val tb: Lens, val rx: Rx, val gx: Float, val gy: Float,
    val scene: String, val zones: Boolean = false, val noLens: Boolean = false, val split: Boolean = false,
)

private fun clamp(v: Float, a: Float, b: Float) = max(a, min(b, v))
private fun ss(t0: Float): Float { val t = clamp(t0, 0f, 1f); return t * t * (3 - 2 * t) }
private fun sig(z: Float) = 1f / (1f + exp(-z))
private fun spl(z: Float) = if (z > 20) z else ln1p(exp(z))

fun rxNarrow(t: Lens, rx: Rx): Float {
    val q = t.design.k; val ob = abs(sin(2 * rx.axis * PI / 180)).toFloat()
    return 1f / (1f + q * (.06f * abs(rx.sph) + .05f * abs(rx.cyl) * (1 + .5f * ob)))
}

fun halfW(t: Lens, y: Float, rx: Rx): Float {
    val a = rx.add; val L = G.L; val M = G.M
    val wC = 1.3f * M * t.cf * L / (4 * a); val wN = M * t.nf * 14 / (a + .5f); val wD = M * t.df * 28 / (a + .5f)
    val w = wC + (wD - wC) * sig((y + .28f * L) / (.11f * L)) + (wN - wC) * sig((-y - .9f * L) / (.11f * L)) +
        (1.2f + t.df * 1.6f) * 2 * spl(y / 2) + .5f * spl((-y - L) / 2.5f)
    return rxNarrow(t, rx) * w
}

/* how far a lens point is outside the clear zone (negative = clear) */
fun clearDist(p: SimP, t: Lens, x: Float, y: Float): Float =
    if (p.sv) hypot(x, (y + 3) / .85f) - t.rc * rxNarrow(t, p.rx) else abs(x) - halfW(t, y, p.rx)

/* ---------- scene photos: sharp copy, two blur levels and the depth map (bright = near) ---------- */
class Scene(val sharp: Bitmap, val b1: Bitmap, val b2: Bitmap, val q: FloatArray)

object Res {
    private val scenes = HashMap<String, Scene>()
    var bold: Typeface = Typeface.DEFAULT_BOLD; var med: Typeface = Typeface.DEFAULT
    fun init(ctx: Context) {
        try { ResourcesCompat.getFont(ctx, R.font.plex_bold)?.let { bold = it }; ResourcesCompat.getFont(ctx, R.font.plex_medium)?.let { med = it } } catch (_: Exception) {}
    }
    fun scene(ctx: Context, k: String): Scene = scenes.getOrPut(k) {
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

    /* small box blur (3 passes ≈ gaussian), run once per scene */
    private fun blur(b: Bitmap, r: Int): Bitmap {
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
    for (j in 0 until gy) {
        val v = (j + .5f) / gy * G.SH; val yc = -(v - p.gy) / G.K; val y = yc - 3
        val ey = (abs(yc) / G.LH).pow(G.NP)
        for (i in 0 until gx) {
            val u = (i + .5f) / gx * G.SW; val x = (u - p.gx) / G.K; val q = sc.q[j * gx + i]
            val be: Float = if (!p.noLens && ey + (abs(x) / G.LW).pow(G.NP) <= 1f) {
                val t = if (x > 0) p.tb else p.ta
                val d = clearDist(p, t, x, y)
                val rxb = 1 + t.design.k * .06f * pw
                val ba = if (d > 0) clamp(d * (if (p.sv) 1.6f else p.rx.add) * t.gk * rxb * t.design.bl / 1.5f, 0f, 1f) * .6f else 0f
                val bd = if (!p.sv) clamp((abs(ss(-y / G.L) - q) - .16f) * 1.7f, 0f, .9f) else 0f
                val svm = if (p.sv) .3f + .7f * min(1f, pw / 4f) else 1f
                max(ba * svm, bd)
            } else .3f + .5f * q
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
}

fun fitCover(w: Float, h: Float): Fit { val sc = max(w / G.SW, h / G.SH); return Fit(sc, (w - G.SW * sc) / 2, (h - G.SH * sc) * .65f) }
fun fitContain(w: Float, h: Float): Fit { val sc = min(w / G.SW, h / G.SH); return Fit(sc, (w - G.SW * sc) / 2, (h - G.SH * sc) / 2) }

private val fpaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
private val dstIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }

fun lensPath(p: SimP, f: Fit, inset: Float = 0f): Path {
    val path = Path(); val rx = (G.LW * G.K) * f.sc - inset; val ry = (G.LH * G.K) * f.sc - inset
    val cx = f.x(p.gx); val cy = f.y(p.gy)
    for (n in 0..96) {
        val a = n / 96.0 * PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
        val x = cx + rx * sign(c) * abs(c).pow(2 / G.NP); val y = cy + ry * sign(s) * abs(s).pow(2 / G.NP)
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
            val r = p.ta.rc * rxNarrow(p.ta, p.rx); val r2 = p.tb.rc * rxNarrow(p.tb, p.rx)
            val c = cos(a).toFloat(); val rr = if (c > 0) r2 else r
            val x = rr * c; val y = rr * .85f * sin(a).toFloat() - 3
            if (k == 0) path.moveTo(vx(x), vy(y)) else path.lineTo(vx(x), vy(y))
        }
    } else {
        for (k in 0..n) { val y = 30 - 60f * k / n; val x = halfW(p.tb, y, p.rx); if (k == 0) path.moveTo(vx(x), vy(y)) else path.lineTo(vx(x), vy(y)) }
        for (k in 0..n) { val y = -30 + 60f * k / n; path.lineTo(vx(-halfW(p.ta, y, p.rx)), vy(y)) }
    }
    path.close(); return path
}

private fun pill(c: Canvas, s: String, x: Float, y: Float, size: Float, bg: Int, fg: Int) {
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = size; color = fg; textAlign = Paint.Align.CENTER }
    val w = tp.measureText(s) + size * 1.3f; val h = size * 1.75f
    val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    c.drawRoundRect(RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), h / 2, h / 2, bp)
    c.drawText(s, x, y + size * .36f, tp)
}

/* draws the full simulator view: scene, blur where the lens is not clear, the frame, zones and labels */
fun drawSim(c: Canvas, w: Float, h: Float, p: SimP, sc: Scene, mk: Masks, f: Fit, labels: Boolean = true) {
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
    // outside the lens a little darker, so the frame reads clearly
    val outside = Path().apply { addRect(dst, Path.Direction.CW); op(lp, Path.Op.DIFFERENCE) }
    c.drawPath(outside, Paint().apply { color = 0x33000000 })
    // vision zones: soft coloured bands inside the clear region
    if (p.zones) {
        val cs = c.save(); c.clipPath(clearPath(p, f)); c.clipPath(lp)
        fun vy(y: Float) = f.y(p.gy - (y + 3) * G.K)
        if (p.sv) {
            c.drawPaint(Paint().apply { color = 0x3D4FA3FF })
        } else {
            val bands = listOf(Triple(30f, G.zf(), 0x4FA3FF), Triple(G.zf(), G.zn(), 0x2ECC71), Triple(G.zn(), -30f, 0xFFB020))
            for ((top, bot, rgb) in bands) {
                val v0 = vy(top); val v1 = vy(bot); val fe = 2.2f * G.K * f.sc
                val gp = Paint().apply {
                    shader = LinearGradient(0f, v0 - fe, 0f, v1 + fe, intArrayOf(rgb, (0x40 shl 24) or rgb, (0x40 shl 24) or rgb, rgb),
                        floatArrayOf(0f, .25f, .75f, 1f), Shader.TileMode.CLAMP)
                }
                c.drawRect(f.x(p.gx - 60), v0 - fe, f.x(p.gx + 60), v1 + fe, gp)
            }
        }
        c.restoreToCount(cs)
    }
    // frame
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f * f.sc; color = 0xFF1A1F33.toInt() }
    c.drawPath(lp, rim)
    rim.strokeWidth = .45f * f.sc; rim.color = 0xFFE8C46A.toInt(); c.drawPath(lp, rim)
    // fitting cross
    val cxp = f.x(p.gx); val cyp = f.y(p.gy); val cr = 1.6f * f.sc
    val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); strokeWidth = .22f * f.sc }
    c.drawLine(cxp - cr, cyp, cxp + cr, cyp, cp); c.drawLine(cxp, cyp - cr, cxp, cyp + cr, cp)
    if (p.split) {
        val dv = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); strokeWidth = .35f * f.sc }
        val cs = c.save(); c.clipPath(lp); c.drawLine(cxp, 0f, cxp, h, dv); c.restoreToCount(cs)
        if (labels) {
            val ts = max(2.6f * f.sc, min(w, h) * .04f); val ty = f.y(p.gy - G.LH * G.K) + ts * 1.4f
            pill(c, p.ta.name(), f.x(p.gx - G.LW * G.K / 2), ty, ts, 0xF2E8C46A.toInt(), 0xFF231A04.toInt())
            pill(c, p.tb.name(), f.x(p.gx + G.LW * G.K / 2), ty, ts, 0xF2E8C46A.toInt(), 0xFF231A04.toInt())
        }
    }
    if (p.zones && labels) {
        val ts = max(2.3f * f.sc, min(w, h) * .036f)
        fun vy(y: Float) = f.y(p.gy - (y + 3) * G.K)
        val lx = f.x(p.gx)
        if (p.sv) pill(c, L("✅ منطقة الوضوح", "✅ Clear zone"), lx, vy(-3f), ts, 0xB30A1028.toInt(), -1)
        else {
            pill(c, L("🚗 بعيد · أكتر من 2 متر", "🚗 Far · over 2 m"), lx, vy(6f), ts, 0xB30A1028.toInt(), -1)
            pill(c, L("💻 متوسط · 60 سم لمتر", "💻 Intermediate · 60 cm–1 m"), lx, vy((G.zf() + G.zn()) / 2), ts, 0xB30A1028.toInt(), -1)
            pill(c, L("📖 قريب · 35 لـ 40 سم", "📖 Near · 35–40 cm"), lx, vy(G.zn() - 4.5f), ts, 0xB30A1028.toInt(), -1)
        }
    }
}

/* the simulator as a picture (for the lens card and the "what you lose" view) */
fun renderSim(ctx: Context, p: SimP, w: Int, h: Int, contain: Boolean = false, labels: Boolean = true): Bitmap {
    val sc = Res.scene(ctx, p.scene); val mk = buildMasks(p, sc)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val f = if (contain) fitContain(w.toFloat(), h.toFloat()) else fitCover(w.toFloat(), h.toFloat())
    drawSim(Canvas(bmp), w.toFloat(), h.toFloat(), p, sc, mk, f, labels)
    return bmp
}
