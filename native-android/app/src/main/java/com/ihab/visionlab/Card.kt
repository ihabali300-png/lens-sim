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
fun drawCard(ctx: Context, st: AppState): Bitmap {
    val t = st.lens; val W = 1080; val P = 56f; val en = Lang.en
    val sim = renderSim(ctx, st.simP().copy(split = false, zones = ZFAR or ZMID or ZNEAR), W - (2 * P).toInt(), 560)
    val H = 1880
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
    c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), 0xFF141E48.toInt(), 0xFF080D20.toInt(), Shader.TileMode.CLAMP) })
    val rtl = !en
    fun tp(sz: Float, col: Int, bold: Boolean = true) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; color = col; typeface = if (bold) Res.bold else Res.med }
    fun text(s: String, y: Float, sz: Float, col: Int, bold: Boolean = true, x0: Float = P, w: Float = W - 2 * P, center: Boolean = false): Float {
        val p = tp(sz, col, bold)
        val al = if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        val lay = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt()).setAlignment(al)
            .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR).build()
        c.save(); c.translate(x0, y); lay.draw(c); c.restore(); return y + lay.height
    }
    var y = P
    text("IHAB Vision Lab", y, 34f, 0xFFE8C46A.toInt(), center = true); y += 54
    y = text(t.name(), y, 64f, 0xFFEFF2FF.toInt(), center = true) + 4
    y = text("${t.brand.flag}  ${tr("صناعة " + t.brand.from)}  ·  ${if (en) t.design.en else t.design.ar}  ·  ${t.pr} ${L("ريال", "SAR")}", y, 32f, 0xFFE8C46A.toInt(), false, center = true) + 26
    val r = RectF(P, y, W - P, y + 560)
    c.save(); val path = android.graphics.Path().apply { addRoundRect(r, 36f, 36f, android.graphics.Path.Direction.CW) }; c.clipPath(path)
    c.drawBitmap(sim, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
    c.drawRoundRect(r, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xFFE8C46A.toInt() })
    y = r.bottom + 34
    y = text(tr(t.tag), y, 34f, 0xFFA7B1DA.toInt(), false, center = true) + 26
    // coatings: icon, name and 5 dots each, two columns
    val colW = (W - 2 * P - 24) / 2
    PROT_L.forEachIndexed { k, n ->
        val col = k % 2; val row = k / 2
        val x = if (rtl) W - P - colW - col * (colW + 24) else P + col * (colW + 24)
        val yy = y + row * 92
        c.drawRoundRect(RectF(x, yy, x + colW, yy + 78), 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B2654.toInt() })
        text(PROT_IC[k] + " " + tr(n), yy + 8, 28f, 0xFFEFF2FF.toInt(), x0 = x + 18, w = colW - 36)
        for (d in 0 until 5) {
            val dx = if (rtl) x + colW - 30 - d * 26 else x + 30 + d * 26
            c.drawCircle(dx, yy + 60, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (d < t.p[k]) 0xFFE8C46A.toInt() else 0x22FFFFFF })
        }
    }
    y += 3 * 92 + 18
    t.tech.take(4).forEach { (a, b) -> y = text("• " + tr(a) + ": " + tr(b), y, 30f, 0xFFEFF2FF.toInt(), false) + 8 }
    y += 10
    if (!st.sv) y = text("⏳ " + L("التعوّد تقريباً: ", "Adaptation (approx.): ") + adaptTxt(t), y, 30f, 0xFFE8C46A.toInt()) + 8
    y = text("🛡️ " + tr(t.w), y, 30f, 0xFF2ECC71.toInt()) + 20
    text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), H - P - 40, 26f, 0xFF7782B0.toInt(), false, center = true)
    return Bitmap.createBitmap(bmp, 0, 0, W, minOf(H, (y + 110).toInt()))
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
    PROT_L.forEachIndexed { k, n -> sb.append(PROT_IC[k]).append(" ").append(tr(n)).append(" ").append("●".repeat(t.p[k])).append("○".repeat(5 - t.p[k])).append("\n") }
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
