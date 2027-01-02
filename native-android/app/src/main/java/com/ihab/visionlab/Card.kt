package com.ihab.visionlab

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/* the lens card: one picture with the simulator view, the lens, its design and coatings, ready to send */
/* each brand has its own look: Brillmann black and champagne gold (luxury), Clarivo calm navy with a red sun, OC blue */
class CardTheme(val bg0: Int, val bg1: Int, val edge: Int, val gold: IntArray, val ink: Int, val soft: Int, val panel: Int, val word: String, val motto: String, val mottoEn: String, val stripe: IntArray, val luxe: Boolean)
fun cardTheme(t: Lens) = when (t.b) {
    2 -> CardTheme(0xFF1C1812.toInt(), 0xFF050506.toInt(), 0xFF000000.toInt(), intArrayOf(0xFFB8892F.toInt(), 0xFFF6E3A6.toInt(), 0xFFC9A24E.toInt(), 0xFFFBEFC4.toInt(), 0xFFA97A28.toInt()),
        0xFFF7EFDC.toInt(), 0xFFB9AE95.toInt(), 0xFF15130F.toInt(), "BRILLMANN", "هندسة ألمانية · رؤية فاخرة", "GERMAN PRECISION · LUXURY VISION",
        intArrayOf(0xFF111111.toInt(), 0xFFD0021B.toInt(), 0xFFF2C230.toInt()), true)
    1 -> CardTheme(0xFF1A2550.toInt(), 0xFF0A1028.toInt(), 0xFF000000.toInt(), intArrayOf(0xFFD9DEEA.toInt(), 0xFFFFFFFF.toInt(), 0xFFC8CFDF.toInt(), 0xFFFFFFFF.toInt(), 0xFFB9C1D6.toInt()),
        0xFFF2F4FA.toInt(), 0xFFA7B1DA.toInt(), 0xFF18224A.toInt(), "CLARIVO", "حرفية يابانية", "JAPANESE CRAFTSMANSHIP",
        intArrayOf(0xFFFFFFFF.toInt(), 0xFFBC002D.toInt(), 0xFFFFFFFF.toInt()), false)
    else -> CardTheme(0xFF14306B.toInt(), 0xFF081634.toInt(), 0xFF000000.toInt(), intArrayOf(0xFFE8C46A.toInt(), 0xFFF3DC9C.toInt(), 0xFFE8C46A.toInt(), 0xFFF3DC9C.toInt(), 0xFFD4AE55.toInt()),
        0xFFEFF2FF.toInt(), 0xFFA7B1DA.toInt(), 0xFF16295C.toInt(), "OC", "تقنية كورية", "KOREAN TECHNOLOGY",
        intArrayOf(0xFFCD2E3A.toInt(), 0xFFFFFFFF.toInt(), 0xFF0047A0.toInt()), false)
}

/* the one feature that sets this lens apart, shown on a ribbon under its name */
fun heroTech(t: Lens, sv: Boolean): Pair<String, String> {
    val k = when { t.en == "Premier" -> 1; sv && (t.en == "Prestige" || t.en == "Signature") -> 2; else -> 0 }
    return t.tech.getOrElse(k) { t.tech.first() }
}
private val HERO_IC = mapOf("FreeForm" to "🎯", "PathVision" to "〰️", "FieldMax" to "↔️", "DiamondView" to "💎", "NanoClear Plus" to "🛡️", "فلتر الضوء الأزرق" to "🔵",
    "تصميم أسفريك" to "📐", "أسفريك متقدم" to "📐", "دبل أسفريك" to "📐", "أوسع تصميم كوري" to "↔️", "تصميم رقمي" to "👁️", "تصميم رقمي محسّن" to "👁️")


