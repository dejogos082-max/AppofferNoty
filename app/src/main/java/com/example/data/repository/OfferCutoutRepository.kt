package com.example.data.repository

import android.content.Context
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates admin-confirmed transparent PNG product cutouts:
 * - New cutouts are persisted exclusively via [CloudflareR2MediaRepository] (`r2://<mediaId>`,
 *   storing binaries in private Cloudflare R2 + local cache and ONLY metadata in Firestore).
 * - Preserves full backward-compatible read & restore support for legacy `cutout://<cutoutId>` URIs.
 */
@Singleton
class OfferCutoutRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FirebaseFirestore,
    private val r2MediaRepository: CloudflareR2MediaRepository
) {
    private val fileCache = ConcurrentHashMap<String, File>()
    private val sourceUrlCache = ConcurrentHashMap<String, String>()

    private val cutoutsDir: File
        get() = File(context.filesDir, LOCAL_CUTOUTS_DIR).apply { mkdirs() }

    /**
     * Persists a confirmed transparent PNG cutout through Cloudflare R2 + durable local cache,
     * returning its persistent `r2://<mediaId>` URI (zero binary bytes saved to Firestore).
     */
    suspend fun saveConfirmedCutout(
        previewPngFile: File,
        sourceImageUrl: String
    ): Result<String> {
        return r2MediaRepository.uploadFile(
            file = previewPngFile,
            folder = MediaFolder.PRODUCT_CUTOUTS,
            sourceImageUrl = sourceImageUrl
        ).map { asset -> asset.r2Uri() }
    }

    /**
     * Fast synchronous cache check for both `r2://<id>` and legacy `cutout://<id>` PNGs.
     */
    fun peekCutoutFile(uri: String): File? {
        if (CloudflareR2MediaRepository.isR2Uri(uri)) {
            return r2MediaRepository.peekMediaFile(uri)
        }
        val id = extractLegacyCutoutId(uri) ?: return null
        val mem = fileCache[id]
        if (mem != null && mem.exists() && mem.length() > 0L) return mem
        val disk = File(cutoutsDir, "$id.png")
        if (disk.exists() && disk.length() > 0L) {
            fileCache[id] = disk
            return disk
        }
        return null
    }

    /**
     * Resolves either `r2://<id>` or legacy `cutout://<id>` into a local PNG file.
     */
    suspend fun resolveCutoutFile(uri: String): File? = withContext(Dispatchers.IO) {
        if (CloudflareR2MediaRepository.isR2Uri(uri)) {
            return@withContext r2MediaRepository.resolveMediaFile(uri)
        }
        val id = extractLegacyCutoutId(uri) ?: return@withContext null
        peekCutoutFile(uri)?.let { return@withContext it }

        try {
            val snap = db.collection(COLLECTION_OFFER_CUTOUTS)
                .document(id)
                .get()
                .await()
            if (!snap.exists()) return@withContext null
            val b64 = snap.getString("imageBase64").orEmpty()
            if (b64.isBlank()) return@withContext null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null

            val srcUrl = snap.getString("sourceImageUrl").orEmpty()
            val localFile = writeLocalCutoutCache(id, bytes, srcUrl)
            fileCache[id] = localFile
            if (srcUrl.startsWith("https://")) {
                sourceUrlCache[id] = srcUrl
            }
            localFile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Failed to resolve legacy cutout $id: ${e.message}")
            null
        }
    }

    /**
     * Resolves the original `https://` source image URL associated with a saved `r2://` or `cutout://` image.
     */
    suspend fun resolveOriginalSourceUrl(uri: String): String? = withContext(Dispatchers.IO) {
        if (CloudflareR2MediaRepository.isR2Uri(uri)) {
            return@withContext r2MediaRepository.resolveOriginalSourceUrl(uri)
        }
        val id = extractLegacyCutoutId(uri) ?: return@withContext null
        sourceUrlCache[id]?.takeIf { it.startsWith("https://") }?.let { return@withContext it }

        val metaFile = File(cutoutsDir, "$id.src")
        if (metaFile.exists()) {
            val saved = runCatching { metaFile.readText().trim() }.getOrNull()
            if (!saved.isNullOrBlank() && saved.startsWith("https://")) {
                sourceUrlCache[id] = saved
                return@withContext saved
            }
        }

        try {
            val snap = db.collection(COLLECTION_OFFER_CUTOUTS)
                .document(id)
                .get()
                .await()
            val srcUrl = snap.getString("sourceImageUrl")?.trim().orEmpty()
            if (srcUrl.startsWith("https://")) {
                sourceUrlCache[id] = srcUrl
                runCatching { metaFile.writeText(srcUrl) }
                srcUrl
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun writeLocalCutoutCache(cutoutId: String, pngBytes: ByteArray, sourceUrl: String): File {
        val dir = cutoutsDir
        val outFile = File(dir, "$cutoutId.png")
        FileOutputStream(outFile).use { fos ->
            fos.write(pngBytes)
            fos.flush()
        }
        if (sourceUrl.startsWith("https://")) {
            runCatching { File(dir, "$cutoutId.src").writeText(sourceUrl) }
        }
        return outFile
    }

    companion object {
        private const val TAG = "OfferCutoutRepo"
        private const val COLLECTION_OFFER_CUTOUTS = "offer_cutouts"
        private const val LOCAL_CUTOUTS_DIR = "offer_cutouts"
        const val CUTOUT_SCHEME = "cutout://"
        private val VALID_CUTOUT_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{4,128}$")

        @Volatile
        private var globalInstance: OfferCutoutRepository? = null

        fun attachGlobal(instance: OfferCutoutRepository) {
            globalInstance = instance
        }

        fun isCutoutUri(url: String?): Boolean =
            extractCutoutId(url) != null

        fun extractCutoutId(url: String?): String? =
            CloudflareR2MediaValidator.extractMediaId(url) ?: extractLegacyCutoutId(url)

        private fun extractLegacyCutoutId(url: String?): String? {
            val trimmed = url?.trim().orEmpty()
            if (!trimmed.startsWith(CUTOUT_SCHEME)) return null
            val id = trimmed.removePrefix(CUTOUT_SCHEME)
            return id.takeIf { VALID_CUTOUT_ID_REGEX.matches(it) }
        }

        fun peekGlobalCutoutFile(uri: String): File? =
            globalInstance?.peekCutoutFile(uri)

        suspend fun resolveGlobalCutoutFile(uri: String): File? =
            globalInstance?.resolveCutoutFile(uri)

        suspend fun resolveGlobalSourceUrl(uri: String): String? =
            globalInstance?.resolveOriginalSourceUrl(uri)
    }
}
