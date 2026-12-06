package com.ihab.visionlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
    @Test fun mainPal() { val s = st(); s.zones = true; shot("02-main-pal") { MainScreen(s) } }
    @Test fun mainSv() { val s = st(true); shot("03-main-sv") { MainScreen(s) } }
    @Test fun compare() { val s = st(); s.cmp = 4; shot("04-compare") { MainScreen(s) } }
    @Test fun finder() { val s = st(); shot("05-finder") { FinderScreen(s) } }
    @Test fun loss() { val s = st(); shot("06-loss") { LossScreen(s, 1, 0) } }
    @Test fun card() { val s = st(); shot("07-card") { CardScreen(s) } }
    @Test fun english() { val s = st(en = true); s.zones = true; shot("08-main-en") { MainScreen(s) } }
    @Test fun lossSv() { val s = st(true, true); shot("09-loss-sv-en") { LossScreen(s, 4, 3) } }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun full() { val s = st(); s.zones = true; shot("10-full") { FullSim(s) } }
}