/* small flag: Germany 3 horizontal bands, Japan white with a red disc, Korea white with a red/blue circle */
fun drawFlag(c: Canvas, x: Float, y: Float, w: Float, h: Float, b: Int) {
    val r = RectF(x, y, x + w, y + h); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(r, 3f, 3f, android.graphics.Path.Direction.CW) })
    when (b) {
        2 -> listOf(0xFF111111, 0xFFD0021B, 0xFFF2C230).forEachIndexed { k, col -> p.color = col.toInt(); c.drawRect(x, y + k * h / 3, x + w, y + (k + 1) * h / 3, p) }
        1 -> { p.color = -1; c.drawRect(r, p); p.color = 0xFFBC002D.toInt(); c.drawCircle(r.centerX(), r.centerY(), h * .3f, p) }
        else -> { p.color = -1; c.drawRect(r, p); val cr = h * .3f; p.color = 0xFFCD2E3A.toInt(); c.drawArc(RectF(r.centerX() - cr, r.centerY() - cr, r.centerX() + cr, r.centerY() + cr), 180f, 180f, true, p)
            p.color = 0xFF0047A0.toInt(); c.drawArc(RectF(r.centerX() - cr, r.centerY() - cr, r.centerX() + cr, r.centerY() + cr), 0f, 180f, true, p) }
    }
    c.restore()
    c.drawRoundRect(r, 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0x66FFFFFF })
}

/* design icon: lens seen from the side (front / back face lit in gold when computed, dots for FreeForm) and the eye */
fun drawDesIcon(c: Canvas, ix: Float, iy: Float, iw: Float, d: Int, gold: Int) {
    val ih = iw * .85f
        val x0 = ix + iw * .12f; val x1 = ix + iw * .48f; val mid = iy + ih / 2
        val n = 0xFF7D89B3.toInt()
        val front = android.graphics.Path().apply { moveTo(x0, iy + ih * .08f); quadTo(x0 + iw * .13f, mid, x0, iy + ih * .92f) }
        val back = android.graphics.Path().apply { moveTo(x1, iy + ih * .08f); quadTo(x1 - iw * .15f, mid, x1, iy + ih * .92f) }
        val body = android.graphics.Path(front).apply { lineTo(x1, iy + ih * .92f); quadTo(x1 - iw * .15f, mid, x1, iy + ih * .08f); close() }
        c.drawPath(body, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4796BEFF })
        c.drawPath(front, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = iw * (if (d >= 1) .06f else .035f); color = if (d >= 1) gold else n })
        c.drawPath(back, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = iw * (if (d >= 2) .06f else .035f); color = if (d >= 2) gold else n })
        if (d == 3) for (k in 0..4) c.drawCircle(x1 - iw * .07f - kotlin.math.abs(2 - k) * iw * .02f, iy + ih * (.2f + k * .15f), iw * .025f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 })
        val ex = ix + iw * .78f
        c.drawPath(android.graphics.Path().apply { moveTo(ix + iw * .98f, mid); quadTo(ex, mid - ih * .25f, ix + iw * .62f, mid); quadTo(ex, mid + ih * .25f, ix + iw * .98f, mid); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEBFFFFFF.toInt() })
        c.drawCircle(ex - iw * .01f, mid, iw * .075f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3B6FD8.toInt() }); c.drawCircle(ex - iw * .02f, mid, iw * .032f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D1430.toInt() })
}

/* colour dots with their meaning, centred under the picture; returns the bottom */
private fun drawLegend(c: Canvas, it: List<Pair<Int, String>>, cx: Float, y: Float, sz: Float, ink: Int, rtl: Boolean): Float {
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.med; textSize = sz; color = ink }
    val dot = sz * .8f; val g1 = sz * .4f; val g2 = sz * 1.3f
    val tot = it.sumOf { (dot + g1 + tp.measureText(it.second)).toDouble() }.toFloat() + g2 * (it.size - 1)
    var x = if (rtl) cx + tot / 2 else cx - tot / 2; val my = y + sz * .75f
    it.forEach { (col, s) ->
        val w = tp.measureText(s); val dc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col or (0xFF shl 24) }
        if (rtl) { c.drawCircle(x - dot / 2, my, dot / 2, dc); c.drawText(s, x - dot - g1 - w, my + sz * .35f, tp); x -= dot + g1 + w + g2 }
        else { c.drawCircle(x + dot / 2, my, dot / 2, dc); c.drawText(s, x + dot + g1, my + sz * .35f, tp); x += dot + g1 + w + g2 }
    }
    return y + sz * 1.5f
}

