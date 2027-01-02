package com.ihab.visionlab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* ---------- the 5 questions ---------- */
data class Q(val k: String, val q: String, val s: String, val o: List<Triple<String, String, String>>, val multi: Boolean = false)

fun questions(sv: Boolean) = listOf(
    Q("scr", "بتقعد على الشاشات أد إيه في اليوم؟", "موبايل، كمبيوتر، تلفزيون", listOf(Triple("low", "📵", "أقل من ساعتين"), Triple("mid", "📱", "من 2 لـ 5 ساعات"), Triple("high", "💻", "أكتر من 5 ساعات"))),
    Q("day", "يومك بيعدّي فين؟", "اختار كل اللي ينطبق عليك", listOf(Triple("office", "💼", "مكتب وشاشات"), Triple("read", "📖", "قراية وشغل قريب"), Triple("car", "🚗", "سواقة بالنهار"),
        Triple("night", "🌙", "سواقة بالليل"), Triple("home", "🏠", "البيت"), Triple("sport", "🏃", "حركة ورياضة"), Triple("door", "☀️", "برّه في الشمس")), multi = true),
    if (sv) Q("edge", "بتحس بتشويش لما تبص من طرف النضارة؟", "من غير ما تلف راسك", listOf(Triple("first", "🆕", "أول مرة ألبس نضارة"), Triple("yes", "😣", "أيوه بيضايقني"), Triple("some", "🙂", "أحياناً"), Triple("no", "😌", "لأ خالص")))
    else Q("edge", "أول مرة تلبس نضارة بروجرسيف؟", "عدسة بعيد وقريب في نفس الوقت", listOf(Triple("yes", "🆕", "أيوه أول مرة"), Triple("before", "🔁", "لبستها قبل كده"), Triple("hard", "😣", "لبستها وتعبت معاها"))),
    Q("env", "بتتعرض لتراب أو بتخرج من التكييف للحر كتير؟", "الشبورة والتراب على العدسة", listOf(Triple("often", "🌪️", "كتير"), Triple("some", "🌤️", "أحياناً"), Triple("rare", "🏢", "نادراً"))),
    Q("pri", "إيه أهم حاجة عندك في العدسة؟", "مفيش إجابة غلط", listOf(Triple("price", "💰", "السعر الأوفر"), Triple("bal", "⚖️", "توازن بين السعر والجودة"), Triple("best", "💎", "أعلى راحة وجودة"))),
)

data class Pick(val best: Int, val why: List<String>, val alt: Int)

