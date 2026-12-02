package com.example.data.repository

import com.example.core.model.RemoteFeatureFlags
import com.example.domain.mcp.MkOpenMcpServer
import com.example.ui.theme.LumeThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudflareR2MediaValidationTest {

    private val validPngHeader = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    private val validJpegHeader = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    )

    private val validWebpHeader = byteArrayOf(
        0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00,
        0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38, 0x20
    )

    private val validPdfHeader = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".toByteArray()

    @Test
    fun `extractMediaId validates safe r2 URIs and rejects traversal or invalid schemes`() {
        assertEquals("cut_abc12345", CloudflareR2MediaValidator.extractMediaId("r2://cut_abc12345"))
        assertTrue(CloudflareR2MediaValidator.isR2Uri("r2://prf_9876543210"))

        assertNull(CloudflareR2MediaValidator.extractMediaId("r2://../etc/passwd"))
        assertNull(CloudflareR2MediaValidator.extractMediaId("r2://a"))
        assertNull(CloudflareR2MediaValidator.extractMediaId("blob:https://example.com/123"))
        assertNull(CloudflareR2MediaValidator.extractMediaId("https://example.com/photo.png"))
        assertFalse(CloudflareR2MediaValidator.isR2Uri(""))
    }

    @Test
    fun `detectMimeFromMagicBytes identifies PNG JPEG WEBP and PDF and rejects spoofed files`() {
        assertEquals("image/png", CloudflareR2MediaValidator.detectMimeFromMagicBytes(validPngHeader))
        assertEquals("image/jpeg", CloudflareR2MediaValidator.detectMimeFromMagicBytes(validJpegHeader))
        assertEquals("image/webp", CloudflareR2MediaValidator.detectMimeFromMagicBytes(validWebpHeader))
        assertEquals("application/pdf", CloudflareR2MediaValidator.detectMimeFromMagicBytes(validPdfHeader))

        val spoofedScript = "<script>alert(1)</script>".toByteArray()
        assertNull(CloudflareR2MediaValidator.detectMimeFromMagicBytes(spoofedScript))
    }

    @Test
    fun `validatePayload enforces folder PDF restrictions and maximum size limits`() {
        assertTrue(CloudflareR2MediaValidator.validatePayload(validPngHeader, MediaFolder.PRODUCT_CUTOUTS).isSuccess)
        assertTrue(CloudflareR2MediaValidator.validatePayload(validPdfHeader, MediaFolder.ADMIN_ATTACHMENTS).isSuccess)
        assertTrue(CloudflareR2MediaValidator.validatePayload(validPdfHeader, MediaFolder.USER_PROFILES).isFailure)
        assertTrue(CloudflareR2MediaValidator.validatePayload(ByteArray(0), MediaFolder.PRODUCT_PHOTOS).isFailure)

        val oversizedImage = ByteArray(CloudflareR2MediaValidator.MAX_IMAGE_BYTES + 16)
        System.arraycopy(validPngHeader, 0, oversizedImage, 0, validPngHeader.size)
        assertTrue(CloudflareR2MediaValidator.validatePayload(oversizedImage, MediaFolder.USER_PROFILES).isFailure)
    }

    @Test
    fun `buildObjectKey organizes all 5 virtual prefixes safely`() {
        assertEquals(
            "products/cutouts/cut_001.png",
            CloudflareR2MediaValidator.buildObjectKey(MediaFolder.PRODUCT_CUTOUTS, "user_1", "cut_001", "image/png")
        )
        assertEquals(
            "products/photos/prd_002.jpg",
            CloudflareR2MediaValidator.buildObjectKey(MediaFolder.PRODUCT_PHOTOS, "user_1", "prd_002", "image/jpeg")
        )
        assertEquals(
            "profiles/uid123/prf_003.webp",
            CloudflareR2MediaValidator.buildObjectKey(MediaFolder.USER_PROFILES, "uid123", "prf_003", "image/webp")
        )
        assertEquals(
            "ai-media/uid123/aim_004.png",
            CloudflareR2MediaValidator.buildObjectKey(MediaFolder.AI_MEDIA, "uid123", "aim_004", "image/png")
        )
        assertEquals(
            "admin/attachments/adm_005.pdf",
            CloudflareR2MediaValidator.buildObjectKey(MediaFolder.ADMIN_ATTACHMENTS, "admin_1", "adm_005", "application/pdf")
        )
    }

    @Test
    fun `sha256Hex returns 64-char hex digest and sanitizeWorkerBaseUrl enforces https`() {
        val hash = CloudflareR2MediaValidator.sha256Hex(validPngHeader)
        assertEquals(64, hash.length)
        assertTrue(hash.all { it in '0'..'9' || it in 'a'..'f' })

        assertEquals(
            "https://appoffer-media.example.workers.dev",
            CloudflareR2MediaValidator.sanitizeWorkerBaseUrl("https://appoffer-media.example.workers.dev/")
        )
        assertNull(CloudflareR2MediaValidator.sanitizeWorkerBaseUrl("http://insecure.example.com"))
        assertNull(CloudflareR2MediaValidator.sanitizeWorkerBaseUrl(""))
    }

    @Test
    fun `App Offer defaults point to the deployed Cloudflare Worker`() {
        val expected = "https://appoffer-media-api.frontmk-rafael.workers.dev"
        assertEquals(expected, RemoteFeatureFlags().r2MediaWorkerUrl)
        assertEquals("$expected/mcp", MkOpenMcpServer.DEFAULT_PUBLIC_MCP_PLACEHOLDER)
    }

    @Test
    fun `LumeThemeMode migrates legacy dark and system preferences to PURE_WHITE_MINIMAL`() {
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName("SYSTEM"))
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName("DARK_GRAPHITE"))
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName("DARK_AMOLED"))
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName(null))

        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName("PURE_WHITE_MINIMAL"))
        assertEquals(LumeThemeMode.PURE_WHITE_ACCENT, LumeThemeMode.fromStoredName("PURE_WHITE_ACCENT"))
        assertEquals(LumeThemeMode.ICE_WHITE_ELEVATED, LumeThemeMode.fromStoredName("ICE_WHITE_ELEVATED"))
        assertFalse(LumeThemeMode.PURE_WHITE_MINIMAL.supportsAccentCustomization)
        assertTrue(LumeThemeMode.PURE_WHITE_ACCENT.supportsAccentCustomization)
        assertTrue(LumeThemeMode.ICE_WHITE_ELEVATED.supportsAccentCustomization)
    }
}