fun drawCard(ctx: Context, st: AppState): Bitmap {
    val t = st.lens; val W = 1080; val P = 64f; val en = Lang.en; val th = cardTheme(t)
    val sim = renderSim(ctx, st.simP().copy(split = false, zones = ZFAR or ZMID or ZNEAR), W - (2 * P).toInt(), 560)
    val H = 3400
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
    c.drawPaint(Paint().apply { shader = android.graphics.RadialGradient(W / 2f, 520f, 1500f, th.bg0, th.bg1, Shader.TileMode.CLAMP) })
    val rtl = !en
    fun foil(x0: Float, x1: Float) = LinearGradient(x0, 0f, x1, 0f, th.gold, null, Shader.TileMode.MIRROR)
    fun tp(sz: Float, col: Int, bold: Boolean = true) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; color = col; typeface = if (bold) Res.bold else Res.med }
    fun text(s: String, y: Float, sz: Float, col: Int, bold: Boolean = true, x0: Float = P, w: Float = W - 2 * P, center: Boolean = false, gold: Boolean = false): Float {
        val p = tp(sz, col, bold); if (gold) p.shader = foil(0f, w)
        val al = if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        val lay = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt()).setAlignment(al)
            .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR).build()
        c.save(); c.translate(x0, y); lay.draw(c); c.restore(); return y + lay.height
    }
    val goldStroke = { w: Float -> Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; shader = foil(0f, W.toFloat()) } }
    var y = P
    // wordmark: letter-spaced serif in gold foil, then the flag stripe
    val wm = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); textSize = 58f; letterSpacing = .32f; textAlign = Paint.Align.CENTER; shader = foil(W / 2f - 300, W / 2f + 300) }
    c.drawText(th.word, W / 2f, y + 56, wm); y += 84
    run {
        val org = when (t.b) { 2 -> "GERMAN"; 1 -> "JAPANESE"; else -> "KOREAN" }
        val op = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); textSize = 26f; letterSpacing = .28f; color = th.soft }
        val fw = 84f; val fh = 22f; val gw = fw + 14 + op.measureText(org); val gx = W / 2f - gw / 2
        drawFlag(c, gx, y, fw, fh, t.b); c.drawText(org, gx + fw + 14, y + fh - 1, op)
        y += fh + 14
    }
    c.drawText(th.mottoEn.removePrefix("GERMAN ").removePrefix("JAPANESE ").removePrefix("KOREAN "), W / 2f, y + 26, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.NORMAL); textSize = 22f; letterSpacing = .3f; textAlign = Paint.Align.CENTER; color = th.soft })
    y += 52
    y = text(t.name(), y, 70f, th.ink, center = true, gold = th.luxe) + 2
    // tier stars, like the 3D view: the brand's first lens 3 stars, then 4, then 5
    val tier = 3 + st.lenses.filter { it.b == t.b }.indexOf(t).coerceAtLeast(0)
    y = text("★".repeat(tier), y, 40f, th.ink, center = true, gold = true) + 6
    y = text("${t.brand.flag}  ${tr("صناعة " + t.brand.from)}  ·  ${if (en) t.design.en else t.design.ar}  ·  ${t.priceFull()}", y, 30f, th.soft, false, center = true) + 22
    // ribbon: the lens's main feature
    val (ha, hb) = heroTech(t, st.sv)
    val hs = (HERO_IC[ha] ?: "✦") + "  " + tr(ha) + "  \u200F·  \u200F" + tr(hb)
    val hp = tp(32f, 0xFF1A1206.toInt()); val hw = minOf(W - 2 * P, hp.measureText(hs) + 90); val hr = RectF(W / 2f - hw / 2, y, W / 2f + hw / 2, y + 74)
    c.drawRoundRect(hr, 37f, 37f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(hr.left, 0f, hr.right, 0f, th.gold, null, Shader.TileMode.CLAMP) })
    text(hs, y + 16, 32f, if (th.luxe || t.b == 0) 0xFF1A1206.toInt() else 0xFF0A1028.toInt(), center = true, x0 = hr.left + 20, w = hr.width() - 40)
    y = hr.bottom + 30
    // the simulation inside a thin double gold frame
    val r = RectF(P, y, W - P, y + 560)
    c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(r, 30f, 30f, android.graphics.Path.Direction.CW) }); c.drawBitmap(sim, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
    c.drawRoundRect(r, 30f, 30f, goldStroke(3f)); val r2 = RectF(r.left - 10, r.top - 10, r.right + 10, r.bottom + 10); c.drawRoundRect(r2, 38f, 38f, goldStroke(1f))
    y = r2.bottom + 30
    y = text(tr(t.tag), y, 32f, th.soft, false, center = true) + 26
    // design note: lens profile icon (front / back face lit in gold when computed) + name + what it gives
    run {
        val bx = RectF(P, y, W - P, y + 10); val iw = 120f; val tx0 = if (rtl) P + 28 else P + 28 + iw + 20; val tw = W - 2 * P - 56 - iw - 20
        val title = L("تصميم ", "Design: ") + if (en) t.design.en else t.design.ar
        val desc = tr(t.design.tx)
        fun meas(str: String, sz: Float, bold: Boolean) = StaticLayout.Builder.obtain(str, 0, str.length, tp(sz, 0, bold), tw.toInt()).build().height
        bx.bottom = y + 24 + meas(title, 34f, true) + 6 + meas(desc, 27f, false) + 24
        c.drawRoundRect(bx, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = th.panel })
        c.drawRoundRect(bx, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; shader = foil(bx.left, bx.right); alpha = 120 })
        var ty = text(title, y + 24, 34f, th.ink, x0 = tx0, w = tw)
        text(desc, ty + 6, 27f, th.soft, false, x0 = tx0, w = tw)
        // icon, on the reading-start side
        val ix = if (rtl) W - P - 28 - iw else P + 28; val ih = iw * .85f; val iy = bx.centerY() - ih / 2
        drawDesIcon(c, ix, iy, iw, t.d, th.gold[1])
        y = bx.bottom + 26
    }
    // coatings: square tiles, 3 per row, icon on top, name, then gold stars, all centred
    val gap = 22f; val tw = (W - 2 * P - 2 * gap) / 3; val thh = 230f
    val star = tp(36f, -1).apply { textAlign = Paint.Align.CENTER }; val starOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; color = 0x33FFFFFF; typeface = Res.bold; textAlign = Paint.Align.CENTER }
    PROT_L.forEachIndexed { k, n ->
        val col = k % 3; val row = k / 3
        val x = if (rtl) W - P - tw - col * (tw + gap) else P + col * (tw + gap)
        val yy = y + row * (thh + gap)
        val box = RectF(x, yy, x + tw, yy + thh)
        c.drawRoundRect(box, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = th.panel })
        c.drawRoundRect(box, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; shader = foil(box.left, box.right); alpha = 130 })
        c.drawText(PROT_IC[k], box.centerX(), yy + 72, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 50f; textAlign = Paint.Align.CENTER })
        text(tr(protName(k, t)), yy + 96, 27f, th.ink, x0 = x + 10, w = tw - 20, center = true)
        star.shader = foil(x, x + tw)
        for (d in 0 until 5) {
            val i = if (rtl) 4 - d else d
            c.drawText("★", box.centerX() + (d - 2) * 40f, yy + thh - 26, if (i < t.p[k]) star else starOff)
        }
    }
    y += 2 * thh + gap + 28
    t.tech.take(4).forEach { (a, b) -> y = text("◆  " + tr(a) + ":\u200F " + tr(b), y, 29f, th.ink, false) + 8 }
    // luxury box for the top lenses
    t.lux?.let { lx ->
        y += 14
        // violet "luxury" section, like the lens page: title, then one square tile per point
        val top = y
        y = text(tr(lx.t), y, 36f, 0xFFC9B2FF.toInt(), center = true) + 16
        val gap = 22f; val n = lx.l.size.coerceAtLeast(1); val tw = (W - 2 * P - (n - 1) * gap) / n; val tht = 230f
        lx.l.forEachIndexed { k, it ->
            val x = if (rtl) W - P - tw - k * (tw + gap) else P + k * (tw + gap)
            val box = RectF(x, y, x + tw, y + tht)
            c.drawRoundRect(box, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(box.left, box.top, box.right, box.bottom, 0xFF3A2C6E.toInt(), 0xFF231B4A.toInt(), Shader.TileMode.CLAMP) })
            c.drawRoundRect(box, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x99B794F6.toInt() })
            val s0 = tr(it)
            val ic = when { "شاش" in it -> "🖥️"; "نظيف" in it -> "💧"; "أنحف" in it || "أخف" in it -> "🪶"; "تعوّد" in it -> "⚡"; "تركيز" in it -> "🎯"; else -> "👁️" }
            c.drawText(ic, box.centerX(), box.top + 72, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f; textAlign = Paint.Align.CENTER })
            text(s0, box.top + 98, 26f, th.ink, x0 = x + 12, w = tw - 24, center = true)
        }
        y += tht + 18
        if (top < 0) y = top
    }
    y += 12
    if (!st.sv) y = text("⏳ " + L("التعوّد تقريباً: ", "Adaptation (approx.): ") + adaptTxt(t), y, 29f, th.soft) + 10
    // warranty seal
    val sy = y + 70; val sr = 62f
    c.drawCircle(W / 2f, sy, sr, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(W / 2f, sy - 20, sr * 1.2f, th.gold[3], th.gold[0], Shader.TileMode.CLAMP) })
    c.drawCircle(W / 2f, sy, sr - 9, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x99000000.toInt() })
    val sealT = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = 22f; color = 0xFF1A1206.toInt(); textAlign = Paint.Align.CENTER }
    c.drawText("🛡️", W / 2f, sy - 8, sealT.apply { textSize = 28f }); c.drawText(if (t.years == 2) L("ضمان سنتين", "2-yr warranty") else L("ضمان سنة", "1-yr warranty"), W / 2f, sy + 30, sealT.apply { textSize = 19f })
    y = sy + sr + 16
    y = text("🛡️ " + tr(t.w), y, 29f, 0xFF2ECC71.toInt(), center = true) + 14
    y = text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), y, 24f, th.soft, false, center = true) + 30
    val hh = minOf(H, y.toInt() + 30)
    // gold frame around the whole card, with small diamonds in the corners
    val fr = RectF(22f, 22f, W - 22f, hh - 22f); c.drawRoundRect(fr, 34f, 34f, goldStroke(2.5f))
    val fr2 = RectF(34f, 34f, W - 34f, hh - 34f); c.drawRoundRect(fr2, 26f, 26f, goldStroke(1f))
    listOf(fr.left to fr.top, fr.right to fr.top, fr.left to fr.bottom, fr.right to fr.bottom).forEach { (cx, cy) ->
        c.save(); c.translate(cx, cy); c.rotate(45f); c.drawRect(-9f, -9f, 9f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = foil(-9f, 9f) }); c.restore()
    }
    return Bitmap.createBitmap(bmp, 0, 0, W, hh)
}