/* budget picks the price range, the answers pick how far up inside it */
fun pickLens(sv: Boolean, lenses: List<Lens>, a: Map<String, String>, day: Set<String>): Pick {
    fun has(k: String) = k in day
    val blue = mapOf("low" to .4f, "mid" to 1f, "high" to 1.8f)[a["scr"]] ?: 1f
    val des = mapOf("yes" to 2.2f, "before" to 1.2f, "hard" to 3f, "some" to 1.2f, "no" to .6f, "first" to 1.8f)[a["edge"]] ?: 1f
    val byP = lenses.indices.sortedBy { lenses[it].pr }; val n = byP.size; val third = (n + 2) / 3
    val band = when (a["pri"]) {
        "price" -> byP.subList(0, min(n, third + 1))
        "best" -> byP.subList(n - third, n)
        else -> byP.subList(n / 3, min(n, n / 3 + third + 1))
    }
    val dayW = mapOf("home" to 0f, "office" to .5f, "read" to .8f, "door" to .7f, "car" to .8f, "sport" to .9f, "night" to 1f)
    val need = ((mapOf("low" to 0f, "mid" to .5f, "high" to 1f)[a["scr"]] ?: 0f) +
        min(1f, max(0f, (day.maxOfOrNull { dayW[it] ?: 0f } ?: 0f) + if (day.size > 2) .15f else 0f)) +
        (mapOf("no" to 0f, "some" to .5f, "before" to .4f, "yes" to .8f, "hard" to 1f, "first" to .6f)[a["edge"]] ?: 0f) +
        (mapOf("rare" to 0f, "some" to .5f, "often" to 1f)[a["env"]] ?: 0f)) / 4f
    val bi = band[min(band.size - 1, (need * (band.size - 1)).roundToInt())]
    val t = lenses[bi]
    val why = mutableListOf<String>()
    fun add(c: Boolean, s: String) { if (c && why.size < 4) why.add(s) }
    val dn = t.design.ar
    add(a["edge"] == "first", if (t.d >= 1) "🆕 أول نضارة ليك: أطراف أوضح وتعوّد أسهل" else "🆕 أول نضارة ليك: رؤية واضحة ومريحة من أول يوم")
    add(blue >= 1 && t.p[1] >= 3, "🔵 فلتر قوي للضوء الأزرق لوقتك الطويل على الشاشات")
    add(des >= 2 && t.d >= 1, if (sv) "🎯 تصميم $dn: وضوح أوسع على الأطراف" else "🎯 تصميم $dn: ممر أوسع وتعوّد أسرع")
    add(has("read") && t.d >= 1, if (sv) "📖 وضوح مريح للقراية والشغل القريب" else "📖 منطقة قراية أوسع للشغل القريب")
    add(has("night"), "🌙 مضاد انعكاس يقلل لمعة الكشافات بالليل")
    add(has("car") && !has("night"), "✨ مضاد انعكاس يقلل لمعة الطريق والعربيات")
    add(has("sport") && t.d >= 1, "🏃 رؤية ثابتة وانت بتتحرك")
    add((has("door") || has("sport")) && t.p[2] >= 3, "☀️ حماية UV لعينك وانت برّه")
    add(a["env"] == "often" && t.p[3] >= 3, "🌫️ مقاومة للشبورة والتراب، مسح أقل طول اليوم")
    add(a["pri"] == "price", "💰 أوفر اختيار يغطي احتياجاتك")
    add(a["pri"] == "best", "💎 أعلى راحة في الفئة")
    add(true, "🛡️ " + t.w)
    val same = lenses.filter { it.b == t.b }; val up = same.getOrNull(same.indexOf(t) + 1)
    return Pick(bi, why, if (up != null && a["pri"] != "best") lenses.indexOf(up) else -1)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FinderScreen(st: AppState) {
    val qs = remember(st.sv) { questions(st.sv) }
    var step by remember { mutableIntStateOf(0) }
    val ans = remember { mutableStateMapOf<String, String>() }
    val day = remember { mutableStateListOf<String>() }
    Column(Modifier.fillMaxSize().background(C.bgGrad).topSafe().navigationBarsPadding().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (step < 5) L("سؤال ${step + 1} من 5", "Question ${step + 1} of 5") else L("✨ أنسب عدسة ليك", "✨ Your best lens"),
                style = MaterialTheme.typography.labelLarge, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.finder = false }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(6) { k -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (k <= step) C.gold else C.line)) }
        }
        Spacer(Modifier.height(22.dp))
        AnimatedContent(step, label = "q", transitionSpec = { (slideInHorizontally { if (Lang.en) it / 4 else -it / 4 } + fadeIn()) togetherWith fadeOut() }) { s ->
            if (s < 5) {
                val q = qs[s]
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(tr(q.q), style = MaterialTheme.typography.headlineSmall, color = C.ink)
                    Text(tr(q.s), style = MaterialTheme.typography.bodyMedium, color = C.soft)
                    Spacer(Modifier.height(20.dp))
                    FlowRow(maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        q.o.forEach { (k, ic, t) ->
                            val on = if (q.multi) k in day else ans[q.k] == k
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) C.gold.copy(alpha = .18f) else C.card)
                                .border(if (on) 2.dp else 1.dp, if (on) C.gold else C.line, RoundedCornerShape(20.dp))
                                .clickable {
                                    if (q.multi) { if (k in day) day.remove(k) else day.add(k) }
                                    else { ans[q.k] = k; step = s + 1 }
                                }.padding(vertical = 18.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(ic, fontSize = 30.sp)
                                Spacer(Modifier.height(6.dp))
                                Text(tr(t), style = MaterialTheme.typography.labelLarge, color = C.ink, textAlign = TextAlign.Center)
                            }
                        }
                        if (q.o.size % 2 == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(18.dp))
                    if (q.multi) GoldButton(L("التالي", "Next")) { if (day.isNotEmpty()) step = s + 1 }
                    if (s > 0) { Spacer(Modifier.height(8.dp)); GhostButton(L("السؤال اللي قبله", "Previous question"), Modifier.fillMaxWidth()) { step = s - 1 } }
                }
            } else FinderResult(st, pickLens(st.sv, st.lenses, ans, day.toSet())) { step = 0; ans.clear(); day.clear() }
        }
    }
}

