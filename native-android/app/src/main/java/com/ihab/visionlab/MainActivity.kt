package com.ihab.visionlab

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.exp
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        val st = AppState(applicationContext)
        setContent { VLTheme { App(st) } }
    }
}

/* smart (photochromic) lenses: how dark they get and how fast */
data class Tint(val ar: String, val en: String, val fact: String, val max: Float, val rest: Float, val tOn: Float, val tOff: Float, val cols: List<Triple<String, String, Long>>)
/* numbers from the makers' published figures:
   Transitions Signature GEN 8: category 3 outdoors (about 18% light through = ~82% dark), activates in about 35 s,
   fades back to clear in under 5 minutes, fully clear indoors.
   standard photochromic: about category 2 outdoors, darkens over a minute or two, clears slowly (about 10 minutes)
   and keeps a light tint indoors. Times are real seconds; the ⏩ button speeds them up for the demo. */
val TINTS = linkedMapOf(
    "photo" to Tint("فوتوكروميك", "Photochromic", "أقصى غمقان حوالي 55% (فئة 2) · بيغمق في دقيقة لدقيقتين · بيصفى في حوالي 10 دقايق وبيفضل فيه لون خفيف جوه", .55f, .08f, 40f, 300f,
        listOf(Triple("رمادي", "Grey", 0xFF6A6660), Triple("بني", "Brown", 0xFF8A6440), Triple("أخضر", "Green", 0xFF5E7058))),
    "gen8" to Tint("ترانزشن Gen 8", "Transitions Gen 8", "بيغمق لحد فئة 3 (حوالي 82%) في حوالي 35 ثانية · بيصفى في أقل من 5 دقايق · صافي تماماً جوه", .82f, 0f, 15f, 110f,
        listOf(Triple("رمادي", "Grey", 0xFF2C2F34), Triple("بني", "Brown", 0xFF5A3418), Triple("أخضر", "Green", 0xFF1F4229), Triple("ياقوتي", "Ruby", 0xFF7A1F3D), Triple("سافير", "Sapphire", 0xFF2F7FC4))))

/* Brillmann technology demos */
data class Tech(val n: String, val m: String, val s: String, val d: Long)
val TECH = linkedMapOf(
    "fieldmax" to Tech("فيلد ماكس", "مجال أوسع", "وانت ماشي ولافف راسك، الوضوح ماشي معاك", 7000),
    "pathvision" to Tech("باث فيجن", "من غير تمايل", "انتقال ناعم من غير ما الدنيا تتهز حواليك", 7000),
    "neoadapt" to Tech("نيو أدابت", "بتتعود عليك", "انت مش هتتعود على العدسة، العدسة هي اللي هتتعود عليك", 8000),
    "freeform" to Tech("فري فورم", "نقطة بنقطة", "كل نقطة في العدسة محسوبة لعينك", 6500),
    // lens design demos (aspheric and double aspheric)
    "straight" to Tech("الخط المستقيم", "أطراف من غير تعويج", "على الجناب العدسة السفريك بتعوّج الخطوط، والتصميم المحسوب بيفردها", 7000),
    "thin" to Tech("جنب العدسة", "أرفع وأفلت", "نفس المقاس، بس العدسة المحسوبة أفلت وأرفع على الأطراف", 7000),
    "eyes" to Tech("عينك في عيون الناس", "عين بحجمها الطبيعي", "السفريك بيصغّر عينك أو بيكبّرها في عيون الناس، والتصميم المحسوب بيقلل ده", 7000))

class PenStroke(val path: Path, val color: Color)

