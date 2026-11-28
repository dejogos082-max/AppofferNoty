package com.example.domain.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.remote.LinkPhotoExtractor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

sealed interface BackgroundRemovalUiState {
    data object Idle : BackgroundRemovalUiState

    data class Processing(
        val sourceUrl: String,
        val progress: Float,
        val stepLabel: String
    ) : BackgroundRemovalUiState

    data class Ready(
        val sourceUrl: String,
        val previewFile: File,
        val width: Int,
        val height: Int,
        val byteSize: Long,
        val usedFallback: Boolean
    ) : BackgroundRemovalUiState

    data class Error(
        val sourceUrl: String,
        val message: String
    ) : BackgroundRemovalUiState
}

data class CloudCutoutPayload(
    val imageBase64: String,
    val pngBytes: ByteArray,
    val width: Int,
    val height: Int
)

/**
 * Pure-Kotlin on-device product cutout algorithm using multi-cluster border modeling,
 * 4-neighbor BFS flood-fill from image edges (preserving interior highlights/whites),
 * and edge-guided alpha feathering.
 */
object LocalBorderCutoutAlgorithm {

    data class MaskResult(
        val argb: IntArray,
        val foregroundFraction: Float,
        val minX: Int,
        val minY: Int,
        val maxX: Int,
        val maxY: Int
    )

    private data class ColorCluster(
        val r: Float,
        val g: Float,
        val b: Float,
        val count: Int
    )