fun saveCard(ctx: Context, b: Bitmap) {
    try {
        val name = "IHAB-Lens-Card-${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/IHAB Vision Lab")
            }
            val u = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return
            ctx.contentResolver.openOutputStream(u)?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        Toast.makeText(ctx, L("اتحفظت في الصور ✅", "Saved to Photos ✅"), Toast.LENGTH_SHORT).show()
    } catch (_: Exception) { Toast.makeText(ctx, L("ماقدرتش أحفظ، جرّب تاني", "Couldn't save, try again"), Toast.LENGTH_SHORT).show() }
}

fun shareCard(ctx: Context, b: Bitmap) {
    try {
        val f = File(ctx.cacheDir, "lens-card.png"); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).apply { type = "image/png"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        ctx.startActivity(Intent.createChooser(i, L("ابعت الكارت", "Send the card")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

@Composable
fun CardScreen(st: AppState) {
    val ctx = LocalContext.current
    val bmp = remember(st.i, st.sv, Lang.en, st.scene, st.frame, st.fsize, st.rx, AddOn.cur) { drawCard(ctx, st) }
    Column(Modifier.fillMaxSize().background(Color(0xF2080D20)).topSafe().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("🪪 كارت عدستك", "🪪 Your lens card"), style = MaterialTheme.typography.titleMedium, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.card = false }
        }
        Spacer(Modifier.height(10.dp))
        var pick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        LensButton(st.lens, pick, Modifier.fillMaxWidth()) { pick = !pick }
        AddOnButton(st.lens.b, Modifier.padding(top = 8.dp))
        if (pick) { Spacer(Modifier.height(8.dp)); LensChoices(st, L("اختار العدسة", "Pick a lens"), st.i, -1) { i -> st.i = i; pick = false } }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.FillWidth)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton(L("🖼️ ابعت كصورة", "🖼️ Send as image"), Modifier.weight(1f)) { shareCard(ctx, bmp) }
            GhostButton(L("💾 احفظ في الصور", "💾 Save to photos"), Modifier.weight(1f)) { saveCard(ctx, bmp) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(L("💬 ابعت كنص", "💬 Send as text"), Modifier.weight(1f), color = C.green) { shareText(ctx, cardText(st, st.lens)) }
            GhostButton(L("📋 نسخ النص", "📋 Copy text"), Modifier.weight(1f)) { copyText(ctx, cardText(st, st.lens)) }
        }
    }
}

/* the card as plain text, for WhatsApp */
fun cardText(st: AppState, t: Lens): String {
    val sb = StringBuilder()
    sb.append("👓 *IHAB Vision Lab*\n").append(L("🪪 كارت عدستك", "🪪 Your lens card")).append("\n\n")
    sb.append("*").append(t.name()).append("*  ").append(t.brand.flag).append("\n")
    sb.append("💰 ").append(t.priceFull()).append("  ·  🎯 ").append(if (Lang.en) t.design.en else t.design.ar).append("\n")
    sb.append(tr(t.tag)).append("\n\n")
    t.tech.forEach { (a, b) -> sb.append("✨ ").append(tr(a)).append(": ").append(tr(b)).append("\n") }
    sb.append("\n").append(L("🛡️ طبقات الحماية", "🛡️ Protective coatings")).append("\n")
    PROT_L.forEachIndexed { k, n -> sb.append(PROT_IC[k]).append(" ").append(tr(protName(k, t))).append(" ").append("★".repeat(t.p[k])).append("☆".repeat(5 - t.p[k])).append("\n") }
    if (!st.sv) sb.append("\n⏳ ").append(L("التعوّد تقريباً: ", "Adaptation (approx.): ")).append(adaptTxt(t))
    sb.append("\n🛡️ ").append(tr(t.w)).append("\n\n").append(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"))
    return sb.toString()
}

fun shareText(ctx: Context, s: String) {
    try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, s) }, L("ابعت", "Send")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
}
fun copyText(ctx: Context, s: String) {
    try { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("lens", s)); Toast.makeText(ctx, L("✅ اتنسخ", "✅ Copied"), Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
}

/* comparison picture: the two lenses side by side, each with its brand look, main feature, design and gold stars */
fun drawCompare(ctx: Context, st: AppState, a: Int, b: Int): Bitmap {
    val A = st.lenses[a]; val B = st.lenses[b]; val W = 1080; val P = 56f; val rtl = !Lang.en
    val sim = renderSim(ctx, st.simP().copy(ta = A, tb = B, split = true, zones = 0, halves = true), W - (2 * P).toInt(), 600)
    val H = 3000; val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
    val gold = intArrayOf(0xFFB8892F.toInt(), 0xFFF6E3A6.toInt(), 0xFFC9A24E.toInt(), 0xFFFBEFC4.toInt(), 0xFFA97A28.toInt())
    fun foil(x0: Float, x1: Float) = LinearGradient(x0, 0f, x1, 0f, gold, null, Shader.TileMode.MIRROR)
    c.drawPaint(Paint().apply { shader = android.graphics.RadialGradient(W / 2f, 500f, 1500f, 0xFF1A1A22.toInt(), 0xFF050507.toInt(), Shader.TileMode.CLAMP) })
    fun tp(sz: Float, col: Int, bold: Boolean = true) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; color = col; typeface = if (bold) Res.bold else Res.med }
    fun text(s: String, y: Float, sz: Float, col: Int, x0: Float, w: Float, bold: Boolean = true, center: Boolean = true, goldTxt: Boolean = false): Float {
        val p = tp(sz, col, bold); if (goldTxt) p.shader = foil(0f, w)
        val lay = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt()).setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR).build()
        c.save(); c.translate(x0, y); lay.draw(c); c.restore(); return y + lay.height
    }
    var y = P + 10
    c.drawText("IHAB VISION LAB", W / 2f, y + 34, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); textSize = 36f; letterSpacing = .3f; textAlign = Paint.Align.CENTER; shader = foil(W / 2f - 260, W / 2f + 260) })
    y += 56
    y = text(L("⚖️ مقارنة العدستين", "⚖️ Comparing the two lenses"), y, 34f, 0xFFF7EFDC.toInt(), P, W - 2 * P) + 22
    val r = RectF(P, y, W - P, y + 600)
    c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(r, 30f, 30f, android.graphics.Path.Direction.CW) }); c.drawBitmap(sim, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
    c.drawRoundRect(r, 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; shader = foil(0f, W.toFloat()) })
    // colour key, in the same left / right order as the picture
    val key = listOf(HALF_A to A, HALF_B to B).map { (col, t) -> col to L("منطقة وضوح ", "Clear zone: ") + t.tier() }
    y = drawLegend(c, if (rtl) key.reversed() else key, W / 2f, r.bottom + 22, 26f, 0xFFF7EFDC.toInt(), rtl) + 24
    // two columns; the simulator shows A on the left half, so A's column is on the left too
    val gap = 24f; val colW = (W - 2 * P - gap) / 2
    val cols = listOf(A to P, B to P + colW + gap)
    val top = y; var bottom = y
    cols.forEach { (L0, x) ->
        val th = cardTheme(L0)
        var yy = top + 24
        c.drawText(th.word, x + colW / 2, yy + 34, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); textSize = 46f; letterSpacing = .22f; textAlign = Paint.Align.CENTER; shader = LinearGradient(x, 0f, x + colW, 0f, th.gold, null, Shader.TileMode.MIRROR) })
        yy += 62
        // flag (wider, thicker stripes) next to the origin in small letters
        val org = when (L0.b) { 2 -> "GERMAN"; 1 -> "JAPANESE"; else -> "KOREAN" }
        val op = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); textSize = 22f; letterSpacing = .25f; color = th.soft }
        val fw = 66f; val fh = 18f; val gw = fw + 12 + op.measureText(org); val gx = x + colW / 2 - gw / 2
        drawFlag(c, gx, yy, fw, fh, L0.b)
        c.drawText(org, gx + fw + 12, yy + fh - 1, op)
        yy += fh + 16
        yy = text(L0.name(), yy, 40f, 0xFFF7EFDC.toInt(), x + 10, colW - 20, goldTxt = th.luxe) + 2
        val tier = 3 + st.lenses.filter { it.b == L0.b }.indexOf(L0).coerceAtLeast(0)
        yy = text("★".repeat(tier), yy, 30f, -1, x, colW, goldTxt = true) + 2
        yy = text(if (L0.total() == null) L0.priceFull() else L0.price(), yy, 38f, -1, x, colW, goldTxt = true)
        if (L0.incl().isNotEmpty()) yy = text(L0.incl(), yy, 24f, 0xFFB9AE95.toInt(), x, colW, bold = false)
        yy += 10
        val (ha, hb) = heroTech(L0, st.sv)
        val hr = RectF(x + 14, yy, x + colW - 14, yy + 10)
        val hh = StaticLayout.Builder.obtain(tr(hb), 0, tr(hb).length, tp(24f, 0), (colW - 60).toInt()).build().height
        hr.bottom = yy + 16 + 34 + hh + 14
        c.drawRoundRect(hr, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(hr.left, 0f, hr.right, 0f, th.gold, null, Shader.TileMode.CLAMP) })
        val ink = 0xFF1A1206.toInt()
        val y2 = text(tr(ha), yy + 14, 28f, ink, x + 30, colW - 60)
        text(tr(hb), y2, 24f, ink, x + 30, colW - 60, bold = false)
        yy = hr.bottom + 16
        drawDesIcon(c, x + colW / 2 - 50, yy, 100f, L0.d, th.gold[1]); yy += 92
        yy = text(L("تصميم ", "Design: ") + if (Lang.en) L0.design.en else L0.design.ar, yy, 28f, 0xFFF7EFDC.toInt(), x, colW) + 4
        yy = text(tr(L0.design.sub.ifEmpty { L0.design.tx }), yy, 23f, 0xFFB9AE95.toInt(), x + 10, colW - 20, bold = false) + 18
        bottom = maxOf(bottom, yy)
    }
    // the two column panels behind (drawn after measuring, under a translucent layer so text stays on top)
    cols.forEachIndexed { k, (_, x) -> c.drawRoundRect(RectF(x + colW / 2 - 60, top - 5, x + colW / 2 + 60, top + 5), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (k == 0) HALF_A else HALF_B) or (0xFF shl 24) }) }
    cols.forEach { (_, x) -> c.drawRoundRect(RectF(x, top, x + colW, bottom), 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; shader = foil(x, x + colW); alpha = 150 }) }
    y = bottom + 30
    // coatings: one row each, stars for both lenses
    val star = tp(30f, -1); val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; color = 0x33FFFFFF; typeface = Res.bold }
    PROT_L.forEachIndexed { k, n ->
        text(PROT_IC[k] + " " + tr(protName(k, A, B)), y, 26f, 0xFFB9AE95.toInt(), P, W - 2 * P)
        cols.forEach { (L0, x) ->
            star.shader = foil(x, x + colW)
            val sx0 = x + colW / 2 - 2.5f * 32
            for (d in 0 until 5) {
                val i = if (rtl) 4 - d else d
                c.drawText("★", sx0 + d * 32, y + 70, if (i < L0.p[k]) star else off)
            }
        }
        y += 86
    }
    y += 10
    cols.forEach { (L0, x) -> text("🛡️ " + tr(L0.w), y, 24f, 0xFF2ECC71.toInt(), x, colW) }
    y += 80
    y = text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), y, 24f, 0xFF8A8270.toInt(), P, W - 2 * P, bold = false) + 40
    val hh = minOf(H, y.toInt())
    val fr = RectF(22f, 22f, W - 22f, hh - 22f); c.drawRoundRect(fr, 34f, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; shader = foil(0f, W.toFloat()) })
    return Bitmap.createBitmap(bmp, 0, 0, W, hh)
}

