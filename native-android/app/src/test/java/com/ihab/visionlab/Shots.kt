package com.ihab.visionlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class Shots {
    private fun st(sv: Boolean = false, en: Boolean = false) = AppState(ApplicationProvider.getApplicationContext()).apply { open(sv); setLang(en) }
    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { VLTheme { Box(Modifier.fillMaxSize().background(C.bgGrad)) { content() } } }

    @Test fun home() { val s = st(); s.home = true; shot("01-home") { HomeScreen(s) } }
    @Test fun mainPal() { val s = st(); s.zones = 7; shot("02-main-pal") { MainScreen(s) } }
    @Test fun mainSv() { val s = st(true); shot("03-main-sv") { MainScreen(s) } }
    @Test fun compare() { val s = st(); s.cmp = 4; shot("04-compare") { MainScreen(s) } }
    @Test fun finder() { val s = st(); shot("05-finder") { FinderScreen(s) } }
    @Test fun loss() { val s = st(); shot("06-loss") { LossScreen(s, 1, 0) } }
    @Test fun card() { val s = st(); shot("07-card") { CardScreen(s) } }
    @Test fun english() { val s = st(en = true); s.zones = 7; shot("08-main-en") { MainScreen(s) } }
    @Test fun eye() { val s = st(); s.eyeOn = true; s.eyeX = 22f; s.eyeY = -6f; s.swimA = 1f; shot("11-eye") { MainScreen(s) } }
    @Test fun tint() { val s = st(); s.scene = "door"; s.gx = 110f; s.setTintType("gen8"); s.dk = .6f; s.tintOpen = true; shot("12-tint") { MainScreen(s) } }
    @Test fun cmpCard() { val s = st(); s.cmp = 4; shot("13-cmpcard") { CompareCard(s) } }
    @Test fun frameRx() { val s = st(); s.frame = "round"; s.fsize = "L"; s.rx = Rx(-4f, -1.5f, 90, 2f, on = true, idx = 1.6f); s.peek = true; shot("14-frame-rx") { MainScreen(s) } }
    @Test fun demoStraight0() { val s = st(true); s.i = 2; s.demo = "straight"; s.demoM = 0f; s.dOv = 0; shot("17-straight-0") { MainScreen(s) } }
    @Test fun demoStraight1() { val s = st(true); s.i = 2; s.demo = "straight"; s.demoM = 1f; shot("18-straight-1") { MainScreen(s) } }
    @Test fun demoThin() { val s = st(true); s.i = 3; s.demo = "thin"; s.demoM = 1f; shot("19-thin") { MainScreen(s) } }
    @Test fun demoEyes() { val s = st(true); s.i = 2; s.demo = "eyes"; s.demoM = 0f; shot("20-eyes") { MainScreen(s) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun fullDemo() { val s = st(true); s.i = 3; s.demo = "straight"; s.demoM = 0f; s.dOv = 0; s.techOpen = true; shot("21-full-demo") { FullSim(s) } }
    @Test fun pinPick() { val s = st(); s.pinMode = true; s.togglePin(1); s.togglePin(3); shot("22-pin-pick") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(C.bg).padding(12.dp)) { LensPicker(s) } } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun pinFullPick() { val s = st(); s.i = 1; s.startPins(); s.togglePin(3); s.togglePin(7); shot("25-pin-full-pick") { FullSim(s) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun pinFullTint() { val s = st(); s.i = 7; s.setTintType("gen8"); s.tintOpen = false; shot("26-pin-full-tint") { FullSim(s) } }
    @Test fun pinDialog() { val s = st(); s.i = 1; s.pins.add(1); s.togglePin(3); s.togglePin(7); shot("27-pin-dialog") { Box(Modifier.background(C.bg).padding(16.dp)) { ComparePickerBody(s) {} } } }
    @Test fun pinSplit() { val s = st(); s.togglePin(1); s.togglePin(3); s.i = 1; s.cmp = 3; s.step(1); assert(s.i == 3 && s.cmp == 1) }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun labUi() { val s = LabState(listOf(1, 3, 8), 2f); s.sel = 3; s.dist = 2; s.fps = 30; shot("28-lab") { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) { LabUi(s) {} } } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun labSv() = with("gen8") { val s = LabState(listOf(0, 3, 5), 0f, sv = true, sph = -2f, sel0 = 2); s.split = true; s.fps = 30; shot("32-lab-sv") { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) { LabUi(s) {} } } }
    @Test fun labSvUniforms() { val s = LabState(listOf(0, 5), 0f, sv = true, sph = 3f); s.split = true; val u = labU(s); assert(u.sv && u.split && u.rc[0] == 12f && u.rc[1] == 23f && u.warp < 0f && u.add == 0f) }
    private fun with(k: String, f: () -> Unit) { AddOn.cur = k; try { f() } finally { AddOn.cur = "none" } }
    @Test fun addOnMath() {
        val want = mapOf("none" to listOf(0, 0, 0), "gen8" to listOf(null, 500, 600), "photo" to listOf(199, 199, 300), "tint" to listOf(99, 99, 99))
        want.forEach { (k, w) -> with(k) { (LENS_SV + LENS_PAL).forEach { t -> assert(t.total() == w[t.b]?.let { t.pr + it }) { "$k ${t.en} ${t.total()}" } } } }
        with("gen8") { assert(LENS_SV.last().total() == 2200) { "${LENS_SV.last().total()}" } }
    }
    @Test fun addOnMain() = with("gen8") { val s = st(true); s.i = 5; shot("40-add-pick") { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { LensPicker(s); LensDetails(s, s.lens) } } }
    @Test fun addOnOc() = with("gen8") { val s = st(true); s.i = 0; shot("41-add-oc") { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { LensPicker(s); LensDetails(s, s.lens) } } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun addOnFull() = with("photo") { val s = st(); s.i = 7; shot("42-add-full") { FullSim(s, true) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun addOnFullTint() = with("photo") { val s = st(); s.i = 7; s.setTintType("gen8"); s.tintOpen = false; shot("46-add-full-tint") { FullSim(s) } }
    @Test fun addOnBtn() { val s = st(true); s.i = 0; shot("48-add-btn") { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) { LensPicker(s); AddOnButton(0, start = true); AddOnButton(2, start = true) } } }
    @Test fun addOnEn() = with("photo") { val s = st(true, true); s.i = 5; shot("47-add-en") { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { LensPicker(s); LensDetails(s, s.lens) } } }
    @Test fun addOnCard() = with("gen8") { val s = st(true); s.i = 5; shot("43-add-card") { CardScreen(s) } }
    @Test fun addOnCmp() = with("gen8") { val s = st(true); s.i = 5; s.cmp = 0; shot("44-add-cmp") { CompareCard(s) } }
    @Test fun addOnLoss() = with("photo") { val s = st(); shot("45-add-loss") { LossScreen(s, 7, 4) } }
    @Test fun labHeader() { shot("29-lab-header") { MainScreen(st()) } }
    @Test fun labTilt() {
        var d = 0; val seen = listOf(0f, -30f, -45f, -30f, -25f, -10f).map { d = tiltTarget(it, d); d }
        assert(seen == listOf(0, 0, 2, 2, 2, 0)) { "$seen" }
    }
    @Test fun cmpZones() { val s = st(); s.open(true); s.i = 2; s.cmp = 0; shot("30-cmp") { CompareCard(s) } }
    @Test @Config(qualifiers = "w384dp-h854dp-xxhdpi") fun coatTiles() { org.robolectric.RuntimeEnvironment.setFontScale(1.2f); val s = st(true); s.i = 4; shot("31-coats") { LensDetails(s, s.lenses[4]) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun pinOrder() {
        val s = st(); listOf(6, 2, 4, 0, 3, 1).forEach { s.togglePin(it) }
        assert(s.pins.toList() == listOf(0, 1, 2, 3, 4, 6)) { s.pins.toList() }
        s.i = 2; s.step(1); assert(s.i == 3) // Optima -> Premier, although Premier is cheaper
        shot("50-pin-order") { FullSim(s) }
        shot("51-live-order") { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) { LabUi(LabState(s.pins.toList(), 2f)) {} } }
    }
    @Test fun pinLogic() { val s = st(); s.i = 1; s.startPins(); s.endPins(); assert(s.pins.isEmpty())
        s.startPins(); s.togglePin(3); s.togglePin(7); s.togglePin(5); s.endPins(); val seen = (1..8).map { s.step(1); s.i }.toSet(); assert(seen == setOf(1, 3, 5, 7)) { "$seen" } }
    @Test fun pinBar() { val s = st(); s.togglePin(1); s.togglePin(3); s.togglePin(7); s.i = 3; shot("23-pin-bar") { MainScreen(s) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun pinFull() { val s = st(); s.togglePin(1); s.togglePin(3); s.togglePin(7); s.i = 3; shot("24-pin-full") { FullSim(s) } }
    @Test fun lens3d() { val s = st(); shot("15-3d") { Lens3DScreen(s) } }
    @Test fun lossSv() { val s = st(true, true); shot("09-loss-sv-en") { LossScreen(s, 4, 3) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun fullTint() { val s = st(); s.scene = "door"; s.gx = 110f; s.setTintType("photo"); s.dk = .4f; s.tintOpen = true; shot("16-full-tint") { FullSim(s) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun full() { val s = st(); s.zones = 7; shot("10-full") { FullSim(s) } }
}
