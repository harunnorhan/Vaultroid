package io.github.harunnorhan.vaultroid.core.designsystem.layout

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class VaultroidWidth {
    Compact,
    Medium,
    Expanded,
    Large,
}

fun vaultroidWidth(width: Dp): VaultroidWidth = when {
    width < 600.dp -> VaultroidWidth.Compact
    width < 840.dp -> VaultroidWidth.Medium
    width < 1200.dp -> VaultroidWidth.Expanded
    else -> VaultroidWidth.Large
}
