package com.ihab.visionlab

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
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

/* coating rating as gold stars */
@Composable
fun Stars(v: Int, size: Int = 17) {
    Text(buildString { repeat(5) { append(if (it < v) "★" else "☆") } }, color = C.gold, fontSize = size.sp, letterSpacing = 1.sp, maxLines = 1)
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
    Column(Modifier.fillMaxSize().topSafe().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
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

/* ---------- the simulator view: drag the lens (or the eye), tap a zone, hold to see a basic lens, draw with the pen ---------- */
@Composable
fun SimView(st: AppState, modifier: Modifier, contain: Boolean = false, full: Boolean = false) {
    val ctx = LocalContext.current
    var vw by remember { mutableFloatStateOf(0f) }
    var vh by remember { mutableFloatStateOf(0f) }
    val split = st.cmp >= 0 && !st.peek
    // full screen: the scene gets wider to fill the screen and the lens is drawn a bit bigger
    val sw = if (full && vw > 0) fullSW(vw, vh, split) else G.SW
    SideEffect { Live.sw = sw }
    val k = if (full) (if (split) 1.5f else 1.7f) * (if (st.tint != "none") 62f / 72f else 1f) else G.K
    val base = st.simP()
    val p = base.copy(gx = base.gx + (sw - G.SW) / 2, k = k, sw = sw, fs = full)
    val scene = Res.scene(ctx, st.scene, sw)
    val fits = remember { arrayOf(listOf(Fit(1f, 0f, 0f))) }
    var dragging by remember { mutableStateOf(false) }
    var cur by remember { mutableStateOf<Path?>(null) }
    val gxMax = 130f + (sw - G.SW) / 2
    Box(modifier.onSizeChanged { vw = it.width.toFloat(); vh = it.height.toFloat() }) {
        Canvas(Modifier.fillMaxSize()
            .pointerInput(st.pen, st.eyeOn, sw) {
                if (st.pen) return@pointerInput
                detectDragGestures(onDragStart = { dragging = true; st.peek = false }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { ch, d ->
                    ch.consume(); val sc = fits[0][0].sc
                    if (st.eyeOn) st.eyeMove(d.x / sc, d.y / sc)
                    else { st.gx = (st.gx + d.x / sc).coerceIn(160f - gxMax, gxMax); st.gy = (st.gy + d.y / sc).coerceIn(22f, 70f) }
                }
            }
            .pointerInput(st.pen, sw) {
                if (st.pen) return@pointerInput
                detectTapGestures(
                    onPress = {
                        val job = kotlinx.coroutines.MainScope().launch { kotlinx.coroutines.delay(450); if (!dragging) st.peek = true }
                        tryAwaitRelease(); job.cancel(); st.peek = false
                    },
                    onTap = { o ->
                        val f = fits[0].firstOrNull { o.x >= it.x0 && o.x < it.x0 + it.pw } ?: fits[0][0]
                        val b = st.simP(); val z = zoneAt(b.copy(gx = b.gx + (sw - G.SW) / 2, k = k, sw = sw), f, o.x, o.y); if (z != 0) st.zones = st.zones xor z
                    }
                )
            }
        ) {
            val f = if (contain) fitContain(size.width, size.height) else if (full) fitFull(size.width, size.height, sw, false) else fitCover(size.width, size.height, sw)
            drawIntoCanvas { fits[0] = drawSim(it.nativeCanvas, size.width, size.height, p, scene, f) }
        }
        // the pen draws on top of the simulator
        Canvas(Modifier.fillMaxSize().then(if (st.pen) Modifier.pointerInput(Unit) {
            detectDragGestures(onDragStart = { o -> cur = Path().apply { moveTo(o.x, o.y) } },
                onDragEnd = { cur?.let { st.strokes.add(PenStroke(it, st.penColor)) }; cur = null }) { ch, _ -> ch.consume(); cur = Path().apply { cur?.let { addPath(it) }; lineTo(ch.position.x, ch.position.y) } }
        } else Modifier)) {
            st.strokes.forEach { drawPath(it.path, it.color, style = Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
            cur?.let { drawPath(it, st.penColor, style = Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
        }
        if (st.pen) PenBar(st, Modifier.align(Alignment.CenterStart).padding(8.dp))
        // the caption shows for the first seconds of the demo, then fades so the lens is seen whole
        if (st.demo != null) DemoCap(st, if (full) Modifier.align(Alignment.TopCenter).padding(top = 48.dp) else Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 34.dp))
    }
}

@Composable
fun PenBar(st: AppState, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xD90B1128)).border(1.dp, C.line, RoundedCornerShape(20.dp)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        listOf(Color(0xFFFF3B4E), Color(0xFFFFD23F), Color.White).forEach { col ->
            Box(Modifier.size(28.dp).clip(CircleShape).background(col).border(if (st.penColor == col) 3.dp else 0.dp, Color.White, CircleShape).clickable { st.penColor = col })
        }
        Text("↩️", fontSize = 18.sp, modifier = Modifier.clickable { if (st.strokes.isNotEmpty()) st.strokes.removeAt(st.strokes.lastIndex) })
        Text("🧽", fontSize = 18.sp, modifier = Modifier.clickable { st.strokes.clear() })
    }
}

@Composable
fun DemoCap(st: AppState, modifier: Modifier) {
    val t = TECH[st.demo] ?: return
    // small, only as big as its words
    val a = ((.5f - st.demoT) / .08f).coerceIn(0f, 1f)
    if (a <= 0f) return
    Column(modifier.alpha(a).widthIn(max = 260.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD90B1128)).border(1.dp, C.gold.copy(alpha = .5f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text("⚙️ " + tr(t.n), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = C.gold, fontFamily = Plex, maxLines = 1)
        Text(tr(t.s), fontSize = 11.sp, color = C.ink, fontFamily = Plex, maxLines = 2, lineHeight = 15.sp)
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) { Box(Modifier.fillMaxHeight().fillMaxWidth(st.demoT.coerceIn(0f, 1f)).background(C.gold)) }
    }
}

/* the technology demos of this lens as small chips that scroll sideways */
@Composable
fun TechChips(st: AppState, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        st.techs().forEach { k -> Chip(TECH_IC[k].orEmpty() + " " + tr(TECH[k]!!.n), st.demo == k) { st.demo = k } }
    }
}
val TECH_IC = mapOf("fieldmax" to "↔️", "pathvision" to "〰️", "neoadapt" to "🧠", "freeform" to "🎯", "straight" to "📐", "thin" to "🔍", "eyes" to "👁️")

/* ---------- main screen ---------- */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(st: AppState) {
    val ctx = LocalContext.current
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u ->
        if (u != null) try {
            val b = ctx.contentResolver.openInputStream(u).use { android.graphics.BitmapFactory.decodeStream(it) }
            if (b != null) { Res.setPhoto(b); st.scene = "photo" }
        } catch (_: Exception) {}
    }
    Column(Modifier.fillMaxSize().topSafe().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(if (Lang.en) "‹" else "›") { st.home = true }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("IHAB Vision Lab", style = MaterialTheme.typography.titleMedium, color = C.ink)
                Text(if (st.sv) L("👓 سنجل فيجن", "👓 Single Vision") else L("🔭 بروجرسيف", "🔭 Progressive"), style = MaterialTheme.typography.labelSmall, color = C.gold)
            }
            ProBadge(); Spacer(Modifier.width(8.dp)); LangBtn(st)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState(), enabled = !st.pen).padding(horizontal = 14.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(24.dp)).border(1.dp, C.line, RoundedCornerShape(24.dp))) {
                SimView(st, Modifier.fillMaxSize())
                if (st.showLossTag && st.demo == null) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(C.orange).clickable { st.rec?.let { st.loss = it.second to st.i } }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(L("⚠️ هتخسر إيه؟", "⚠️ What you lose?"), style = MaterialTheme.typography.labelMedium, color = Color(0xFF1B0C00), fontWeight = FontWeight.Bold)
                    }
                }
                if (st.tint != "none") TintTag(st, Modifier.align(Alignment.TopStart).padding(8.dp))
                if (st.demo == null && !st.pen) Text(if (st.eyeOn) L("حرّك عينك جوه العدسة · العدسة ثابتة", "Move your eye inside the lens · the lens stays still") else L("اسحب العدسة · دوس على منطقة · اضغط مطولاً للعدسة العادية", "Drag · tap a zone · hold for a basic lens"),
                    style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .8f), textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 3.dp))
            }
            if (st.shortlist) { Spacer(Modifier.height(8.dp)); Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ShortlistBar(st, Modifier.horizontalScroll(rememberScrollState())) } }
            // the smart lens panel opens right under the picture, so it is seen at once
            if (st.tintOpen) { Spacer(Modifier.height(10.dp)); TintPanel(st) }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(L("📷 لايف", "📷 Live"), false, accent = C.red) { LiveLabActivity.open(ctx, st) }
                Chip(L("🖼️ صورة", "🖼️ Photo"), st.scene == "photo") { pickPhoto.launch("image/*") }
                SCENES.forEach { (k, n) -> Chip(L(n.first, n.second), st.scene == k) { st.scene = k } }
            }
            Live.error?.let { if (st.scene == "live") Text("⚠️ " + it, style = MaterialTheme.typography.bodySmall, color = C.red, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolBtn("🏷️", L("المناطق", "Zones"), st.zones != 0, Modifier.weight(1f)) { st.zones = if (st.zones == 0) ZFAR or ZMID or ZNEAR else 0 }
                ToolBtn("⚖️", if (st.cmp >= 0) L("إلغاء", "Stop") else L("قارن", "Compare"), st.cmp >= 0, Modifier.weight(1f)) { if (st.cmp >= 0) st.cmp = -1 else { if (st.pins.isEmpty()) st.pins.add(st.i); st.cmpPick = true } }
                ToolBtn("👁️", L("حرّك عينك", "Move eye"), st.eyeOn, Modifier.weight(1f)) { st.eyeOn = !st.eyeOn; if (st.eyeOn) { st.eyeX = 0f; st.eyeY = -2.4f } else st.swimA = 0f }
                ToolBtn("⛶", L("ملء الشاشة", "Full screen"), false, Modifier.weight(1f)) { st.full = true }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolBtn("🕶️", L("عدسات ذكية", "Smart tint"), st.tint != "none" || st.tintOpen, Modifier.weight(1f)) { st.tintOpen = !st.tintOpen }
                ToolBtn("✏️", L("القلم", "Pen"), st.pen, Modifier.weight(1f)) { st.pen = !st.pen }
                ToolBtn("👓", L("بدون عدسة", "No lens"), st.noLens, Modifier.weight(1f)) { st.noLens = !st.noLens }
                val tk = st.techs()
                ToolBtn("⚙️", L("التقنيات", "Tech"), st.demo != null, Modifier.weight(1f).alpha(if (tk.isEmpty()) .4f else 1f)) { if (tk.isNotEmpty()) st.demo = tk.first() }
            }
            if (st.techs().size > 1) {
                Spacer(Modifier.height(8.dp))
                TechChips(st)
            }
            Spacer(Modifier.height(14.dp))
            GoldButton(L("🎯 اعرف أنسب عدسة ليك", "🎯 Find your best lens")) { st.finder = true }
            Spacer(Modifier.height(8.dp))
            GhostButton(L("🔬 عدستك من جوه 3D", "🔬 Your lens inside 3D"), Modifier.fillMaxWidth(), color = C.blue, border = C.blue.copy(alpha = .5f)) { st.view3d = true }
            Spacer(Modifier.height(16.dp))
            LensPicker(st)
            Spacer(Modifier.height(14.dp))
            LensDetails(st, st.lens)
            Spacer(Modifier.height(14.dp))
            FrameCard(st)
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

/* ---------- smart lenses ---------- */
@Composable
fun TintStatus(st: AppState) {
    val t = TINTS[st.tint] ?: return; val col = t.cols[st.tcol]
    val tg = st.tintTarget(); val dir = if (tg > st.dk + .01f) L(" · بيغمق…", " · darkening…") else if (tg < st.dk - .01f) L(" · بيصفى…", " · clearing…") else ""
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(C.card).border(1.dp, C.line, RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(Color(col.third)))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text((if (Lang.en) t.en else t.ar) + " · " + (if (Lang.en) col.second else col.first) + " · ${(st.dk * 100).roundToInt()}% " + (if (st.exposure() > .5f) "☀️" else "🏠") + dir,
                style = MaterialTheme.typography.labelMedium, color = C.ink)
            Text(tr(t.fact), style = MaterialTheme.typography.labelSmall, color = C.soft)
            Spacer(Modifier.height(4.dp)); Bar((st.dk / t.max).coerceIn(0f, 1f), Brush.horizontalGradient(listOf(Color(col.third), Color(0xFFFFD23F))))
        }
    }
}

