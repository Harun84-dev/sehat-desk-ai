package id.sehatdesk.mobile.camera

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import id.sehatdesk.mobile.core.Calc
import java.util.concurrent.Executors

/** Hasil satu "burst" kamera singkat. */
data class BurstResult(
    val frames: Int,            // frame berwajah
    val distCm: Float?,         // median (null bila tak ada wajah)
    val ipdNorm: Float?,        // median IPD/sisi_panjang (untuk kalibrasi)
    val blinkPerMin: Float?,    // perkiraan; null bila wajah <5 detik
)

/**
 * Kamera depan dinyalakan HANYA selama beberapa detik (burst), lalu dimatikan penuh:
 * hemat baterai & RAM, dan indikator kamera Android tidak menyala terus.
 * Gambar tidak disimpan/dikirim; hanya angka (jarak, kedip) yang dipakai.
 */
class FaceSampler(private val ctx: Context, private val owner: LifecycleOwner) {
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.15f).build()
        )
    }
    @Volatile var busy = false; private set

    // akumulator burst (diakses di thread analyzer & main; dilindungi lock)
    private val lock = Any()
    private var dists = ArrayList<Float>(); private var ipds = ArrayList<Float>()
    private var blinks = 0; private var closed = false
    private var firstFaceMs = 0L; private var lastFaceMs = 0L; private var frames = 0
    private var lastFrameMs = 0L

    fun burst(seconds: Int, focalNorm: Float, onDone: (BurstResult) -> Unit) {
        if (busy) return
        busy = true
        synchronized(lock) {
            dists = ArrayList(); ipds = ArrayList(); blinks = 0; closed = false
            firstFaceMs = 0; lastFaceMs = 0; frames = 0; lastFrameMs = 0
        }
        val fut = ProcessCameraProvider.getInstance(ctx)
        fut.addListener({
            try {
                val provider = fut.get()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setResolutionStrategy(
                            ResolutionStrategy(Size(480, 360), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        ).build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(exec) { proxy -> analyze(proxy, focalNorm) }
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                main.postDelayed({
                    provider.unbindAll()          // kamera mati penuh
                    val r = synchronized(lock) { result() }
                    busy = false
                    onDone(r)
                }, seconds * 1000L)
            } catch (e: Exception) {
                busy = false
                onDone(BurstResult(0, null, null, null))
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun analyze(proxy: ImageProxy, focalNorm: Float) {
        val now = System.currentTimeMillis()
        val img = proxy.image
        if (img == null || now - lastFrameMs < 110) { proxy.close(); return }   // maks ~9 fps
        lastFrameMs = now
        val input = InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees)
        val longSide = maxOf(proxy.width, proxy.height)
        detector.process(input)
            .addOnSuccessListener(exec) { faces ->
                val f = faces.maxByOrNull { it.boundingBox.width() } ?: return@addOnSuccessListener
                val l = f.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val r = f.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                val lo = f.leftEyeOpenProbability; val ro = f.rightEyeOpenProbability
                synchronized(lock) {
                    frames++
                    if (firstFaceMs == 0L) firstFaceMs = now
                    lastFaceMs = now
                    if (l != null && r != null) {
                        val ipd = Calc.dist(l.x, l.y, r.x, r.y)
                        ipds += ipd / longSide
                        val d = Calc.distanceCm(ipd, longSide, focalNorm, f.headEulerAngleY)
                        if (!d.isNaN()) dists += d
                    }
                    if (lo != null && ro != null) {
                        val isClosed = lo < 0.4f && ro < 0.4f
                        if (isClosed && !closed) closed = true
                        else if (!isClosed && closed && lo > 0.6f && ro > 0.6f) { closed = false; blinks++ }
                    }
                }
            }
            .addOnCompleteListener(exec) { proxy.close() }
    }

    private fun result(): BurstResult {
        val sec = (lastFaceMs - firstFaceMs) / 1000f
        val blink = if (frames > 0 && sec >= 5f) blinks * 60f / sec else null
        return BurstResult(frames, Calc.median(dists), Calc.median(ipds), blink)
    }

    fun close() { detector.close(); exec.shutdown() }
}