@Composable
private fun FinderResult(st: AppState, pk: Pick, restart: () -> Unit) {
    val t = st.lenses[pk.best]
    LaunchedEffect(pk.best) { st.i = pk.best; st.cmp = -1; st.rec = st.sv to pk.best }
    val lo = st.lowerOf(pk.best)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF2A2350), C.card))).border(1.5.dp, C.gold, RoundedCornerShape(26.dp)).padding(20.dp)) {
            Text(L("المرشّحة ليك", "Recommended for you"), style = MaterialTheme.typography.labelMedium, color = C.gold)
            Text(t.name(), style = MaterialTheme.typography.displaySmall, color = C.ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.price(), style = MaterialTheme.typography.titleLarge, color = C.gold)
                Spacer(Modifier.width(10.dp)); DesIcon(t.d, 32.dp)
                Text(if (Lang.en) t.design.en else t.design.ar, style = MaterialTheme.typography.labelMedium, color = C.soft)
            }
            AddOnButton(t.b, Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(14.dp))
            Text(L("ليه دي؟", "Why this one?"), style = MaterialTheme.typography.titleSmall, color = C.ink)
            pk.why.forEach { Text(tr(it), style = MaterialTheme.typography.bodyMedium, color = C.ink, modifier = Modifier.padding(top = 6.dp)) }
            if (!st.sv) { Spacer(Modifier.height(10.dp)); Text("⏳ " + L("التعوّد تقريباً: ", "Adaptation (approx.): ") + adaptTxt(t), style = MaterialTheme.typography.labelMedium, color = C.soft) }
        }
        Spacer(Modifier.height(14.dp))
        GoldButton(L("🔬 شوفها من جوه", "🔬 See it inside")) { st.view3d = true }
        Spacer(Modifier.height(8.dp))
        GhostButton(L("👀 شوفها في المحاكي", "👀 See it in the simulator"), Modifier.fillMaxWidth()) { st.finder = false }
        Spacer(Modifier.height(8.dp))
        GhostButton(L("🪪 كارت العدسة", "🪪 Lens card"), Modifier.fillMaxWidth(), color = C.gold) { st.card = true }
        if (pk.alt >= 0) { Spacer(Modifier.height(8.dp)); GhostButton(L("⬆️ ولو حابب أعلى: ", "⬆️ If you want higher: ") + st.lenses[pk.alt].name(), Modifier.fillMaxWidth()) { st.i = pk.alt; st.finder = false } }
        if (lo >= 0) { Spacer(Modifier.height(8.dp)); GhostButton(L("⬇️ عاوز أوفر؟ شوف هتخسر إيه", "⬇️ Want cheaper? See what you lose"), Modifier.fillMaxWidth(), color = Color(0xFFFFB37A), border = C.orange) { st.loss = pk.best to lo } }
        Spacer(Modifier.height(8.dp))
        GhostButton(L("↺ أعد الأسئلة", "↺ Restart questions"), Modifier.fillMaxWidth(), color = C.soft, onClick = restart)
        Spacer(Modifier.height(10.dp))
        Text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), style = MaterialTheme.typography.bodySmall, color = C.dim, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/* ---------- what you lose going a tier down: the two lenses side by side + the differences ---------- */