/* the three choices: clear, photochromic, Transitions Gen 8 */
@Composable
fun TintTypes(st: AppState) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("none" to L("⚪ صافية", "⚪ Clear"), "photo" to L("🌗 فوتوكروميك", "🌗 Photochromic"), "gen8" to L("✨ ترانزشن Gen 8", "✨ Transitions Gen 8")).forEach { (k, n) ->
            val sel = st.tint == k
            Text(n, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (sel) C.goldInk else C.ink, textAlign = TextAlign.Center, maxLines = 2,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) C.gold else C.card2).border(1.dp, if (sel) C.gold else C.line, RoundedCornerShape(12.dp))
                    .clickable { st.setTintType(k); if (k != "none" && st.scene != "door" && st.scene != "live" && st.scene != "photo") st.scene = "door" }.padding(horizontal = 4.dp, vertical = 9.dp))
        }
    }
}

/* small status on the picture: colour dot, how dark now, sun or shade, and a thin bar (details are in the panel) */
@Composable
fun TintTag(st: AppState, modifier: Modifier) {
    val t = TINTS[st.tint] ?: return; val col = t.cols[st.tcol.coerceIn(0, t.cols.lastIndex)]
    val tg = st.tintTarget(); val dir = if (tg > st.dk + .01f) " ↑" else if (tg < st.dk - .01f) " ↓" else ""
    Column(modifier.width(132.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB30D1430)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(col.third)).border(1.dp, Color.White, CircleShape)); Spacer(Modifier.width(4.dp))
            Text((if (st.tint == "gen8") "Gen 8" else L("فوتو", "Photo")) + " · ${(st.dk * 100).roundToInt()}% " + (if (st.exposure() > .5f) "☀️" else "🏠") + dir,
                fontSize = 11.sp, color = Color.White, fontFamily = Plex, maxLines = 1)
        }
        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((st.dk / t.max).coerceIn(0f, 1f)).background(C.gold))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TintPanel(st: AppState) {
    Card {
        SectionTitle(L("🕶️ العدسات الذكية", "🕶️ Smart lenses"), L("بتغمق في الشمس وبتصفى جوه. حرّك العدسة يمين ناحية الشمس", "Darken in the sun, clear indoors. Move the lens right into the sun"))
        TintTypes(st)
        TINTS[st.tint]?.let { t ->
            Spacer(Modifier.height(8.dp))
            Text("ℹ️ " + tr(t.fact), style = MaterialTheme.typography.labelSmall, color = C.soft)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                t.cols.forEachIndexed { n, c ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { st.tcol = n }) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c.third)).border(if (n == st.tcol) 3.dp else 1.dp, if (n == st.tcol) C.gold else C.line, CircleShape))
                        Text(if (Lang.en) c.second else c.first, style = MaterialTheme.typography.labelSmall, color = C.soft)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(mapOf("auto" to L("🌤️ تلقائي", "🌤️ Auto"), "sun" to L("☀️ شمس", "☀️ Sun"), "shade" to L("🏠 ضل", "🏠 Shade"))[st.sun]!!, true) { st.sun = mapOf("auto" to "sun", "sun" to "shade", "shade" to "auto")[st.sun]!! }
                Chip("⏩ ×${st.spd}", false) { st.spd = mapOf(1 to 5, 5 to 20, 20 to 1)[st.spd] ?: 5 }
            }
        }
    }
}

