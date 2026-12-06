package com.ihab.visionlab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/* the coating layers on top of the lens, outermost last */
data class Layer(val k: String, val ic: String, val ar: String, val warn: String, val off: String, val p: Int, val col: Long)
val LAYERS = listOf(
    Layer("hard", "💎", "ضد الخدوش", "خدوش بتبان مع الاستعمال", "من غيرها: خدوش بتبان مع الاستعمال وبتشوّش الرؤية", 0, 0xFF9BD1FF),
    Layer("blue", "🔵", "فلتر الضوء الأزرق", "ضوء أزرق بيدخل عينك", "من غيره: ضوء الشاشات الأزرق بيوصل لعينك ويتعبها", 1, 0xFF5C9DFF),
    Layer("uv", "☀️", "حماية UV", "أشعة UV بتوصل لعينك", "من غيرها: أشعة الشمس فوق البنفسجية بتعدّي لعينك", 2, 0xFFB48CFF),
    Layer("ar", "✨", "مضاد الانعكاس", "لمعة وانعكاسات", "من غيره: لمعة وانعكاسات بتتعب العين، خصوصاً بالليل وقدام الشاشة", -1, 0xFF63F0A8),
    Layer("fog", "🌫️", "ضد الضباب", "بتغبّش مع الحر والكمامة", "من غيرها: العدسة بتغبّش كل شوية مع الحر والكمامة، وتفضل تمسحها طول اليوم", 3, 0xFFEAF4FF),
    Layer("dust", "🌪️", "ضد التراب", "تراب بيتجمّع مع اليوم", "من غيرها: التراب بيتجمّع على العدسة مع اليوم، وتمسحها كتير", 4, 0xFFFFD59A),
    Layer("clean", "💧", "ضد البصمات", "بصمات بتتجمّع مع اللمس", "من غيرها: البصمات والمية بتتجمّع مع اللمس، وتنضيفها أصعب", 5, 0xFF7FE3FF),
)
fun layerLv(t: Lens, l: Layer) = if (l.p < 0) t.arLv else t.p[l.p]

private class V3(val x: Float, val y: Float, val z: Float)

/* a small perspective camera: turn (yaw / pitch), zoom, project lens points (mm) to the screen */
private class Cam(val yaw: Float, val pitch: Float, val zoom: Float, val w: Float, val h: Float) {
    private val cy = cos(yaw); private val sy = sin(yaw); private val cp = cos(pitch); private val sp = sin(pitch)
    fun p(v: V3): Offset {
        val x1 = v.x * cy + v.z * sy; val z1 = -v.x * sy + v.z * cy
        val y1 = v.y * cp - z1 * sp; val z2 = v.y * sp + z1 * cp
        val d = 160f; val s = minOf(w, h) / 70f * zoom * d / (d - z2)
        return Offset(w / 2 + x1 * s, h / 2 - y1 * s)
    }
}

private const val W2 = 27f; private const val H2 = 18f; private const val R = 130f; private const val TH = 2.6f
private fun sag(x: Float, y: Float) = -(x * x + y * y) / (2 * R)
private fun rim(n: Int = 72) = (0 until n).map { k -> val a = k / n.toDouble() * Math.PI * 2; val c = cos(a).toFloat(); val s = sin(a).toFloat()
    Pair(W2 * sign(c) * abs(c).pow(2 / 4f), H2 * sign(s) * abs(s).pow(2 / 3.2f)) }

