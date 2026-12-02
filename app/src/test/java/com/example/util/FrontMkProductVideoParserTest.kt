package com.example.util

import com.example.ui.theme.LumeThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontMkProductVideoParserTest {

    @Test
    fun extractsVideoIdFromSupportedHttpsFormats() {
        val id = "dQw4w9WgXcQ"
        val validInputs = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://m.youtube.com/watch?v=$id&feature=share",
            "https://youtu.be/$id?si=abc123",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube.com/live/$id?feature=shared",
            "https://www.youtube-nocookie.com/embed/$id"
        )

        validInputs.forEach { rawUrl ->
            assertEquals("Failed for $rawUrl", id, FrontMkProductVideoParser.extractVideoId(rawUrl))
            assertEquals("https://www.youtube.com/watch?v=$id", FrontMkProductVideoParser.normalizeCanonicalUrl(rawUrl))
            assertTrue(FrontMkProductVideoParser.isValidVideoLink(rawUrl))
        }
    }

    @Test
    fun rejectsUnsafeNonHttpsAndNonVideoUrls() {
        val invalidInputs = listOf(
            "",
            "   ",
            "http://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "javascript:alert(1)",
            "https://evil.example.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/watch?v=short",
            "https://www.youtube.com/channel/UC1234567890"
        )

        invalidInputs.forEach { rawUrl ->
            assertNull("Expected null for $rawUrl", FrontMkProductVideoParser.extractVideoId(rawUrl))
            assertEquals("", FrontMkProductVideoParser.normalizeCanonicalUrl(rawUrl))
            assertFalse(FrontMkProductVideoParser.isValidVideoLink(rawUrl))
        }
    }

    @Test
    fun midnightDarkThemeModeResolvesAndPreservesLightDefault() {
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName(null))
        assertEquals(LumeThemeMode.PURE_WHITE_MINIMAL, LumeThemeMode.fromStoredName("PURE_WHITE_MINIMAL"))
        assertFalse(LumeThemeMode.PURE_WHITE_MINIMAL.isDark)

        val midnight = LumeThemeMode.fromStoredName("MIDNIGHT_DARK")
        assertEquals(LumeThemeMode.MIDNIGHT_DARK, midnight)
        assertTrue(midnight.isDark)
        assertTrue(midnight.supportsAccentCustomization)
    }
}