/* ---------- frame test ---------- */
@Composable
fun FrameCard(st: AppState) {
    Card {
        SectionTitle(L("🕶️ الفريم (تجربة)", "🕶️ Frame (beta)"), tr("الفريم الأكبر بيوريك جزء أكتر من أطراف العدسة، فالتشويش على الجناب بيبان أكتر. والأصغر بيقصّها"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FRAMES.forEach { (k, f) -> Chip(f.ic + " " + if (Lang.en) f.en else f.ar, st.frame == k, Modifier.weight(1f)) { st.setFrame(f = k) } }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FSIZE.forEach { (k, s) -> Chip((if (Lang.en) s.second else s.first) + " · " + mapOf("S" to 48, "M" to 52, "L" to 56)[k] + "mm", st.fsize == k, Modifier.weight(1f)) { st.setFrame(s = k) } }
        }
    }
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
    var view by remember(st.sv) { mutableIntStateOf(st.lens.b) }
    LaunchedEffect(st.i) { if (!st.pinMode) view = st.lens.b }
    val brand = view
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionTitle(L("اختار العدسة", "Choose the lens")) }
            // shortlist: pick 2 or 3 lenses to compare, the arrows then go round these only
            Text(if (st.pinMode) L("✓ تم", "✓ Done") else L("📌 قائمة مقارنة", "📌 Compare list"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = if (st.pinMode) C.goldInk else C.gold, modifier = Modifier.clip(RoundedCornerShape(50)).background(if (st.pinMode) C.gold else Color.Transparent)
                    .border(1.dp, C.gold, RoundedCornerShape(50)).clickable { if (st.pinMode) st.endPins() else st.startPins() }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        AddOnButton(brand, Modifier.padding(top = 10.dp))
        if (st.pinMode) Text(L("اختار عدستين أو أكتر من أي ماركة · اخترت ${st.pins.size}", "Pick two or more lenses from any brand · ${st.pins.size} picked"), style = MaterialTheme.typography.labelSmall, color = C.soft, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.bg2).padding(4.dp)) {
            BRANDS.forEachIndexed { k, b ->
                val on = k == brand
                val cnt = st.pins.count { st.lenses[it].b == k }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) C.gold else Color.Transparent).clickable {
                    view = k; if (!st.pinMode) st.i = st.lenses.indexOfFirst { it.b == k }
                }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(b.flag + " " + (if (Lang.en) b.en else b.ar) + if (cnt > 0) " 📌$cnt" else "", style = MaterialTheme.typography.labelMedium, color = if (on) C.goldInk else C.soft, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            st.lenses.withIndex().filter { it.value.b == brand }.forEach { (k, t) ->
                val pinned = k in st.pins
                val on = if (st.pinMode) pinned else k == st.i
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) C.gold.copy(alpha = .16f) else C.card2)
                    .border(if (on) 2.dp else 1.dp, if (on) C.gold else C.line, RoundedCornerShape(16.dp)).clickable { if (st.pinMode) st.togglePin(k) else st.i = k }.padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text((if (pinned) "📌 " else "") + t.tier(), style = MaterialTheme.typography.titleSmall, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.price(), style = MaterialTheme.typography.labelSmall, color = C.gold, maxLines = 1)
                }
            }
        }
    }
}