@Composable
fun Lens3DScreen(st: AppState) {
    val ctx = LocalContext.current
    var yaw by remember { mutableFloatStateOf(-.45f) }
    var pitch by remember { mutableFloatStateOf(.2f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var exp by remember { mutableStateOf(false) }
    var zonesOn by remember { mutableStateOf(true) }
    val off = remember { mutableStateMapOf<String, Boolean>() }
    var desOff by remember { mutableStateOf(false) }
    val ex by animateFloatAsState(if (exp) 1f else 0f, tween(700), label = "explode")
    val t = st.lens
    LaunchedEffect(exp) { if (exp) { yaw = -1.2f; pitch = .12f } else { yaw = -.45f; pitch = .2f } }
    val hiddenLayers = LAYERS.filter { off[it.k] == true }
    // what the eye would see with the removed layers / design
    val preview = remember(st.i, st.sv, hiddenLayers.map { it.k }, desOff, st.scene, Lang.en) {
        val lo = t.copy(p = t.p.mapIndexed { k, v -> if (LAYERS.any { it.p == k && off[it.k] == true }) 0 else v }, lv = if (off["ar"] == true) "أساسية" else t.lv)
        val p = st.simP().copy(ta = t, tb = t, split = false, zones = 0, dOv = if (desOff) 0 else -1, eyeX = Float.NaN, swimA = 0f, peekName = null)
        val b = renderSim(ctx, p, 900, 520, labels = false)
        val f = fitCover(900f, 520f); val c = android.graphics.Canvas(b)
        if (hiddenLayers.isNotEmpty()) lossFx(c, t, lo, f.x(p.gx), f.y(p.gy), p.lw * G.K * f.sc, p.lh * G.K * f.sc, whole = true)
        b.asImageBitmap()
    }
    Column(Modifier.fillMaxSize().background(C.bgGrad).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("✕") { st.view3d = false }
            Spacer(Modifier.width(8.dp))
            IconBtn(if (Lang.en) "‹" else "›") { st.i = (st.i - 1 + st.lenses.size) % st.lenses.size; off.clear(); desOff = false }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.brand.flag + " " + t.name(), style = MaterialTheme.typography.titleMedium, color = C.ink)
                Text("${t.pr} " + L("ريال", "SAR") + " · " + (if (Lang.en) t.design.en else t.design.ar), style = MaterialTheme.typography.labelSmall, color = C.gold)
            }
            IconBtn(if (Lang.en) "›" else "‹") { st.i = (st.i + 1) % st.lenses.size; off.clear(); desOff = false }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.1f)) {
                Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTransformGestures { _, pan, z, _ -> yaw += pan.x / 220f; pitch = (pitch - pan.y / 260f).coerceIn(-1.2f, 1.2f); zoom = (zoom * z).coerceIn(.6f, 2.6f) }
                }) { drawLens(this, st, t, Cam(yaw, pitch, zoom, size.width, size.height), ex, zonesOn && !exp, off, desOff) }
                Text(L("☝️ لف بصباع · ✌️ كبّر بصباعين", "☝️ Rotate with a finger · ✌️ Zoom with two"), style = MaterialTheme.typography.labelSmall, color = C.soft,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
            }
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolBtn("🧩", if (exp) L("ركّب الطبقات", "Assemble layers") else L("فكّ الطبقات", "Explode layers"), exp, Modifier.weight(1f)) { exp = !exp }
                ToolBtn("🏷️", L("المسافات", "Distances"), zonesOn, Modifier.weight(1f)) { zonesOn = !zonesOn }
                ToolBtn("⟲", L("الزاوية", "Reset view"), false, Modifier.weight(1f)) { yaw = if (exp) -1.2f else -.45f; pitch = .2f; zoom = 1f }
            }
            Spacer(Modifier.height(12.dp))
            Text(tr("دوس على أي طبقة أو على التصميم عشان تشيله، وشوف هيحصل إيه في رؤيتك"), style = MaterialTheme.typography.bodySmall, color = C.soft,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerChip("🎯", L("التصميم", "Design"), (t.d + 2).coerceAtMost(5), desOff) { desOff = !desOff }
                LAYERS.forEach { l -> LayerChip(l.ic, tr(l.ar), layerLv(t, l), off[l.k] == true) { off[l.k] = off[l.k] != true } }
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text(tr("اللي هتشوفه من العدسة"), style = MaterialTheme.typography.titleSmall, color = C.ink)
                Spacer(Modifier.height(6.dp))
                Image(preview, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.FillWidth)
                val warns = (if (desOff) listOf(tr(if (st.sv) "من غير التصميم ده: عدسة سفريك عادية، الوضوح في النص بس والأطراف مشوّشة" else "من غير التصميم ده: عدسة بتصميم عادي، والجناب أضيق ومشوّشة أكتر")) else emptyList()) + hiddenLayers.map { it.ic + " " + tr(it.off) }
                if (warns.isNotEmpty()) Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.red.copy(alpha = .1f)).border(1.dp, C.red.copy(alpha = .4f), RoundedCornerShape(14.dp)).padding(10.dp)) {
                    warns.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = C.ink, modifier = Modifier.padding(vertical = 2.dp)) }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("🔭", L("مجال الوضوح", "Clear field"), "${t.field}%", Modifier.weight(1f))
                    Stat("🛡️", L("طبقات الحماية", "Coatings"), "${LAYERS.count { layerLv(t, it) >= 3 }}/7", Modifier.weight(1f))
                    if (!st.sv) Stat("⏳", L("التعوّد", "Adaptation"), adaptTxt(t), Modifier.weight(1f)) else Stat("🧻", L("مسحات/يوم", "Wipes/day"), "${wipesOf(t)}", Modifier.weight(1f))
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun LayerChip(ic: String, n: String, lv: Int, isOff: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(if (isOff) C.red.copy(alpha = .15f) else C.card).border(1.dp, if (isOff) C.red else C.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (isOff) "🚫" else ic, fontSize = 18.sp)
        Text(n, style = MaterialTheme.typography.labelSmall, color = if (isOff) C.red else C.ink, maxLines = 1)
        Spacer(Modifier.height(3.dp)); Dots(if (isOff) 0 else lv)
    }
}

@Composable
private fun Stat(ic: String, n: String, v: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.card).border(1.dp, C.line, RoundedCornerShape(16.dp)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ic, fontSize = 18.sp); Text(v, style = MaterialTheme.typography.titleSmall, color = C.gold); Text(n, style = MaterialTheme.typography.labelSmall, color = C.soft, maxLines = 1)
    }
}

