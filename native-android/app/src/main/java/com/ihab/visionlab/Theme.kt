package com.ihab.visionlab

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.util.regex.Pattern

object C {
    val bg = Color(0xFF0B1128)
    val bg2 = Color(0xFF101839)
    val card = Color(0xFF141D42)
    val card2 = Color(0xFF1B2654)
    val line = Color(0xFF2B3874)
    val ink = Color(0xFFEFF2FF)
    val soft = Color(0xFFA7B1DA)
    val dim = Color(0xFF7782B0)
    val gold = Color(0xFFE8C46A)
    val gold2 = Color(0xFFC9973A)
    val goldInk = Color(0xFF231A04)
    val green = Color(0xFF2ECC71)
    val red = Color(0xFFFF6B5A)
    val orange = Color(0xFFFF8A3D)
    val blue = Color(0xFF6CB6FF)
    val violet = Color(0xFFB9A3FF)
    val goldGrad = Brush.linearGradient(listOf(Color(0xFFF6DC95), Color(0xFFE8C46A), Color(0xFFC9973A)))
    val bgGrad = Brush.verticalGradient(listOf(Color(0xFF111A40), Color(0xFF0B1128), Color(0xFF080D20)))
}

val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_bold, FontWeight.Bold),
)

private val scheme = darkColorScheme(
    primary = C.gold, onPrimary = C.goldInk,
    primaryContainer = C.card2, onPrimaryContainer = C.ink,
    secondary = C.blue, onSecondary = C.bg,
    background = C.bg, onBackground = C.ink,
    surface = C.card, onSurface = C.ink,
    surfaceVariant = C.card2, onSurfaceVariant = C.soft,
    surfaceContainer = C.card, surfaceContainerHigh = C.card2, surfaceContainerLow = C.card, surfaceContainerHighest = C.card2,
    outline = C.line, outlineVariant = C.line,
    error = C.red, onError = Color.White,
)

private fun ts(w: FontWeight, s: Int, lh: Int = (s * 1.5).toInt()) = TextStyle(fontFamily = Plex, fontWeight = w, fontSize = s.sp, lineHeight = lh.sp)
private val type = Typography(
    displaySmall = ts(FontWeight.Bold, 30, 40),
    headlineMedium = ts(FontWeight.Bold, 25, 34),
    headlineSmall = ts(FontWeight.Bold, 22, 30),
    titleLarge = ts(FontWeight.Bold, 19, 27),
    titleMedium = ts(FontWeight.Bold, 16, 23),
    titleSmall = ts(FontWeight.Bold, 14, 20),
    bodyLarge = ts(FontWeight.Normal, 16, 25),
    bodyMedium = ts(FontWeight.Normal, 14, 22),
    bodySmall = ts(FontWeight.Normal, 12, 18),
    labelLarge = ts(FontWeight.Bold, 15, 20),
    labelMedium = ts(FontWeight.Medium, 13, 18),
    labelSmall = ts(FontWeight.Medium, 11, 15),
)

@Composable
fun VLTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type) {
        CompositionLocalProvider(LocalLayoutDirection provides if (Lang.en) LayoutDirection.Ltr else LayoutDirection.Rtl) { content() }
    }
}

/* Arabic is the source language; English swaps whole phrases (same dictionary the web version used) */
object Lang {
    var en by mutableStateOf(false)
    private var dict: Map<String, String> = emptyMap()
    private var rx: Pattern? = null
    private val cache = HashMap<String, String>()
    fun load(ctx: Context) {
        if (dict.isNotEmpty()) return
        try {
            val o = JSONObject(ctx.assets.open("en.json").bufferedReader().readText())
            val m = HashMap<String, String>()
            o.keys().forEach { m[it] = o.getString(it) }
            EXTRA_EN.forEach { (k, v) -> m[k] = v }
            dict = m
            val keys = m.keys.sortedByDescending { it.length }.joinToString("|") { Pattern.quote(it) }
            rx = Pattern.compile("(?<![\\u0621-\\u064A])($keys)(?![\\u0621-\\u064A])")
        } catch (_: Exception) {}
    }
    fun tr(s: String): String {
        if (!en || s.isEmpty()) return s
        cache[s]?.let { return it }
        val p = rx ?: return s
        val m = p.matcher(s); val sb = StringBuffer()
        while (m.find()) m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(dict[m.group(1)] ?: m.group(1)))
        m.appendTail(sb)
        val r = sb.toString().replace('،', ',').replace('؟', '?')
        cache[s] = r; return r
    }
}

/* pick the Arabic or English wording of a UI label */
fun L(ar: String, en: String) = if (Lang.en) en else ar
fun tr(s: String) = Lang.tr(s)

private val EXTRA_EN = mapOf(
    "تقنية NeoAdapt: العدسة تتكيّف مع عاداتك ووضعيتك" to "NeoAdapt: the lens adapts to your habits and posture",
    "سطح محسوب: العدسة أنحف وأخف، والأطراف أوضح من السفريك." to "Computed surface: a thinner, lighter lens with clearer edges than spherical.",
    "الوجهان محسوبان: وضوح أكبر على الأطراف، وعدسة أنحف وأكثر تسطّحاً." to "Both surfaces computed: clearer edges and a thinner, flatter lens.",
    "انتقال ناعم دون أن تشعر" to "Smooth transition you won't notice",
    "تتكيّف مع عاداتك ووضعيتك" to "Adapts to your habits and posture",
    "تقاوم البقع والبصمات" to "Resists stains and smudges",
    "تصميم تقليدي: الأطراف أسمك، والتشويش على الأطراف يزيد مع المقاسات العالية." to "Traditional design: thicker edges, and side blur grows with higher prescriptions.",
    "ثبات الرؤية أثناء المشي والقيادة" to "Stable vision while walking and driving",
    "راحة أكبر أمام الشاشات" to "More comfort in front of screens",
    "راحة طوال اليوم أمام الشاشات" to "All-day comfort in front of screens",
    "عدسة أنحف وأكثر تسطّحاً" to "Thinner, flatter lens",
    "عدسة أنحف وأوضح على الأطراف" to "Thinner lens, clearer at the sides",
    "عدسة نظيفة دائماً" to "Always-clean lens",
    "وضوح حاد حتى الأطراف" to "Sharp clarity to the edges",
    "وضوح كامل حتى أطراف العدسة" to "Full clarity to the lens edges",
    "تركيز فوري دون إجهاد" to "Instant focus without strain",
    "حدة الوضوح" to "Sharpness",
    "وضوح الأطراف" to "Edge clarity",
    "راحة الشاشة" to "Screen comfort",
    "خفة ونحافة" to "Light & thin",
    "سواقة بالليل" to "Night driving",
    "صناعة كورية" to "Made in Korea",
    "صناعة ألمانية" to "Made in Germany",
)
