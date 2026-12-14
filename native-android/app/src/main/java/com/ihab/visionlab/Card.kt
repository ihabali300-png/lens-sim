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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

fun drawCard(ctx: Context, st: AppState): Bitmap {
    val t = st.lens; val W = 1080; val P = 64f; val en = Lang.en; val th = cardTheme(t)
    val sim = renderSim(ctx, st.simP().copy(split = false, zones = ZFAR or ZMID or ZNEAR), W - (2 * P).toInt(), 560)
    val H = 2400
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
    val sw = 46f; th.stripe.forEachIndexed { k, col -> c.drawRect(W / 2f - 1.5f * sw + k * sw, y, W / 2f - .5f * sw + k * sw, y + 7, Paint().apply { color = col }) }
    y += 26
    c.drawText(th.mottoEn, W / 2f, y + 26, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.NORMAL); textSize = 22f; letterSpacing = .3f; textAlign = Paint.Align.CENTER; color = th.soft })
    y += 52
    y = text(t.name(), y, 70f, th.ink, center = true, gold = th.luxe) + 2
    // tier stars, like the 3D view: the brand's first lens 3 stars, then 4, then 5
    val tier = 3 + st.lenses.filter { it.b == t.b }.indexOf(t).coerceAtLeast(0)
    y = text("★".repeat(tier), y, 40f, th.ink, center = true, gold = true) + 6
    y = text("${t.brand.flag}  ${tr("صناعة " + t.brand.from)}  ·  ${if (en) t.design.en else t.design.ar}  ·  ${t.pr} ${L("ريال", "SAR")}", y, 30f, th.soft, false, center = true) + 22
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
    // coatings with gold stars, two columns
    val colW = (W - 2 * P - 24) / 2
    val star = tp(34f, -1); val starOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f; color = 0x33FFFFFF; typeface = Res.bold }
    PROT_L.forEachIndexed { k, n ->
        val col = k % 2; val row = k / 2
        val x = if (rtl) W - P - colW - col * (colW + 24) else P + col * (colW + 24)
        val yy = y + row * 104
        val box = RectF(x, yy, x + colW, yy + 90)
        c.drawRoundRect(box, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = th.panel })
        c.drawRoundRect(box, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; shader = foil(box.left, box.right); alpha = 120 })
        text(PROT_IC[k] + " " + tr(n), yy + 8, 27f, th.ink, x0 = x + 18, w = colW - 36)
        star.shader = foil(x, x + colW)
        for (d in 0 until 5) {
            val sx = if (rtl) x + colW - 46 - d * 34 else x + 18 + d * 34
            c.drawText("★", sx, yy + 80, if (d < t.p[k]) star else starOff)
        }
    }
    y += 3 * 104 + 20
    t.tech.take(4).forEach { (a, b) -> y = text("◆  " + tr(a) + ":\u200F " + tr(b), y, 29f, th.ink, false) + 8 }
    // luxury box for the top lenses
    t.lux?.let { lx ->
        y += 14
        val top = y; var yy = top + 22
        val tmp = y
        yy = text(tr(lx.t), yy, 34f, th.ink, center = true, gold = true) + 8
        lx.l.forEach { yy = text("✦  " + tr(it), yy, 28f, th.ink, false, x0 = P + 30, w = W - 2 * P - 60) + 4 }
        val box = RectF(P, top, W - P, yy + 18)
        c.drawRoundRect(box, 26f, 26f, goldStroke(2f)); y = box.bottom + 10; if (tmp < 0) y = tmp
    }
    y += 12
    if (!st.sv) y = text("⏳ " + L("التعوّد تقريباً: ", "Adaptation (approx.): ") + adaptTxt(t), y, 29f, th.soft) + 10
    // warranty seal
    val sy = y + 70; val sr = 62f
    c.drawCircle(W / 2f, sy, sr, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(W / 2f, sy - 20, sr * 1.2f, th.gold[3], th.gold[0], Shader.TileMode.CLAMP) })
    c.drawCircle(W / 2f, sy, sr - 9, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x99000000.toInt() })
    val sealT = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Res.bold; textSize = 22f; color = 0xFF1A1206.toInt(); textAlign = Paint.Align.CENTER }
    c.drawText("🛡️", W / 2f, sy - 10, sealT.apply { textSize = 30f }); c.drawText(if (t.years == 2) L("ضمان سنتين", "2-yr warranty") else L("ضمان سنة", "1-yr warranty"), W / 2f, sy + 28, sealT.apply { textSize = 21f })
    y = sy + sr + 26
    y = text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), y, 24f, th.soft, false, center = true) + 30
    val hh = minOf(H, y.toInt())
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
    val bmp = remember(st.i, st.sv, Lang.en, st.scene, st.frame, st.fsize, st.rx) { drawCard(ctx, st) }
    Column(Modifier.fillMaxSize().background(Color(0xF2080D20)).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("🪪 كارت عدستك", "🪪 Your lens card"), style = MaterialTheme.typography.titleMedium, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.card = false }
        }
        Spacer(Modifier.height(12.dp))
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
    sb.append("💰 ").append(t.pr).append(" ").append(L("ريال", "SAR")).append("  ·  🎯 ").append(if (Lang.en) t.design.en else t.design.ar).append("\n")
    sb.append(tr(t.tag)).append("\n\n")
    t.tech.forEach { (a, b) -> sb.append("✨ ").append(tr(a)).append(": ").append(tr(b)).append("\n") }
    sb.append("\n").append(L("🛡️ طبقات الحماية", "🛡️ Protective coatings")).append("\n")
    PROT_L.forEachIndexed { k, n -> sb.append(PROT_IC[k]).append(" ").append(tr(n)).append(" ").append("★".repeat(t.p[k])).append("☆".repeat(5 - t.p[k])).append("\n") }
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