    fun removeBackground(argb: IntArray, width: Int, height: Int): MaskResult {
        val total = width * height
        if (width < 4 || height < 4 || argb.size != total) {
            return MaskResult(argb.copyOf(), 1f, 0, 0, max(0, width - 1), max(0, height - 1))
        }

        // If the source already has real transparent borders, preserve its alpha cleanly.
        var borderTotal = 0
        var borderTransparent = 0
        for (x in 0 until width) {
            borderTotal += 2
            if (((argb[x] ushr 24) and 0xFF) < 28) borderTransparent++
            if (((argb[(height - 1) * width + x] ushr 24) and 0xFF) < 28) borderTransparent++
        }
        for (y in 1 until height - 1) {
            borderTotal += 2
            if (((argb[y * width] ushr 24) and 0xFF) < 28) borderTransparent++
            if (((argb[y * width + (width - 1)] ushr 24) and 0xFF) < 28) borderTransparent++
        }
        if (borderTotal > 0 && borderTransparent.toFloat() / borderTotal >= 0.45f) {
            return computeBoundsAndResult(argb.copyOf(), width, height)
        }

        // 1. Sample 2-pixel perimeter rim to discover dominant background colors.
        val buckets = HashMap<Int, LongArray>() // key -> [sumR, sumG, sumB, count]
        fun addSample(px: Int) {
            val a = (px ushr 24) and 0xFF
            if (a < 32) return
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            val acc = buckets.getOrPut(key) { LongArray(4) }
            acc[0] += r.toLong()
            acc[1] += g.toLong()
            acc[2] += b.toLong()
            acc[3] += 1L
        }

        val rimDepth = min(3, min(width, height) / 8).coerceAtLeast(1)
        for (y in 0 until rimDepth) {
            for (x in 0 until width) {
                addSample(argb[y * width + x])
                addSample(argb[(height - 1 - y) * width + x])
            }
        }
        for (y in rimDepth until height - rimDepth) {
            for (x in 0 until rimDepth) {
                addSample(argb[y * width + x])
                addSample(argb[y * width + (width - 1 - x)])
            }
        }

        val rawClusters = buckets.values
            .sortedByDescending { it[3] }
            .map { acc ->
                val c = acc[3].toFloat().coerceAtLeast(1f)
                ColorCluster(acc[0] / c, acc[1] / c, acc[2] / c, acc[3].toInt())
            }

        // Merge nearby clusters and keep top 3 distinct background tones.
        val bgClusters = mutableListOf<ColorCluster>()
        for (cand in rawClusters) {
            val merged = bgClusters.any { existing ->
                perceptualDist(existing.r, existing.g, existing.b, cand.r, cand.g, cand.b) < 26f
            }
            if (!merged) {
                bgClusters.add(cand)
                if (bgClusters.size >= 3) break
            }
        }
        if (bgClusters.isEmpty()) {
            bgClusters.add(ColorCluster(255f, 255f, 255f, 1))
        }

        // Estimate background uniformity on the perimeter to adapt the tolerance cleanly.
        var distSum = 0.0
        var distCount = 0
        for (x in 0 until width) {
            distSum += minClusterDist(argb[x], bgClusters)
            distSum += minClusterDist(argb[(height - 1) * width + x], bgClusters)
            distCount += 2
        }
        val avgBorderDist = if (distCount > 0) (distSum / distCount).toFloat() else 12f
        val primaryThreshold = (28f + avgBorderDist * 1.15f).coerceIn(30f, 62f)
        val gradientStepLimit = 22f

        // 2. Flood-fill exterior background from borders using a 4-neighbor BFS queue.
        val isBg = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun trySeed(idx: Int) {
            if (isBg[idx]) return
            val px = argb[idx]
            val alpha = (px ushr 24) and 0xFF
            if (alpha < 24 || minClusterDist(px, bgClusters) <= primaryThreshold) {
                isBg[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until width) {
            trySeed(x)
            trySeed((height - 1) * width + x)
        }
        for (y in 1 until height - 1) {
            trySeed(y * width)
            trySeed(y * width + (width - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % width
            val y = idx / width
            val curPx = argb[idx]
            val curR = ((curPx ushr 16) and 0xFF).toFloat()
            val curG = ((curPx ushr 8) and 0xFF).toFloat()
            val curB = (curPx and 0xFF).toFloat()

            fun visitNeighbor(nIdx: Int) {
                if (isBg[nIdx]) return
                val nPx = argb[nIdx]
                val nAlpha = (nPx ushr 24) and 0xFF
                if (nAlpha < 24) {
                    isBg[nIdx] = true
                    queue[tail++] = nIdx
                    return
                }
                val distToBg = minClusterDist(nPx, bgClusters)
                if (distToBg <= primaryThreshold) {
                    val nR = ((nPx ushr 16) and 0xFF).toFloat()
                    val nG = ((nPx ushr 8) and 0xFF).toFloat()
                    val nB = (nPx and 0xFF).toFloat()
                    val localStep = perceptualDist(curR, curG, curB, nR, nG, nB)
                    if (distToBg <= primaryThreshold * 0.72f || localStep <= gradientStepLimit) {
                        isBg[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }

            if (x > 0) visitNeighbor(idx - 1)
            if (x + 1 < width) visitNeighbor(idx + 1)
            if (y > 0) visitNeighbor(idx - width)
            if (y + 1 < height) visitNeighbor(idx + width)
        }

        // 3. Build alpha buffer and apply soft edge-guided feathering on foreground boundary pixels.
        val out = IntArray(total)
        val featherBand = primaryThreshold * 0.55f
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                val px = argb[idx]
                if (isBg[idx]) {
                    out[idx] = 0x00000000
                } else {
                    val origA = (px ushr 24) and 0xFF
                    // Count how many 8-neighbors are background to soften outer contour.
                    var bgNeighbors = 0
                    for (dy in -1..1) {
                        val ny = y + dy
                        if (ny < 0 || ny >= height) continue
                        val nRow = ny * width
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = x + dx
                            if (nx < 0 || nx >= width) continue
                            if (isBg[nRow + nx]) bgNeighbors++
                        }
                    }

                    val finalAlpha = if (bgNeighbors == 0) {
                        origA
                    } else {
                        val dist = minClusterDist(px, bgClusters)
                        val t = ((dist - primaryThreshold * 0.75f) / featherBand).coerceIn(0f, 1f)
                        val smooth = t * t * (3f - 2f * t)
                        val neighborPenalty = (1f - bgNeighbors * 0.085f).coerceIn(0.32f, 1f)
                        (origA * (0.28f + 0.72f * smooth) * neighborPenalty).roundToInt().coerceIn(0, 255)
                    }
                    out[idx] = (finalAlpha shl 24) or (px and 0x00FFFFFF)
                }
            }
        }

        return computeBoundsAndResult(out, width, height)
    }

    private fun computeBoundsAndResult(pixels: IntArray, width: Int, height: Int): MaskResult {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        var fgCount = 0
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val a = (pixels[row + x] ushr 24) and 0xFF
                if (a >= 24) {
                    fgCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val fraction = fgCount.toFloat() / (width * height).coerceAtLeast(1)
        if (maxX < minX || maxY < minY) {
            return MaskResult(pixels, 0f, 0, 0, width - 1, height - 1)
        }
        return MaskResult(pixels, fraction, minX, minY, maxX, maxY)
    }

    private fun minClusterDist(px: Int, clusters: List<ColorCluster>): Float {
        val r = ((px ushr 16) and 0xFF).toFloat()
        val g = ((px ushr 8) and 0xFF).toFloat()
        val b = (px and 0xFF).toFloat()
        var best = Float.MAX_VALUE
        for (c in clusters) {
            val d = perceptualDist(r, g, b, c.r, c.g, c.b)
            if (d < best) best = d
        }
        return best
    }

    private fun perceptualDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        // Weighted perceptual RGB distance (approximates Rec.709 sensitivity)
        return sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db) * 1.732f
    }
}

@Singleton
class LocalBackgroundRemover @Inject constructor(
    @ApplicationContext private val context: Context,
    private val linkPhotoExtractor: LinkPhotoExtractor
) {
    private data class CachedCutout(
        val file: File,
        val width: Int,
        val height: Int,
        val byteSize: Long,
        val usedFallback: Boolean
    )

    private val sessionCache = ConcurrentHashMap<String, CachedCutout>()

    @Volatile
    private var lazySegmenter: SubjectSegmenter? = null

    private val imageHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    @Synchronized
    private fun getOrCreateSegmenter(): SubjectSegmenter {
        return lazySegmenter ?: SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
        ).also { lazySegmenter = it }
    }

    /**
     * Downloads the product photo safely, segments the main subject locally on the device,
     * and exports a genuine transparent PNG preview file without replacing the original image.
     */
    suspend fun removeBackgroundFromUrl(
        imageUrl: String,
        forceReprocess: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BackgroundRemovalUiState.Ready> = withContext(Dispatchers.Default) {
        val normalizedUrl = imageUrl.trim()
        if (!normalizedUrl.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("Use uma imagem válida antes de remover o fundo.")
            )
        }

        val cacheKey = normalizedUrl.lowercase(Locale.US)
        if (!forceReprocess) {
            val cached = sessionCache[cacheKey]
            if (cached != null && cached.file.exists() && cached.file.length() > 0L) {
                return@withContext Result.success(
                    BackgroundRemovalUiState.Ready(
                        sourceUrl = normalizedUrl,
                        previewFile = cached.file,
                        width = cached.width,
                        height = cached.height,
                        byteSize = cached.byteSize,
                        usedFallback = cached.usedFallback
                    )
                )
            }
        }

        var sourceBitmap: Bitmap? = null
        var cutoutBitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null
        try {
            onProgress(0.16f, "Baixando imagem do produto…")
            val rawBytes = downloadImageSafely(normalizedUrl)

            onProgress(0.38f, "Preparando imagem para recorte…")
            sourceBitmap = decodeSafeArgbBitmap(rawBytes, MAX_PROCESSING_DIMENSION)
                ?: throw IllegalStateException("Não foi possível ler esta imagem. Tente escolher outra foto ou manter a original.")

            onProgress(0.62f, "Removendo fundo no aparelho…")
            val segmentationOutcome = runOnDeviceSegmentation(sourceBitmap)
            cutoutBitmap = segmentationOutcome.first
            val usedFallback = segmentationOutcome.second

            onProgress(0.84f, "Gerando recorte com transparência…")
            croppedBitmap = cropToForegroundWithMargin(cutoutBitmap)
            val finalBitmap = croppedBitmap ?: cutoutBitmap

            val outDir = File(context.cacheDir, PREVIEW_CACHE_DIR).apply { mkdirs() }
            pruneOldPreviewFiles(outDir, maxFiles = 18)
            val hash = sha256Short(normalizedUrl)
            val outFile = File(outDir, "cutout_${hash}_${System.currentTimeMillis()}.png")

            FileOutputStream(outFile).use { fos ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                    throw IllegalStateException("Não foi possível gerar o arquivo com transparência.")
                }
                fos.flush()
            }

            val ready = BackgroundRemovalUiState.Ready(
                sourceUrl = normalizedUrl,
                previewFile = outFile,
                width = finalBitmap.width,
                height = finalBitmap.height,
                byteSize = outFile.length(),
                usedFallback = usedFallback
            )
            sessionCache[cacheKey] = CachedCutout(
                file = outFile,
                width = ready.width,
                height = ready.height,
                byteSize = ready.byteSize,
                usedFallback = usedFallback
            )
            onProgress(1f, "Recorte pronto!")
            Result.success(ready)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background removal failed for $normalizedUrl: ${e.message}")
            Result.failure(e)
        } finally {
            if (croppedBitmap != null && croppedBitmap !== cutoutBitmap && !croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }
            if (cutoutBitmap != null && cutoutBitmap !== sourceBitmap && !cutoutBitmap.isRecycled) {
                cutoutBitmap.recycle()
            }
            if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                sourceBitmap.recycle()
            }
        }
    }