/* list of all lenses, one line per brand, to pick one */
@Composable
fun LensChoices(st: AppState, title: String, cur: Int, other: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = C.soft)
        BRANDS.forEachIndexed { bi, br ->
            val ls = st.lenses.withIndex().filter { it.value.b == bi }
            if (ls.isEmpty()) return@forEachIndexed
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(br.flag, fontSize = 18.sp)
                ls.forEach { (i, t) -> Chip((if (Lang.en) t.en else t.ar) + " · " + t.priceNum(), cur == i) { if (i != other) onPick(i) } }
            }
        }
    }
}

/* the picked lens shown as a button: flag, name, price */
@Composable
fun LensButton(t: Lens, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) C.gold.copy(alpha = .18f) else C.card)
        .border(1.5.dp, if (sel) C.gold else C.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        // brand on its own line, so a long name always fits; the text keeps its own direction even inside a left-to-right row
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (Lang.en) androidx.compose.ui.unit.LayoutDirection.Ltr else androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Text(t.brand.flag + " " + (if (Lang.en) t.brand.en else t.brand.ar), style = MaterialTheme.typography.labelSmall, color = C.soft, maxLines = 1)
            Text(t.tier() + " ▾", style = MaterialTheme.typography.labelLarge, color = C.ink, maxLines = 1)
            Text(t.price(), style = MaterialTheme.typography.labelSmall, color = C.gold)
        }
    }
}

