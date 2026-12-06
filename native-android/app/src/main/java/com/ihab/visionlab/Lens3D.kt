package com.ihab.visionlab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.opengl.GLSurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* screens in each scene photo (fraction of the picture), where blue light comes from */
private val PHOTO_SCREENS = mapOf(
    "office" to listOf(floatArrayOf(.29f, .19f, .37f, .41f), floatArrayOf(.77f, .68f, .2f, .29f)),
    "car" to listOf(floatArrayOf(.63f, .64f, .2f, .22f), floatArrayOf(.89f, .56f, .085f, .27f)),
    "home" to listOf(floatArrayOf(.385f, .01f, .32f, .37f), floatArrayOf(.156f, .61f, .16f, .37f)),
    "door" to emptyList())

fun clearPct(st: AppState, di: Int) = if (st.sv) svModel(di).second else GLB_DES[di].second

/* stars inside the lens-name box: lowest tier of a brand 3 stars, then 4, then 5 */
fun tierStars(st: AppState, t: Lens) = "★".repeat(3 + st.lenses.filter { it.b == t.b }.indexOf(t).coerceAtLeast(0))

@Composable
fun Lens3DScreen(st: AppState) {
    val ctx = LocalContext.current
    val dens = LocalDensity.current.density
    val v = remember { View3D() }
    var labels by remember { mutableStateOf<List<Lab>>(emptyList()) }
    var exp by remember { mutableStateOf(false) }
    var zonesOn by remember { mutableStateOf(true) }
    var design by remember { mutableStateOf(true) }
    val on = remember { mutableStateMapOf<String, Boolean>().apply { LAYERS.forEach { put(it.k, true) } } }
    var cap by remember { mutableStateOf<String?>(null) }
    var split by remember { mutableFloatStateOf(-1f) }
    var dayT0 by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val t = st.lens
    LaunchedEffect(st.i, st.sv) { design = true; LAYERS.forEach { on[it.k] = true }; cap = null; dayT0 = System.currentTimeMillis(); v.userMoved = false; v.viewDirty = true }
    v.lens = t; v.lenses = st.lenses; v.sv = st.sv; v.design = design; v.zonesOn = zonesOn; v.explodeTo = if (exp) 1f else 0f; v.rx = st.rx
    LAYERS.forEach { v.on[it.k] = on[it.k] == true }
    val di = if (design) designOf(st.lenses, st.sv, t) else 0
    fun toggle(k: String) {
        if (k == "design") { design = !design; cap = if (design) "✓ التصميم رجع: مجال أوسع وجناب أوضح" else if (st.sv) DESIGN_OFF_SV else DESIGN_OFF; return }
        on[k] = on[k] != true; val L = LAYERS.first { it.k == k }
        cap = if (on[k] == true) "✓ ${L.ar} رجعت تحميك" else L.off
        if (k == "fog" || k == "dust" || k == "clean") { val n = dayState(t, on, 0).n; dayT0 = System.currentTimeMillis() - (45000L / n * .6f).toLong() }
    }
    // the "what you see" preview, redrawn ~15 times a second (UV rays and the wiping day move)
    var prevW by remember { mutableIntStateOf(0) }
    var prevH by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var day by remember { mutableStateOf("") }
    val warns = LAYERS.filter { intensity(t, it, on) > .5f }.map { it.ic + " " + tr(it.warn) }
    LaunchedEffect(prevW, prevH) {
        if (prevW <= 0) return@LaunchedEffect
        while (isActive) {
            val sc = Res.scene(ctx, st.scene)
            val b = Bitmap.createBitmap(prevW, prevH, Bitmap.Config.ARGB_8888)
            val ds = dayState(st.lens, on, dayT0)
            val dsg = if (v.design) designOf(st.lenses, st.sv, st.lens) else 0
            paintFX(b, sc, st, { k -> intensity(st.lens, LAYERS.first { it.k == k }, on) }, clearPct(st, dsg) / 100f, if (v.design) st.lens else st.lenses[0], ds)
            if (split >= 0) {
                val pb = Bitmap.createBitmap(prevW, prevH, Bitmap.Config.ARGB_8888)
                paintFX(pb, sc, st, { 1f }, clearPct(st, 0) / 100f, st.lenses[0], ds)
                val c = Canvas(b); val sx = split * prevW
                c.save(); c.clipRect(sx, 0f, prevW.toFloat(), prevH.toFloat()); c.drawBitmap(pb, 0f, 0f, null); c.restore()
                val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
                c.drawRect(sx - 3f, 0f, sx + 3f, prevH.toFloat(), wp); c.drawCircle(sx, prevH / 2f, 26f, wp)
                c.drawText("⇆", sx, prevH / 2f + 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D1430.toInt(); textSize = 26f; textAlign = Paint.Align.CENTER; typeface = Res.bold })
            }
            preview = b.asImageBitmap()
            val n = ds.n
            day = "🧻 " + L(if (n == 1) "مسحة واحدة" else if (n == 2) "مسحتين" else "$n " + if (n <= 10) "مسحات" else "مسحة", if (n == 1) "1 wipe" else "$n wipes") + L(" في اليوم تقريباً", " a day (approx.)")
            delay(66)
        }
    }
    Column(Modifier.fillMaxSize().background(C.bgGrad).statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("✕") { st.view3d = false }
            Text(L("🔬 عدستك من جوه", "🔬 Your lens inside"), color = C.gold, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            RoundBtn("⟲") { v.reset = true }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            SqBtn(if (Lang.en) "◀" else "▶") { st.i = (st.i - 1 + st.lenses.size) % st.lenses.size }
            Spacer(Modifier.width(6.dp)); Text(t.brand.flag, fontSize = 16.sp); Spacer(Modifier.width(6.dp))
            Column(Modifier.widthIn(min = 130.dp).clip(RoundedCornerShape(9.dp)).background(C.gold).padding(horizontal = 12.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.name(), color = C.goldInk, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = Plex)
                Text(tierStars(st, t), color = Color(0xFFFFD23F), fontSize = 9.5.sp, modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(C.goldInk).padding(horizontal = 6.dp))
            }
            Spacer(Modifier.width(6.dp))
            SqBtn(if (Lang.en) "▶" else "◀") { st.i = (st.i + 1) % st.lenses.size }
        }
        val same = st.lenses.filter { it.b == t.b }; val k = same.indexOf(t)
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
            if (k > 0) {
                val d = t.pr - same[k - 1].pr; val dayP = d / (t.years * 365f)
                val dayTxt = if (dayP < 1) "${(dayP * 100).roundToInt()} " + L("هللة", "halala") else "%.1f".format(dayP) + L(" ريال", " SAR")
                Text(L("💰 أعلى من ${same[k - 1].ar} بـ $d ريال = ", "💰 ${same[k - 1].en} + $d SAR = ") + dayTxt + L(" في اليوم", " a day"), fontSize = 11.sp, color = Color(0xFFDCE4FB), fontFamily = Plex, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(350.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0B1128))) {
                AndroidView({ c -> GLSurfaceView(c).apply { setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setRenderer(LensRenderer(c.applicationContext, v)); renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY } },
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ -> if (zoom != 1f) { v.dZoom *= zoom; v.dPanX += pan.x; v.dPanY += pan.y } else { v.dTheta += pan.x / 220f; v.dPhi += pan.y / 220f } }
                    })
                LaunchedEffect(Unit) { v.onLabels = { l -> labels = l } }
                // a thin line from each layer's edge to its name
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    labels.forEach { lb ->
                        if (lb.zone || lb.ax.isNaN()) return@forEach
                        val c = if (lb.has) Color(0xFF000000.toInt() or lb.col) else Color(0xFF8D98BF)
                        val a = lb.alpha.coerceIn(0f, 1f) * .9f
                        drawLine(c.copy(alpha = a), androidx.compose.ui.geometry.Offset(lb.ax, lb.ay), androidx.compose.ui.geometry.Offset(lb.x, lb.y), strokeWidth = 1.2f * density,
                            pathEffect = if (lb.has) null else androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4 * density, 3 * density)))
                        drawCircle(c.copy(alpha = a), 2.6f * density, androidx.compose.ui.geometry.Offset(lb.ax, lb.ay))
                    }
                }
                labels.forEach { lb ->
                    Column(Modifier.layout { m, c -> val p = m.measure(c.copy(minWidth = 0, minHeight = 0)); layout(c.maxWidth, c.maxHeight) { p.place(lb.x.roundToInt() - p.width / 2, lb.y.roundToInt() - p.height / 2) } }
                        .alpha(lb.alpha.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(if (lb.zone) 6.dp else 8.dp)).background(Color(if (lb.zone) 0x8C0A1028 else 0xCC0D1430))
                        .then(if (lb.zone) Modifier else Modifier.border(1.dp, if (lb.has) C.gold.copy(alpha = .5f) else Color(0xFF5A6385), RoundedCornerShape(8.dp)))
                        .padding(horizontal = if (lb.zone) 5.dp else 6.dp, vertical = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(lb.t, color = if (lb.has) Color.White else Color(0xFF8D98BF), fontSize = if (lb.zone) 7.5.sp else 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = Plex, maxLines = 1)
                        lb.sub?.let { Text(it, color = Color(0xE6DCE8FF), fontSize = 6.sp, fontFamily = Plex, maxLines = 1) }
                    }
                }
                if (!exp) Text(L("☝️ لف بصباع · ✌️ حرّك وكبّر بصباعين", "☝️ Rotate with a finger · ✌️ Move and zoom with two fingers"), fontSize = 10.sp, color = Color(0xFFA4B0D6), fontFamily = Plex,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (exp) L("🧩 ركّب الطبقات", "🧩 Assemble layers") else L("🧩 فكّ الطبقات", "🧩 Explode layers"), color = C.goldInk, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, fontFamily = Plex,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.gold).clickable { v.userMoved = false; v.viewDirty = true; exp = !exp }.padding(horizontal = 9.dp, vertical = 3.dp))
                Text(L("🏷️ المسافات", "🏷️ Distances"), color = if (zonesOn) C.gold else Color(0xFFA4B0D6), fontSize = 11.sp, fontFamily = Plex,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (zonesOn) C.gold.copy(alpha = .12f) else Color.Transparent)
                        .border(1.dp, if (zonesOn) C.gold else Color(0xFF6B78A8), RoundedCornerShape(14.dp)).clickable { zonesOn = !zonesOn }.padding(horizontal = 8.dp, vertical = 3.dp))
                Legend(Color(0xFF8CC8FF), L("واضح", "Clear")); Legend(Color(0xFFFFD21A), L("خفيف", "Mild")); Legend(Color(0xFFF01A1A), L("عالي", "High"))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("office" to L("💼 مكتب", "💼 Office"), "car" to L("🚗 سواقة", "🚗 Driving"), "home" to L("🏠 بيت", "🏠 Home"), "door" to L("🚪 جوه وبرّه", "🚪 In & out"), "live" to L("🎥 كاميرا", "🎥 Camera")).forEach { (k2, n) ->
                    val sel = st.scene == k2
                    Text(n, fontSize = 11.sp, fontFamily = Plex, color = if (sel) C.goldInk else C.ink, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) C.gold else C.card2)
                        .border(1.dp, if (sel) C.gold else C.line, RoundedCornerShape(14.dp)).clickable { if (k2 != "live" || hasCam(ctx)) st.scene = k2 }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            Text(L("👁️ اللي هتشوفه من العدسة", "👁️ What you'll see through the lens"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDCE4FB), fontFamily = Plex, modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp))
            Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, C.line, RoundedCornerShape(14.dp))
                .onSizeChanged { prevW = (it.width * 2 / dens).roundToInt(); prevH = (it.height * 2 / dens).roundToInt() }
                .pointerInput(split >= 0) { if (split >= 0) detectDragGestures { ch, _ -> split = (ch.position.x / size.width).coerceIn(.03f, .97f) } }) {
                preview?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                Text(L("⇆ قبل وبعد", "⇆ Before & after"), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Plex, color = if (split >= 0) C.goldInk else C.gold,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(9.dp)).background(if (split >= 0) C.gold else Color(0xCC0D1430))
                        .border(1.dp, C.gold, RoundedCornerShape(9.dp)).clickable { split = if (split >= 0) -1f else .5f }.padding(horizontal = 9.dp, vertical = 3.dp))
                if (split >= 0) CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 34.dp, start = 6.dp, end = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(L("✓ عدستك", "✓ Your lens"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06210F), modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.green).padding(horizontal = 8.dp, vertical = 2.dp))
                        Text(L("عدسة عادية", "Basic lens"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xE6C82828)).padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
                Text(day, fontSize = 9.sp, color = Color.White, fontFamily = Plex, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(7.dp)).background(Color(0x990D1430)).padding(horizontal = 6.dp, vertical = 1.dp))
                if (warns.isNotEmpty()) Column(Modifier.align(Alignment.BottomStart).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    warns.forEach { w -> Text("⚠️ $w", fontSize = if (warns.size > 1) 9.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White, fontFamily = Plex,
                        modifier = Modifier.clip(RoundedCornerShape(if (warns.size > 1) 6.dp else 8.dp)).background(Color(if (warns.size > 1) 0xC7C82828 else 0xD9C82828)).padding(horizontal = 7.dp, vertical = 2.dp)) }
                }
            }
            Text(tr(cap ?: "دوس على أي طبقة أو على التصميم عشان تشيله، وشوف هيحصل إيه في رؤيتك 👇"), fontSize = 12.sp, color = Color(0xFFDCE4FB), fontFamily = Plex, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 2.dp, vertical = 4.dp))
            val order = listOf("hard", "ar", "blue", "uv", "fog", "dust", "clean")
            val dOf = designOf(st.lenses, st.sv, t)
            val chips = ArrayList<@Composable (Modifier) -> Unit>()
            chips.add { m -> L3Chip(m, if (Lang.en) t.design.en else t.design.ar, "🎯 " + "★".repeat(min(5, dOf + if (st.sv) 2 else 1)), design, true) { toggle("design") } }
            order.forEach { kk -> val Ly = LAYERS.first { it.k == kk }; val lv = levelOf(t, Ly); val has = lv >= 2
                chips.add { m -> L3Chip(m, tr(Ly.sh), Ly.ic + " " + if (has) "★".repeat(lv) else L("مش موجودة", "Not included"), on[kk] == true, has) { if (has) toggle(kk) } } }
            chips.chunked(4).forEach { row -> Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { it(Modifier.weight(1f)) } } }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatBox(L("مساحة الوضوح", "Clear area"), "${clearPct(st, di)}%", Modifier.weight(1f))
                StatBox(L("طبقات الحماية", "Coatings"), "${LAYERS.count { levelOf(t, it) >= 2 }} " + L("من", "of") + " ${LAYERS.size}", Modifier.weight(1f))
                StatBox(L("الضمان", "Warranty"), if (t.years == 2) L("سنتين", "2 years") else L("سنة", "1 year"), Modifier.weight(1f))
                if (!st.sv) StatBox(L("التعوّد تقريباً", "Adaptation"), adaptTxt(t), Modifier.weight(1f))
            }
            Text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), fontSize = 11.sp, color = C.dim, fontFamily = Plex, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
    }
}