fun lossPicture(ctx: android.content.Context, st: AppState, hi: Int, lo: Int): Bitmap {
    val H = st.lenses[hi]; val Lo = st.lenses[lo]
    val p = SimP(st.sv, Lo, H, st.rx, 80f, 45f, st.scene, split = true, frame = st.frame, fsize = st.fsize)
    val w = 900; val h = 620
    val bmp = renderSim(ctx, p, 1600, 900, contain = true, labels = false)
    // crop around the lens
    val f = fitContain(1600f, 900f)
    val rx = p.lw * G.K * f.sc; val ry = p.lh * G.K * f.sc
    val cx = f.x(80f); val cy = f.y(45f)
    val x0 = (cx - rx * 1.08f).roundToInt().coerceAtLeast(0); val y0 = (cy - ry * 1.12f).roundToInt().coerceAtLeast(0)
    val cw = (rx * 2.16f).roundToInt().coerceAtMost(bmp.width - x0); val chh = (ry * 2.24f).roundToInt().coerceAtMost(bmp.height - y0)
    val out = Bitmap.createScaledBitmap(Bitmap.createBitmap(bmp, x0, y0, cw, chh), w, (w * chh / cw.toFloat()).roundToInt().coerceAtMost(h * 2), true)
    lossFx(Canvas(out), H, Lo, out.width / 2f, out.height / 2f, out.width / 2.16f, out.height / 2.24f)
    return out
}

/* dust, smudges, fog, glare and scratches on the cheaper (left) half, from the coatings it is missing */
fun lossFx(g: Canvas, H: Lens, Lo: Lens, cx: Float, cy: Float, rx: Float, ry: Float, whole: Boolean = false) {
    var sd = 7L
    fun rnd(): Float { sd = (sd * 16807) % 2147483647; return sd / 2147483647f }
    fun lost(k: Int): Float = if (k < 0) max(0, H.arLv - Lo.arLv) / 5f else max(0, H.p[k] - Lo.p[k]) / 5f
    val u = rx / 26f
    g.save()
    val clip = android.graphics.Path().apply { addOval(android.graphics.RectF(cx - rx * .97f, cy - ry * .95f, cx + rx * .97f, cy + ry * .95f), android.graphics.Path.Direction.CW) }
    g.clipPath(clip); if (!whole) g.clipRect(0f, 0f, cx - 1.5f * u, g.height.toFloat())
    fun pt(): Pair<Float, Float> { repeat(40) { val x = if (whole) cx + (rnd() * 2 - 1) * rx else cx - rnd() * rx; val y = cy + (rnd() * 2 - 1) * ry; val e = ((x - cx) / rx).let { it * it } + ((y - cy) / ry).let { it * it }; if (e < .85f) return x to y }; return (cx - rx / 2) to cy }
    val pa = Paint(Paint.ANTI_ALIAS_FLAG)
    if (lost(3) > 0) { pa.color = android.graphics.Color.argb(((.18f + lost(3) * .55f) * 255).toInt(), 235, 242, 250); g.drawRect(0f, 0f, if (whole) g.width.toFloat() else cx, g.height.toFloat(), pa) }
    if (lost(-1) > 0) {
        val a = ((.25f + lost(-1) * .9f).coerceAtMost(1f) * 255).toInt()
        pa.shader = LinearGradient(cx - rx * .9f, cy - ry, cx - rx * .2f, cy + ry, intArrayOf(0, 0, android.graphics.Color.argb(a, 255, 255, 255), 0, 0), floatArrayOf(0f, .3f, .5f, .7f, 1f), Shader.TileMode.CLAMP)
        g.drawRect(0f, 0f, if (whole) g.width.toFloat() else cx, g.height.toFloat(), pa); pa.shader = null
    }
    if (lost(1) > 0) { pa.color = android.graphics.Color.argb(((.12f + lost(1) * .5f) * 255).toInt(), 60, 110, 255); pa.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN); g.drawRect(0f, 0f, if (whole) g.width.toFloat() else cx, g.height.toFloat(), pa); pa.xfermode = null }
    if (lost(5) > 0) repeat((3 + lost(5) * 14).roundToInt()) {
        val (x, y) = pt(); val r = (2 + rnd() * 4) * u
        pa.shader = RadialGradient(x, y, r, android.graphics.Color.argb(97, 255, 255, 255), 0, Shader.TileMode.CLAMP); g.drawCircle(x, y, r, pa); pa.shader = null
    }
    if (lost(4) > 0) repeat((15 + lost(4) * 90).roundToInt()) {
        val (x, y) = pt(); pa.color = android.graphics.Color.argb(((.28f + rnd() * .3f) * 255).toInt(), 70, 58, 45); g.drawCircle(x, y, (.06f + rnd() * .16f) * u, pa)
    }
    if (lost(0) > 0) {
        pa.color = android.graphics.Color.argb(140, 255, 255, 255); pa.strokeWidth = max(1f, .18f * u)
        repeat((2 + lost(0) * 12).roundToInt()) { val (x, y) = pt(); val a = rnd() * 3; val l = (3 + rnd() * 8) * u; g.drawLine(x, y, x + kotlin.math.cos(a) * l, y + kotlin.math.sin(a) * l, pa) }
    }
    g.restore()
}