    /**
     * Compresses and encodes a confirmed cutout PNG file so it fits reliably within
     * cloud document limits while preserving genuine RGBA transparency.
     */
    suspend fun encodePngForCloudStorage(previewFile: File): Result<CloudCutoutPayload> =
        withContext(Dispatchers.Default) {
            var decoded: Bitmap? = null
            var scaled: Bitmap? = null
            try {
                if (!previewFile.exists() || previewFile.length() <= 0L) {
                    return@withContext Result.failure(
                        IllegalStateException("A imagem recortada não está mais disponível. Toque em Reprocessar.")
                    )
                }

                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                decoded = BitmapFactory.decodeFile(previewFile.absolutePath, opts)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Não foi possível preparar a imagem recortada para salvar.")
                    )

                // Fast path if the original file already fits within cloud size ceiling.
                val rawFileBytes = previewFile.readBytes()
                if (rawFileBytes.size <= MAX_CLOUD_PNG_BYTES &&
                    decoded.width in 16..MAX_PROCESSING_DIMENSION &&
                    decoded.height in 16..MAX_PROCESSING_DIMENSION
                ) {
                    val b64 = Base64.encodeToString(rawFileBytes, Base64.NO_WRAP)
                    if (b64.length <= MAX_CLOUD_BASE64_CHARS) {
                        return@withContext Result.success(
                            CloudCutoutPayload(
                                imageBase64 = b64,
                                pngBytes = rawFileBytes,
                                width = decoded.width,
                                height = decoded.height
                            )
                        )
                    }
                }

                // Step-down dimensions smoothly until real transparent PNG fits cloud payload ceiling.
                val candidateSides = intArrayOf(768, 640, 512, 420, 340, 280)
                for (maxSide in candidateSides) {
                    scaled?.let { if (it !== decoded && !it.isRecycled) it.recycle() }
                    scaled = scaleBitmapPreservingAspect(decoded, maxSide)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    val bytes = baos.toByteArray()
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    if (b64.length <= MAX_CLOUD_BASE64_CHARS && scaled.width >= 16 && scaled.height >= 16) {
                        return@withContext Result.success(
                            CloudCutoutPayload(
                                imageBase64 = b64,
                                pngBytes = bytes,
                                width = scaled.width,
                                height = scaled.height
                            )
                        )
                    }
                }

                Result.failure(
                    IllegalStateException("A imagem recortada ficou muito grande para salvar na nuvem. Tente outra foto ou use a original.")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Falha ao preparar a imagem recortada para salvar.", e)
                )
            } finally {
                if (scaled != null && scaled !== decoded && !scaled.isRecycled) {
                    scaled.recycle()
                }
                if (decoded != null && !decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }

    private suspend fun runOnDeviceSegmentation(source: Bitmap): Pair<Bitmap, Boolean> {
        val width = source.width
        val height = source.height
        val total = width * height
        val pixels = IntArray(total)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // 1. Primary path: On-device ML Kit Subject Segmentation (downloaded on-demand).
        val mlMaskBitmap = tryMlKitSubjectSegmentation(source, pixels, width, height)
        if (mlMaskBitmap != null) {
            return mlMaskBitmap to false
        }

        // 2. Built-in offline local product cutout engine (zero external APIs).
        val fallbackResult = LocalBorderCutoutAlgorithm.removeBackground(pixels, width, height)
        if (fallbackResult.foregroundFraction < 0.02f) {
            throw IllegalStateException(
                "Não foi possível separar o produto do fundo nesta imagem. Você pode tentar outra foto ou manter a original."
            )
        }
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(fallbackResult.argb, 0, width, 0, 0, width, height)
        return out to true
    }

    private suspend fun tryMlKitSubjectSegmentation(
        source: Bitmap,
        sourcePixels: IntArray,
        width: Int,
        height: Int
    ): Bitmap? {
        return try {
            val segmenter = getOrCreateSegmenter()
            val inputImage = InputImage.fromBitmap(source, 0)
            val result = withTimeoutOrNull(18_000L) {
                segmenter.process(inputImage).await()
            } ?: return null

            val maskBuffer = result.foregroundConfidenceMask ?: return null
            maskBuffer.rewind()
            val total = width * height
            if (maskBuffer.remaining() < total) return null

            val outPixels = IntArray(total)
            var opaqueCount = 0
            for (i in 0 until total) {
                val conf = maskBuffer.get().coerceIn(0f, 1f)
                val px = sourcePixels[i]
                val origA = (px ushr 24) and 0xFF
                val alphaFactor = when {
                    conf <= 0.16f -> 0f
                    conf >= 0.72f -> 1f
                    else -> {
                        val t = (conf - 0.16f) / (0.72f - 0.16f)
                        t * t * (3f - 2f * t)
                    }
                }
                val finalA = (origA * alphaFactor).roundToInt().coerceIn(0, 255)
                if (finalA >= 32) opaqueCount++
                outPixels[i] = if (finalA == 0) 0x00000000 else (finalA shl 24) or (px and 0x00FFFFFF)
            }

            val fgRatio = opaqueCount.toFloat() / total.coerceAtLeast(1)
            // Validate that segmentation found a meaningful subject (neither empty nor uncut full frame).
            if (fgRatio < 0.03f || fgRatio > 0.97f) {
                return null
            }

            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPixels, 0, width, 0, 0, width, height)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "Subject segmenter unavailable right now, using local product cutout: ${e.message}")
            null
        }
    }

    private fun cropToForegroundWithMargin(bitmap: Bitmap): Bitmap? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (((pixels[row + x] ushr 24) and 0xFF) >= 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null

        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        val margin = (max(boxW, boxH) * 0.06f).roundToInt().coerceAtLeast(6)

        val cropLeft = (minX - margin).coerceAtLeast(0)
        val cropTop = (minY - margin).coerceAtLeast(0)
        val cropRight = (maxX + margin).coerceAtMost(w - 1)
        val cropBottom = (maxY + margin).coerceAtMost(h - 1)
        val cropW = (cropRight - cropLeft + 1).coerceAtLeast(16)
        val cropH = (cropBottom - cropTop + 1).coerceAtLeast(16)

        if (cropW >= w - 4 && cropH >= h - 4) return null
        return Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropW, cropH)
    }

    private suspend fun downloadImageSafely(initialUrl: String): ByteArray = withContext(Dispatchers.IO) {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            if (!linkPhotoExtractor.isSafePublicHttpsUrl(currentUrl)) {
                throw IllegalStateException(
                    "Esta imagem não pôde ser acessada com segurança. Você pode manter a foto original ou escolher outra."
                )
            }

            val req = Request.Builder()
                .url(currentUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8")
                .build()

            try {
                imageHttpClient.newCall(req).execute().use { resp ->
                    if (resp.code in 300..399) {
                        val location = resp.header("Location")?.trim()
                            ?: throw IllegalStateException("Não foi possível acessar a imagem deste endereço.")
                        currentUrl = URI(currentUrl).resolve(location).toString()
                        redirects++
                        continue
                    }

                    if (resp.code == 401 || resp.code == 403) {
                        throw IllegalStateException(
                            "O site da loja restringiu o acesso direto a esta imagem. Você pode continuar usando a foto original ou escolher outra imagem."
                        )
                    }
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(
                            "Não foi possível baixar a imagem no momento. Você pode tentar novamente ou usar a foto original."
                        )
                    }

                    val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                    val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (contentLength > MAX_DOWNLOAD_BYTES) {
                        throw IllegalStateException(
                            "A imagem é muito grande para o recorte automático. Escolha outra foto ou use a original."
                        )
                    }

                    val body = resp.body
                        ?: throw IllegalStateException("A imagem retornou vazia. Tente outra foto ou mantenha a original.")

                    val bytes = readBoundedBytes(body.byteStream(), MAX_DOWNLOAD_BYTES)
                        ?: throw IllegalStateException(
                            "A imagem excede o limite de tamanho para recorte. Use a foto original ou escolha outra."
                        )

                    val looksLikeImage = contentType.startsWith("image/") || hasImageMagicBytes(bytes)
                    if (!looksLikeImage) {
                        throw IllegalStateException(
                            "O endereço informado não retornou uma imagem válida para recorte. Continue com a foto original."
                        )
                    }
                    return@withContext bytes
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw IllegalStateException("A loja demorou para responder ao baixar a foto. Tente novamente.", e)
            } catch (e: UnknownHostException) {
                throw IllegalStateException("Sem conexão para baixar a foto do produto. Verifique a internet.", e)
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Não foi possível obter esta imagem para recorte. Você pode continuar usando a foto original.",
                    e
                )
            }
        }
        throw IllegalStateException("O link da imagem redirecionou muitas vezes. Use a foto original ou escolha outra.")
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun hasImageMagicBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        val isGif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        return isPng || isJpeg || isWebp || isGif
    }

    private fun decodeSafeArgbBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while ((rawW / sample) > maxDimension * 2 || (rawH / sample) > maxDimension * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        val normalized = if (decoded.width > maxDimension || decoded.height > maxDimension) {
            val resized = scaleBitmapPreservingAspect(decoded, maxDimension)
            if (resized !== decoded) decoded.recycle()
            resized
        } else if (decoded.config != Bitmap.Config.ARGB_8888) {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, true)
            decoded.recycle()
            copy
        } else {
            decoded
        }
        return normalized
    }

    private fun scaleBitmapPreservingAspect(src: Bitmap, maxSide: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = max(w, h)
        if (longest <= maxSide) return src
        val ratio = maxSide.toFloat() / longest.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(16)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(16)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun pruneOldPreviewFiles(dir: File, maxFiles: Int) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size <= maxFiles) return
        files.drop(maxFiles).forEach { runCatching { it.delete() } }
    }

    private fun sha256Short(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "LocalBackgroundRemover"
        private const val PREVIEW_CACHE_DIR = "bg_cutout_preview"
        private const val MAX_REDIRECTS = 5
        private const val MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024
        private const val MAX_PROCESSING_DIMENSION = 1024
        private const val MAX_CLOUD_PNG_BYTES = 490_000
        private const val MAX_CLOUD_BASE64_CHARS = 680_000
    }
}
