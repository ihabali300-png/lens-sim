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

/* live camera: every frame becomes a scene (sharp + two blur levels), the lens is drawn over it */
object Live {
    var scene by mutableStateOf<Scene?>(null)
    var error by mutableStateOf<String?>(null)
    /* no depth from the camera: far at the top of the picture, near at the bottom */
    private val q = FloatArray(G.GX * G.GY) { val j = it / G.GX; val v = (j + .5f) / G.GY * G.SH; val t = ((v - 25f) / 60f).coerceIn(0f, 1f); t * t * (3 - 2 * t) }

    fun toScene(src: Bitmap, rot: Int): Scene {
        // turn the frame upright, then crop the middle to the simulator's 16:9
        val w = src.width; val h = src.height
        val rw = if (rot % 180 == 0) w else h; val rh = if (rot % 180 == 0) h else w
        val cw: Int; val ch: Int
        if (rw / rh.toFloat() > 16f / 9f) { ch = rh; cw = (rh * 16f / 9f).toInt() } else { cw = rw; ch = (rw * 9f / 16f).toInt() }
        val out = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        val m = Matrix()
        m.postTranslate(-w / 2f, -h / 2f); m.postRotate(rot.toFloat())
        val s = maxOf(960f / rw, 540f / rh)
        m.postScale(s, s); m.postTranslate(480f, 270f)
        c.drawBitmap(src, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val b1 = Res.blur(Bitmap.createScaledBitmap(out, 320, 180, true), 3)
        val b2 = Res.blur(Bitmap.createScaledBitmap(out, 128, 72, true), 3)
        return Scene(out, b1, b2, q)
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
                an.setAnalyzer(exec) { img ->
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
