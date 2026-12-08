package io.github.harunnorhan.vaultroid.core.designsystem.layout

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class VaultroidWidthTest {
    @Test
    fun mediumStartsAt600Dp() {
        assertEquals(VaultroidWidth.Compact, vaultroidWidth(599.5.dp))
        assertEquals(VaultroidWidth.Medium, vaultroidWidth(600.dp))
    }

    @Test
    fun expandedStartsAt840Dp() {
        assertEquals(VaultroidWidth.Medium, vaultroidWidth(839.5.dp))
        assertEquals(VaultroidWidth.Expanded, vaultroidWidth(840.dp))
    }

    @Test
    fun largeStartsAt1200Dp() {
        assertEquals(VaultroidWidth.Expanded, vaultroidWidth(1199.5.dp))
        assertEquals(VaultroidWidth.Large, vaultroidWidth(1200.dp))
    }
}