/* the shortlist as a row of chips: tap one to show it, ✕ goes back to all lenses */
@Composable
fun ShortlistBar(st: AppState, modifier: Modifier = Modifier, price: Boolean = true) {
    if (!st.shortlist) return
    Row(modifier.clip(RoundedCornerShape(50)).background(Color(0xE60B1128)).border(1.dp, C.gold.copy(alpha = .6f), RoundedCornerShape(50)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("📌", fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
        st.pins.forEach { k ->
            val t = st.lenses[k]; val on = k == st.i
            Column(Modifier.clip(RoundedCornerShape(50)).background(if (on) C.gold else Color.Transparent).clickable { st.i = k }.padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.brand.flag + " " + t.tier(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) C.goldInk else C.ink, fontFamily = Plex, maxLines = 1)
                if (price) Text(t.priceNum(), fontSize = 10.sp, color = if (on) C.goldInk else C.gold, fontFamily = Plex)
            }
        }
        Text("✕", fontSize = 14.sp, color = C.soft, modifier = Modifier.clip(CircleShape).clickable { st.pins.clear(); st.pinMode = false }.padding(horizontal = 8.dp, vertical = 4.dp))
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
                Text(t.priceNum(), style = MaterialTheme.typography.headlineSmall, color = C.gold)
                Text(if (t.total() == null) t.priceFull() else L("ريال", "SAR"), style = MaterialTheme.typography.labelSmall, color = C.gold)
                if (t.incl().isNotEmpty()) Text(t.incl(), style = MaterialTheme.typography.labelSmall, color = C.soft)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr(t.tag), style = MaterialTheme.typography.bodyMedium, color = C.soft)
        Spacer(Modifier.height(10.dp))
        val (ha, hb) = heroTech(t, st.sv)
        Text("✦ " + tr(ha) + " \u200F· \u200F" + tr(hb), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.goldInk, fontFamily = Plex, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(C.goldGrad).padding(horizontal = 14.dp, vertical = 6.dp))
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PROT_L.indices.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        // tile: icon, name, stars, centred; the row takes the tallest one
                        Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 108.dp).clip(RoundedCornerShape(16.dp)).background(C.bg2).border(1.dp, C.gold.copy(alpha = .25f), RoundedCornerShape(16.dp)).padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(PROT_IC[k], fontSize = 24.sp)
                            Text(tr(protName(k, t)), style = MaterialTheme.typography.labelMedium, color = C.ink, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(4.dp)); Stars(t.p[k], 13)
                        }
                    }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(L("🪪 كارت العدسة", "🪪 Lens card"), Modifier.weight(1f), color = C.gold, border = C.gold.copy(alpha = .6f)) { st.card = true }
            GhostButton(L("⚖️ كارت مقارنة", "⚖️ Compare card"), Modifier.weight(1f)) { st.cmpCard = true }
        }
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
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (r.on) C.gold.copy(alpha = .15f) else C.bg2).border(1.dp, if (r.on) C.gold else C.line, RoundedCornerShape(14.dp)).clickable { st.rx = r.copy(on = !r.on) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (r.on) "☑️" else "⬜", fontSize = 18.sp); Spacer(Modifier.width(8.dp))
                Column { Text(tr("محاكاة واقعية للمقاس ومعامل الانكسار"), style = MaterialTheme.typography.labelLarge, color = C.ink)
                    Text(L("برّه العدسة بيبان نظرك من غير نضارة", "Outside the lens shows your eyes without glasses"), style = MaterialTheme.typography.labelSmall, color = C.soft) }
            }
            if (r.on) {
                Spacer(Modifier.height(10.dp))
                Text(tr("معامل الانكسار"), style = MaterialTheme.typography.labelMedium, color = C.soft)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.5f, 1.56f, 1.6f, 1.67f, 1.74f).forEach { v -> Chip("%.2f".format(v), abs(r.idx - v) < .001f, Modifier.weight(1f)) { st.rx = r.copy(idx = v) } }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(L("🎯 التصميم", "🎯 Design"), style = MaterialTheme.typography.labelMedium, color = C.soft)
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(L("تلقائي حسب الفئة", "Auto by tier"), st.dOv < 0) { st.dOv = -1 }
                DESIGNS.forEachIndexed { n, d -> Chip(if (Lang.en) d.en else d.ar, st.dOv == n) { st.dOv = n } }
            }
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

