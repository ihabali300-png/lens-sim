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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        val st = AppState(applicationContext)
        setContent { VLTheme { App(st) } }
    }
}

/* the whole app's state: which lens, which screen, the prescription and the lens position */
class AppState(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("vl", Context.MODE_PRIVATE)
    var home by mutableStateOf(true)
    var sv by mutableStateOf(false)
    var i by mutableIntStateOf(7)
    var cmp by mutableIntStateOf(-1)
    var zones by mutableStateOf(false)
    var scene by mutableStateOf("office")
    var rx by mutableStateOf(Rx())
    var gx by mutableFloatStateOf(80f)
    var gy by mutableFloatStateOf(45f)
    var full by mutableStateOf(false)
    var finder by mutableStateOf(false)
    var loss by mutableStateOf<Pair<Int, Int>?>(null)
    var card by mutableStateOf(false)
    var rec by mutableStateOf<Pair<Boolean, Int>?>(null)
    var cmpPick by mutableStateOf(false)

    init {
        Lang.load(ctx); Res.init(ctx)
        Lang.en = prefs.getBoolean("en", false)
    }
    val lenses get() = if (sv) LENS_SV else LENS_PAL
    val lens get() = lenses[i]
    fun setLang(en: Boolean) { Lang.en = en; prefs.edit().putBoolean("en", en).apply() }
    fun open(sv: Boolean) {
        this.sv = sv; i = if (sv) 4 else 7; cmp = -1; zones = false; rec = null; home = false
        gx = 80f; gy = 45f
    }
    fun simP(scene: String = this.scene) = SimP(sv, lens, if (cmp >= 0) lenses[cmp] else lens, rx, gx, gy, scene, zones, split = cmp >= 0)
    /* the tier just below a lens: same brand first, else the closest cheaper one */
    fun lowerOf(k: Int): Int {
        val t = lenses[k]; val same = lenses.filter { it.b == t.b }; val p = same.indexOf(t)
        if (p > 0) return lenses.indexOf(same[p - 1])
        var r = -1; lenses.forEachIndexed { n, x -> if (x.pr < t.pr && (r < 0 || x.pr > lenses[r].pr)) r = n }
        return r
    }
    val showLossTag get() = rec?.let { (m, k) -> m == sv && lens.pr < lenses[k].pr } ?: false
}

@Composable
fun App(st: AppState) {
    val act = LocalContext.current as? Activity
    // full screen: landscape and no system bars, even with rotation lock on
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
    BackHandler(enabled = !st.home) {
        when {
            st.loss != null -> st.loss = null
            st.card -> st.card = false
            st.finder -> st.finder = false
            st.full -> st.full = false
            else -> st.home = true
        }
    }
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
        AnimatedVisibility(st.card, enter = fadeIn(), exit = fadeOut()) { CardScreen(st) }
    }
}