@Composable
fun LossScreen(st: AppState, hi: Int, lo: Int) {
    val ctx = LocalContext.current
    val H = st.lenses[hi]; val Lo = st.lenses[lo]
    val pic = remember(hi, lo, st.sv, Lang.en) { lossPicture(ctx, st, hi, lo).asImageBitmap() }
    // totals when both lenses have the add-on, otherwise there is no fair difference to show
    val both = H.total() != null && Lo.total() != null
    val df = (H.total() ?: H.pr) - (Lo.total() ?: Lo.pr); val pd = df / (H.years * 365f)
    Column(Modifier.fillMaxSize().background(C.bgGrad).topSafe().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("⚖️ هتخسر إيه لو نزلت فئة", "⚖️ What you lose going a tier down"), style = MaterialTheme.typography.labelLarge, color = C.gold, modifier = Modifier.weight(1f))
            IconBtn("✕") { st.loss = null }
        }
        Spacer(Modifier.height(12.dp))
        Text(L("قبل ما تختار الأوفر 👀", "Before you pick the cheaper one 👀"), style = MaterialTheme.typography.headlineSmall, color = C.ink)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.Black)) {
            Image(pic, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            NameTag(H.name(), H.priceFull(), C.gold, C.goldInk, Modifier.align(Alignment.BottomEnd))
            NameTag(Lo.name(), Lo.priceFull(), C.red, Color(0xFF1B0500), Modifier.align(Alignment.BottomStart))
        }
        Text(L("نفس المنظر بالعدستين: الشمال هي الأوفر، والتراب والبصمات والشبورة واللمعة اللي عليها من الطبقات اللي ناقصة", "Same view through both lenses: the left one is cheaper, and the dust, smudges, fog and glare on it come from the missing coatings"),
            style = MaterialTheme.typography.bodySmall, color = C.soft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        // comparison grid: recommended on the right, cheaper on the left (same as the picture)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L("✓ المرشّحة", "✓ Recommended"), color = C.gold, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text(L("الأوفر", "Cheaper"), color = Color(0xFFFF8D7A), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
                LossRow("🔭 " + L("مجال الوضوح", "Clear field"), { Bar(H.field / 100f, C.goldGrad); Small("${H.field}%") }, { Bar(Lo.field / 100f, redGrad); Small("${Lo.field}%") })
                if (Lo.d != H.d) LossRow("🎯 " + L("التصميم", "Design"), { DesIcon(H.d, 34.dp); Small(if (Lang.en) H.design.en else H.design.ar) }, { DesIcon(Lo.d, 34.dp); Small(if (Lang.en) Lo.design.en else Lo.design.ar) })
                val layers = listOf(Triple("💎", "مقاومة الخدش", 0), Triple("🔵", "فلتر الضوء الأزرق", 1), Triple("☀️", "حماية UV", 2), Triple("✨", "مضاد الانعكاس", -1), Triple("🌫️", "مقاومة الضباب", 3), Triple("🌪️", "مقاومة التراب", 4), Triple("💧", "مقاومة البصمات", 5))
                layers.forEach { (ic, n, k) ->
                    val a = if (k < 0) H.arLv else H.p[k]; val b = if (k < 0) Lo.arLv else Lo.p[k]
                    if (b < a) LossRow("$ic " + tr(n), { Dots(a) }, { Dots(b, a, true); if (b < 2) Small(L("مش موجودة", "Not included"), C.red) })
                }
                val wh = wipesOf(H); val wl = wipesOf(Lo)
                if (wl != wh) LossRow("🧻 " + L("مسحات في اليوم", "Wipes per day"), { Small("🧻".repeat(wh), size = 14) }, { Small("🧻".repeat(wl), size = 14); Small("+${wl - wh}", C.red) })
                if (!st.sv && Lo.adapt != H.adapt) LossRow("⏳ " + L("أيام التعوّد", "Adaptation days"), { Small(adaptTxt(H)) }, { Small(adaptTxt(Lo), C.red) })
                if (H.years == 2 && Lo.years == 1) LossRow("🛡️ " + L("الضمان", "Warranty"), { Small(L("سنتين", "2 years"), C.gold, 15) }, { Small(L("سنة", "1 year"), C.red, 15) })
            }
        }
        Spacer(Modifier.height(12.dp))
        val pdT = if (pd < 1) L("أقل من ريال", "less than 1 SAR") else L("حوالي ", "about ") + "%.1f".format(pd).removeSuffix(".0") + L(" ريال", " SAR")
        if (both) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF10301F)).border(1.dp, C.green, RoundedCornerShape(16.dp)).padding(12.dp)) {
            Text("💡 " + L("الفرق $df ريال، يعني $pdT في اليوم على مدة الضمان", "The difference is $df SAR, that's $pdT a day over the warranty period"),
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFBFF5D4), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton(L("✓ خليني على المرشّحة", "✓ Keep the recommended"), Modifier.weight(1f)) { st.i = hi; st.loss = null; st.finder = false }
            GhostButton(L("كمّل بالأوفر", "Go with cheaper"), Modifier.weight(1f)) { st.i = lo; st.loss = null; st.finder = false }
        }
        Spacer(Modifier.height(10.dp))
        Text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), style = MaterialTheme.typography.bodySmall, color = C.dim, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

private val redGrad = Brush.horizontalGradient(listOf(Color(0xFFC0392B), Color(0xFFFF6B5A)))

@Composable
private fun Small(s: String, color: Color = C.soft, size: Int = 11) = Text(s, color = color, fontSize = size.sp, fontFamily = Plex, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)

@Composable
private fun NameTag(n: String, p: String, bg: Color, fg: Color, modifier: Modifier) {
    Column(modifier.padding(8.dp).clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(p, color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LossRow(label: String, hi: @Composable ColumnScope.() -> Unit, lo: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (Lang.en) androidx.compose.ui.unit.LayoutDirection.Ltr else androidx.compose.ui.unit.LayoutDirection.Rtl) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = C.ink, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(C.card2).border(1.dp, C.gold.copy(alpha = .45f), RoundedCornerShape(12.dp)).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), content = hi)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(C.card2).border(1.dp, C.red.copy(alpha = .45f), RoundedCornerShape(12.dp)).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), content = lo)
    }
}
