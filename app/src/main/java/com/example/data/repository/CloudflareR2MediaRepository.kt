package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.remote.RemoteConfigRepository
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Virtual R2 bucket folder organization for `appoffer-media`.
 */
enum class MediaFolder(
    val pathPrefix: String,
    val idPrefix: String,
    val label: String,
    val userScoped: Boolean
) {
    PRODUCT_CUTOUTS("products/cutouts", "cut", "Recortes de Produtos", false),
    PRODUCT_PHOTOS("products/photos", "prd", "Fotos de Produtos", false),
    USER_PROFILES("profiles", "prf", "Fotos de Perfil", true),
    AI_MEDIA("ai-media", "aim", "Mídias IA", true),
    ADMIN_ATTACHMENTS("admin/attachments", "adm", "Anexos Admin", false);

    companion object {
        fun fromPathPrefix(raw: String?): MediaFolder =
            entries.firstOrNull { it.pathPrefix == raw } ?: PRODUCT_PHOTOS
    }
}

/**
 * Metadata-only Firestore representation of an object stored in private Cloudflare R2 (`appoffer-media`).
 * Binary bytes are NEVER stored in Firestore.
 */
data class MediaAssetRecord(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val bucket: String = CloudflareR2MediaRepository.BUCKET_NAME,
    val objectKey: String = "",
    val folder: String = MediaFolder.PRODUCT_PHOTOS.pathPrefix,
    val mimeType: String = "image/png",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val sourceImageUrl: String = "",
    val deliveryUrl: String = "",
    val syncStatus: String = CloudflareR2MediaRepository.SYNC_STATUS_LOCAL_PENDING,
    val active: Boolean = true,
    val ownerUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun r2Uri(): String = "${CloudflareR2MediaRepository.R2_SCHEME}${mediaId.ifBlank { id }}"
    fun folderEnum(): MediaFolder = MediaFolder.fromPathPrefix(folder)
    fun isSyncedToR2(): Boolean = syncStatus == CloudflareR2MediaRepository.SYNC_STATUS_R2
}

/**
 * Pure validation & key-building utilities for Cloudflare R2 media (unit-testable on JVM).
 */
object CloudflareR2MediaValidator {
    const val R2_SCHEME = "r2://"
    const val MAX_IMAGE_BYTES = 5 * 1024 * 1024 // 5 MB
    const val MAX_DOCUMENT_BYTES = 10 * 1024 * 1024 // 10 MB

    private val VALID_MEDIA_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{4,128}$")

    fun isR2Uri(uri: String?): Boolean = extractMediaId(uri) != null

    fun extractMediaId(uri: String?): String? {
        val trimmed = uri?.trim().orEmpty()
        if (!trimmed.startsWith(R2_SCHEME)) return null
        val id = trimmed.removePrefix(R2_SCHEME)
        return id.takeIf { VALID_MEDIA_ID_REGEX.matches(it) }
    }

    fun detectMimeFromMagicBytes(bytes: ByteArray): String? {
        if (bytes.size < 12) return null

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }

        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }

        // WEBP: RIFF....WEBP
        if (bytes[0] == 0x52.toByte() &&
            bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() &&
            bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() &&
            bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() &&
            bytes[11] == 0x50.toByte()
        ) {
            return "image/webp"
        }

        // PDF: %PDF-
        if (bytes[0] == 0x25.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() &&
            bytes[3] == 0x46.toByte() &&
            bytes[4] == 0x2D.toByte()
        ) {
            return "application/pdf"
        }

        return null
    }

    fun extensionForMime(mimeType: String): String? = when (mimeType.lowercase()) {
        "image/png" -> "png"
        "image/jpeg" -> "jpg"
        "image/webp" -> "webp"
        "application/pdf" -> "pdf"
        else -> null
    }

    fun validatePayload(bytes: ByteArray, folder: MediaFolder): Result<String> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Arquivo vazio não pode ser enviado."))
        }
        val detectedMime = detectMimeFromMagicBytes(bytes)
            ?: return Result.failure(
                IllegalArgumentException("Formato de arquivo não suportado. Use PNG, JPEG, WEBP ou PDF.")
            )
        if (detectedMime == "application/pdf" && folder != MediaFolder.ADMIN_ATTACHMENTS) {
            return Result.failure(
                IllegalArgumentException("Documentos PDF só são permitidos em anexos administrativos.")
            )
        }
        val maxBytes = if (detectedMime == "application/pdf") MAX_DOCUMENT_BYTES else MAX_IMAGE_BYTES
        if (bytes.size > maxBytes) {
            val mb = maxBytes / (1024 * 1024)
            return Result.failure(
                IllegalArgumentException("Arquivo excede o limite máximo de ${mb} MB.")
            )
        }
        return Result.success(detectedMime)
    }

    fun buildObjectKey(folder: MediaFolder, ownerUid: String, mediaId: String, mimeType: String): String {
        val ext = extensionForMime(mimeType)
            ?: throw IllegalArgumentException("Tipo MIME não suportado: $mimeType")
        val safeUid = ownerUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(128)
        return if (folder.userScoped) {
            "${folder.pathPrefix}/$safeUid/$mediaId.$ext"
        } else {
            "${folder.pathPrefix}/$mediaId.$ext"
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sanitizeWorkerBaseUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
        if (!trimmed.startsWith("https://")) return null
        if (trimmed.length < 12 || trimmed.length > 260) return null
        return trimmed
    }
}

