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
class CardShots {
    @Test fun cards() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        File("build/screens").mkdirs()
        val st = AppState(ctx).apply { open(true); setLang(false) }
        for ((n, i) in listOf("sig" to 4, "elite" to 2, "oc" to 0)) {
            st.i = i
            val b = drawCard(ctx, st)
            File("build/screens/card-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val cb = drawCompare(ctx, st, 4, 2)
        File("build/screens/card-compare.png").outputStream().use { cb.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
