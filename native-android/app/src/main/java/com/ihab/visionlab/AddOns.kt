package com.ihab.visionlab

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* What the shown prices include. One choice for the whole app; the price is always one total, never split. */
object AddOn {
    var cur by mutableStateOf("none")
    val KEYS = listOf("none", "gen8", "photo", "tint")
    // SAR, by brand: Korean, Japanese, German. null = not offered
    private val PRICE = mapOf<String, List<Int?>>(
        "gen8" to listOf(null, 500, 600),
        "photo" to listOf(199, 199, 300),
        "tint" to listOf(99, 99, 99),
    )
    fun add(b: Int): Int? = if (cur == "none") 0 else PRICE[cur]?.get(b)
    fun offered(k: String, b: Int) = PRICE[k]?.get(b) != null
    /* the German photochromic is the Dynamic one */
    fun name(k: String = cur, b: Int = -1) = when (k) {
        "gen8" -> L("ترانزشن", "Transitions")
        "photo" -> if (b == 2) L("داينمك فوتوكروميك", "Dynamic photochromic") else L("فوتوكروميك", "Photochromic")
        "tint" -> L("تينت", "Tint")
        else -> L("العدسة فقط", "Lens only")
    }
}

/* price with the chosen add-on inside it; null when this brand doesn't offer it */
fun Lens.total(): Int? = AddOn.add(b)?.let { pr + it }
fun Lens.priceNum(): String = total()?.toString() ?: "—"
fun Lens.price(): String = total()?.let { "$it " + L("ريال", "SAR") } ?: L("غير متوفر", "Not offered")
/* what the price includes, empty for the lens alone */
fun Lens.incl(): String = when {
    AddOn.cur == "none" || total() == null -> ""
    else -> L("شامل ", "incl. ") + AddOn.name(b = b)
}
fun Lens.priceFull(): String = when {
    AddOn.cur == "none" -> price()
    total() == null -> AddOn.name(b = b) + L(" غير متوفر", " not offered")
    else -> price() + " " + incl()
}

/* the add-ons to pick from; tapping the active one takes it off */
@Composable
fun AddOnChoices(b: Int = -1, modifier: Modifier = Modifier, done: () -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AddOn.KEYS.drop(1).forEach { k ->
            val on = AddOn.cur == k; val ok = b < 0 || AddOn.offered(k, b)
            Column(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.gold else C.card2)
                .border(1.dp, if (on) C.gold else C.line, RoundedCornerShape(14.dp)).clickable(enabled = ok || on) { AddOn.cur = if (on) "none" else k; done() }.padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text((if (on) "✓ " else "") + AddOn.name(k), fontSize = 13.sp, fontFamily = Plex, fontWeight = FontWeight.Bold, color = if (on) C.goldInk else if (ok) C.ink else C.dim, maxLines = 1)
                if (!ok) Text(L("غير متوفر", "Not offered"), fontSize = 10.sp, fontFamily = Plex, color = if (on) C.goldInk else C.dim)
            }
        }
    }
}

/* a separate button: tap to choose an add-on, ✕ takes it off and the price goes back to the lens alone */
@Composable
fun AddOnButton(b: Int = -1, modifier: Modifier = Modifier, start: Boolean = false) {
    var open by remember { mutableStateOf(start) }
    val on = AddOn.cur != "none"
    Column(modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(50)).background(if (on) C.gold else Color.Transparent).border(1.5.dp, C.gold, RoundedCornerShape(50))
                .clickable { open = !open }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text((if (on) "✓ " + L("السعر شامل ", "Price incl. ") + AddOn.name(b = b) else L("+ ضيف إضافة للسعر", "+ Add to the price")) + if (open) " ▴" else " ▾",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (on) C.goldInk else C.gold, maxLines = 1)
            }
            if (on) IconBtn("✕") { AddOn.cur = "none"; open = false }
        }
        if (open) AddOnChoices(b, Modifier.padding(top = 8.dp)) { open = false }
    }
}

/* the same choices floating over the picture, for full screen and live */
@Composable
fun AddOnPanel(b: Int, modifier: Modifier = Modifier, close: () -> Unit) {
    Column(modifier.widthIn(max = 380.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xF20B1128)).border(1.dp, C.gold.copy(alpha = .6f), RoundedCornerShape(20.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(L("+ ضيف للسعر", "+ Add to the price"), style = MaterialTheme.typography.titleSmall, color = C.ink, modifier = Modifier.weight(1f))
            if (AddOn.cur != "none") Chip(L("✕ شيل الإضافة", "✕ Remove")) { AddOn.cur = "none"; close() }
        }
        AddOnChoices(b, Modifier.padding(top = 8.dp), close)
    }
}
