package io.github.harunnorhan.vaultroid.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import kotlinx.coroutines.launch
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

internal enum class OnboardingPage(val title: Int, val body: Int, val illustration: Int) {
    Banking(
        R.string.onboarding_banking_title,
        R.string.onboarding_banking_body,
        DesignSystemR.drawable.ill_onboarding_banking,
    ),
    Security(
        R.string.onboarding_security_title,
        R.string.onboarding_security_body,
        DesignSystemR.drawable.ill_onboarding_security,
    ),
    Analytics(
        R.string.onboarding_analytics_title,
        R.string.onboarding_analytics_body,
        DesignSystemR.drawable.ill_investment,
    ),
}

@Composable
fun OnboardingScreen(
    isSaving: Boolean,
    saveFailed: Boolean,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState { OnboardingPage.entries.size }
    val scope = rememberCoroutineScope()
    val reduceMotion = scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f

    fun navigateToPage(index: Int) {
        if (isSaving || pagerState.isScrollInProgress) return
        scope.launch {
            if (reduceMotion) {
                pagerState.scrollToPage(index)
            } else {
                pagerState.animateScrollToPage(index, animationSpec = tween(VaultroidMotion.Transition))
            }
        }
    }

    BackHandler(enabled = isSaving || pagerState.isScrollInProgress || pagerState.currentPage > 0) {
        if (pagerState.currentPage > 0) navigateToPage(pagerState.currentPage - 1)
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("onboarding_pager"),
        userScrollEnabled = !isSaving,
    ) { index ->
        val selectedPage = pagerState.currentPage
        val isCurrentPage = index == selectedPage
        OnboardingPageContent(
            page = OnboardingPage.entries[index],
            selectedPage = selectedPage,
            actionsEnabled = isCurrentPage && !isSaving && !pagerState.isScrollInProgress,
            isSaving = isSaving,
            saveFailed = saveFailed && pagerState.settledPage == index,
            onNext = { navigateToPage(index + 1) },
            onComplete = onComplete,
            modifier = if (isCurrentPage) Modifier else Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
internal fun OnboardingPageContent(
    page: OnboardingPage,
    selectedPage: Int,
    actionsEnabled: Boolean,
    isSaving: Boolean,
    saveFailed: Boolean,
    onNext: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val viewportHeight = maxHeight
        val expanded = vaultroidWidth(maxWidth) >= VaultroidWidth.Expanded
        val contentWidth = if (expanded) 560.dp else 480.dp
        val illustrationHeight = (viewportHeight * 0.35f).coerceIn(112.dp, 280.dp)

        Column(
            modifier = Modifier.widthIn(max = contentWidth).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(horizontal = VaultroidSpacing.D24, vertical = VaultroidSpacing.D16),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VaultroidWordmark(
                    contentDescription = stringResource(R.string.onboarding_brand),
                    modifier = Modifier.width(136.dp),
                )
                TextButton(
                    onClick = onComplete,
                    enabled = actionsEnabled,
                    modifier = Modifier.sizeIn(minWidth = VaultroidSpacing.D48, minHeight = VaultroidSpacing.D48),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                ) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            Spacer(Modifier.height(VaultroidSpacing.D16))
            Image(
                painter = painterResource(page.illustration),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(illustrationHeight),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(VaultroidSpacing.D16))
            Box(
                Modifier.size(width = VaultroidSpacing.D32, height = VaultroidSpacing.D4)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            Spacer(Modifier.height(VaultroidSpacing.D8))
            Text(
                text = stringResource(page.title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            Spacer(Modifier.height(VaultroidSpacing.D12))
            Text(
                text = stringResource(page.body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(VaultroidSpacing.D24))
            Spacer(Modifier.weight(1f))

            if (saveFailed) {
                SaveError()
                Spacer(Modifier.height(VaultroidSpacing.D12))
            }
            if (page == OnboardingPage.Analytics) {
                PageIndicator(selectedPage)
                Spacer(Modifier.height(VaultroidSpacing.D16))
                VaultroidButton(
                    text = stringResource(R.string.onboarding_get_started),
                    onClick = onComplete,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = actionsEnabled,
                    loading = isSaving,
                    loadingLabel = stringResource(R.string.onboarding_saving),
                    trailingIcon = { Icon(painterResource(VaultroidIcons.Forward), contentDescription = null) },
                )
            } else {
                if (isSaving) {
                    Text(
                        text = stringResource(R.string.onboarding_saving),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(VaultroidSpacing.D12))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PageIndicator(selectedPage)
                    FilledIconButton(
                        onClick = onNext,
                        modifier = Modifier.size(VaultroidSpacing.D48),
                        enabled = actionsEnabled,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(VaultroidIcons.Forward),
                            contentDescription = stringResource(R.string.onboarding_next),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveError() {
    val requester = remember { BringIntoViewRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(placed) {
        if (placed) requester.bringIntoView()
    }
    Text(
        text = stringResource(R.string.onboarding_save_failure),
        modifier = Modifier.bringIntoViewRequester(requester)
            .onGloballyPositioned { placed = true }
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun PageIndicator(selectedPage: Int) {
    val pageCount = OnboardingPage.entries.size
    val description = stringResource(R.string.onboarding_page_position, selectedPage + 1, pageCount)
    Row(
        modifier = Modifier.clearAndSetSemantics { stateDescription = description },
        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val selected = selectedPage == index
            val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(Modifier.size(if (selected) VaultroidSpacing.D8 else 6.dp).background(color, CircleShape))
        }
    }
}