@Composable private fun RoundBtn(t: String, onClick: () -> Unit) = Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF1E2A58)).border(1.dp, Color(0xFF3A4A8A), CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(t, color = Color.White, fontSize = 15.sp) }
@Composable private fun SqBtn(t: String, onClick: () -> Unit) = Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1E2A58)).border(1.dp, Color(0xFF3A4A8A), RoundedCornerShape(10.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(t, color = Color.White, fontSize = 12.sp) }
@Composable private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c)); Spacer(Modifier.width(5.dp)); Text(t, fontSize = 11.sp, color = Color(0xFFDCE4FB), fontFamily = Plex) }

@Composable
private fun L3Chip(m: Modifier, name: String, sub: String, isOn: Boolean, has: Boolean, onClick: () -> Unit) {
    val red = !isOn && has
    Column(m.alpha(if (has) 1f else .5f).clip(RoundedCornerShape(10.dp)).background(if (isOn && has) Color(0x1A2ECC71) else if (red) Color(0x1AE74C3C) else Color(0xFF141D44))
        .border(1.dp, if (isOn && has) Color(0x8C2ECC71) else if (red) Color(0x99E74C3C) else C.line, RoundedCornerShape(10.dp)).clickable(enabled = has, onClick = onClick).padding(horizontal = 3.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (isOn && has) C.green else if (red) Color(0xFFE74C3C) else Color(0xFF4A5585)))
            Spacer(Modifier.width(4.dp))
            Text(name, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isOn && has) Color.White else Color(0xFF8D98BF), fontFamily = Plex, maxLines = 1)
        }
        Text(sub, fontSize = 9.sp, color = if (has) C.gold else Color(0xFF8D98BF), fontFamily = Plex, maxLines = 1)
    }
}

