package io.github.harunnorhan.vaultroid.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.motion.vaultroidMotionReduced
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidRadius
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing

@Composable
fun VaultroidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingLabel: String = text,
    reduceMotion: Boolean = false,
) {
    val actionEnabled = enabled && !loading
    Button(
        onClick = { if (actionEnabled) onClick() },
        enabled = actionEnabled,
        modifier = modifier.heightIn(min = VaultroidSpacing.D48).semantics {
            if (loading) {
                if (loadingLabel == text) {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                } else {
                    stateDescription = loadingLabel
                }
            }
        },
        shape = RoundedCornerShape(VaultroidRadius.R24),
        colors = ButtonDefaults.buttonColors(
            containerColor = VaultroidColors.Primary,
            contentColor = VaultroidColors.OnPrimary,
            disabledContentColor = if (loading) VaultroidColors.TextSecondary else Color.Unspecified,
        ),
    ) {
        if (loading) {
            val indicatorModifier = Modifier.size(18.dp).clearAndSetSemantics {}
            if (vaultroidMotionReduced(reduceMotion)) {
                CircularProgressIndicator(
                    progress = { 0.25f },
                    modifier = indicatorModifier,
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                    trackColor = Color.Transparent,
                )
            } else {
                CircularProgressIndicator(
                    modifier = indicatorModifier,
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                )
            }
            Spacer(Modifier.width(VaultroidSpacing.D8))
            Text(
                text = loadingLabel,
                modifier = Modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
            )
        } else {
            Text(text)
        }
    }
}

@Composable
fun VaultroidTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().semantics { if (error != null) this.error(error) },
        enabled = enabled,
        label = { Text(label) },
        supportingText = if (error != null) {
            { Text(error) }
        } else {
            null
        },
        isError = error != null,
        shape = RoundedCornerShape(VaultroidRadius.R12),
        colors = OutlinedTextFieldDefaults.colors(
            errorLabelColor = VaultroidColors.TextPrimary,
            errorSupportingTextColor = VaultroidColors.TextPrimary,
        ),
        singleLine = true,
    )
}

@Composable
fun VaultroidCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(VaultroidRadius.R16),
        colors = CardDefaults.cardColors(containerColor = VaultroidColors.Surface),
    ) {
        Column(Modifier.padding(VaultroidSpacing.D16), content = content)
    }
}

@Composable
fun VaultroidSkeleton(modifier: Modifier = Modifier, reduceMotion: Boolean = false) {
    val alpha = if (vaultroidMotionReduced(reduceMotion)) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(VaultroidMotion.Shimmer), RepeatMode.Reverse),
            label = "alpha",
        )
    }
    Box(
        modifier.clip(RoundedCornerShape(VaultroidRadius.R8)).drawBehind {
            drawRect(VaultroidColors.TextSecondary.copy(alpha = alpha?.value ?: 0.65f))
        },
    )
}

@Composable
fun VaultroidState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(VaultroidSpacing.D24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (action != null) VaultroidButton(action, onAction)
    }
}

/** A labeled navigation option. The icon slot is decorative because the item renders a label. */
data class VaultroidNavItem(val label: String, val icon: @Composable () -> Unit)

@Composable
fun VaultroidNavigationBar(items: List<VaultroidNavItem>, selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = VaultroidColors.Surface) {
        items.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = selected == index,
                onClick = { onSelect(index) },
                icon = { Box(Modifier.clearAndSetSemantics {}) { item.icon() } },
                label = { Text(item.label) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = VaultroidColors.Primary,
                    selectedIconColor = VaultroidColors.OnPrimary,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultroidBottomSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = VaultroidColors.Surface,
        content = content,
    )
}