/* the lens: back face, edge, front face with its vision zones, and the coating shells in front */
private fun drawLens(d: DrawScope, st: AppState, t: Lens, cam: Cam, ex: Float, zones: Boolean, off: Map<String, Boolean>, desOff: Boolean) = with(d) {
    val rim = rim()
    fun front(x: Float, y: Float, lift: Float = 0f) = V3(x, y, sag(x, y) + lift)
    fun back(x: Float, y: Float) = V3(x, y, sag(x, y) * .55f - TH - (x * x + y * y) / 900f)
    fun path(pts: List<Offset>) = Path().apply { pts.forEachIndexed { k, o -> if (k == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }
    val fr = rim.map { cam.p(front(it.first, it.second)) }; val bk = rim.map { cam.p(back(it.first, it.second)) }
    // soft shadow under the lens
    drawOval(Color(0x55000000), topLeft = Offset(size.width * .2f, size.height * .82f), size = androidx.compose.ui.geometry.Size(size.width * .6f, size.height * .06f))
    // back face and edge
    drawPath(path(bk), Brush.linearGradient(listOf(Color(0xFF2A3C78), Color(0xFF16224A)), bk.first(), bk[bk.size / 2]))
    for (k in rim.indices) {
        val n = (k + 1) % rim.size
        val q = Path().apply { moveTo(fr[k].x, fr[k].y); lineTo(fr[n].x, fr[n].y); lineTo(bk[n].x, bk[n].y); lineTo(bk[k].x, bk[k].y); close() }
        val shade = (.35f + .4f * (rim[k].first / W2 + 1) / 2)
        drawPath(q, Color(0xFF8FB4FF).copy(alpha = shade * .55f))
    }
    // front glass
    val fp = path(fr)
    drawPath(fp, Brush.radialGradient(listOf(Color(0x66DCEBFF), Color(0x339FC1FF), Color(0x55406AD0)), center = cam.p(front(-8f, 8f)), radius = size.minDimension * .5f))
    // vision zones painted on the front surface
    if (zones) clipPath(fp) {
        val p = st.simP().copy(dOv = if (desOff) 0 else -1)
        fun zoneBand(y0: Float, y1: Float, col: Color) {
            val pts = mutableListOf<Offset>(); val n = 40
            for (k in 0..n) { val y = y0 + (y1 - y0) * k / n; val hw = if (st.sv) 0f else halfW(p, t, y) / 1.4f; pts.add(cam.p(front(hw.coerceAtMost(W2), y + 3, .05f))) }
            for (k in n downTo 0) { val y = y0 + (y1 - y0) * k / n; val hw = if (st.sv) 0f else halfW(p, t, y) / 1.4f; pts.add(cam.p(front(-hw.coerceAtMost(W2), y + 3, .05f))) }
            drawPath(path(pts), col)
        }
        if (st.sv) {
            val r = t.rc * rxNarrow(p, t) / 1.15f
            val pts = (0..60).map { k -> val a = k / 60.0 * Math.PI * 2; cam.p(front((r * cos(a)).toFloat(), (r * .85f * sin(a)).toFloat(), .05f)) }
            drawPath(path(pts), Color(0x994FA3FF))
        } else {
            zoneBand(16f, G.zf() + 1f, Color(0x994FA3FF)); zoneBand(G.zf() - 1f, G.zn() + 1f, Color(0x992ECC71)); zoneBand(G.zn() - 1f, -24f, Color(0x99FFB020))
        }
    }
    // highlight
    drawPath(fp, Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x00FFFFFF), Color(0x00FFFFFF)), cam.p(front(-W2, H2)), cam.p(front(W2 * .2f, -H2 * .2f))))
    drawPath(fp, Color(0xFFE8C46A), style = Stroke(2.2f))
    // coating shells
    LAYERS.forEachIndexed { k, l ->
        if (off[l.k] == true) return@forEachIndexed
        val lift = .25f + (k + 1) * (.18f + ex * 3.2f)
        val pts = rim.map { cam.p(front(it.first, it.second, lift)) }
        val col = Color(l.col)
        drawPath(path(pts), col.copy(alpha = .10f + .05f * layerLv(t, l) / 5f))
        drawPath(path(pts), col.copy(alpha = .55f + .35f * ex), style = Stroke(1.6f + ex))
        if (ex > .6f) {
            val o = cam.p(front(W2 * .95f, H2 * .2f, lift))
            drawIntoCanvas { pill(it.nativeCanvas, l.ic + " " + tr(l.ar), o.x + 18f, o.y, size.minDimension * .03f, 0xE00D1430.toInt(), l.col.toInt()) }
        }
    }
    if (zones && !st.sv) {
        val ts = size.minDimension * .03f
        drawIntoCanvas {
            val c = it.nativeCanvas
            fun lab(s: String, y: Float) { val o = cam.p(front(0f, y + 3, .3f)); pill(c, s, o.x, o.y, ts, 0xB30A1028.toInt(), -1) }
            lab(L("🚗 بعيد", "🚗 Far"), 9f); lab(L("💻 متوسط", "💻 Intermediate"), (G.zf() + G.zn()) / 2); lab(L("📖 قريب", "📖 Near"), G.zn() - 5f)
        }
    }
}
