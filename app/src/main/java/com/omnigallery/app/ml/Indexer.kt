package com.omnigallery.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.omnigallery.app.data.AppDatabase
import com.omnigallery.app.data.MediaIndexEntity
import com.omnigallery.app.data.MediaItem
import com.omnigallery.app.data.MediaRepository
import com.omnigallery.app.data.Settings
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

/**
 * On-device indexing with ML Kit: image labels, face count, OCR text and a
 * blur score. Everything runs locally; models come from Play services and
 * may download once on first use, after which indexing is fully offline.
 */
class Indexer(private val context: Context) {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build()
    )
    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    )
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun indexItem(item: MediaItem): MediaIndexEntity? {
        if (item.isVideo) {
            return MediaIndexEntity(item.uri.toString(), "video", "", 0, -1.0, System.currentTimeMillis())
        }
        val bitmap = loadDownscaled(item.uri, 640) ?: return null
        val image = InputImage.fromBitmap(bitmap, 0)
        val labels = runCatching {
            labeler.process(image).await().map { it.text.lowercase() }
        }.getOrDefault(emptyList())
        val faces = runCatching { faceDetector.process(image).await().size }.getOrDefault(0)
        val ocr = runCatching {
            textRecognizer.process(image).await().text.lowercase().take(4000)
        }.getOrDefault("")
        val blur = laplacianVariance(bitmap)
        if (!bitmap.isRecycled) bitmap.recycle()
        return MediaIndexEntity(
            uri = item.uri.toString(),
            labels = labels.joinToString(","),
            ocrText = ocr,
            faceCount = faces,
            blurScore = blur,
            indexedAtMs = System.currentTimeMillis(),
        )
    }

    private fun loadDownscaled(uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }

    /** Higher = sharper. Values under ~80 usually look blurry at thumbnail size. */
    private fun laplacianVariance(bitmap: Bitmap): Double {
        val w = minOf(bitmap.width, 160)
        val h = minOf(bitmap.height, 160)
        if (w < 3 || h < 3) return -1.0
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small != bitmap) small.recycle()
        fun gray(p: Int): Double {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            return 0.299 * r + 0.587 * g + 0.114 * b
        }
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val lap = 4 * gray(pixels[i]) - gray(pixels[i - 1]) - gray(pixels[i + 1]) -
                    gray(pixels[i - w]) - gray(pixels[i + w])
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return -1.0
        val mean = sum / count
        return abs(sumSq / count - mean * mean)
    }
}

class IndexWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = Settings(applicationContext)
        if (!settings.indexingEnabled) return Result.success()
        val dao = AppDatabase.get(applicationContext).dao()
        val items = MediaRepository(applicationContext).loadAll()
        val done = dao.indexedUris().toHashSet()
        val indexer = Indexer(applicationContext)
        var processed = 0
        for (item in items) {
            if (isStopped) break
            if (item.uri.toString() in done) continue
            runCatching { indexer.indexItem(item) }.getOrNull()?.let { dao.upsertIndex(it) }
            // Yield periodically so indexing stays battery-friendly.
            if (++processed % 25 == 0) kotlinx.coroutines.delay(200)
        }
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<IndexWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "omnigallery-index", ExistingWorkPolicy.KEEP, request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork("omnigallery-index")
        }
    }
}