/* room for the status bar, also right after leaving full screen when the phone still reports it as hidden */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.topSafe(): Modifier = windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)

/* dialogs get their own window: re-apply text direction there */
@Composable
fun VLThemeLocal(content: @Composable () -> Unit) = VLTheme(content)

/* tick the lenses, then either flip through them with the arrows or see two of them side by side */
@Composable
fun ComparePicker(st: AppState) {
    fun close() { st.cmpPick = false; st.endPins() }
    Dialog(onDismissRequest = { close() }) { VLThemeLocal { ComparePickerBody(st) { close() } } }
}

@Composable
fun ComparePickerBody(st: AppState, close: () -> Unit) {
    val n = st.pins.size
    Column(Modifier.clip(RoundedCornerShape(26.dp)).background(C.card).border(1.dp, C.line, RoundedCornerShape(26.dp)).padding(16.dp)) {
        Text(L("⚖️ اختار العدسات اللي هتقارن بينها", "⚖️ Pick the lenses to compare"), style = MaterialTheme.typography.titleMedium, color = C.ink)
        Text(if (n < 2) L("علّم على عدستين أو أكتر", "Tick two or more") else L("اخترت $n عدسات", "$n lenses picked"), style = MaterialTheme.typography.bodySmall, color = if (n < 2) C.soft else C.gold)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            st.lenses.forEachIndexed { k, t ->
                val on = k in st.pins
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.gold.copy(alpha = .16f) else C.card2)
                    .border(if (on) 2.dp else 1.dp, if (on) C.gold else C.line, RoundedCornerShape(14.dp)).clickable { st.togglePin(k) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tick(on)
                    Text(t.brand.flag + " " + t.name(), style = MaterialTheme.typography.labelLarge, color = C.ink, modifier = Modifier.weight(1f))
                    Text(t.price(), style = MaterialTheme.typography.labelMedium, color = C.gold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PickAction(L("⛶ قلّب بينهم في ملء الشاشة", "⛶ Flip through in full screen"), n >= 2, true) { st.cmp = -1; close(); st.full = true }
        Spacer(Modifier.height(8.dp))
        PickAction(if (n > 2) L("◫ جنب بعض (لعدستين بس)", "◫ Side by side (two only)") else L("◫ الاتنين جنب بعض", "◫ Side by side"), n == 2, false) { close(); st.cmp = st.pins.first { it != st.i } }
    }
}

@Composable
fun Tick(on: Boolean) {
    Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) C.gold else Color.Transparent).border(1.5.dp, if (on) C.gold else C.soft, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
        if (on) Text("✓", fontSize = 13.sp, lineHeight = 15.sp, color = C.goldInk, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PickAction(text: String, enabled: Boolean, main: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (main && enabled) C.gold else C.card2)
        .border(1.dp, if (enabled) C.gold else C.line, RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (!enabled) C.soft.copy(alpha = .6f) else if (main) C.goldInk else C.ink)
    }
}

/* full screen: every lens on one panel, tick two or more */
@Composable
fun PinPanel(st: AppState, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = 540.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xF20B1128)).border(1.dp, C.gold.copy(alpha = .6f), RoundedCornerShape(20.dp))
        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(L("📌 اختار العدسات اللي هتقارن بينها", "📌 Pick the lenses to compare"), style = MaterialTheme.typography.titleSmall, color = C.ink)
                Text(if (st.shortlist) L("الأسهم هتقلّب بين ${st.pins.size} عدسات بس", "The arrows go round these ${st.pins.size} only") else L("اختار عدستين أو أكتر", "Pick two or more"),
                    style = MaterialTheme.typography.labelSmall, color = if (st.shortlist) C.gold else C.soft)
            }
            Chip(L("كل العدسات", "All lenses"), false) { st.pins.clear(); st.pinMode = false }
            Chip(L("✓ قارن", "✓ Compare"), st.shortlist) { if (st.shortlist) st.endPins() }
        }
        BRANDS.forEachIndexed { b, br ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(br.flag + " " + (if (Lang.en) br.en else br.ar), style = MaterialTheme.typography.labelMedium, color = C.soft, maxLines = 1, modifier = Modifier.width(92.dp))
                st.lenses.withIndex().filter { it.value.b == b }.forEach { (k, t) ->
                    val on = k in st.pins
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.gold.copy(alpha = .2f) else C.card2)
                        .border(if (on) 2.dp else 1.dp, if (on) C.gold else C.line, RoundedCornerShape(14.dp)).clickable { st.togglePin(k) }.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(if (on) C.gold else Color.Transparent).border(1.5.dp, if (on) C.gold else C.soft, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                            if (on) Text("✓", fontSize = 13.sp, lineHeight = 15.sp, color = C.goldInk, fontWeight = FontWeight.Bold)
                        }
                        Column { Text(t.tier(), style = MaterialTheme.typography.labelMedium, color = C.ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.priceNum(), style = MaterialTheme.typography.labelSmall, color = C.gold) }
                    }
                }
            }
        }
    }
}

