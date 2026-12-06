package com.ihab.visionlab

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.MaterialTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/* ---------- small building blocks ---------- */
@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 16.dp, border: Color = C.line, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.card).border(1.dp, border, RoundedCornerShape(22.dp)).padding(pad), content = content)
}

@Composable
fun Chip(text: String, on: Boolean = false, modifier: Modifier = Modifier, accent: Color = C.gold, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) accent else C.card2, label = "chip")
    Box(modifier.clip(RoundedCornerShape(50)).background(bg).border(1.dp, if (on) accent else C.line, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) C.goldInk else C.ink, maxLines = 1)
    }
}

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.goldGrad).clickable(onClick = onClick).padding(vertical = 15.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = C.goldInk)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, color: Color = C.ink, border: Color = C.line, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(C.card2).border(1.dp, border, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 13.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
fun IconBtn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(42.dp).clip(CircleShape).background(C.card2).border(1.dp, C.line, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 17.sp, color = C.ink, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LangBtn(st: AppState) {
    Box(Modifier.clip(RoundedCornerShape(50)).border(1.dp, C.gold, RoundedCornerShape(50)).clickable { st.setLang(!Lang.en) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(if (Lang.en) "ع" else "EN", style = MaterialTheme.typography.labelMedium, color = C.gold, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ProBadge() {
    if (!BuildConfig.PRO) return
    Box(Modifier.clip(RoundedCornerShape(50)).background(C.goldGrad).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text("✦ PRO", style = MaterialTheme.typography.labelSmall, color = C.goldInk, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SectionTitle(t: String, sub: String? = null) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(t, style = MaterialTheme.typography.titleMedium, color = C.ink)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = C.soft)
    }
}

/* lens seen from the side: improved surfaces glow gold (front = world side, back = eye side) */
@Composable
fun DesIcon(d: Int, size: Dp = 40.dp) {
    Canvas(Modifier.size(size, size * .85f)) {
        val w = this.size.width; val h = this.size.height; val g = C.gold; val n = Color(0xFF7D89B3)
        val x0 = w * .12f; val x1 = w * .48f; val mid = h / 2
        val body = Path().apply { moveTo(x0, h * .08f); quadraticBezierTo(x0 + w * .13f, mid, x0, h * .92f); lineTo(x1, h * .92f); quadraticBezierTo(x1 - w * .15f, mid, x1, h * .08f); close() }
        drawPath(body, Color(0x4796BEFF))
        val front = Path().apply { moveTo(x0, h * .08f); quadraticBezierTo(x0 + w * .13f, mid, x0, h * .92f) }
        val back = Path().apply { moveTo(x1, h * .08f); quadraticBezierTo(x1 - w * .15f, mid, x1, h * .92f) }
        drawPath(front, if (d >= 1) g else n, style = Stroke(if (d >= 1) w * .06f else w * .035f))
        drawPath(back, if (d >= 2) g else n, style = Stroke(if (d >= 2) w * .06f else w * .035f))
        if (d == 3) for (k in 0..4) drawCircle(Color.White, w * .025f, Offset(x1 - w * .07f - abs(2 - k) * w * .02f, h * (.2f + k * .15f)))
        val ex = w * .78f
        val eye = Path().apply { moveTo(w * .98f, mid); quadraticBezierTo(ex, mid - h * .25f, w * .62f, mid); quadraticBezierTo(ex, mid + h * .25f, w * .98f, mid); close() }
        drawPath(eye, Color.White.copy(alpha = .92f))
        drawCircle(Color(0xFF3B6FD8), w * .075f, Offset(ex - w * .01f, mid)); drawCircle(Color(0xFF0D1430), w * .032f, Offset(ex - w * .02f, mid))
    }
}

@Composable
fun Dots(v: Int, ref: Int = 5, lostRed: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (k in 1..5) {
            val m = Modifier.size(10.dp).clip(CircleShape)
            Box(when {
                k <= v -> m.background(C.gold)
                lostRed && k <= ref -> m.border(1.5.dp, C.red, CircleShape)
                else -> m.background(Color.White.copy(alpha = .12f))
            })
        }
    }
}

@Composable
fun Bar(v: Float, color: Brush, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = .09f))) {
        Box(Modifier.fillMaxWidth(v.coerceIn(.04f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
    }
}

/* ---------- home ---------- */
@Composable
fun HomeScreen(st: AppState) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProBadge(); Spacer(Modifier.weight(1f)); LangBtn(st)
        }
        Spacer(Modifier.height(28.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).size(96.dp).clip(RoundedCornerShape(28.dp)).background(C.card2).border(1.dp, C.gold.copy(alpha = .6f), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            LensGlyph(Modifier.size(64.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("IHAB Vision Lab", style = MaterialTheme.typography.headlineMedium, color = C.ink, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(L("جرّب عدستك قبل ما تلبسها", "Try your lens before you wear it"), style = MaterialTheme.typography.bodyLarge, color = C.soft, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(30.dp))
        Text(L("اختار نوع العدسة", "Choose the lens type"), style = MaterialTheme.typography.titleMedium, color = C.gold)
        Spacer(Modifier.height(12.dp))
        ModeCard("🔭", L("بروجرسيف", "Progressive"), L("عدسة واحدة للبعيد والمتوسط والقريب", "One lens for far, intermediate and near"), "9 " + L("عدسات", "lenses")) { st.open(false) }
        Spacer(Modifier.height(12.dp))
        ModeCard("👓", L("سنجل فيجن", "Single Vision"), L("عدسة لمسافة واحدة: بعيد أو قريب", "One-distance lens: far or near"), "6 " + L("عدسات", "lenses")) { st.open(true) }
        Spacer(Modifier.height(26.dp))
        Text(L("محاكاة تقريبية وتوضيحية", "Approximate illustrative simulation"), style = MaterialTheme.typography.bodySmall, color = C.dim, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun LensGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRoundRect(Color(0xFF1E2C5C), topLeft = Offset(w * .05f, h * .2f), size = androidx.compose.ui.geometry.Size(w * .9f, h * .6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .22f))
        val p = Path(); val n = 30
        for (k in 0..n) { val t = k / n.toFloat(); val y = h * (.26f + .48f * t); val hw = w * .4f * (.75f * (1 - t) * (1 - t) + .12f + .45f * t * t * t); if (k == 0) p.moveTo(w / 2 - hw, y) else p.lineTo(w / 2 - hw, y) }
        for (k in n downTo 0) { val t = k / n.toFloat(); val y = h * (.26f + .48f * t); val hw = w * .4f * (.75f * (1 - t) * (1 - t) + .12f + .45f * t * t * t); p.lineTo(w / 2 + hw, y) }
        p.close(); drawPath(p, C.gold.copy(alpha = .45f))
        drawRoundRect(C.gold, topLeft = Offset(w * .05f, h * .2f), size = androidx.compose.ui.geometry.Size(w * .9f, h * .6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .22f), style = Stroke(w * .05f))
    }
}

@Composable
private fun ModeCard(ic: String, t: String, sub: String, count: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(C.card2, C.card))).border(1.dp, C.line, RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(C.gold.copy(alpha = .14f)), contentAlignment = Alignment.Center) { Text(ic, fontSize = 28.sp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t, style = MaterialTheme.typography.titleLarge, color = C.ink)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = C.soft)
            Text(count, style = MaterialTheme.typography.labelSmall, color = C.gold)
        }
        Text(if (Lang.en) "›" else "‹", fontSize = 28.sp, color = C.gold)
    }
}

/* ---------- the simulator view (drag to move the lens) ---------- */
@Composable
fun SimView(st: AppState, modifier: Modifier, contain: Boolean = false) {
    val ctx = LocalContext.current
    val p = st.simP()
    val scene = remember(st.scene) { Res.scene(ctx, st.scene) }
    val masks = remember(p) { buildMasks(p, scene) }
    var fit by remember { mutableStateOf(Fit(1f, 0f, 0f)) }
    Canvas(modifier.pointerInput(Unit) {
        detectDragGestures { ch, d ->
            ch.consume()
            st.gx = (st.gx + d.x / fit.sc).coerceIn(30f, 130f)
            st.gy = (st.gy + d.y / fit.sc).coerceIn(22f, 70f)
        }
    }) {
        val f = if (contain) fitContain(size.width, size.height) else fitCover(size.width, size.height)
        fit = f
        drawIntoCanvas { drawSim(it.nativeCanvas, size.width, size.height, p, scene, masks, f) }
    }
}

/* ---------- main screen ---------- */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(st: AppState) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(if (Lang.en) "‹" else "›") { st.home = true }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("IHAB Vision Lab", style = MaterialTheme.typography.titleMedium, color = C.ink)
                Text(if (st.sv) L("👓 سنجل فيجن", "👓 Single Vision") else L("🔭 بروجرسيف", "🔭 Progressive"), style = MaterialTheme.typography.labelSmall, color = C.gold)
            }
            ProBadge(); Spacer(Modifier.width(8.dp)); LangBtn(st)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(24.dp)).border(1.dp, C.line, RoundedCornerShape(24.dp))) {
                SimView(st, Modifier.fillMaxSize())
                if (st.showLossTag) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(C.orange).clickable { st.rec?.let { st.loss = it.second to st.i } }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(L("⚠️ هتخسر إيه؟", "⚠️ What you lose?"), style = MaterialTheme.typography.labelMedium, color = Color(0xFF1B0C00), fontWeight = FontWeight.Bold)
                    }
                }
                Text(L("اسحب العدسة بصباعك", "Drag the lens with your finger"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .75f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 3.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SCENES.forEach { (k, n) -> Chip(L(n.first, n.second), st.scene == k) { st.scene = k } }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolBtn("🏷️", L("مناطق الرؤية", "Vision zones"), st.zones, Modifier.weight(1f)) { st.zones = !st.zones }
                ToolBtn("⚖️", if (st.cmp >= 0) L("إلغاء المقارنة", "Stop comparing") else L("قارن", "Compare"), st.cmp >= 0, Modifier.weight(1f)) { if (st.cmp >= 0) st.cmp = -1 else st.cmpPick = true }
                ToolBtn("⛶", L("ملء الشاشة", "Full screen"), false, Modifier.weight(1f)) { st.full = true }
            }
            Spacer(Modifier.height(14.dp))
            GoldButton(L("🎯 اعرف أنسب عدسة ليك", "🎯 Find your best lens")) { st.finder = true }
            Spacer(Modifier.height(16.dp))
            LensPicker(st)
            Spacer(Modifier.height(14.dp))
            LensDetails(st, st.lens)
            Spacer(Modifier.height(14.dp))
            RxCard(st)
            Spacer(Modifier.height(18.dp))
            Text(L("محاكاة تقريبية وتوضيحية · مساحات الرؤية مرسومة بشكل مبسّط وليست قياسات رسمية من المصنع", "Approximate illustrative simulation · vision areas are simplified, not official manufacturer measurements"),
                style = MaterialTheme.typography.bodySmall, color = C.dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
        }
    }
    if (st.cmpPick) ComparePicker(st)
}