@Composable
fun CompareCard(st: AppState) {
    val ctx = LocalContext.current
    // the two lenses can be changed here: any lens from any brand on each side
    var ia by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(st.i) }
    var ib by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(if (st.cmp >= 0) st.cmp else st.lowerOf(st.i).coerceAtLeast(0)) }
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    val bmp = remember(ia, ib, st.sv, Lang.en, AddOn.cur) { drawCompare(ctx, st, ia, ib) }
    Column(Modifier.fillMaxSize().background(Color(0xF2080D20)).topSafe().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("⚖️ مقارنة العدسات", "⚖️ Lens comparison"), style = MaterialTheme.typography.titleMedium, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.cmpCard = false }
        }
        Spacer(Modifier.height(10.dp))
        // left picker = left column of the card, whatever the language direction
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to ia, 1 to ib).forEach { (k, li) -> LensButton(st.lenses[li], open == k, Modifier.weight(1f)) { open = if (open == k) -1 else k } }
            }
        }
        AddOnButton(modifier = Modifier.padding(top = 8.dp))
        if (open >= 0) {
            Spacer(Modifier.height(8.dp))
            LensChoices(st, if (open == 0) L("اختار العدسة اللي على الشمال", "Pick the left lens") else L("اختار العدسة اللي على اليمين", "Pick the right lens"),
                if (open == 0) ia else ib, if (open == 0) ib else ia) { i -> if (open == 0) ia = i else ib = i; open = -1 }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.FillWidth) }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton(L("🖼️ ابعت كصورة", "🖼️ Send as image"), Modifier.weight(1f)) { shareCard(ctx, bmp) }
            GhostButton(L("💾 احفظ", "💾 Save"), Modifier.weight(1f)) { saveCard(ctx, bmp) }
        }
    }
}