/* comparison picture: the two lenses side by side over the same view, with their prices and differences */
fun drawCompare(ctx: Context, st: AppState, a: Int, b: Int): Bitmap {
    val A = st.lenses[a]; val B = st.lenses[b]; val W = 1080; val P = 48f
    val sim = renderSim(ctx, st.simP().copy(ta = A, tb = B, split = true, zones = 0), W - (2 * P).toInt(), 600)
    val H = 1500; val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
    c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), 0xFF141E48.toInt(), 0xFF080D20.toInt(), Shader.TileMode.CLAMP) })
    fun t(s: String, x: Float, y: Float, sz: Float, col: Int, al: Paint.Align = Paint.Align.CENTER) = c.drawText(s, x, y, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; color = col; typeface = Res.bold; textAlign = al })
    t("IHAB Vision Lab · " + L("مقارنة العدستين", "Comparing the two lenses"), W / 2f, 80f, 38f, 0xFFE8C46A.toInt())
    val r = RectF(P, 120f, W - P, 720f)
    c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(r, 36f, 36f, android.graphics.Path.Direction.CW) }); c.drawBitmap(sim, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
    val colW = (W - 2 * P) / 2; var y = 790f
    listOf(A to P, B to P + colW).forEach { (L0, x) ->
        t(L0.name(), x + colW / 2, y, 40f, 0xFFEFF2FF.toInt()); t("${L0.pr} " + L("ريال", "SAR"), x + colW / 2, y + 52, 36f, 0xFFE8C46A.toInt())
        t(if (Lang.en) L0.design.en else L0.design.ar, x + colW / 2, y + 100, 30f, 0xFFA7B1DA.toInt())
    }
    y += 160
    PROT_L.forEachIndexed { k, n ->
        t(PROT_IC[k] + " " + tr(n), W / 2f, y, 28f, 0xFFA7B1DA.toInt())
        listOf(A to P, B to P + colW).forEach { (L0, x) -> for (d in 0 until 5) c.drawCircle(x + colW / 2 - 52 + d * 26, y + 30, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (d < L0.p[k]) 0xFFE8C46A.toInt() else 0x22FFFFFF }) }
        y += 78
    }
    t(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), W / 2f, y + 30, 26f, 0xFF7782B0.toInt())
    return Bitmap.createBitmap(bmp, 0, 0, W, minOf(H, (y + 70).toInt()))
}

@Composable
fun CompareCard(st: AppState) {
    val ctx = LocalContext.current
    val b = if (st.cmp >= 0) st.cmp else st.lowerOf(st.i).coerceAtLeast(0)
    val bmp = remember(st.i, b, st.sv, Lang.en) { drawCompare(ctx, st, st.i, b) }
    Column(Modifier.fillMaxSize().background(Color(0xF2080D20)).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("⚖️ مقارنة العدسات", "⚖️ Lens comparison"), style = MaterialTheme.typography.titleMedium, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.cmpCard = false }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.FillWidth) }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton(L("🖼️ ابعت كصورة", "🖼️ Send as image"), Modifier.weight(1f)) { shareCard(ctx, bmp) }
            GhostButton(L("💾 احفظ", "💾 Save"), Modifier.weight(1f)) { saveCard(ctx, bmp) }
        }
    }
}