@Composable
private fun StatBox(n: String, v: String, m: Modifier) {
    Column(m.clip(RoundedCornerShape(12.dp)).background(Color(0xFF16204A)).border(1.dp, C.line, RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n, fontSize = 10.5.sp, color = Color(0xFFA4B0D6), fontFamily = Plex, maxLines = 1)
        Text(v, fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Bold, fontFamily = Plex, maxLines = 1)
    }
}

/* ---------- the preview: the scene through this lens, with the problem of every missing layer ---------- */
fun intensity(t: Lens, l: Layer, on: Map<String, Boolean>): Float { val lv = levelOf(t, l); return if (lv < 2 || on[l.k] != true) 1f else (5 - lv) * .08f }

class DayState(val a: Float, val wx: Float, val n: Int)
/* a day with this lens: fog, dust and smudges build up and get wiped; wipes a day depend on the coatings */
fun dayState(t: Lens, on: Map<String, Boolean>, t0: Long): DayState {
    val base = mapOf("fog" to 3, "dust" to 2, "clean" to 3); var n = 0
    base.forEach { (k, b) -> val L = LAYERS.first { it.k == k }; val lv = levelOf(t, L); n += if (lv < 2 || on[k] != true) b else max(0, (b * (5 - lv) / 4f).roundToInt()) }
    n = max(1, n)
    val e = (System.currentTimeMillis() - t0) / 1000f; val p = (e % 45f) / 45f; val seg = p * n; val i = floor(seg); val f = seg - i
    val ssm = { x: Float -> x * x * (3 - 2 * x) }
    return DayState(ssm(min(1f, f / .8f)), if (f > .86f) (f - .86f) / .14f else -1f, n)
}

