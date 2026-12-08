package io.github.harunnorhan.vaultroid.core.designsystem.preview

import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.R
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidBottomSheet
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavItem
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationBar
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidTextField
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidResultMark
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme

@Preview(name = "Compact", widthDp = 393, heightDp = 840)
@Preview(name = "Compact with large text", widthDp = 320, heightDp = 840, fontScale = 2f)
@Preview(name = "Expanded", widthDp = 960, heightDp = 760)
@Composable
fun VaultroidComponentsPreview() {
    VaultroidTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val expanded = vaultroidWidth(maxWidth) >= VaultroidWidth.Expanded
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(VaultroidSpacing.D24),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
                ) {
                    VaultroidWordmark("Vaultroid", Modifier.width(148.dp))
                    Text(
                        "Design system",
                        // Studio can assign initial focus in keyboard mode. Start traversal on a non-editor.
                        modifier = Modifier.focusable(enabled = LocalInspectionMode.current).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (expanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16)) {
                            Controls(Modifier.weight(1f))
                            Feedback(Modifier.weight(1f))
                        }
                    } else {
                        Controls(Modifier.fillMaxWidth())
                        Feedback(Modifier.fillMaxWidth())
                    }

                    var selected by remember { mutableIntStateOf(0) }
                    VaultroidNavigationBar(
                        items = listOf(
                            VaultroidNavItem("Home") { Icon(painterResource(VaultroidIcons.Home), null) },
                            VaultroidNavItem("Activity") { Icon(painterResource(VaultroidIcons.Receipt), null) },
                            VaultroidNavItem("Settings") { Icon(painterResource(VaultroidIcons.Settings), null) },
                        ),
                        selected = selected,
                        onSelect = { selected = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun Controls(modifier: Modifier) {
    var name by remember { mutableStateOf("") }
    VaultroidCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
            Text("Controls", style = MaterialTheme.typography.titleMedium)
            VaultroidTextField(name, { name = it }, "Display name", error = if (name.isBlank()) "Enter a name" else null)
            VaultroidButton("Continue", onClick = {}, modifier = Modifier.fillMaxWidth())
            VaultroidButton("Save", onClick = {}, loading = true, loadingLabel = "Saving", reduceMotion = true)
            VaultroidButton("Unavailable", onClick = {}, enabled = false)
        }
    }
}

@Composable
private fun Feedback(modifier: Modifier) {
    VaultroidCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
            Text("Feedback", style = MaterialTheme.typography.titleMedium)
            VaultroidSkeleton(Modifier.fillMaxWidth().height(16.dp), reduceMotion = true)
            Image(painterResource(R.drawable.ill_offline), null, Modifier.width(96.dp).align(Alignment.CenterHorizontally))
            VaultroidState("Offline", "Some information may be out of date.", action = "Retry")
            Row(verticalAlignment = Alignment.CenterVertically) {
                VaultroidResultMark(true, reduceMotion = true, modifier = Modifier.width(60.dp))
                Text("Changes saved")
            }
        }
    }
}

@Preview(name = "Sheet content", widthDp = 393)
@Composable
fun VaultroidSheetPreview() {
    VaultroidTheme {
        var open by remember { mutableStateOf(false) }
        VaultroidCard(modifier = Modifier.safeDrawingPadding()) {
            SheetContent("Open sheet") { open = true }
        }
        if (open) VaultroidBottomSheet({ open = false }) { SheetContent("Close") { open = false } }
    }
}

@Composable
private fun SheetContent(action: String, onClick: () -> Unit) {
    Column(Modifier.padding(VaultroidSpacing.D16), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
        Text("Display options", style = MaterialTheme.typography.titleLarge)
        Text("Choose how to view this list.")
        VaultroidButton(action, onClick)
    }
}
