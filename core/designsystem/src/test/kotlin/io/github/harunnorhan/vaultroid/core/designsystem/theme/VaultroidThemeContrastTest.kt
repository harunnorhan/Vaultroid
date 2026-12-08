package io.github.harunnorhan.vaultroid.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultroidThemeContrastTest {
    private val scheme = VaultroidDarkColorScheme

    @Test
    fun `text roles meet WCAG AA contrast`() {
        assertContrast("background text", scheme.onBackground, scheme.background, 4.5f)
        assertContrast("surface text", scheme.onSurface, scheme.surface, 4.5f)
        assertContrast("secondary text", scheme.onSurfaceVariant, scheme.surfaceVariant, 4.5f)
        assertContrast("primary action text", scheme.onPrimary, scheme.primary, 4.5f)
        assertContrast("pressed action text", scheme.onPrimary, VaultroidColors.PrimaryPressed, 4.5f)
    }

    @Test
    fun `error feedback meets WCAG AA text contrast`() {
        assertContrast("text on error fill", scheme.onError, scheme.error, 4.5f)
        assertContrast("error message on surface", VaultroidColors.TextPrimary, scheme.surface, 4.5f)
        assertContrast("error message on alternate surface", VaultroidColors.TextPrimary, scheme.surfaceVariant, 4.5f)
        assertContrast("error message on raised surface", VaultroidColors.TextPrimary, scheme.surfaceContainerHighest, 4.5f)
    }

    @Test
    fun `field outlines meet WCAG non-text contrast`() {
        assertContrast("unfocused field outline", scheme.outline, scheme.surface, 3f)
        assertContrast("focused field outline", scheme.primary, scheme.surface, 3f)
        assertContrast("error field outline", scheme.error, scheme.surface, 3f)
        assertContrast("error field outline on raised surface", scheme.error, scheme.surfaceContainerHighest, 3f)
    }

    private fun assertContrast(use: String, foreground: Color, background: Color, minimum: Float) {
        val foregroundLuminance = foreground.luminance()
        val backgroundLuminance = background.luminance()
        val lighter = maxOf(foregroundLuminance, backgroundLuminance)
        val darker = minOf(foregroundLuminance, backgroundLuminance)
        val ratio = (lighter + 0.05f) / (darker + 0.05f)

        assertTrue("$use contrast is $ratio, expected at least $minimum", ratio >= minimum)
    }
}
