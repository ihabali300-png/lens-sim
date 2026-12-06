package com.ihab.visionlab

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class Fx {
    @Test fun fx() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val st = AppState(ctx).apply { open(false); scene = "car"; i = 6 }
        val sc = Res.scene(ctx, "car")
        File("build/screens").mkdirs()
        for (k in listOf("none", "hard", "dust", "clean", "fog", "ar", "blue", "uv")) {
            val on = LAYERS.associate { it.k to (it.k != k) }
            val n = dayState(st.lens, on, 0).n
            val ds = dayState(st.lens, on, System.currentTimeMillis() - (45000L / n * .6f).toLong())
            val b = Bitmap.createBitmap(784, 340, Bitmap.Config.ARGB_8888)
            paintFX(b, sc, st, { kk -> intensity(st.lens, LAYERS.first { it.k == kk }, on) }, .7f, st.lens, ds)
            File("build/screens/fx-$k.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
