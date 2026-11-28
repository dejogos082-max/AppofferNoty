package com.example.domain.imaging

import com.example.data.repository.OfferCutoutRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBackgroundRemoverTest {

    @Test
    fun removesWhiteStudioBackgroundAndPreservesProductAndInteriorHighlights() {
        val width = 40
        val height = 40
        val whiteBg = 0xFFFFFFFF.toInt()
        val productBody = 0xFF1F3B73.toInt() // Deep navy product casing
        val interiorHighlight = 0xFFFEFEFE.toInt() // White logo inside the product

        val pixels = IntArray(width * height) { whiteBg }

        // Draw product rectangle [10..29, 10..29]
        for (y in 10..29) {
            for (x in 10..29) {
                pixels[y * width + x] = productBody
            }
        }
        // Draw interior white logo [17..22, 17..22] enclosed by the product
        for (y in 17..22) {
            for (x in 17..22) {
                pixels[y * width + x] = interiorHighlight
            }
        }

        val result = LocalBorderCutoutAlgorithm.removeBackground(pixels, width, height)

        // Exterior corners and margins must be fully transparent (alpha == 0)
        assertEquals(0, (result.argb[0] ushr 24) and 0xFF)
        assertEquals(0, (result.argb[width - 1] ushr 24) and 0xFF)
        assertEquals(0, (result.argb[5 * width + 5] ushr 24) and 0xFF)
        assertEquals(0, (result.argb[36 * width + 36] ushr 24) and 0xFF)

        // Deep product interior must remain fully opaque (alpha == 255)
        assertEquals(255, (result.argb[14 * width + 14] ushr 24) and 0xFF)

        // Enclosed interior white logo must NOT be removed (preserved opaque)
        assertEquals(255, (result.argb[19 * width + 19] ushr 24) and 0xFF)

        // Foreground bounding box matches product contour
        assertTrue(result.minX in 9..11)
        assertTrue(result.minY in 9..11)
        assertTrue(result.maxX in 28..30)
        assertTrue(result.maxY in 28..30)
        assertTrue(result.foregroundFraction in 0.20f..0.30f)
    }

    @Test
    fun preservesAlreadyTransparentProductImage() {
        val width = 24
        val height = 24
        val transparent = 0x00000000
        val coral = 0xFFFF5A36.toInt()

        val pixels = IntArray(width * height) { transparent }
        for (y in 6..17) {
            for (x in 6..17) {
                pixels[y * width + x] = coral
            }
        }

        val result = LocalBorderCutoutAlgorithm.removeBackground(pixels, width, height)
        assertEquals(0, (result.argb[0] ushr 24) and 0xFF)
        assertEquals(255, (result.argb[12 * width + 12] ushr 24) and 0xFF)
        assertEquals(6, result.minX)
        assertEquals(17, result.maxX)
    }

    @Test
    fun validatesCutoutUriSchemeSafely() {
        assertTrue(OfferCutoutRepository.isCutoutUri("cutout://cut_1234567890abcdef"))
        assertEquals("cut_1234567890abcdef", OfferCutoutRepository.extractCutoutId("cutout://cut_1234567890abcdef"))

        assertFalse(OfferCutoutRepository.isCutoutUri("https://example.com/photo.png"))
        assertFalse(OfferCutoutRepository.isCutoutUri("blob:https://example.com/12345"))
        assertFalse(OfferCutoutRepository.isCutoutUri("javascript:alert(1)"))
        assertFalse(OfferCutoutRepository.isCutoutUri("cutout://../secret"))
        assertFalse(OfferCutoutRepository.isCutoutUri("cutout://a"))
        assertNull(OfferCutoutRepository.extractCutoutId(""))
    }
}