private var specksCache: Array<List<FloatArray>>? = null
private fun specks(): Array<List<FloatArray>> = specksCache ?: run {
    var s = 7L
    fun r(): Float { s = (s * 16807) % 2147483647; return s / 2147483647f }
    val sc = ArrayList<FloatArray>(); val sw = ArrayList<FloatArray>(); val du = ArrayList<FloatArray>(); val sm = ArrayList<FloatArray>()
    for (gy in 0 until 5) for (gx in 0 until 8) sc.add(floatArrayOf((gx + r()) / 8, (gy + r()) / 5, (r() - .5f) * (.12f + r() * .3f), (r() - .5f) * (.08f + r() * .2f), r()))
    repeat(6) { sw.add(floatArrayOf(.1f + r() * .8f, .15f + r() * .7f, .05f + r() * .08f, r() * 6)) }
    repeat(40) { du.add(floatArrayOf(r(), r(), r())) }
    repeat(6) { sm.add(floatArrayOf(r(), r(), .035f + r() * .05f, r())) }
    arrayOf<List<FloatArray>>(sc, du, sm, sw).also { specksCache = it }
}

fun paintFX(out: Bitmap, sc: Scene, st: AppState, I: (String) -> Float, C: Float, TZ: Lens, ds: DayState) {
    val W2 = out.width.toFloat(); val H2 = out.height.toFloat(); val x = Canvas(out); val dpr = 2f
    val src = sc.sharp; val s = max(W2 / src.width, H2 / src.height); val dw = src.width * s; val dh = src.height * s
    val fp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    x.drawBitmap(src, null, RectF((W2 - dw) / 2, (H2 - dh) / 2, (W2 + dw) / 2, (H2 + dh) / 2), fp)
    val tmp = Res.blur(Bitmap.createScaledBitmap(out, max(2, out.width / 4), max(2, out.height / 4), true), 2)
    val full = RectF(0f, 0f, W2, H2)
    val bl = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888); val bx = Canvas(bl)
    bx.drawBitmap(tmp, null, full, fp)
    if (!st.sv) {
        // progressive: each point blurred by the gap between its real distance and the distance that part of the lens is made for
        val zm = IntArray(72 * 40); val ox = (W2 - dw) / 2; val oy = (H2 - dh) / 2
        val p = SimP(false, TZ, TZ, st.rx, 0f, 0f, st.scene)
        for (j in 0 until 40) for (i in 0 until 72) {
            val px = (i + .5f) / 72 * W2; val py = (j + .5f) / 40 * H2
            val X = ((i + .5f) / 72 - .5f) * 52; val y = (.5f - (j + .5f) / 40) * 36 - 3
            val u = ((px - ox) / dw).coerceIn(0f, .999f); val vv = ((py - oy) / dh).coerceIn(0f, .999f)
            val q = sc.q[(vv * G.GY).toInt() * sc.gx + (u * sc.gx).toInt()]
            val nd = (-y / G.L).coerceIn(0f, 1f); val need = nd * nd * (3 - 2 * nd)
            var b = ((abs(need - q) - .14f) * 1.9f).coerceIn(0f, 1f)
            val hw = halfW(p, TZ, y); val side = ((abs(X) - hw) / 4).coerceIn(0f, 1f)
            b = max(b, side * .95f)
            zm[j * 72 + i] = (b * 255).toInt() shl 24
        }
        val zb = Bitmap.createBitmap(zm, 72, 40, Bitmap.Config.ARGB_8888)
        bx.drawBitmap(zb, null, full, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
    } else {
        // single vision: soft blur from the edge of the clear zone toward the sides
        val cw = W2 * min(.9f, .55f + .6f * (C - .4f)); val edgeA = min(.9f, .35f + .9f * (.85f - C)).coerceAtLeast(0f)
        val e0 = (W2 - cw) / 2 / W2; val e1 = 1 - e0
        fun a(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt() shl 24
        bx.drawRect(full, Paint().apply {
            shader = LinearGradient(0f, 0f, W2, 0f, intArrayOf(a(edgeA), a(edgeA * .85f), 0, 0, a(edgeA * .85f), a(edgeA)),
                floatArrayOf(0f, max(.01f, e0 - .12f), e0 + .03f, e1 - .03f, min(.99f, e1 + .12f), 1f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
    }
    x.drawBitmap(bl, 0f, 0f, null)
    val pa = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // anti-reflection missing: ghost image, washed-out contrast, glare spots
    val ar = I("ar")
    if (ar > .05f) {
        val snap = out.copy(Bitmap.Config.ARGB_8888, false)
        pa.alpha = (.3f * ar * 255).toInt(); pa.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD); x.drawBitmap(snap, W2 * .035f, H2 * .05f, pa); pa.xfermode = null; pa.alpha = 255
        pa.color = -1; pa.alpha = (.24f * ar * 255).toInt(); x.drawRect(full, pa); pa.alpha = 255
        listOf(floatArrayOf(.72f, .22f, .16f), floatArrayOf(.3f, .68f, .1f), floatArrayOf(.55f, .4f, .06f)).forEach { (u, v, r0) ->
            pa.shader = RadialGradient(u * W2, v * H2, r0 * W2, android.graphics.Color.argb((.85f * ar * 255).toInt().coerceAtMost(255), 255, 255, 255), 0, Shader.TileMode.CLAMP); x.drawRect(full, pa); pa.shader = null
        }
    }
    // blue light missing: soft blue glow around the screens
    val blu = I("blue")
    if (blu > .05f) {
        val scr = PHOTO_SCREENS[st.scene]
        val dx0 = (W2 - dw) / 2; val dy0 = (H2 - dh) / 2
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        if (scr != null) scr.forEach { r ->
            val rx = dx0 + r[0] * dw; val ry = dy0 + r[1] * dh; val rw = r[2] * dw; val rh = r[3] * dh; val cx = rx + rw / 2; val cy = ry + rh / 2; val R0 = max(rw, rh) * .85f
            x.save(); x.translate(cx, cy); x.scale(rw / max(rw, rh), rh / max(rw, rh))
            sp.shader = RadialGradient(0f, 0f, R0 * 1.15f, intArrayOf(android.graphics.Color.argb((.42f * blu * 255).toInt(), 90, 145, 255), android.graphics.Color.argb((.3f * blu * 255).toInt(), 90, 145, 255), 0), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            x.drawRect(-R0 * 1.2f, -R0 * 1.2f, R0 * 1.2f, R0 * 1.2f, sp); x.restore()
        } else {
            // live camera / photo: glow only the brightest spots (screens, lamps)
            val mk = Bitmap.createScaledBitmap(out, 96, 54, true); val d = IntArray(96 * 54); mk.getPixels(d, 0, 96, 0, 0, 96, 54)
            for (k in d.indices) { val c = d[k]; val l = (.3f * (c shr 16 and 255) + .59f * (c shr 8 and 255) + .11f * (c and 255)) / 255f; val a = ((l - .78f) / .15f).coerceIn(0f, 1f); d[k] = ((a * 255).toInt() shl 24) or (60 shl 16) or (125 shl 8) or 255 }
            val gm = Res.blur(Bitmap.createBitmap(d, 96, 54, Bitmap.Config.ARGB_8888), 2)
            sp.alpha = (.5f * blu * 255).toInt(); x.drawBitmap(gm, null, full, sp); sp.alpha = (.22f * blu * 255).toInt(); x.drawBitmap(gm, null, full, sp)
        }
    }
    // UV missing: UV is invisible, so it is drawn as violet rays reaching the eye
    val uv = I("uv")
    if (uv > .05f) {
        val ph = (System.currentTimeMillis() / 1000f) % 1f
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        for (k in 0 until 7) {
            val u = k / 7f + ph / 7f
            sp.shader = LinearGradient(W2, 0f, W2 * (.1f + u * .8f), H2, android.graphics.Color.argb((.9f * uv * 255).toInt(), 190, 110, 255), 0, Shader.TileMode.CLAMP)
            sp.strokeWidth = (5 + (k % 3) * 3) * dpr; x.drawLine(W2 * 1.02f, -H2 * .05f, W2 * (.05f + u * .8f), H2 * 1.05f, sp)
        }
        sp.shader = null; sp.style = Paint.Style.FILL; sp.color = 0xFFA45CFF.toInt(); sp.alpha = (.22f * uv * 255).toInt(); x.drawRect(full, sp)
    }
    /* run an effect only where the cloth has not wiped yet, and draw the cloth */
    fun wiped(draw: (Float) -> Unit) {
        if (ds.a <= .01f) return
        x.save(); if (ds.wx >= 0) x.clipRect(W2 * ds.wx, 0f, W2 * 2, H2); draw(ds.a); x.restore()
        if (ds.wx >= 0) {
            val bxx = W2 * ds.wx
            x.drawRect(bxx - W2 * .06f, 0f, bxx + W2 * .02f, H2, Paint().apply { shader = LinearGradient(bxx - W2 * .06f, 0f, bxx + W2 * .02f, 0f, 0x00FFFFFF, 0x8CFFFFFF.toInt(), Shader.TileMode.CLAMP) })
            x.drawText("🧻", bxx, H2 * .55f + 6 * dpr, Paint().apply { textSize = 18 * dpr; textAlign = Paint.Align.CENTER })
        }
    }
    val fg0 = I("fog")
    if (fg0 > .05f) wiped { e -> val fg = fg0 * e
        x.drawBitmap(tmp, null, full, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (.5f * fg * 255).toInt() })
        x.drawRect(full, Paint().apply { shader = RadialGradient(W2 / 2, H2 / 2, W2 * .7f, intArrayOf(android.graphics.Color.argb((.18f * fg * 255).toInt(), 235, 242, 250), android.graphics.Color.argb((.55f * fg * 255).toInt(), 235, 242, 250)), floatArrayOf(.14f, 1f), Shader.TileMode.CLAMP) })
    }
    val sp = specks()
    val scr = I("hard")
    if (scr > .05f) {
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = -1 }
        sp[0].forEach { a ->
            val u = a[0]; val v = a[1]; val aa = a[2]; val bb = a[3]; val q = a[4]
            lp.alpha = ((.3f + .35f * q) * scr * 255).toInt(); lp.strokeWidth = (if (q > .7f) 1.4f else .8f) * dpr
            x.drawPath(android.graphics.Path().apply { moveTo((u - aa / 2) * W2, (v - bb / 2) * H2); quadTo(u * W2, (v + .02f) * H2, (u + aa / 2) * W2, (v + bb / 2) * H2) }, lp)
        }
        sp[3].forEach { (u, v, r0, a0) ->
            lp.alpha = (.3f * scr * 255).toInt(); lp.strokeWidth = .7f * dpr
            for (k in 0 until 3) { val r = (r0 + k * .012f) * W2; x.drawArc(RectF(u * W2 - r, v * H2 - r, u * W2 + r, v * H2 + r), Math.toDegrees((a0 + k).toDouble()).toFloat(), Math.toDegrees(1.6).toFloat(), false, lp) }
        }
    }
    val du0 = I("dust")
    if (du0 > .05f) wiped { e -> val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B5145.toInt(); alpha = (.65f * du0 * 255).toInt().coerceAtMost(255) }
        sp[1].forEachIndexed { k, d -> if (k / sp[1].size.toFloat() <= e) x.drawCircle(d[0] * W2, d[1] * H2, (1f + d[2] * 2.2f) * dpr, dp) } }
    val cl0 = I("clean")
    if (cl0 > .05f) wiped { e ->
        sp[2].forEachIndexed { k, d ->
            if (k / sp[2].size.toFloat() > e) return@forEachIndexed
            val R0 = d[2] * W2; val cx = d[0] * W2; val cy = d[1] * H2
            x.save(); x.clipPath(android.graphics.Path().apply { addCircle(cx, cy, R0, android.graphics.Path.Direction.CW) })
            x.drawBitmap(tmp, null, full, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (.55f * cl0 * 255).toInt() })
            x.drawRect(cx - R0, cy - R0, cx + R0, cy + R0, Paint().apply { color = if (d[3] > .5f) 0xFFE9EEF7.toInt() else 0xFFCFE8FF.toInt(); alpha = (.12f * cl0 * 255).toInt() })
            x.restore()
            x.drawArc(RectF(cx - R0 * .65f, cy - R0 * .65f, cx + R0 * .05f, cy + R0 * .05f), 180f, 108f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dpr; color = -1; alpha = (.6f * cl0 * .7f * 255).toInt() })
        }
    }
}