/* the whole app's state: which lens, which screen, the prescription and the lens position */
class AppState(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("vl", Context.MODE_PRIVATE)
    var home by mutableStateOf(true)
    var sv by mutableStateOf(false)
    var i by mutableIntStateOf(7)
    var cmp by mutableIntStateOf(-1)
    var zones by mutableIntStateOf(0)
    var scene by mutableStateOf("office")
    var rx by mutableStateOf(Rx())
    var gx by mutableFloatStateOf(80f)
    var gy by mutableFloatStateOf(45f)
    var full by mutableStateOf(false)
    var finder by mutableStateOf(false)
    var loss by mutableStateOf<Pair<Int, Int>?>(null)
    var card by mutableStateOf(false)
    var cmpCard by mutableStateOf(false)
    var rec by mutableStateOf<Pair<Boolean, Int>?>(null)
    var cmpPick by mutableStateOf(false)
    var view3d by mutableStateOf(false)
    // interactive modes
    var frame by mutableStateOf("rect")
    var fsize by mutableStateOf("M")
    var dOv by mutableIntStateOf(-1)
    var noLens by mutableStateOf(false)
    var peek by mutableStateOf(false)
    var eyeOn by mutableStateOf(false)
    var eyeX by mutableFloatStateOf(0f)
    var eyeY by mutableFloatStateOf(-2.4f)
    var swimA by mutableFloatStateOf(0f)
    var swimPh by mutableFloatStateOf(0f)
    var tint by mutableStateOf("none")
    var tcol by mutableIntStateOf(0)
    var dk by mutableFloatStateOf(0f)
    var ever = false
    var sun by mutableStateOf("auto")
    var spd by mutableIntStateOf(5)
    var tintOpen by mutableStateOf(false)
    var techOpen by mutableStateOf(false)
    var pen by mutableStateOf(false)
    var penColor by mutableStateOf(Color(0xFFFF3B4E))
    val strokes = mutableStateListOf<PenStroke>()
    var demo by mutableStateOf<String?>(null)
    var demoT by mutableFloatStateOf(0f)
    var demoLab by mutableStateOf("")
    var demoM by mutableFloatStateOf(0f)
    var ffP by mutableFloatStateOf(-1f)
    var ffA by mutableFloatStateOf(0f)

    init {
        Lang.load(ctx); Res.init(ctx)
        Lang.en = prefs.getBoolean("en", false)
        frame = prefs.getString("frame", "rect") ?: "rect"; fsize = prefs.getString("fsize", "M") ?: "M"
    }
    val lenses get() = if (sv) LENS_SV else LENS_PAL
    val lens get() = lenses[i]
    /* comparison shortlist: 2 or 3 lenses picked by the user; the arrows then go round these only */
    val pins = androidx.compose.runtime.mutableStateListOf<Int>()
    var pinMode by mutableStateOf(false)
    val shortlist get() = pins.size >= 2
    /* kept by brand (Korean, Japanese, German), then by price inside each brand */
    fun togglePin(k: Int) { if (k in pins) pins.remove(k) else { pins.add(k); pins.sortWith(compareBy({ lenses[it].b }, { lenses[it].pr })) } }
    /* open the picking mode with the lens on screen already ticked */
    fun startPins() { if (pins.isEmpty()) pins.add(i); tintOpen = false; techOpen = false; pinMode = true }
    /* one lens alone is not a comparison, so it is dropped */
    fun endPins() { pinMode = false; if (pins.size < 2) pins.clear() else if (i !in pins) i = pins.first() }
    fun step(d: Int) {
        val was = i
        if (shortlist) { val ord = pins.toList(); val p = ord.indexOf(i); i = ord[if (p < 0) 0 else (p + d + ord.size) % ord.size] }
        else i = (i + d + lenses.size) % lenses.size
        if (cmp == i) cmp = was // side by side: swap, never the same lens twice
    }
    fun setLang(en: Boolean) { Lang.en = en; prefs.edit().putBoolean("en", en).apply() }
    fun setFrame(f: String? = null, s: String? = null) { f?.let { frame = it }; s?.let { fsize = it }; prefs.edit().putString("frame", frame).putString("fsize", fsize).apply() }
    fun open(sv: Boolean) {
        this.sv = sv; i = if (sv) 4 else 7; cmp = -1; pins.clear(); pinMode = false; zones = 0; rec = null; home = false; dOv = -1
        gx = 80f; gy = 45f; eyeOn = false; noLens = false
    }
    val basicIdx get() = lenses.indexOfFirst { it.b == 0 }
    fun simP(scene: String = this.scene): SimP {
        val a = if (peek) lenses[basicIdx] else lens
        val tc = TINTS[tint]?.cols?.getOrNull(tcol)?.third?.toInt() ?: 0
        return SimP(sv, a, if (cmp >= 0 && !peek) lenses[cmp] else a, rx, gx, gy, scene, zones, noLens, split = cmp >= 0 && !peek,
            frame = frame, fsize = fsize, dOv = if (peek) -1 else dOv, tint = tc, dk = dk, tintLine = tint != "none" && (scene == "live" || scene == "photo" || scene == "door"),
            eyeX = if (eyeOn) eyeX else Float.NaN, eyeY = eyeY, swimA = swimA, swimPh = swimPh,
            peekName = if (peek) L("👓 عدسة عادية: ", "👓 Basic lens: ") + lenses[basicIdx].name() else if (demo != null) demoLab else null, ffP = ffP, ffA = ffA, demoK = demo, demoM = demoM)
    }
    /* the tier just below a lens: same brand first, else the closest cheaper one */
    fun lowerOf(k: Int): Int {
        val t = lenses[k]; val same = lenses.filter { it.b == t.b }; val p = same.indexOf(t)
        if (p > 0) return lenses.indexOf(same[p - 1])
        var r = -1; lenses.forEachIndexed { n, x -> if (x.pr < t.pr && (r < 0 || x.pr > lenses[r].pr)) r = n }
        return r
    }
    val showLossTag get() = rec?.let { (m, k) -> m == sv && lens.pr < lenses[k].pr } ?: false
    /* which technology demos this lens has (Brillmann only) */
    fun techs(): List<String> {
        val t = lens
        // aspheric and double aspheric lenses: the design demos
        val des = if (t.d == 1 || t.d == 2) listOf("straight", "thin", "eyes") else emptyList()
        if (t.b != 2) return des
        val k = lenses.filter { it.b == 2 }.indexOf(t)
        val br = if (sv) (if (k == 2) listOf("freeform") else emptyList()) else listOf(listOf("fieldmax"), listOf("pathvision"), listOf("neoadapt", "freeform")).getOrElse(k) { emptyList() }
        return br + des
    }
    /* how much sun the smart lens is getting now */
    fun exposure(): Float {
        if (tint == "none") return 0f
        if (sun == "sun") return 1f
        if (sun == "shade") return 0f
        val hw = 26f * (FSIZE[fsize]?.third ?: 1f) * G.K
        return when (scene) { "live", "photo", "door" -> ((gx + hw - G.SW / 2) / (2 * hw)).coerceIn(0f, 1f); "car" -> .12f; else -> 0f }
    }
    fun tintTarget(): Float { val t = TINTS[tint] ?: return 0f; val e = exposure(); if (e > .5f) ever = true; return maxOf(t.max * e, if (ever) t.rest else 0f) }
    fun setTintType(t: String) { tint = t; tcol = tcol.coerceAtMost(maxOf(0, (TINTS[t]?.cols?.size ?: 1) - 1)); dk = 0f; ever = false }
    /* eye mode: move the eye inside the lens, the sides swim while it moves */
    fun eyeMove(dxu: Float, dyu: Float) {
        val lw = 26f * (FSIZE[fsize]?.third ?: 1f) * G.K * .95f; val lh = lw * (FRAMES[frame]?.h ?: .69f)
        eyeX = (eyeX + dxu).coerceIn(-lw, lw); eyeY = (eyeY + dyu).coerceIn(-lh, lh)
        val (d, _) = eyeInfo(simP())
        val dk = listOf(1f, .72f, .5f, .31f)[lens.d]
        val blur = (d / 4f).coerceIn(0f, 1f); val s = (if (sv) blur * .6f else .25f + blur) * dk
        val dist = kotlin.math.hypot(dxu, dyu)
        swimA = maxOf(swimA, (s * minOf(1f, dist / 1.5f) * 1.8f).coerceIn(0f, 1.8f)); swimPh += dist * .5f
    }
}

