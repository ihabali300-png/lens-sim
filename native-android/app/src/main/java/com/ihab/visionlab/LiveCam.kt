package com.ihab.visionlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.roundToInt

/* live camera: every frame becomes a scene (sharp + two blur levels), the lens is drawn over it */
object Live {
    var scene by mutableStateOf<Scene?>(null)
    var error by mutableStateOf<String?>(null)
    /* the simulator's scene width (grows in full screen), the camera frame is cropped to it */
    @Volatile var sw = G.SW

    fun toScene(src: Bitmap, rot: Int): Scene {
        val w = sw; val swi = w.roundToInt()
        val rw = if (rot % 180 == 0) src.width else src.height; val rh = if (rot % 180 == 0) src.height else src.width
        // landscape frames get a little zoom, like the web version
        val out = coverInto(src, 6 * swi, 540, if (rw > rh) 1.15f else 1f, rot)
        val (b1, b2) = blurChain(out, w)
        return Scene(out, b1, b2, Res.gradQ(G.gx(w)), G.gx(w), w)
    }
}

@Composable
fun LiveFeed(active: Boolean) {
    if (!active) return
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val exec = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        val fut = ProcessCameraProvider.getInstance(ctx)
        fut.addListener({
            try {
                val p = fut.get(); provider = p
                val sel = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(android.util.Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
                val an = ImageAnalysis.Builder().setResolutionSelector(sel)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                @Suppress("DEPRECATION") val disp = (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
                an.targetRotation = disp.rotation
                an.setAnalyzer(exec) { img ->
                    // the phone was turned: tell the camera, and drop this frame because it still has the old direction
                    val now = disp.rotation
                    if (an.targetRotation != now) { an.targetRotation = now; img.close(); return@setAnalyzer }
                    try { val b = img.toBitmap(); val sc = Live.toScene(b, img.imageInfo.rotationDegrees); ContextCompat.getMainExecutor(ctx).execute { Live.scene = sc } } catch (_: Exception) {}
                    img.close()
                }
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, an)
                Live.error = null
            } catch (e: Exception) { Live.error = L("الكاميرا ما اشتغلتش", "Camera didn't start") }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { try { provider?.unbindAll() } catch (_: Exception) {}; exec.shutdown() }
    }
}

fun hasCam(ctx: Context) = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
