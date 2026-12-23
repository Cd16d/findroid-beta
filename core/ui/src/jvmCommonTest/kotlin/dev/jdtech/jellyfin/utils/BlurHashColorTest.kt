package dev.jdtech.jellyfin.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurHashColorTest {

    private fun encodeBase83(value: Int, length: Int): String {
        val alphabet =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#\$%*+,-.:;=?@[]^_{|}~"
        var v = value
        val chars = CharArray(length)
        for (i in length - 1 downTo 0) {
            chars[i] = alphabet[v % 83]
            v /= 83
        }
        return String(chars)
    }

    private fun makeBlurHashWithDc(r: Int, g: Int, b: Int): String {
        val dc = (r shl 16) or (g shl 8) or b
        return "L6" + encodeBase83(dc, 4) + "000000"
    }

    @Test
    fun `decodeBlurHashColor returns null for invalid inputs`() {
        assertNull((null as String?).decodeBlurHashColor())
        assertNull("".decodeBlurHashColor())
        assertNull("L6000".decodeBlurHashColor())
        assertNull("L6!00000".decodeBlurHashColor())
    }

    @Test
    fun `decodeBlurHashColor decodes exact 24-bit sRGB DC color`() {
        val black = makeBlurHashWithDc(0, 0, 0).decodeBlurHashColor()
        assertEquals(Color(0, 0, 0), black)

        val red = makeBlurHashWithDc(255, 0, 0).decodeBlurHashColor()
        assertEquals(Color(255, 0, 0), red)

        val blue = makeBlurHashWithDc(12, 84, 210).decodeBlurHashColor()
        assertEquals(Color(12, 84, 210), blue)

        val white = makeBlurHashWithDc(255, 255, 255).decodeBlurHashColor()
        assertEquals(Color(255, 255, 255), white)

        // Official BlurHash RFC example string
        val rfcSample = "LEHV6nWB2yk8pyo0adR*.7kCMdnj".decodeBlurHashColor()
        assertNotNull(rfcSample)
    }

    @Test
    fun `toHeroCardColors returns defaults on invalid blurHash`() {
        val colors = (null as String?).toHeroCardColors()
        assertEquals(DefaultHeroSurfaceTint, colors.surfaceTint)
        assertEquals(DefaultHeroGlowColor, colors.glowColor)
        assertEquals(DefaultHeroTitleTint, colors.titleTint)
        assertEquals(DefaultHeroButtonContainer, colors.buttonContainer)
        assertEquals(DefaultHeroButtonContent, colors.buttonContent)
    }

    @Test
    fun `toHeroCardColors guarantees dark readable surfaceTint and harmonious accents across extremes`() {
        val pureWhite = makeBlurHashWithDc(255, 255, 255).toHeroCardColors()
        assertTrue(
            "Expected dark surfaceTint for white DC, got luminance ${pureWhite.surfaceTint.luminance()}",
            pureWhite.surfaceTint.luminance() < 0.08f,
        )
        assertTrue(pureWhite.titleTint.luminance() > 0.65f)
        assertTrue(pureWhite.buttonContainer.luminance() > 0.55f)
        assertTrue(pureWhite.buttonContent.luminance() < 0.06f)

        val pureBlack = makeBlurHashWithDc(0, 0, 0).toHeroCardColors()
        assertTrue(pureBlack.surfaceTint.luminance() < 0.08f)
        assertTrue(pureBlack.titleTint.luminance() > 0.65f)

        val vibrantCyan = makeBlurHashWithDc(0, 220, 255).toHeroCardColors()
        assertTrue(vibrantCyan.surfaceTint.luminance() < 0.08f)
        assertTrue(vibrantCyan.glowColor.luminance() > 0.05f)
        assertTrue(vibrantCyan.titleTint.luminance() > 0.50f)
        assertTrue(vibrantCyan.buttonContainer.luminance() > 0.45f)
        assertTrue(vibrantCyan.buttonContent.luminance() < 0.08f)
        assertTrue(vibrantCyan.titleTint.blue > vibrantCyan.titleTint.red)

        val neutralGray = makeBlurHashWithDc(128, 128, 128).toHeroCardColors()
        assertTrue(neutralGray.surfaceTint.luminance() < 0.08f)
        assertEquals(neutralGray.surfaceTint.red, neutralGray.surfaceTint.blue, 0.02f)
        assertEquals(neutralGray.buttonContainer.red, neutralGray.buttonContainer.blue, 0.03f)
    }
}