@Composable
fun App(st: AppState) {
    val act = LocalContext.current as? Activity
    DisposableEffect(st.full) {
        act?.let { a ->
            val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
            if (st.full) {
                a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                c.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {}
    }
    // swim settles down after the eye stops
    LaunchedEffect(st.eyeOn) {
        while (isActive && st.eyeOn) { delay(16); if (st.demo == null) { if (st.swimA > .01f) { st.swimA *= .9f; st.swimPh += .22f } else st.swimA = 0f } }
    }
    // smart lens darkening / clearing over time
    LaunchedEffect(st.tint) {
        var last = System.nanoTime()
        while (isActive && st.tint != "none") {
            delay(33)
            val now = System.nanoTime(); val dt = ((now - last) / 1e9f).coerceAtMost(.5f) * st.spd; last = now
            val t = TINTS[st.tint] ?: break
            val tg = st.tintTarget(); val tau = if (tg > st.dk) t.tOn else t.tOff
            st.dk += (tg - st.dk) * (1 - exp(-dt / tau))
        }
        if (st.tint == "none") st.dk = 0f
    }
    // technology demos
    LaunchedEffect(st.demo) {
        val k = st.demo ?: return@LaunchedEffect
        val tech = TECH[k]!!
        val si = st.i; val sgx = st.gx; val sgy = st.gy; val sdo = st.dOv; val scmp = st.cmp; val seye = st.eyeOn
        st.cmp = -1
        val mine = st.lens.name(); val t0 = System.nanoTime(); val half = tech.d / 2000f
        while (isActive) {
            delay(16)
            val t = (System.nanoTime() - t0) / 1e9f; val tt = t * 1000 / tech.d; st.demoT = tt
            if (tt >= 1) break
            val on = t >= half; val base = L("عدسة عادية", "Basic lens")
            when (k) {
                "fieldmax" -> { st.i = if (on) si else st.basicIdx; st.demoLab = if (on) "✓ $mine" else base; st.gx = sgx + sin(t * 2.2f) * 16 }
                "pathvision" -> { st.i = if (on) si else st.basicIdx; st.demoLab = if (on) "✓ $mine" else base; st.swimA = if (on) .3f else 1.5f; st.swimPh = t * 6.5f; st.gx = sgx + sin(t * 3.2f) * 3 }
                "neoadapt" -> {
                    st.i = if (on) si else st.basicIdx; st.demoLab = if (on) "✓ $mine" else base
                    val ph = (t % half) / half; val dy = if (ph < .35f) 8 - 24 * (ph / .35f) else -16f
                    val dx = if (ph < .35f) 0f else sin((ph - .35f) / .65f * Math.PI.toFloat() * 2) * 11
                    st.eyeOn = true; st.eyeX = dx * G.K; st.eyeY = -(dy + 3) * G.K
                }
                "straight", "thin", "eyes" -> {
                    // first half: the same lens made spherical, then it turns into its real design
                    val m = ((t - half) / .5f).coerceIn(0f, 1f); st.demoM = m * m * (3 - 2 * m)
                    st.dOv = if (m < .5f) 0 else -1
                    val dn = if (st.lens.d == 2) L("دبل أسفريك", "Double aspheric") else L("أسفريك", "Aspheric")
                    st.demoLab = if (m < .5f) L("🔵 لو كانت سفريك", "🔵 If it were spherical") else "✓ $mine · $dn"
                    if (k == "straight") st.gx = sgx + sin(t * 1.6f) * 6
                }
                "freeform" -> {
                    val sw = minOf(1f, t / (half * 1.2f)); st.dOv = if (sw < 1) 0 else -1
                    st.demoLab = if (sw < 1) L("🔄 بيتحسب نقطة بنقطة…", "🔄 Calculating point by point…") else "✓ $mine · FreeForm"
                    st.ffP = sw; st.ffA = if (t > half * 1.2f) maxOf(0f, 1 - (t - half * 1.2f) / 1.2f) else 1f
                }
            }
        }
        st.i = si; st.gx = sgx; st.gy = sgy; st.dOv = sdo; st.cmp = scmp; st.eyeOn = seye
        st.swimA = 0f; st.ffP = -1f; st.ffA = 0f; st.demoM = 0f; st.demo = null
    }
    BackHandler(enabled = !st.home) {
        when {
            st.loss != null -> st.loss = null
            st.pinMode -> st.endPins()
            st.view3d -> st.view3d = false
            st.card -> st.card = false
            st.cmpCard -> st.cmpCard = false
            st.finder -> st.finder = false
            st.full -> st.full = false
            else -> st.home = true
        }
    }
    val ctx = LocalContext.current
    LiveFeed(st.scene == "live" && hasCam(ctx))
    Box(Modifier.fillMaxSize().background(C.bgGrad)) {
        AnimatedContent(targetState = when { st.home -> 0; st.full -> 2; else -> 1 }, label = "screen",
            transitionSpec = { fadeIn() togetherWith fadeOut() }) { s ->
            when (s) {
                0 -> HomeScreen(st)
                2 -> FullSim(st)
                else -> MainScreen(st)
            }
        }
        AnimatedVisibility(st.finder, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) { FinderScreen(st) }
        AnimatedVisibility(st.loss != null, enter = slideInVertically { it / 3 } + fadeIn(), exit = fadeOut()) { st.loss?.let { (h, l) -> LossScreen(st, h, l) } }
        AnimatedVisibility(st.view3d, enter = slideInVertically { it / 3 } + fadeIn(), exit = fadeOut()) { Lens3DScreen(st) }
        AnimatedVisibility(st.card, enter = fadeIn(), exit = fadeOut()) { CardScreen(st) }
        AnimatedVisibility(st.cmpCard, enter = fadeIn(), exit = fadeOut()) { CompareCard(st) }
    }
}