/**
 * Unified Media Storage Repository backed by private Cloudflare R2 (`appoffer-media`) via the
 * secure Cloudflare Worker gateway + durable local cache + metadata-only Firestore registry (`/media_assets`).
 *
 * Security & Privacy:
 * - Zero Cloudflare API tokens or S3 credentials exist anywhere in the Android app.
 * - Reads (`GET /media/object/:key`) work without login for active media delivery.
 * - Writes, uploads, listing, and deletions require a verified Firebase Auth ID token.
 * - Firestore stores ONLY metadata & references — never binary file bytes.
 */
@Singleton
class CloudflareR2MediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val okHttpClient: OkHttpClient,
    private val remoteConfigRepository: RemoteConfigRepository
) {
    private val localFileCache = ConcurrentHashMap<String, File>()
    private val sourceUrlCache = ConcurrentHashMap<String, String>()
    private val missingMediaTimestamps = ConcurrentHashMap<String, Long>()
    private val inFlightResolutions = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<File?>>()
    private val resolverScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    private val mediaCacheDir: File
        get() = File(context.filesDir, LOCAL_MEDIA_CACHE_DIR).apply { mkdirs() }

    fun activeWorkerBaseUrl(): String? {
        // Prefer the endpoint baked into the current app build so stale Remote Config
        // cannot silently keep the app pointed at a retired Worker.
        val buildUrl = CloudflareR2MediaValidator.sanitizeWorkerBaseUrl(
            BuildConfig.R2_MEDIA_WORKER_URL
        )
        if (buildUrl != null) return buildUrl

        return CloudflareR2MediaValidator.sanitizeWorkerBaseUrl(
            remoteConfigRepository.flags.value.r2MediaWorkerUrl
        )
    }

    /**
     * Uploads a local file to private Cloudflare R2 (via Worker when configured) + caches locally
     * + persists metadata-only record in Firestore `/media_assets/{mediaId}`.
     */
    suspend fun uploadFile(
        file: File,
        folder: MediaFolder,
        sourceImageUrl: String = ""
    ): Result<MediaAssetRecord> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Arquivo local inválido ou inexistente."))
        }
        val bytes = runCatching { file.readBytes() }.getOrElse {
            return@withContext Result.failure(IllegalStateException("Não foi possível ler o arquivo selecionado.", it))
        }
        uploadBytes(bytes = bytes, folder = folder, sourceImageUrl = sourceImageUrl)
    }

    /**
     * Reads a zero-permission Photo Picker / SAF [Uri] safely via ContentResolver, validates its
     * magic bytes and size, uploads to Cloudflare R2 + caches locally, and saves metadata in Firestore.
     */
    suspend fun uploadContentUri(
        uri: Uri,
        folder: MediaFolder,
        sourceImageUrl: String = ""
    ): Result<MediaAssetRecord> = withContext(Dispatchers.IO) {
        val maxRead = if (folder == MediaFolder.ADMIN_ATTACHMENTS) {
            CloudflareR2MediaValidator.MAX_DOCUMENT_BYTES + 1
        } else {
            CloudflareR2MediaValidator.MAX_IMAGE_BYTES + 1
        }
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxRead) {
                        throw IllegalArgumentException("Arquivo excede o tamanho máximo permitido.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: throw IllegalStateException("Não foi possível abrir o arquivo selecionado.")
        }.getOrElse { return@withContext Result.failure(it) }

        uploadBytes(bytes = bytes, folder = folder, sourceImageUrl = sourceImageUrl)
    }

    /**
     * Core upload pipeline:
     * 1. Requires authenticated Firebase user.
     * 2. Validates binary magic bytes & size limits.
     * 3. Generates unique ID, virtual object key, and SHA-256 hash.
     * 4. Writes durable local cache file immediately.
     * 5. Uploads binary to private Cloudflare R2 via Worker with Firebase ID Token + retry backoff.
     * 6. Stores ONLY metadata & references in Firestore `/media_assets/{mediaId}`.
     */
    suspend fun uploadBytes(
        bytes: ByteArray,
        folder: MediaFolder,
        sourceImageUrl: String = ""
    ): Result<MediaAssetRecord> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
            ?: return@withContext Result.failure(
                IllegalStateException("É necessário entrar na conta para enviar arquivos.")
            )

        val validatedMime = CloudflareR2MediaValidator.validatePayload(bytes, folder)
            .getOrElse { return@withContext Result.failure(it) }
        val ext = CloudflareR2MediaValidator.extensionForMime(validatedMime)
            ?: return@withContext Result.failure(IllegalArgumentException("Tipo MIME inválido."))

        val mediaId = "${folder.idPrefix}_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val defaultObjectKey = CloudflareR2MediaValidator.buildObjectKey(folder, user.uid, mediaId, validatedMime)
        val sha256 = CloudflareR2MediaValidator.sha256Hex(bytes)
        val safeSourceUrl = sourceImageUrl.trim()
            .takeIf { it.startsWith("https://") }
            ?.take(600)
            .orEmpty()

        // Step A: Write durable local cache immediately
        val cachedFile = writeLocalCacheFile(mediaId, ext, bytes, safeSourceUrl)
        localFileCache[mediaId] = cachedFile
        if (safeSourceUrl.isNotBlank()) {
            sourceUrlCache[mediaId] = safeSourceUrl
        }

        // Step B: Upload binary to private R2 via Cloudflare Worker (when endpoint is configured)
        var finalObjectKey = defaultObjectKey
        var deliveryUrl = ""
        var syncStatus = SYNC_STATUS_LOCAL_PENDING

        val workerBaseUrl = activeWorkerBaseUrl()
        if (workerBaseUrl != null) {
            val idToken = runCatching { user.getIdToken(false).await()?.token }.getOrNull()
            if (!idToken.isNullOrBlank()) {
                val workerResult = uploadToWorkerWithRetry(
                    workerBaseUrl = workerBaseUrl,
                    firebaseIdToken = idToken,
                    mediaId = mediaId,
                    folder = folder,
                    mimeType = validatedMime,
                    bytes = bytes
                )
                workerResult.onSuccess { response ->
                    finalObjectKey = response.objectKey.ifBlank { defaultObjectKey }
                    deliveryUrl = response.deliveryUrl
                    syncStatus = SYNC_STATUS_R2
                }.onFailure { err ->
                    Log.d(TAG, "R2 Worker upload deferred to local pending sync: ${err.message}")
                }
            }
        }

        // Step C: Save ONLY metadata & reference in Firestore /media_assets/{mediaId}
        val path = "$COLLECTION_MEDIA_ASSETS/$mediaId"
        try {
            val payload = mapOf(
                "mediaId" to mediaId,
                "bucket" to BUCKET_NAME,
                "objectKey" to finalObjectKey,
                "folder" to folder.pathPrefix,
                "mimeType" to validatedMime,
                "sizeBytes" to bytes.size.toLong(),
                "sha256" to sha256,
                "sourceImageUrl" to safeSourceUrl,
                "deliveryUrl" to deliveryUrl,
                "syncStatus" to syncStatus,
                "active" to true,
                "ownerUid" to user.uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_MEDIA_ASSETS)
                .document(mediaId)
                .set(payload)
                .await()

            Result.success(
                MediaAssetRecord(
                    id = mediaId,
                    mediaId = mediaId,
                    bucket = BUCKET_NAME,
                    objectKey = finalObjectKey,
                    folder = folder.pathPrefix,
                    mimeType = validatedMime,
                    sizeBytes = bytes.size.toLong(),
                    sha256 = sha256,
                    sourceImageUrl = safeSourceUrl,
                    deliveryUrl = deliveryUrl,
                    syncStatus = syncStatus,
                    active = true,
                    ownerUid = user.uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(
                IllegalStateException("Não foi possível registrar os metadados da mídia na nuvem.", e)
            )
        }
    }

    /**
     * Strictly O(1) memory-only cache lookup for `r2://<mediaId>` files.
     * Safe to invoke synchronously during Compose scroll composition (zero disk I/O on Main Thread).
     */
    fun peekMediaFile(r2Uri: String): File? {
        val mediaId = CloudflareR2MediaValidator.extractMediaId(r2Uri) ?: return null
        return localFileCache[mediaId]
    }

    /**
     * Returns true if this `r2://<mediaId>` recently failed resolution within the negative-cache TTL,
     * preventing duplicate Firestore/network lookups during grid recycling.
     */
    fun isKnownMissing(r2Uri: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val mediaId = CloudflareR2MediaValidator.extractMediaId(r2Uri) ?: return true
        val failedAt = missingMediaTimestamps[mediaId] ?: return false
        if (nowMillis - failedAt <= NEGATIVE_CACHE_TTL_MS) return true
        missingMediaTimestamps.remove(mediaId)
        return false
    }

    private fun lookupDiskCacheFile(mediaId: String): File? {
        val mem = localFileCache[mediaId]
        if (mem != null && mem.exists() && mem.length() > 0L) return mem
        for (ext in SUPPORTED_EXTENSIONS) {
            val disk = File(mediaCacheDir, "$mediaId.$ext")
            if (disk.exists() && disk.length() > 0L) {
                localFileCache[mediaId] = disk
                missingMediaTimestamps.remove(mediaId)
                return disk
            }
        }
        return null
    }

    /**
     * Resolves an `r2://<mediaId>` URI into a local cached file on [Dispatchers.IO]
     * with in-flight deduplication and TTL negative caching.
     */
    suspend fun resolveMediaFile(r2Uri: String): File? = withContext(Dispatchers.IO) {
        val mediaId = CloudflareR2MediaValidator.extractMediaId(r2Uri) ?: return@withContext null
        lookupDiskCacheFile(mediaId)?.let { return@withContext it }
        if (isKnownMissing(r2Uri)) return@withContext null

        inFlightResolutions[mediaId]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = resolverScope.async {
            try {
                resolveMediaFileNetwork(mediaId)
            } finally {
                inFlightResolutions.remove(mediaId)
            }
        }
        val previous = inFlightResolutions.putIfAbsent(mediaId, deferred)
        if (previous != null) {
            deferred.cancel()
            return@withContext previous.await()
        }

        val resolved = deferred.await()
        if (resolved == null) {
            missingMediaTimestamps[mediaId] = System.currentTimeMillis()
        } else {
            missingMediaTimestamps.remove(mediaId)
        }
        resolved
    }

    private suspend fun resolveMediaFileNetwork(mediaId: String): File? {
        return try {
            val snap = db.collection(COLLECTION_MEDIA_ASSETS)
                .document(mediaId)
                .get()
                .await()
            if (!snap.exists()) return null

            val asset = snap.toObject(MediaAssetRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return null

            if (asset.sourceImageUrl.startsWith("https://")) {
                sourceUrlCache[mediaId] = asset.sourceImageUrl
            }

            val downloadUrl = asset.deliveryUrl.takeIf { it.startsWith("https://") }
                ?: activeWorkerBaseUrl()?.let { base ->
                    if (asset.objectKey.isNotBlank()) "$base/media/object/${asset.objectKey}" else null
                }
                ?: return null

            val downloaded = downloadFromWorkerWithRetry(downloadUrl) ?: return null
            val ext = CloudflareR2MediaValidator.extensionForMime(asset.mimeType) ?: "bin"
            val saved = writeLocalCacheFile(mediaId, ext, downloaded, asset.sourceImageUrl)
            localFileCache[mediaId] = saved
            saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Media resolve fallback for $mediaId: ${e.message}")
            null
        }
    }

    /**
     * Resolves the original `https://` source photo URL associated with an `r2://<mediaId>` asset.
     */
    suspend fun resolveOriginalSourceUrl(r2Uri: String): String? = withContext(Dispatchers.IO) {
        val mediaId = CloudflareR2MediaValidator.extractMediaId(r2Uri) ?: return@withContext null
        sourceUrlCache[mediaId]?.takeIf { it.startsWith("https://") }?.let { return@withContext it }

        val srcFile = File(mediaCacheDir, "$mediaId.src")
        if (srcFile.exists()) {
            val saved = runCatching { srcFile.readText().trim() }.getOrNull()
            if (!saved.isNullOrBlank() && saved.startsWith("https://")) {
                sourceUrlCache[mediaId] = saved
                return@withContext saved
            }
        }

        try {
            val snap = db.collection(COLLECTION_MEDIA_ASSETS).document(mediaId).get().await()
            val src = snap.getString("sourceImageUrl")?.trim().orEmpty()
            if (src.startsWith("https://")) {
                sourceUrlCache[mediaId] = src
                runCatching { srcFile.writeText(src) }
                src
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Observes all media asset metadata records for the Admin dashboard.
     */
    fun observeAllMediaAssetsAdmin(adminUid: String): Flow<List<MediaAssetRecord>> = flow {
        require(adminUid.isNotBlank())
        emitAll(
            db.collection(COLLECTION_MEDIA_ASSETS)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MediaAssetRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, COLLECTION_MEDIA_ASSETS)
                    }
                    throw error
                }
        )
    }

    /**
     * Retries uploading any locally cached `LOCAL_PENDING` assets once the Cloudflare Worker endpoint is live.
     */
    suspend fun syncPendingUploads(): Result<Int> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Faça login para sincronizar mídias com o R2."))
        val workerBaseUrl = activeWorkerBaseUrl()
            ?: return@withContext Result.failure(
                IllegalStateException("Configure R2_MEDIA_WORKER_URL (ou Remote Config r2_media_worker_url) para sincronizar com o Cloudflare R2.")
            )
        val idToken = runCatching { user.getIdToken(false).await()?.token }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Sessão de autenticação expirada."))

        try {
            val pendingSnap = db.collection(COLLECTION_MEDIA_ASSETS)
                .whereEqualTo("syncStatus", SYNC_STATUS_LOCAL_PENDING)
                .get()
                .await()
            val pending = pendingSnap.toObjects(MediaAssetRecord::class.java)
            var syncedCount = 0

            for (asset in pending) {
                val localFile = lookupDiskCacheFile(asset.mediaId) ?: continue
                val bytes = runCatching { localFile.readBytes() }.getOrNull() ?: continue
                val uploadRes = uploadToWorkerWithRetry(
                    workerBaseUrl = workerBaseUrl,
                    firebaseIdToken = idToken,
                    mediaId = asset.mediaId,
                    folder = asset.folderEnum(),
                    mimeType = asset.mimeType,
                    bytes = bytes
                )
                uploadRes.onSuccess { workerResp ->
                    db.collection(COLLECTION_MEDIA_ASSETS)
                        .document(asset.mediaId)
                        .update(
                            mapOf(
                                "deliveryUrl" to workerResp.deliveryUrl,
                                "syncStatus" to SYNC_STATUS_R2,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .await()
                    syncedCount++
                }
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Authorized deletion: removes the object from private R2 (via Worker), deletes Firestore metadata,
     * and cleans up the local cache file.
     */
    suspend fun deleteMediaAsset(asset: MediaAssetRecord): Result<Unit> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Faça login para excluir arquivos."))

        val mediaId = asset.mediaId.ifBlank { asset.id }
        val workerBaseUrl = activeWorkerBaseUrl()
        if (workerBaseUrl != null && asset.objectKey.isNotBlank()) {
            val idToken = runCatching { user.getIdToken(false).await()?.token }.getOrNull()
            if (!idToken.isNullOrBlank()) {
                runCatching {
                    val req = Request.Builder()
                        .url("$workerBaseUrl/media/object/${asset.objectKey}")
                        .header("Authorization", "Bearer $idToken")
                        .delete()
                        .build()
                    okHttpClient.newCall(req).execute().use { /* 200 or 404 acceptable */ }
                }
            }
        }

        try {
            db.collection(COLLECTION_MEDIA_ASSETS).document(mediaId).delete().await()
            localFileCache.remove(mediaId)?.delete()
            sourceUrlCache.remove(mediaId)
            for (ext in SUPPORTED_EXTENSIONS) {
                File(mediaCacheDir, "$mediaId.$ext").delete()
            }
            File(mediaCacheDir, "$mediaId.src").delete()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_MEDIA_ASSETS/$mediaId")
            Result.failure(e)
        }
    }

    private data class WorkerUploadResponse(
        val objectKey: String,
        val deliveryUrl: String
    )

    private suspend fun uploadToWorkerWithRetry(
        workerBaseUrl: String,
        firebaseIdToken: String,
        mediaId: String,
        folder: MediaFolder,
        mimeType: String,
        bytes: ByteArray
    ): Result<WorkerUploadResponse> {
        var lastError: Throwable? = null
        val delays = longArrayOf(0L, 600L, 1400L)

        for (delayMs in delays) {
            if (delayMs > 0L) delay(delayMs)
            try {
                val request = Request.Builder()
                    .url("$workerBaseUrl/media/upload")
                    .header("Authorization", "Bearer $firebaseIdToken")
                    .header("X-Media-Folder", folder.pathPrefix)
                    .header("X-Media-Id", mediaId)
                    .post(bytes.toRequestBody(mimeType.toMediaType()))
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(bodyStr)
                        val objectKey = json.optString("objectKey", "")
                        val deliveryUrl = json.optString("deliveryUrl", "")
                        return Result.success(
                            WorkerUploadResponse(
                                objectKey = objectKey,
                                deliveryUrl = deliveryUrl
                            )
                        )
                    } else if (response.code in 400..499 && response.code != 429) {
                        return Result.failure(
                            IllegalStateException("R2 Worker recusou upload (HTTP ${response.code})")
                        )
                    } else {
                        lastError = IllegalStateException("Falha temporária no R2 Worker (HTTP ${response.code})")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Falha ao enviar mídia ao R2."))
    }

    private suspend fun downloadFromWorkerWithRetry(downloadUrl: String): ByteArray? {
        val delays = longArrayOf(0L, 500L)
        for (delayMs in delays) {
            if (delayMs > 0L) delay(delayMs)
            try {
                val request = Request.Builder()
                    .url(downloadUrl)
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            return bytes
                        }
                    }
                    if (response.code == 404) return null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Retry once on transient network blip
            }
        }
        return null
    }

    private fun writeLocalCacheFile(
        mediaId: String,
        extension: String,
        bytes: ByteArray,
        sourceUrl: String
    ): File {
        val dir = mediaCacheDir
        val outFile = File(dir, "$mediaId.$extension")
        FileOutputStream(outFile).use { fos ->
            fos.write(bytes)
            fos.flush()
        }
        if (sourceUrl.startsWith("https://")) {
            runCatching { File(dir, "$mediaId.src").writeText(sourceUrl) }
        }
        return outFile
    }

    companion object {
        private const val TAG = "CloudflareR2MediaRepo"
        const val BUCKET_NAME = "appoffer-media"
        const val COLLECTION_MEDIA_ASSETS = "media_assets"
        const val LOCAL_MEDIA_CACHE_DIR = "r2_media_cache"
        const val R2_SCHEME = CloudflareR2MediaValidator.R2_SCHEME
        const val SYNC_STATUS_R2 = "SYNCED_R2"
        const val SYNC_STATUS_LOCAL_PENDING = "LOCAL_PENDING"
        private const val NEGATIVE_CACHE_TTL_MS = 5 * 60 * 1000L

        private val SUPPORTED_EXTENSIONS = listOf("png", "jpg", "webp", "pdf")

        @Volatile
        private var globalInstance: CloudflareR2MediaRepository? = null

        fun attachGlobal(instance: CloudflareR2MediaRepository) {
            globalInstance = instance
        }

        fun isR2Uri(uri: String?): Boolean = CloudflareR2MediaValidator.isR2Uri(uri)

        fun peekGlobalMediaFile(r2Uri: String): File? = globalInstance?.peekMediaFile(r2Uri)

        suspend fun resolveGlobalMediaFile(r2Uri: String): File? =
            globalInstance?.resolveMediaFile(r2Uri)

        suspend fun resolveGlobalSourceUrl(r2Uri: String): String? =
            globalInstance?.resolveOriginalSourceUrl(r2Uri)
    }
}
