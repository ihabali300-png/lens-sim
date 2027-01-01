package com.ihab.visionlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

/* four equal cells on one line, so no choice hides off screen */
@Composable
fun AddOnRow(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(L("💰 السعر شامل الإضافة", "💰 Price including"), style = MaterialTheme.typography.labelSmall, color = C.soft, modifier = Modifier.padding(bottom = 4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AddOn.KEYS.forEach { k ->
                val on = AddOn.cur == k
                Box(Modifier.weight(if (k == "photo") 1.25f else if (k == "tint") .75f else 1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50)).background(if (on) C.gold else C.card2)
                    .border(1.dp, if (on) C.gold else C.line, RoundedCornerShape(50)).clickable { AddOn.cur = k }.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(AddOn.name(k), fontSize = 12.sp, fontFamily = Plex, fontWeight = FontWeight.Bold, color = if (on) C.goldInk else C.ink, maxLines = 1)
                }
            }
        }
    }
}

/* the same choice as a small menu, for full screen */
@Composable
fun AddOnMenu(open: Boolean, close: () -> Unit) {
    DropdownMenu(open, close, Modifier.background(C.card)) {
        AddOn.KEYS.forEach { k ->
            DropdownMenuItem({ Text((if (AddOn.cur == k) "✓ " else "") + (if (k == "none") "" else L("مع ", "With ")) + AddOn.name(k), style = MaterialTheme.typography.labelLarge, color = if (AddOn.cur == k) C.gold else C.ink) },
                onClick = { AddOn.cur = k; close() })
        }
    }
}