/* ---------- full screen (landscape) ---------- */
@Composable
fun FullSim(st: AppState, addStart: Boolean = false) {
    var addOpen by remember { mutableStateOf(addStart) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        SimView(st, Modifier.fillMaxSize(), full = true)
        if (st.tint != "none") TintTag(st, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(10.dp))
        if (!st.pinMode) Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).widthIn(max = 620.dp)) { ShortlistBar(st, Modifier.horizontalScroll(rememberScrollState()), price = false) }
        if (st.pinMode) PinPanel(st, Modifier.align(Alignment.BottomCenter).padding(bottom = 66.dp))
        if (st.techOpen && st.techs().size > 1) TechChips(st, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 62.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0B1128)).padding(5.dp))
        if (st.tintOpen) Box(Modifier.align(Alignment.BottomEnd).padding(start = 10.dp, end = 10.dp, bottom = 64.dp).widthIn(max = 380.dp).heightIn(max = 300.dp).verticalScroll(rememberScrollState())) { TintPanel(st) }
        if (addOpen && !st.pinMode) AddOnPanel(st.lens.b, Modifier.align(Alignment.BottomCenter).padding(bottom = 66.dp)) { addOpen = false }
        // controls at the bottom, under the thumbs
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("✕") { st.endPins(); st.full = false }
            Spacer(Modifier.width(8.dp))
            Chip(L("🏷️ المناطق", "🏷️ Zones"), st.zones != 0) { st.zones = if (st.zones == 0) ZFAR or ZMID or ZNEAR else 0 }
            Spacer(Modifier.width(6.dp))
            Chip(L("👁️ عينك", "👁️ Eye"), st.eyeOn) { st.eyeOn = !st.eyeOn; if (st.eyeOn) { st.eyeX = 0f; st.eyeY = -2.4f } else st.swimA = 0f }
            Spacer(Modifier.width(6.dp))
            Chip("🕶️", st.tint != "none" || st.tintOpen) { if (st.pinMode) st.endPins(); addOpen = false; st.tintOpen = !st.tintOpen }
            Spacer(Modifier.width(6.dp)); Chip("💰", AddOn.cur != "none" || addOpen) { if (st.pinMode) st.endPins(); st.tintOpen = false; addOpen = !addOpen }
            // which smart lens is on now; tap to switch between photochromic and Transitions
            if (st.tint != "none") { Spacer(Modifier.width(6.dp))
                Chip(if (st.tint == "gen8") L("✨ ترانزشن", "✨ Gen 8") else L("🌗 فوتو", "🌗 Photo"), true) { st.setTintType(if (st.tint == "gen8") "photo" else "gen8") } }
            if (st.techs().isNotEmpty()) { Spacer(Modifier.width(6.dp)); Chip("⚙️", st.demo != null || st.techOpen) { if (st.techs().size > 1) st.techOpen = !st.techOpen else st.demo = st.techs().first() } }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1128)).border(1.dp, C.line, RoundedCornerShape(50)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(if (Lang.en) "‹" else "›") { st.step(-1) }
                // tapping the price opens the add-ons too
                Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { addOpen = !addOpen }.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(st.lens.name(), style = MaterialTheme.typography.titleSmall, color = C.ink)
                    Text((if (AddOn.cur == "photo") st.lens.price() + L(" شامل فوتو", " incl. photo") else st.lens.priceFull()) + " ▾", style = MaterialTheme.typography.labelSmall, color = C.gold, maxLines = 1)
                }
                IconBtn(if (Lang.en) "›" else "‹") { st.step(1) }
            }
            Spacer(Modifier.weight(1f))
            // the pin sits away from the arrows so a thumb flipping lenses never hits it; gold only while a comparison is set
            Chip("📌", st.shortlist) { if (st.pinMode) st.endPins() else st.startPins() }
            Spacer(Modifier.width(6.dp))
            Chip(L("🔁 المشهد", "🔁 Scene"), false) { val k = SCENES.indexOfFirst { it.first == st.scene }; st.scene = SCENES[(k + 1) % SCENES.size].first }
            Spacer(Modifier.width(6.dp)); val fctx = LocalContext.current; Chip("📷", false, accent = C.red) { LiveLabActivity.open(fctx, st) }
        }
    }
}