@Composable
fun ToolBtn(ic: String, t: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) C.gold else C.card, label = "tool")
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, if (on) C.gold else C.line, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ic, fontSize = 20.sp)
        Text(t, style = MaterialTheme.typography.labelSmall, color = if (on) C.goldInk else C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LensPicker(st: AppState) {
    val brand = st.lens.b
    Card {
        SectionTitle(L("اختار العدسة", "Choose the lens"))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.bg2).padding(4.dp)) {
            BRANDS.forEachIndexed { k, b ->
                val on = k == brand
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) C.gold else Color.Transparent).clickable {
                    st.i = st.lenses.indexOfFirst { it.b == k }
                }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(b.flag + " " + if (Lang.en) b.en else b.ar, style = MaterialTheme.typography.labelMedium, color = if (on) C.goldInk else C.soft, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            st.lenses.withIndex().filter { it.value.b == brand }.forEach { (k, t) ->
                val on = k == st.i
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) C.gold.copy(alpha = .16f) else C.card2)
                    .border(if (on) 2.dp else 1.dp, if (on) C.gold else C.line, RoundedCornerShape(16.dp)).clickable { st.i = k }.padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.tier(), style = MaterialTheme.typography.titleSmall, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${t.pr} " + L("ريال", "SAR"), style = MaterialTheme.typography.labelSmall, color = C.gold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LensDetails(st: AppState, t: Lens) {
    Card(Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(t.name(), style = MaterialTheme.typography.headlineSmall, color = C.ink)
                Text(t.brand.flag + " " + tr("صناعة " + t.brand.from), style = MaterialTheme.typography.labelMedium, color = C.soft)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${t.pr}", style = MaterialTheme.typography.headlineSmall, color = C.gold)
                Text(L("ريال", "SAR"), style = MaterialTheme.typography.labelSmall, color = C.gold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr(t.tag), style = MaterialTheme.typography.bodyMedium, color = C.soft)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.bg2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DesIcon(t.d)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(L("تصميم ", "Design: ") + if (Lang.en) t.design.en else t.design.ar, style = MaterialTheme.typography.titleSmall, color = C.ink)
                Text(tr(t.design.tx), style = MaterialTheme.typography.bodySmall, color = C.soft)
            }
        }
        if (!st.sv) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⏳ " + L("التعوّد تقريباً: ", "Adaptation (approx.): "), style = MaterialTheme.typography.labelMedium, color = C.soft)
                Text(adaptTxt(t), style = MaterialTheme.typography.labelMedium, color = C.gold, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        val rl = if (st.sv) RATE_SV else RATE_PAL
        rl.forEachIndexed { k, n ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(n), style = MaterialTheme.typography.bodySmall, color = C.ink, modifier = Modifier.weight(1.3f))
                Bar(t.r[k] / 5f, C.goldGrad, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(L("🛡️ طبقات الحماية", "🛡️ Protective coatings"), style = MaterialTheme.typography.titleSmall, color = C.ink)
        Spacer(Modifier.height(8.dp))
        FlowRow(maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PROT_L.forEachIndexed { k, n ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(C.bg2).padding(10.dp)) {
                    Text(PROT_IC[k] + " " + tr(n), style = MaterialTheme.typography.labelMedium, color = C.ink, maxLines = 1)
                    Spacer(Modifier.height(5.dp)); Dots(t.p[k])
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(L("✨ التقنيات وفايدتها ليك", "✨ Technologies and how they help you"), style = MaterialTheme.typography.titleSmall, color = C.ink)
        t.tech.forEach { (a, b) ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 7.dp).size(7.dp).clip(CircleShape).background(C.gold))
                Spacer(Modifier.width(10.dp))
                Column { Text(tr(a), style = MaterialTheme.typography.labelLarge, color = C.ink); Text(tr(b), style = MaterialTheme.typography.bodySmall, color = C.soft) }
            }
        }
        t.lux?.let { lx ->
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A2C6E), Color(0xFF231B4A)))).border(1.dp, C.violet.copy(alpha = .5f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                Text(tr(lx.t), style = MaterialTheme.typography.titleSmall, color = C.violet)
                lx.l.forEach { Text("• " + tr(it), style = MaterialTheme.typography.bodySmall, color = C.ink) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("🛡️ " + tr(t.w), style = MaterialTheme.typography.labelMedium, color = C.green)
        Spacer(Modifier.height(14.dp))
        GhostButton(L("🪪 كارت العدسة", "🪪 Lens card"), Modifier.fillMaxWidth(), color = C.gold, border = C.gold.copy(alpha = .6f)) { st.card = true }
    }
}

/* ---------- prescription: tap a cell, pick from a wheel ---------- */
@Composable
fun RxCard(st: AppState) {
    var open by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<String?>(null) }
    Card(Modifier.animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(L("📋 المقاس", "📋 Prescription"), style = MaterialTheme.typography.titleMedium, color = C.ink, modifier = Modifier.weight(1f))
            Text(if (open) "▲" else "▼", color = C.soft)
        }
        if (open) {
            Spacer(Modifier.height(12.dp))
            val r = st.rx
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RxCell("SPH", sg(r.sph), Modifier.weight(1f)) { edit = "sph" }
                RxCell("CYL", sg(r.cyl), Modifier.weight(1f)) { edit = "cyl" }
                RxCell("AXIS", "${r.axis}°", Modifier.weight(1f)) { edit = "axis" }
            }
            if (!st.sv) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RxCell("ADD", "+" + "%.2f".format(r.add), Modifier.weight(1f)) { edit = "add" }
                    Spacer(Modifier.weight(2f))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(L("كل ما المقاس يعلى، الجناب بتضيق والتصميم الأحسن بيفرق أكتر", "Higher prescriptions narrow the sides, and a better design matters more"), style = MaterialTheme.typography.bodySmall, color = C.soft)
        }
    }
    edit?.let { k ->
        val (vals, cur) = when (k) {
            "sph" -> (-1000..1000 step 25).map { it / 100f } to st.rx.sph
            "cyl" -> (-600..0 step 25).map { it / 100f } to st.rx.cyl
            "axis" -> (5..180 step 5).map { it.toFloat() } to st.rx.axis.toFloat()
            else -> (75..350 step 25).map { it / 100f } to st.rx.add
        }
        WheelDialog(vals.map { if (k == "axis") "${it.roundToInt()}°" else if (k == "add") "+" + "%.2f".format(it) else sg(it) }, vals.indexOfFirst { abs(it - cur) < .001f }.coerceAtLeast(0), { edit = null }) { n ->
            val v = vals[n]
            st.rx = when (k) { "sph" -> st.rx.copy(sph = v); "cyl" -> st.rx.copy(cyl = v); "axis" -> st.rx.copy(axis = v.roundToInt()); else -> st.rx.copy(add = v) }
        }
    }
}

