package io.github.harunnorhan.vaultroid.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.motion.vaultroidMotionReduced
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidRadius
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import kotlin.math.roundToInt

@Composable
fun VaultroidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingLabel: String = text,
    reduceMotion: Boolean = false,
    trailingIcon: (@Composable () -> Unit)? = null,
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
        } else if (trailingIcon == null) {
            Text(text)
        } else {
            Text(text, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(VaultroidSpacing.D8))
            trailingIcon()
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
fun VaultroidTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { if (error != null) this.error(error) },
        enabled = enabled,
        label = { Text(label) },
        labelPosition = fieldLabelPosition(),
        leadingIcon = leadingIcon,
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        shape = RoundedCornerShape(VaultroidRadius.R12),
        colors = fieldColors(),
        keyboardOptions = keyboardOptions,
        lineLimits = TextFieldLineLimits.SingleLine,
    )
}

@Composable
internal fun fieldLabelPosition(): TextFieldLabelPosition =
    if (LocalDensity.current.fontScale > 1.3f) TextFieldLabelPosition.Above() else TextFieldLabelPosition.Attached()

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = VaultroidColors.Surface,
    unfocusedContainerColor = VaultroidColors.Surface,
    errorContainerColor = VaultroidColors.Surface,
    errorLabelColor = VaultroidColors.TextPrimary,
    errorSupportingTextColor = VaultroidColors.TextPrimary,
)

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
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            // Use Material 3's item spacing and measure after the bar consumes its insets.
            val itemSpacing = VaultroidSpacing.D8
            val spacingPx = with(density) { itemSpacing.roundToPx() }
            val minTouchWidth = with(density) { VaultroidSpacing.D48.roundToPx() }
            val viewportWidth = constraints.maxWidth
            val gaps = (items.size - 1).coerceAtLeast(0)
            val availableWidth = (viewportWidth - gaps * spacingPx).coerceAtLeast(0)
            val equalWidth = (availableWidth.toFloat() / items.size.coerceAtLeast(1)).roundToInt()
            val remainder = availableWidth - equalWidth * items.size
            val textMeasurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelMedium
            val labelWidths = items.map { item ->
                textMeasurer.measure(item.label, style = labelStyle, softWrap = false, maxLines = 1).size.width
            }
            val fitsEqualWidths = labelWidths.withIndex().all { (index, labelWidth) ->
                // Row gives rounding pixels to the first weighted children.
                val slotWidth = equalWidth + when {
                    index < remainder -> 1
                    index < -remainder -> -1
                    else -> 0
                }
                maxOf(labelWidth, minTouchWidth) <= slotWidth
            }
            if (fitsEqualWidths) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        VaultroidBottomNavigationItem(item, index == selected) { onSelect(index) }
                    }
                }
            } else {
                val minimumWidths = labelWidths.map { maxOf(minTouchWidth, it) }
                val spareWidth = availableWidth - minimumWidths.sum()
                val needsScroll = spareWidth < 0
                val itemPadding = if (needsScroll) {
                    2 * spacingPx
                } else {
                    (spareWidth / items.size).coerceAtMost(2 * spacingPx)
                }
                val itemWidths = minimumWidths.map { it + itemPadding }
                val rowModifier = if (needsScroll) {
                    val scroll = rememberScrollState()
                    LaunchedEffect(selected, itemWidths, viewportWidth, spacingPx) {
                        val selectedWidth = itemWidths.getOrNull(selected) ?: return@LaunchedEffect
                        val start = itemWidths.take(selected).sum() + selected * spacingPx
                        val firstVisibleOffset = (start + selectedWidth - viewportWidth).coerceIn(0, start)
                        scroll.scrollTo(scroll.value.coerceIn(firstVisibleOffset, start))
                    }
                    Modifier.fillMaxWidth().horizontalScroll(scroll)
                } else {
                    Modifier.fillMaxWidth()
                }
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        Row(Modifier.width(with(density) { itemWidths[index].toDp() })) {
                            VaultroidBottomNavigationItem(item, index == selected) { onSelect(index) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.VaultroidBottomNavigationItem(item: VaultroidNavItem, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Box(Modifier.clearAndSetSemantics {}) { item.icon() } },
        label = {
            Text(
                text = AnnotatedString(item.label),
                textAlign = TextAlign.Center,
                softWrap = false,
                maxLines = 1,
            )
        },
        colors = NavigationBarItemDefaults.colors(
            indicatorColor = VaultroidColors.Primary,
            selectedIconColor = VaultroidColors.OnPrimary,
        ),
    )
}

/** A vertically scrollable navigation rail for an inset-aware host with bounded height. */
@Composable
fun VaultroidNavigationRail(
    items: List<VaultroidNavItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier,
        containerColor = VaultroidColors.Surface,
        windowInsets = WindowInsets(),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4),
        ) {
            items.forEachIndexed { index, item ->
                NavigationRailItem(
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    icon = { Box(Modifier.clearAndSetSemantics {}) { item.icon() } },
                    label = {
                        // Keep the measured layout for semantics queries on wrap-content labels.
                        Text(
                            text = AnnotatedString(item.label),
                            modifier = Modifier.padding(horizontal = VaultroidSpacing.D4),
                            textAlign = TextAlign.Center,
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = VaultroidColors.Primary,
                        selectedIconColor = VaultroidColors.OnPrimary,
                    ),
                )
            }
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