fun sg(v: Float) = (if (v > 0) "+" else if (v < 0) "−" else "") + "%.2f".format(abs(v))

@Composable
fun RxCell(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.bg2).border(1.dp, C.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = C.soft)
        Text(value, style = MaterialTheme.typography.titleMedium, color = C.gold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelDialog(items: List<String>, start: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val ls = rememberLazyListState(start)
    val sel by remember { derivedStateOf { ls.firstVisibleItemIndex + if (ls.firstVisibleItemScrollOffset > 60) 1 else 0 } }
    LaunchedEffect(sel) { if (sel in items.indices) onPick(sel) }
    Dialog(onDismissRequest = onClose) {
        VLThemeLocal {
            Column(Modifier.clip(RoundedCornerShape(26.dp)).background(C.card).border(1.dp, C.line, RoundedCornerShape(26.dp)).padding(16.dp)) {
                Box(Modifier.width(220.dp).height(220.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(C.gold.copy(alpha = .15f)).border(1.dp, C.gold, RoundedCornerShape(12.dp)))
                    LazyColumn(state = ls, flingBehavior = rememberSnapFlingBehavior(ls), contentPadding = PaddingValues(vertical = 88.dp), modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(items) { n, s ->
                            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
                                Text(s, style = MaterialTheme.typography.titleLarge, color = if (n == sel) C.gold else C.dim)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) { GoldButton(L("✓ تم", "✓ Done"), Modifier.width(120.dp), onClose) }
            }
        }
    }
}

/* dialogs get their own window: re-apply text direction there */
@Composable
fun VLThemeLocal(content: @Composable () -> Unit) = VLTheme(content)

@Composable
fun ComparePicker(st: AppState) {
    Dialog(onDismissRequest = { st.cmpPick = false }) {
        VLThemeLocal {
            Column(Modifier.clip(RoundedCornerShape(26.dp)).background(C.card).border(1.dp, C.line, RoundedCornerShape(26.dp)).padding(16.dp)) {
                Text(L("⚖️ قارن بعدسة تانية", "⚖️ Compare with another lens"), style = MaterialTheme.typography.titleMedium, color = C.ink)
                Text(L("الشمال العدسة الحالية، واليمين اللي هتختارها", "Left: current lens · Right: the one you pick"), style = MaterialTheme.typography.bodySmall, color = C.soft)
                Spacer(Modifier.height(10.dp))
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    st.lenses.forEachIndexed { k, t ->
                        if (k != st.i) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card2).clickable { st.cmp = k; st.cmpPick = false }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t.brand.flag + " " + t.name(), style = MaterialTheme.typography.labelLarge, color = C.ink, modifier = Modifier.weight(1f))
                            Text("${t.pr} " + L("ريال", "SAR"), style = MaterialTheme.typography.labelMedium, color = C.gold)
                        }
                    }
                }
            }
        }
    }
}

/* ---------- full screen (landscape) ---------- */
@Composable
fun FullSim(st: AppState) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        SimView(st, Modifier.fillMaxSize())
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("✕") { st.full = false }
            Spacer(Modifier.width(8.dp))
            Chip(L("🏷️ المناطق", "🏷️ Zones"), st.zones) { st.zones = !st.zones }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1128)).border(1.dp, C.line, RoundedCornerShape(50)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(if (Lang.en) "‹" else "›") { st.i = (st.i - 1 + st.lenses.size) % st.lenses.size }
                Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(st.lens.name(), style = MaterialTheme.typography.titleSmall, color = C.ink)
                    Text("${st.lens.pr} " + L("ريال", "SAR"), style = MaterialTheme.typography.labelSmall, color = C.gold)
                }
                IconBtn(if (Lang.en) "›" else "‹") { st.i = (st.i + 1) % st.lenses.size }
            }
            Spacer(Modifier.weight(1f))
            Chip(L("🔁 المشهد", "🔁 Scene"), false) { val k = SCENES.indexOfFirst { it.first == st.scene }; st.scene = SCENES[(k + 1) % SCENES.size].first }
        }
    }
}
